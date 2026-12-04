package app.seerah.userdata

import androidx.datastore.core.CorruptionException
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ReadingProgressSerializerTest {
    @Test
    fun roundTripsEmptyAndPopulatedProgress() = runTest {
        val empty = ReadingProgress()
        assertEquals("""{"version":1}""", encode(empty))
        assertEquals(empty, decode("""{"version":1}"""))

        val populated = ReadingProgress(
            openedEventIds = setOf("ev-b", "ev-a"),
            openedSituationsByEvent = mapOf("ev-a" to setOf("sit-2", "sit-1")),
            skippedPhaseIds = setOf("phase-1"),
        )
        assertEquals(populated, decode(encode(populated)))
    }

    @Test
    fun rejectsUnknownFieldsBlankIdsAndNewerVersions() = runTest {
        val newer = assertFailsWith<UnsupportedSessionVersion> {
            decode("""{"version":3,"openedEventIds":["a"]}""")
        }
        assertEquals(3, newer.version)

        for (
        bad in listOf(
            "",
            "{}",
            """{"version":1,"unknown":[]}""",
            """{"version":1,"openedEventIds":[""]}""",
            """{"version":1,"openedSituationsByEvent":{"ev":"not-array"}}""",
            """{"version":1,"skippedPhaseIds":["  "]}""",
        )
        ) {
            assertFailsWith<CorruptionException>(bad) { decode(bad) }
        }
    }

    private suspend fun encode(progress: ReadingProgress): String = ByteArrayOutputStream().use {
        ReadingProgressSerializer.writeTo(progress, it)
        it.toByteArray().decodeToString()
    }

    private suspend fun decode(json: String): ReadingProgress =
        ReadingProgressSerializer.readFrom(json.byteInputStream())
}
