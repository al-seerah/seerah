package app.seerah.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import app.seerah.model.CalendarAxis
import app.seerah.model.HistoricalDate
import app.seerah.model.TimelinePoint

private val HIJRI_MONTH_STRING_IDS = intArrayOf(
    R.string.hijri_month_1,
    R.string.hijri_month_2,
    R.string.hijri_month_3,
    R.string.hijri_month_4,
    R.string.hijri_month_5,
    R.string.hijri_month_6,
    R.string.hijri_month_7,
    R.string.hijri_month_8,
    R.string.hijri_month_9,
    R.string.hijri_month_10,
    R.string.hijri_month_11,
    R.string.hijri_month_12,
)

/** Returns the localized Arabic Hijri month name for [month] in `1..12`. */
fun formatHijriMonthName(context: Context, month: Int): String {
    require(month in 1..HIJRI_MONTH_STRING_IDS.size) { "Hijri month must be 1..12, got $month." }
    return context.getString(HIJRI_MONTH_STRING_IDS[month - 1])
}

/** Formats only the calendar year of [point], optionally appending sourced [prophethoodYear]. */
fun formatHijriYearLabel(context: Context, point: TimelinePoint, prophethoodYear: Int? = null): String {
    val yearDigits = point.year.toArabicIndicDigits()
    return when (point.axis) {
        CalendarAxis.HIJRI -> context.getString(R.string.date_hijri_year, yearDigits)

        CalendarAxis.PRE_HIJRA -> {
            if (prophethoodYear != null) {
                context.getString(
                    R.string.date_pre_hijra_with_prophethood,
                    yearDigits,
                    prophethoodYear.toArabicIndicDigits(),
                )
            } else {
                context.getString(R.string.date_pre_hijra_year, yearDigits)
            }
        }
    }
}

/** Formats an end-of-year map indicator (`نهاية ١ هـ` / `نهاية ١ ق.هـ`). */
fun formatEndOfYearLabel(context: Context, point: TimelinePoint): String {
    val yearOnly = formatHijriYearLabel(context, point.yearOnly(), prophethoodYear = null)
    return context.getString(R.string.date_end_of_year, yearOnly)
}

/** Formats [point] at its exact documented precision without inventing missing month or day fields. */
fun formatTimelinePoint(context: Context, point: TimelinePoint, prophethoodYear: Int? = null): String {
    val yearText = formatHijriYearLabel(context, point, prophethoodYear)
    val month = point.month ?: return yearText
    val monthName = formatHijriMonthName(context, month)
    val day = point.day
    return if (day != null) {
        context.getString(R.string.date_day_month_year, day.toArabicIndicDigits(), monthName, yearText)
    } else {
        context.getString(R.string.date_month_year, monthName, yearText)
    }
}

/** Formats [date] for event cards, headers, and timelines with optional approximate marking. */
fun formatHistoricalDate(context: Context, date: HistoricalDate, markApproximate: Boolean = true): String {
    val base = when (date) {
        is HistoricalDate.Unknown -> {
            val proph = date.prophethoodYear
            if (proph != null) {
                context.getString(
                    R.string.date_pre_hijra_with_prophethood,
                    "?".toArabicIndicDigits(),
                    proph.toArabicIndicDigits(),
                )
            } else {
                context.getString(R.string.date_unknown)
            }
        }

        is HistoricalDate.Year -> formatTimelinePoint(context, date.point, date.prophethoodYear)

        is HistoricalDate.Month -> formatTimelinePoint(context, date.point, date.prophethoodYear)

        is HistoricalDate.Day -> formatTimelinePoint(context, date.point, date.prophethoodYear)
    }
    return if (markApproximate && date.approximate && date !is HistoricalDate.Unknown) {
        context.getString(R.string.date_approximate_label, base)
    } else {
        base
    }
}

/** Formats [TimelinePoint] inside Compose UI using the active Android [Context]. */
@Composable
fun rememberFormattedTimelinePoint(point: TimelinePoint, prophethoodYear: Int? = null): String =
    formatTimelinePoint(LocalContext.current, point, prophethoodYear)

/** Formats [HistoricalDate] inside Compose UI using the active Android [Context]. */
@Composable
fun rememberFormattedHistoricalDate(date: HistoricalDate, markApproximate: Boolean = true): String =
    formatHistoricalDate(LocalContext.current, date, markApproximate)
