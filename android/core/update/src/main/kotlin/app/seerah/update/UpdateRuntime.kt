package app.seerah.update

import androidx.datastore.core.DataStore
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.InstalledPackageInfo
import app.seerah.content.KeyRingState
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedKeyRingSource
import app.seerah.content.TrustedPublicKey
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

internal class UpdateRuntime(val store: DataStore<SavedUpdateState>, val scope: CoroutineScope) {
    val coordinator = Mutex()
    val state = MutableStateFlow(UpdateState())
}

internal class UpdateEligibility(
    private val parser: UpdateIndexParser,
    private val keyRing: TrustedKeyRingSource,
    private val packages: PackageStorage,
    private val appVersion: AppVersionCodeProvider,
) {
    fun trustedKeys(): List<TrustedPublicKey> =
        (keyRing.currentKeyRing() as? KeyRingState.Configured)?.keys?.takeIf { it.isNotEmpty() }
            ?: throw CheckFailed(UpdateCheckFailure.KEY_RING_UNAVAILABLE)

    fun read(accepted: AcceptedUpdate): VerifiedIndex {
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

    suspend fun evaluate(index: VerifiedIndex, bytes: IndexBytes, keys: List<TrustedPublicKey>): UpdateOffer {
        val versionCode = appVersion.currentVersionCode()
        val statuses = index.entries.map { entry ->
            val installed = packages.currentInstalled(entry.kind)
            val availability = when {
                installed.satisfies(entry, keys) -> UpdateAvailability.UP_TO_DATE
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

    suspend fun pending(entries: List<IndexEntry>, keys: List<TrustedPublicKey>): List<IndexEntry> {
        val pending = entries.filterNot { packages.currentInstalled(it.kind).satisfies(it, keys) }
        val versionCode = appVersion.currentVersionCode()
        if (pending.any { it.minAppVersion > versionCode }) throw TransferProblem(TransferFailure.OFFER_CHANGED)
        return pending
    }

    suspend fun installed(entry: IndexEntry): Boolean =
        packages.currentInstalled(entry.kind).satisfies(entry, trustedKeys())

    private fun InstalledPackageInfo?.satisfies(entry: IndexEntry, keys: List<TrustedPublicKey>): Boolean =
        this != null && version >= entry.version && IndexSigner(keyId, publicKeySha256).isTrusted(keys)
}
