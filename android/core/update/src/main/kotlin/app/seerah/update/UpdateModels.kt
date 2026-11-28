package app.seerah.update

import app.seerah.content.PackageKind

/** Signed channel assigned to a build. */
enum class UpdateChannel(internal val wireName: String) {
    TEST("test"),
    STABLE("stable"),
}

/** Fixed HTTPS directory and signed channel supplied by the app's build configuration. */
data class UpdateConfig(val indexBaseUrl: String, val channel: UpdateChannel)

/** Identifies the exact index bytes and eligible package selection shown to the user. */
@ConsistentCopyVisibility
data class OfferId internal constructor(internal val digest: String)

/** Eligibility of an entry in the signed index. */
enum class UpdateAvailability {
    UP_TO_DATE,
    AVAILABLE,
    NEEDS_NEWER_APP,
}

/** Checked versions, required app version, and signed size for one kind. */
data class PackageUpdate(
    val kind: PackageKind,
    val availability: UpdateAvailability,
    val installedVersion: Int?,
    val availableVersion: Int,
    val requiredAppVersion: Int,
    val archiveBytes: Long,
)

/** Result of evaluating a verified index against current installed packages. */
data class UpdateOffer(val id: OfferId, val packages: List<PackageUpdate>, val totalDownloadBytes: Long)

/** Reasons an automatic check can skip network access. */
enum class UpdateCheckSkip {
    NOT_DUE,
    OFFLINE,
    DATA_RESTRICTED,
}

/** Reasons a check could not produce and save a new result. */
enum class UpdateCheckFailure {
    KEY_RING_UNAVAILABLE,
    NETWORK,
    INDEX_SIGNATURE,
    INVALID_INDEX,
    UNSUPPORTED_FORMAT,
    STALE_INDEX,
    LOCAL_STATE,
}

/** Outcome of an automatic or manually requested index check. */
sealed interface UpdateCheckResult {
    /** The verified result committed successfully to local state. */
    data class Checked(val offer: UpdateOffer) : UpdateCheckResult

    /** The automatic check did not contact the update host. */
    data class Skipped(val reason: UpdateCheckSkip) : UpdateCheckResult

    /** This check failed and left the last successful result available. */
    data class Failed(val reason: UpdateCheckFailure) : UpdateCheckResult
}

/** Observable checker state, including any offer restored from local storage. */
data class UpdateState(
    val isLoading: Boolean = true,
    val offer: UpdateOffer? = null,
    val latestCheck: UpdateCheckResult? = null,
)
