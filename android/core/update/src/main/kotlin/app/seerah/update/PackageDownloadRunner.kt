package app.seerah.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal fun interface PackageSource {
    suspend fun copy(url: String, offset: Long, consume: (PackageResponse) -> Unit)
}

internal data class PackageResponse(
    val status: Int,
    val encoding: String?,
    val contentRange: String?,
    val contentLength: String?,
    val body: InputStream,
)

internal class TransferProblem(val failure: TransferFailure, val neededBytes: Long? = null) : RuntimeException()

/** Downloads one signed archive at a time and leaves a complete verified file for installation. */
internal class PackageDownloadRunner(private val availableBytes: (File) -> Long) {
    suspend fun download(
        entry: IndexEntry,
        file: File,
        source: PackageSource,
        previousMirror: String?,
        selectMirror: suspend (String) -> Unit,
        progress: (Long) -> Unit,
    ) {
        val firstMirror = previousMirror?.takeIf(entry.urls::contains)
        val mirrors = listOfNotNull(firstMirror) + entry.urls.filter { it != firstMirror }
        var lastFailure: TransferFailure = TransferFailure.NETWORK
        for (mirror in mirrors) {
            selectMirror(mirror)
            if (file.length() > entry.size) file.remove()
            val initial = file.length()
            if (initial < entry.size) {
                if (availableBytes(requireNotNull(file.parentFile)) < entry.size - initial) {
                    throw TransferProblem(
                        TransferFailure.STORAGE,
                        neededBytes = (entry.size - initial).coerceAtLeast(1L),
                    )
                }
                try {
                    requestWithRangeRestart(source, mirror, entry, file, progress)
                } catch (_: IOException) {
                    lastFailure = TransferFailure.NETWORK
                    if (file.length() > initial || mirror == mirrors.last()) throw TransferProblem(lastFailure)
                    continue
                } catch (problem: TransferProblem) {
                    lastFailure = problem.failure
                    if (lastFailure == TransferFailure.STORAGE) throw problem
                    continue
                }
            }
            if (file.length() != entry.size) throw TransferProblem(TransferFailure.NETWORK)
            if (matchesDigest(file, entry)) return
            file.remove()
            lastFailure = TransferFailure.INTEGRITY
        }
        throw TransferProblem(lastFailure)
    }

    private suspend fun requestWithRangeRestart(
        source: PackageSource,
        mirror: String,
        entry: IndexEntry,
        file: File,
        progress: (Long) -> Unit,
    ) {
        val offset = file.length()
        try {
            request(source, mirror, entry, file, offset, progress)
        } catch (problem: TransferProblem) {
            if (problem.failure != TransferFailure.BAD_RANGE || offset == 0L) throw problem
            file.remove()
            progress(0)
            request(source, mirror, entry, file, 0, progress)
        }
    }

    private suspend fun request(
        source: PackageSource,
        mirror: String,
        entry: IndexEntry,
        file: File,
        offset: Long,
        progress: (Long) -> Unit,
    ) {
        source.copy(mirror, offset) { response ->
            val append = when (response.status) {
                200 -> false

                206 -> {
                    val expected = "bytes $offset-${entry.size - 1}/${entry.size}"
                    if (offset == 0L || response.contentRange != expected) {
                        throw TransferProblem(TransferFailure.BAD_RANGE)
                    }
                    true
                }

                416 -> throw TransferProblem(TransferFailure.BAD_RANGE)

                408, 429, in 500..599 -> throw IOException("Temporary archive HTTP failure.")

                else -> throw TransferProblem(TransferFailure.HTTP)
            }
            val start = if (append) offset else 0L
            if (response.encoding?.equals("identity", ignoreCase = true) == false) {
                throw TransferProblem(TransferFailure.HTTP)
            }
            if (response.contentLength != null && response.contentLength.toLongOrNull() != entry.size - start) {
                throw TransferProblem(if (append) TransferFailure.BAD_RANGE else TransferFailure.HTTP)
            }
            writeBody(file, append, start, entry.size, response.body, progress)
        }
    }

    private fun writeBody(
        file: File,
        append: Boolean,
        start: Long,
        size: Long,
        body: InputStream,
        progress: (Long) -> Unit,
    ) {
        val stream = try {
            FileOutputStream(file, append)
        } catch (_: IOException) {
            throw TransferProblem(TransferFailure.STORAGE)
        }
        try {
            stream.use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var written = start
                progress(written)
                while (written < size) {
                    val count = body.read(buffer, 0, minOf(buffer.size.toLong(), size - written).toInt())
                    if (count < 0) throw IOException("Archive response ended early.")
                    try {
                        output.write(buffer, 0, count)
                    } catch (_: IOException) {
                        throw TransferProblem(TransferFailure.STORAGE)
                    }
                    written += count
                    progress(written)
                }
                if (body.read() != -1) throw TransferProblem(TransferFailure.INTEGRITY)
                try {
                    output.fd.sync()
                } catch (_: IOException) {
                    throw TransferProblem(TransferFailure.STORAGE)
                }
            }
        } catch (problem: TransferProblem) {
            if (problem.failure == TransferFailure.INTEGRITY) file.remove()
            throw problem
        }
    }

    private suspend fun matchesDigest(file: File, entry: IndexEntry): Boolean = try {
        val context = currentCoroutineContext()
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var count = input.read(buffer)
            while (count >= 0) {
                context.ensureActive()
                digest.update(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        digest.digest().toHexString() == entry.sha256
    } catch (_: IOException) {
        throw TransferProblem(TransferFailure.STORAGE)
    }
}

internal fun File.remove() {
    if (!delete() && exists()) throw TransferProblem(TransferFailure.STORAGE)
}
