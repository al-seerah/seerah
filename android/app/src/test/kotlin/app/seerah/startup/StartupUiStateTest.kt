package app.seerah.startup

import app.seerah.content.ContentState
import app.seerah.content.InvalidPackageCause
import app.seerah.content.PackageFailure
import app.seerah.testing.exampleExplorationCorpus
import kotlin.test.assertEquals
import org.junit.Test

private const val EXAMPLE_CONTENT_VERSION = "0.0.0-example"
private const val NEEDED_BYTES = 150L * 1024 * 1024
private const val FREE_BYTES = 10L * 1024 * 1024

/** Every row of the startup table in the app shell spec, and every failure mapping. */
class StartupUiStateTest {
    private val ready = ContentState.Ready(exampleExplorationCorpus())

    @Test
    fun contentNotInstalled_showsTheInterimScreen_whateverTheMapState() {
        for (map in MapAvailability.entries) {
            assertEquals(
                StartupUiState.ContentNotInstalled,
                startupUiState(ContentState.NotInstalled, map),
                "map state $map",
            )
        }
    }

    @Test
    fun contentLoading_showsLoading_whateverTheMapState() {
        for (map in MapAvailability.entries) {
            assertEquals(StartupUiState.Loading, startupUiState(ContentState.Loading, map), "map state $map")
        }
    }

    @Test
    fun contentReadyAndMapReady_showsTheReadyState() {
        assertEquals(
            StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = true),
            startupUiState(ready, MapAvailability.Available),
        )
    }

    @Test
    fun contentReadyAndMapNotInstalledOrBroken_showsTheReadyStateWithoutTheMap() {
        assertEquals(
            StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false),
            startupUiState(ready, MapAvailability.Unavailable),
        )
    }

    @Test
    fun contentReadyAndMapStillChecking_keepsLoading() {
        assertEquals(StartupUiState.Loading, startupUiState(ready, MapAvailability.Checking))
    }

    @Test
    fun contentError_showsTheFailureScreen_whateverTheMapState() {
        val error = ContentState.Error(PackageFailure.IoFailure("disk"))
        for (map in MapAvailability.entries) {
            assertEquals(
                StartupUiState.Failed(StartupFailure.NeedsRepair),
                startupUiState(error, map),
                "map state $map",
            )
        }
    }

    @Test
    fun appUpdateRequired_needsANewerApp() {
        assertEquals(
            StartupFailure.AppUpdateRequired,
            PackageFailure.AppUpdateRequired(minAppVersion = 5, currentAppVersion = 1).toStartupFailure(),
        )
    }

    @Test
    fun keyRingNotConfigured_isABuildDefect() {
        assertEquals(StartupFailure.BuildDefect, PackageFailure.KeyRingNotConfigured.toStartupFailure())
    }

    @Test
    fun insufficientStorage_carriesTheSizeNeeded() {
        assertEquals(
            StartupFailure.NotEnoughSpace(NEEDED_BYTES),
            PackageFailure.InsufficientStorage(NEEDED_BYTES, FREE_BYTES).toStartupFailure(),
        )
    }

    @Test
    fun insufficientStorage_withAZeroSize_hidesTheSize() {
        assertEquals(
            StartupFailure.NotEnoughSpace(null),
            PackageFailure.InsufficientStorage(requiredBytes = 0, availableBytes = FREE_BYTES).toStartupFailure(),
        )
    }

    @Test
    fun insufficientStorage_withANegativeSize_hidesTheSize() {
        assertEquals(
            StartupFailure.NotEnoughSpace(null),
            PackageFailure.InsufficientStorage(requiredBytes = -1, availableBytes = FREE_BYTES).toStartupFailure(),
        )
    }

    @Test
    fun everyOtherFailure_needsRepair() {
        val others = listOf(
            PackageFailure.InvalidPackage(InvalidPackageCause.INVALID_SIGNATURE, "bad signature"),
            PackageFailure.IoFailure("disk"),
            PackageFailure.DowngradeOrSameVersion(installedVersion = 2, candidateVersion = 2),
            PackageFailure.UnsupportedReconstructedAreas(count = 1),
        )
        for (failure in others) {
            assertEquals(StartupFailure.NeedsRepair, failure.toStartupFailure(), "failure $failure")
        }
    }
}
