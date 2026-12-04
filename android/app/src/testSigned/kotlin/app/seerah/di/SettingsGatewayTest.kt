package app.seerah.di

import app.seerah.content.PackageKind
import app.seerah.settings.SettingsCheckFailure
import app.seerah.settings.SettingsCheckOutcome
import app.seerah.settings.SettingsTransferFailure
import app.seerah.settings.SettingsTransferOutcome
import app.seerah.settings.SettingsTransferStatus
import app.seerah.testing.FakeUpdateRepository
import app.seerah.update.TransferFailure
import app.seerah.update.TransferState
import app.seerah.update.UpdateCheckFailure
import app.seerah.update.UpdateCheckResult
import app.seerah.update.UpdateState
import app.seerah.update.UpdateTransferResult
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsGatewayTest {
    @Test
    fun mapsInstallingAndNeededBytesAndDelegatesUserActions() = runTest {
        val repo = FakeUpdateRepository()
        repo.state.value = UpdateState(
            isLoading = false,
            offer = null,
            transfer = TransferState.Installing(PackageKind.CONTENT),
        )
        val gateway = SignedSettingsUpdateGateway(repo, backgroundScope)
        runCurrent()

        assertTrue(gateway.isSupported)
        assertEquals(SettingsTransferStatus.Installing(PackageKind.CONTENT), gateway.state.value.transfer)

        repo.state.value = UpdateState(
            isLoading = false,
            offer = null,
            transfer = TransferState.Paused(TransferFailure.STORAGE, canResume = true, neededBytes = 4096L),
        )
        runCurrent()
        assertEquals(
            SettingsTransferStatus.Paused(SettingsTransferFailure.STORAGE, canResume = true, neededBytes = 4096L),
            gateway.state.value.transfer,
        )

        repo.checkNowResult = UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK)
        assertEquals(SettingsCheckOutcome.Failed(SettingsCheckFailure.NETWORK), gateway.checkNow())
        assertEquals(SettingsTransferOutcome.StaleOffer, gateway.startDownload("missing-offer"))

        repo.resumeDownloadResult = UpdateTransferResult.Started
        assertEquals(SettingsTransferOutcome.Started, gateway.resumeDownload())

        repo.cancelDownloadResult = UpdateTransferResult.Cancelled
        assertEquals(SettingsTransferOutcome.Cancelled, gateway.cancelDownload())
    }
}
