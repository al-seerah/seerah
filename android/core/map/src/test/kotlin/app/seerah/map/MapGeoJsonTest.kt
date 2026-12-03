package app.seerah.map

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.model.EventKind
import app.seerah.model.GeoPoint
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MapGeoJsonTest {
    private val place = MapPlaceMarker(
        id = "place-a",
        name = "مكان للمعاينة",
        previousName = "اسم سابق",
        kind = PlaceKind.SETTLEMENT,
        coordinates = GeoPoint(20.62, 58.91),
        accuracy = KnownAccuracy.GENERAL,
        prominence = 1,
        highlighted = true,
    )

    private val event = MapEventMarker(
        id = "event-1",
        title = "حدث للمعاينة",
        orderNumber = 1,
        kind = EventKind.MIGRATION,
        coordinates = GeoPoint(20.65, 58.93),
        accuracy = KnownAccuracy.EXACT,
        prominence = 1,
        dimmed = true,
    )

    @Test
    fun layerGeoJson_respectsLayerTogglesAndProducesValidFeatureCollections() {
        val visiblePlaces = JSONObject(
            MapGeoJson.placesFeatureCollection(
                places = listOf(place),
                showPlaces = true,
                markerImageKey = { "pm_${it.id}" },
                labelImageKey = { "pl_${it.id}" },
            ),
        )
        val placeFeatures = visiblePlaces.getJSONArray("features")
        assertEquals(1, placeFeatures.length())
        val firstProps = placeFeatures.getJSONObject(0).getJSONObject("properties")
        assertEquals("place", firstProps.getString(PROP_TARGET_TYPE))
        assertEquals("place-a", firstProps.getString(PROP_TARGET_ID))

        val hiddenPlaces = JSONObject(
            MapGeoJson.placesFeatureCollection(listOf(place), showPlaces = false, { "" }, { "" }),
        )
        assertEquals(0, hiddenPlaces.getJSONArray("features").length())

        val events = JSONObject(
            MapGeoJson.eventsFeatureCollection(listOf(event), showEvents = true, { "em" }, { "el" }),
        )
        assertEquals(1, events.getJSONArray("features").length())
        assertTrue(
            events.getJSONArray("features").getJSONObject(0).getJSONObject("properties").getDouble(PROP_OPACITY) < 1.0,
        )

        val generalAreas = JSONObject(MapGeoJson.generalAreasFeatureCollection(listOf(place), listOf(event)))
        assertEquals(1, generalAreas.getJSONArray("features").length())
    }

    @Test
    fun routesAndAreas_buildLineStringsAndPolygonsWithoutDegenerateGeometries() {
        val routes = JSONObject(
            MapGeoJson.routesFeatureCollection(
                listOf(
                    MapRouteOverlay("r-bad", listOf(GeoPoint(20.60, 58.90))),
                    MapRouteOverlay("r-good", listOf(GeoPoint(20.60, 58.90), GeoPoint(20.68, 58.95))),
                ),
            ),
        )
        assertEquals(1, routes.getJSONArray("features").length())
        assertEquals(
            "r-good",
            routes.getJSONArray("features").getJSONObject(0).getJSONObject("properties").getString(PROP_TARGET_ID),
        )

        val ring = listOf(
            GeoPoint(20.55, 58.85),
            GeoPoint(20.55, 58.95),
            GeoPoint(20.70, 58.95),
            GeoPoint(20.55, 58.85),
        )
        val areas = listOf(MapAreaOverlay(id = "area-1", name = "إقليم للمعاينة", polygonRing = ring))
        val fill = JSONObject(MapGeoJson.areasFillFeatureCollection(areas))
        val labels = JSONObject(MapGeoJson.areasLabelFeatureCollection(areas) { "al_${it.id}" })
        assertEquals(1, fill.getJSONArray("features").length())
        assertEquals(1, labels.getJSONArray("features").length())
    }
}
