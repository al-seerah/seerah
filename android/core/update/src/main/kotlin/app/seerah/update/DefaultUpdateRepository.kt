package app.seerah.update

import java.io.IOException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal class DefaultUpdateRepository(
    private val source: UpdateIndexSource,
    private val parser: UpdateIndexParser,
    runtime: UpdateRuntime,
    private val eligibility: UpdateEligibility,
    private val clock: UpdateClock,
    private val network: AutomaticUpdateNetwork,
    private val transfers: UpdateTransferActions,
) : UpdateRepository {
    private val coordinator = runtime.coordinator
    private val scope = runtime.scope
    private val store = runtime.store
    private val state = runtime.state
    private var inFlight: Deferred<UpdateCheckResult>? = null

    private val restore = scope.launch {
        try {
            val accepted = store.data.first().accepted
            val offer = accepted?.let {
                val keys = eligibility.trustedKeys()
                if (it.signer.isTrusted(keys)) eligibility.evaluate(eligibility.read(it), it.bytes(), keys) else null
            }
            state.update { it.copy(isLoading = false, offer = offer) }
        } catch (failure: CheckFailed) {
            record(UpdateCheckResult.Failed(failure.reason))
        } catch (_: IOException) {
            record(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE))
        } catch (_: UnsupportedUpdateStateVersion) {
            record(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE))
        }
    }

    override fun observeState(): StateFlow<UpdateState> = state.asStateFlow()

    override suspend fun checkIfDue(): UpdateCheckResult = check(automatic = true)

    override suspend fun checkNow(): UpdateCheckResult = check(automatic = false)

    override suspend fun startDownload(offerId: OfferId): UpdateTransferResult = transfers.start(offerId)

    override suspend fun resumeDownload(): UpdateTransferResult = transfers.resume()

    override suspend fun cancelDownload(): UpdateTransferResult = transfers.cancel()

    private suspend fun check(automatic: Boolean): UpdateCheckResult {
        restore.join()
        val task = coordinator.withLock {
            if (automatic) {
                network.skip()?.let { return record(UpdateCheckResult.Skipped(it)) }
                val accepted = try {
                    store.data.first().accepted
                } catch (_: IOException) {
                    return record(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE))
                } catch (_: UnsupportedUpdateStateVersion) {
                    return record(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE))
                }
                if (!isCheckDue(accepted?.checkedAt, clock.now())) {
                    return record(UpdateCheckResult.Skipped(UpdateCheckSkip.NOT_DUE))
                }
            }
            inFlight?.takeUnless { it.isCompleted } ?: scope.async { runCheck() }.also { inFlight = it }
        }
        return task.await()
    }

    private suspend fun runCheck(): UpdateCheckResult {
        val result = try {
            val keys = eligibility.trustedKeys()
            val bytes = try {
                source.fetch()
            } catch (_: IOException) {
                throw CheckFailed(UpdateCheckFailure.NETWORK)
            }
            val index = parser.parse(bytes)
            if (!index.signer.isTrusted(keys)) throw CheckFailed(UpdateCheckFailure.INDEX_SIGNATURE)
            val offer = eligibility.evaluate(index, bytes, keys)
            coordinator.withLock {
                store.updateData { saved ->
                    saved.accepted?.takeIf { it.signer.isTrusted(keys) }?.let { accepted ->
                        if (index.serial <
                            eligibility.read(accepted).serial
                        ) {
                            throw CheckFailed(UpdateCheckFailure.STALE_INDEX)
                        }
                    }
                    saved.copy(accepted = AcceptedUpdate.from(index, bytes, clock.now()))
                }
                return record(UpdateCheckResult.Checked(offer))
            }
        } catch (failure: CheckFailed) {
            UpdateCheckResult.Failed(failure.reason)
        } catch (_: IOException) {
            UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE)
        } catch (_: UnsupportedUpdateStateVersion) {
            UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE)
        }
        return coordinator.withLock { record(result) }
    }

    private fun record(result: UpdateCheckResult): UpdateCheckResult {
        state.update {
            it.copy(
                isLoading = false,
                offer = (result as? UpdateCheckResult.Checked)?.offer ?: it.offer,
                latestCheck = result,
            )
        }
        return result
    }
}
