package app.seerah.index

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.seerah.designsystem.SeerahEventCompactCard
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahLayerHiddenBanner
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahProgressBar
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToolbarButton
import app.seerah.model.EventKind
import app.seerah.ui.formatHistoricalDate
import app.seerah.ui.toArabicIndicDigits
import app.seerah.userdata.EventReadingStatus

private val TAB_MIN_HEIGHT = 48.dp

/** Callbacks wired to [IndexScreen]. */
@Immutable
data class IndexCallbacks(
    val onBack: () -> Unit,
    val onSelectTab: (IndexTab) -> Unit,
    val onOpenEvent: (String) -> Unit,
    val onOpenPlace: (String) -> Unit,
    val onResumeStory: () -> Unit,
    val onToggleSkipPhase: (String) -> Unit,
    val onRetryProgress: () -> Unit,
    val onDismissProgressNotice: () -> Unit,
    val onOpenSettings: (() -> Unit)? = null,
)

/**
 * Stateless Phases, Events, and Places index screen with resume card and D3 progress marks
 * (Penpot `Index / Phases`).
 */
@Composable
fun IndexScreen(
    state: IndexUiState,
    callbacks: IndexCallbacks,
    modifier: Modifier = Modifier,
    extraHeaderContent: (@Composable () -> Unit)? = null,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.index_title),
            backDescription = stringResource(R.string.index_back),
            onBack = callbacks.onBack,
            actions = {
                callbacks.onOpenSettings?.let { openSettings ->
                    SeerahToolbarButton(
                        icon = SeerahIcons.Settings,
                        contentDescription = stringResource(R.string.index_settings_cd),
                        onClick = openSettings,
                    )
                }
            },
        )

        IndexTabSwitcher(
            selectedTab = state.selectedTab,
            onSelectTab = callbacks.onSelectTab,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.s6, vertical = spacing.s2),
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            if (extraHeaderContent != null) {
                extraHeaderContent()
            }

            if (state.progressNotice != null) {
                val isIo = state.progressNotice is ReadingProgressNotice.IoFailure
                SeerahLayerHiddenBanner(
                    message = stringResource(R.string.index_progress_load_failed),
                    actionLabel = stringResource(
                        if (isIo) R.string.index_progress_retry else R.string.index_progress_dismiss,
                    ),
                    onAction = if (isIo) callbacks.onRetryProgress else callbacks.onDismissProgressNotice,
                )
            }

            if (state.hasEmptyBounds) {
                SeerahInfoBanner(message = stringResource(R.string.index_empty_bounds_note))
            }

            when (state.selectedTab) {
                IndexTab.PHASES -> PhasesTabContent(
                    state = state,
                    onOpenEvent = callbacks.onOpenEvent,
                    onOpenPlace = callbacks.onOpenPlace,
                    onResumeStory = callbacks.onResumeStory,
                    onToggleSkipPhase = callbacks.onToggleSkipPhase,
                    emptyText = stringResource(R.string.index_empty),
                    emptyTextColor = colors.textSecondary,
                    emptyStyle = typography.body,
                )

                IndexTab.PLACES -> PlacesTabContent(
                    places = state.places,
                    onOpenPlace = callbacks.onOpenPlace,
                    emptyText = stringResource(R.string.index_empty),
                    emptyTextColor = colors.textSecondary,
                    emptyStyle = typography.body,
                )
            }
            Spacer(Modifier.height(spacing.s4))
        }
    }
}

@Composable
private fun IndexTabSwitcher(selectedTab: IndexTab, onSelectTab: (IndexTab) -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerahTheme.colors
    val shape = RoundedCornerShape(SeerahTheme.radius.md)
    Row(
        modifier = modifier
            .background(colors.surfaceSunken, shape)
            .border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
            .selectableGroup()
            .padding(SeerahTheme.spacing.s1),
        horizontalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s1),
    ) {
        TabPill(
            label = stringResource(R.string.index_tab_phases),
            selected = selectedTab == IndexTab.PHASES,
            onClick = { onSelectTab(IndexTab.PHASES) },
            modifier = Modifier.weight(1f),
        )
        TabPill(
            label = stringResource(R.string.index_tab_places),
            selected = selectedTab == IndexTab.PLACES,
            onClick = { onSelectTab(IndexTab.PLACES) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TabPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerahTheme.colors
    val shape = RoundedCornerShape(SeerahTheme.radius.sm)
    Box(
        modifier = modifier
            .sizeIn(minHeight = TAB_MIN_HEIGHT)
            .background(if (selected) colors.surfaceCard else colors.surfaceSunken, shape)
            .then(
                if (selected) {
                    Modifier.border(SeerahTheme.borderWidths.hairline, colors.borderSubtle, shape)
                } else {
                    Modifier
                },
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = SeerahTheme.spacing.s3, vertical = SeerahTheme.spacing.s2),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = SeerahTheme.typography.label,
            color = if (selected) colors.textPrimary else colors.textSecondary,
        )
    }
}

@Composable
private fun PhasesTabContent(
    state: IndexUiState,
    onOpenEvent: (String) -> Unit,
    onOpenPlace: (String) -> Unit,
    onResumeStory: () -> Unit,
    onToggleSkipPhase: (String) -> Unit,
    emptyText: String,
    emptyTextColor: androidx.compose.ui.graphics.Color,
    emptyStyle: androidx.compose.ui.text.TextStyle,
) {
    val context = LocalContext.current
    val spacing = SeerahTheme.spacing
    val resume = state.resumeItem
    if (resume != null) {
        ResumeCard(
            item = resume,
            onClick = {
                when (resume) {
                    is IndexResumeItem.StoryBookmark -> onResumeStory()
                    is IndexResumeItem.SavedEvent -> onOpenEvent(resume.event.id)
                    is IndexResumeItem.SavedPlace -> onOpenPlace(resume.placeId)
                }
            },
        )
    }

    if (state.phases.isEmpty()) {
        Text(text = emptyText, style = emptyStyle, color = emptyTextColor)
        return
    }

    state.phases.forEach { phase ->
        PhaseBlock(
            phase = phase,
            onToggleSkip = { onToggleSkipPhase(phase.phaseId) },
            formatDate = { event -> formatHistoricalDate(context, event.date) },
            onOpenEvent = onOpenEvent,
        )
        Spacer(Modifier.height(spacing.s1))
    }
}

@Composable
private fun ResumeCard(item: IndexResumeItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val subtitle = when (item) {
        is IndexResumeItem.StoryBookmark -> item.chapterTitle ?: stringResource(R.string.index_resume_story_subtitle)
        is IndexResumeItem.SavedEvent -> formatHistoricalDate(context, item.event.date)
        is IndexResumeItem.SavedPlace -> stringResource(R.string.index_resume_place_subtitle)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = colors.surfaceSelected,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.accentMark),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s2),
        ) {
            Text(
                text = stringResource(R.string.index_resume_eyebrow),
                style = SeerahTheme.typography.supporting,
                color = colors.textAccent,
            )
            Text(
                text = item.title,
                style = SeerahTheme.typography.subtitle,
                color = colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = SeerahTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            SeerahPrimaryButton(
                label = stringResource(R.string.index_resume_action),
                onClick = onClick,
                icon = SeerahIcons.Next,
            )
        }
    }
}

