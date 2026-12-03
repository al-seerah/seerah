package app.seerah.startup

import app.seerah.content.ContentState
import app.seerah.content.InstalledPackageInfo
import app.seerah.content.InstalledPackageState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.model.MapMetadata
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakePackageStorage
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleExplorationCorpus
import app.seerah.testing.exampleInstalledPackageInfo
import app.seerah.testing.exampleMapMetadata
import kotlin.test.assertEquals
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private const val EXAMPLE_CONTENT_VERSION = "0.0.0-example"

/** Checks how the view model reads the repositories and combines them with the startup table. */
@OptIn(ExperimentalCoroutinesApi::class)
class StartupViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val content = FakeContentRepository()
    private val packages = FakePackageStorage()
    private val readyContent = ContentState.Ready(exampleExplorationCorpus())

    private val installedMap = InstalledPackageState.Installed(exampleInstalledPackageInfo(PackageKind.MAP))
    private val heldReads = HeldReads()

    @Test
    fun contentLoading_showsLoading() = runTest {
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Loading, settled(viewModel))
    }

    @Test
    fun contentReadyAndMapReadable_showsReadyWithTheMap() = runTest {
        content.state.value = readyContent
        packages.setInstalledState(PackageKind.MAP, installedMap)
        packages.activeMapMetadataResult = PackageResult.Success(exampleMapMetadata())
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = true), settled(viewModel))
    }

    @Test
    fun contentReadyAndMapNotInstalled_showsReadyWithoutTheMap() = runTest {
        content.state.value = readyContent
        packages.setInstalledState(PackageKind.MAP, InstalledPackageState.NotInstalled)
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))
    }

    @Test
    fun contentReadyAndMapMetadataUnreadable_treatsTheMapAsBroken() = runTest {
        content.state.value = readyContent
        packages.setInstalledState(PackageKind.MAP, installedMap)
        packages.activeMapMetadataResult = PackageResult.Failure(PackageFailure.IoFailure("map.json"))
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))
    }

    @Test
    fun contentReadyWhileTheMapIsStillLoading_waitsInLoading_thenShowsTheMapState() = runTest {
        content.state.value = readyContent
        packages.setInstalledState(PackageKind.MAP, InstalledPackageState.Loading)
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Loading, settled(viewModel))

        packages.setInstalledState(PackageKind.MAP, InstalledPackageState.NotInstalled)

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))
    }

    @Test
    fun contentNotInstalled_showsTheInterimScreen_evenWhileTheMapIsLoading() = runTest {
        content.state.value = ContentState.NotInstalled
        packages.setInstalledState(PackageKind.MAP, InstalledPackageState.Loading)
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.ContentNotInstalled, settled(viewModel))
    }

    @Test
    fun contentNotInstalled_showsTheInterimScreen_whenAMapIsInstalled() = runTest {
        content.state.value = ContentState.NotInstalled
        packages.setInstalledState(PackageKind.MAP, installedMap)
        packages.activeMapMetadataResult = PackageResult.Success(exampleMapMetadata())
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.ContentNotInstalled, settled(viewModel))
    }

    @Test
    fun contentError_showsTheFailureForThatFailure() = runTest {
        content.state.value = ContentState.Error(PackageFailure.KeyRingNotConfigured)
        val viewModel = collectedViewModel()

        assertEquals(StartupUiState.Failed(StartupFailure.BuildDefect), settled(viewModel))
    }

    @Test
    fun contentChanges_updateTheState() = runTest {
        val viewModel = collectedViewModel()
        assertEquals(StartupUiState.Loading, settled(viewModel))

        val needed = 1L
        content.state.value = ContentState.Error(PackageFailure.InsufficientStorage(needed, availableBytes = 0))
        assertEquals(StartupUiState.Failed(StartupFailure.NotEnoughSpace(needed)), settled(viewModel))

        content.state.value = ContentState.NotInstalled
        assertEquals(StartupUiState.ContentNotInstalled, settled(viewModel))
    }

    @Test
    fun aPendingMapRead_doesNotHoldBackContentNotInstalled() = runTest {
        content.state.value = ContentState.NotInstalled
        val viewModel = collectedViewModel(heldMapReads())

        assertEquals(StartupUiState.ContentNotInstalled, settled(viewModel))
        assertEquals(1, heldReads.started, "the map read is under way and still open")
    }

    @Test
    fun aPendingMapRead_doesNotHoldBackAContentFailure() = runTest {
        content.state.value = ContentState.Error(PackageFailure.KeyRingNotConfigured)
        val viewModel = collectedViewModel(heldMapReads())

        assertEquals(StartupUiState.Failed(StartupFailure.BuildDefect), settled(viewModel))
        assertEquals(1, heldReads.started, "the map read is under way and still open")
    }

    @Test
    fun aPendingMapRead_keepsLoadingForReadyContent_untilItFinishes() = runTest {
        content.state.value = readyContent
        val viewModel = collectedViewModel(heldMapReads())

        assertEquals(StartupUiState.Loading, settled(viewModel))

        heldReads.finish(0, PackageResult.Success(exampleMapMetadata()))

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = true), settled(viewModel))
    }

    @Test
    fun aSupersededMapRead_isCancelled_andNeverPublishes() = runTest {
        content.state.value = readyContent
        val viewModel = collectedViewModel(heldMapReads())
        settled(viewModel)

        packages.setInstalledState(
            PackageKind.MAP,
            InstalledPackageState.Installed(exampleInstalledPackageInfo(PackageKind.MAP, generation = 2)),
        )
        settled(viewModel)

        assertEquals(2, heldReads.started)
        assertEquals(1, heldReads.cancelled, "the older read was cancelled by the newer installed state")

        heldReads.finish(1, PackageResult.Failure(PackageFailure.IoFailure("new map.json")))
        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))

        heldReads.finish(0, PackageResult.Success(exampleMapMetadata()))
        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))
    }

    @Test
    fun theMapStateIsReadFromDisk_withoutRelyingOnAnotherComponent() = runTest {
        packages.setInstalledState(PackageKind.MAP, InstalledPackageState.Loading)
        val storage = HydratingStorage(packages)
        content.state.value = readyContent

        val viewModel = collectedViewModel(storage)

        assertEquals(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false), settled(viewModel))
        assertEquals(1, storage.reads)
    }

    @Test
    fun retryContent_delegatesToContentRepositoryRetry() = runTest {
        val viewModel = collectedViewModel()
        viewModel.retryContent()
        assertEquals(1, content.retryCount)
    }

    /** Starts collecting, as the screen does, so the state is shared while the test runs. */
    private fun TestScope.collectedViewModel(storage: PackageStorage = packages): StartupViewModel {
        val viewModel = StartupViewModel(content, storage)
        backgroundScope.launch { viewModel.uiState.collect {} }
        return viewModel
    }

    /** Lets everything that is due run, including the work that `backgroundScope` holds. */
    private fun TestScope.settled(viewModel: StartupViewModel): StartupUiState {
        runCurrent()
        return viewModel.uiState.value
    }

    /** A storage whose map reads stay open until the test finishes them, with the map installed as generation 1. */
    private fun heldMapReads(): PackageStorage {
        packages.setInstalledState(PackageKind.MAP, installedMap)
        return HeldReadStorage(packages, heldReads)
    }

    /** The map reads that a [HeldReadStorage] has started, in order. */
    private class HeldReads {
        private val results = mutableListOf<CompletableDeferred<PackageResult<MapMetadata>>>()

        val started: Int get() = results.size
        var cancelled = 0
            private set

        suspend fun open(): PackageResult<MapMetadata> {
            val result = CompletableDeferred<PackageResult<MapMetadata>>()
            results += result
            try {
                return result.await()
            } catch (cancellation: CancellationException) {
                cancelled++
                throw cancellation
            }
        }

        fun finish(index: Int, result: PackageResult<MapMetadata>) {
            results[index].complete(result)
        }
    }

    private class HeldReadStorage(delegate: FakePackageStorage, private val reads: HeldReads) :
        PackageStorage by delegate {
        override suspend fun readActiveMapMetadata(info: InstalledPackageInfo): PackageResult<MapMetadata> =
            reads.open()
    }

    /** Behaves like the real storage: the map stays Loading until its state is read from disk. */
    private class HydratingStorage(private val delegate: FakePackageStorage) : PackageStorage by delegate {
        var reads = 0
            private set

        override suspend fun currentInstalled(kind: PackageKind): InstalledPackageInfo? {
            reads++
            delegate.setInstalledState(kind, InstalledPackageState.NotInstalled)
            return null
        }
    }
}
