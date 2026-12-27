package app.seerah.ui

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToLong

private const val ARABIC_ZERO_CHAR = '\u0660'
private const val DECIMAL_POINT = '.'
private const val ARABIC_DECIMAL_SEPARATOR = '٫'
private const val SI_KILOBYTE = 1_000.0
private const val SI_ROLLOVER_THRESHOLD = 999.5
private const val TWO_DECIMAL_THRESHOLD = 10.0
private const val ONE_DECIMAL_THRESHOLD = 100.0
private val ARABIC_SIZE_UNITS = arrayOf("ك.ب", "م.ب", "ج.ب")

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

/**
 * Formats a byte count using Arabic SI units (`بايت`, `ك.ب`, `م.ب`, `ج.ب`) and Arabic-Indic
 * numerals regardless of the device system locale, keeping RTL progress text free of mixed Latin units.
 */
fun formatArabicFileSize(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    if (safeBytes < SI_KILOBYTE) {
        return "${safeBytes.toArabicIndicDigits()} بايت"
    }
    var value = safeBytes / SI_KILOBYTE
    var unitIndex = 0
    while (value >= SI_ROLLOVER_THRESHOLD && unitIndex < ARABIC_SIZE_UNITS.lastIndex) {
        value /= SI_KILOBYTE
        unitIndex++
    }
    val pattern = when {
        value < TWO_DECIMAL_THRESHOLD -> "0.00"
        value < ONE_DECIMAL_THRESHOLD -> "0.0"
        else -> "0"
    }
    val formatted = DecimalFormat(pattern, DecimalFormatSymbols(Locale.US))
        .format(value)
        .replace(DECIMAL_POINT, ARABIC_DECIMAL_SEPARATOR)
        .toArabicIndicDigits()
    return "$formatted ${ARABIC_SIZE_UNITS[unitIndex]}"
}
