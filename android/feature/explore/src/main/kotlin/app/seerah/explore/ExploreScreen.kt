package app.seerah.explore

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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.seerah.designsystem.SeerahEventCompactCard
import app.seerah.designsystem.SeerahIconButton
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahIndexWithStoryProgressButton
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahLayerHiddenBanner
import app.seerah.designsystem.SeerahSituationCard
import app.seerah.designsystem.SeerahStoryProgressButton
import app.seerah.designsystem.SeerahTextButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToolbarButton
import app.seerah.map.MapViewportPadding
import app.seerah.model.KnownAccuracy
import app.seerah.model.PlaceLocation
import app.seerah.model.PlaceReference
import app.seerah.model.SeerahEvent
import app.seerah.model.TimelinePoint
import app.seerah.session.FollowAlongSession
import app.seerah.session.UserDataNotice
import app.seerah.ui.formatHijriYearLabel
import app.seerah.ui.formatHistoricalDate
import app.seerah.ui.toArabicIndicDigits

private val TABLET_BAR_WIDTH = 430.dp
private val TABLET_HEADER_HEIGHT = 60.dp
private val SITUATION_CARD_WIDTH = 300.dp
private val SCALE_LINE_HEIGHT = 6.dp
private const val TOP_PADDING_DP = 120
private const val BOTTOM_PADDING_DP = 170
private const val WIDE_START_PADDING_DP = 470
private const val METERS_PER_KM = 1_000

/** Event callbacks passed to stateless [ExploreScreen]. */
@Immutable
data class ExploreCallbacks(
    val onOpenIndex: () -> Unit,
    val onOpenStory: () -> Unit,
    val onOpenEvent: (String) -> Unit,
    val onOpenYearPage: (TimelinePoint) -> Unit,
    val onOpenReaderSituation: (String, String?) -> Unit,
    val onPickTime: (TimelinePoint, Boolean) -> Unit,
    val onJumpPrevEventYear: () -> Unit,
    val onJumpNextEventYear: () -> Unit,
    val onResetNorth: () -> Unit,
    val onFocusEventArea: (String) -> Unit,
    val onSetEventsLayerVisible: (Boolean) -> Unit,
    val onSetPlacesLayerVisible: (Boolean) -> Unit,
    val onSetShowIntroductions: (Boolean) -> Unit,
    val onOpenMapOptions: (Boolean) -> Unit,
    val onOpenYearSummary: (Boolean) -> Unit,
    val onOpenYearPicker: (Boolean) -> Unit,
    val onExploreSituations: (String?) -> Unit,
    val onOpenVerseDialog: (String?) -> Unit,
    val onConfirmReplaceStory: () -> Unit,
    val onDismissReplaceStory: () -> Unit,
    val onNextStoryStep: () -> Unit = {},
    val onPreviousStoryStep: () -> Unit = {},
    val onPauseStoryByExploring: () -> Unit = {},
    val onReturnToStory: () -> Unit = {},
    val onExitStory: (Boolean) -> Unit = {},
    val onResumeStoryOnLaunch: () -> Unit = {},
    val onDismissResumeOffer: () -> Unit = {},
    val onDismissContentUpdatedNotice: () -> Unit,
    val onRetryUserData: () -> Unit,
    val onContinueWithoutSavedSession: () -> Unit,
    val onViewportPaddingChange: (MapViewportPadding) -> Unit,
    val onOpenSettings: (() -> Unit)? = null,
    val onOpenUpdates: (() -> Unit)? = null,
)

/**
 * Stateless persistent explore shell rendering the map behind bars, notices, banners,
 * contextual situation cards, bottom timeline, and modal options/year overlays.
 */
