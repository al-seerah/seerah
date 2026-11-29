package app.seerah.update

import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal class UpdatePackageTransport(private val client: OkHttpClient) : PackageSource {
    override suspend fun copy(url: String, offset: Long, consume: (PackageResponse) -> Unit) {
        var endpoint = url.toHttpUrlOrNull()?.takeIf { isSafeUpdateUrl(it, url) }
            ?: throw TransferProblem(TransferFailure.HTTP)
        repeat(MAX_UPDATE_REDIRECTS + 1) { hop ->
            val request = updateRequest(endpoint).apply {
                if (offset > 0) header("Range", "bytes=$offset-")
            }.build()
            val location = request(request, consume) ?: return
            val next = endpoint.resolve(location)
            if (hop == MAX_UPDATE_REDIRECTS || next == null || !isSafeUpdateUrl(next, location)) {
                throw TransferProblem(TransferFailure.HTTP)
            }
            endpoint = next
        }
    }

    /**
     * Wait for the response callback to release the file after cancellation. The
     * transfer owner can then safely remove it or let a new attempt append to it.
     */
    private suspend fun request(request: Request, consume: (PackageResponse) -> Unit): String? {
        val closed = CompletableDeferred<Result<String?>>()
        val call = client.newCall(request)
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                closed.complete(Result.failure(e))
            }

            override fun onResponse(call: Call, response: Response) {
                closed.complete(
                    runCatching {
                        response.use {
                            if (it.code in UPDATE_REDIRECT_CODES) {
                                it.header("Location") ?: throw TransferProblem(TransferFailure.HTTP)
                            } else {
                                val body = requireNotNull(it.body).byteStream()
                                consume(
                                    PackageResponse(
                                        it.code,
                                        it.header("Content-Encoding"),
                                        it.header("Content-Range"),
                                        it.header("Content-Length"),
                                        body,
                                    ),
                                )
                                null
                            }
                        }
                    },
                )
            }
        })
        try {
            return closed.await().getOrThrow()
        } finally {
            call.cancel()
            withContext(NonCancellable) { closed.join() }
        }
    }
}

internal const val MAX_UPDATE_REDIRECTS = 5
internal val UPDATE_REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

internal fun updateRequest(url: HttpUrl): Request.Builder = Request.Builder()
    .url(url)
    .header("User-Agent", "Seerah-Update/1")
    .header("Accept-Encoding", "identity")

internal fun isSafeUpdateUrl(url: HttpUrl, raw: String): Boolean = try {
    url.isHttps && url.encodedFragment == null &&
        raw.none { it <= ' ' || it == '\\' || it == '\u007f' } && URI(raw).rawUserInfo == null
} catch (_: URISyntaxException) {
    false
}
