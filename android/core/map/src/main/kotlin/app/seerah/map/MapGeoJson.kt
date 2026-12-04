package app.seerah.map

import app.seerah.model.GeoPoint
import app.seerah.model.KnownAccuracy
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONArray
import org.json.JSONObject

private const val GENERAL_AREA_RADIUS_METERS = 25_000.0
private const val CIRCLE_SEGMENTS = 24
private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val DIMMED_OPACITY = 0.45
private const val FULL_OPACITY = 1.0
private const val AREA_HIGHLIGHTED_OPACITY = 0.26
private const val AREA_DEFAULT_OPACITY = 0.14
private const val AREA_DIMMED_OPACITY = 0.07
private const val HIGHLIGHT_SORT_BONUS = 100
private const val PROMINENCE_2_MIN_ZOOM = 5.5
private const val PROMINENCE_3_MIN_ZOOM = 8.0

internal const val PROP_TARGET_TYPE = "target_type"
internal const val PROP_TARGET_ID = "target_id"
internal const val PROP_MARKER_IMAGE = "marker_image"
internal const val PROP_LABEL_IMAGE = "label_image"
internal const val PROP_OPACITY = "opacity"
internal const val PROP_MIN_ZOOM = "min_zoom"
internal const val PROP_SORT_KEY = "sort_key"
internal const val PROP_HIGHLIGHTED = "highlighted"
internal const val PROP_BEARING = "bearing"