@Composable
fun ExploreScreen(
    state: ExploreUiState,
    isWideWindow: Boolean,
    callbacks: ExploreCallbacks,
    mapSlot: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    var resumeOfferDismissed by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.followAlong) {
        if (state.followAlong !is FollowAlongSession.Suspended) {
            resumeOfferDismissed = false
        }
    }

    LaunchedEffect(isWideWindow, state.openedItem, density) {
        val leftPad = if (isWideWindow && state.openedItem != null) (WIDE_START_PADDING_DP * density).toInt() else 0
        val topPad = (TOP_PADDING_DP * density).toInt()
        val bottomPad = (BOTTOM_PADDING_DP * density).toInt()
        callbacks.onViewportPaddingChange(
            MapViewportPadding(leftPx = leftPad, topPx = topPad, rightPx = 0, bottomPx = bottomPad),
        )
    }

    val storyProgress = when (val fa = state.followAlong) {
        FollowAlongSession.Inactive -> null

        is FollowAlongSession.Active -> {
            val total = fa.story.chapters.sumOf { ch -> ch.scenes.sumOf { sc -> sc.steps.size } }.coerceAtLeast(1)
            (fa.state.bookmark.fallbackStepIndex + 1).toFloat() / total.toFloat()
        }

        is FollowAlongSession.Suspended -> {
            val total = fa.story.chapters.sumOf { ch -> ch.scenes.sumOf { sc -> sc.steps.size } }.coerceAtLeast(1)
            (fa.state.bookmark.fallbackStepIndex + 1).toFloat() / total.toFloat()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBase),
    ) {
        mapSlot()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                if (isWideWindow) {
                    TabletExploreHeader(
                        storyProgress = storyProgress,
                        onOpenIndex = callbacks.onOpenIndex,
                        onOpenStory = callbacks.onOpenStory,
                        onOpenMapOptions = { callbacks.onOpenMapOptions(true) },
                    )
                } else {
                    MobileExploreHeader(
                        storyProgress = storyProgress,
                        onOpenIndex = callbacks.onOpenIndex,
                        onOpenStory = callbacks.onOpenStory,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.s5),
                    verticalArrangement = Arrangement.spacedBy(spacing.s2),
                ) {
                    if (state.isMapUnavailable) {
                        val openUpdates = callbacks.onOpenUpdates
                        if (openUpdates != null) {
                            SeerahLayerHiddenBanner(
                                message = stringResource(R.string.explore_map_unavailable_banner),
                                actionLabel = stringResource(R.string.explore_open_updates_action),
                                onAction = openUpdates,
                            )
                        } else {
                            SeerahInfoBanner(message = stringResource(R.string.explore_map_unavailable_banner))
                        }
                    }
                    if (state.userDataNotice != null) {
                        SeerahLayerHiddenBanner(
                            message = stringResource(R.string.explore_userdata_load_failed),
                            actionLabel = if (state.userDataNotice == UserDataNotice.IoFailure) {
                                stringResource(R.string.explore_retry)
                            } else {
                                stringResource(R.string.explore_dismiss)
                            },
                            onAction = if (state.userDataNotice == UserDataNotice.IoFailure) {
                                callbacks.onRetryUserData
                            } else {
                                callbacks.onContinueWithoutSavedSession
                            },
                        )
                    }
                    if (state.contentUpdatedNotice) {
                        SeerahLayerHiddenBanner(
                            message = stringResource(R.string.explore_content_updated),
                            actionLabel = stringResource(R.string.explore_dismiss),
                            onAction = callbacks.onDismissContentUpdatedNotice,
                        )
                    }
                    if (!state.showEventsLayer) {
                        SeerahLayerHiddenBanner(
                            message = stringResource(R.string.explore_events_hidden_banner),
                            actionLabel = stringResource(R.string.explore_show_events_action),
                            onAction = { callbacks.onSetEventsLayerVisible(true) },
                        )
                    }
                    val suspendedSession = state.followAlong as? FollowAlongSession.Suspended
                    if (suspendedSession != null && !suspendedSession.offerResume && state.openedItem == null) {
                        StoryPausedBanner(
                            storyTitle = suspendedSession.story.title,
                            onReturnToStory = callbacks.onReturnToStory,
                            onExitStory = { callbacks.onExitStory(false) },
                        )
                    }
                    if (state.hasEmptyBounds) {
                        SeerahInfoBanner(message = stringResource(R.string.explore_empty_bounds_notice))
                    } else if (state.isCurrentYearEmpty && state.exploreTime != null && state.openedItem == null) {
                        SeerahInfoBanner(
                            message = stringResource(
                                R.string.explore_empty_year_banner,
                                formatHijriYearLabel(context, state.exploreTime),
                            ),
                        )
                    }

                    val situationsEvent = state.exploringSituationsEventId?.let { id ->
                        state.corpus?.events?.firstOrNull { it.id == id }
                    }
                    if (situationsEvent != null) {
                        SituationsOverlayBar(
                            event = situationsEvent,
                            showIntroductions = state.showIntroductions,
                            onShowIntroductions = callbacks.onSetShowIntroductions,
                            onFocusEventArea = { callbacks.onFocusEventArea(situationsEvent.id) },
                            onClose = { callbacks.onExploreSituations(null) },
                        )
                    }

                    if (!isWideWindow) {
                        SeerahIconButton(
                            icon = SeerahIcons.Layers,
                            contentDescription = stringResource(R.string.explore_map_options_cd),
                            onClick = { callbacks.onOpenMapOptions(true) },
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.s5, vertical = spacing.s3),
                verticalArrangement = Arrangement.spacedBy(spacing.s2),
            ) {
                val situationsEvent = state.exploringSituationsEventId?.let { id ->
                    state.corpus?.events?.firstOrNull { it.id == id }
                }
                if (situationsEvent != null && state.corpus != null) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.s3),
                    ) {
                        items(situationsEvent.situations, key = { it.id }) { situation ->
                            val placeRef = situation.place
                            val placeName = (placeRef as? PlaceReference.Known)?.let { k ->
                                state.corpus.places.firstOrNull { it.id == k.placeId }?.states?.lastOrNull()?.name
                            }.orEmpty()
                            val badge = when {
                                placeRef is PlaceReference.Unknown ->
                                    stringResource(R.string.event_sheet_place_unknown_badge)

                                placeRef is PlaceReference.Known && placeRef.accuracy == KnownAccuracy.GENERAL ->
                                    stringResource(R.string.event_sheet_general_place_badge, placeName)

                                else -> null
                            }
                            SeerahSituationCard(
                                title = situation.title,
                                metadata = situationsEvent.title,
                                body = when {
                                    placeRef is PlaceReference.Unknown ->
                                        stringResource(R.string.event_sheet_unknown_place_body)

                                    placeRef is PlaceReference.Known && placeRef.accuracy == KnownAccuracy.GENERAL ->
                                        stringResource(R.string.event_sheet_general_place_body)

                                    else -> formatHistoricalDate(context, situationsEvent.date)
                                },
                                readLabel = stringResource(R.string.event_sheet_read_situation),
                                onRead = { callbacks.onOpenReaderSituation(situationsEvent.id, situation.id) },
                                modifier = Modifier.width(SITUATION_CARD_WIDTH),
                                uncertainPlaceLabel = badge,
                            )
                        }
                    }
                    SeerahInfoBanner(message = stringResource(R.string.event_sheet_situations_note))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val scaleMeters = state.scaleMeters
                    if (scaleMeters != null && state.scaleWidthPx > 0) {
                        ScaleBarIndicator(
                            meters = scaleMeters,
                            widthPx = state.scaleWidthPx,
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (!isWideWindow || state.openedItem == null) {
                        SeerahIconButton(
                            icon = SeerahIcons.Compass,
                            contentDescription = stringResource(R.string.explore_reset_north_cd),
                            onClick = callbacks.onResetNorth,
                        )
                    }
                }

                val activeStory = state.followAlong as? FollowAlongSession.Active
                val featuredEvent = if (activeStory == null && state.openedItem == null && situationsEvent == null &&
                    !state.isCurrentYearEmpty
                ) {
                    state.yearSummaryData?.events?.firstOrNull()
                } else {
                    null
                }
                if (featuredEvent != null && (!isWideWindow || state.openedItem == null)) {
                    SeerahEventCompactCard(
                        title = featuredEvent.title,
                        metadata = formatHistoricalDate(context, featuredEvent.date),
                        icon = eventIcon(featuredEvent.kind),
                        onClick = { callbacks.onOpenEvent(featuredEvent.id) },
                        modifier = if (isWideWindow) {
                            Modifier.widthIn(
                                max = TABLET_BAR_WIDTH,
                            )
                        } else {
                            Modifier.fillMaxWidth()
                        },
                    )
                }

                if (activeStory != null && state.openedItem == null) {
                    val storyPanelModifier = if (isWideWindow) {
                        Modifier.widthIn(max = TABLET_BAR_WIDTH)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    StoryStepPanel(
                        active = activeStory,
                        sceneTitle = state.activeStorySceneTitle,
                        chapterTitle = state.activeStoryChapterTitle,
                        texts = state.activeStoryTexts,
                        corpus = state.corpus,
                        certaintyNotes = state.certaintyNotes,
                        onPrevious = callbacks.onPreviousStoryStep,
                        onNext = callbacks.onNextStoryStep,
                        onPauseByExploring = callbacks.onPauseStoryByExploring,
                        onOpenReader = { eventId -> callbacks.onOpenReaderSituation(eventId, null) },
                        onExit = callbacks.onExitStory,
                        modifier = storyPanelModifier,
                    )
                } else if (state.timelineBuckets.isNotEmpty() && (isWideWindow || state.openedItem == null)) {
                    val timeBarWidthModifier = if (isWideWindow) {
                        Modifier.widthIn(max = if (state.openedItem != null) 704.dp else 820.dp)
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    ExploreTimeBar(
                        buckets = state.timelineBuckets,
                        exploreTime = state.exploreTime,
                        canJumpPrev = state.canJumpPreviousEventYear,
                        canJumpNext = state.canJumpNextEventYear,
                        onPickTime = callbacks.onPickTime,
                        onJumpPrevEventYear = callbacks.onJumpPrevEventYear,
                        onJumpNextEventYear = callbacks.onJumpNextEventYear,
                        onOpenYearPicker = { callbacks.onOpenYearPicker(true) },
                        onOpenYearSummary = { callbacks.onOpenYearSummary(true) },
                        modifier = timeBarWidthModifier,
                    )
                }
            }
        }

        if (state.isMapOptionsOpen) {
            MapOptionsSheet(
                state = state,
                onSetEventsVisible = callbacks.onSetEventsLayerVisible,
                onSetPlacesVisible = callbacks.onSetPlacesLayerVisible,
                onSetShowIntroductions = callbacks.onSetShowIntroductions,
                onDismiss = { callbacks.onOpenMapOptions(false) },
                modifier = Modifier.align(Alignment.BottomCenter),
                onOpenSettings = callbacks.onOpenSettings,
            )
        }

        val summary = state.yearSummaryData
        if (state.isYearSummaryOpen && summary != null) {
            YearSummarySheet(
                summary = summary,
                canPrev = state.canJumpPreviousEventYear,
                canNext = state.canJumpNextEventYear,
                onPrevEventYear = callbacks.onJumpPrevEventYear,
                onNextEventYear = callbacks.onJumpNextEventYear,
                onOpenEvent = callbacks.onOpenEvent,
                onOpenFullYearPage = { callbacks.onOpenYearPage(summary.yearPoint) },
                onDismiss = { callbacks.onOpenYearSummary(false) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        if (state.isYearPickerOpen) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
                color = colors.surfacePage,
            ) {
                YearPickerContent(
                    buckets = state.timelineBuckets,
                    corpus = state.corpus,
                    selectedTime = state.exploreTime,
                    onBack = { callbacks.onOpenYearPicker(false) },
                    onSelectYear = { pt ->
                        callbacks.onPickTime(pt, false)
                        callbacks.onOpenYearPicker(false)
                    },
                )
            }
        }

        val verseId = state.verseDialogTextId
        val verseText = if (verseId != null) {
            state.openedEventDetail?.texts?.firstOrNull { it.id == verseId }
        } else {
            null
        }
        if (verseText != null) {
            val work = verseText.source?.let { src -> state.corpus?.sources?.get(src.sourceWorkId) }
            VerseAndPlaceDialog(
                text = verseText,
                sourceWork = work,
                onDismiss = { callbacks.onOpenVerseDialog(null) },
            )
        }

        val replacePrompt = state.pendingStoryReplace
        if (replacePrompt != null) {
            StoryReplaceDialog(
                prompt = replacePrompt,
                onConfirm = callbacks.onConfirmReplaceStory,
                onDismiss = callbacks.onDismissReplaceStory,
            )
        }

        val resumeSession = state.followAlong as? FollowAlongSession.Suspended
        if (resumeSession != null && resumeSession.offerResume && !resumeOfferDismissed && state.openedItem == null) {
            ResumeStorySheet(
                suspended = resumeSession,
                onResume = callbacks.onResumeStoryOnLaunch,
                onDismiss = {
                    resumeOfferDismissed = true
                    callbacks.onDismissResumeOffer()
                },
                modifier = if (isWideWindow) {
                    Modifier.align(Alignment.BottomStart).widthIn(max = TABLET_BAR_WIDTH)
                } else {
                    Modifier.align(Alignment.BottomCenter)
                },
            )
        }
    }
}

@Composable
private fun MobileExploreHeader(storyProgress: Float?, onOpenIndex: () -> Unit, onOpenStory: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SeerahTheme.colors.surfaceCard,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SeerahTheme.spacing.s3, vertical = SeerahTheme.spacing.s2),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IndexButton(storyProgress = storyProgress, onClick = onOpenIndex)
            Text(
                text = stringResource(R.string.explore_app_title),
                style = SeerahTheme.typography.appTitle,
                color = SeerahTheme.colors.textAccent,
                modifier = Modifier.semantics { heading() },
            )
            if (storyProgress != null) {
                SeerahStoryProgressButton(
                    progress = storyProgress,
                    contentDescription = stringResource(R.string.explore_story_cd),
                    onClick = onOpenStory,
                )
            } else {
                Spacer(Modifier.width(SeerahTheme.sizes.touch))
            }
        }
    }
}

