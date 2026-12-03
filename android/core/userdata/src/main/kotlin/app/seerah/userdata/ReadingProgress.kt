package app.seerah.userdata

import app.seerah.model.Phase
import app.seerah.model.SeerahEvent

/** Device-local reading completion marks (v1-app-shell-spec D3). */
data class ReadingProgress(
    val openedEventIds: Set<String> = emptySet(),
    val openedSituationsByEvent: Map<String, Set<String>> = emptyMap(),
    val skippedPhaseIds: Set<String> = emptySet(),
) {
    init {
        require(openedEventIds.all { it.isNotBlank() }) { "openedEventIds must not contain blank IDs." }
        require(skippedPhaseIds.all { it.isNotBlank() }) { "skippedPhaseIds must not contain blank IDs." }
        for ((eventId, situations) in openedSituationsByEvent) {
            require(eventId.isNotBlank()) { "openedSituationsByEvent key must not be blank." }
            require(situations.all { it.isNotBlank() }) {
                "openedSituationsByEvent[$eventId] must not contain blank IDs."
            }
        }
    }

    /** Returns an updated [ReadingProgress] marking [eventId] (without situations) as opened. */
    fun withOpenedEvent(eventId: String): ReadingProgress = copy(openedEventIds = openedEventIds + eventId)

    /** Returns an updated [ReadingProgress] marking [situationId] under [eventId] as opened. */
    fun withOpenedSituation(eventId: String, situationId: String): ReadingProgress {
        val updatedSituations = openedSituationsByEvent[eventId].orEmpty() + situationId
        return copy(
            openedEventIds = openedEventIds + eventId,
            openedSituationsByEvent = openedSituationsByEvent + (eventId to updatedSituations),
        )
    }

    /** Toggles whether [phaseId] is marked skipped. */
    fun withPhaseSkipped(phaseId: String, skipped: Boolean): ReadingProgress = copy(
        skippedPhaseIds = if (skipped) skippedPhaseIds + phaseId else skippedPhaseIds - phaseId,
    )
}

/** Completion status of a single event per Owner Decision D3. */
enum class EventReadingStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETE,
}

/** Computed completion summary for a single [Phase]. */
data class PhaseReadingProgress(
    val phaseId: String,
    val completedEvents: Int,
    val totalEvents: Int,
    val isSkipped: Boolean,
) {
    val percentage: Int
        get() = if (totalEvents <= 0) 0 else (completedEvents * 100) / totalEvents

    val fraction: Float
        get() = if (totalEvents <= 0) 0f else completedEvents.toFloat() / totalEvents.toFloat()
}

/** Pure calculator applying Owner Decision D3 rules over corpus models and saved [ReadingProgress]. */
object ReadingProgressCalculator {
    fun eventStatus(event: SeerahEvent, progress: ReadingProgress): EventReadingStatus {
        if (event.situations.isEmpty()) {
            return if (event.id in progress.openedEventIds) {
                EventReadingStatus.COMPLETE
            } else {
                EventReadingStatus.NOT_STARTED
            }
        }
        val opened = progress.openedSituationsByEvent[event.id].orEmpty()
        val openedCount = event.situations.count { it.id in opened }
        return when {
            openedCount <= 0 -> EventReadingStatus.NOT_STARTED
            openedCount >= event.situations.size -> EventReadingStatus.COMPLETE
            else -> EventReadingStatus.IN_PROGRESS
        }
    }

    fun phaseProgress(phase: Phase, eventsInPhase: List<SeerahEvent>, progress: ReadingProgress): PhaseReadingProgress {
        val completedCount = eventsInPhase.count { eventStatus(it, progress) == EventReadingStatus.COMPLETE }
        return PhaseReadingProgress(
            phaseId = phase.id,
            completedEvents = completedCount,
            totalEvents = eventsInPhase.size,
            isSkipped = phase.skippable && phase.id in progress.skippedPhaseIds,
        )
    }
}
