package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp

/** Shows a navigation row with a divider, optional [subtitle], and optional [leadingIcon]. */
@Composable
fun SeerahListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: SeerahIcons? = null,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    val height = when {
        leadingIcon != null -> SeerahTheme.core.iconRowHeight
        subtitle != null -> SeerahTheme.core.listRowHeight
        else -> SeerahTheme.core.controlBarHeight
    }
    ListRowLayout(
        title,
        subtitle,
        enabled,
        height,
        modifier = modifier
            .controlSurface(interactions, enabled, RectangleShape)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        leadingIcon = leadingIcon,
        trailingIcon = SeerahIcons.ChevronForward,
    )
}

/** Shows an option with a divider and a check when [selected]. Group related rows with a selectable group. */
@Composable
fun SeerahOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    ListRowLayout(
        title,
        subtitle,
        enabled,
        SeerahTheme.core.listRowHeight,
        modifier = modifier
            .controlSurface(interactions, enabled, RectangleShape)
            .selectable(
                selected,
                interactions,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        trailingIcon = if (selected) SeerahIcons.Check else null,
    )
}

/** Shows a switch and divider. The label and switch share one toggle target. */
@Composable
fun SeerahToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactions = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SeerahTheme.core.toggleRowHeight - SeerahTheme.borderWidths.hairline)
                .controlSurface(interactions, enabled, RectangleShape)
                .toggleable(
                    checked,
                    interactions,
                    indication = null,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = onCheckedChange,
                )
                .padding(vertical = SeerahTheme.spacing.s1),
            horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                Modifier.weight(1f),
                style = SeerahTheme.typography.body,
                color = if (enabled) SeerahTheme.colors.textPrimary else SeerahTheme.colors.textDisabled,
            )
            SwitchTrack(checked, enabled)
        }
        CoreDivider()
    }
}

@Composable
private fun ListRowLayout(
    title: String,
    subtitle: String?,
    enabled: Boolean,
    height: Dp,
    modifier: Modifier = Modifier,
    leadingIcon: SeerahIcons? = null,
    trailingIcon: SeerahIcons? = null,
) {
    val colors = SeerahTheme.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = height - SeerahTheme.borderWidths.hairline)
                .padding(vertical = SeerahTheme.spacing.s1),
            horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Box(
                    Modifier.size(SeerahTheme.core.leadingIconSurface).background(colors.surfaceSunken, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    SeerahIcon(
                        leadingIcon,
                        contentDescription = null,
                        tint = if (enabled) colors.iconPrimary else colors.textDisabled,
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeerahTheme.core.compactGap)) {
                Text(
                    title,
                    style = SeerahTheme.typography.subtitle,
                    color = if (enabled) colors.textPrimary else colors.textDisabled,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = SeerahTheme.typography.bodySmall,
                        color = if (enabled) colors.textSecondary else colors.textDisabled,
                    )
                }
            }
            if (trailingIcon != null) {
                SeerahIcon(
                    trailingIcon,
                    contentDescription = null,
                    tint = if (enabled) colors.iconSecondary else colors.textDisabled,
                )
            }
        }
        CoreDivider()
    }
}

/** Draws the shared hairline treatment for lists and reader blocks. */
@Composable
internal fun CoreDivider() {
    HorizontalDivider(thickness = SeerahTheme.borderWidths.hairline, color = SeerahTheme.colors.borderSubtle)
}
