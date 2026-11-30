package app.seerah.designsystem

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign

/** Shows an icon on a raised card surface. [contentDescription] names the action. */
@Composable
fun SeerahIconButton(
    icon: SeerahIcons,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconControl(icon, contentDescription, onClick, enabled, raised = true, modifier = modifier)
}

/** Shows a bare icon action, such as a back, close, or reader toolbar action. */
@Composable
fun SeerahToolbarButton(
    icon: SeerahIcons,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconControl(icon, contentDescription, onClick, enabled, raised = false, modifier = modifier)
}

@Composable
private fun IconControl(
    icon: SeerahIcons,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean,
    raised: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val target = modifier.size(SeerahTheme.sizes.touch)
    val surface = if (raised) target.cardShadow(CircleShape) else target
    Box(
        modifier = surface
            .controlSurface(
                interactions,
                enabled,
                CircleShape,
                background = if (raised) colors.surfaceCard else Color.Transparent,
                outline = if (raised) colors.borderSubtle else null,
            )
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SeerahIcon(icon, contentDescription, tint = if (enabled) colors.iconPrimary else colors.textDisabled)
    }
}

/** Shows the filled primary action, optionally with a decorative icon at the start edge. */
@Composable
fun SeerahPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: SeerahIcons? = null,
) {
    ActionButton(label, onClick, enabled, icon, ActionStyle.Primary, modifier)
}

/** Shows the outlined secondary action, optionally with a decorative icon at the start edge. */
@Composable
fun SeerahSecondaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: SeerahIcons? = null,
) {
    ActionButton(label, onClick, enabled, icon, ActionStyle.Secondary, modifier)
}

/** Shows a compact text action, optionally with a decorative icon at the start edge. */
@Composable
fun SeerahTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: SeerahIcons? = null,
) {
    ActionButton(label, onClick, enabled, icon, ActionStyle.Text, modifier)
}

private enum class ActionStyle { Primary, Secondary, Text }

@Composable
private fun ActionButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    icon: SeerahIcons?,
    style: ActionStyle,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val foreground = when {
        !enabled -> colors.textDisabled
        style == ActionStyle.Primary -> colors.actionPrimaryFg
        style == ActionStyle.Text -> colors.textAccent
        else -> colors.textPrimary
    }
    val background = when {
        style != ActionStyle.Primary -> Color.Transparent
        enabled -> colors.actionPrimaryBg
        else -> colors.actionPrimaryDisabledBg
    }
    val padding = if (style == ActionStyle.Text) SeerahTheme.spacing.s2 else SeerahTheme.spacing.s4
    val gap = if (style == ActionStyle.Text) SeerahTheme.core.textActionGap else SeerahTheme.spacing.s2
    val touch = SeerahTheme.sizes.touch
    Row(
        modifier = modifier
            .sizeIn(minWidth = touch, minHeight = touch)
            .controlSurface(
                interactions,
                enabled,
                RoundedCornerShape(SeerahTheme.radius.md),
                background,
                outline = if (style == ActionStyle.Secondary) colors.actionSecondaryBorder else null,
                pressedBackground = if (style ==
                    ActionStyle.Primary
                ) {
                    colors.actionPrimaryPressed
                } else {
                    colors.surfacePressed
                },
            )
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = padding, vertical = SeerahTheme.spacing.s1),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) SeerahIcon(icon, contentDescription = null, tint = foreground)
        Text(label, color = foreground, style = SeerahTheme.typography.label, textAlign = TextAlign.Center)
    }
}
