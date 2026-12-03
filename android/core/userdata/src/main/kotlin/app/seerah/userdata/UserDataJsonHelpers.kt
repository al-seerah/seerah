package app.seerah.userdata

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.FileStorage
import androidx.datastore.core.Serializer
import java.io.File
import java.io.IOException
import java.nio.charset.CharacterCodingException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal const val CURRENT_USER_DATA_VERSION = 1
private val JSON_INTEGER = Regex("-?(0|[1-9][0-9]*)")

internal class UnsupportedSessionVersion(val version: Int) : RuntimeException()

internal fun <T> createJsonDataStore(file: File, context: CoroutineContext, serializer: Serializer<T>): DataStore<T> =
    DataStore.Builder(
        storage = FileStorage(serializer = serializer, produceFile = { file }),
        context = context,
    ).build()

internal fun <T, R> observeStoreResults(
    store: DataStore<T>,
    onSuccess: (T) -> R,
    onFailure: (Throwable) -> R,
): Flow<R> = store.data.map(onSuccess).catch { emit(onFailure(it)) }

internal suspend fun <T, R> updateStoreTransaction(
    store: DataStore<T>,
    transform: (T) -> T,
    onSuccess: (T) -> R,
    onFailure: (Throwable) -> R,
): R = try {
    onSuccess(
        store.updateData { current ->
            try {
                transform(current)
            } catch (exception: IOException) {
                throw TransformIoException(exception)
            }
        },
    )
} catch (exception: TransformIoException) {
    throw exception.original
} catch (exception: Exception) {
    onFailure(exception)
}

internal fun <R> mapStorageException(
    throwable: Throwable,
    unsupported: (Int) -> R,
    unreadable: () -> R,
    ioFailure: () -> R,
): R = when (throwable) {
    is UnsupportedSessionVersion -> unsupported(throwable.version)
    is CorruptionException -> unreadable()
    is IOException -> ioFailure()
    else -> throw throwable
}

internal inline fun <T> parseVersionedJsonObject(bytes: ByteArray, decodeV1: (JsonObject) -> T): T {
    try {
        val root = Json.parseToJsonElement(bytes.decodeToString(throwOnInvalidSequence = true)) as? JsonObject
            ?: throw IllegalArgumentException("Expected a JSON object.")
        val version = root.requiredInt("version")
        require(version > 0) { "Version must be positive." }
        if (version != CURRENT_USER_DATA_VERSION) throw UnsupportedSessionVersion(version)
        return decodeV1(root)
    } catch (exception: CharacterCodingException) {
        throw CorruptionException("User data file contains malformed UTF-8.", exception)
    } catch (exception: IllegalArgumentException) {
        throw CorruptionException("User data file contains invalid data.", exception)
    }
}

internal fun JsonObject.requireFields(vararg allowed: String) {
    require(keys.all { it in allowed }) { "Unexpected field in user data JSON." }
}

internal fun JsonObject.optionalValue(key: String): JsonElement? = this[key]?.takeUnless { it == JsonNull }

internal fun JsonObject.optionalObject(key: String): JsonObject? = optionalValue(key)?.let {
    it as? JsonObject ?: throw IllegalArgumentException("Expected an object in $key.")
}

internal fun JsonObject.optionalArray(key: String): JsonArray? = optionalValue(key)?.let {
    it as? JsonArray ?: throw IllegalArgumentException("Expected an array in $key.")
}

internal fun JsonObject.requiredString(key: String): String {
    val value = this[key] as? JsonPrimitive
    require(value != null && value.isString) { "Expected a string in $key." }
    return value.content
}

internal fun JsonObject.optionalString(key: String): String? = optionalValue(key)?.let {
    val value = it as? JsonPrimitive
    require(value != null && value.isString) { "Expected a string in $key." }
    value.content
}

internal fun JsonArray.requiredNonBlankStrings(key: String): Set<String> = mapTo(LinkedHashSet()) { element ->
    val primitive = element as? JsonPrimitive
    require(primitive != null && primitive.isString && primitive.content.isNotBlank()) {
        "Expected a non-blank string element in $key."
    }
    primitive.content
}

internal fun JsonObject.requiredInt(key: String): Int = this[key].asInt(key)

internal fun JsonElement?.asInt(key: String): Int {
    val value = this as? JsonPrimitive
    require(value != null && !value.isString && JSON_INTEGER.matches(value.content)) {
        "Expected an integer in $key."
    }
    return value.intOrNull ?: throw IllegalArgumentException("Integer in $key is out of range.")
}

private class TransformIoException(val original: IOException) : RuntimeException(original)
