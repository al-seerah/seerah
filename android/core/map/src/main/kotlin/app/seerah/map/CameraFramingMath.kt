package app.seerah.map

import app.seerah.model.CameraTransition
import app.seerah.model.GeoPoint
import app.seerah.model.ShotSize
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Named padding Constants (in dp) added inside the unobstructed map area for each [ShotSize]. */
const val SHOT_WIDE_PADDING_DP = 24
const val SHOT_MEDIUM_PADDING_DP = 56
const val SHOT_CLOSE_PADDING_DP = 88

/** Maximum MapLibre zoom level per symbolic [ShotSize]. */
const val SHOT_WIDE_MAX_ZOOM = 6.5
const val SHOT_MEDIUM_MAX_ZOOM = 9.5
const val SHOT_CLOSE_MAX_ZOOM = 12.0

/** Distance threshold (meters) beyond which [CameraTransition.AUTO] uses fly instead of pan. */
const val AUTO_FLY_THRESHOLD_METERS = 300_000.0
const val CAMERA_PAN_DURATION_MS = 450
const val CAMERA_FLY_DURATION_MS = 900

private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val SINGLE_POINT_HALF_SPAN_DEG = 0.04
private const val MIN_NICE_METERS = 100
private val NICE_STEPS = intArrayOf(1, 2, 5)

/** Clamped geographic bounds in WGS84 degrees. */
data class GeoBoundingBox(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center: GeoPoint
        get() = GeoPoint(lat = (south + north) / 2.0, lon = (west + east) / 2.0)
}

/**
 * Pure camera framing, distance, and scale-bar helper shared by [SeerahMap] and unit tests.
 */
object CameraFramingMath {
    /** Computes clamped [GeoBoundingBox] covering [points], expanding collapsed single-point bounds safely. */
    fun computeBounds(points: List<GeoPoint>, limits: CameraLimits): GeoBoundingBox? {
        if (points.isEmpty()) return null
        var south = Double.POSITIVE_INFINITY
        var west = Double.POSITIVE_INFINITY
        var north = Double.NEGATIVE_INFINITY
        var east = Double.NEGATIVE_INFINITY
        for (point in points) {
            val lat = point.lat.coerceIn(limits.south, limits.north)
            val lon = point.lon.coerceIn(limits.west, limits.east)
            south = min(south, lat)
            west = min(west, lon)
            north = max(north, lat)
            east = max(east, lon)
        }
        if (north - south < SINGLE_POINT_HALF_SPAN_DEG) {
            val midLat = (south + north) / 2.0
            south = (midLat - SINGLE_POINT_HALF_SPAN_DEG).coerceAtLeast(limits.south)
            north = (midLat + SINGLE_POINT_HALF_SPAN_DEG).coerceAtMost(limits.north)
        }
        if (east - west < SINGLE_POINT_HALF_SPAN_DEG) {
            val midLon = (west + east) / 2.0
            west = (midLon - SINGLE_POINT_HALF_SPAN_DEG).coerceAtLeast(limits.west)
            east = (midLon + SINGLE_POINT_HALF_SPAN_DEG).coerceAtMost(limits.east)
        }
        return GeoBoundingBox(south = south, west = west, north = north, east = east)
    }

    /** Returns the shot padding in dp for [shot]. */
    fun paddingDpForShot(shot: ShotSize): Int = when (shot) {
        ShotSize.WIDE -> SHOT_WIDE_PADDING_DP
        ShotSize.MEDIUM -> SHOT_MEDIUM_PADDING_DP
        ShotSize.CLOSE -> SHOT_CLOSE_PADDING_DP
    }

    /** Returns the clamped maximum MapLibre zoom permitted for [shot]. */
    fun resolveMaxZoom(shot: ShotSize, limits: CameraLimits): Double {
        val shotCap = when (shot) {
            ShotSize.WIDE -> SHOT_WIDE_MAX_ZOOM
            ShotSize.MEDIUM -> SHOT_MEDIUM_MAX_ZOOM
            ShotSize.CLOSE -> SHOT_CLOSE_MAX_ZOOM
        }
        return shotCap.coerceIn(limits.minZoom, limits.maxZoom)
    }

    /** Resolves effective [CameraTransition], forcing [CameraTransition.CUT] under reduced motion. */
    fun resolveTransition(
        requested: CameraTransition,
        distanceMeters: Double,
        reducedMotion: Boolean,
    ): CameraTransition {
        if (reducedMotion || requested == CameraTransition.CUT) return CameraTransition.CUT
        return when (requested) {
            CameraTransition.AUTO -> {
                if (distanceMeters >= AUTO_FLY_THRESHOLD_METERS) CameraTransition.FLY else CameraTransition.PAN
            }

            CameraTransition.PAN -> CameraTransition.PAN

            CameraTransition.FLY -> CameraTransition.FLY

            CameraTransition.CUT -> CameraTransition.CUT
        }
    }

    /** Computes great-circle distance in meters between [a] and [b]. */
    fun haversineMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val h = sinLat * sinLat + cos(lat1) * cos(lat2) * sinLon * sinLon
        return 2.0 * EARTH_RADIUS_METERS * atan2(sqrt(h), sqrt((1.0 - h).coerceAtLeast(0.0)))
    }

    /**
     * Picks a rounded metric scale-bar length `(distanceMeters, widthPx)` fitting inside [maxWidthPx],
     * returning `null` if ground resolution is unavailable.
     */
    fun niceScaleBarMetersAndPx(metersPerPixel: Double, maxWidthPx: Int): Pair<Int, Int>? {
        if (!metersPerPixel.isFinite() || metersPerPixel <= 0.0 || maxWidthPx <= 0) return null
        val maxMeters = metersPerPixel * maxWidthPx
        if (maxMeters < MIN_NICE_METERS) return null

        val power = floor(ln(maxMeters) / ln(10.0))
        val magnitude = 10.0.pow(power)
        var chosenMeters = NICE_STEPS.first() * magnitude
        for (step in NICE_STEPS.reversed()) {
            val candidate = step * magnitude
            if (candidate <= maxMeters && candidate >= MIN_NICE_METERS) {
                chosenMeters = candidate
                break
            }
        }
        val roundedMeters = chosenMeters.roundToInt()
        val widthPx = (roundedMeters / metersPerPixel).roundToInt().coerceIn(1, maxWidthPx)
        return roundedMeters to widthPx
    }
}
