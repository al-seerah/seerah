package app.seerah.telemetry

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TelemetryStateRingBufferTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `appendBoundedEvent evicts oldest when exceeding 500 events`() {
        var queue = emptyList<BufferedAnalyticsEvent>()
        repeat(505) { index ->
            queue = appendBoundedEvent(
                existing = queue,
                incoming = sampleEvent(id = "r-$index", payloadSize = 16),
            )
        }
        assertEquals(MAX_QUEUED_EVENTS, queue.size)
        assertEquals("r-5", queue.first().recordId)
        assertEquals("r-504", queue.last().recordId)
    }

    @Test
    fun `appendBoundedEvent evicts oldest when exceeding 256 KiB byte cap`() {
        var queue = emptyList<BufferedAnalyticsEvent>()
        repeat(40) { index ->
            queue = appendBoundedEvent(
                existing = queue,
                incoming = sampleEvent(id = "big-$index", payloadSize = 10_000),
            )
        }
        val encodedBytes = Json.encodeToString(queue).encodeToByteArray().size
        assertTrue(encodedBytes <= MAX_QUEUE_BYTES, "Expected <= $MAX_QUEUE_BYTES bytes, got $encodedBytes")
        assertTrue(queue.size < 40, "Expected oldest big events to be evicted")
        assertEquals("big-39", queue.last().recordId)
    }

    @Test
    fun `corrupt state file resets to default consent off and empty queue`() = runTest {
        val stateFile = File(tempFolder.root, "analytics/state.json")
        stateFile.parentFile?.mkdirs()
        stateFile.writeText("{not-valid-json")

        val store = createAnalyticsStateStore(stateFile, coroutineContext)
        val state = store.data.first()

        assertFalse(state.consentEnabled)
        assertEquals(null, state.installId)
        assertEquals(emptyList(), state.pendingEvents)
        assertEquals(null, state.activeCheckpoint)
    }

    @Test
    fun `invalid utf8 bytes in state file reset to default state`() = runTest {
        val stateFile = File(tempFolder.root, "analytics/bad_utf8.json")
        stateFile.parentFile?.mkdirs()
        stateFile.writeBytes(byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 0xFD.toByte()))

        val store = createAnalyticsStateStore(stateFile, coroutineContext)
        val state = store.data.first()

        assertFalse(state.consentEnabled)
        assertEquals(emptyList(), state.pendingEvents)
    }

    @Test
    fun `telemetry network policy blocks metered data saver and unvalidated networks`() {
        assertFalse(isUploadNetworkAllowed(validated = false, metered = false, restricted = false))
        assertFalse(isUploadNetworkAllowed(validated = true, metered = true, restricted = true))
        assertTrue(isUploadNetworkAllowed(validated = true, metered = false, restricted = true))
        assertTrue(isUploadNetworkAllowed(validated = true, metered = true, restricted = false))
    }

    @Test
    fun `telemetry state store lives under noBackupFilesDir analytics state json`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedFile = File(context.noBackupFilesDir, "analytics/state.json")
        expectedFile.parentFile?.deleteRecursively()

        val store = app.seerah.telemetry.di.TelemetryCoreModule.provideAnalyticsStateStore(context)
        store.updateData { it.copy(consentEnabled = true, installId = "install-1") }

        assertTrue(expectedFile.exists(), "Expected store at ${expectedFile.absolutePath}")
    }

    private fun sampleEvent(id: String, payloadSize: Int): BufferedAnalyticsEvent {
        val text = "x".repeat(payloadSize)
        return BufferedAnalyticsEvent(
            recordId = id,
            sessionId = "session-1",
            clientTsUtc = 1_700_000_000L,
            type = "event_opened",
            payloadJson = """{"event_id":"$text"}""",
        )
    }
}