@Composable
private fun PhaseBlock(
    phase: IndexPhaseSection,
    onToggleSkip: () -> Unit,
    formatDate: (app.seerah.model.SeerahEvent) -> String,
    onOpenEvent: (String) -> Unit,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val percentText = stringResource(
        R.string.index_progress_percent,
        phase.progress.percentage.toArabicIndicDigits(),
    )
    val countText = stringResource(
        R.string.index_progress_count,
        phase.progress.completedEvents.toArabicIndicDigits(),
        phase.progress.totalEvents.toArabicIndicDigits(),
    )
    val statusBadge = when {
        phase.progress.isSkipped -> stringResource(R.string.index_progress_skipped)

        phase.progress.totalEvents > 0 && phase.progress.completedEvents == phase.progress.totalEvents ->
            stringResource(R.string.index_progress_complete)

        else -> null
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.s2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = phase.title,
                style = typography.subtitle,
                color = colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Text(
                text = statusBadge ?: "$percentText · $countText",
                style = typography.supporting,
                color = if (statusBadge != null) colors.textAccent else colors.textSecondary,
            )
        }

        SeerahProgressBar(
            progress = phase.progress.fraction,
            contentDescription = stringResource(
                R.string.index_progress_cd,
                phase.title,
                phase.progress.percentage.toArabicIndicDigits(),
            ),
        )

        if (phase.skippable) {
            SeerahTextButton(
                label = stringResource(
                    if (phase.progress.isSkipped) R.string.index_unskip_phase else R.string.index_skip_phase,
                ),
                onClick = onToggleSkip,
            )
        }

        phase.events.forEach { item ->
            val dateText = formatDate(item.event)
            val statusPart = when (item.status) {
                EventReadingStatus.COMPLETE -> stringResource(R.string.index_progress_complete)
                EventReadingStatus.IN_PROGRESS -> stringResource(R.string.index_progress_in_progress)
                EventReadingStatus.NOT_STARTED -> null
            }
            val locationPart = when {
                item.isOffMap -> stringResource(R.string.index_location_offmap)
                item.isLocationUnknown -> stringResource(R.string.index_location_unknown)
                else -> null
            }
            val meta = listOfNotNull(dateText, statusPart, locationPart).joinToString(" · ")
            SeerahEventCompactCard(
                title = item.event.title,
                metadata = meta,
                icon = indexEventIcon(item.event.kind),
                onClick = { onOpenEvent(item.event.id) },
            )
        }
    }
}

@Composable
private fun PlacesTabContent(
    places: List<IndexPlaceItem>,
    onOpenPlace: (String) -> Unit,
    emptyText: String,
    emptyTextColor: androidx.compose.ui.graphics.Color,
    emptyStyle: androidx.compose.ui.text.TextStyle,
) {
    if (places.isEmpty()) {
        Text(text = emptyText, style = emptyStyle, color = emptyTextColor)
        return
    }
    places.forEach { place ->
        val countLabel = if (place.relatedEventCount > 0) {
            stringResource(R.string.index_place_related_count, place.relatedEventCount.toArabicIndicDigits())
        } else {
            stringResource(R.string.index_place_no_events)
        }
        val locationLabel = when {
            place.isOffMap -> stringResource(R.string.index_location_offmap)
            place.isUnknownLocation -> stringResource(R.string.index_location_unknown)
            else -> null
        }
        val subtitle = listOfNotNull(countLabel, locationLabel).joinToString(" · ")
        SeerahListRow(
            title = place.activeName,
            subtitle = subtitle,
            leadingIcon = if (place.isOffMap || place.isUnknownLocation) {
                SeerahIcons.MapPinUncertain
            } else {
                SeerahIcons.Place
            },
            onClick = { onOpenPlace(place.placeId) },
        )
    }
}

private fun indexEventIcon(kind: EventKind): SeerahIcons = when (kind) {
    EventKind.EXPEDITION -> SeerahIcons.Battle
    EventKind.MIGRATION -> SeerahIcons.Route
    EventKind.FOUNDING -> SeerahIcons.Landmark
    else -> SeerahIcons.Book
}
