package app.seerah.userdata

import app.seerah.model.CalendarAxis
import app.seerah.model.EventDepth
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.HistoricalDate
import app.seerah.model.Phase
import app.seerah.model.SeerahEvent
import app.seerah.model.Situation
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class ReadingProgressCalculatorTest {
    private val time = TimelinePoint(CalendarAxis.HIJRI, year = 1)
    private val skippablePhase = Phase(id = "phase-1", order = 1, title = "مثال مرحلة ١", skippable = true)
    private val regularPhase = Phase(id = "phase-2", order = 2, title = "مثال مرحلة ٢", skippable = false)

    private val simpleEvent = SeerahEvent(
        id = "ev-simple",
        phaseId = skippablePhase.id,
        order = 1,
        kind = EventKind.CALL,
        depth = EventDepth.BRIEF,
        title = "حدث بسيط",
        date = HistoricalDate.Year(time),
        where = EventLocation.Unknown,
        visibility = Visibility.ALWAYS,
        prominence = 1,
    )

    private val complexEvent = SeerahEvent(
        id = "ev-complex",
        phaseId = skippablePhase.id,
        order = 2,
        kind = EventKind.EXPEDITION,
        depth = EventDepth.DEEP,
        title = "حدث بمواقف",
        date = HistoricalDate.Year(time),
        where = EventLocation.Unknown,
        visibility = Visibility.ALWAYS,
        prominence = 1,
        situations = listOf(
            Situation(id = "sit-1", order = 1, title = "موقف ١"),
            Situation(id = "sit-2", order = 2, title = "موقف ٢"),
        ),
    )

    @Test
    fun eventWithoutSituations_isCompleteOnceOpened() {
        assertEquals(
            EventReadingStatus.NOT_STARTED,
            ReadingProgressCalculator.eventStatus(simpleEvent, ReadingProgress()),
        )
        val opened = ReadingProgress().withOpenedEvent(simpleEvent.id)
        assertEquals(EventReadingStatus.COMPLETE, ReadingProgressCalculator.eventStatus(simpleEvent, opened))
    }

    @Test
    fun eventWithSituations_tracksPartialVsAllSituationsOpened() {
        val partial = ReadingProgress().withOpenedSituation(complexEvent.id, "sit-1")
        assertEquals(EventReadingStatus.IN_PROGRESS, ReadingProgressCalculator.eventStatus(complexEvent, partial))

        val complete = partial.withOpenedSituation(complexEvent.id, "sit-2")
        assertEquals(EventReadingStatus.COMPLETE, ReadingProgressCalculator.eventStatus(complexEvent, complete))
    }

    @Test
    fun phaseProgress_countsCompletedEventsOverAllEventsAndRespectsSkippable() {
        val events = listOf(simpleEvent, complexEvent)
        val partial = ReadingProgress()
            .withOpenedEvent(simpleEvent.id)
            .withOpenedSituation(complexEvent.id, "sit-1")
            .withPhaseSkipped(skippablePhase.id, true)
            .withPhaseSkipped(regularPhase.id, true)

        val skippableSummary = ReadingProgressCalculator.phaseProgress(skippablePhase, events, partial)
        assertEquals(1, skippableSummary.completedEvents)
        assertEquals(2, skippableSummary.totalEvents)
        assertEquals(50, skippableSummary.percentage)
        assertTrue(skippableSummary.isSkipped)

        val nonSkippableSummary = ReadingProgressCalculator.phaseProgress(regularPhase, emptyList(), partial)
        assertEquals(0, nonSkippableSummary.percentage)
        assertFalse(nonSkippableSummary.isSkipped)
    }
}
