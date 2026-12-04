package app.seerah.explore

import app.seerah.domain.ResolvedMapSnapshot
import app.seerah.domain.ResolvedPlace
import app.seerah.map.MapAreaOverlay
import app.seerah.map.MapCameraRequest
import app.seerah.map.MapEventMarker
import app.seerah.map.MapMovementArrow
import app.seerah.map.MapPlaceMarker
import app.seerah.map.MapRouteOverlay
import app.seerah.map.MapRouteStation
import app.seerah.map.MapScene
import app.seerah.map.MapViewportPadding
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoPoint
import app.seerah.model.MapTargetRef
import app.seerah.model.Place
import app.seerah.model.PlaceLocation
import app.seerah.model.Route
import app.seerah.model.RouteGeometry
import app.seerah.model.StepCamera
import app.seerah.model.StepRouteDrawing
import app.seerah.session.MapCameraCommand
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Converts domain [ResolvedMapSnapshot] and layer visibility state into a UI-ready [MapScene]. */
fun mapSnapshotToScene(
    snapshot: ResolvedMapSnapshot,
    showEvents: Boolean,
    showPlaces: Boolean,
    previousPlaceNames: Map<String, String> = emptyMap(),
    previousPlaceIds: Set<String> = emptySet(),
    reducedMotion: Boolean = false,
    corpus: ExplorationCorpus? = null,
): MapScene {
    val activeStep = snapshot.activeStep
    val highlightedPlaces = HashSet<String>()
    val highlightedEvents = HashSet<String>()
    val highlightedAreas = HashSet<String>()
    val highlightedRoutes = HashSet<String>()
    for (target in snapshot.highlightedTargets) {
        when (target) {
            is MapTargetRef.PlaceRef -> highlightedPlaces += target.id
            is MapTargetRef.EventRef -> highlightedEvents += target.id
            is MapTargetRef.AreaRef -> highlightedAreas += target.id
            is MapTargetRef.RouteRef -> highlightedRoutes += target.id
        }
    }
    activeStep?.showAreaId?.let { highlightedAreas += it }

    val activeRouteDrawing: StepRouteDrawing? = activeStep?.let { step ->
        step.drawRoute ?: when (val cam = step.camera) {
            is StepCamera.Follow -> StepRouteDrawing(cam.routeId, cam.fromStationIndex, cam.toStationIndex)
            is StepCamera.Frame -> null
        }
    }
    if (activeStep?.focusMode == true && snapshot.highlightedTargets.isEmpty()) {
        activeRouteDrawing?.let { highlightedRoutes += it.routeId }
        activeStep.showMovement?.let { move ->
            highlightedPlaces += move.fromPlaceId
            highlightedPlaces += move.toPlaceId
        }
    }

    val hasFocusDimming = activeStep != null &&
        (
            snapshot.highlightedTargets.isNotEmpty() ||
                activeStep.focusMode ||
                activeStep.showAreaId != null
            )

    val visiblePlacesById = snapshot.visiblePlaces.associateBy { it.place.id }
    val corpusPlacesById = corpus?.places?.associateBy { it.id }.orEmpty()

    val places = snapshot.visiblePlaces.map { resolved ->
        val id = resolved.place.id
        val prevName = previousPlaceNames[id]?.takeIf { it != resolved.activeName }
        val appeared = previousPlaceIds.isNotEmpty() && id !in previousPlaceIds
        val isHighlighted = id in highlightedPlaces
        MapPlaceMarker(
            id = id,
            name = resolved.activeName,
            previousName = prevName,
            kind = resolved.activeKind,
            coordinates = resolved.coordinates,
            accuracy = resolved.accuracy,
            prominence = resolved.place.prominence,
            highlighted = isHighlighted,
            dimmed = hasFocusDimming && !isHighlighted,
            newlyAppeared = appeared,
        )
    }

    val events = snapshot.visibleEventMarkers.map { marker ->
        val id = marker.event.id
        val isHighlighted = id in highlightedEvents
        MapEventMarker(
            id = id,
            title = marker.event.title,
            orderNumber = marker.event.order,
            kind = marker.event.kind,
            coordinates = marker.coordinates,
            accuracy = marker.accuracy,
            prominence = marker.event.prominence,
            highlighted = isHighlighted,
            dimmed = hasFocusDimming && !isHighlighted,
        )
    }

    val areas = snapshot.visibleAreas.map { resolved ->
        val id = resolved.area.id
        val isHighlighted = id in highlightedAreas
        MapAreaOverlay(
            id = id,
            name = resolved.activeName,
            labelPoint = resolved.area.labelPoint,
            polygonRing = resolved.area.polygonRing,
            highlighted = isHighlighted,
            dimmed = hasFocusDimming && !isHighlighted,
        )
    }

    val routes = snapshot.visibleRoutes.mapNotNull { resolved ->
        val stations = if (activeStep != null) {
            buildRouteStations(
                route = resolved.route,
                activeDrawing = activeRouteDrawing,
                visiblePlacesById = visiblePlacesById,
                corpusPlacesById = corpusPlacesById,
                highlighted = resolved.route.id in highlightedRoutes,
            )
        } else {
            emptyList()
        }
        if (resolved.coordinates.size < 2 && stations.isEmpty()) return@mapNotNull null
        val id = resolved.route.id
        val isHighlighted = id in highlightedRoutes
        MapRouteOverlay(
            id = id,
            coordinates = resolved.coordinates,
            stations = stations,
            progressiveReveal = activeStep != null && activeRouteDrawing?.routeId == id,
            highlighted = isHighlighted,
            dimmed = hasFocusDimming && !isHighlighted,
        )
    }

    val movements = buildMovementArrows(
        activeStep = activeStep,
        visibleRoutes = snapshot.visibleRoutes.map { it.route },
        visiblePlacesById = visiblePlacesById,
        corpusPlacesById = corpusPlacesById,
        corpusRoutes = corpus?.routes.orEmpty(),
    )

    return MapScene(
        places = places,
        events = events,
        areas = areas,
        routes = routes,
        movements = movements,
        showEvents = showEvents,
        showPlaces = showPlaces,
        reducedMotion = reducedMotion,
    )
}

