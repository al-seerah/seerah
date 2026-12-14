package app.seerah.update

import app.seerah.content.Ed25519Verifier
import app.seerah.content.PackageKind
import app.seerah.content.TrustedPublicKey
import app.seerah.content.VerifyOutcome
import java.net.URI
import java.net.URISyntaxException
import java.nio.charset.CharacterCodingException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral

internal const val MAX_INDEX_BYTES = 256 * 1024
internal const val INDEX_SIGNATURE_BYTES = 64
internal val SHA256_HEX = Regex("[0-9a-f]{64}")

private const val MAX_PACKAGE_VERSION = 1_000_000
private val POSITIVE_INTEGER = Regex("[1-9][0-9]*")
private val UTC_TIMESTAMP = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")
private val UTC_TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'")
    .withResolverStyle(ResolverStyle.STRICT)
private val DOWNLOAD_URL = Regex("https://([a-z0-9.-]{1,253})(?::([0-9]{1,5}))?(/.*)")
private val DNS_LABEL = Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?")
private val IPV4_OCTET = Regex("0|[1-9][0-9]{0,2}")
private val ESCAPED_DOT = Regex("%2e", RegexOption.IGNORE_CASE)

internal class CheckFailed(val reason: UpdateCheckFailure) : RuntimeException()

internal data class IndexSigner(val id: String, val fingerprint: String) {
    fun isTrusted(keys: List<TrustedPublicKey>): Boolean = keys.any {
        it.keyId == id && it.publicKeySha256 == fingerprint
    }
}

internal data class IndexEntry(
    val kind: PackageKind,
    val version: Int,
    val minAppVersion: Int,
    val size: Long,
    val sha256: String,
    val urls: List<String>,
)

internal data class VerifiedIndex(val serial: Int, val signer: IndexSigner, val entries: List<IndexEntry>)

internal data class IndexBytes(val json: ByteArray, val signature: ByteArray)

internal class UpdateIndexParser(private val verifier: Ed25519Verifier, private val channel: UpdateChannel) {
    /** Verifies the bounded raw envelope before reading any JSON fields. */
    fun parse(bytes: IndexBytes): VerifiedIndex {
        if (bytes.json.size !in 1..MAX_INDEX_BYTES) throw CheckFailed(UpdateCheckFailure.INVALID_INDEX)
        if (bytes.signature.size != INDEX_SIGNATURE_BYTES) throw CheckFailed(UpdateCheckFailure.INDEX_SIGNATURE)
        val verified = verifier.verify(bytes.signature, bytes.json) as? VerifyOutcome.Verified
            ?: throw CheckFailed(UpdateCheckFailure.INDEX_SIGNATURE)
        val signer = IndexSigner(verified.verifiedKeyId, verified.verifiedPublicKeySha256)
        try {
            val root = StrictIndexJson(bytes.json.decodeToString(throwOnInvalidSequence = true)).parse() as? JsonObject
                ?: invalid()
            val format = root.integer("format")
            if (format != 1) throw CheckFailed(UpdateCheckFailure.UNSUPPORTED_FORMAT)
            if (root.string("channel") != channel.wireName || root.string("key_id") != signer.id) invalid()
            val created = root.string("created")
            if (!UTC_TIMESTAMP.matches(created) || LocalDateTime.parse(created, UTC_TIMESTAMP_FORMAT).year == 0) {
                invalid()
            }
            val entries = (root["packages"] as? JsonArray ?: invalid()).mapNotNull(::parseEntry)
            if (entries.map { it.kind }.toSet().size != entries.size) invalid()
            return VerifiedIndex(root.integer("serial"), signer, entries.sortedBy { it.kind.ordinal })
        } catch (_: IllegalArgumentException) {
            invalid()
        } catch (_: CharacterCodingException) {
            invalid()
        } catch (_: DateTimeParseException) {
            invalid()
        }
    }

    private fun parseEntry(value: JsonElement): IndexEntry? {
        val entry = value as? JsonObject ?: invalid()
        val kindName = entry.string("kind")
        val kind = PackageKind.entries.firstOrNull { it.wireName == kindName } ?: return null
        val urls = (entry["urls"] as? JsonArray ?: invalid()).map { item ->
            val url = item.stringValue()
            validateDownloadUrl(url)
            url
        }
        if (urls.isEmpty() || urls.toSet().size != urls.size) invalid()
        val digest = entry.string("sha256")
        if (!SHA256_HEX.matches(digest)) invalid()
        return IndexEntry(
            kind,
            entry.integer("version", MAX_PACKAGE_VERSION),
            entry.integer("min_app_version"),
            entry.integer("size").toLong(),
            digest,
            urls,
        )
    }
}

