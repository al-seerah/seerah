package app.seerah.startup

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.seerah.content.ContentState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorageMaintenance
import app.seerah.testing.FakeAnalyticsSessionHost
import app.seerah.testing.FakeContentRepository
import app.seerah.testing.FakePackageStorageMaintenance
import app.seerah.testing.FakeUpdateRepository
import app.seerah.testing.MainDispatcherRule
import app.seerah.testing.exampleExplorationCorpus
import app.seerah.update.UpdateCheckResult
import app.seerah.update.UpdateRepository
import javax.inject.Provider
import kotlin.coroutines.CoroutineContext
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

/**
 * Checks the once-per-process work the shell starts: the cleanup sweep, the update platform and the update check on
 * each start.
 *
 * The coordinator runs in `backgroundScope`, which `advanceUntilIdle` does not drive, so each step ends with
 * `runCurrent`. Every test that expects no update check first proves the coordinator is alive and then proves a later
 * change does start the check, so none of them can pass only because the coordinator never ran.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StartupCoordinatorTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val content = FakeContentRepository()
    private val maintenance = FakePackageStorageMaintenance()
    private val updates = FakeUpdateRepository()
    private val analyticsSessionHost = FakeAnalyticsSessionHost()
    private val foreground = TestLifecycleOwner()
    private val io = RecordingDispatcher(mainDispatcher.dispatcher)
    private val readyContent = ContentState.Ready(exampleExplorationCorpus())

    /** What happened to the update repository, in order, and on which dispatcher. */
    private val platformCreatedOnIo = mutableListOf<Boolean>()
    private val checksOnIo = mutableListOf<Boolean>()
    private val updatesProvider = Provider<UpdateRepository> {
        platformCreatedOnIo += io.isRunning
        object : UpdateRepository by updates {
            override suspend fun checkIfDue(): UpdateCheckResult {
                checksOnIo += io.isRunning
                return updates.checkIfDue()
            }
        }
    }

    @Test
    fun cleanup_runsOnceOnTheIoDispatcher() = runTest {
        val sweep = GatedMaintenance(io)
        sweep.release.complete(Unit)
        val coordinator = coordinator(sweep)

        coordinator.start(foreground.lifecycle)
        runCurrent()

        assertEquals(1, sweep.calls)
        assertEquals(listOf(true), sweep.ranOnIo)
    }

    @Test
    fun cleanup_runsOnlyOnce_whenStartIsCalledAgain() = runTest {
        val coordinator = coordinator()

        coordinator.start(foreground.lifecycle)
        coordinator.start(foreground.lifecycle)
        runCurrent()
        foreground.moveTo(Lifecycle.State.STARTED)
        coordinator.start(foreground.lifecycle)
        runCurrent()

        assertEquals(1, maintenance.cleanupCalls)
        assertEquals(1, platformCreatedOnIo.size)
    }

    @Test
    fun updatePlatform_isCreatedOnlyAfterTheCleanupHasReturned_onTheIoDispatcher() = runTest {
        val sweep = GatedMaintenance(io)
        content.state.value = readyContent
        val coordinator = coordinator(sweep)
        coordinator.start(foreground.lifecycle)
        foreground.moveTo(Lifecycle.State.STARTED)

        runCurrent()

        assertEquals(1, sweep.calls, "the sweep has started and is held open")
        assertEquals(emptyList<Boolean>(), platformCreatedOnIo, "no platform while the sweep is running")
        assertEquals(0, checkIfDueCalls())

        sweep.release.complete(Unit)
        runCurrent()

        assertEquals(listOf(true), platformCreatedOnIo)
        assertEquals(1, checkIfDueCalls())
        assertEquals(listOf(true), checksOnIo)
    }

    @Test
    fun updateCheck_doesNotRunBeforeTheContentIsReady_thenRunsWhenItIs() = runTest {
        val coordinator = coordinator()
        coordinator.start(foreground.lifecycle)

        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()

        assertEquals(1, maintenance.cleanupCalls, "the coordinator is running")
        assertEquals(0, checkIfDueCalls())

        content.state.value = readyContent
        runCurrent()

        assertEquals(1, checkIfDueCalls())
        assertEquals(listOf(true), checksOnIo)
    }

    @Test
    fun updateCheck_runsOnStart_whenTheContentIsAlreadyReady() = runTest {
        content.state.value = readyContent
        val coordinator = coordinator()
        coordinator.start(foreground.lifecycle)

        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()

        assertEquals(1, checkIfDueCalls())
    }

    @Test
    fun updateCheck_doesNotRunWhileTheAppIsNotStarted_thenRunsOnStart() = runTest {
        content.state.value = readyContent
        val coordinator = coordinator()

        coordinator.start(foreground.lifecycle)
        runCurrent()

        assertEquals(1, maintenance.cleanupCalls, "the coordinator is running")
        assertEquals(0, checkIfDueCalls())

        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()

        assertEquals(1, checkIfDueCalls())
    }

    @Test
    fun updateCheck_runsOnEachStart_withOneUpdatePlatform() = runTest {
        content.state.value = readyContent
        val coordinator = coordinator()
        coordinator.start(foreground.lifecycle)

        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()
        foreground.moveTo(Lifecycle.State.CREATED)
        runCurrent()
        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()

        assertEquals(2, checkIfDueCalls())
        assertEquals(1, platformCreatedOnIo.size)
    }

    @Test
    fun updateCheck_isSkipped_whenTheAppLeavesTheForegroundBeforeTheContentIsReady() = runTest {
        val coordinator = coordinator()
        coordinator.start(foreground.lifecycle)
        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()
        foreground.moveTo(Lifecycle.State.CREATED)
        runCurrent()

        content.state.value = readyContent
        runCurrent()

        assertEquals(1, maintenance.cleanupCalls, "the coordinator is running")
        assertEquals(0, checkIfDueCalls())

        foreground.moveTo(Lifecycle.State.STARTED)
        runCurrent()

        assertEquals(1, checkIfDueCalls())
    }

    @Test
    fun updateCheck_doesNotRun_whenTheContentIsNotInstalledOrFailed_thenRunsOnceReady() = runTest {
        val coordinator = coordinator()
        coordinator.start(foreground.lifecycle)
        foreground.moveTo(Lifecycle.State.STARTED)

        content.state.value = ContentState.NotInstalled
        runCurrent()
        content.state.value = ContentState.Error(PackageFailure.IoFailure("disk"))
        runCurrent()

        assertEquals(1, maintenance.cleanupCalls, "the coordinator is running")
        assertEquals(0, checkIfDueCalls())

        content.state.value = readyContent
        runCurrent()

        assertEquals(1, checkIfDueCalls())
    }

    @Test
    fun analyticsSessionHost_attachesOnlyOnceOnFirstStart() = runTest {
        val coordinator = coordinator()

        coordinator.start(foreground.lifecycle)
        coordinator.start(foreground.lifecycle)
        runCurrent()

        assertEquals(1, analyticsSessionHost.attachCalls)
        assertEquals(foreground.lifecycle, analyticsSessionHost.lastLifecycle)
    }

    private fun TestScope.coordinator(sweep: PackageStorageMaintenance = maintenance) = StartupCoordinator(
        content = content,
        maintenance = sweep,
        updates = updatesProvider,
        scope = backgroundScope,
        ioDispatcher = io,
        analyticsSessionHost = analyticsSessionHost,
    )

    private fun checkIfDueCalls() = updates.calls.count { it == FakeUpdateRepository.Call.CheckIfDue }

    /** A lifecycle that tests move by hand, like the process lifecycle moves with the app. */
    private class TestLifecycleOwner : LifecycleOwner {
        override val lifecycle: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)

        fun moveTo(state: Lifecycle.State) {
            lifecycle.currentState = state
        }
    }

    /** A sweep that waits for [release] before it returns, so a test can look at what happens while it runs. */
    private class GatedMaintenance(private val io: RecordingDispatcher) : PackageStorageMaintenance {
        val release = CompletableDeferred<Unit>()
        var calls = 0
            private set
        val ranOnIo = mutableListOf<Boolean>()

        override suspend fun cleanupOrphanedFiles(): PackageResult<Unit> {
            calls++
            ranOnIo += io.isRunning
            release.await()
            return PackageResult.Success(Unit)
        }
    }

    /** Passes every block on to [delegate] and knows whether a block of this dispatcher is running right now. */
    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var isRunning = false
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            delegate.dispatch(
                context,
                Runnable {
                    isRunning = true
                    try {
                        block.run()
                    } finally {
                        isRunning = false
                    }
                },
            )
        }
    }
}
