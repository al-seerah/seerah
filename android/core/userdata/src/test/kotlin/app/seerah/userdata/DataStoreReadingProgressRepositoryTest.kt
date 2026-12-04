package app.seerah.userdata

import java.io.File
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreReadingProgressRepositoryTest {
    @get:Rule
    val directory = TemporaryFolder()

    @Test
    fun updatesAndPersistsProgressAcrossRestarts() = runTest {
        val file = File(directory.root, "reading-progress.json")
        val job1 = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo1 = DataStoreReadingProgressRepository(
            createReadingProgressStore(file, backgroundScope.coroutineContext + job1),
        )
        assertEquals(ReadingProgressResult.Success(ReadingProgress()), repo1.observeProgress().first())
        val updated = repo1.updateProgress {
            it.withOpenedEvent("ev-1").withOpenedSituation("ev-2", "sit-1").withPhaseSkipped("phase-1", true)
        }
        val expected = ReadingProgress(
            openedEventIds = setOf("ev-1", "ev-2"),
            openedSituationsByEvent = mapOf("ev-2" to setOf("sit-1")),
            skippedPhaseIds = setOf("phase-1"),
        )
        assertEquals(ReadingProgressResult.Success(expected), updated)
        job1.cancelAndJoin()

        val job2 = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo2 = DataStoreReadingProgressRepository(
            createReadingProgressStore(file, backgroundScope.coroutineContext + job2),
        )
        assertEquals(ReadingProgressResult.Success(expected), repo2.observeProgress().first())
        job2.cancelAndJoin()
    }

    @Test
    fun unreadableFile_isPreservedUntouched() = runTest {
        val file = File(directory.root, "reading-progress.json")
        val badBytes = "{corrupt".encodeToByteArray()
        file.writeBytes(badBytes)
        val job = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo = DataStoreReadingProgressRepository(
            createReadingProgressStore(file, backgroundScope.coroutineContext + job),
        )
        assertEquals(listOf(ReadingProgressResult.UnreadableData), repo.observeProgress().toList())
        var ran = false
        val writeRes = repo.updateProgress {
            ran = true
            it.withOpenedEvent("ev-1")
        }
        assertEquals(ReadingProgressResult.UnreadableData, writeRes)
        assertFalse(ran)
        assertContentEquals(badBytes, file.readBytes())
        job.cancelAndJoin()
    }
}
