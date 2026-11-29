package app.seerah.update

import androidx.datastore.core.CorruptionException
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UpdateStateStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun fileStorageReopensTheLastCompleteEnvelope() = runTest {
        val file = File(folder.root, "updates/test/state.json")
        val accepted = AcceptedUpdate.from(
            VerifiedIndex(3, IndexSigner("key-1", "0".repeat(64)), emptyList()),
            IndexBytes("{}".encodeToByteArray(), ByteArray(INDEX_SIGNATURE_BYTES)),
            UpdateCheckTime(1, 200, 1000),
        )
        val expected = SavedUpdateState(accepted = accepted)
        val writerJob = SupervisorJob()
        try {
            val store = createUpdateStateStore(file, writerJob + Dispatchers.IO)
            assertEquals(SavedUpdateState(), store.data.first())
            store.updateData { expected }
        } finally {
            writerJob.cancelAndJoin()
        }
        val readerJob = SupervisorJob()
        try {
            assertEquals(expected, createUpdateStateStore(file, readerJob + Dispatchers.IO).data.first())
        } finally {
            readerJob.cancelAndJoin()
        }
    }

    @Test
    fun newerOrBrokenStateIsPreservedAndRejectsUpdates() = runTest {
        val newer = """{"version":2,"accepted":null}"""
        val corrupt = """{"version":1,"accepted":"""
        for (raw in listOf(newer, corrupt)) {
            val file = folder.newFile().apply { writeText(raw) }
            val job = SupervisorJob()
            try {
                val store = createUpdateStateStore(file, job + Dispatchers.IO)
                if (raw == newer) {
                    assertFailsWith<UnsupportedUpdateStateVersion> { store.updateData { SavedUpdateState() } }
                } else {
                    assertFailsWith<CorruptionException> { store.updateData { SavedUpdateState() } }
                }
                assertEquals(raw, file.readText())
            } finally {
                job.cancelAndJoin()
            }
        }
    }
}
