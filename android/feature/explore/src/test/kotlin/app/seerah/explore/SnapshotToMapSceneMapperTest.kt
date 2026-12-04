package app.seerah.explore

import app.seerah.domain.MapSnapshotBuilder
import app.seerah.domain.TimelineQuery
import app.seerah.map.MapCameraRequest
import app.seerah.map.MapViewportPadding
import app.seerah.model.Area
import app.seerah.model.AreaState
import app.seerah.model.CalendarAxis
import app.seerah.model.CameraTransition
import app.seerah.model.ContentPackageSummary
import app.seerah.model.EventDepth
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoPoint
import app.seerah.model.HistoricalDate
import app.seerah.model.KnownAccuracy
import app.seerah.model.MapTargetRef
import app.seerah.model.Phase
import app.seerah.model.Place
import app.seerah.model.PlaceKind
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceState
import app.seerah.model.Route
import app.seerah.model.RouteGeometry
import app.seerah.model.SeerahEvent
import app.seerah.model.ShotSize
import app.seerah.model.StateStart
import app.seerah.model.StepCamera
import app.seerah.model.StepMovement
import app.seerah.model.StepPanel
import app.seerah.model.StepRouteDrawing
import app.seerah.model.StepTime
import app.seerah.model.StoryStep
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import app.seerah.session.MapCameraCommand
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class SnapshotToMapSceneMapperTest {
    private val year1Bh = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 1)
    private val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)

    private fun syntheticCorpus(): ExplorationCorpus {
        val placeA = Place(
            id = "place-a",
            kind = PlaceKind.SETTLEMENT,
            location = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(20.60, 58.90)),
            visibility = Visibility.ALWAYS,
            prominence = 1,
            states = listOf(
                PlaceState(StateStart.Baseline, "مكان أ قديم", exists = true),
                PlaceState(StateStart.Dated(year1Ah), "مكان أ جديد", exists = true),
            ),
        )
        val placeB = Place(
            id = "place-b",
            kind = PlaceKind.OTHER,
            location = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(20.66, 58.95)),
            visibility = Visibility.ALWAYS,
            prominence = 2,
            states = listOf(PlaceState(StateStart.Dated(year1Ah), "معلم ب", exists = true)),
        )
        val placeOff = Place(
            id = "place-off",
            kind = PlaceKind.SETTLEMENT,
            location = PlaceLocation.OffMap(KnownAccuracy.GENERAL),
            visibility = Visibility.ALWAYS,
            prominence = 2,
            states = listOf(PlaceState(StateStart.Baseline, "خارج النطاق", exists = true)),
        )
        val event1 = SeerahEvent(
            id = "event-1",
            phaseId = "phase-1",
            order = 1,
            kind = EventKind.MIGRATION,
            depth = EventDepth.MEDIUM,
            title = "حدث للمعاينة",
            date = HistoricalDate.Year(year1Ah),
            where = EventLocation.RouteTarget(KnownAccuracy.GENERAL),
            visibility = Visibility.ALWAYS,
            prominence = 1,
        )
        val eventUnknown = SeerahEvent(
            id = "event-unknown",
            phaseId = "phase-1",
            order = 2,
            kind = EventKind.CALL,
            depth = EventDepth.BRIEF,
            title = "حدث بلا موضع",
            date = HistoricalDate.Year(year1Ah),
            where = EventLocation.Unknown,
            visibility = Visibility.ALWAYS,
            prominence = 2,
        )
        val route = Route(
            id = "route-1",
            eventId = "event-1",
            stationPlaceIds = listOf("place-a", "place-b"),
            geometry = RouteGeometry.Documented(
                coordinates = listOf(GeoPoint(20.60, 58.90), GeoPoint(20.66, 58.95)),
                stationWaypointIndices = listOf(0, 1),
                accuracyNote = "مسار للمعاينة",
            ),
        )
        val area = Area(
            id = "area-1",
            labelPoint = GeoPoint(20.63, 58.92),
            polygonRing = listOf(
                GeoPoint(20.55, 58.85),
                GeoPoint(20.55, 59.00),
                GeoPoint(20.70, 59.00),
                GeoPoint(20.55, 58.85),
            ),
            states = listOf(AreaState(StateStart.Baseline, "إقليم أ", exists = true)),
        )
        return ExplorationCorpus(
            summary = ContentPackageSummary(1, "0.0.1-test", 1, 1L, year1Bh, year1Ah),
            phases = listOf(Phase("phase-1", 1, "مرحلة للمعاينة")),
            sources = emptyMap(),
            places = listOf(placeA, placeB, placeOff),
            areas = listOf(area),
            routes = listOf(route),
            events = listOf(event1, eventUnknown),
            storySummaries = emptyList(),
        )
    }

    @Test
    fun mapSnapshotToScene_detectsRenamesNewAppearancesAndHighlights() {
        val corpus = syntheticCorpus()
        val snapshot = MapSnapshotBuilder.forExploration(
            corpus = corpus,
            query = TimelineQuery(point = year1Ah, openEventId = "event-1"),
        ).copy(highlightedTargets = listOf(MapTargetRef.PlaceRef("place-a")))

        val scene = mapSnapshotToScene(
            snapshot = snapshot,
            showEvents = true,
            showPlaces = false,
            previousPlaceNames = mapOf("place-a" to "مكان أ قديم"),
            previousPlaceIds = setOf("place-a"),
            reducedMotion = false,
        )

        assertTrue(scene.showEvents)
        assertEquals(false, scene.showPlaces)
        val markerA = scene.places.first { it.id == "place-a" }
        assertEquals("مكان أ قديم", markerA.previousName)
        assertTrue(markerA.highlighted)
        val markerB = scene.places.first { it.id == "place-b" }
        assertTrue(markerB.newlyAppeared)
        assertEquals(1, scene.routes.size)
        assertEquals(1, scene.areas.size)
    }

    @Test
    fun mapCameraCommandToRequest_resolvesKnownTargetsAndSkipsOffMapOrUnknownTargets() {
        val corpus = syntheticCorpus()
        val pad = MapViewportPadding(leftPx = 100, topPx = 50)

        val whole = mapCameraCommandToRequest(MapCameraCommand.FrameWholeMap(CameraTransition.CUT), corpus, pad)
        val wholeReq = assertIs<MapCameraRequest.FrameWholeMap>(whole)
        assertEquals(pad, wholeReq.padding)

        val routeCam = mapCameraCommandToRequest(
            MapCameraCommand.FrameTargets(listOf(MapTargetRef.EventRef("event-1")), ShotSize.MEDIUM),
            corpus,
            pad,
        )
        val pointsReq = assertIs<MapCameraRequest.FramePoints>(routeCam)
        assertEquals(2, pointsReq.points.size)
        assertEquals(ShotSize.MEDIUM, pointsReq.shot)

        assertNull(
            mapCameraCommandToRequest(
                MapCameraCommand.FrameTargets(listOf(MapTargetRef.EventRef("event-unknown")), ShotSize.CLOSE),
                corpus,
                pad,
            ),
        )
        assertNull(
            mapCameraCommandToRequest(
                MapCameraCommand.FrameTargets(listOf(MapTargetRef.PlaceRef("place-off")), ShotSize.CLOSE),
                corpus,
                pad,
            ),
        )
    }

    @Test
    fun mapSnapshotToScene_rendersStationsMovementsFocusAndHighlightedArea() {
        val corpus = syntheticCorpus()
        val step = StoryStep(
            id = "step-1",
            order = 1,
            camera = StepCamera.Follow("route-1", 0, 1, ShotSize.MEDIUM, CameraTransition.FLY),
            time = StepTime.At(year1Ah),
            highlight = listOf(MapTargetRef.PlaceRef("place-a")),
            focusMode = true,
            drawRoute = StepRouteDrawing("route-1", 0, 1),
            showMovement = StepMovement(fromPlaceId = "place-a", toPlaceId = "place-b", routeId = "route-1"),
            showAreaId = "area-1",
            panel = StepPanel(titleCard = true),
        )
        val snapshot = MapSnapshotBuilder.forStoryStep(corpus, step, sceneEventId = "event-1")

        val scene = mapSnapshotToScene(
            snapshot = snapshot,
            showEvents = true,
            showPlaces = true,
            corpus = corpus,
        )

        assertTrue(scene.places.first { it.id == "place-a" }.highlighted)
        assertTrue(scene.places.first { it.id == "place-b" }.dimmed)
        assertEquals(1, scene.routes.size)
        val route = scene.routes.single()
        assertTrue(route.progressiveReveal)
        assertEquals(2, route.stations.size)
        assertEquals(1, route.stations.first().stationNumber)
        assertEquals(2, route.stations.last().stationNumber)
        assertEquals(1, scene.movements.size)
        assertTrue(scene.movements.single().path.size >= 2)
        assertTrue(scene.areas.single().highlighted)

        val directStep = step.copy(
            drawRoute = null,
            camera = StepCamera.Frame(listOf(MapTargetRef.PlaceRef("place-a")), ShotSize.MEDIUM),
            showMovement = StepMovement(fromPlaceId = "place-a", toPlaceId = "place-b", routeId = null),
        )
        val directScene = mapSnapshotToScene(
            snapshot = MapSnapshotBuilder.forStoryStep(corpus, directStep, sceneEventId = "event-1"),
            showEvents = true,
            showPlaces = true,
            corpus = corpus,
        )
        assertEquals(1, directScene.movements.size)
        assertEquals(2, directScene.movements.single().path.size)
        assertTrue(directScene.movements.single().bearingDegrees in 0.0..360.0)

        val followReq = assertIs<MapCameraRequest.FramePoints>(
            mapCameraCommandToRequest(
                MapCameraCommand.FollowRoute("route-1", 0, 1, ShotSize.CLOSE, CameraTransition.PAN),
                corpus,
                MapViewportPadding(bottomPx = 100),
            ),
        )
        assertEquals(2, followReq.points.size)
        assertEquals(ShotSize.CLOSE, followReq.shot)
        assertEquals(CameraTransition.PAN, followReq.transition)
    }
}
