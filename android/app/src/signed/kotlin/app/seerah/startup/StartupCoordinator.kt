package app.seerah.startup

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.analytics.NoOpAnalyticsSessionHost
import app.seerah.content.ContentRepository
import app.seerah.content.ContentState
import app.seerah.content.PackageStorageMaintenance
import app.seerah.update.UpdateRepository
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Provider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The work the shell starts once per process (app shell spec, "Startup", steps 3 to 5).
 *
 * It lives in the shell and not in `SeerahApplication` (and `benchmark` uses its own `TrialApplication`), so the map
 * trial does not get extra start-up work. The [updates] provider is resolved only after the cleanup sweep, because creating the
 * update platform reads and writes files that the sweep may remove, and it touches disk, so it runs off the main
 * thread. Creating it lets the update platform reconcile downloads that were pending.
 *
 * @param updates Creates the update repository on first use.
 * @param scope Runs the work. Its dispatcher must be the main dispatcher, which `repeatOnLifecycle` needs.
 * @param ioDispatcher Runs the disk and network work.
 */
class StartupCoordinator(
    private val content: ContentRepository,
    private val maintenance: PackageStorageMaintenance,
    private val updates: Provider<UpdateRepository>,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val analyticsSessionHost: AnalyticsSessionHost = NoOpAnalyticsSessionHost,
) {
    private val started = AtomicBoolean(false)

    /**
     * Starts the work. Only the first call in a process has an effect, so the activity can call it on every creation.
     *
     * - Sweeps files that an interrupted install left behind, once, off the main thread. A failed sweep only leaves
     *   the files for the next start, so its result is not used.
     * - Then, still off the main thread, creates the update platform.
     * - On each start of [foreground], waits until the content is ready and the update platform exists, then runs the
     *   update check that is due. The check is skipped when the app leaves the foreground first, and a content problem
     *   never triggers it.
     */
    fun start(foreground: Lifecycle) {
        if (!started.compareAndSet(false, true)) return
        analyticsSessionHost.attach(foreground)
        val updateRepository = scope.async {
            withContext(ioDispatcher) {
                maintenance.cleanupOrphanedFiles()
                updates.get()
            }
        }
        scope.launch {
            foreground.repeatOnLifecycle(Lifecycle.State.STARTED) {
                content.observeContentState().first { it is ContentState.Ready }
                val repository = updateRepository.await()
                withContext(ioDispatcher) { repository.checkIfDue() }
            }
        }
    }
}

/** The signed startup screens use their normal content message. */
internal fun StartupCoordinator.previewControls(): (@Composable (StartupUiState) -> Unit)? = null
