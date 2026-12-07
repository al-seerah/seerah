package app.seerah.telemetry

import app.seerah.analytics.TelemetryFormFactor
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.Call
import okhttp3.CookieJar
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal const val TELEMETRY_USER_AGENT = "Seerah-Telemetry/1"
internal const val MAX_BATCH_SIZE = 50
private const val TIMEOUT_SECONDS = 15L
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

internal sealed interface UploadOutcome {
    data object Accepted : UploadOutcome
    data object PermanentClientError : UploadOutcome
    data class RetryableError(val retryAfterSeconds: Long? = null) : UploadOutcome
}

@Serializable
internal data class AnalyticsBatchWireDto(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("install_id") val installId: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("app_version_code") val appVersionCode: Int,
    @SerialName("content_version") val contentVersion: Int?,
    @SerialName("form_factor") val formFactor: TelemetryFormFactor,
    @SerialName("events") val events: List<AnalyticsEventWireDto>,
)

@Serializable
internal data class AnalyticsEventWireDto(
    @SerialName("record_id") val recordId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("client_ts_utc") val clientTsUtc: Long,
    @SerialName("type") val type: String,
    @SerialName("payload") val payload: JsonObject,
)

internal fun buildHardenedTelemetryOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    .followRedirects(false)
    .followSslRedirects(false)
    .cookieJar(CookieJar.NO_COOKIES)
    .build()

internal class OkHttpAnalyticsUploader(private val client: OkHttpClient, private val config: TelemetryEndpointConfig) {
    @OptIn(ExperimentalSerializationApi::class)
    private val wireJson = Json {
        encodeDefaults = true
        explicitNulls = true
    }

    fun uploadBatch(
        installId: String,
        contentVersion: Int?,
        formFactor: TelemetryFormFactor,
        events: List<BufferedAnalyticsEvent>,
        onCallStarted: (Call) -> Unit = {},
    ): UploadOutcome {
        require(events.isNotEmpty() && events.size <= MAX_BATCH_SIZE)
        val wireEvents = events.map { buffered ->
            AnalyticsEventWireDto(
                recordId = buffered.recordId,
                sessionId = buffered.sessionId,
                clientTsUtc = buffered.clientTsUtc,
                type = buffered.type,
                payload = wireJson.parseToJsonElement(buffered.payloadJson).jsonObject,
            )
        }
        val payload = wireJson.encodeToString(
            AnalyticsBatchWireDto(
                installId = installId,
                appVersion = config.appVersion,
                appVersionCode = config.appVersionCode,
                contentVersion = contentVersion,
                formFactor = formFactor,
                events = wireEvents,
            ),
        )
        val request = Request.Builder()
            .url("${config.baseUrl}analytics")
            .header("User-Agent", TELEMETRY_USER_AGENT)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val call = client.newCall(request)
        onCallStarted(call)
        return try {
            call.execute().use { response ->
                when (val code = response.code) {
                    in 200..299 -> UploadOutcome.Accepted

                    400, 404, 413, 415, 422 -> UploadOutcome.PermanentClientError

                    429 -> UploadOutcome.RetryableError(
                        retryAfterSeconds = response.header("Retry-After")?.toLongOrNull(),
                    )

                    408, in 500..599 -> UploadOutcome.RetryableError()

                    else -> if (code in 401..499) UploadOutcome.PermanentClientError else UploadOutcome.RetryableError()
                }
            }
        } catch (_: IOException) {
            UploadOutcome.RetryableError()
        }
    }
}
