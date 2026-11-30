package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** Shows a label for a reading excerpt. */
@Composable
fun SeerahExcerptBadge(label: String, modifier: Modifier = Modifier) {
    Badge(label, uncertain = false, modifier = modifier)
}

/** Shows a dashed badge for a place whose exact position is uncertain. */
@Composable
fun SeerahUncertainPlaceBadge(label: String, modifier: Modifier = Modifier) {
    Badge(label, uncertain = true, modifier = modifier)
}

@Composable
private fun Badge(label: String, uncertain: Boolean, modifier: Modifier = Modifier) {
    val colors = SeerahTheme.colors
    val metrics = SeerahTheme.core
    val radius = SeerahTheme.radius.md
    val border = SeerahTheme.borderWidths.hairline
    val shape = RoundedCornerShape(radius)
    val outline = if (uncertain) {
        Modifier.dashedBadgeOutline(colors.textAccent, border, radius, metrics.dashLength, metrics.dashGap)
    } else {
        Modifier.border(border, colors.borderSubtle, shape)
    }
    Row(
        modifier = modifier
            .heightIn(min = if (uncertain) metrics.uncertainHeight else metrics.excerptHeight)
            .background(colors.surfaceSunken, shape)
            .then(outline)
            .padding(horizontal = metrics.badgePadding, vertical = metrics.compactGap),
        horizontalArrangement = Arrangement.spacedBy(metrics.textActionGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (uncertain) SeerahIcon(SeerahIcons.MapPinUncertain, contentDescription = null, tint = colors.iconAccent)
        Text(label, style = SeerahTheme.typography.supporting, color = colors.textSecondary)
    }
}

/** Inset the centered dash stroke so its outer edge matches the badge shape. */
private fun Modifier.dashedBadgeOutline(color: Color, width: Dp, radius: Dp, dashLength: Dp, gap: Dp): Modifier =
    drawWithCache {
        val stroke = width.toPx()
        val inset = stroke / 2
        val corner = CornerRadius((radius.toPx() - inset).coerceAtLeast(0f))
        val effect = PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gap.toPx()))
        onDrawWithContent {
            drawContent()
            drawRoundRect(
                color = color,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = corner,
                style = Stroke(stroke, pathEffect = effect),
            )
        }
    }
