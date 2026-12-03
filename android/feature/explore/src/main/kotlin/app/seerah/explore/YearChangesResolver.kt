package app.seerah.explore

import app.seerah.domain.TimeStateResolver
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.PlaceKind
import app.seerah.model.PlaceLocation
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint

/** Summarizes everything attested for one calendar year across events, map changes, and unlocated items. */
data class YearSummaryData(
    val yearPoint: TimelinePoint,
    val phaseTitle: String?,
    val events: List<SeerahEvent>,
    val unlocatedEvents: List<SeerahEvent>,
    val mapChanges: List<YearMapChange>,
)

/** One map transition occurring between the previous year and the selected year. */
sealed interface YearMapChange {
    val label: String

    data class PlaceRenamed(val placeId: String, val oldName: String, val newName: String) : YearMapChange {
        override val label: String = "$oldName ← $newName"
    }

    data class PlaceAppeared(val placeId: String, val name: String, val kind: PlaceKind) : YearMapChange {
        override val label: String = name
    }

    data class AreaChanged(val areaId: String, val name: String) : YearMapChange {
        override val label: String = name
    }
}

/** Derives [YearSummaryData] for [yearPoint] cleanly on the JVM from [corpus]. */
object YearChangesResolver {
    fun resolve(corpus: ExplorationCorpus, yearPoint: TimelinePoint): YearSummaryData {
        val canonicalYear = yearPoint.yearOnly()
        val prevYear = canonicalYear.previousYear()
        val continuous = canonicalYear.continuousYear

        val eventsInYear = corpus.events
            .filter { it.date.timelinePointOrNull?.continuousYear == continuous }
            .sortedWith(compareBy({ it.order }, { it.id }))

        val placesById = corpus.places.associateBy { it.id }
        val unlocated = eventsInYear.filter { event ->
            when (val where = event.where) {
                EventLocation.Unknown -> true
                is EventLocation.SinglePlace -> placesById[where.placeId]?.location is PlaceLocation.Unknown
                else -> false
            }
        }

        val mapChanges = buildList {
            for (place in corpus.places) {
                val curr = TimeStateResolver.resolvePlaceState(place, canonicalYear) ?: continue
                if (!curr.exists) continue
                val prev = TimeStateResolver.resolvePlaceState(place, prevYear)
                when {
                    prev == null || !prev.exists -> {
                        add(YearMapChange.PlaceAppeared(place.id, curr.name, curr.kindOverride ?: place.kind))
                    }

                    prev.name != curr.name -> {
                        add(YearMapChange.PlaceRenamed(place.id, prev.name, curr.name))
                    }
                }
            }
            for (area in corpus.areas) {
                val curr = TimeStateResolver.resolveAreaState(area, canonicalYear) ?: continue
                if (!curr.exists) continue
                val prev = TimeStateResolver.resolveAreaState(area, prevYear)
                if (prev == null || !prev.exists || prev.name != curr.name) {
                    add(YearMapChange.AreaChanged(area.id, curr.name))
                }
            }
        }

        val phasesById = corpus.phases.associateBy { it.id }
        val phaseTitle = eventsInYear.firstOrNull()?.let { phasesById[it.phaseId]?.title }

        return YearSummaryData(
            yearPoint = canonicalYear,
            phaseTitle = phaseTitle,
            events = eventsInYear,
            unlocatedEvents = unlocated,
            mapChanges = mapChanges,
        )
    }
}
