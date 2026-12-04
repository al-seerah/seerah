package app.seerah.map

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceKind
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class MapLabelRendererTest {
    @Test
    fun labelAndMarkerBitmaps_renderNonEmptyBitmapsWithExpectedRelativeDimensions() {
        val style = MapSceneStyle.Default
        val plainLabel = MapLabelRenderer.renderPlaceLabel(
            name = "مكان للمعاينة",
            ghostPreviousName = null,
            prominence = 1,
            style = style,
            density = 2f,
        )
        val renameLabel = MapLabelRenderer.renderPlaceLabel(
            name = "مكان للمعاينة",
            ghostPreviousName = "اسم قديم",
            prominence = 1,
            style = style,
            density = 2f,
        )
        assertTrue(plainLabel.width > 1 && plainLabel.height > 1)
        assertTrue(renameLabel.height > plainLabel.height)

        val marker = MapLabelRenderer.renderPlaceMarker(
            kind = PlaceKind.SETTLEMENT,
            highlighted = false,
            accuracy = KnownAccuracy.EXACT,
            pulseFraction = 0f,
            style = style,
            density = 2f,
        )
        val highlightedPulseMarker = MapLabelRenderer.renderPlaceMarker(
            kind = PlaceKind.SETTLEMENT,
            highlighted = true,
            accuracy = KnownAccuracy.GENERAL,
            pulseFraction = 0.8f,
            style = style,
            density = 2f,
        )
        assertTrue(highlightedPulseMarker.width > marker.width)

        val eventMarker = MapLabelRenderer.renderEventMarker(orderNumber = 2, highlighted = true, style, density = 2f)
        val region = MapLabelRenderer.renderRegionLabel("إقليم للمعاينة", style, density = 2f)
        val pill = MapLabelRenderer.renderEventTitlePill("حدث للمعاينة", style, density = 2f)
        val station = MapLabelRenderer.renderStationBadge(stationNumber = 3, highlighted = true, style, density = 2f)
        val arrow = MapLabelRenderer.renderMovementArrowhead(style, density = 2f)
        assertTrue(eventMarker.width > 0 && region.width > 0 && pill.width > pill.height)
        assertTrue(station.width > 0 && station.height == station.width)
        assertTrue(arrow.width > 0 && arrow.height == arrow.width)
    }
}