@Composable
private fun TabletExploreHeader(
    storyProgress: Float?,
    onOpenIndex: () -> Unit,
    onOpenStory: () -> Unit,
    onOpenMapOptions: () -> Unit,
) {
    val spacing = SeerahTheme.spacing
    val colors = SeerahTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.s6, vertical = spacing.s4),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .width(TABLET_BAR_WIDTH)
                .height(TABLET_HEADER_HEIGHT),
            shape = RoundedCornerShape(30.dp),
            color = colors.surfaceCard,
            shadowElevation = 4.dp,
            border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.s3),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IndexButton(storyProgress = storyProgress, onClick = onOpenIndex)
                Text(
                    text = stringResource(R.string.explore_app_title),
                    style = SeerahTheme.typography.appTitle,
                    color = colors.textAccent,
                    modifier = Modifier.semantics { heading() },
                )
                if (storyProgress != null) {
                    SeerahStoryProgressButton(
                        progress = storyProgress,
                        contentDescription = stringResource(R.string.explore_story_cd),
                        onClick = onOpenStory,
                    )
                } else {
                    Spacer(Modifier.width(SeerahTheme.sizes.touch))
                }
            }
        }

        SeerahIconButton(
            icon = SeerahIcons.Layers,
            contentDescription = stringResource(R.string.explore_map_options_cd),
            onClick = onOpenMapOptions,
        )
    }
}

