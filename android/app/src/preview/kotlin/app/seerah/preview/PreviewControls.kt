package app.seerah.preview

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import app.seerah.R
import app.seerah.content.preview.PreviewLoadStatus
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.startup.StartupUiState

/** Shows the writer's local import feedback and reload action inside the startup screen. */
@Composable
internal fun PreviewControls(state: StartupUiState, status: PreviewLoadStatus, onReload: () -> Unit) {
    val message = when (status) {
        PreviewLoadStatus.Idle ->
            R.string.content_preview_hint.takeIf { state == StartupUiState.ContentNotInstalled }

        PreviewLoadStatus.Loading -> R.string.content_preview_loading

        PreviewLoadStatus.Loaded -> R.string.content_preview_loaded

        PreviewLoadStatus.Failed -> R.string.content_preview_failed
    }
    if (message != null) {
        Text(
            text = stringResource(message),
            color = SeerahTheme.colors.textSecondary,
            style = SeerahTheme.typography.body,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    SeerahSecondaryButton(
        label = stringResource(R.string.content_preview_reload),
        onClick = onReload,
        enabled = status != PreviewLoadStatus.Loading,
    )
}
