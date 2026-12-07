package app.seerah.settings

import app.seerah.content.ContentState
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.testing.FakeAnalyticsConsentRepository
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakeDisplaySettingsRepository
import app.seerah.testing.FakePackageStorage
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleInstalledPackageInfo
import app.seerah.testing.exampleMapMetadata
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.userdata.DisplaySettings
import app.seerah.userdata.ReaderTextSize
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun aggregatesInstalledVersionsCreditsSourcesTextSizeAndUpdateActions() = runTest {
        val corpus = exampleRichExplorationCorpus()
        val contentRepo = FakeContentRepository(ContentState.Ready(corpus))
        val storage = FakePackageStorage()
        storage.setInstalledState(
            PackageKind.CONTENT,
            InstalledPackageState.Installed(exampleInstalledPackageInfo(PackageKind.CONTENT, version = 3)),
        )
        storage.setInstalledState(
            PackageKind.MAP,
            InstalledPackageState.Installed(exampleInstalledPackageInfo(PackageKind.MAP, version = 5)),
        )
        storage.activeMapMetadataResult = PackageResult.Success(exampleMapMetadata())
        val displayRepo = FakeDisplaySettingsRepository(DisplaySettings(ReaderTextSize.LARGE))
        val gateway = RecordingUpdateGateway()
        val consentRepo = FakeAnalyticsConsentRepository(isSupported = true, initialConsent = false)
        val feedbackGateway = RecordingFeedbackGateway(isSupported = true)

        val viewModel = SettingsViewModel(contentRepo, storage, displayRepo, gateway, consentRepo, feedbackGateway)
        val job = backgroundScope.launch { viewModel.uiState.collect() }
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("0.0.0-example", state.contentVersion)
        assertEquals(3, state.installedContentPackageVersion)
        assertEquals(5, state.installedMapPackageVersion)
        assertEquals(ReaderTextSize.LARGE, state.textSize)
        assertEquals(corpus.sources.size, state.sources.size)
        assertEquals(exampleMapMetadata().credits, state.mapCredits)
        assertTrue(state.updatesSupported)
        assertTrue(state.analyticsSupported)
        assertEquals(false, state.analyticsEnabled)
        assertTrue(state.feedbackSupported)

        consentRepo.setConsentEnabled(true)
        runCurrent()
        assertTrue(viewModel.uiState.value.analyticsEnabled)

        viewModel.onCheckNow()
        viewModel.onStartDownload("offer-1")
        viewModel.onResumeDownload()
        viewModel.onCancelDownload()
        runCurrent()

        assertEquals(1, gateway.checkNowCalls)
        assertEquals(listOf("offer-1"), gateway.startedOffers)
        assertEquals(1, gateway.resumeCalls)
        assertEquals(1, gateway.cancelCalls)
        job.cancel()
    }
}

internal class RecordingUpdateGateway(override val isSupported: Boolean = true) : SettingsUpdateGateway {
    override val state = MutableStateFlow(SettingsUpdateSnapshot())
    var checkNowOutcome: SettingsCheckOutcome = SettingsCheckOutcome.Checked
    var checkNowCalls = 0
    val startedOffers = mutableListOf<String>()
    var resumeCalls = 0
    var cancelCalls = 0

    override suspend fun checkNow(): SettingsCheckOutcome {
        checkNowCalls++
        return checkNowOutcome
    }

    override suspend fun startDownload(offerId: String): SettingsTransferOutcome {
        startedOffers += offerId
        return SettingsTransferOutcome.Started
    }

    override suspend fun resumeDownload(): SettingsTransferOutcome {
        resumeCalls++
        return SettingsTransferOutcome.Started
    }

    override suspend fun cancelDownload(): SettingsTransferOutcome {
        cancelCalls++
        return SettingsTransferOutcome.Cancelled
    }
}