/** Pure GeoJSON builders for `:core:map` content sources. */
internal object MapGeoJson {
    fun areasFillFeatureCollection(areas: List<MapAreaOverlay>): String {
        val features = JSONArray()
        for (area in areas) {
            if (area.polygonRing.size < 4) continue
            val ring = JSONArray()
            area.polygonRing.forEach { pt -> ring.put(coord(pt)) }
            val geometry = JSONObject()
                .put("type", "Polygon")
                .put("coordinates", JSONArray().put(ring))
            val opacity = when {
                area.dimmed -> AREA_DIMMED_OPACITY
                area.highlighted -> AREA_HIGHLIGHTED_OPACITY
                else -> AREA_DEFAULT_OPACITY
            }
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "area")
                .put(PROP_TARGET_ID, area.id)
                .put(PROP_HIGHLIGHTED, area.highlighted)
                .put(PROP_OPACITY, opacity)
            features.put(feature(geometry, props))
        }
        return featureCollection(features)
    }

    fun areasLabelFeatureCollection(areas: List<MapAreaOverlay>, labelImageKey: (MapAreaOverlay) -> String): String {
        val features = JSONArray()
        for (area in areas) {
            val anchor = area.labelPoint ?: centroid(area.polygonRing) ?: continue
            val geometry = pointGeometry(anchor)
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "area")
                .put(PROP_TARGET_ID, area.id)
                .put(PROP_LABEL_IMAGE, labelImageKey(area))
                .put(PROP_OPACITY, if (area.dimmed) DIMMED_OPACITY else FULL_OPACITY)
            features.put(feature(geometry, props))
        }
        return featureCollection(features)
    }

    fun generalAreasFeatureCollection(places: List<MapPlaceMarker>, events: List<MapEventMarker>): String {
        val features = JSONArray()
        for (place in places) {
            if (place.accuracy != KnownAccuracy.GENERAL) continue
            features.put(
                circleFeature(
                    center = place.coordinates,
                    targetType = "place",
                    targetId = place.id,
                    highlighted = place.highlighted,
                    dimmed = place.dimmed,
                ),
            )
        }
        for (event in events) {
            if (event.accuracy != KnownAccuracy.GENERAL) continue
            features.put(
                circleFeature(
                    center = event.coordinates,
                    targetType = "event",
                    targetId = event.id,
                    highlighted = event.highlighted,
                    dimmed = event.dimmed,
                ),
            )
        }
        return featureCollection(features)
    }

    fun routesFeatureCollection(routes: List<MapRouteOverlay>): String {
        val features = JSONArray()
        for (route in routes) {
            if (route.coordinates.size < 2) continue
            val coords = JSONArray()
            route.coordinates.forEach { pt -> coords.put(coord(pt)) }
            val geometry = JSONObject()
                .put("type", "LineString")
                .put("coordinates", coords)
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "route")
                .put(PROP_TARGET_ID, route.id)
                .put(PROP_HIGHLIGHTED, route.highlighted)
                .put(PROP_OPACITY, if (route.dimmed) DIMMED_OPACITY else FULL_OPACITY)
            features.put(feature(geometry, props))
        }
        return featureCollection(features)
    }

    fun routeStationsFeatureCollection(
        routes: List<MapRouteOverlay>,
        stationImageKey: (MapRouteStation) -> String,
    ): String {
        val features = JSONArray()
        for (route in routes) {
            for (station in route.stations) {
                val props = JSONObject()
                    .put(PROP_TARGET_TYPE, "place")
                    .put(PROP_TARGET_ID, station.placeId)
                    .put(PROP_MARKER_IMAGE, stationImageKey(station))
                    .put(PROP_OPACITY, if (route.dimmed) DIMMED_OPACITY else FULL_OPACITY)
                features.put(feature(pointGeometry(station.coordinates), props))
            }
        }
        return featureCollection(features)
    }

    fun movementsLineFeatureCollection(movements: List<MapMovementArrow>): String {
        val features = JSONArray()
        for (movement in movements) {
            if (movement.path.size < 2) continue
            val coords = JSONArray()
            movement.path.forEach { pt -> coords.put(coord(pt)) }
            val geometry = JSONObject()
                .put("type", "LineString")
                .put("coordinates", coords)
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "movement")
                .put(PROP_TARGET_ID, movement.id)
            features.put(feature(geometry, props))
        }
        return featureCollection(features)
    }

    fun movementsArrowheadFeatureCollection(
        movements: List<MapMovementArrow>,
        arrowImageKey: (MapMovementArrow) -> String,
    ): String {
        val features = JSONArray()
        for (movement in movements) {
            val tip = movement.path.lastOrNull() ?: continue
            if (movement.path.size < 2) continue
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "movement")
                .put(PROP_TARGET_ID, movement.id)
                .put(PROP_MARKER_IMAGE, arrowImageKey(movement))
                .put(PROP_BEARING, movement.bearingDegrees)
            features.put(feature(pointGeometry(tip), props))
        }
        return featureCollection(features)
    }

    fun placesFeatureCollection(
        places: List<MapPlaceMarker>,
        showPlaces: Boolean,
        markerImageKey: (MapPlaceMarker) -> String,
        labelImageKey: (MapPlaceMarker) -> String,
    ): String {
        if (!showPlaces) return featureCollection(JSONArray())
        val features = JSONArray()
        for (place in places) {
            val minZoom = when {
                place.highlighted -> 0.0
                place.prominence <= 1 -> 0.0
                place.prominence == 2 -> PROMINENCE_2_MIN_ZOOM
                else -> PROMINENCE_3_MIN_ZOOM
            }
            val sortKey = (if (place.highlighted) 0 else HIGHLIGHT_SORT_BONUS) + place.prominence
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "place")
                .put(PROP_TARGET_ID, place.id)
                .put(PROP_MARKER_IMAGE, markerImageKey(place))
                .put(PROP_LABEL_IMAGE, labelImageKey(place))
                .put(PROP_MIN_ZOOM, minZoom)
                .put(PROP_SORT_KEY, sortKey)
                .put(PROP_OPACITY, if (place.dimmed) DIMMED_OPACITY else FULL_OPACITY)
            features.put(feature(pointGeometry(place.coordinates), props))
        }
        return featureCollection(features)
    }

    fun eventsFeatureCollection(
        events: List<MapEventMarker>,
        showEvents: Boolean,
        markerImageKey: (MapEventMarker) -> String,
        labelImageKey: (MapEventMarker) -> String,
    ): String {
        if (!showEvents) return featureCollection(JSONArray())
        val features = JSONArray()
        for (event in events) {
            val sortKey = (if (event.highlighted) 0 else HIGHLIGHT_SORT_BONUS) + event.prominence
            val props = JSONObject()
                .put(PROP_TARGET_TYPE, "event")
                .put(PROP_TARGET_ID, event.id)
                .put(PROP_MARKER_IMAGE, markerImageKey(event))
                .put(PROP_LABEL_IMAGE, labelImageKey(event))
                .put(PROP_SORT_KEY, sortKey)
                .put(PROP_OPACITY, if (event.dimmed) DIMMED_OPACITY else FULL_OPACITY)
            features.put(feature(pointGeometry(event.coordinates), props))
        }
        return featureCollection(features)
    }

    private fun circleFeature(
        center: GeoPoint,
        targetType: String,
        targetId: String,
        highlighted: Boolean,
        dimmed: Boolean,
    ): JSONObject {
        val ring = JSONArray()
        val angularDistance = GENERAL_AREA_RADIUS_METERS / EARTH_RADIUS_METERS
        val latRad = Math.toRadians(center.lat)
        val lonRad = Math.toRadians(center.lon)
        for (step in 0..CIRCLE_SEGMENTS) {
            val bearing = 2.0 * PI * (step % CIRCLE_SEGMENTS) / CIRCLE_SEGMENTS
            val pLat = asin(sin(latRad) * cos(angularDistance) + cos(latRad) * sin(angularDistance) * cos(bearing))
            val pLon = lonRad + atan2(
                sin(bearing) * sin(angularDistance) * cos(latRad),
                cos(angularDistance) - sin(latRad) * sin(pLat),
            )
            ring.put(
                JSONArray()
                    .put(Math.toDegrees(pLon))
                    .put(Math.toDegrees(pLat)),
            )
        }
        val geometry = JSONObject()
            .put("type", "Polygon")
            .put("coordinates", JSONArray().put(ring))
        val props = JSONObject()
            .put(PROP_TARGET_TYPE, targetType)
            .put(PROP_TARGET_ID, targetId)
            .put(PROP_HIGHLIGHTED, highlighted)
            .put(PROP_OPACITY, if (dimmed) DIMMED_OPACITY else FULL_OPACITY)
        return feature(geometry, props)
    }

    private fun centroid(ring: List<GeoPoint>): GeoPoint? {
        if (ring.size < 4) return null
        val unique = ring.dropLast(1)
        val lat = unique.map { it.lat }.average()
        val lon = unique.map { it.lon }.average()
        return GeoPoint(lat = lat, lon = lon)
    }

    private fun pointGeometry(point: GeoPoint): JSONObject = JSONObject()
        .put("type", "Point")
        .put("coordinates", coord(point))

    private fun coord(point: GeoPoint): JSONArray = JSONArray()
        .put(point.lon)
        .put(point.lat)

    private fun feature(geometry: JSONObject, properties: JSONObject): JSONObject = JSONObject()
        .put("type", "Feature")
        .put("geometry", geometry)
        .put("properties", properties)

    private fun featureCollection(features: JSONArray): String = JSONObject()
        .put("type", "FeatureCollection")
        .put("features", features)
        .toString()
}
