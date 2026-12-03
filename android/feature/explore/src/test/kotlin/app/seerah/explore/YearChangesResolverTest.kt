package app.seerah.explore

import app.seerah.model.CalendarAxis
import app.seerah.model.ContentPackageSummary
import app.seerah.model.EventDepth
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.GeoPoint
import app.seerah.model.HistoricalDate
import app.seerah.model.KnownAccuracy
import app.seerah.model.Phase
import app.seerah.model.Place
import app.seerah.model.PlaceKind
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceState
import app.seerah.model.SeerahEvent
import app.seerah.model.StateStart
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Test

class YearChangesResolverTest {
    private val year1Bh = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 1)
    private val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)

    @Test
    fun resolve_collectsYearEventsUnlocatedEventsRenamesAndAppearances() {
        val corpus = ExplorationCorpus(
            summary = ContentPackageSummary(1, "0.0.1-test", 1, 1L, year1Bh, year1Ah),
            phases = listOf(Phase("phase-1", 1, "المرحلة الأولى")),
            sources = emptyMap(),
            places = listOf(
                Place(
                    id = "place-renamed",
                    kind = PlaceKind.SETTLEMENT,
                    location = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(20.60, 58.90)),
                    visibility = Visibility.ALWAYS,
                    prominence = 1,
                    states = listOf(
                        PlaceState(StateStart.Baseline, "اسم قديم", exists = true),
                        PlaceState(StateStart.Dated(year1Ah), "اسم جديد", exists = true),
                    ),
                ),
                Place(
                    id = "place-new",
                    kind = PlaceKind.MOSQUE,
                    location = PlaceLocation.OnMap(KnownAccuracy.EXACT, GeoPoint(20.61, 58.91)),
                    visibility = Visibility.ALWAYS,
                    prominence = 2,
                    states = listOf(PlaceState(StateStart.Dated(year1Ah), "معلم جديد", exists = true)),
                ),
            ),
            areas = emptyList(),
            routes = emptyList(),
            events = listOf(
                SeerahEvent(
                    id = "event-1",
                    phaseId = "phase-1",
                    order = 1,
                    kind = EventKind.FOUNDING,
                    depth = EventDepth.MEDIUM,
                    title = "حدث بموضع",
                    date = HistoricalDate.Year(year1Ah),
                    where = EventLocation.SinglePlace("place-renamed", KnownAccuracy.EXACT),
                    visibility = Visibility.ALWAYS,
                    prominence = 1,
                ),
                SeerahEvent(
                    id = "event-unlocated",
                    phaseId = "phase-1",
                    order = 2,
                    kind = EventKind.CALL,
                    depth = EventDepth.BRIEF,
                    title = "حدث بلا موضع",
                    date = HistoricalDate.Year(year1Ah),
                    where = EventLocation.Unknown,
                    visibility = Visibility.ALWAYS,
                    prominence = 2,
                ),
            ),
            storySummaries = emptyList(),
        )

        val summary = YearChangesResolver.resolve(corpus, year1Ah)
        assertEquals("المرحلة الأولى", summary.phaseTitle)
        assertEquals(2, summary.events.size)
        assertEquals(listOf("event-unlocated"), summary.unlocatedEvents.map { it.id })
        assertEquals(2, summary.mapChanges.size)
        assertIs<YearMapChange.PlaceRenamed>(summary.mapChanges[0])
        assertIs<YearMapChange.PlaceAppeared>(summary.mapChanges[1])
        assertTrue(summary.mapChanges[0].label.contains("اسم قديم"))
    }
}
