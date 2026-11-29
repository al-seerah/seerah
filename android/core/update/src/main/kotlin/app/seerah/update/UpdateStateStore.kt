package app.seerah.update

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.CharacterCodingException
import java.util.Base64
import kotlin.coroutines.CoroutineContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private const val STATE_VERSION = 1
private const val MAX_STATE_BYTES = 1024 * 1024

@Serializable
internal data class UpdateCheckTime(val bootCount: Int?, val elapsedMillis: Long, val wallMillis: Long)

@Serializable
internal data class AcceptedUpdate(
    val payload: String,
    val signature: String,
    val serial: Int,
    val keyId: String,
    val fingerprint: String,
    val checkedAt: UpdateCheckTime,
) {
    val signer: IndexSigner get() = IndexSigner(keyId, fingerprint)

    fun bytes(): IndexBytes = IndexBytes(Base64.getDecoder().decode(payload), Base64.getDecoder().decode(signature))

    companion object {
        fun from(index: VerifiedIndex, bytes: IndexBytes, time: UpdateCheckTime): AcceptedUpdate = AcceptedUpdate(
            payload = Base64.getEncoder().encodeToString(bytes.json),
            signature = Base64.getEncoder().encodeToString(bytes.signature),
            serial = index.serial,
            keyId = index.signer.id,
            fingerprint = index.signer.fingerprint,
            checkedAt = time,
        )
    }
}

@Serializable
internal data class SavedUpdateState(
    val version: Int = STATE_VERSION,
    val accepted: AcceptedUpdate? = null,
    val transfer: TransferPlan? = null,
)

internal class UnsupportedUpdateStateVersion : RuntimeException()

internal fun createUpdateStateStore(file: File, context: CoroutineContext): DataStore<SavedUpdateState> =
    DataStore.Builder(
        storage = FileStorage(serializer = UpdateStateSerializer, produceFile = { file }),
        context = context,
    ).build()

internal object UpdateStateSerializer : Serializer<SavedUpdateState> {
    override val defaultValue = SavedUpdateState()
    private val json = Json { encodeDefaults = true }

    override suspend fun readFrom(input: InputStream): SavedUpdateState {
        val raw = input.readBounded(MAX_STATE_BYTES)
            ?: throw CorruptionException("Update state exceeds its byte limit.")
        try {
            val root = json.parseToJsonElement(raw.decodeToString(throwOnInvalidSequence = true)) as? JsonObject
                ?: error("Expected an update state object.")
            val version = root["version"] as? JsonPrimitive
            require(version != null && !version.isString && version.content.matches(Regex("[1-9][0-9]*")))
            if (version.content != STATE_VERSION.toString()) throw UnsupportedUpdateStateVersion()
            val state = json.decodeFromJsonElement(SavedUpdateState.serializer(), root)
            state.accepted?.validate()
            state.transfer?.let { plan ->
                plan.approved.validate()
                require(TRANSFER_ID.matches(plan.id) && TRANSFER_ID.matches(plan.attempt))
                require(SHA256_HEX.matches(plan.offer))
                require(plan.kinds.isNotEmpty() && plan.kinds.distinct() == plan.kinds)
                require(plan.kinds.all { it == "content" || it == "map" })
                require(plan.totalBytes in 1..(2L * Int.MAX_VALUE))
                require(plan.partial == null || PART_NAME.matches(plan.partial.fileName))
            }
            return state
        } catch (exception: CharacterCodingException) {
            throw CorruptionException("Update state contains malformed UTF-8.", exception)
        } catch (exception: IllegalArgumentException) {
            throw CorruptionException("Update state contains invalid data.", exception)
        } catch (exception: IllegalStateException) {
            throw CorruptionException("Update state contains invalid data.", exception)
        }
    }

    private fun AcceptedUpdate.validate() {
        require(serial > 0 && keyId.matches(Regex("[a-z0-9][a-z0-9-]{0,63}")))
        require(SHA256_HEX.matches(fingerprint))
        require(checkedAt.elapsedMillis >= 0)
        require(checkedAt.bootCount == null || checkedAt.bootCount >= 0)
        val raw = bytes()
        require(raw.json.size in 1..MAX_INDEX_BYTES && raw.signature.size == INDEX_SIGNATURE_BYTES)
    }

    override suspend fun writeTo(t: SavedUpdateState, output: OutputStream) {
        val bytes = json.encodeToString(SavedUpdateState.serializer(), t).encodeToByteArray()
        if (bytes.size > MAX_STATE_BYTES) throw IOException("Update state exceeds its byte limit.")
        output.write(bytes)
    }
}

/** Reads at most one byte beyond the limit, returning null for an overlong stream. */
internal fun InputStream.readBounded(maximum: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    while (true) {
        val count = read(buffer, 0, minOf(buffer.size, maximum - output.size() + 1))
        if (count < 0) return output.toByteArray()
        if (count > maximum - output.size()) return null
        output.write(buffer, 0, count)
    }
}
