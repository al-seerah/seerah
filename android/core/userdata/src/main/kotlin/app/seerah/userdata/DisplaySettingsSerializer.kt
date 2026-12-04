package app.seerah.userdata

import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object DisplaySettingsSerializer : Serializer<DisplaySettings> {
    override val defaultValue = DisplaySettings()

    override suspend fun readFrom(input: InputStream): DisplaySettings =
        parseVersionedJsonObject(input.readBytes()) { root ->
            root.requireFields("version", "readerTextSize")
            val sizeName = root.optionalString("readerTextSize")
            val size = if (sizeName == null) {
                ReaderTextSize.MEDIUM
            } else {
                ReaderTextSize.entries.firstOrNull { it.wireName == sizeName }
                    ?: throw IllegalArgumentException("Unknown readerTextSize '$sizeName'.")
            }
            DisplaySettings(readerTextSize = size)
        }

    override suspend fun writeTo(t: DisplaySettings, output: OutputStream) {
        val root = buildJsonObject {
            put("version", CURRENT_USER_DATA_VERSION)
            put("readerTextSize", t.readerTextSize.wireName)
        }
        output.write(root.toString().encodeToByteArray())
    }
}
