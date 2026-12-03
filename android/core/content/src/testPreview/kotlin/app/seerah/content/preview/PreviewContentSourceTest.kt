package app.seerah.content.preview

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.content.ActiveDbState
import app.seerah.content.ContentLookupResult
import app.seerah.content.DefaultContentRepository
import app.seerah.content.db.AndroidContentDatabaseOpener
import app.seerah.content.db.ContentDatabaseOpener
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PreviewContentSourceTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var root: File
    private lateinit var opener: AndroidContentDatabaseOpener
    private lateinit var source: PreviewContentSource

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        root = Files.createTempDirectory(context.cacheDir.toPath(), "preview-test-").toFile()
        opener = AndroidContentDatabaseOpener(context)
        source = PreviewContentSource({ root }, opener, scope)
    }

    @After
    fun cleanup(): Unit = runBlocking {
        scope.coroutineContext[Job]?.cancelAndJoin()
        (source.activeState.value as? ActiveDbState.Ready)?.handle?.db?.close()
        root.deleteRecursively()
    }

    @Test
    fun `empty inbox then compiled example becomes readable and same version reloads`(): Unit = runBlocking {
        source.start()
        awaitState { it is ActiveDbState.NotInstalled }
        awaitImportFinished()
        publish(BATCH_ONE)
        source.reload()
        val first = assertIs<ActiveDbState.Ready>(awaitState { it is ActiveDbState.Ready })
        val repository = DefaultContentRepository(source, Dispatchers.IO, scope)
        withTimeout(TIMEOUT) {
            val detail = assertIs<ContentLookupResult.Found<*>>(
                repository.observeEventDetail("example-first-event").first { it !is ContentLookupResult.Loading },
            )
            assertEquals(1L, detail.generation)
            val story = assertIs<ContentLookupResult.Found<*>>(
                repository.observeStory("example-story").first { it !is ContentLookupResult.Loading },
            )
            assertEquals(1L, story.generation)
            val storiesForEvent = assertIs<ContentLookupResult.Found<List<*>>>(
                repository.observeStoriesForEvent("example-first-event").first { it !is ContentLookupResult.Loading },
            )
            assertEquals(1L, storiesForEvent.generation)
            assertEquals(1, storiesForEvent.value.size)
        }

        publish(BATCH_TWO)
        assertTrue(first.handle.tryAcquireLease())
        try {
            source.reload()
            val second = assertIs<ActiveDbState.Ready>(
                awaitState { it is ActiveDbState.Ready && it.corpus.summary.generation == 2L },
            )
            assertEquals(first.corpus.summary.contentVersion, second.corpus.summary.contentVersion)
            assertNotSame(first.handle, second.handle)
            assertEquals(2, root.resolve("databases").listFiles().orEmpty().count { it.extension == "db" })
        } finally {
            first.handle.releaseLease()
        }
        withTimeout(TIMEOUT) { source.status.first { it == PreviewLoadStatus.Loaded } }
        assertEquals(1, root.resolve("databases").listFiles().orEmpty().count { it.extension == "db" })
    }

    @Test
    fun `invalid reload keeps the previous content`(): Unit = runBlocking {
        publish(BATCH_ONE)
        source.start()
        val loaded = assertIs<ActiveDbState.Ready>(awaitState { it is ActiveDbState.Ready })
        awaitImportFinished()
        publish(BATCH_TWO).resolve("meta.json").writeText("{")
        source.reload()

        awaitFailure()
        assertEquals(loaded, source.activeState.value)
        assertTrue(loaded.handle.tryAcquireLease())
        loaded.handle.releaseLease()
    }

    @Test
    fun `missing file is rejected and retry recovers once fixed`(): Unit = runBlocking {
        publish(BATCH_ONE).resolve("texts.json").delete()
        val repository = DefaultContentRepository(source, Dispatchers.IO, scope)
        source.start()
        awaitFailure()
        assertIs<ActiveDbState.Error>(source.activeState.value)

        publish(BATCH_TWO)
        repository.retry()
        val ready = assertIs<ActiveDbState.Ready>(awaitState { it is ActiveDbState.Ready })
        assertEquals(1L, ready.generation)
    }

    @Test
    fun `oversized file is rejected before allocation`(): Unit = runBlocking {
        val meta = publish(BATCH_ONE).resolve("meta.json")
        RandomAccessFile(meta, "rw").use { it.setLength(33L * 1024 * 1024) }
        source.start()
        awaitFailure()
        assertIs<ActiveDbState.Error>(source.activeState.value)
    }

    @Test
    fun `invalid batch ID is rejected`(): Unit = runBlocking {
        root.resolve("current").writeText("../outside")
        source.start()
        awaitFailure()
        assertIs<ActiveDbState.Error>(source.activeState.value)
    }

    @Test
    fun `linked preview file is rejected`(): Unit = runBlocking {
        val data = publish(BATCH_ONE)
        val meta = data.resolve("meta.json")
        val replacement = meta.copyTo(root.resolve("original.json"))
        assertTrue(meta.delete())
        Files.createSymbolicLink(meta.toPath(), replacement.toPath())
        source.start()
        awaitFailure()
        assertIs<ActiveDbState.Error>(source.activeState.value)
    }

    @Test
    fun `cancellation removes the unfinished database`(): Unit = runBlocking {
        publish(BATCH_ONE)
        val cancelOpening = ContentDatabaseOpener { file ->
            opener.open(file).also { scope.coroutineContext.cancelChildren() }
        }
        source = PreviewContentSource({ root }, cancelOpening, scope)
        source.start()
        awaitImportFinished()
        assertEquals(ActiveDbState.Loading, source.activeState.value)
        assertFalse(root.resolve("databases").listFiles().orEmpty().any())
    }

    private suspend fun awaitState(predicate: (ActiveDbState) -> Boolean) =
        withTimeout(TIMEOUT) { source.activeState.first(predicate) }

    private suspend fun awaitImportFinished() {
        val job = checkNotNull(scope.coroutineContext[Job])
        withTimeout(TIMEOUT) { job.children.toList().forEach { it.join() } }
    }

    private suspend fun awaitFailure() {
        withTimeout(TIMEOUT) { source.status.first { it == PreviewLoadStatus.Failed } }
    }

    private fun publish(batch: String): File {
        val fixture = File(checkNotNull(System.getProperty("seerah.previewFixture")), "data")
        val data = root.resolve("inbox/$batch/data")
        assertTrue(fixture.isDirectory)
        assertTrue(fixture.copyRecursively(data))
        root.resolve("current").writeText(batch)
        return data
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val BATCH_ONE = "00000000000000000000000000000001"
        const val BATCH_TWO = "00000000000000000000000000000002"
    }
}
