package app.seerah.settings

import app.seerah.testing.FakeAnalyticsConsentRepository
import app.seerah.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrivacyViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun reflectsConsentStateAndForwardsToggleInSupportedBuild() = runTest {
        val repo = FakeAnalyticsConsentRepository(isSupported = true, initialConsent = false)
        val viewModel = PrivacyViewModel(repo)
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        assertTrue(viewModel.uiState.value.analyticsSupported)
        assertFalse(viewModel.uiState.value.analyticsEnabled)

        viewModel.onSetAnalyticsEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.analyticsEnabled)
        assertEquals(listOf(true), repo.consentChanges)

        viewModel.onSetAnalyticsEnabled(false)
        runCurrent()
        assertFalse(viewModel.uiState.value.analyticsEnabled)
        assertEquals(listOf(true, false), repo.consentChanges)
        job.cancel()
    }

    @Test
    fun ignoresToggleWhenAnalyticsUnsupported() = runTest {
        val repo = FakeAnalyticsConsentRepository(isSupported = false, initialConsent = false)
        val viewModel = PrivacyViewModel(repo)
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        assertFalse(viewModel.uiState.value.analyticsSupported)
        viewModel.onSetAnalyticsEnabled(true)
        runCurrent()
        assertFalse(viewModel.uiState.value.analyticsEnabled)
        assertTrue(repo.consentChanges.isEmpty())
        job.cancel()
    }
}
