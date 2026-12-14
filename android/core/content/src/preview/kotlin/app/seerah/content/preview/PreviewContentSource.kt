package app.seerah.content.preview

import android.content.Context
import android.database.sqlite.SQLiteFullException
import androidx.sqlite.SQLiteException
import app.seerah.content.ActiveDbHandle
import app.seerah.content.ActiveDbState
import app.seerah.content.ContentDatabaseSource
import app.seerah.content.ContentPackageParser
import app.seerah.content.InvalidPackageCause
import app.seerah.content.PackageFailure
import app.seerah.content.PackageResult
import app.seerah.content.REQUIRED_CONTENT_DATA_PATHS
import app.seerah.content.closeQuietly
import app.seerah.content.db.ContentDatabaseOpener
import app.seerah.content.db.SeerahContentDatabase
import app.seerah.content.db.readExplorationCorpus
import app.seerah.content.db.writeParsedPackage
import app.seerah.content.deleteSqliteFiles
import app.seerah.content.di.ContentScope
import app.seerah.content.isSqliteFullError
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val PREVIEW_ROOT = "seerah-d9-content-preview"
private const val MAX_PAYLOAD_BYTES = 32 * 1024 * 1024
private const val BATCH_ID_BYTES = 32
private const val LOCAL_PACKAGE_VERSION = 1
private val BATCH_ID_FORMAT = Regex("[0-9a-f]{32}")

/** Imports one published batch into a private, disposable database and swaps it after a complete read. */
@Singleton
internal class PreviewContentSource(
    private val previewRoot: () -> File,
    private val dbOpener: ContentDatabaseOpener,
    private val scope: CoroutineScope,
) : ContentDatabaseSource,
    PreviewContentController {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        dbOpener: ContentDatabaseOpener,
        @ContentScope scope: CoroutineScope,
    ) : this({ File(context.noBackupFilesDir, PREVIEW_ROOT) }, dbOpener, scope)

    private class PreviewDbHandle(val file: File, db: SeerahContentDatabase) : ActiveDbHandle(db)

    private val started = AtomicBoolean()
    private val reloadLock = Mutex()
    private val active = MutableStateFlow<ActiveDbState>(ActiveDbState.Loading)
    private val loadStatus = MutableStateFlow(PreviewLoadStatus.Idle)
    private var generation = 0L
    private var cleanedUp = false

    override val activeState = active.asStateFlow()
    override val status = loadStatus.asStateFlow()

    override fun start() {
        if (started.compareAndSet(false, true)) reload()
    }

    override fun reload() = triggerReload(showLoading = false)

    override fun retry() {
        if (active.value !is ActiveDbState.Ready) {
            triggerReload(showLoading = true)
        }
    }

    private fun triggerReload(showLoading: Boolean) {
        scope.launch {
            if (!reloadLock.tryLock()) return@launch
            try {
                if (showLoading && active.value is ActiveDbState.Error) {
                    active.value = ActiveDbState.Loading
                }
                loadStatus.value = PreviewLoadStatus.Loading
                val root = previewRoot()
                val payload = readPublishedPayload(root.toPath())
                if (payload == null) {
                    if (active.value is ActiveDbState.Ready) {
                        loadStatus.value = PreviewLoadStatus.Failed
                    } else {
                        active.value = ActiveDbState.NotInstalled
                        loadStatus.value = PreviewLoadStatus.Idle
                    }
                } else {
                    importPayload(payload, File(root, "databases"))
                }
            } catch (error: IOException) {
                fail(PackageFailure.IoFailure("Cannot load preview content: ${error.message}"))
            } catch (error: IllegalArgumentException) {
                fail(
                    PackageFailure.InvalidPackage(InvalidPackageCause.INVALID_CONTENT_PAYLOAD, error.message.orEmpty()),
                )
            } catch (error: SQLiteFullException) {
                fail(PackageFailure.InsufficientStorage(0L, 0L))
            } catch (error: SQLiteException) {
                fail(
                    if (isSqliteFullError(error)) {
                        PackageFailure.InsufficientStorage(0L, 0L)
                    } else {
                        PackageFailure.IoFailure("Cannot open preview database: ${error.message}")
                    },
                )
            } finally {
                if (loadStatus.value == PreviewLoadStatus.Loading) loadStatus.value = PreviewLoadStatus.Idle
                reloadLock.unlock()
            }
        }
    }

    override fun requestRepair(failedHandle: ActiveDbHandle) {
        scope.launch {
            reloadLock.withLock {
                val current = active.value as? ActiveDbState.Ready
                if (current?.handle === failedHandle && failedHandle is PreviewDbHandle) {
                    active.value = ActiveDbState.Error(PackageFailure.IoFailure("Preview database needs reloading."))
                    loadStatus.value = PreviewLoadStatus.Failed
                    retire(failedHandle)
                }
            }
        }
    }

    private suspend fun importPayload(payload: Map<String, ByteArray>, databases: File) {
        val nextGeneration = generation + 1
        val parsed = when (
            val result = ContentPackageParser.parseAndValidate(
                payload,
                LOCAL_PACKAGE_VERSION,
                nextGeneration,
            )
        ) {
            is PackageResult.Success -> result.value

            is PackageResult.Failure -> {
                fail(result.reason)
                return
            }
        }
        val directory = databases.toPath()
        if (Files.notExists(directory, NOFOLLOW_LINKS)) Files.createDirectory(directory)
        require(Files.isDirectory(directory, NOFOLLOW_LINKS)) { "Invalid preview database directory." }
        if (!cleanedUp) {
            // Databases are owned by this process. A prior process can leave partial Room files.
            databases.listFiles()?.filter(File::isFile)?.forEach(File::delete)
            cleanedUp = true
        }
        val target = File.createTempFile("content-", ".db", databases)
        var candidate: PreviewDbHandle? = null
        var published = false
        try {
            val db = dbOpener.open(target)
            val handle = PreviewDbHandle(target, db)
            candidate = handle
            db.writeParsedPackage(parsed)
            val corpus = db.readExplorationCorpus(checkNotNull(db.metaDao().getMeta()))
            currentCoroutineContext().ensureActive()
            val previous = (active.value as? ActiveDbState.Ready)?.handle as? PreviewDbHandle
            generation = nextGeneration
            active.value = ActiveDbState.Ready(handle, corpus, nextGeneration)
            published = true
            if (previous != null) retire(previous)
            loadStatus.value = PreviewLoadStatus.Loaded
        } finally {
            if (!published) {
                if (candidate == null) deleteSqliteFiles(target) else retire(candidate)
            }
        }
    }

    private fun fail(failure: PackageFailure) {
        if (active.value !is ActiveDbState.Ready) active.value = ActiveDbState.Error(failure)
        loadStatus.value = PreviewLoadStatus.Failed
    }

    private suspend fun retire(handle: PreviewDbHandle) = withContext(NonCancellable) {
        handle.retireAndAwaitZeroLeases()
        handle.db.closeQuietly()
        deleteSqliteFiles(handle.file)
    }
}

