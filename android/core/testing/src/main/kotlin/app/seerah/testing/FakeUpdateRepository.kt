package app.seerah.testing

import app.seerah.update.OfferId
import app.seerah.update.UpdateCheckFailure
import app.seerah.update.UpdateCheckResult
import app.seerah.update.UpdateCheckSkip
import app.seerah.update.UpdateRepository
import app.seerah.update.UpdateState
import app.seerah.update.UpdateTransferResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Records how the app uses updates and returns results selected by the test. */
class FakeUpdateRepository(initialState: UpdateState = UpdateState()) : UpdateRepository {
    /** A call to the update repository, including the offer passed to a download request. */
    sealed interface Call {
        data object CheckIfDue : Call
        data object CheckNow : Call
        data class StartDownload(val offerId: OfferId) : Call
        data object ResumeDownload : Call
        data object CancelDownload : Call
        data object ObserveState : Call
    }

    private val recordedCalls = MutableStateFlow<List<Call>>(emptyList())

    /** Snapshot of calls in the order they were recorded. */
    val calls: List<Call> get() = recordedCalls.value

    /** Update state published to repository consumers. Tests control it independently of call results. */
    val state = MutableStateFlow(initialState)

    /** Result returned by the automatic update check. */
    var checkIfDueResult: UpdateCheckResult = UpdateCheckResult.Skipped(UpdateCheckSkip.NOT_DUE)

    /** Result returned by the manual update check. */
    var checkNowResult: UpdateCheckResult = UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK)

    /** Result returned by a request to start a download. */
    var startDownloadResult: UpdateTransferResult = UpdateTransferResult.StaleOffer

    /** Result returned by a request to resume a download. */
    var resumeDownloadResult: UpdateTransferResult = UpdateTransferResult.NoActiveTransfer

    /** Result returned by a request to cancel a download. */
    var cancelDownloadResult: UpdateTransferResult = UpdateTransferResult.NoActiveTransfer

    override suspend fun checkIfDue(): UpdateCheckResult {
        record(Call.CheckIfDue)
        return checkIfDueResult
    }

    override suspend fun checkNow(): UpdateCheckResult {
        record(Call.CheckNow)
        return checkNowResult
    }

    override suspend fun startDownload(offerId: OfferId): UpdateTransferResult {
        record(Call.StartDownload(offerId))
        return startDownloadResult
    }

    override suspend fun resumeDownload(): UpdateTransferResult {
        record(Call.ResumeDownload)
        return resumeDownloadResult
    }

    override suspend fun cancelDownload(): UpdateTransferResult {
        record(Call.CancelDownload)
        return cancelDownloadResult
    }

    override fun observeState(): StateFlow<UpdateState> {
        record(Call.ObserveState)
        return state.asStateFlow()
    }

    private fun record(call: Call) {
        recordedCalls.update { it + call }
    }
}
