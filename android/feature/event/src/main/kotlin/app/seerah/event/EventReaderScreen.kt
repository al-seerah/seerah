package app.seerah.event

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import app.seerah.designsystem.SeerahExcerptBadge
import app.seerah.designsystem.SeerahExpandableSection
import app.seerah.designsystem.SeerahFullNarrationLink
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahLayerHiddenBanner
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahReaderLoadingSkeleton
import app.seerah.designsystem.SeerahReaderSource
import app.seerah.designsystem.SeerahReaderTopBar
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahSituationCard
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToolbarButton
import app.seerah.designsystem.SeerahUncertainPlaceBadge
import app.seerah.domain.CertaintyNote
import app.seerah.model.ContentText
import app.seerah.model.EventKind
import app.seerah.model.EventRelation
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceReference
import app.seerah.model.RelationType
import app.seerah.model.SeerahEvent
import app.seerah.model.Situation
import app.seerah.model.SourceWork
import app.seerah.model.TextKind
import app.seerah.ui.CertaintyNotesList
import app.seerah.ui.formatCertaintyNote
import app.seerah.ui.formatHistoricalDate
import app.seerah.ui.formatSourceCitation
import app.seerah.ui.toArabicIndicDigits
import app.seerah.userdata.ReaderTextSize

/** UI callbacks wired to [EventReaderScreen]. */
@Immutable
data class EventReaderCallbacks(
    val onBack: () -> Unit,
    val onCopy: (String) -> Unit,
    val onShare: (String) -> Unit,
    val onOpenTextSettings: () -> Unit,
    val onToggleFullNarration: (String) -> Unit,
    val onToggleExplanation: (String) -> Unit,
    val onOpenSource: (String) -> Unit,
    val onOpenSituation: (String, String) -> Unit,
    val onOpenEvent: (String) -> Unit,
    val onRetry: () -> Unit,
    val onDismissContentUpdatedNotice: () -> Unit,
    val onPreviousStoryStep: () -> Unit = {},
    val onNextStoryStep: () -> Unit = {},
    val onReturnToStory: () -> Unit = {},
    val onExitStory: (Boolean) -> Unit = {},
)

/**
 * Full event & situation reader placing original narrations and verses first, separating
 * editorial commentary visually, and exposing source citations, copy/share (D4), text size,
 * certainty notes, and off-map cards (Penpot `Reading / ...` boards).
 */
@Composable
fun EventReaderScreen(
    state: EventReaderUiState,
    callbacks: EventReaderCallbacks,
    modifier: Modifier = Modifier,
    copiedMessageVisible: Boolean = false,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val ready = state.content as? EventReaderContentState.Ready

    val headerTitle = ready?.activeSituation?.title ?: ready?.detail?.event?.title ?: ""
    val shareText = if (ready != null && ready.textBlocks.isNotEmpty()) {
        ShareAndCopyFormatter.formatForSharing(
            context = context,
            heading = headerTitle,
            texts = ready.textBlocks.map { it.displayText },
            sources = ready.detail.sources,
            expandedExplanationIds = ready.textBlocks
                .filter { it.isExplanationExpanded }
                .map { it.displayText.id }
                .toSet(),
        )
    } else {
        null
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        // LTR action order per SeerahReaderTopBar contract: copy, share, text size.
        SeerahReaderTopBar(
            title = headerTitle,
            backDescription = stringResource(R.string.reader_back),
            onBack = callbacks.onBack,
            actions = {
                SeerahToolbarButton(
                    icon = SeerahIcons.Copy,
                    contentDescription = stringResource(R.string.reader_copy_cd),
                    onClick = { shareText?.let(callbacks.onCopy) },
                    enabled = shareText != null,
                )
                SeerahToolbarButton(
                    icon = SeerahIcons.Share,
                    contentDescription = stringResource(R.string.reader_share_cd),
                    onClick = { shareText?.let(callbacks.onShare) },
                    enabled = shareText != null,
                )
                SeerahToolbarButton(
                    icon = SeerahIcons.TextSize,
                    contentDescription = stringResource(R.string.reader_text_size_cd),
                    onClick = callbacks.onOpenTextSettings,
                )
            },
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            if (copiedMessageVisible) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(SeerahTheme.radius.md),
                    color = colors.surfaceSelected,
                    border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
                ) {
                    Text(
                        text = stringResource(R.string.reader_copied_banner),
                        style = typography.label,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(spacing.s3),
                    )
                }
            }

            if (state.contentUpdatedNotice) {
                SeerahLayerHiddenBanner(
                    message = stringResource(R.string.reader_content_updated),
                    actionLabel = stringResource(R.string.reader_dismiss),
                    onAction = callbacks.onDismissContentUpdatedNotice,
                )
            }

            when (val content = state.content) {
                EventReaderContentState.Loading -> {
                    SeerahReaderLoadingSkeleton(
                        contentDescription = stringResource(R.string.reader_loading_cd),
                    )
                }

                EventReaderContentState.Error -> {
                    ReaderStateMessageCard(
                        title = stringResource(R.string.reader_error_title),
                        body = stringResource(R.string.reader_error_message),
                        actionLabel = stringResource(R.string.reader_retry),
                        onAction = callbacks.onRetry,
                    )
                }

                EventReaderContentState.NotFound -> {
                    ReaderStateMessageCard(
                        title = stringResource(R.string.reader_not_found_title),
                        body = stringResource(R.string.reader_not_found_message),
                        actionLabel = stringResource(R.string.reader_back),
                        onAction = callbacks.onBack,
                    )
                }

                is EventReaderContentState.Ready -> {
                    ReadyReaderBody(
                        ready = content,
                        textSize = state.textSize,
                        callbacks = callbacks,
                    )
                }
            }
            Spacer(Modifier.height(spacing.s4))
        }

        state.storyBar?.let { storyBar ->
            ReaderStoryBar(
                storyBar = storyBar,
                onPrevious = callbacks.onPreviousStoryStep,
                onNext = callbacks.onNextStoryStep,
                onReturnToStory = callbacks.onReturnToStory,
                onExit = callbacks.onExitStory,
            )
        }
    }
}

