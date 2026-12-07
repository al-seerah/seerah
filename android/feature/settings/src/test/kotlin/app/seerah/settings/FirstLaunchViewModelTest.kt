package app.seerah.settings

import app.seerah.content.PackageKind
import app.seerah.testing.FakeAnalyticsConsentRepository
import app.seerah.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FirstLaunchViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    @Test
    fun transitionsThroughWelcomeNoConnectionDownloadReadyDownloadingAndPaused() = runTest {
        val gateway = RecordingUpdateGateway()
        val consentRepo = FakeAnalyticsConsentRepository(isSupported = true, initialConsent = false)
        val viewModel = FirstLaunchViewModel(gateway, consentRepo)
        val job = backgroundScope.launch { viewModel.step.collect() }
        runCurrent()

        assertIs<FirstLaunchStep.Welcome>(viewModel.step.value)
        assertEquals(false, viewModel.analyticsEnabled.value)

        viewModel.onSetAnalyticsEnabled(true)
        runCurrent()
        assertEquals(listOf(true), consentRepo.consentChanges)
        assertEquals(true, viewModel.analyticsEnabled.value)

        // Failed check on first launch moves to NoConnection.
        gateway.checkNowOutcome = SettingsCheckOutcome.Failed(SettingsCheckFailure.NETWORK)
        viewModel.onStartSetup()
        runCurrent()
        assertEquals(FirstLaunchStep.NoConnection(SettingsCheckFailure.NETWORK), viewModel.step.value)
        assertEquals(1, gateway.checkNowCalls)

        // Successful check with available packages offers combined download.
        val offer = SettingsUpdateOffer(
            id = "offer-v1",
            packages = listOf(
                SettingsPackageOffer(PackageKind.CONTENT, SettingsOfferAvailability.AVAILABLE, null, 1, 1, 1_000L),
                SettingsPackageOffer(PackageKind.MAP, SettingsOfferAvailability.AVAILABLE, null, 1, 1, 2_000L),
            ),
            totalDownloadBytes = 3_000L,
        )
        gateway.checkNowOutcome = SettingsCheckOutcome.Checked
        gateway.state.value = SettingsUpdateSnapshot(offer = offer)
        viewModel.onStartSetup()
        runCurrent()
        assertEquals(FirstLaunchStep.DownloadReady(offer), viewModel.step.value)

        // Starting download shows progress & paused storage recovery.
        viewModel.onStartDownload(offer.id)
        gateway.state.value = SettingsUpdateSnapshot(
            offer = offer,
            transfer = SettingsTransferStatus.Downloading(transferredBytes = 1_500L, totalBytes = 3_000L),
        )
        runCurrent()
        assertEquals(
            FirstLaunchStep.Transferring(SettingsTransferStatus.Downloading(1_500L, 3_000L)),
            viewModel.step.value,
        )

        gateway.state.value = SettingsUpdateSnapshot(
            offer = offer,
            transfer = SettingsTransferStatus.Paused(SettingsTransferFailure.STORAGE, true, neededBytes = 2_048L),
        )
        runCurrent()
        assertEquals(
            FirstLaunchStep.Transferring(
                SettingsTransferStatus.Paused(SettingsTransferFailure.STORAGE, true, neededBytes = 2_048L),
            ),
            viewModel.step.value,
        )

        viewModel.onResumeDownload()
        viewModel.onCancelDownload()
        runCurrent()
        assertEquals(1, gateway.resumeCalls)
        assertEquals(1, gateway.cancelCalls)
        job.cancel()
    }
}
