package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset

/** Draws the shared press and focus treatments for a foundation control. */
@Composable
internal fun Modifier.controlSurface(
    interactions: InteractionSource,
    enabled: Boolean,
    shape: Shape,
    background: Color = Color.Transparent,
    outline: Color? = null,
    pressedBackground: Color = SeerahTheme.colors.surfacePressed,
): Modifier {
    val focused by interactions.collectIsFocusedAsState()
    val pressed by interactions.collectIsPressedAsState()
    val surface = background(if (enabled && pressed) pressedBackground else background, shape)
    return when {
        enabled && focused -> surface.border(SeerahTheme.borderWidths.focus, SeerahTheme.colors.focus, shape)
        outline != null -> surface.border(SeerahTheme.borderWidths.hairline, outline, shape)
        else -> surface
    }
}

/** Draws the offset and blur of the Penpot card shadows using the shared shadow color. */
@Composable
internal fun Modifier.cardShadow(shape: Shape, deep: Boolean = false): Modifier {
    val metrics = SeerahTheme.core
    val blur = if (deep) metrics.deepShadowBlur else metrics.standardShadowBlur
    val offset = if (deep) metrics.deepShadowOffset else metrics.standardShadowOffset
    val alpha = if (deep) CoreMetrics.DEEP_SHADOW_ALPHA else CoreMetrics.STANDARD_SHADOW_ALPHA
    return dropShadow(
        shape,
        Shadow(blur, color = SeerahTheme.colors.scrim, offset = DpOffset(Dp.Hairline, offset), alpha = alpha),
    )
}
