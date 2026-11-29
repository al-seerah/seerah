package app.seerah.designsystem

import androidx.compose.foundation.background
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

private const val SWATCH_COLUMNS = 5
private const val SPECIMEN_WEIGHT = 1f
private const val TYPOGRAPHY_COLUMNS = 2
private const val NEUTRAL_SAMPLE = "نَصّ تَجْرِيبِيّ"

/** Shows the semantic colors in groups, with the three opacities composited in the last row. */
@Composable
internal fun ColorSwatches() {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val swatches = with(colors) {
        listOf(
            surfacePage, surfaceCard, surfaceBase, surfaceSunken, surfaceSelected,
            surfacePressed, skeleton, borderSubtle, borderStrong, focus,
            textPrimary, textSecondary, textMuted, textAccent, textOnAccent,
            textDisabled, textDanger, textSuccess, iconPrimary, iconSecondary,
            iconAccent, accentMark, actionPrimaryBg, actionPrimaryFg, actionPrimaryPressed,
            actionPrimaryDisabledBg, actionSecondaryBorder, markerSurface, markerIcon, markerSelected,
            mapRoute, mapLabelPlace, mapLabelRegion, mapLabelWater, mapWater,
            scrim, scrim.copy(alpha = opacityScrim), scrim.copy(alpha = opacityMapTerrainNight),
            scrim.copy(alpha = opacityMapSoftness),
        )
    }
    Column(
        modifier = Modifier.padding(spacing.s4),
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        for (row in swatches.chunked(SWATCH_COLUMNS)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                repeat(SWATCH_COLUMNS) { index ->
                    val swatch = row.getOrElse(index) { Color.Transparent }
                    Box(
                        modifier = Modifier
                            .weight(SPECIMEN_WEIGHT)
                            .height(SeerahTheme.sizes.touch)
                            .background(colors.surfaceBase, RoundedCornerShape(SeerahTheme.radius.sm))
                            .background(swatch, RoundedCornerShape(SeerahTheme.radius.sm)),
                    )
                }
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
            quranVerse to "$NEUTRAL_SAMPLE\n$NEUTRAL_SAMPLE",
            narration to "$NEUTRAL_SAMPLE\n$NEUTRAL_SAMPLE",
            appTitle to NEUTRAL_SAMPLE,
            headline to NEUTRAL_SAMPLE,
            subtitle to NEUTRAL_SAMPLE,
            body to NEUTRAL_SAMPLE,
            bodySmall to NEUTRAL_SAMPLE,
            supporting to NEUTRAL_SAMPLE,
            label to NEUTRAL_SAMPLE,
            scaleAndTime to NEUTRAL_SAMPLE,
            mapCityLabel to NEUTRAL_SAMPLE,
            mapRegionLabel to NEUTRAL_SAMPLE,
            mapWaterLabel to NEUTRAL_SAMPLE,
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
                for ((style, sample) in row) {
                    Text(
                        text = sample,
                        modifier = Modifier.weight(SPECIMEN_WEIGHT),
                        color = SeerahTheme.colors.textPrimary,
                        style = style,
                    )
                }
                if (row.size < TYPOGRAPHY_COLUMNS) {
                    Box(Modifier.weight(SPECIMEN_WEIGHT))
                }
            }
        }
    }
}
