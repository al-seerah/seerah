package app.seerah.update

import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

internal fun interface UpdateIndexSource {
    suspend fun fetch(): IndexBytes
}

private const val MAX_REDIRECTS = 5
private const val FILE_TIMEOUT_MILLIS = 60_000L

internal class UpdateHttpClient(config: UpdateConfig, builder: OkHttpClient.Builder = OkHttpClient.Builder()) :
    UpdateIndexSource {
    private val origin = config.indexBaseUrl.toHttpUrl().also {
        require(safeIndexAddress(it, config.indexBaseUrl) && it.encodedPath.endsWith('/')) {
            "Update index base must be an HTTPS directory without credentials, query or fragment."
        }
    }

    private val client = builder
        .cache(null)
        .cookieJar(CookieJar.NO_COOKIES)
        .authenticator(Authenticator.NONE)
        .proxyAuthenticator(Authenticator.NONE)
        .followRedirects(false)
        .followSslRedirects(false)
        .retryOnConnectionFailure(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(FILE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun fetch(): IndexBytes = IndexBytes(
        json = fetchFile("index.json", MAX_INDEX_BYTES),
        signature = fetchFile("index.sig", INDEX_SIGNATURE_BYTES),
    )

    private suspend fun fetchFile(name: String, maximum: Int): ByteArray =
        withTimeoutOrNull(FILE_TIMEOUT_MILLIS) { fetchWithinDeadline(name, maximum) }
            ?: throw IOException("Update index request timed out.")

    private suspend fun fetchWithinDeadline(name: String, maximum: Int): ByteArray {
        var url = requireNotNull(origin.resolve(name))
        repeat(MAX_REDIRECTS + 1) { hop ->
            when (val reply = request(url, maximum)) {
                is IndexReply.Body -> return reply.bytes

                is IndexReply.Redirect -> {
                    val target = url.resolve(reply.location)
                    if (hop == MAX_REDIRECTS || target == null || !safeIndexAddress(target, reply.location) ||
                        target.host != origin.host || target.port != origin.port
                    ) {
                        throw IOException("Invalid redirect for the update index.")
                    }
                    url = target
                }
            }
        }
        error("Unreachable after redirect limit.")
    }

    private suspend fun request(url: HttpUrl, maximum: Int): IndexReply = suspendCancellableCoroutine { continuation ->
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Seerah-Update/1")
            .header("Accept-Encoding", "identity")
            .build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                try {
                    val reply = response.use { readReply(it, maximum) }
                    continuation.resume(reply)
                } catch (exception: IOException) {
                    continuation.resumeWithException(exception)
                } catch (exception: CheckFailed) {
                    continuation.resumeWithException(exception)
                }
            }
        })
    }

    private fun readReply(response: Response, maximum: Int): IndexReply {
        if (response.code in REDIRECT_CODES) {
            return IndexReply.Redirect(response.header("Location") ?: throw IOException("Missing redirect address."))
        }
        if (response.code != 200 || !response.header("Content-Encoding", "identity").equals("identity", true)) {
            throw IOException("Update index requires a complete HTTP 200 identity response.")
        }
        val bytes = requireNotNull(response.body).byteStream().readBounded(maximum) ?: throw CheckFailed(
            if (maximum == INDEX_SIGNATURE_BYTES) {
                UpdateCheckFailure.INDEX_SIGNATURE
            } else {
                UpdateCheckFailure.INVALID_INDEX
            },
        )
        return IndexReply.Body(bytes)
    }

    private sealed interface IndexReply {
        data class Body(val bytes: ByteArray) : IndexReply
        data class Redirect(val location: String) : IndexReply
    }

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        fun safeIndexAddress(url: HttpUrl, raw: String): Boolean = try {
            url.isHttps && url.encodedQuery == null && url.encodedFragment == null &&
                raw.none { it <= ' ' || it == '\\' || it == '\u007f' } && URI(raw).rawUserInfo == null
        } catch (_: URISyntaxException) {
            false
        }
    }
}
