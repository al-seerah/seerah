package app.seerah.index

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Connects [IndexViewModel] to [IndexScreen]. */
@Composable
fun IndexRoute(
    onBack: () -> Unit,
    onOpenEvent: (String) -> Unit,
    onOpenPlace: (String) -> Unit,
    onResumeStory: () -> Unit,
    modifier: Modifier = Modifier,
    extraHeaderContent: (@Composable () -> Unit)? = null,
    viewModel: IndexViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val callbacks = remember(viewModel, onBack, onOpenEvent, onOpenPlace, onResumeStory) {
        IndexCallbacks(
            onBack = onBack,
            onSelectTab = viewModel::onSelectTab,
            onOpenEvent = onOpenEvent,
            onOpenPlace = onOpenPlace,
            onResumeStory = onResumeStory,
            onToggleSkipPhase = viewModel::onToggleSkipPhase,
            onRetryProgress = viewModel::onRetryProgress,
            onDismissProgressNotice = viewModel::onDismissProgressNotice,
        )
    }
    IndexScreen(
        state = state,
        callbacks = callbacks,
        modifier = modifier,
        extraHeaderContent = extraHeaderContent,
    )
}
