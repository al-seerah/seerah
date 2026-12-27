package app.seerah.ui

import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import org.junit.Test

class ArabicDigitsTest {
    @Test
    fun intsAndStrings_convertAsciiDigitsToArabicIndic() {
        assertEquals("٠١٢٣٤٥٦٧٨٩", "0123456789".toArabicIndicDigits())
        assertEquals("٥٣", 53.toArabicIndicDigits())
        assertEquals("١٤٤٨", 1448L.toArabicIndicDigits())
    }

    @Test
    fun distanceKm_roundsWholeAndFormatsDecimalWithArabicSeparator() {
        assertEquals("٥٠", formatArabicDistanceKmNumber(50.0))
        assertEquals("٣٨٠", formatArabicDistanceKmNumber(380.02))
        assertEquals("١٢٫٥", formatArabicDistanceKmNumber(12.5))
        assertFailsWith<IllegalArgumentException> { formatArabicDistanceKmNumber(-1.0) }
        assertFailsWith<IllegalArgumentException> { formatArabicDistanceKmNumber(Double.NaN) }
    }

    @Test
    fun fileSize_formatsArabicUnitsIndependentOfDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            assertEquals("٠ بايت", formatArabicFileSize(0L))
            assertEquals("٥١٢ بايت", formatArabicFileSize(512L))
            assertEquals("١٫٠٠ ك.ب", formatArabicFileSize(1_000L))
            assertEquals("١٫٠٠ م.ب", formatArabicFileSize(999_999L))
            assertEquals("١٥٫٥ م.ب", formatArabicFileSize(15_480_000L))
            assertEquals("١٠٧ م.ب", formatArabicFileSize(107_000_000L))
            assertEquals("١٫٤٧ ج.ب", formatArabicFileSize(1_470_105_454L))
            assertEquals("٠ بايت", formatArabicFileSize(-5L))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