private suspend fun readPublishedPayload(root: Path): Map<String, ByteArray>? {
    val pointer = root.resolve("current")
    if (Files.notExists(pointer, NOFOLLOW_LINKS)) return null
    require(Files.isDirectory(root, NOFOLLOW_LINKS)) { "Invalid preview directory." }
    val batch = readFile(pointer, BATCH_ID_BYTES.toLong()).decodeToString()
    require(BATCH_ID_FORMAT.matches(batch)) { "Invalid preview batch ID." }

    val inbox = root.resolve("inbox")
    val batchDir = inbox.resolve(batch)
    val dataDir = batchDir.resolve("data")
    require(listOf(inbox, batchDir, dataDir).all { Files.isDirectory(it, NOFOLLOW_LINKS) }) {
        "Preview data directory is missing or invalid."
    }
    Files.newDirectoryStream(dataDir).use { entries ->
        require(entries.all { "data/${it.fileName}" in REQUIRED_CONTENT_DATA_PATHS }) {
            "Preview folder includes an unexpected entry."
        }
    }
    var remaining = MAX_PAYLOAD_BYTES.toLong()
    return REQUIRED_CONTENT_DATA_PATHS.associateWith { name ->
        currentCoroutineContext().ensureActive()
        readFile(batchDir.resolve(name), remaining).also { remaining -= it.size }
    }
}

private fun readFile(path: Path, limit: Long): ByteArray {
    require(Files.isRegularFile(path, NOFOLLOW_LINKS)) { "Missing or invalid preview file: ${path.fileName}." }
    val size = Files.size(path)
    require(size in 1..limit) { "Preview file is empty or too large: ${path.fileName}." }
    return DataInputStream(Files.newInputStream(path, NOFOLLOW_LINKS)).use { input ->
        val bytes = ByteArray(size.toInt())
        input.readFully(bytes)
        require(input.read() == -1) { "Preview file grew during import: ${path.fileName}." }
        bytes
    }
}
