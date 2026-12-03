package app.seerah.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.model.CalendarAxis
import app.seerah.model.HistoricalDate
import app.seerah.model.TimelinePoint
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class HijriDateFormatterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun hijriAndPreHijraYears_formatWithAndWithoutProphethoodYear() {
        assertEquals("١ هـ", formatHijriYearLabel(context, TimelinePoint(CalendarAxis.HIJRI, year = 1)))
        assertEquals("٥ ق.هـ", formatHijriYearLabel(context, TimelinePoint(CalendarAxis.PRE_HIJRA, year = 5)))
        assertEquals(
            "١٠ ق.هـ · السنة ٤ من البعثة",
            formatHijriYearLabel(context, TimelinePoint(CalendarAxis.PRE_HIJRA, year = 10), prophethoodYear = 4),
        )
        assertEquals(
            "نهاية ٢ هـ",
            formatEndOfYearLabel(context, TimelinePoint(CalendarAxis.HIJRI, year = 2, month = 9)),
        )
    }

    @Test
    fun monthAndDayPrecision_useHijriMonthsWithoutInventingMissingDay() {
        assertEquals(
            "رمضان ٢ هـ",
            formatTimelinePoint(context, TimelinePoint(CalendarAxis.HIJRI, year = 2, month = 9)),
        )
        assertEquals(
            "٥ محرم ١ هـ",
            formatTimelinePoint(context, TimelinePoint(CalendarAxis.HIJRI, year = 1, month = 1, day = 5)),
        )
        assertFailsWith<IllegalArgumentException> { formatHijriMonthName(context, 13) }
    }

    @Test
    fun historicalDates_preserveApproximateAndUnknownStates() {
        val approxYear = HistoricalDate.Year(
            point = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 53),
            approximate = true,
        )
        assertEquals("٥٣ ق.هـ (تقريبًا)", formatHistoricalDate(context, approxYear))
        assertEquals("التاريخ غير محدد", formatHistoricalDate(context, HistoricalDate.Unknown()))
    }
}
