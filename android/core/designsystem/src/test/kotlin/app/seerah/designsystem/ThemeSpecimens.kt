package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

private const val PHONE_SWATCH_COLUMNS = 3
private const val TABLET_SWATCH_COLUMNS = 5
private const val SPECIMEN_WEIGHT = 1f
private const val TYPOGRAPHY_COLUMNS = 2
private const val NEUTRAL_SAMPLE = "نَصّ تَجْرِيبِيّ"

/** Shows the semantic colors in groups, with the three opacities composited in the last row. */
@Composable
internal fun ColorSwatches(tablet: Boolean) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val swatches = with(colors) {
        listOf(
            "color.surface.page" to surfacePage,
            "color.surface.card" to surfaceCard,
            "color.surface.base" to surfaceBase,
            "color.surface.sunken" to surfaceSunken,
            "color.surface.selected" to surfaceSelected,
            "color.surface.pressed" to surfacePressed,
            "color.skeleton" to skeleton,
            "color.border.subtle" to borderSubtle,
            "color.border.strong" to borderStrong,
            "color.focus" to focus,
            "color.text.primary" to textPrimary,
            "color.text.secondary" to textSecondary,
            "color.text.muted" to textMuted,
            "color.text.accent" to textAccent,
            "color.text.onAccent" to textOnAccent,
            "color.text.disabled" to textDisabled,
            "color.text.danger" to textDanger,
            "color.text.success" to textSuccess,
            "color.icon.primary" to iconPrimary,
            "color.icon.secondary" to iconSecondary,
            "color.icon.accent" to iconAccent,
            "color.accent.mark" to accentMark,
            "color.action.primary.bg" to actionPrimaryBg,
            "color.action.primary.fg" to actionPrimaryFg,
            "color.action.primary.pressed" to actionPrimaryPressed,
            "color.action.primary.disabledBg" to actionPrimaryDisabledBg,
            "color.action.secondary.border" to actionSecondaryBorder,
            "color.marker.surface" to markerSurface,
            "color.marker.icon" to markerIcon,
            "color.marker.selected" to markerSelected,
            "color.map.route" to mapRoute,
            "color.map.label.place" to mapLabelPlace,
            "color.map.label.region" to mapLabelRegion,
            "color.map.label.water" to mapLabelWater,
            "color.map.water" to mapWater,
            "color.scrim" to scrim,
            "opacity.scrim" to scrim.copy(alpha = opacityScrim),
            "opacity.map.terrainNight" to scrim.copy(alpha = opacityMapTerrainNight),
            "opacity.map.softness" to scrim.copy(alpha = opacityMapSoftness),
        )
    }
    val columns = if (tablet) TABLET_SWATCH_COLUMNS else PHONE_SWATCH_COLUMNS
    Column(
        modifier = Modifier.padding(spacing.s4),
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        for (row in swatches.chunked(columns)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                for ((name, swatch) in row) {
                    Column(Modifier.weight(SPECIMEN_WEIGHT)) {
                        val shape = RoundedCornerShape(SeerahTheme.radius.sm)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(spacing.s6)
                                .background(colors.surfaceBase, shape)
                                .background(swatch, shape)
                                .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape),
                        )
                        SpecimenCaption(name.replace(".", ".\u200B"))
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(SPECIMEN_WEIGHT)) }
            }
        }
    }
}

/** Shows all 13 styles with neutral Arabic text and a two-line sample for the reading styles. */
@Composable
internal fun TypographySpecimen() {
    val typography = SeerahTheme.typography
    val styles = with(typography) {
        listOf(
            "quranVerse" to (quranVerse to "$NEUTRAL_SAMPLE\n$NEUTRAL_SAMPLE"),
            "narration" to (narration to "$NEUTRAL_SAMPLE\n$NEUTRAL_SAMPLE"),
            "appTitle" to (appTitle to NEUTRAL_SAMPLE),
            "headline" to (headline to NEUTRAL_SAMPLE),
            "subtitle" to (subtitle to NEUTRAL_SAMPLE),
            "body" to (body to NEUTRAL_SAMPLE),
            "bodySmall" to (bodySmall to NEUTRAL_SAMPLE),
            "supporting" to (supporting to NEUTRAL_SAMPLE),
            "label" to (label to NEUTRAL_SAMPLE),
            "scaleAndTime" to (scaleAndTime to NEUTRAL_SAMPLE),
            "mapCityLabel" to (mapCityLabel to NEUTRAL_SAMPLE),
            "mapRegionLabel" to (mapRegionLabel to NEUTRAL_SAMPLE),
            "mapWaterLabel" to (mapWaterLabel to NEUTRAL_SAMPLE),
        )
    }
    val spacing = SeerahTheme.spacing
    Column(
        modifier = Modifier.padding(spacing.s4),
        verticalArrangement = Arrangement.spacedBy(spacing.s3),
    ) {
        for (row in styles.chunked(TYPOGRAPHY_COLUMNS)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.s4),
            ) {
                for ((name, specimen) in row) {
                    val (style, sample) = specimen
                    Column(Modifier.weight(SPECIMEN_WEIGHT)) {
                        Text(name, color = SeerahTheme.colors.textSecondary, style = typography.supporting)
                        Text(sample, color = SeerahTheme.colors.textPrimary, style = style)
                    }
                }
                if (row.size < TYPOGRAPHY_COLUMNS) {
                    Box(Modifier.weight(SPECIMEN_WEIGHT))
                }
            }
        }
    }
}

/** Draws an English identifier at a fixed density inside a test legend. */
@Composable
internal fun SpecimenCaption(label: String) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density)) {
        Text(label, color = SeerahTheme.colors.textPrimary, style = SeerahTheme.typography.supporting)
    }
}
