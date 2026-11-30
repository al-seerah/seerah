package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection

/** Shows a screen heading and back action, with optional [actions] at the end edge. */
@Composable
fun SeerahScreenTopBar(
    title: String,
    backDescription: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    TopBar(
        title,
        backDescription,
        onBack,
        SeerahTheme.typography.subtitle,
        reader = false,
        modifier = modifier,
        actions = actions,
    )
}

/**
 * Shows a compact reader heading and back action. Supply [actions] in the board's
 * left-to-right order (copy, share, text size). Each action keeps the screen's layout direction.
 */
@Composable
fun SeerahReaderTopBar(
    title: String,
    backDescription: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
) {
    TopBar(
        title,
        backDescription,
        onBack,
        SeerahTheme.typography.bodySmall,
        reader = true,
        modifier = modifier,
        actions = actions,
    )
}

@Composable
private fun TopBar(
    title: String,
    backDescription: String,
    onBack: () -> Unit,
    style: TextStyle,
    reader: Boolean,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    val spacing = SeerahTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SeerahTheme.core.controlBarHeight)
            .padding(horizontal = spacing.s3, vertical = spacing.s1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeerahToolbarButton(SeerahIcons.Back, backDescription, onBack)
        Text(
            title,
            modifier = Modifier.padding(start = spacing.s1).weight(1f).semantics { heading() },
            style = style,
            color = if (reader) SeerahTheme.colors.textSecondary else SeerahTheme.colors.textPrimary,
        )
        if (reader) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row {
                    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection, content = actions)
                }
            }
        } else {
            Row(content = { actions() })
        }
    }
}

/** Shows a centered sheet handle, the sheet heading, and a close action. */
@Composable
fun SeerahSheetHeader(title: String, closeDescription: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val spacing = SeerahTheme.spacing
    val metrics = SeerahTheme.core
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .padding(top = metrics.sheetHandleTop, bottom = metrics.sheetHandleBottom)
                .width(metrics.sheetHandleWidth)
                .height(spacing.s1)
                .background(SeerahTheme.colors.borderSubtle, CircleShape),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = metrics.controlBarHeight)
                .padding(start = spacing.s6, end = spacing.s3),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                modifier = Modifier.padding(start = spacing.s1).weight(1f).semantics { heading() },
                style = SeerahTheme.typography.headline,
                color = SeerahTheme.colors.textPrimary,
            )
            SeerahToolbarButton(SeerahIcons.Close, closeDescription, onClose)
        }
    }
}
