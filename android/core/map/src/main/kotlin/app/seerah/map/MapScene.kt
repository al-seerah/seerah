package app.seerah.map

import android.graphics.Typeface
import app.seerah.model.CameraTransition
import app.seerah.model.EventKind
import app.seerah.model.GeoPoint
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceKind
import app.seerah.model.ShotSize

/**
 * Pure map scene input converted from domain/session state by features.
 * Contains only `:core:model` types and plain primitives so `:core:map` stays decoupled.
 */
data class MapScene(
    val places: List<MapPlaceMarker> = emptyList(),
    val events: List<MapEventMarker> = emptyList(),
    val areas: List<MapAreaOverlay> = emptyList(),
    val routes: List<MapRouteOverlay> = emptyList(),
    val movements: List<MapMovementArrow> = emptyList(),
    val showEvents: Boolean = true,
    val showPlaces: Boolean = true,
    val reducedMotion: Boolean = false,
) {
    companion object {
        val Empty = MapScene()
    }
}

/** One resolved place marker and Arabic label to draw at its current state. */
data class MapPlaceMarker(
    val id: String,
    val name: String,
    val previousName: String? = null,
    val kind: PlaceKind,
    val coordinates: GeoPoint,
    val accuracy: KnownAccuracy,
    val prominence: Int,
    val highlighted: Boolean = false,
    val dimmed: Boolean = false,
    val newlyAppeared: Boolean = false,
)

/** One resolved event marker to draw on the events layer. */
data class MapEventMarker(
    val id: String,
    val title: String,
    val orderNumber: Int? = null,
    val kind: EventKind,
    val coordinates: GeoPoint,
    val accuracy: KnownAccuracy,
    val prominence: Int,
    val highlighted: Boolean = false,
    val dimmed: Boolean = false,
)

/** One soft-edged historical area tint and optional background region label. */
data class MapAreaOverlay(
    val id: String,
    val name: String,
    val labelPoint: GeoPoint? = null,
    val polygonRing: List<GeoPoint> = emptyList(),
    val highlighted: Boolean = false,
    val dimmed: Boolean = false,
)

/** One numbered waypoint along a drawn story route (`1`-based display [stationNumber]). */
data class MapRouteStation(
    val stationNumber: Int,
    val placeId: String,
    val name: String,
    val coordinates: GeoPoint,
    val highlighted: Boolean = false,
)

/** One documented route line (`LineString`) ordered from start to destination, plus optional stations. */
data class MapRouteOverlay(
    val id: String,
    val coordinates: List<GeoPoint>,
    val stations: List<MapRouteStation> = emptyList(),
    val progressiveReveal: Boolean = false,
    val highlighted: Boolean = false,
    val dimmed: Boolean = false,
)

/** Directed movement indicator rendered between places (along a documented route when available). */
data class MapMovementArrow(val id: String, val path: List<GeoPoint>, val bearingDegrees: Double)

/** Plain ARGB color values and typefaces supplied by the UI theme for content layers and label bitmaps. */
data class MapSceneStyle(
    val markerSurface: Int,
    val markerIcon: Int,
    val markerSelected: Int,
    val borderSubtle: Int,
    val routeColor: Int,
    val areaTint: Int,
    val placeLabelColor: Int,
    val placeLabelHaloColor: Int,
    val regionLabelColor: Int,
    val ghostLabelColor: Int,
    val generalAreaColor: Int,
    val highlightedForegroundColor: Int,
    val eventLabelBackground: Int,
    val placeTypeface: Typeface? = null,
    val regionTypeface: Typeface? = null,
) {
    companion object {
        val Default = MapSceneStyle(
            markerSurface = 0xFFFAF7F0.toInt(),
            markerIcon = 0xFF203D32.toInt(),
            markerSelected = 0xFFB7963A.toInt(),
            borderSubtle = 0xFF8A806D.toInt(),
            routeColor = 0xFF874326.toInt(),
            areaTint = 0xFF76571C.toInt(),
            placeLabelColor = 0xFF203D32.toInt(),
            placeLabelHaloColor = 0xFFFAF7F0.toInt(),
            regionLabelColor = 0xFF183026.toInt(),
            ghostLabelColor = 0xFF59685D.toInt(),
            generalAreaColor = 0xFFB7963A.toInt(),
            highlightedForegroundColor = 0xFF17251F.toInt(),
            eventLabelBackground = 0xFFFAF7F0.toInt(),
        )
    }
}

/** Obscured viewport insets (in pixels) around the unobstructed map region (top bar, sheets, side pane). */
data class MapViewportPadding(val leftPx: Int = 0, val topPx: Int = 0, val rightPx: Int = 0, val bottomPx: Int = 0)

/** One-time camera request executed by [SeerahMap] and clamped to [CameraLimits]. */
sealed interface MapCameraRequest {
    /** Frames the full peninsula limits from `map.json`. */
    data class FrameWholeMap(
        val transition: CameraTransition = CameraTransition.CUT,
        val padding: MapViewportPadding = MapViewportPadding(),
    ) : MapCameraRequest

    /** Frames [points] inside the visible viewport at [shot] scale. */
    data class FramePoints(
        val points: List<GeoPoint>,
        val shot: ShotSize,
        val transition: CameraTransition = CameraTransition.AUTO,
        val padding: MapViewportPadding = MapViewportPadding(),
    ) : MapCameraRequest {
        init {
            require(points.isNotEmpty()) { "FramePoints requires at least one coordinate." }
        }
    }

    /** Resets map bearing to true north (0 degrees). */
    data class ResetNorth(val animated: Boolean = true) : MapCameraRequest
}

/** Current camera center, zoom, bearing, and ground resolution reported by the map. */
data class MapCameraSnapshot(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
    val bearing: Double,
    val metersPerPixel: Double,
)
