package app.seerah.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceKind
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private const val ARABIC_ZERO_CODE = 0x0660
private const val REGION_ALPHA = 66 // ~26% per Penpot Spec / Map labels
private const val STROKE_DP = 1.5f
private const val HALO_DP = 2.5f
private const val PRIMARY_PLACE_TEXT_SP = 17f
private const val SECONDARY_PLACE_TEXT_SP = 14f
private const val GHOST_PLACE_TEXT_SP = 12f
private const val REGION_TEXT_SP = 28f
private const val EVENT_PILL_TEXT_SP = 13f
private const val EVENT_NUMBER_TEXT_SP = 14f
private const val STANDARD_MARKER_DP = 32f
private const val HIGHLIGHT_MARKER_DP = 44f
private const val EVENT_MARKER_DP = 36f
private const val STATION_BADGE_DP = 24f
private const val STATION_NUMBER_TEXT_SP = 12f
private const val ARROW_SIZE_DP = 26f
private const val LABEL_GAP_DP = 2f
private const val PILL_PADDING_H_DP = 10f
private const val PILL_PADDING_V_DP = 4f
private const val PILL_RADIUS_DP = 10f

/**
 * Renders crisp Arabic map labels and markers onto Android [Bitmap]s via Android's text shaping
 * engine so connected Arabic script never breaks ([Spec / Map labels]).
 */
