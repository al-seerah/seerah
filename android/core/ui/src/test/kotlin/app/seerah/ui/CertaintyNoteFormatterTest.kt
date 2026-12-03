package app.seerah.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.domain.CertaintyNote
import app.seerah.model.CalendarAxis
import app.seerah.model.TimelinePoint
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class CertaintyNoteFormatterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun allElevenCertaintyNoteTypes_formatNonBlankArabicStrings() {
        val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)
        val samples: List<CertaintyNote> = listOf(
            CertaintyNote.EndOfYearView(year1Ah),
            CertaintyNote.DatePrecisionYearOnly(year1Ah),
            CertaintyNote.DateApproximate,
            CertaintyNote.DateUnknown,
            CertaintyNote.DateDisputeNote("ملاحظة خلافية"),
            CertaintyNote.GeneralPlaceSpotUnknown(listOf("مكان أ", "مكان ب")),
            CertaintyNote.ExactSpotUnknownNoMarker,
            CertaintyNote.OffMapLocation,
            CertaintyNote.UndocumentedRouteStationsOnly("route-synthetic"),
            CertaintyNote.EstimatedDistanceKm(42.0),
            CertaintyNote.RouteAccuracyNote("مسار تقريبي للتوضيح"),
        )

        val formatted = samples.map { formatCertaintyNote(context, it) }
        assertEquals(11, formatted.size)
        assertTrue(formatted.all { it.isNotBlank() })
        assertTrue(formatted[0].contains("١ هـ"))
        assertTrue(formatted[5].contains("مكان أ، مكان ب"))
        assertTrue(formatted[9].contains("٤٢"))
        assertTrue(formatted[10].contains("مسار تقريبي للتوضيح"))
    }
}
