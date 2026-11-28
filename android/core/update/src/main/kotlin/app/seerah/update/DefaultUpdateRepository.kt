package app.seerah.update

import androidx.datastore.core.DataStore
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.KeyRingState
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedKeyRingSource
import app.seerah.content.TrustedPublicKey
import java.io.IOException
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class DefaultUpdateRepository(
    private val source: UpdateIndexSource,
    private val parser: UpdateIndexParser,
    private val store: DataStore<SavedUpdateState>,
    private val keyRing: TrustedKeyRingSource,
    private val packages: PackageStorage,
    private val appVersion: AppVersionCodeProvider,
    private val clock: UpdateClock,
    private val network: AutomaticUpdateNetwork,
    private val scope: CoroutineScope,
) : UpdateRepository {
    private val coordinator = Mutex()
    private val state = MutableStateFlow(UpdateState())
    private var inFlight: Deferred<UpdateCheckResult>? = null

    private val restore = scope.launch {
        try {
            val accepted = store.data.first().accepted
            val offer = accepted?.let {
                val keys = trustedKeys()
                if (it.signer.isTrusted(keys)) evaluate(verifiedSaved(it), it.bytes(), keys) else null
            }
            state.value = UpdateState(isLoading = false, offer = offer)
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
            val keys = trustedKeys()
            val bytes = try {
                source.fetch()
            } catch (_: IOException) {
                throw CheckFailed(UpdateCheckFailure.NETWORK)
            }
            val index = parser.parse(bytes)
            if (!index.signer.isTrusted(keys)) throw CheckFailed(UpdateCheckFailure.INDEX_SIGNATURE)
            val offer = evaluate(index, bytes, keys)
            coordinator.withLock {
                store.updateData { saved ->
                    saved.accepted?.takeIf { it.signer.isTrusted(keys) }?.let { accepted ->
                        if (index.serial <
                            verifiedSaved(accepted).serial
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

    private fun trustedKeys(): List<TrustedPublicKey> =
        (keyRing.currentKeyRing() as? KeyRingState.Configured)?.keys?.takeIf { it.isNotEmpty() }
            ?: throw CheckFailed(UpdateCheckFailure.KEY_RING_UNAVAILABLE)

    private fun verifiedSaved(accepted: AcceptedUpdate): VerifiedIndex {
        val parsed = try {
            parser.parse(accepted.bytes())
        } catch (_: CheckFailed) {
            throw CheckFailed(UpdateCheckFailure.LOCAL_STATE)
        } catch (_: IllegalArgumentException) {
            throw CheckFailed(UpdateCheckFailure.LOCAL_STATE)
        }
        if (parsed.serial != accepted.serial || parsed.signer != accepted.signer) {
            throw CheckFailed(UpdateCheckFailure.LOCAL_STATE)
        }
        return parsed
    }

    private suspend fun evaluate(index: VerifiedIndex, bytes: IndexBytes, keys: List<TrustedPublicKey>): UpdateOffer {
        val versionCode = appVersion.currentVersionCode()
        val statuses = index.entries.map { entry ->
            val installed = packages.currentInstalled(entry.kind)
            val trustedInstalled = installed != null && IndexSigner(installed.keyId, installed.publicKeySha256)
                .isTrusted(keys)
            val availability = when {
                trustedInstalled && requireNotNull(installed).version >= entry.version -> UpdateAvailability.UP_TO_DATE
                versionCode < entry.minAppVersion -> UpdateAvailability.NEEDS_NEWER_APP
                else -> UpdateAvailability.AVAILABLE
            }
            PackageUpdate(entry.kind, availability, installed?.version, entry.version, entry.minAppVersion, entry.size)
        }
        val eligible = statuses.filter { it.availability == UpdateAvailability.AVAILABLE }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(bytes.json)
        eligible.forEach { digest.update(it.kind.ordinal.toByte()) }
        return UpdateOffer(OfferId(digest.digest().toHexString()), statuses, eligible.sumOf { it.archiveBytes })
    }

    private fun record(result: UpdateCheckResult): UpdateCheckResult {
        state.value = state.value.copy(
            isLoading = false,
            offer = (result as? UpdateCheckResult.Checked)?.offer ?: state.value.offer,
            latestCheck = result,
        )
        return result
    }
}
