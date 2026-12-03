package app.seerah.ui

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToLong

private const val ARABIC_ZERO_CHAR = '\u0660'
private const val DECIMAL_POINT = '.'
private const val ARABIC_DECIMAL_SEPARATOR = '٫'

/** Converts ASCII digits `0..9` in this string to Arabic-Indic digits `٠..٩`. */
fun String.toArabicIndicDigits(): String = buildString(length) {
    for (ch in this@toArabicIndicDigits) {
        append(
            if (ch in '0'..'9') {
                (ARABIC_ZERO_CHAR.code + (ch.code - '0'.code)).toChar()
            } else {
                ch
            },
        )
    }
}

/** Formats this integer using Arabic-Indic numerals (`٠..٩`). */
fun Int.toArabicIndicDigits(): String = toString().toArabicIndicDigits()

/** Formats this long integer using Arabic-Indic numerals (`٠..٩`). */
fun Long.toArabicIndicDigits(): String = toString().toArabicIndicDigits()

/** Formats a numeric distance in kilometres using Arabic-Indic digits (rounded when whole). */
fun formatArabicDistanceKmNumber(distanceKm: Double): String {
    require(distanceKm.isFinite() && distanceKm >= 0.0) {
        "Distance in km must be finite and non-negative: $distanceKm"
    }
    val rounded = distanceKm.roundToLong()
    return if (kotlin.math.abs(distanceKm - rounded.toDouble()) < 0.05) {
        rounded.toArabicIndicDigits()
    } else {
        val formatter = DecimalFormat("0.0", DecimalFormatSymbols(Locale.US))
        formatter.format(distanceKm).replace(DECIMAL_POINT, ARABIC_DECIMAL_SEPARATOR).toArabicIndicDigits()
    }
}
