package app.seerah.testing

import app.cash.turbine.test
import app.seerah.testing.FakeUpdateRepository.Call
import app.seerah.update.UpdateCheckFailure
import app.seerah.update.UpdateCheckResult
import app.seerah.update.UpdateCheckSkip
import app.seerah.update.UpdateState
import app.seerah.update.UpdateTransferResult
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FakeUpdateRepositoryTest {
    @Test
    fun `calls are recorded in order and return their configured results`() = runTest {
        val skipped = UpdateCheckResult.Skipped(UpdateCheckSkip.OFFLINE)
        val failed = UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK)
        val repository = FakeUpdateRepository().apply {
            checkIfDueResult = skipped
            checkNowResult = failed
            resumeDownloadResult = UpdateTransferResult.Started
            cancelDownloadResult = UpdateTransferResult.Cancelled
        }

        repository.observeState()
        assertEquals(skipped, repository.checkIfDue())
        assertEquals(failed, repository.checkNow())
        assertEquals(UpdateTransferResult.Started, repository.resumeDownload())
        assertEquals(UpdateTransferResult.Cancelled, repository.cancelDownload())
        assertEquals(skipped, repository.checkIfDue())
        assertEquals(
            listOf(
                Call.ObserveState,
                Call.CheckIfDue,
                Call.CheckNow,
                Call.ResumeDownload,
                Call.CancelDownload,
                Call.CheckIfDue,
            ),
            repository.calls,
        )
    }

    @Test
    fun `state changes reach an existing observer`() = runTest {
        val repository = FakeUpdateRepository()

        repository.observeState().test {
            assertEquals(UpdateState(), awaitItem())
            val ready = UpdateState(isLoading = false)
            repository.state.value = ready
            assertEquals(ready, awaitItem())
        }
    }
}
