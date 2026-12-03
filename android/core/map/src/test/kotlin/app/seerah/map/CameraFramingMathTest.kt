package app.seerah.map

import app.seerah.model.CameraTransition
import app.seerah.model.GeoPoint
import app.seerah.model.ShotSize
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class CameraFramingMathTest {
    private val limits = CameraLimits(
        west = 58.80,
        south = 20.50,
        east = 59.05,
        north = 20.75,
        minZoom = 4.0,
        maxZoom = 11.0,
    )

    @Test
    fun computeBounds_clampsOutOfRangePointsAndExpandsSinglePoint() {
        assertNull(CameraFramingMath.computeBounds(emptyList(), limits))

        val single = CameraFramingMath.computeBounds(listOf(GeoPoint(20.62, 58.91)), limits)
        assertNotNull(single)
        assertTrue(single.north > single.south)
        assertTrue(single.east > single.west)
        assertTrue(single.south >= limits.south && single.north <= limits.north)

        val outside = CameraFramingMath.computeBounds(listOf(GeoPoint(10.0, 10.0), GeoPoint(35.0, 80.0)), limits)
        assertNotNull(outside)
        assertEquals(limits.south, outside.south)
        assertEquals(limits.west, outside.west)
        assertEquals(limits.north, outside.north)
        assertEquals(limits.east, outside.east)
    }

    @Test
    fun resolveMaxZoom_respectsShotCapsAndLimits() {
        assertEquals(SHOT_WIDE_MAX_ZOOM, CameraFramingMath.resolveMaxZoom(ShotSize.WIDE, limits))
        assertEquals(SHOT_MEDIUM_MAX_ZOOM, CameraFramingMath.resolveMaxZoom(ShotSize.MEDIUM, limits))
        // Clamped by limits.maxZoom = 11.0 instead of SHOT_CLOSE_MAX_ZOOM = 12.0.
        assertEquals(11.0, CameraFramingMath.resolveMaxZoom(ShotSize.CLOSE, limits))
    }

    @Test
    fun resolveTransition_forcesCutOnReducedMotionAndSplitsAutoByDistance() {
        assertEquals(
            CameraTransition.CUT,
            CameraFramingMath.resolveTransition(CameraTransition.AUTO, 500_000.0, reducedMotion = true),
        )
        assertEquals(
            CameraTransition.PAN,
            CameraFramingMath.resolveTransition(CameraTransition.AUTO, 20_000.0, reducedMotion = false),
        )
        assertEquals(
            CameraTransition.FLY,
            CameraFramingMath.resolveTransition(CameraTransition.AUTO, 450_000.0, reducedMotion = false),
        )
    }

    @Test
    fun niceScaleBar_picksRoundedMetricDistanceWithinWidth() {
        val result = CameraFramingMath.niceScaleBarMetersAndPx(metersPerPixel = 500.0, maxWidthPx = 120)
        assertNotNull(result)
        assertEquals(50_000, result.first)
        assertTrue(result.second in 1..120)
        assertNull(CameraFramingMath.niceScaleBarMetersAndPx(0.0, 100))
    }
}
