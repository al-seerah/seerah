package app.seerah.startup

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.seerah.R
import app.seerah.RightToLeft
import app.seerah.designsystem.SeerahIcon
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahReaderLoadingSkeleton
import app.seerah.designsystem.SeerahTheme

/** Keeps lines readable on a tablet, where the screen is much wider than its message. */
private val CONTENT_MAX_WIDTH = 480.dp

/**
 * Shows the screen for [state]. It holds no state of its own, so the route and the screenshot tests drive it the
 * same way. The ready screen is a placeholder that the map shell replaces in a later phase.
 */
@Composable
fun StartupScreen(
    state: StartupUiState,
    modifier: Modifier = Modifier,
    previewControls: (@Composable (StartupUiState) -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    readyContent: (@Composable (StartupUiState.Ready) -> Unit)? = null,
    firstLaunchContent: (@Composable () -> Unit)? = null,
) {
    when {
        state is StartupUiState.Ready && readyContent != null -> {
            Box(modifier = modifier.fillMaxSize()) {
                readyContent(state)
            }
        }

        state is StartupUiState.ContentNotInstalled && previewControls == null && firstLaunchContent != null -> {
            Box(modifier = modifier.fillMaxSize()) {
                firstLaunchContent()
            }
        }

        else -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(SeerahTheme.colors.surfacePage)
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center,
            ) {
                when (state) {
                    StartupUiState.Loading -> LoadingContent()

                    StartupUiState.ContentNotInstalled -> MessageContent(
                        title = stringResource(R.string.startup_no_content_title),
                        message = if (previewControls == null) {
                            stringResource(R.string.startup_no_content_message)
                        } else {
                            null
                        },
                        icon = SeerahIcons.Book,
                    ) {
                        previewControls?.invoke(state)
                    }

                    is StartupUiState.Ready -> ReadyContent(state) { previewControls?.invoke(state) }

                    is StartupUiState.Failed -> FailureContent(
                        failure = state.failure,
                        onRetry = onRetry,
                    ) { previewControls?.invoke(state) }
                }
            }
        }
    }
}

/** The one centred, scrollable column that every startup screen is laid out in. */
@Composable
private fun StartupColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = CONTENT_MAX_WIDTH)
            .verticalScroll(rememberScrollState())
            .padding(SeerahTheme.spacing.s6),
        verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s3),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun LoadingContent() {
    StartupColumn {
        AppTitle()
        SeerahReaderLoadingSkeleton(contentDescription = stringResource(R.string.startup_loading_description))
    }
}

@Composable
private fun ReadyContent(state: StartupUiState.Ready, extra: @Composable () -> Unit) {
    StartupColumn {
        AppTitle()
        CenteredText(
            text = stringResource(R.string.startup_content_version, state.contentVersion.leftToRightIsolated()),
            color = SeerahTheme.colors.textSecondary,
        )
        if (!state.mapAvailable) {
            SeerahInfoBanner(message = stringResource(R.string.startup_map_unavailable))
        }
        extra()
    }
}

@Composable
private fun FailureContent(failure: StartupFailure, onRetry: (() -> Unit)? = null, extra: @Composable () -> Unit) {
    val text = failure.text()
    MessageContent(
        title = stringResource(text.title),
        message = stringResource(text.message),
        icon = SeerahIcons.Info,
    ) {
        if (failure is StartupFailure.NotEnoughSpace && failure.requiredBytes != null) {
            val size = Formatter.formatFileSize(LocalContext.current, failure.requiredBytes)
            CenteredText(
                text = stringResource(R.string.startup_space_needed, size),
                color = SeerahTheme.colors.textSecondary,
            )
        }
        if (onRetry != null && (failure is StartupFailure.NotEnoughSpace || failure is StartupFailure.NeedsRepair)) {
            SeerahPrimaryButton(
                label = stringResource(R.string.startup_retry_action),
                onClick = onRetry,
            )
        }
        extra()
    }
}

/** The title and message that explain a [StartupFailure]. */
private class FailureText(val title: Int, val message: Int)

private fun StartupFailure.text(): FailureText = when (this) {
    StartupFailure.AppUpdateRequired ->
        FailureText(R.string.startup_app_update_title, R.string.startup_app_update_message)

    StartupFailure.BuildDefect ->
        FailureText(R.string.startup_build_defect_title, R.string.startup_build_defect_message)

    is StartupFailure.NotEnoughSpace -> FailureText(R.string.startup_space_title, R.string.startup_space_message)

    StartupFailure.NeedsRepair -> FailureText(R.string.startup_repair_title, R.string.startup_repair_message)
}

/** A decorative [icon], a [title] and a [message], with optional extra lines in [extra]. */
@Composable
private fun MessageContent(
    title: String,
    message: String?,
    icon: SeerahIcons,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    StartupColumn {
        SeerahIcon(icon, contentDescription = null, tint = SeerahTheme.colors.iconSecondary)
        CenteredText(text = title, color = SeerahTheme.colors.textPrimary, style = SeerahTheme.typography.headline)
        if (message != null) CenteredText(text = message, color = SeerahTheme.colors.textSecondary)
        extra()
    }
}

@Composable
private fun AppTitle() {
    Text(
        text = stringResource(R.string.app_name),
        style = SeerahTheme.typography.appTitle,
        color = SeerahTheme.colors.textPrimary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CenteredText(text: String, color: Color, style: TextStyle = SeerahTheme.typography.body) {
    Text(
        text = text,
        style = style,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview(locale = "ar")
@Composable
private fun StartupScreenReadyPreview() {
    RightToLeft {
        SeerahTheme {
            StartupScreen(StartupUiState.Ready(contentVersion = "0.0.0-example", mapAvailable = false))
        }
    }
}

/** Unicode left-to-right isolate and its closing mark. */
private const val LEFT_TO_RIGHT_ISOLATE = '\u2066'
private const val POP_DIRECTIONAL_ISOLATE = '\u2069'

/** Keeps a Latin version label such as `1.2.0-beta` in its own order inside right-to-left text. */
internal fun String.leftToRightIsolated(): String = "$LEFT_TO_RIGHT_ISOLATE$this$POP_DIRECTIONAL_ISOLATE"
