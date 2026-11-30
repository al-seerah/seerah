package app.seerah.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

private val ProgressRange = 0f..1f
private const val RING_START = -90f
private const val FULL_CIRCLE = 360f

/** Draws [progress] from the layout's start edge and exposes its range to accessibility services. */
@Composable
fun SeerahProgressBar(progress: Float, modifier: Modifier = Modifier, contentDescription: String? = null) {
    val fraction = progress.progressFraction()
    val colors = SeerahTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(SeerahTheme.core.linearProgressHeight)
            .background(colors.borderSubtle, CircleShape)
            .describeProgress(fraction, contentDescription),
    ) {
        if (fraction > 0f) {
            Box(
                Modifier.align(
                    Alignment.CenterStart,
                ).fillMaxWidth(fraction).fillMaxHeight().background(colors.accentMark, CircleShape),
            )
        }
    }
}

/** Fills the supplied bounds with the themed page scrim. */
@Composable
fun SeerahScrim(modifier: Modifier = Modifier) {
    Box(modifier.background(SeerahTheme.colors.scrim.copy(alpha = SeerahTheme.colors.opacityScrim)))
}

/** Draws the three bottom-edge scroll-fade bands in the current page color. */
@Composable
fun SeerahScrollFade(modifier: Modifier = Modifier) {
    val page = SeerahTheme.colors.surfacePage
    Column(modifier.fillMaxWidth()) {
        for (alpha in SeerahTheme.core.fadeAlphas) {
            Box(Modifier.fillMaxWidth().height(SeerahTheme.spacing.s3).background(page.copy(alpha = alpha)))
        }
    }
}

/** Shows a story action inside a slim ring that displays [progress] from zero to one. */
@Composable
fun SeerahStoryProgressButton(
    progress: Float,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ProgressAction(
        progress,
        contentDescription,
        onClick,
        enabled,
        diameter = SeerahTheme.sizes.touch,
        ringDiameter = SeerahTheme.core.storyRingDiameter,
        ringWidth = SeerahTheme.core.storyRingWidth,
        modifier = modifier,
    ) {
        SeerahIcon(SeerahIcons.Story, contentDescription = null, tint = it)
    }
}

/** Shows the index icon button inside a ring that displays [progress] from zero to one. */
@Composable
fun SeerahIndexWithStoryProgressButton(
    progress: Float,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val diameter = SeerahTheme.core.controlBarHeight
    ProgressAction(
        progress, contentDescription, onClick, enabled,
        diameter = diameter,
        ringDiameter = diameter,
        ringWidth = SeerahTheme.core.indexRingWidth,
        modifier = modifier,
        raised = true,
    ) {
        SeerahIcon(SeerahIcons.Book, contentDescription = null, tint = it)
    }
}

@Composable
private fun ProgressAction(
    progress: Float,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean,
    diameter: Dp,
    ringDiameter: Dp,
    ringWidth: Dp,
    modifier: Modifier = Modifier,
    raised: Boolean = false,
    icon: @Composable (Color) -> Unit,
) {
    val fraction = progress.progressFraction()
    val colors = SeerahTheme.colors
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(diameter)
            .controlSurface(interactions, enabled, CircleShape)
            .describeProgress(fraction, description)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (raised) {
            val pressed by interactions.collectIsPressedAsState()
            Box(
                modifier = Modifier.size(SeerahTheme.sizes.touch)
                    .cardShadow(CircleShape)
                    .background(if (enabled && pressed) colors.surfacePressed else colors.surfaceCard, CircleShape)
                    .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, CircleShape),
            )
        }
        Canvas(Modifier.size(ringDiameter)) {
            val stroke = ringWidth.toPx()
            val inset = stroke / 2
            val arcOrigin = Offset(inset, inset)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val sweep = fraction * FULL_CIRCLE * if (layoutDirection == LayoutDirection.Rtl) -1 else 1
            drawCircle(colors.borderSubtle, radius = size.minDimension / 2 - inset, style = Stroke(stroke))
            if (fraction == 1f) {
                drawCircle(colors.accentMark, radius = size.minDimension / 2 - inset, style = Stroke(stroke))
            } else if (fraction > 0f) {
                drawArc(
                    colors.accentMark,
                    RING_START,
                    sweep,
                    false,
                    arcOrigin,
                    arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        icon(if (enabled) colors.iconPrimary else colors.textDisabled)
    }
}

private fun Modifier.describeProgress(progress: Float, description: String?): Modifier = semantics {
    if (description != null) contentDescription = description
    progressBarRangeInfo = ProgressBarRangeInfo(progress, ProgressRange)
}

private fun Float.progressFraction(): Float = if (isNaN()) 0f else coerceIn(ProgressRange)
