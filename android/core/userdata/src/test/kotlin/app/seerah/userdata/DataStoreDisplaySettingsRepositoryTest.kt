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

class DataStoreDisplaySettingsRepositoryTest {
    @get:Rule
    val directory = TemporaryFolder()

    @Test
    fun savesAndReopensSettingsFromDisk() = runTest {
        val file = File(directory.root, "display-settings.json")
        val job1 = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo1 = DataStoreDisplaySettingsRepository(
            createDisplaySettingsStore(file, backgroundScope.coroutineContext + job1),
        )
        assertEquals(DisplaySettingsResult.Success(DisplaySettings()), repo1.observeSettings().first())
        val updated = DisplaySettings(ReaderTextSize.EXTRA_LARGE)
        assertEquals(DisplaySettingsResult.Success(updated), repo1.updateSettings { updated })
        job1.cancelAndJoin()

        val job2 = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo2 = DataStoreDisplaySettingsRepository(
            createDisplaySettingsStore(file, backgroundScope.coroutineContext + job2),
        )
        assertEquals(DisplaySettingsResult.Success(updated), repo2.observeSettings().first())
        job2.cancelAndJoin()
    }

    @Test
    fun corruptedOrUnsupportedFile_isPreservedUntouched() = runTest {
        val file = File(directory.root, "display-settings.json")
        val bytes = """{"version":5,"newFlag":true}""".encodeToByteArray()
        file.writeBytes(bytes)
        val job = SupervisorJob(backgroundScope.coroutineContext.job)
        val repo = DataStoreDisplaySettingsRepository(
            createDisplaySettingsStore(file, backgroundScope.coroutineContext + job),
        )
        assertEquals(listOf(DisplaySettingsResult.UnsupportedFormat(5)), repo.observeSettings().toList())
        var ran = false
        val writeRes = repo.updateSettings {
            ran = true
            DisplaySettings(ReaderTextSize.LARGE)
        }
        assertEquals(DisplaySettingsResult.UnsupportedFormat(5), writeRes)
        assertFalse(ran)
        assertContentEquals(bytes, file.readBytes())
        job.cancelAndJoin()
    }
}
