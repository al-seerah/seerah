package app.seerah.map

import android.graphics.Bitmap
import android.graphics.PointF
import app.seerah.model.CameraTransition
import app.seerah.model.GeoPoint
import app.seerah.model.KnownAccuracy
import app.seerah.model.MapTargetRef
import kotlin.math.PI
import kotlin.math.cos
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.gte
import org.maplibre.android.style.expressions.Expression.toNumber
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconAnchor
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconOffset
import org.maplibre.android.style.layers.PropertyFactory.iconOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineDasharray
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource

private const val SOURCE_AREAS_FILL = "seerah-areas-fill"
private const val SOURCE_AREAS_LABEL = "seerah-areas-label"
private const val SOURCE_GENERAL_AREAS = "seerah-general-areas"
private const val SOURCE_ROUTES = "seerah-routes"
private const val SOURCE_PLACES = "seerah-places"
private const val SOURCE_EVENTS = "seerah-events"

private const val LAYER_AREAS_FILL = "seerah-areas-fill-layer"
private const val LAYER_AREAS_LABEL = "seerah-areas-label-layer"
private const val LAYER_GENERAL_AREAS_FILL = "seerah-general-areas-fill-layer"
private const val LAYER_GENERAL_AREAS_OUTLINE = "seerah-general-areas-outline-layer"
private const val LAYER_ROUTES = "seerah-routes-layer"
private const val LAYER_PLACES_MARKER = "seerah-places-marker-layer"
private const val LAYER_PLACES_LABEL = "seerah-places-label-layer"
private const val LAYER_EVENTS_MARKER = "seerah-events-marker-layer"
private const val LAYER_EVENTS_LABEL = "seerah-events-label-layer"

private const val EMPTY_FC = """{"type":"FeatureCollection","features":[]}"""
private const val AREA_FILL_OPACITY = 0.14f
private const val GENERAL_AREA_FILL_OPACITY = 0.12f
private const val GENERAL_AREA_OUTLINE_WIDTH = 1.5f
private const val ROUTE_LINE_WIDTH = 3f
private const val PLACE_LABEL_OFFSET_DP = 18f
private const val EVENT_LABEL_OFFSET_DP = 22f
private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val TILE_SIZE_PX = 512.0

internal const val TIME_TRANSITION_GHOST_MS = 2_000L
internal const val TIME_TRANSITION_PULSE_MS = 600L

/**
 * Manages the GeoJSON sources, style images, content layers, tap hit-testing, and camera updates
 * on one active [MapLibreMap] without recreating the map or reloading its terrain style.
 */
internal class MapContentController(private val map: MapLibreMap, private val density: Float) {
    private val registeredImages = HashSet<String>()

