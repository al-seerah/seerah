package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Shows an on/off switch with a caller-provided accessible label and a single toggle target. */
@Composable
fun SeerahSwitch(
    checked: Boolean,
    contentDescription: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .width(SeerahTheme.core.switchWidth)
            .height(SeerahTheme.sizes.touch)
            .controlSurface(interactions, enabled, CircleShape)
            .semantics { this.contentDescription = contentDescription }
            .toggleable(
                checked,
                interactions,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        SwitchTrack(checked, enabled)
    }
}

/** Draws the switch track inside a standalone switch or a larger toggle row. */
@Composable
internal fun SwitchTrack(checked: Boolean, enabled: Boolean) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val trackColor = when {
        !enabled && checked -> colors.actionPrimaryDisabledBg
        checked -> colors.textPrimary
        else -> colors.surfaceSunken
    }
    val knobColor = when {
        !enabled -> colors.textDisabled
        checked -> colors.surfaceCard
        else -> colors.textMuted
    }
    val track = Modifier
        .width(SeerahTheme.core.switchWidth)
        .height(spacing.s8)
        .background(trackColor, CircleShape)
    Box(
        modifier = (
            if (checked) {
                track
            } else {
                track.border(
                    SeerahTheme.borderWidths.hairline,
                    colors.surfacePressed,
                    CircleShape,
                )
            }
            )
            .padding(horizontal = spacing.s1),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(SeerahTheme.sizes.icon).background(knobColor, CircleShape))
    }
}
