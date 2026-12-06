package app.seerah.di

import app.seerah.analytics.TelemetryMetadataProvider
import app.seerah.settings.FeedbackCategory
import app.seerah.settings.FeedbackGateway
import app.seerah.settings.FeedbackSubmission
import app.seerah.settings.FeedbackSubmitResult
import app.seerah.telemetry.TelemetryEndpointConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

private const val FEEDBACK_TIMEOUT_SECONDS = 20L
private const val FEEDBACK_USER_AGENT = "Seerah-Telemetry/1"
private val FEEDBACK_JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

@Serializable
internal data class FeedbackWireDto(
    @SerialName("schema_version") val schemaVersion: Int = 1,
    @SerialName("submission_id") val submissionId: String,
    @SerialName("category") val category: FeedbackCategory?,
    @SerialName("message") val message: String,
    @SerialName("app_version") val appVersion: String,
    @SerialName("app_version_code") val appVersionCode: Int,
    @SerialName("content_version") val contentVersion: Int?,
    @SerialName("map_version") val mapVersion: Int?,
)

/**
 * Signed-build implementation of [FeedbackGateway] posting `POST /v1/<channel>/feedback` over
 * the shared hardened `@TelemetryConnection` [OkHttpClient] with `20 s` timeouts.
 */
internal class OkHttpFeedbackGateway(
    baseClient: OkHttpClient,
    private val config: TelemetryEndpointConfig,
    private val metadataProvider: TelemetryMetadataProvider,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : FeedbackGateway {

    override val isSupported: Boolean = true

    internal val client: OkHttpClient = baseClient.newBuilder()
        .connectTimeout(FEEDBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(FEEDBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(FEEDBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    @OptIn(ExperimentalSerializationApi::class)
    private val wireJson = Json {
        encodeDefaults = true
        explicitNulls = true
    }

    override suspend fun submit(submission: FeedbackSubmission): FeedbackSubmitResult = withContext(ioDispatcher) {
        val body = wireJson.encodeToString(
            FeedbackWireDto(
                submissionId = submission.submissionId,
                category = submission.category,
                message = submission.message,
                appVersion = config.appVersion,
                appVersionCode = config.appVersionCode,
                contentVersion = metadataProvider.currentContentVersion(),
                mapVersion = metadataProvider.currentMapVersion(),
            ),
        )
        val request = Request.Builder()
            .url("${config.baseUrl}feedback")
            .header("User-Agent", FEEDBACK_USER_AGENT)
            .post(body.toRequestBody(FEEDBACK_JSON_MEDIA_TYPE))
            .build()
        try {
            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200, 201 -> FeedbackSubmitResult.Sent
                    400, 413, 415, 422 -> FeedbackSubmitResult.ValidationError
                    429 -> FeedbackSubmitResult.RateLimited
                    else -> FeedbackSubmitResult.ServerError
                }
            }
        } catch (_: IOException) {
            FeedbackSubmitResult.NetworkError
        }
    }
}