private fun buildRouteStations(
    route: Route,
    activeDrawing: StepRouteDrawing?,
    visiblePlacesById: Map<String, ResolvedPlace>,
    corpusPlacesById: Map<String, Place>,
    highlighted: Boolean,
): List<MapRouteStation> {
    if (route.stationPlaceIds.isEmpty()) return emptyList()
    val range = if (activeDrawing != null && activeDrawing.routeId == route.id) {
        val from = activeDrawing.fromStationIndex.coerceIn(0, route.stationPlaceIds.lastIndex)
        val to = activeDrawing.toStationIndex.coerceIn(from, route.stationPlaceIds.lastIndex)
        from..to
    } else {
        route.stationPlaceIds.indices
    }
    return range.mapNotNull { idx ->
        val pid = route.stationPlaceIds[idx]
        val coord = resolvePlaceCoord(pid, visiblePlacesById, corpusPlacesById) ?: return@mapNotNull null
        val name = visiblePlacesById[pid]?.activeName
            ?: corpusPlacesById[pid]?.states?.lastOrNull()?.name
            ?: pid
        MapRouteStation(
            stationNumber = idx + 1,
            placeId = pid,
            name = name,
            coordinates = coord,
            highlighted = highlighted,
        )
    }
}

private fun buildMovementArrows(
    activeStep: app.seerah.model.StoryStep?,
    visibleRoutes: List<Route>,
    visiblePlacesById: Map<String, ResolvedPlace>,
    corpusPlacesById: Map<String, Place>,
    corpusRoutes: List<Route>,
): List<MapMovementArrow> {
    val movement = activeStep?.showMovement ?: return emptyList()
    val docCoords = movement.routeId?.let { rid ->
        val route = visibleRoutes.firstOrNull { it.id == rid } ?: corpusRoutes.firstOrNull { it.id == rid }
        (route?.geometry as? RouteGeometry.Documented)?.coordinates?.takeIf { it.size >= 2 }
    }
    val path = if (docCoords != null) {
        docCoords
    } else {
        val fromPt = resolvePlaceCoord(movement.fromPlaceId, visiblePlacesById, corpusPlacesById)
        val toPt = resolvePlaceCoord(movement.toPlaceId, visiblePlacesById, corpusPlacesById)
        if (fromPt != null && toPt != null) listOf(fromPt, toPt) else emptyList()
    }
    if (path.size < 2) return emptyList()
    val prev = path[path.lastIndex - 1]
    val tip = path.last()
    return listOf(
        MapMovementArrow(
            id = "${movement.fromPlaceId}->${movement.toPlaceId}",
            path = path,
            bearingDegrees = computeBearingDegrees(prev, tip),
        ),
    )
}

private fun resolvePlaceCoord(
    placeId: String,
    visiblePlacesById: Map<String, ResolvedPlace>,
    corpusPlacesById: Map<String, Place>,
): GeoPoint? = visiblePlacesById[placeId]?.coordinates
    ?: (corpusPlacesById[placeId]?.location as? PlaceLocation.OnMap)?.point

private fun computeBearingDegrees(from: GeoPoint, to: GeoPoint): Double {
    val lat1 = Math.toRadians(from.lat)
    val lat2 = Math.toRadians(to.lat)
    val dLon = Math.toRadians(to.lon - from.lon)
    val y = sin(dLon) * cos(lat2)
    val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
    return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
}

/**
 * Resolves a symbolic [MapCameraCommand] against [corpus] into concrete coordinates and [padding].
 * Returns `null` when all target locations are unknown or off-map, leaving the camera where it was.
 */
