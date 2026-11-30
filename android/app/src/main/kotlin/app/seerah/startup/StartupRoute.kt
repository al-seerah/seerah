package app.seerah.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/** Connects [StartupViewModel] to [StartupScreen]. */
@Composable
fun StartupRoute(modifier: Modifier = Modifier, viewModel: StartupViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StartupScreen(state, modifier)
}
