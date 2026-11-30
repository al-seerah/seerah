package app.seerah.startup

import app.seerah.content.ContentState
import app.seerah.content.PackageFailure

/** What the app shows while it starts, built from the content state and the map state (app shell spec, "Startup"). */
sealed interface StartupUiState {
    /** The installed packages are still being read. */
    data object Loading : StartupUiState

    /** No content package is installed, whatever the map state. */
    data object ContentNotInstalled : StartupUiState

    /**
     * The content is ready.
     *
     * @property contentVersion The installed content's own version label.
     * @property mapAvailable False when the map package is not installed or cannot be read. Reading still works.
     */
    data class Ready(val contentVersion: String, val mapAvailable: Boolean) : StartupUiState

    /** The installed content failed to open for the given [failure]. */
    data class Failed(val failure: StartupFailure) : StartupUiState
}

/** The recovery states for a content failure (app shell spec, "Failures"). */
sealed interface StartupFailure {
    /** The content needs a newer version of the app. */
    data object AppUpdateRequired : StartupFailure

    /** The build has no trusted keys, so it cannot verify any content. */
    data object BuildDefect : StartupFailure

    /**
     * The device has too little free space.
     *
     * @property requiredBytes The space needed, or null when it is not known.
     */
    data class NotEnoughSpace(val requiredBytes: Long?) : StartupFailure

    /** The installed content cannot be used and needs repair. */
    data object NeedsRepair : StartupFailure
}

/** Whether the map package can be used. */
enum class MapAvailability {
    /** The installed map package has not been read yet. */
    Checking,

    /** A map package is installed and its metadata is valid. */
    Available,

    /** No map package is installed, or the installed one is broken. */
    Unavailable,
}

/**
 * Combines the two startup inputs into one screen state.
 *
 * Content decides first. A content problem is shown whatever the map state is. Only when the content is ready does
 * the map matter: a map that is still being checked keeps the loading state, so the "map not available" notice does
 * not flash on a healthy start.
 */
fun startupUiState(content: ContentState, map: MapAvailability): StartupUiState = when (content) {
    ContentState.Loading -> StartupUiState.Loading

    ContentState.NotInstalled -> StartupUiState.ContentNotInstalled

    is ContentState.Error -> StartupUiState.Failed(content.failure.toStartupFailure())

    is ContentState.Ready -> {
        val version = content.corpus.summary.contentVersion
        when (map) {
            MapAvailability.Checking -> StartupUiState.Loading
            MapAvailability.Available -> StartupUiState.Ready(version, mapAvailable = true)
            MapAvailability.Unavailable -> StartupUiState.Ready(version, mapAvailable = false)
        }
    }
}

/** Maps a content failure to its recovery state. Every failure other than the three named ones needs repair. */
fun PackageFailure.toStartupFailure(): StartupFailure = when (this) {
    is PackageFailure.AppUpdateRequired -> StartupFailure.AppUpdateRequired

    PackageFailure.KeyRingNotConfigured -> StartupFailure.BuildDefect

    is PackageFailure.InsufficientStorage -> StartupFailure.NotEnoughSpace(requiredBytes.takeIf { it > 0 })

    is PackageFailure.InvalidPackage,
    is PackageFailure.IoFailure,
    is PackageFailure.DowngradeOrSameVersion,
    is PackageFailure.UnsupportedReconstructedAreas,
    -> StartupFailure.NeedsRepair
}
