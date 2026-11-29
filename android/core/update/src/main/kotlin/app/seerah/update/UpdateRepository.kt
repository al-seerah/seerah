package app.seerah.update

import kotlinx.coroutines.flow.StateFlow

/** Checks for signed content and map updates while keeping installation separate. */
interface UpdateRepository {
    /** Checks on foreground entry when the daily interval and network rules allow it. */
    suspend fun checkIfDue(): UpdateCheckResult

    /** Runs a user-requested check, bypassing the automatic check gates. */
    suspend fun checkNow(): UpdateCheckResult

    /** Start the exact offer displayed to the user. Call from a visible user action. */
    suspend fun startDownload(offerId: OfferId): UpdateTransferResult

    /** Resume a paused plan from a visible user action. */
    suspend fun resumeDownload(): UpdateTransferResult

    /** Revoke the current plan and stop its remaining work. */
    suspend fun cancelDownload(): UpdateTransferResult

    /** Observes the last verified offer and the outcome of the latest check. */
    fun observeState(): StateFlow<UpdateState>
}