@Composable
private fun ReaderStoryBar(
    storyBar: ReaderStoryBarState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReturnToStory: () -> Unit,
    onExit: (Boolean) -> Unit,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.surfaceCard,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.s5, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = storyBar.storyTitle,
                        style = typography.label,
                        color = colors.textAccent,
                    )
                    Text(
                        text = stringResource(
                            R.string.reader_story_step_counter,
                            (storyBar.stepIndex + 1).toArabicIndicDigits(),
                            storyBar.totalSteps.toArabicIndicDigits(),
                        ),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }
                SeerahTextButton(
                    label = stringResource(R.string.reader_story_exit),
                    onClick = { onExit(false) },
                )
            }
            if (storyBar.isPaused) {
                SeerahPrimaryButton(
                    label = stringResource(R.string.reader_story_return),
                    onClick = onReturnToStory,
                    modifier = Modifier.fillMaxWidth(),
                    icon = SeerahIcons.Story,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.s2),
                ) {
                    SeerahSecondaryButton(
                        label = stringResource(R.string.reader_story_previous),
                        onClick = onPrevious,
                        enabled = storyBar.canGoBack,
                        modifier = Modifier.weight(1f),
                    )
                    if (storyBar.canGoNext) {
                        SeerahPrimaryButton(
                            label = stringResource(R.string.reader_story_next),
                            onClick = onNext,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        SeerahPrimaryButton(
                            label = stringResource(R.string.reader_story_end_exit),
                            onClick = { onExit(true) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadyReaderBody(
    ready: EventReaderContentState.Ready,
    textSize: ReaderTextSize,
    callbacks: EventReaderCallbacks,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val event = ready.detail.event
    val situation = ready.activeSituation

    Column(verticalArrangement = Arrangement.spacedBy(spacing.s3)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.s1)) {
            Text(
                text = situation?.title ?: event.title,
                style = typography.headline,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            val dateText = formatHistoricalDate(context, event.date)
            val subline = if (situation != null) "${event.title} · $dateText" else dateText
            Text(
                text = subline,
                style = typography.supporting,
                color = colors.textSecondary,
            )
        }

        if (ready.isOffMap) {
            OffMapCard(noteText = formatCertaintyNote(context, CertaintyNote.OffMapLocation))
        }

        val nonOffMapNotes = ready.certaintyNotes.filterNot { it is CertaintyNote.OffMapLocation }
        if (nonOffMapNotes.isNotEmpty()) {
            CertaintyNotesList(notes = nonOffMapNotes, highlightFirstAsBanner = false)
        }

        ready.textBlocks.forEach { block ->
            val text = block.displayText
            val work = text.source?.let { ready.detail.sources[it.sourceWorkId] }
            if (text.isPrimaryNarration()) {
                PrimaryTextBlock(
                    text = text,
                    work = work,
                    sources = ready.detail.sources,
                    textSize = textSize,
                    isExcerptExpanded = block.isExcerptExpanded,
                    hasFullVersion = block.hasFullVersion,
                    isExplanationExpanded = block.isExplanationExpanded,
                    onToggleFullNarration = {
                        val baseId = if (block.isExcerptExpanded) {
                            ready.detail.texts.firstOrNull { it.excerptOfTextId == text.id }?.id ?: text.id
                        } else {
                            text.id
                        }
                        callbacks.onToggleFullNarration(baseId)
                    },
                    onToggleExplanation = { callbacks.onToggleExplanation(text.id) },
                    onOpenSource = { callbacks.onOpenSource(text.id) },
                )
            } else {
                EditorialTextBlock(text = text, textSize = textSize)
            }
        }

        val outcome = event.outcome
        if (situation == null && !outcome.isNullOrBlank()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(SeerahTheme.radius.md),
                color = colors.surfaceSunken,
                border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
            ) {
                Column(
                    modifier = Modifier.padding(spacing.s4),
                    verticalArrangement = Arrangement.spacedBy(spacing.s1),
                ) {
                    Text(
                        text = stringResource(R.string.reader_outcome_heading),
                        style = typography.label,
                        color = colors.textSecondary,
                    )
                    Text(
                        text = outcome,
                        style = typography.body.scaled(textSize.scaleFactor),
                        color = colors.textPrimary,
                    )
                }
            }
        }

        if (situation == null && event.situations.isNotEmpty()) {
            Text(
                text = stringResource(R.string.reader_situations_section),
                style = typography.subtitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            event.situations.forEach { sit ->
                SituationPreviewCard(
                    event = event,
                    situation = sit,
                    onRead = { callbacks.onOpenSituation(event.id, sit.id) },
                )
            }
        }

        if (ready.detail.relatedEvents.isNotEmpty()) {
            Text(
                text = stringResource(R.string.reader_related_events_section),
                style = typography.subtitle,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
            ready.detail.relatedEvents.forEach { (relation, related) ->
                RelatedEventRow(
                    relation = relation,
                    relatedEvent = related,
                    onClick = { callbacks.onOpenEvent(related.id) },
                )
            }
        }
    }
}

@Composable
private fun PrimaryTextBlock(
    text: ContentText,
    work: SourceWork?,
    sources: Map<String, SourceWork>,
    textSize: ReaderTextSize,
    isExcerptExpanded: Boolean,
    hasFullVersion: Boolean,
    isExplanationExpanded: Boolean,
    onToggleFullNarration: () -> Unit,
    onToggleExplanation: () -> Unit,
    onOpenSource: () -> Unit,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val isExcerpt = text.excerptOfTextId != null || isExcerptExpanded
    val baseBodyStyle = if (text.kind == TextKind.QURAN) typography.quranVerse else typography.narration

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = colors.surfaceCard,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(text.kind.kindLabelRes()),
                    style = typography.label,
                    color = colors.textAccent,
                )
                if (text.excerptOfTextId != null) {
                    SeerahExcerptBadge(label = stringResource(R.string.reader_excerpt_badge))
                }
            }

            Text(
                text = text.body,
                style = baseBodyStyle.scaled(textSize.scaleFactor),
                color = colors.textPrimary,
            )

            if (hasFullVersion || isExcerpt) {
                if (hasFullVersion) {
                    SeerahFullNarrationLink(
                        label = stringResource(
                            if (isExcerptExpanded) {
                                R.string.reader_collapse_full_narration
                            } else {
                                R.string.reader_read_full_narration
                            },
                        ),
                        onClick = onToggleFullNarration,
                    )
                }
            }

            val explanation = text.explanation
            if (!explanation.isNullOrBlank()) {
                val expansionDesc = stringResource(
                    if (isExplanationExpanded) {
                        R.string.reader_explanation_expanded
                    } else {
                        R.string.reader_explanation_collapsed
                    },
                )
                SeerahExpandableSection(
                    title = stringResource(R.string.reader_explanation_heading),
                    expanded = isExplanationExpanded,
                    expansionDescription = expansionDesc,
                    onExpandedChange = { onToggleExplanation() },
                ) {
                    Text(
                        text = explanation,
                        style = typography.body.scaled(textSize.scaleFactor),
                        color = colors.textPrimary,
                    )
                    text.explanationSource?.let { expSrc ->
                        val expWork = sources[expSrc.sourceWorkId]
                        val formatted = formatSourceCitation(context, expSrc, expWork, includeEdition = true)
                        Text(
                            text = stringResource(R.string.reader_explanation_source_prefix, formatted),
                            style = typography.supporting,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            text.source?.let { citation ->
                val workTitle = work?.work ?: citation.sourceWorkId
                val reference = buildString {
                    work?.edition?.let {
                        append(it)
                        append(" · ")
                    }
                    append(citation.locator.toArabicIndicDigits())
                }
                val sourceLabel = stringResource(
                    if (text.kind == TextKind.QURAN) {
                        R.string.reader_source_verse_title
                    } else {
                        R.string.reader_source_narration_title
                    },
                )
                SeerahReaderSource(
                    label = sourceLabel,
                    source = workTitle,
                    reference = reference,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onOpenSource),
                )
            }
        }
    }
}

@Composable
private fun EditorialTextBlock(text: ContentText, textSize: ReaderTextSize) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.md),
        color = colors.surfaceSunken,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            Text(
                text = stringResource(R.string.reader_kind_editorial),
                style = SeerahTheme.typography.supporting,
                color = colors.textSecondary,
            )
            Text(
                text = text.body,
                style = SeerahTheme.typography.body.scaled(textSize.scaleFactor),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun OffMapCard(noteText: String) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = colors.surfaceSunken,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            SeerahUncertainPlaceBadge(label = stringResource(R.string.reader_offmap_badge))
            Text(
                text = stringResource(R.string.reader_offmap_title),
                style = SeerahTheme.typography.label,
                color = colors.textPrimary,
            )
            Text(
                text = noteText,
                style = SeerahTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun SituationPreviewCard(event: SeerahEvent, situation: Situation, onRead: () -> Unit) {
    val context = LocalContext.current
    val uncertainLabel = when (val place = situation.place) {
        PlaceReference.Unknown -> stringResource(R.string.reader_offmap_badge)
        is PlaceReference.Known -> if (place.accuracy == KnownAccuracy.GENERAL) place.placeId else null
        null -> null
    }
    SeerahSituationCard(
        title = situation.title,
        metadata = formatHistoricalDate(context, event.date),
        body = event.leadIn ?: event.title,
        readLabel = stringResource(R.string.reader_situation_read),
        onRead = onRead,
        uncertainPlaceLabel = uncertainLabel,
    )
}

@Composable
private fun RelatedEventRow(relation: RelationTypeHolder, relatedEvent: SeerahEvent, onClick: () -> Unit) {
    val context = LocalContext.current
    val prefix = stringResource(
        when (relation.type) {
            RelationType.CAUSE_OF -> R.string.reader_relation_cause_of
            RelationType.RESULT_OF -> R.string.reader_relation_result_of
            RelationType.CONTINUES -> R.string.reader_relation_continues
        },
    )
    val icon = when (relatedEvent.kind) {
        EventKind.EXPEDITION -> SeerahIcons.Battle
        EventKind.MIGRATION -> SeerahIcons.Route
        EventKind.FOUNDING -> SeerahIcons.Landmark
        else -> SeerahIcons.Book
    }
    SeerahListRow(
        title = relatedEvent.title,
        subtitle = "$prefix · ${formatHistoricalDate(context, relatedEvent.date)}",
        leadingIcon = icon,
        onClick = onClick,
    )
}

private typealias RelationTypeHolder = EventRelation

@Composable
private fun ReaderStateMessageCard(title: String, body: String, actionLabel: String, onAction: () -> Unit) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = colors.surfaceCard,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s5),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            Text(text = title, style = SeerahTheme.typography.headline, color = colors.textPrimary)
            Text(text = body, style = SeerahTheme.typography.body, color = colors.textSecondary)
            SeerahPrimaryButton(label = actionLabel, onClick = onAction)
        }
    }
}

private fun TextStyle.scaled(factor: Float): TextStyle = copy(
    fontSize = fontSize * factor,
    lineHeight = lineHeight * factor,
    letterSpacing = 0.sp,
)

private fun TextKind.kindLabelRes(): Int = when (this) {
    TextKind.QURAN -> R.string.reader_kind_quran
    TextKind.HADITH -> R.string.reader_kind_hadith
    TextKind.ATHAR -> R.string.reader_kind_athar
    TextKind.SEERAH_NARRATION -> R.string.reader_kind_narration
    TextKind.EDITORIAL -> R.string.reader_kind_editorial
}