internal object MapLabelRenderer {
    fun renderPlaceLabel(
        name: String,
        ghostPreviousName: String?,
        prominence: Int,
        style: MapSceneStyle,
        density: Float,
    ): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val mainSp = if (prominence <= 1) PRIMARY_PLACE_TEXT_SP else SECONDARY_PLACE_TEXT_SP
        val mainPaint = textPaint(
            textSizePx = mainSp * safeDensity,
            color = style.placeLabelColor,
            typeface = style.placeTypeface ?: Typeface.DEFAULT_BOLD,
        )
        val haloPaint = TextPaint(mainPaint).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = HALO_DP * safeDensity
            strokeJoin = Paint.Join.ROUND
            color = style.placeLabelHaloColor
        }
        val ghostPaint = if (!ghostPreviousName.isNullOrBlank()) {
            textPaint(
                textSizePx = GHOST_PLACE_TEXT_SP * safeDensity,
                color = style.ghostLabelColor,
                typeface = style.placeTypeface ?: Typeface.DEFAULT,
            ).apply {
                flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
            }
        } else {
            null
        }

        val pad = ceil(HALO_DP * safeDensity).toInt()
        val mainWidth = mainPaint.measureText(name)
        val mainMetrics = mainPaint.fontMetrics
        val mainHeight = mainMetrics.descent - mainMetrics.ascent

        val ghostWidth = ghostPaint?.measureText(ghostPreviousName) ?: 0f
        val ghostMetrics = ghostPaint?.fontMetrics
        val ghostHeight = if (ghostMetrics != null) ghostMetrics.descent - ghostMetrics.ascent else 0f
        val gap = if (ghostPaint != null) LABEL_GAP_DP * safeDensity else 0f

        val width = max(1, ceil(max(mainWidth, ghostWidth) + pad * 2).toInt())
        val height = max(1, ceil(mainHeight + gap + ghostHeight + pad * 2).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val mainBaseline = pad - mainMetrics.ascent
        val centerX = width / 2f
        haloPaint.textAlign = Paint.Align.CENTER
        mainPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(name, centerX, mainBaseline, haloPaint)
        canvas.drawText(name, centerX, mainBaseline, mainPaint)

        if (ghostPaint != null && ghostMetrics != null && !ghostPreviousName.isNullOrBlank()) {
            ghostPaint.textAlign = Paint.Align.CENTER
            val ghostBaseline = pad + mainHeight + gap - ghostMetrics.ascent
            canvas.drawText(ghostPreviousName, centerX, ghostBaseline, ghostPaint)
        }
        return bitmap
    }

    fun renderRegionLabel(name: String, style: MapSceneStyle, density: Float): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val paint = textPaint(
            textSizePx = REGION_TEXT_SP * safeDensity,
            color = withAlpha(style.regionLabelColor, REGION_ALPHA),
            typeface = style.regionTypeface ?: Typeface.DEFAULT_BOLD,
        ).apply {
            textAlign = Paint.Align.CENTER
        }
        val pad = ceil(4f * safeDensity).toInt()
        val width = max(1, ceil(paint.measureText(name) + pad * 2).toInt())
        val fm = paint.fontMetrics
        val height = max(1, ceil(fm.descent - fm.ascent + pad * 2).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawText(name, width / 2f, pad - fm.ascent, paint)
        return bitmap
    }

    fun renderPlaceMarker(
        kind: PlaceKind,
        highlighted: Boolean,
        accuracy: KnownAccuracy,
        pulseFraction: Float,
        style: MapSceneStyle,
        density: Float,
    ): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val sizeDp = if (highlighted) HIGHLIGHT_MARKER_DP else STANDARD_MARKER_DP
        val corePx = sizeDp * safeDensity
        val pulseExtraPx = (pulseFraction.coerceIn(0f, 1f) * 14f * safeDensity)
        val sizePx = max(1, ceil(corePx + pulseExtraPx).toInt())
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = corePx / 2f - STROKE_DP * safeDensity

        if (pulseFraction > 0f) {
            val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.style = Paint.Style.STROKE
                strokeWidth = 3f * safeDensity
                color = withAlpha(style.markerSelected, ((1f - pulseFraction) * 190f).roundToInt().coerceIn(0, 255))
            }
            canvas.drawCircle(cx, cy, radius + pulseExtraPx * 0.45f, haloPaint)
        }

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = if (highlighted) style.markerSelected else style.markerSurface
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = STROKE_DP * safeDensity
            color = if (highlighted) style.highlightedForegroundColor else style.borderSubtle
        }
        canvas.drawCircle(cx, cy, radius, borderPaint)

        val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = if (accuracy == KnownAccuracy.GENERAL) Paint.Style.STROKE else Paint.Style.FILL
            strokeWidth = STROKE_DP * safeDensity
            color = if (highlighted) style.highlightedForegroundColor else style.markerIcon
        }
        val innerRadius = when (kind) {
            PlaceKind.SETTLEMENT -> radius * 0.34f
            PlaceKind.MOSQUE, PlaceKind.HOUSE -> radius * 0.30f
            else -> radius * 0.26f
        }
        canvas.drawCircle(cx, cy, innerRadius, glyphPaint)
        return bitmap
    }

    fun renderEventMarker(orderNumber: Int?, highlighted: Boolean, style: MapSceneStyle, density: Float): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val sizePx = max(1, ceil(EVENT_MARKER_DP * safeDensity).toInt())
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx / 2f - STROKE_DP * safeDensity

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = if (highlighted) style.markerSelected else style.markerSurface
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = STROKE_DP * safeDensity
            color = if (highlighted) style.highlightedForegroundColor else style.markerSelected
        }
        canvas.drawCircle(cx, cy, radius, borderPaint)

        val label = orderNumber?.toArabicIndic() ?: "◆"
        val textPaint = textPaint(
            textSizePx = EVENT_NUMBER_TEXT_SP * safeDensity,
            color = if (highlighted) style.highlightedForegroundColor else style.markerIcon,
            typeface = style.placeTypeface ?: Typeface.DEFAULT_BOLD,
        ).apply {
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
        canvas.drawText(label, cx, baseline, textPaint)
        return bitmap
    }

    fun renderEventTitlePill(title: String, style: MapSceneStyle, density: Float): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val textPaint = textPaint(
            textSizePx = EVENT_PILL_TEXT_SP * safeDensity,
            color = style.placeLabelColor,
            typeface = style.placeTypeface ?: Typeface.DEFAULT_BOLD,
        ).apply {
            textAlign = Paint.Align.CENTER
        }
        val padH = PILL_PADDING_H_DP * safeDensity
        val padV = PILL_PADDING_V_DP * safeDensity
        val textWidth = textPaint.measureText(title)
        val fm = textPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        val width = max(1, ceil(textWidth + padH * 2).toInt())
        val height = max(1, ceil(textHeight + padV * 2).toInt())

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val rect = RectF(1f, 1f, width - 1f, height - 1f)
        val cornerRadius = PILL_RADIUS_DP * safeDensity

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = style.eventLabelBackground
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 1f * safeDensity
            color = style.borderSubtle
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
        canvas.drawText(title, width / 2f, padV - fm.ascent, textPaint)
        return bitmap
    }

    fun renderStationBadge(stationNumber: Int, highlighted: Boolean, style: MapSceneStyle, density: Float): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val sizePx = max(1, ceil(STATION_BADGE_DP * safeDensity).toInt())
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val radius = sizePx / 2f - STROKE_DP * safeDensity

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = if (highlighted) style.markerSelected else style.routeColor
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = STROKE_DP * safeDensity
            color = style.markerSurface
        }
        canvas.drawCircle(cx, cy, radius, fillPaint)
        canvas.drawCircle(cx, cy, radius, borderPaint)

        val textPaint = textPaint(
            textSizePx = STATION_NUMBER_TEXT_SP * safeDensity,
            color = if (highlighted) style.highlightedForegroundColor else style.markerSurface,
            typeface = style.placeTypeface ?: Typeface.DEFAULT_BOLD,
        ).apply {
            textAlign = Paint.Align.CENTER
        }
        val baseline = cy - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
        canvas.drawText(stationNumber.toArabicIndic(), cx, baseline, textPaint)
        return bitmap
    }

    fun renderMovementArrowhead(style: MapSceneStyle, density: Float): Bitmap {
        val safeDensity = density.coerceAtLeast(1f)
        val sizePx = max(1, ceil(ARROW_SIZE_DP * safeDensity).toInt())
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        // North-pointing arrowhead so MapLibre `iconRotate` clockwise bearing (0 = North) aligns accurately.
        val path = Path().apply {
            moveTo(sizePx * 0.5f, sizePx * 0.12f)
            lineTo(sizePx * 0.85f, sizePx * 0.86f)
            lineTo(sizePx * 0.5f, sizePx * 0.68f)
            lineTo(sizePx * 0.15f, sizePx * 0.86f)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = style.markerSelected
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = 1.25f * safeDensity
            strokeJoin = Paint.Join.ROUND
            color = style.highlightedForegroundColor
        }
        canvas.drawPath(path, fillPaint)
        canvas.drawPath(path, strokePaint)
        return bitmap
    }

    private fun textPaint(textSizePx: Float, color: Int, typeface: Typeface): TextPaint =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.textSize = textSizePx
            this.color = color
            this.typeface = typeface
            // Never apply positive Arabic letterSpacing (breaks connected letterforms per Penpot Spec / Map labels).
            letterSpacing = 0f
        }

    private fun withAlpha(argb: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(argb), Color.green(argb), Color.blue(argb))

    private fun Int.toArabicIndic(): String = toString().map { ch ->
        if (ch in '0'..'9') (ARABIC_ZERO_CODE + (ch.code - '0'.code)).toChar() else ch
    }.joinToString("")
}
