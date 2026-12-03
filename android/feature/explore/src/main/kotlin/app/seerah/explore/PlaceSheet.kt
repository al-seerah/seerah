package app.seerah.explore

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import app.seerah.designsystem.SeerahEventCompactCard
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.TimeStateResolver
import app.seerah.model.EventKind
import app.seerah.model.EventLocation
import app.seerah.model.ExplorationCorpus
import app.seerah.model.Place
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint
import app.seerah.ui.formatEndOfYearLabel
import app.seerah.ui.formatHistoricalDate
import app.seerah.ui.toArabicIndicDigits

/** Sheet content showing a tapped or opened [Place] and its events up to [exploreTime] (Penpot `Map / Place · ...`). */
@Composable
fun PlaceSheet(
    placeId: String,
    corpus: ExplorationCorpus?,
    exploreTime: TimelinePoint?,
    onClose: () -> Unit,
    onOpenEvent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val place = corpus?.places?.firstOrNull { it.id == placeId }
    val activeState = if (place != null && exploreTime != null) {
        TimeStateResolver.resolvePlaceState(place, exploreTime)
    } else {
        null
    }
    val placeName = activeState?.name ?: place?.states?.lastOrNull()?.name ?: placeId
    val timeLabel = exploreTime?.let { formatEndOfYearLabel(context, it) }.orEmpty()
    val relatedEvents = if (corpus != null) {
        findRelatedEventsForPlace(placeId, corpus, exploreTime)
    } else {
        emptyList()
    }

    val spacing = SeerahTheme.spacing
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography

    Column(modifier = modifier.fillMaxWidth()) {
        SeerahSheetHeader(
            title = placeName,
            closeDescription = stringResource(R.string.action_close),
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s2),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (timeLabel.isNotBlank()) {
                Text(
                    text = stringResource(R.string.place_sheet_meta, timeLabel),
                    style = typography.supporting,
                    color = colors.textSecondary,
                )
            }
            Text(
                text = stringResource(R.string.place_sheet_description),
                style = typography.bodySmall,
                color = colors.textSecondary,
            )
            if (relatedEvents.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.place_sheet_related_events,
                        relatedEvents.size.toArabicIndicDigits(),
                    ),
                    style = typography.supporting,
                    color = colors.textSecondary,
                )
                relatedEvents.forEach { event ->
                    SeerahEventCompactCard(
                        title = event.title,
                        metadata = formatRelatedEventMeta(context, event),
                        icon = eventIcon(event.kind),
                        onClick = { onOpenEvent(event.id) },
                    )
                }
            }
            Spacer(Modifier.height(spacing.s4))
        }
    }
}

private fun formatRelatedEventMeta(context: Context, event: SeerahEvent): String =
    context.getString(R.string.place_sheet_related_event_subtitle, formatHistoricalDate(context, event.date))

fun findRelatedEventsForPlace(
    placeId: String,
    corpus: ExplorationCorpus,
    exploreTime: TimelinePoint?,
): List<SeerahEvent> {
    val upperBound = exploreTime?.asQueryUpperBoundKey()
    val routesByEvent = corpus.routes.associateBy { it.eventId }
    return corpus.events
        .filter { event ->
            val beforeTime = upperBound == null ||
                event.date.timelinePointOrNull == null ||
                event.date.timelinePointOrNull!!.asStateStartKey() <= upperBound
            if (!beforeTime) return@filter false
            when (val where = event.where) {
                is EventLocation.SinglePlace -> where.placeId == placeId
                is EventLocation.MultiPlace -> placeId in where.placeIds
                is EventLocation.RouteTarget -> routesByEvent[event.id]?.stationPlaceIds?.contains(placeId) == true
                is EventLocation.AreaTarget, EventLocation.Unknown -> false
            }
        }
        .sortedWith(compareBy({ it.date.timelinePointOrNull }, { it.order }, { it.id }))
}

fun eventIcon(kind: EventKind): SeerahIcons = when (kind) {
    EventKind.EXPEDITION -> SeerahIcons.Battle
    EventKind.MIGRATION -> SeerahIcons.Route
    EventKind.FOUNDING -> SeerahIcons.Landmark
    else -> SeerahIcons.Book
}
