package app.seerah.event

import app.seerah.testing.FakeDisplaySettingsRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.DisplaySettingsResult
import app.seerah.userdata.ReaderTextSize
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TextSettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun selectingSizeUpdatesPersistedSettingsAndUiState() = runTest {
        val repository = FakeDisplaySettingsRepository(DisplaySettings(readerTextSize = ReaderTextSize.MEDIUM))
        val viewModel = TextSettingsViewModel(repository)
        val job = backgroundScope.launch { viewModel.selectedSize.collect() }
        runCurrent()

        assertEquals(ReaderTextSize.MEDIUM, viewModel.selectedSize.value)

        viewModel.onSelectSize(ReaderTextSize.EXTRA_LARGE)
        runCurrent()

        assertEquals(ReaderTextSize.EXTRA_LARGE, viewModel.selectedSize.value)
        val stored = assertIs<DisplaySettingsResult.Success>(repository.observeSettings().first())
        assertEquals(ReaderTextSize.EXTRA_LARGE, stored.settings.readerTextSize)
        job.cancel()
    }
}