private fun validateDownloadUrl(url: String) {
    if (url.any { it !in '!'..'~' || it == '?' || it == '#' }) invalid()
    val (hostname, port, path) = DOWNLOAD_URL.matchEntire(url)?.destructured ?: invalid()
    try {
        URI(url)
    } catch (_: URISyntaxException) {
        invalid()
    }
    val labels = hostname.split('.')
    if (!labels.all(DNS_LABEL::matches)) invalid()
    if (labels.last().all { it in '0'..'9' } &&
        (labels.size != 4 || labels.any { !IPV4_OCTET.matches(it) || it.toInt() > 255 })
    ) {
        invalid()
    }
    if (port.isNotEmpty() && port.toInt() !in 1..65535) invalid()
    if (path.split('/').any { segment -> ESCAPED_DOT.replace(segment, ".") in listOf(".", "..") }) invalid()
}

private fun JsonElement?.stringValue(): String {
    val value = this as? JsonPrimitive ?: invalid()
    if (!value.isString) invalid()
    return value.content
}

private fun JsonObject.string(field: String): String = this[field].stringValue()

private fun JsonObject.integer(field: String, maximum: Int = Int.MAX_VALUE): Int {
    val value = this[field] as? JsonPrimitive ?: invalid()
    if (value.isString || !POSITIVE_INTEGER.matches(value.content)) invalid()
    return value.content.toIntOrNull()?.takeIf { it <= maximum } ?: invalid()
}

private fun invalid(): Nothing = throw CheckFailed(UpdateCheckFailure.INVALID_INDEX)

/**
 * The default JSON tree reader merges duplicate names. Read the signed wire tree while
 * preserving number tokens and checking decoded member names before constructing each object.
 */
@OptIn(ExperimentalSerializationApi::class)
private class StrictIndexJson(private val text: String) {
    private var offset = 0
    private val number = Regex("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?")

    fun parse(): JsonElement {
        val value = value(0)
        whitespace()
        if (offset != text.length) invalid()
        return value
    }

    private fun value(depth: Int): JsonElement {
        whitespace()
        return when (peek()) {
            '{' -> objectValue(depth + 1)

            '[' -> arrayValue(depth + 1)

            '"' -> JsonPrimitive(string())

            't' -> literal("true", JsonPrimitive(true))

            'f' -> literal("false", JsonPrimitive(false))

            'n' -> literal("null", JsonNull)

            else -> {
                val token = number.matchAt(text, offset)?.value ?: invalid()
                offset += token.length
                JsonUnquotedLiteral(token)
            }
        }
    }

    private fun objectValue(depth: Int): JsonObject {
        if (depth > 32) invalid()
        offset++
        val entries = linkedMapOf<String, JsonElement>()
        if (!take('}')) {
            do {
                whitespace()
                val key = string()
                if (key in entries || !take(':')) invalid()
                entries[key] = value(depth)
            } while (take(','))
            if (!take('}')) invalid()
        }
        return JsonObject(entries)
    }

    private fun arrayValue(depth: Int): JsonArray {
        if (depth > 32) invalid()
        offset++
        val entries = mutableListOf<JsonElement>()
        if (!take(']')) {
            do {
                entries.add(value(depth))
            } while (take(','))
            if (!take(']')) invalid()
        }
        return JsonArray(entries)
    }

    private fun string(): String {
        val start = offset
        if (peek() != '"') invalid()
        offset++
        while (offset < text.length) {
            val character = text[offset++]
            when {
                character == '"' -> {
                    val decoded = Json.parseToJsonElement(text.substring(start, offset)).stringValue()
                    // Check the decoded UTF-16 string for an unpaired escaped surrogate.
                    val utf8 = decoded.encodeToByteArray(throwOnInvalidSequence = true)
                    check(utf8.size >= decoded.length)
                    return decoded
                }

                character == '\\' -> {
                    if (offset >= text.length || text[offset] !in "\"\\/bfnrtu") invalid()
                    offset++
                }

                character < ' ' -> invalid()
            }
        }
        invalid()
    }

    private fun literal(token: String, json: JsonElement): JsonElement {
        if (!text.startsWith(token, offset)) invalid()
        offset += token.length
        return json
    }

    private fun take(character: Char): Boolean {
        whitespace()
        if (peek() != character) return false
        offset++
        return true
    }

    private fun peek(): Char? = text.getOrNull(offset)

    private fun whitespace() {
        while (offset < text.length && text[offset] in " \t\n\r") offset++
    }
}
