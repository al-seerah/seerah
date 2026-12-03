package app.seerah.explore

import app.seerah.domain.ResolvedMapSnapshot
import app.seerah.map.MapAreaOverlay
import app.seerah.map.MapCameraRequest
import app.seerah.map.MapEventMarker
import app.seerah.map.MapPlaceMarker
import app.seerah.map.MapRouteOverlay
import app.seerah.map.MapScene
import app.seerah.map.MapViewportPadding
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoPoint
import app.seerah.model.MapTargetRef
import app.seerah.model.PlaceLocation
import app.seerah.model.RouteGeometry
import app.seerah.session.MapCameraCommand

/** Converts domain [ResolvedMapSnapshot] and layer visibility state into a UI-ready [MapScene]. */
fun mapSnapshotToScene(
    snapshot: ResolvedMapSnapshot,
    showEvents: Boolean,
    showPlaces: Boolean,
    previousPlaceNames: Map<String, String> = emptyMap(),
    previousPlaceIds: Set<String> = emptySet(),
    reducedMotion: Boolean = false,
): MapScene {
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
    snapshot.activeStep?.showAreaId?.let { highlightedAreas += it }

    val hasHighlight = snapshot.highlightedTargets.isNotEmpty()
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
            dimmed = hasHighlight && !isHighlighted && snapshot.activeStep != null,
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
            dimmed = hasHighlight && !isHighlighted && snapshot.activeStep != null,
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
            dimmed = hasHighlight && !isHighlighted && snapshot.activeStep != null,
        )
    }

    val routes = snapshot.visibleRoutes.mapNotNull { resolved ->
        if (resolved.coordinates.size < 2) return@mapNotNull null
        val id = resolved.route.id
        val isHighlighted = id in highlightedRoutes
        MapRouteOverlay(
            id = id,
            coordinates = resolved.coordinates,
            highlighted = isHighlighted,
            dimmed = hasHighlight && !isHighlighted,
        )
    }

    return MapScene(
        places = places,
        events = events,
        areas = areas,
        routes = routes,
        showEvents = showEvents,
        showPlaces = showPlaces,
        reducedMotion = reducedMotion,
    )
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
