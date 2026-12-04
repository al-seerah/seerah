package app.seerah.settings

import app.seerah.content.PackageKind
import kotlinx.coroutines.flow.StateFlow

/** Decouples `:feature:settings` UI from `:core:update` so `preview` builds stay isolated from update code. */
interface SettingsUpdateGateway {
    /** True when the signed update backend is compiled into this build type. */
    val isSupported: Boolean

    /** Live update snapshot combining verified offer and active transfer status. */
    val state: StateFlow<SettingsUpdateSnapshot>

    /** Manually checks for signed package updates, bypassing automatic daily/Data Saver gates. */
    suspend fun checkNow(): SettingsCheckOutcome

    /** Starts downloading the packages in the displayed offer identified by [offerId]. */
    suspend fun startDownload(offerId: String): SettingsTransferOutcome

    /** Resumes the currently paused transfer plan. */
    suspend fun resumeDownload(): SettingsTransferOutcome

    /** Cancels any active or paused transfer plan. */
    suspend fun cancelDownload(): SettingsTransferOutcome
}

data class SettingsUpdateSnapshot(
    val isLoading: Boolean = false,
    val offer: SettingsUpdateOffer? = null,
    val latestCheckFailure: SettingsCheckFailure? = null,
    val transfer: SettingsTransferStatus = SettingsTransferStatus.Idle,
)

data class SettingsUpdateOffer(val id: String, val packages: List<SettingsPackageOffer>, val totalDownloadBytes: Long)

data class SettingsPackageOffer(
    val kind: PackageKind,
    val availability: SettingsOfferAvailability,
    val installedVersion: Int?,
    val availableVersion: Int,
    val requiredAppVersion: Int,
    val archiveBytes: Long,
)

enum class SettingsOfferAvailability {
    UP_TO_DATE,
    AVAILABLE,
    NEEDS_NEWER_APP,
}

sealed interface SettingsTransferStatus {
    data object Idle : SettingsTransferStatus
    data class Queued(val totalBytes: Long) : SettingsTransferStatus
    data class Downloading(val transferredBytes: Long, val totalBytes: Long) : SettingsTransferStatus
    data class Installing(val kind: PackageKind) : SettingsTransferStatus
    data class Paused(val reason: SettingsTransferFailure, val canResume: Boolean, val neededBytes: Long? = null) :
        SettingsTransferStatus
    data object Complete : SettingsTransferStatus
    data object Cancelled : SettingsTransferStatus
    data class Failed(val reason: SettingsTransferFailure) : SettingsTransferStatus
}

enum class SettingsCheckFailure {
    KEY_RING_UNAVAILABLE,
    NETWORK,
    INDEX_SIGNATURE,
    INVALID_INDEX,
    UNSUPPORTED_FORMAT,
    STALE_INDEX,
    LOCAL_STATE,
}

enum class SettingsTransferFailure {
    NETWORK,
    HTTP,
    BAD_RANGE,
    INTEGRITY,
    STORAGE,
    LOCAL_STATE,
    PACKAGE_REJECTED,
    OFFER_CHANGED,
    SCHEDULER,
    INTERRUPTED,
}

sealed interface SettingsCheckOutcome {
    data object Checked : SettingsCheckOutcome
    data class Failed(val reason: SettingsCheckFailure) : SettingsCheckOutcome
}

sealed interface SettingsTransferOutcome {
    data object Started : SettingsTransferOutcome
    data object StaleOffer : SettingsTransferOutcome
    data object Cancelled : SettingsTransferOutcome
    data object NoActiveTransfer : SettingsTransferOutcome
    data class Failed(val reason: SettingsTransferFailure) : SettingsTransferOutcome
}
