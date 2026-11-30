package app.seerah.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

// The theme provides semantic roles to any descendant, just like MaterialTheme.
private val LocalSeerahColors = staticCompositionLocalOf<SeerahColors> {
    error("SeerahTheme.colors requires a SeerahTheme")
}

private val dayColorScheme = SeerahColorTokens.day.toMaterialColorScheme(isNight = false)
private val nightColorScheme = SeerahColorTokens.night.toMaterialColorScheme(isNight = true)

private val materialTypography = Typography(
    displayLarge = SeerahTypography.appTitle,
    displayMedium = SeerahTypography.headline,
    displaySmall = SeerahTypography.subtitle,
    headlineLarge = SeerahTypography.headline,
    headlineMedium = SeerahTypography.headline,
    headlineSmall = SeerahTypography.subtitle,
    titleLarge = SeerahTypography.headline,
    titleMedium = SeerahTypography.subtitle,
    titleSmall = SeerahTypography.label,
    bodyLarge = SeerahTypography.body,
    bodyMedium = SeerahTypography.body,
    bodySmall = SeerahTypography.bodySmall,
    labelLarge = SeerahTypography.label,
    labelMedium = SeerahTypography.supporting,
    labelSmall = SeerahTypography.supporting,
)

private val materialShapes = Shapes(
    extraSmall = RoundedCornerShape(SeerahRadius.sm),
    small = RoundedCornerShape(SeerahRadius.sm),
    medium = RoundedCornerShape(SeerahRadius.md),
    large = RoundedCornerShape(SeerahRadius.lg),
    extraLarge = RoundedCornerShape(SeerahRadius.xl),
)

/**
 * Applies Penpot's semantic tokens and the corresponding Material 3 theme.
 * [isNight] follows the system setting by default and can be set explicitly for previews and tests.
 */
@Composable
fun SeerahTheme(isNight: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (isNight) SeerahColorTokens.night else SeerahColorTokens.day
    CompositionLocalProvider(LocalSeerahColors provides colors) {
        MaterialTheme(
            colorScheme = if (isNight) nightColorScheme else dayColorScheme,
            typography = materialTypography,
            shapes = materialShapes,
            content = content,
        )
    }
}

/** Access to the Seerah design tokens used by composables. */
object SeerahTheme {
    /** Semantic colors and opacities for the current Day or Night theme. */
    val colors: SeerahColors
        @Composable
        @ReadOnlyComposable
        get() = LocalSeerahColors.current

    /** The 13 Arabic text styles. */
    val typography: SeerahTypography get() = SeerahTypography

    /** Spacing on the Penpot grid. */
    val spacing: SeerahSpacing get() = SeerahSpacing

    /** Corner radii. */
    val radius: SeerahRadius get() = SeerahRadius

    /** Border widths, including the focus outline. */
    val borderWidths: SeerahBorderWidths get() = SeerahBorderWidths

    /** Measurements specific to the core component boards. */
    internal val core: CoreMetrics get() = CoreMetrics

    /** Touch target and icon sizes. */
    val sizes: SeerahSizes get() = SeerahSizes
}
