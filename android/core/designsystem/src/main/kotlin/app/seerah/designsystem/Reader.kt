package app.seerah.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/** Shows a heading that reveals [content] in a sunken panel. [expansionDescription] names its current state. */
@Composable
fun SeerahExpandableSection(
    title: String,
    expanded: Boolean,
    expansionDescription: String,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val interactions = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth()) {
        CoreDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SeerahTheme.core.controlBarHeight - SeerahTheme.borderWidths.hairline)
                .controlSurface(interactions, enabled, RectangleShape)
                .semantics {
                    heading()
                    stateDescription = expansionDescription
                }
                .clickable(interactions, indication = null, enabled = enabled, role = Role.Button) {
                    onExpandedChange(!expanded)
                }
                .padding(vertical = spacing.s1),
            horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = SeerahTheme.typography.label,
                color = if (enabled) colors.textPrimary else colors.textDisabled,
            )
            SeerahIcon(
                if (expanded) SeerahIcons.ChevronUp else SeerahIcons.Down,
                contentDescription = null,
                tint = if (enabled) colors.iconSecondary else colors.textDisabled,
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .padding(vertical = spacing.s2)
                    .fillMaxWidth()
                    .background(colors.surfaceSunken, RoundedCornerShape(SeerahTheme.radius.md))
                    .padding(spacing.s4),
                verticalArrangement = Arrangement.spacedBy(SeerahTheme.core.textActionGap),
            ) {
                content()
            }
        }
    }
}

/** Shows the label, source and optional reference supplied by the reading feature. */
@Composable
fun SeerahReaderSource(label: String, source: String, modifier: Modifier = Modifier, reference: String? = null) {
    val colors = SeerahTheme.colors
    val type = SeerahTheme.typography
    val spacing = SeerahTheme.spacing
    Column(modifier.fillMaxWidth()) {
        CoreDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s1),
        ) {
            Text(label, Modifier.semantics { heading() }, style = type.supporting, color = colors.textSecondary)
            Text(source, style = type.label, color = colors.textPrimary)
            if (reference != null) Text(reference, style = type.supporting, color = colors.textSecondary)
        }
    }
}

/** Shows the full-narration action with the forward arrow at the end of its label. */
@Composable
fun SeerahFullNarrationLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val foreground = if (enabled) colors.textAccent else colors.textDisabled
    val interactions = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SeerahTheme.sizes.touch)
            .controlSurface(interactions, enabled, RoundedCornerShape(SeerahTheme.radius.md))
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = SeerahTheme.spacing.s1),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.core.textActionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f, fill = false), style = SeerahTheme.typography.label, color = foreground)
        SeerahIcon(SeerahIcons.Next, contentDescription = null, tint = foreground)
    }
}

/** Shows the caller-formatted [counter] above the previous and next step actions. */
@Composable
fun SeerahReaderStepBar(
    counter: String,
    previousLabel: String,
    nextLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    previousEnabled: Boolean = true,
    nextEnabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val metrics = SeerahTheme.core
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = metrics.stepBarHeight).background(colors.surfaceCard),
    ) {
        CoreDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = SeerahTheme.spacing.s6,
                vertical = metrics.stepBarPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(metrics.mediumGap),
        ) {
            Text(counter, style = SeerahTheme.typography.label, color = colors.textAccent)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val previousLimit = maxWidth / 2
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SeerahSecondaryButton(
                        previousLabel,
                        onPrevious,
                        Modifier.widthIn(min = minOf(metrics.previousButtonWidth, previousLimit), max = previousLimit),
                        enabled = previousEnabled,
                        icon = SeerahIcons.Back,
                    )
                    SeerahPrimaryButton(
                        nextLabel,
                        onNext,
                        Modifier.weight(1f),
                        enabled = nextEnabled,
                        icon = SeerahIcons.Next,
                    )
                }
            }
        }
    }
}

/** Draws the static reader skeleton and announces loading with [contentDescription]. */
@Composable
fun SeerahReaderLoadingSkeleton(contentDescription: String, modifier: Modifier = Modifier) {
    val metrics = SeerahTheme.core
    val shape = RoundedCornerShape(metrics.skeletonRadius)
    Column(
        modifier = modifier.fillMaxWidth().semantics {
            this.contentDescription = contentDescription
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s3),
    ) {
        for ((width, height) in metrics.skeletonBars) {
            val barWidth = if (width == null) Modifier.fillMaxWidth() else Modifier.widthIn(max = width).fillMaxWidth()
            Box(barWidth.height(height).background(SeerahTheme.colors.skeleton, shape))
        }
    }
}
