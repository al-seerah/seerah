package app.seerah.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.seerah.settings.FirstLaunchRoute
import app.seerah.shell.SeerahShell

/** Connects [StartupViewModel] to [StartupScreen] and transitions to [SeerahShell] once ready. */
@Composable
fun StartupRoute(
    modifier: Modifier = Modifier,
    viewModel: StartupViewModel = viewModel(),
    previewControls: (@Composable (StartupUiState) -> Unit)? = null,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StartupScreen(
        state = state,
        modifier = modifier,
        previewControls = previewControls,
        onRetry = viewModel::retryContent,
        readyContent = { ready ->
            SeerahShell(
                readyState = ready,
                previewControls = previewControls,
            )
        },
        firstLaunchContent = if (previewControls == null) {
            { FirstLaunchRoute() }
        } else {
            null
        },
    )
}