@Composable
private fun IndexButton(storyProgress: Float?, onClick: () -> Unit) {
    val cd = stringResource(R.string.explore_index_cd)
    if (storyProgress != null) {
        SeerahIndexWithStoryProgressButton(
            progress = storyProgress,
            contentDescription = cd,
            onClick = onClick,
        )
    } else {
        SeerahIconButton(
            icon = SeerahIcons.Book,
            contentDescription = cd,
            onClick = onClick,
        )
    }
}

@Composable
private fun SituationsOverlayBar(
    event: SeerahEvent,
    showIntroductions: Boolean,
    onShowIntroductions: (Boolean) -> Unit,
    onFocusEventArea: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.s2)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(SeerahTheme.radius.md),
            color = colors.surfaceCard,
            shadowElevation = 2.dp,
            border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.s3, vertical = spacing.s1),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = event.title, style = SeerahTheme.typography.subtitle, color = colors.textPrimary)
                    Text(
                        text = formatHistoricalDate(context, event.date),
                        style = SeerahTheme.typography.supporting,
                        color = colors.textSecondary,
                    )
                }
                SeerahToolbarButton(
                    icon = SeerahIcons.Close,
                    contentDescription = stringResource(R.string.action_close),
                    onClick = onClose,
                )
            }
        }
        if (showIntroductions) {
            SeerahLayerHiddenBanner(
                message = stringResource(R.string.event_sheet_introductions_banner),
                actionLabel = stringResource(R.string.event_sheet_focus_event_area),
                onAction = onFocusEventArea,
            )
        } else {
            SeerahLayerHiddenBanner(
                message = event.title,
                actionLabel = stringResource(R.string.event_sheet_show_introductions),
                onAction = { onShowIntroductions(true) },
            )
        }
    }
}

@Composable
private fun ScaleBarIndicator(meters: Int, widthPx: Int) {
    val density = LocalDensity.current.density
    val barWidthDp = (widthPx / density).dp
    val label = if (meters >= METERS_PER_KM) {
        "${(meters / METERS_PER_KM).toArabicIndicDigits()} كم"
    } else {
        "${meters.toArabicIndicDigits()} م"
    }
    Column(horizontalAlignment = Alignment.Start) {
        Box(
            modifier = Modifier
                .width(barWidthDp)
                .height(SCALE_LINE_HEIGHT)
                .border(1.dp, SeerahTheme.colors.textPrimary),
        )
        Text(
            text = label,
            style = SeerahTheme.typography.scaleAndTime,
            color = SeerahTheme.colors.textSecondary,
        )
    }
}
