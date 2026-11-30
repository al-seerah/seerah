package app.seerah.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.content.preview.PreviewContentController
import app.seerah.preview.PreviewControls
import javax.inject.Inject
import javax.inject.Singleton

/** Starts only local preview work. Foreground transitions never cause an update check. */
@Singleton
class StartupCoordinator @Inject constructor(private val preview: PreviewContentController) {
    /** Load the writer's current batch once through the preview controller. */
    @Suppress("UNUSED_PARAMETER")
    fun start(foreground: Lifecycle) {
        preview.start()
    }

    /** Controls for the preview startup screens. */
    @Composable
    internal fun Controls(state: StartupUiState) {
        val status by preview.status.collectAsStateWithLifecycle()
        PreviewControls(state, status, preview::reload)
    }
}

/** Connects the preview controller to the startup screen slots. */
internal fun StartupCoordinator.previewControls(): @Composable (StartupUiState) -> Unit = { Controls(it) }