fun mapCameraCommandToRequest(
    command: MapCameraCommand,
    corpus: ExplorationCorpus,
    padding: MapViewportPadding = MapViewportPadding(),
): MapCameraRequest? = when (command) {
    is MapCameraCommand.FrameWholeMap -> MapCameraRequest.FrameWholeMap(
        transition = command.transition,
        padding = padding,
    )

    is MapCameraCommand.FrameTargets -> {
        val points = resolveTargetCoordinates(command.targets, corpus)
        if (points.isEmpty()) {
            null
        } else {
            MapCameraRequest.FramePoints(
                points = points,
                shot = command.shot,
                transition = command.transition,
                padding = padding,
            )
        }
    }

    is MapCameraCommand.FollowRoute -> {
        val points = resolveRouteSliceCoordinates(command, corpus)
        if (points.isEmpty()) {
            null
        } else {
            MapCameraRequest.FramePoints(
                points = points,
                shot = command.shot,
                transition = command.transition,
                padding = padding,
            )
        }
    }
}

private fun resolveRouteSliceCoordinates(
    command: MapCameraCommand.FollowRoute,
    corpus: ExplorationCorpus,
): List<GeoPoint> {
    val route = corpus.routes.firstOrNull { it.id == command.routeId } ?: return emptyList()
    val placesById = corpus.places.associateBy { it.id }
    return when (val geom = route.geometry) {
        is RouteGeometry.Documented -> {
            if (geom.stationWaypointIndices.isEmpty() || geom.coordinates.isEmpty()) {
                emptyList()
            } else {
                val fromIdx = command.fromStationIndex.coerceIn(0, geom.stationWaypointIndices.lastIndex)
                val toIdx = command.toStationIndex.coerceIn(fromIdx, geom.stationWaypointIndices.lastIndex)
                val startCoord = geom.stationWaypointIndices[fromIdx].coerceIn(0, geom.coordinates.lastIndex)
                val endCoord = geom.stationWaypointIndices[toIdx].coerceIn(startCoord, geom.coordinates.lastIndex)
                geom.coordinates.subList(startCoord, endCoord + 1)
            }
        }

        RouteGeometry.Undocumented -> {
            if (route.stationPlaceIds.isEmpty()) {
                emptyList()
            } else {
                val fromIdx = command.fromStationIndex.coerceIn(0, route.stationPlaceIds.lastIndex)
                val toIdx = command.toStationIndex.coerceIn(fromIdx, route.stationPlaceIds.lastIndex)
                route.stationPlaceIds.subList(fromIdx, toIdx + 1).mapNotNull { pid ->
                    (placesById[pid]?.location as? PlaceLocation.OnMap)?.point
                }
            }
        }
    }
}

private fun resolveTargetCoordinates(targets: List<MapTargetRef>, corpus: ExplorationCorpus): List<GeoPoint> {
    val placesById = corpus.places.associateBy { it.id }
    val areasById = corpus.areas.associateBy { it.id }
    val routesById = corpus.routes.associateBy { it.id }
    val routesByEvent = corpus.routes.associateBy { it.eventId }
    val eventsById = corpus.events.associateBy { it.id }

    return buildList {
        for (target in targets) {
            when (target) {
                is MapTargetRef.PlaceRef -> {
                    (placesById[target.id]?.location as? PlaceLocation.OnMap)?.point?.let(::add)
                }

                is MapTargetRef.AreaRef -> {
                    val area = areasById[target.id]
                    if (area != null && !area.offMap) {
                        addAll(area.polygonRing)
                        area.labelPoint?.let(::add)
                    }
                }

                is MapTargetRef.RouteRef -> {
                    val route = routesById[target.id]
                    when (val geom = route?.geometry) {
                        is RouteGeometry.Documented -> addAll(geom.coordinates)

                        RouteGeometry.Undocumented -> route.stationPlaceIds.forEach { pid ->
                            (placesById[pid]?.location as? PlaceLocation.OnMap)?.point?.let(::add)
                        }

                        null -> Unit
                    }
                }

                is MapTargetRef.EventRef -> {
                    val event = eventsById[target.id] ?: continue
                    when (val where = event.where) {
                        is EventLocation.SinglePlace -> {
                            (placesById[where.placeId]?.location as? PlaceLocation.OnMap)?.point?.let(::add)
                        }

                        is EventLocation.MultiPlace -> where.placeIds.forEach { pid ->
                            (placesById[pid]?.location as? PlaceLocation.OnMap)?.point?.let(::add)
                        }

                        is EventLocation.AreaTarget -> {
                            val area = areasById[where.areaId]
                            if (area != null && !area.offMap) {
                                addAll(area.polygonRing)
                                area.labelPoint?.let(::add)
                            }
                        }

                        is EventLocation.RouteTarget -> {
                            val route = routesByEvent[event.id]
                            when (val geom = route?.geometry) {
                                is RouteGeometry.Documented -> addAll(geom.coordinates)

                                RouteGeometry.Undocumented -> route.stationPlaceIds.forEach { pid ->
                                    (placesById[pid]?.location as? PlaceLocation.OnMap)?.point?.let(::add)
                                }

                                null -> Unit
                            }
                        }

                        EventLocation.Unknown -> Unit
                    }
                }
            }
        }
    }
}
