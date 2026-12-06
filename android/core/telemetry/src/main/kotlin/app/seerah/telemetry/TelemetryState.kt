package app.seerah.telemetry

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.CoroutineContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal const val MAX_QUEUED_EVENTS = 500
internal const val MAX_QUEUE_BYTES = 256 * 1024

@Serializable
internal data class BufferedAnalyticsEvent(
    @SerialName("record_id") val recordId: String,
    @SerialName("session_id") val sessionId: String,
    @SerialName("client_ts_utc") val clientTsUtc: Long,
    @SerialName("type") val type: String,
    @SerialName("payload_json") val payloadJson: String,
)

@Serializable
internal data class ActiveSessionCheckpoint(
    @SerialName("session_id") val sessionId: String,
    @SerialName("last_ts_utc") val lastTsUtc: Long,
    @SerialName("explore_seconds") val exploreSeconds: Int,
    @SerialName("story_seconds") val storySeconds: Int,
)

@Serializable
internal data class PersistedAnalyticsState(
    @SerialName("version") val version: Int = 1,
    @SerialName("consent_enabled") val consentEnabled: Boolean = false,
    @SerialName("install_id") val installId: String? = null,
    @SerialName("pending_events") val pendingEvents: List<BufferedAnalyticsEvent> = emptyList(),
    @SerialName("active_checkpoint") val activeCheckpoint: ActiveSessionCheckpoint? = null,
    @SerialName("last_flush_wall_ms") val lastFlushWallMs: Long = 0L,
    @SerialName("consecutive_failures") val consecutiveFailures: Int = 0,
    @SerialName("next_allowed_retry_wall_ms") val nextAllowedRetryWallMs: Long = 0L,
)

internal object PersistedAnalyticsStateSerializer : Serializer<PersistedAnalyticsState> {
    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    override val defaultValue: PersistedAnalyticsState = PersistedAnalyticsState()

    override suspend fun readFrom(input: InputStream): PersistedAnalyticsState {
        val raw = input.readBytes()
        if (raw.isEmpty()) return defaultValue
        return try {
            val decoded = json.decodeFromString<PersistedAnalyticsState>(
                raw.decodeToString(throwOnInvalidSequence = true),
            )
            if (decoded.version != 1) defaultValue else decoded
        } catch (exception: SerializationException) {
            throw CorruptionException("Corrupt analytics state file.", exception)
        } catch (exception: CharacterCodingException) {
            throw CorruptionException("Corrupt UTF-8 in analytics state.", exception)
        }
    }

    override suspend fun writeTo(t: PersistedAnalyticsState, output: OutputStream) {
        output.write(json.encodeToString(t).encodeToByteArray())
    }
}

internal fun createAnalyticsStateStore(file: File, context: CoroutineContext): DataStore<PersistedAnalyticsState> =
    DataStore.Builder(
        storage = FileStorage(serializer = PersistedAnalyticsStateSerializer, produceFile = { file }),
        context = context,
    ).setCorruptionHandler(
        ReplaceFileCorruptionHandler { PersistedAnalyticsState() },
    ).build()

internal fun appendBoundedEvent(
    existing: List<BufferedAnalyticsEvent>,
    incoming: BufferedAnalyticsEvent,
    maxEvents: Int = MAX_QUEUED_EVENTS,
    maxBytes: Int = MAX_QUEUE_BYTES,
): List<BufferedAnalyticsEvent> {
    val updated = ArrayList<BufferedAnalyticsEvent>(existing.size + 1)
    updated.addAll(existing)
    updated.add(incoming)

    while (updated.size > maxEvents && updated.isNotEmpty()) {
        updated.removeAt(0)
    }

    // Fast path avoids encoding small queues on every tap; verify exact UTF-8 size whenever close to the limit.
    while (updated.isNotEmpty() && estimateQueueBytes(updated) > (maxBytes * 3) / 4) {
        val actualBytes = Json.encodeToString(updated).encodeToByteArray().size
        if (actualBytes <= maxBytes) break
        updated.removeAt(0)
    }
    return updated
}

private fun estimateQueueBytes(events: List<BufferedAnalyticsEvent>): Int {
    var total = 2
    for (event in events) {
        total += 160 + event.payloadJson.length
    }
    return total
}
