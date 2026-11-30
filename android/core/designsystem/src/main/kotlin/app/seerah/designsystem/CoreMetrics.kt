package app.seerah.designsystem

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Measurements defined directly on Components / Core, alongside the shared Penpot tokens. */
internal object CoreMetrics {
    val compactGap = 2.dp
    val textActionGap = 6.dp
    val mediumGap = 10.dp

    val controlBarHeight = 56.dp
    val sheetHandleWidth = 40.dp
    val sheetHandleTop = 10.dp
    val sheetHandleBottom = 6.dp

    val listRowHeight = 72.dp
    val iconRowHeight = 68.dp
    val toggleRowHeight = 64.dp
    val leadingIconSurface = 36.dp

    val previousButtonWidth = 120.dp
    val stepBarHeight = 124.dp
    val stepBarPadding = 14.dp
    val badgePadding = 10.dp
    val excerptHeight = 28.dp
    val uncertainHeight = 30.dp
    val dashLength = 3.dp
    val dashGap = 2.dp

    val bannerHeight = 44.dp
    val bannerStartPadding = 14.dp
    val bannerActionEndPadding = 6.dp

    val switchWidth = 52.dp
    val fieldHeight = 160.dp
    val fieldVerticalPadding = 14.dp

    val linearProgressHeight = 6.dp
    val segmentRadius = 10.dp
    val segmentFontSizes = listOf(14.sp, 18.sp, 22.sp, 26.sp)
    val segmentLineHeightMultiplier = 1.2f

    val fadeAlphas = listOf(0.3f, 0.65f, 0.95f)

    val eventCardHeight = 84.dp
    val situationCardHeight = 222.dp
    val situationTopPadding = 18.dp
    val skeletonRadius = 6.dp
    val skeletonBars = listOf(
        200.dp to 28.dp,
        120.dp to 14.dp,
        null to 1.dp,
        150.dp to 14.dp,
        null to 22.dp,
        null to 22.dp,
        360.dp to 22.dp,
        null to 22.dp,
        300.dp to 22.dp,
        null to 1.dp,
        90.dp to 14.dp,
        180.dp to 16.dp,
    )

    val storyRingDiameter = 40.dp
    val storyRingWidth = 2.5.dp
    val indexRingWidth = 3.dp

    val standardShadowOffset = 2.dp
    val standardShadowBlur = 8.dp
    const val STANDARD_SHADOW_ALPHA = 0.10f
    val deepShadowOffset = 6.dp
    val deepShadowBlur = 20.dp
    const val DEEP_SHADOW_ALPHA = 0.16f
}
