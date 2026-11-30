package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** Shows an event entry with its [icon], title, metadata and forward action. */
@Composable
fun SeerahEventCompactCard(
    title: String,
    metadata: String,
    icon: SeerahIcons,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val type = SeerahTheme.typography
    val interactions = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(SeerahTheme.radius.lg)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SeerahTheme.core.eventCardHeight)
            .cardShadow(shape)
            .controlSurface(interactions, enabled, shape, colors.surfaceCard, colors.borderSubtle)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(spacing.s4),
        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeerahIcon(icon, contentDescription = null, tint = if (enabled) colors.iconPrimary else colors.textDisabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeerahTheme.core.compactGap)) {
            Text(title, style = type.subtitle, color = if (enabled) colors.textPrimary else colors.textDisabled)
            Text(metadata, style = type.bodySmall, color = if (enabled) colors.textSecondary else colors.textDisabled)
        }
        SeerahIcon(
            SeerahIcons.ChevronForward,
            contentDescription = null,
            tint = if (enabled) colors.iconSecondary else colors.textDisabled,
        )
    }
}

/** Shows a situation summary and a read action, with an optional [uncertainPlaceLabel]. */
@Composable
fun SeerahSituationCard(
    title: String,
    metadata: String,
    body: String,
    readLabel: String,
    onRead: () -> Unit,
    modifier: Modifier = Modifier,
    uncertainPlaceLabel: String? = null,
    readEnabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val metrics = SeerahTheme.core
    val type = SeerahTheme.typography
    val shape = RoundedCornerShape(SeerahTheme.radius.xl)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = metrics.situationCardHeight)
            .cardShadow(shape, deep = true)
            .background(colors.surfaceCard, shape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
            .padding(start = spacing.s5, top = metrics.situationTopPadding, end = spacing.s5, bottom = spacing.s4),
        verticalArrangement = Arrangement.spacedBy(metrics.mediumGap),
    ) {
        Text(metadata, style = type.supporting, color = colors.textSecondary)
        Text(title, Modifier.semantics { heading() }, style = type.headline, color = colors.textPrimary)
        if (uncertainPlaceLabel != null) SeerahUncertainPlaceBadge(uncertainPlaceLabel)
        Text(body, style = type.bodySmall, color = colors.textSecondary)
        SeerahPrimaryButton(readLabel, onRead, Modifier.fillMaxWidth(), enabled = readEnabled, icon = SeerahIcons.Book)
    }
}

/** Shows an inline informational message with a decorative information icon. */
@Composable
fun SeerahInfoBanner(message: String, modifier: Modifier = Modifier) {
    val colors = SeerahTheme.colors
    val shape = RoundedCornerShape(SeerahTheme.radius.md)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SeerahTheme.core.bannerHeight)
            .cardShadow(shape)
            .background(colors.surfaceCard, shape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
            .padding(horizontal = SeerahTheme.core.bannerStartPadding, vertical = SeerahTheme.spacing.s1),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeerahIcon(SeerahIcons.Info, contentDescription = null, tint = colors.iconSecondary)
        Text(message, style = SeerahTheme.typography.bodySmall, color = colors.textPrimary)
    }
}

/** Shows the layer-hidden message and a caller-provided action. */
@Composable
fun SeerahLayerHiddenBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionEnabled: Boolean = true,
) {
    val colors = SeerahTheme.colors
    val metrics = SeerahTheme.core
    val shape = RoundedCornerShape(SeerahTheme.radius.md)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cardShadow(shape)
            .background(colors.surfaceCard, shape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
            .padding(start = metrics.bannerStartPadding, end = metrics.bannerActionEndPadding),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            message,
            modifier = Modifier.weight(1f).padding(vertical = SeerahTheme.spacing.s1),
            style = SeerahTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        SeerahTextButton(actionLabel, onAction, enabled = actionEnabled)
    }
}
