package app.seerah.explore

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.seerah.designsystem.SeerahIcon
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToolbarButton
import app.seerah.domain.YearBucket
import app.seerah.model.CalendarAxis
import app.seerah.model.TimelinePoint
import app.seerah.ui.formatEndOfYearLabel
import app.seerah.ui.formatHijriYearLabel
import kotlin.math.roundToInt

private val HANDLE_WIDTH = 36.dp
private val HANDLE_HEIGHT = 4.dp
private val TRACK_HEIGHT = 28.dp
private val TIME_BAR_ELEVATION = 6.dp
private val KNOB_RADIUS_DP = 7.dp
private val EVENT_DOT_RADIUS_DP = 3.5.dp
private val TICK_HALF_HEIGHT_DP = 4.dp

/**
 * Interactive timeline bar matching Penpot `Mobile / Map / Home` and `Tablet / Map / Home`.
 * Supports discrete prev/next event year jumps (`fromScrub = false`), continuous scrubbing
 * (`fromScrub = true`), pulling up year summary, and opening the year picker.
 */
@Composable
fun ExploreTimeBar(
    buckets: List<YearBucket>,
    exploreTime: TimelinePoint?,
    canJumpPrev: Boolean,
    canJumpNext: Boolean,
    onPickTime: (TimelinePoint, Boolean) -> Unit,
    onJumpPrevEventYear: () -> Unit,
    onJumpNextEventYear: () -> Unit,
    onOpenYearPicker: () -> Unit,
    onOpenYearSummary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val currentOnPick by rememberUpdatedState(onPickTime)
    val currentBuckets by rememberUpdatedState(buckets)
    val layoutDirection = LocalLayoutDirection.current

    val yearLabel = exploreTime?.let { formatEndOfYearLabel(context, it) }.orEmpty()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = colors.surfaceCard,
        shadowElevation = TIME_BAR_ELEVATION,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.s3, vertical = spacing.s2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val summaryCd = stringResource(R.string.explore_open_year_summary_cd)
            Box(
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onOpenYearSummary)
                    .semantics { contentDescription = summaryCd }
                    .padding(horizontal = spacing.s4, vertical = spacing.s1),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(HANDLE_WIDTH)
                        .height(HANDLE_HEIGHT)
                        .background(colors.borderSubtle, CircleShape),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SeerahToolbarButton(
                        icon = SeerahIcons.Back,
                        contentDescription = stringResource(R.string.explore_prev_event_year_cd),
                        onClick = onJumpPrevEventYear,
                        enabled = canJumpPrev,
                    )
                    SeerahToolbarButton(
                        icon = SeerahIcons.Next,
                        contentDescription = stringResource(R.string.explore_next_event_year_cd),
                        onClick = onJumpNextEventYear,
                        enabled = canJumpNext,
                    )
                }

                val pickerCd = stringResource(R.string.explore_open_year_picker_cd)
                Row(
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onOpenYearPicker)
                        .semantics { contentDescription = pickerCd }
                        .padding(horizontal = spacing.s3, vertical = spacing.s1),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.s1),
                ) {
                    Text(
                        text = yearLabel,
                        style = typography.label,
                        color = colors.textPrimary,
                    )
                    SeerahIcon(
                        icon = SeerahIcons.ChevronUp,
                        contentDescription = null,
                        tint = colors.iconSecondary,
                    )
                }

                SeerahToolbarButton(
                    icon = SeerahIcons.Info,
                    contentDescription = summaryCd,
                    onClick = onOpenYearSummary,
                    enabled = exploreTime != null,
                )
            }

            if (buckets.isNotEmpty()) {
                val activeIndex = exploreTime?.let { t ->
                    buckets.indexOfFirst { it.yearPoint.continuousYear == t.continuousYear }.takeIf { it >= 0 }
                } ?: 0

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TRACK_HEIGHT)
                        .padding(horizontal = spacing.s2)
                        .pointerInput(buckets, layoutDirection) {
                            detectTapGestures { offset ->
                                val idx = offsetToBucketIndex(
                                    xPx = offset.x,
                                    widthPx = size.width.toFloat(),
                                    count = currentBuckets.size,
                                    rtl = layoutDirection == LayoutDirection.Rtl,
                                )
                                currentOnPick(currentBuckets[idx].yearPoint, false)
                            }
                        }
                        .pointerInput(buckets, layoutDirection) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val idx = offsetToBucketIndex(
                                        xPx = change.position.x,
                                        widthPx = size.width.toFloat(),
                                        count = currentBuckets.size,
                                        rtl = layoutDirection == LayoutDirection.Rtl,
                                    )
                                    currentOnPick(currentBuckets[idx].yearPoint, true)
                                },
                                onDragEnd = {
                                    currentBuckets.getOrNull(activeIndex)?.let {
                                        currentOnPick(it.yearPoint, false)
                                    }
                                },
                            )
                        },
                ) {
                    val count = buckets.size
                    val centerY = size.height / 2f
                    val startX = 0f
                    val endX = size.width
                    drawLine(
                        color = colors.borderSubtle,
                        start = Offset(startX, centerY),
                        end = Offset(endX, centerY),
                        strokeWidth = 2.dp.toPx(),
                    )
                    val tickHalf = TICK_HALF_HEIGHT_DP.toPx()
                    val dotRadius = EVENT_DOT_RADIUS_DP.toPx()
                    val knobRadius = KNOB_RADIUS_DP.toPx()

                    for (i in buckets.indices) {
                        val frac = if (count <= 1) 0.5f else i.toFloat() / (count - 1).toFloat()
                        val x = if (layoutDirection == LayoutDirection.Rtl) {
                            size.width * (1f - frac)
                        } else {
                            size.width * frac
                        }
                        drawLine(
                            color = colors.borderSubtle,
                            start = Offset(x, centerY - tickHalf),
                            end = Offset(x, centerY + tickHalf),
                            strokeWidth = 1.dp.toPx(),
                        )
                        if (buckets[i].hasEvents) {
                            drawCircle(
                                color = colors.textPrimary,
                                radius = dotRadius,
                                center = Offset(x, centerY),
                            )
                        }
                    }

                    val activeFrac = if (count <= 1) 0.5f else activeIndex.toFloat() / (count - 1).toFloat()
                    val knobX = if (layoutDirection == LayoutDirection.Rtl) {
                        size.width * (1f - activeFrac)
                    } else {
                        size.width * activeFrac
                    }
                    drawCircle(
                        color = colors.accentMark,
                        radius = knobRadius,
                        center = Offset(knobX, centerY),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.s2),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val firstLabel = formatHijriYearLabel(context, buckets.first().yearPoint)
                    val lastLabel = formatHijriYearLabel(context, buckets.last().yearPoint)
                    Text(text = firstLabel, style = typography.scaleAndTime, color = colors.textMuted)
                    if (buckets.any { it.yearPoint.axis == CalendarAxis.PRE_HIJRA } &&
                        buckets.any { it.yearPoint.axis == CalendarAxis.HIJRI }
                    ) {
                        Text(
                            text = stringResource(R.string.explore_timeline_pre_birth),
                            style = typography.scaleAndTime,
                            color = colors.textMuted,
                        )
                    }
                    Text(text = lastLabel, style = typography.scaleAndTime, color = colors.textMuted)
                }
            }
        }
    }
}

private fun offsetToBucketIndex(xPx: Float, widthPx: Float, count: Int, rtl: Boolean): Int {
    if (count <= 1 || widthPx <= 0f) return 0
    val rawFrac = (xPx / widthPx).coerceIn(0f, 1f)
    val chronologicalFrac = if (rtl) 1f - rawFrac else rawFrac
    return (chronologicalFrac * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
