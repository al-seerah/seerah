package app.seerah.explore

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
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahSituationCard
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.CertaintyNote
import app.seerah.domain.CertaintyNoteResolver
import app.seerah.model.EventDetail
import app.seerah.model.ExplorationCorpus
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceReference
import app.seerah.model.Situation
import app.seerah.model.TextKind
import app.seerah.model.TimelinePoint
import app.seerah.ui.CertaintyNotesList
import app.seerah.ui.formatHistoricalDate

/**
 * Panel shown when an event (or a situation certainty view) is opened over the map
 * (Penpot `Map / Hijrah · event opened`, `Map / Badr · event opened`, `Map / Situation · ...`).
 */
@Composable
fun EventSheet(
    eventId: String,
    situationId: String?,
    corpus: ExplorationCorpus?,
    eventDetail: EventDetail?,
    exploreTime: TimelinePoint?,
    hasStoryForEvent: Boolean,
    onClose: () -> Unit,
    onStartStory: () -> Unit,
    onExploreSituations: () -> Unit,
    onOpenReaderSituation: (String, String?) -> Unit,
    onOpenVerseDialog: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val event = eventDetail?.event ?: corpus?.events?.firstOrNull { it.id == eventId }
    val situation = if (situationId != null) {
        event?.situations?.firstOrNull { it.id == situationId }
    } else {
        null
    }
    val quranText = eventDetail?.texts?.firstOrNull { it.kind == TextKind.QURAN }

    val notes: List<CertaintyNote> = if (event != null && corpus != null) {
        val placesById = corpus.places.associateBy { it.id }
        val areasById = corpus.areas.associateBy { it.id }
        val route = corpus.routes.firstOrNull { it.eventId == event.id }
        CertaintyNoteResolver.forEvent(event, placesById, areasById, route, exploreTime)
    } else {
        emptyList()
    }

    val spacing = SeerahTheme.spacing
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography

    Column(modifier = modifier.fillMaxWidth()) {
        SeerahSheetHeader(
            title = situation?.title ?: event?.title ?: eventId,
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
            if (event != null) {
                val meta = if (situation != null) {
                    "${event.title} · ${formatHistoricalDate(context, event.date)}"
                } else {
                    formatHistoricalDate(context, event.date)
                }
                Text(text = meta, style = typography.supporting, color = colors.textSecondary)

                if (situation != null && corpus != null) {
                    SituationCertaintyCard(
                        situation = situation,
                        eventTitle = event.title,
                        meta = meta,
                        corpus = corpus,
                        onRead = { onOpenReaderSituation(event.id, situation.id) },
                    )
                } else {
                    event.leadIn?.let { lead ->
                        Text(text = lead, style = typography.bodySmall, color = colors.textSecondary)
                    }
                    CertaintyNotesList(notes = notes, highlightFirstAsBanner = false)

                    if (hasStoryForEvent) {
                        SeerahPrimaryButton(
                            label = stringResource(R.string.event_sheet_follow_story),
                            onClick = onStartStory,
                            modifier = Modifier.fillMaxWidth(),
                            icon = SeerahIcons.Story,
                        )
                    }
                    if (event.situations.isNotEmpty()) {
                        val buttonModifier = Modifier.fillMaxWidth()
                        if (hasStoryForEvent) {
                            SeerahSecondaryButton(
                                label = stringResource(R.string.event_sheet_explore_situations),
                                onClick = onExploreSituations,
                                modifier = buttonModifier,
                                icon = SeerahIcons.Place,
                            )
                        } else {
                            SeerahPrimaryButton(
                                label = stringResource(R.string.event_sheet_explore_situations),
                                onClick = onExploreSituations,
                                modifier = buttonModifier,
                                icon = SeerahIcons.Place,
                            )
                        }
                    } else {
                        val actionLabel = stringResource(R.string.event_sheet_read_event)
                        if (hasStoryForEvent) {
                            SeerahSecondaryButton(
                                label = actionLabel,
                                onClick = { onOpenReaderSituation(event.id, null) },
                                modifier = Modifier.fillMaxWidth(),
                                icon = SeerahIcons.Book,
                            )
                        } else {
                            SeerahPrimaryButton(
                                label = actionLabel,
                                onClick = { onOpenReaderSituation(event.id, null) },
                                modifier = Modifier.fillMaxWidth(),
                                icon = SeerahIcons.Book,
                            )
                        }
                    }

                    if (quranText != null) {
                        SeerahTextButton(
                            label = stringResource(R.string.event_sheet_open_verse),
                            onClick = { onOpenVerseDialog(quranText.id) },
                            icon = SeerahIcons.Book,
                        )
                    }
                }
            }
            Spacer(Modifier.height(spacing.s4))
        }
    }
}

@Composable
private fun SituationCertaintyCard(
    situation: Situation,
    eventTitle: String,
    meta: String,
    corpus: ExplorationCorpus,
    onRead: () -> Unit,
) {
    val placeRef = situation.place
    val place = (placeRef as? PlaceReference.Known)?.let { known ->
        corpus.places.firstOrNull { it.id == known.placeId }
    }
    val placeName = place?.states?.lastOrNull()?.name ?: ""
    val uncertainBadge = when {
        placeRef is PlaceReference.Unknown || place?.location is PlaceLocation.Unknown ->
            stringResource(R.string.event_sheet_place_unknown_badge)

        placeRef is PlaceReference.Known &&
            (
                placeRef.accuracy == app.seerah.model.KnownAccuracy.GENERAL ||
                    (place?.location as? PlaceLocation.OnMap)?.accuracy == app.seerah.model.KnownAccuracy.GENERAL
                ) ->
            stringResource(R.string.event_sheet_general_place_badge, placeName)

        else -> null
    }
    val bodyText = when {
        placeRef is PlaceReference.Unknown || place?.location is PlaceLocation.Unknown ->
            stringResource(R.string.event_sheet_unknown_place_body)

        uncertainBadge != null ->
            stringResource(R.string.event_sheet_general_place_body)

        else -> eventTitle
    }
    SeerahSituationCard(
        title = situation.title,
        metadata = meta,
        body = bodyText,
        readLabel = stringResource(R.string.event_sheet_read_situation),
        onRead = onRead,
        uncertainPlaceLabel = uncertainBadge,
    )
}
