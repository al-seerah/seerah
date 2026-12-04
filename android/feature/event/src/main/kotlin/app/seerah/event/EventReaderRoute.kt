package app.seerah.event

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

private const val COPY_BANNER_DURATION_MILLIS = 2_500L

/** Connects [EventReaderViewModel] to [EventReaderScreen] with system clipboard copy and OS share sheet. */
@Composable
fun EventReaderRoute(
    eventId: String,
    situationId: String?,
    onBack: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenTextSettings: () -> Unit,
    onOpenSituation: (String, String) -> Unit,
    onOpenEvent: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventReaderViewModel = hiltViewModel<EventReaderViewModel, EventReaderViewModel.Factory>(
        key = "$eventId:${situationId.orEmpty()}",
    ) { factory ->
        factory.create(eventId = eventId, situationId = situationId)
    },
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var copiedBannerVisible by remember { mutableStateOf(false) }

    LaunchedEffect(copiedBannerVisible) {
        if (copiedBannerVisible) {
            delay(COPY_BANNER_DURATION_MILLIS)
            copiedBannerVisible = false
        }
    }

    val callbacks =
        remember(viewModel, context, onBack, onOpenSource, onOpenTextSettings, onOpenSituation, onOpenEvent) {
            EventReaderCallbacks(
                onBack = onBack,
                onCopy = { formatted ->
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(ClipData.newPlainText(context.packageName, formatted))
                    copiedBannerVisible = true
                },
                onShare = { formatted ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, formatted)
                    }
                    val chooser = Intent.createChooser(intent, null)
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(chooser)
                },
                onOpenTextSettings = onOpenTextSettings,
                onToggleFullNarration = viewModel::onToggleFullNarration,
                onToggleExplanation = viewModel::onToggleExplanation,
                onOpenSource = onOpenSource,
                onOpenSituation = onOpenSituation,
                onOpenEvent = onOpenEvent,
                onRetry = viewModel::onRetry,
                onDismissContentUpdatedNotice = viewModel::onDismissContentUpdatedNotice,
                onPreviousStoryStep = viewModel::onPreviousStoryStep,
                onNextStoryStep = viewModel::onNextStoryStep,
                onReturnToStory = {
                    viewModel.onReturnToStory()
                    onBack()
                },
                onExitStory = { clearBookmark ->
                    viewModel.onExitStory(clearBookmark)
                },
            )
        }

    EventReaderScreen(
        state = state,
        callbacks = callbacks,
        modifier = modifier,
        copiedMessageVisible = copiedBannerVisible,
    )
}

/** Connects [SourceDetailViewModel] to [SourceDetailSheet] inside a bottom sheet or pane. */
@Composable
fun SourceDetailRoute(
    eventId: String?,
    textId: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SourceDetailViewModel = hiltViewModel<SourceDetailViewModel, SourceDetailViewModel.Factory>(
        key = "${eventId.orEmpty()}:$textId",
    ) { factory ->
        factory.create(eventId = eventId, textId = textId)
    },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SourceDetailSheet(
        text = state.text,
        sourceWork = state.sourceWork,
        onClose = onClose,
        modifier = modifier,
    )
}
