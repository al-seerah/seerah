package app.seerah.userdata

import androidx.datastore.core.CorruptionException
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DisplaySettingsSerializerTest {
    @Test
    fun roundTripsAllReaderTextSizes() = runTest {
        for (size in ReaderTextSize.entries) {
            val settings = DisplaySettings(size)
            assertEquals(settings, decode(encode(settings)))
        }
    }

    @Test
    fun versionOnly_defaultsToMedium() = runTest {
        assertEquals(DisplaySettings(ReaderTextSize.MEDIUM), decode("""{"version":1}"""))
        assertEquals(DisplaySettings(ReaderTextSize.MEDIUM), decode("""{"version":1,"readerTextSize":null}"""))
    }

    @Test
    fun newerVersion_throwsUnsupportedSessionVersion() = runTest {
        val exc = assertFailsWith<UnsupportedSessionVersion> {
            decode("""{"version":2,"readerTextSize":"huge"}""")
        }
        assertEquals(2, exc.version)
    }

    @Test
    fun unknownFieldsOrInvalidValues_throwCorruptionException() = runTest {
        for (bad in listOf("", "{}", """{"version":1,"extra":1}""", """{"version":1,"readerTextSize":"invalid"}""")) {
            assertFailsWith<CorruptionException>(bad) { decode(bad) }
        }
    }

    private suspend fun encode(settings: DisplaySettings): String = ByteArrayOutputStream().use {
        DisplaySettingsSerializer.writeTo(settings, it)
        it.toByteArray().decodeToString()
    }

    private suspend fun decode(json: String): DisplaySettings =
        DisplaySettingsSerializer.readFrom(json.byteInputStream())
}
