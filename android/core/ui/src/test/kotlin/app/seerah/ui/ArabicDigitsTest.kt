package app.seerah.ui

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
}