    fun installContentLayers(style: Style, sceneStyle: MapSceneStyle) {
        registeredImages.clear()
        style.addSource(GeoJsonSource(SOURCE_AREAS_FILL, EMPTY_FC))
        style.addSource(GeoJsonSource(SOURCE_AREAS_LABEL, EMPTY_FC))
        style.addSource(GeoJsonSource(SOURCE_GENERAL_AREAS, EMPTY_FC))
        style.addSource(GeoJsonSource(SOURCE_ROUTES, EMPTY_FC))
        style.addSource(GeoJsonSource(SOURCE_PLACES, EMPTY_FC))
        style.addSource(GeoJsonSource(SOURCE_EVENTS, EMPTY_FC))

        style.addLayer(
            FillLayer(LAYER_AREAS_FILL, SOURCE_AREAS_FILL).withProperties(
                fillColor(sceneStyle.areaTint),
                fillOpacity(AREA_FILL_OPACITY),
            ),
        )
        style.addLayer(
            SymbolLayer(LAYER_AREAS_LABEL, SOURCE_AREAS_LABEL).withProperties(
                iconImage(get(PROP_LABEL_IMAGE)),
                iconOpacity(toNumber(get(PROP_OPACITY))),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
            ),
        )
        style.addLayer(
            FillLayer(LAYER_GENERAL_AREAS_FILL, SOURCE_GENERAL_AREAS).withProperties(
                fillColor(sceneStyle.generalAreaColor),
                fillOpacity(GENERAL_AREA_FILL_OPACITY),
            ),
        )
        style.addLayer(
            LineLayer(LAYER_GENERAL_AREAS_OUTLINE, SOURCE_GENERAL_AREAS).withProperties(
                lineColor(sceneStyle.generalAreaColor),
                lineWidth(GENERAL_AREA_OUTLINE_WIDTH),
                lineDasharray(arrayOf(3f, 3f)),
                lineOpacity(0.55f),
            ),
        )
        style.addLayer(
            LineLayer(LAYER_ROUTES, SOURCE_ROUTES).withProperties(
                lineColor(sceneStyle.routeColor),
                lineWidth(ROUTE_LINE_WIDTH),
                lineDasharray(arrayOf(4f, 3f)),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND),
                lineOpacity(toNumber(get(PROP_OPACITY))),
            ),
        )
        style.addLayer(
            SymbolLayer(LAYER_PLACES_MARKER, SOURCE_PLACES)
                .withFilter(gte(zoom(), toNumber(get(PROP_MIN_ZOOM))))
                .withProperties(
                    iconImage(get(PROP_MARKER_IMAGE)),
                    iconOpacity(toNumber(get(PROP_OPACITY))),
                    symbolSortKey(toNumber(get(PROP_SORT_KEY))),
                    iconAllowOverlap(false),
                    iconIgnorePlacement(false),
                ),
        )
        style.addLayer(
            SymbolLayer(LAYER_PLACES_LABEL, SOURCE_PLACES)
                .withFilter(gte(zoom(), toNumber(get(PROP_MIN_ZOOM))))
                .withProperties(
                    iconImage(get(PROP_LABEL_IMAGE)),
                    iconOpacity(toNumber(get(PROP_OPACITY))),
                    symbolSortKey(toNumber(get(PROP_SORT_KEY))),
                    iconAnchor(Property.ICON_ANCHOR_TOP),
                    iconOffset(arrayOf(0f, PLACE_LABEL_OFFSET_DP)),
                    iconAllowOverlap(false),
                    iconIgnorePlacement(false),
                ),
        )
        style.addLayer(
            SymbolLayer(LAYER_EVENTS_MARKER, SOURCE_EVENTS).withProperties(
                iconImage(get(PROP_MARKER_IMAGE)),
                iconOpacity(toNumber(get(PROP_OPACITY))),
                symbolSortKey(toNumber(get(PROP_SORT_KEY))),
                iconAllowOverlap(true),
                iconIgnorePlacement(false),
            ),
        )
        style.addLayer(
            SymbolLayer(LAYER_EVENTS_LABEL, SOURCE_EVENTS).withProperties(
                iconImage(get(PROP_LABEL_IMAGE)),
                iconOpacity(toNumber(get(PROP_OPACITY))),
                symbolSortKey(toNumber(get(PROP_SORT_KEY))),
                iconAnchor(Property.ICON_ANCHOR_TOP),
                iconOffset(arrayOf(0f, EVENT_LABEL_OFFSET_DP)),
                iconAllowOverlap(false),
                iconIgnorePlacement(false),
            ),
        )
    }

    fun updateScene(
        style: Style,
        scene: MapScene,
        sceneStyle: MapSceneStyle,
        showGhostNames: Boolean,
        pulseFraction: Float,
    ) {
        updateLayerColors(style, sceneStyle)

        val imagesToAdd = LinkedHashMap<String, Bitmap>()
        val styleKey = sceneStyle.hashCode()

        val areaLabelKeys = HashMap<String, String>(scene.areas.size)
        for (area in scene.areas) {
            val key = "area_label_${area.id}_${area.name.hashCode()}_$styleKey"
            areaLabelKeys[area.id] = key
            if (registeredImages.add(key)) {
                imagesToAdd[key] = MapLabelRenderer.renderRegionLabel(area.name, sceneStyle, density)
            }
        }

        val placeMarkerKeys = HashMap<String, String>(scene.places.size)
        val placeLabelKeys = HashMap<String, String>(scene.places.size)
        if (scene.showPlaces) {
            for (place in scene.places) {
                val activePulse = if (place.newlyAppeared && !scene.reducedMotion) pulseFraction else 0f
                val pulseBucket = (activePulse * 10f).toInt()
                val markerKey =
                    "pm_${place.kind.name}_${place.highlighted}_${place.accuracy.name}_${pulseBucket}_$styleKey"
                placeMarkerKeys[place.id] = markerKey
                if (registeredImages.add(markerKey)) {
                    imagesToAdd[markerKey] = MapLabelRenderer.renderPlaceMarker(
                        kind = place.kind,
                        highlighted = place.highlighted,
                        accuracy = place.accuracy,
                        pulseFraction = activePulse,
                        style = sceneStyle,
                        density = density,
                    )
                }

                val ghost = place.previousName.takeIf { showGhostNames }
                val labelKey =
                    "pl_${place.id}_${place.name.hashCode()}_${ghost.hashCode()}_${place.prominence}_$styleKey"
                placeLabelKeys[place.id] = labelKey
                if (registeredImages.add(labelKey)) {
                    imagesToAdd[labelKey] = MapLabelRenderer.renderPlaceLabel(
                        name = place.name,
                        ghostPreviousName = ghost,
                        prominence = place.prominence,
                        style = sceneStyle,
                        density = density,
                    )
                }
            }
        }

        val eventMarkerKeys = HashMap<String, String>(scene.events.size)
        val eventLabelKeys = HashMap<String, String>(scene.events.size)
        if (scene.showEvents) {
            for (event in scene.events) {
                val markerKey = "em_${event.orderNumber}_${event.highlighted}_$styleKey"
                eventMarkerKeys[event.id] = markerKey
                if (registeredImages.add(markerKey)) {
                    imagesToAdd[markerKey] = MapLabelRenderer.renderEventMarker(
                        orderNumber = event.orderNumber,
                        highlighted = event.highlighted,
                        style = sceneStyle,
                        density = density,
                    )
                }

                val labelKey = "el_${event.id}_${event.title.hashCode()}_$styleKey"
                eventLabelKeys[event.id] = labelKey
                if (registeredImages.add(labelKey)) {
                    imagesToAdd[labelKey] = MapLabelRenderer.renderEventTitlePill(
                        title = event.title,
                        style = sceneStyle,
                        density = density,
                    )
                }
            }
        }

        if (imagesToAdd.isNotEmpty()) {
            style.addImages(HashMap(imagesToAdd))
        }

        style.getSourceAs<GeoJsonSource>(SOURCE_AREAS_FILL)
            ?.setGeoJson(MapGeoJson.areasFillFeatureCollection(scene.areas))
        style.getSourceAs<GeoJsonSource>(SOURCE_AREAS_LABEL)
            ?.setGeoJson(MapGeoJson.areasLabelFeatureCollection(scene.areas) { areaLabelKeys.getValue(it.id) })
        style.getSourceAs<GeoJsonSource>(SOURCE_GENERAL_AREAS)
            ?.setGeoJson(MapGeoJson.generalAreasFeatureCollection(scene.places, scene.events))
        style.getSourceAs<GeoJsonSource>(SOURCE_ROUTES)
            ?.setGeoJson(MapGeoJson.routesFeatureCollection(scene.routes))
        style.getSourceAs<GeoJsonSource>(SOURCE_PLACES)
            ?.setGeoJson(
                MapGeoJson.placesFeatureCollection(
                    places = scene.places,
                    showPlaces = scene.showPlaces,
                    markerImageKey = { placeMarkerKeys.getValue(it.id) },
                    labelImageKey = { placeLabelKeys.getValue(it.id) },
                ),
            )
        style.getSourceAs<GeoJsonSource>(SOURCE_EVENTS)
            ?.setGeoJson(
                MapGeoJson.eventsFeatureCollection(
                    events = scene.events,
                    showEvents = scene.showEvents,
                    markerImageKey = { eventMarkerKeys.getValue(it.id) },
                    labelImageKey = { eventLabelKeys.getValue(it.id) },
                ),
            )
    }

    fun hitTest(screenPoint: PointF): MapTargetRef? {
        val eventFeatures = map.queryRenderedFeatures(screenPoint, LAYER_EVENTS_MARKER, LAYER_EVENTS_LABEL)
        for (feature in eventFeatures) {
            val id = feature.getStringProperty(PROP_TARGET_ID)
            if (!id.isNullOrBlank()) return MapTargetRef.EventRef(id)
        }
        val placeFeatures = map.queryRenderedFeatures(screenPoint, LAYER_PLACES_MARKER, LAYER_PLACES_LABEL)
        for (feature in placeFeatures) {
            val id = feature.getStringProperty(PROP_TARGET_ID)
            if (!id.isNullOrBlank()) return MapTargetRef.PlaceRef(id)
        }
        return null
    }

    fun executeCameraRequest(request: MapCameraRequest, limits: CameraLimits, reducedMotion: Boolean) {
        when (request) {
            is MapCameraRequest.ResetNorth -> {
                val current = map.cameraPosition
                val reset = CameraPosition.Builder(current).bearing(0.0).build()
                val update = CameraUpdateFactory.newCameraPosition(reset)
                if (!reducedMotion && request.animated) {
                    map.easeCamera(update, CAMERA_PAN_DURATION_MS)
                } else {
                    map.moveCamera(update)
                }
            }

            is MapCameraRequest.FrameWholeMap -> {
                val bounds = LatLngBounds.from(limits.north, limits.east, limits.south, limits.west)
                val pad = request.padding
                val shotPadPx = (SHOT_WIDE_PADDING_DP * density).toInt()
                val computed = map.getCameraForLatLngBounds(
                    bounds,
                    intArrayOf(
                        pad.leftPx + shotPadPx,
                        pad.topPx + shotPadPx,
                        pad.rightPx + shotPadPx,
                        pad.bottomPx + shotPadPx,
                    ),
                )
                val clamped = clampPosition(computed, maxZoom = limits.maxZoom, limits = limits)
                    ?: CameraPosition.Builder()
                        .target(LatLng((limits.south + limits.north) / 2.0, (limits.west + limits.east) / 2.0))
                        .zoom(limits.minZoom)
                        .build()
                applyCameraUpdate(clamped, request.transition, reducedMotion)
            }

            is MapCameraRequest.FramePoints -> {
                val box = CameraFramingMath.computeBounds(request.points, limits) ?: return
                val bounds = LatLngBounds.from(box.north, box.east, box.south, box.west)
                val pad = request.padding
                val shotPadPx = (CameraFramingMath.paddingDpForShot(request.shot) * density).toInt()
                val computed = map.getCameraForLatLngBounds(
                    bounds,
                    intArrayOf(
                        pad.leftPx + shotPadPx,
                        pad.topPx + shotPadPx,
                        pad.rightPx + shotPadPx,
                        pad.bottomPx + shotPadPx,
                    ),
                )
                val maxZoom = CameraFramingMath.resolveMaxZoom(request.shot, limits)
                val clamped = clampPosition(computed, maxZoom = maxZoom, limits = limits) ?: return
                applyCameraUpdate(clamped, request.transition, reducedMotion)
            }
        }
    }

    fun currentSnapshot(): MapCameraSnapshot {
        val pos = map.cameraPosition
        val target = pos.target ?: LatLng((0.0), (0.0))
        val metersPerPx = try {
            map.projection.getMetersPerPixelAtLatitude(target.latitude)
        } catch (_: Exception) {
            EARTH_CIRCUMFERENCE_METERS * cos(target.latitude * PI / 180.0) /
                (TILE_SIZE_PX * Math.pow(2.0, pos.zoom))
        }
        return MapCameraSnapshot(
            lat = target.latitude,
            lon = target.longitude,
            zoom = pos.zoom,
            bearing = pos.bearing,
            metersPerPixel = metersPerPx,
        )
    }

    private fun updateLayerColors(style: Style, sceneStyle: MapSceneStyle) {
        style.getLayerAs<FillLayer>(LAYER_AREAS_FILL)?.setProperties(fillColor(sceneStyle.areaTint))
        style.getLayerAs<FillLayer>(LAYER_GENERAL_AREAS_FILL)?.setProperties(fillColor(sceneStyle.generalAreaColor))
        style.getLayerAs<LineLayer>(LAYER_GENERAL_AREAS_OUTLINE)?.setProperties(lineColor(sceneStyle.generalAreaColor))
        style.getLayerAs<LineLayer>(LAYER_ROUTES)?.setProperties(lineColor(sceneStyle.routeColor))
    }

    private fun clampPosition(position: CameraPosition?, maxZoom: Double, limits: CameraLimits): CameraPosition? {
        val raw = position ?: return null
        val target = raw.target ?: return null
        val clampedTarget = LatLng(
            target.latitude.coerceIn(limits.south, limits.north),
            target.longitude.coerceIn(limits.west, limits.east),
        )
        val clampedZoom = raw.zoom.coerceIn(limits.minZoom, maxZoom)
        return CameraPosition.Builder(raw).target(clampedTarget).zoom(clampedZoom).build()
    }

    private fun applyCameraUpdate(target: CameraPosition, requested: CameraTransition, reducedMotion: Boolean) {
        val currentTarget = map.cameraPosition.target
        val destTarget = target.target
        val distanceMeters = if (currentTarget != null && destTarget != null) {
            CameraFramingMath.haversineMeters(
                GeoPoint(currentTarget.latitude, currentTarget.longitude),
                GeoPoint(destTarget.latitude, destTarget.longitude),
            )
        } else {
            0.0
        }
        val effective = CameraFramingMath.resolveTransition(requested, distanceMeters, reducedMotion)
        val update = CameraUpdateFactory.newCameraPosition(target)
        when (effective) {
            CameraTransition.CUT -> map.moveCamera(update)
            CameraTransition.PAN -> map.easeCamera(update, CAMERA_PAN_DURATION_MS)
            CameraTransition.FLY -> map.animateCamera(update, CAMERA_FLY_DURATION_MS)
            CameraTransition.AUTO -> map.easeCamera(update, CAMERA_PAN_DURATION_MS)
        }
    }
}
