package app.seerah.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.CertaintyNote
import app.seerah.domain.FollowAlongEngine
import app.seerah.domain.FollowAlongState
import app.seerah.domain.TimelineAxis
import app.seerah.map.MapScene
import app.seerah.model.CalendarAxis
import app.seerah.model.ContentPackageSummary
import app.seerah.model.ContentText
import app.seerah.model.EventDepth
import app.seerah.model.EventDetail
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
import app.seerah.model.PlaceReference
import app.seerah.model.PlaceState
import app.seerah.model.SeerahEvent
import app.seerah.model.Situation
import app.seerah.model.SourceCitation
import app.seerah.model.SourceKind
import app.seerah.model.SourceWork
import app.seerah.model.StateStart
import app.seerah.model.TextKind
import app.seerah.model.TimelinePoint
import app.seerah.model.Visibility
import app.seerah.session.FollowAlongSession
import app.seerah.testing.exampleRichEventDetail
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.testing.exampleRichStory
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val EXPLORE_SCREENSHOT_SDK = 36

/**
 * Screenshot suite for every Phase 2 explore screen in RTL, Day/Night, Phone/Tablet, and font
 * scales 1.0/2.0 using synthetic Masirah Island fixtures and a fixed map slot placeholder.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [EXPLORE_SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ExploreScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val screen: Screen,
) {
    @Test
    fun captureScreen() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${screen.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                SeerahTheme {
                    val isWide = device == Device.TABLET
                    when (screen) {
                        Screen.Home -> RenderExplore(syntheticHomeState(), isWide)

                        Screen.YearSummary -> RenderExplore(syntheticHomeState(yearSummaryOpen = true), isWide)

                        Screen.EmptyYear -> RenderExplore(syntheticEmptyYearState(), isWide)

                        Screen.EventsHidden -> RenderExplore(syntheticHomeState(eventsHidden = true), isWide)

                        Screen.MapOptions -> RenderExplore(syntheticHomeState(mapOptionsOpen = true), isWide)

                        Screen.YearPicker -> RenderExplore(syntheticHomeState(yearPickerOpen = true), isWide)

                        Screen.YearPage -> YearPageScreen(
                            year = 1,
                            corpus = syntheticCorpus(),
                            onBack = {},
                            onChangeYear = {},
                            onOpenEvent = {},
                            onShowYearOnMap = {},
                        )

                        Screen.PlaceSheet -> PlaceSheet(
                            placeId = "place-a",
                            corpus = syntheticCorpus(),
                            exploreTime = year1Ah,
                            onClose = {},
                            onOpenEvent = {},
                        )

                        Screen.EventOpened -> EventSheet(
                            eventId = "event-1",
                            situationId = null,
                            corpus = syntheticCorpus(),
                            eventDetail = syntheticEventDetail(),
                            exploreTime = year1Ah,
                            hasStoryForEvent = false,
                            onClose = {},
                            onStartStory = {},
                            onExploreSituations = {},
                            onOpenReaderSituation = { _, _ -> },
                            onOpenVerseDialog = {},
                        )

                        Screen.SituationPlaceUnknown -> EventSheet(
                            eventId = "event-1",
                            situationId = "sit-unknown",
                            corpus = syntheticCorpus(),
                            eventDetail = syntheticEventDetail(),
                            exploreTime = year1Ah,
                            hasStoryForEvent = false,
                            onClose = {},
                            onStartStory = {},
                            onExploreSituations = {},
                            onOpenReaderSituation = { _, _ -> },
                            onOpenVerseDialog = {},
                        )

                        Screen.SituationGeneralPlace -> EventSheet(
                            eventId = "event-1",
                            situationId = "sit-general",
                            corpus = syntheticCorpus(),
                            eventDetail = syntheticEventDetail(),
                            exploreTime = year1Ah,
                            hasStoryForEvent = false,
                            onClose = {},
                            onStartStory = {},
                            onExploreSituations = {},
                            onOpenReaderSituation = { _, _ -> },
                            onOpenVerseDialog = {},
                        )

                        Screen.StoryActive -> RenderExplore(syntheticStoryActiveState(finalStep = false), isWide)

                        Screen.StoryEndOfStory -> RenderExplore(syntheticStoryActiveState(finalStep = true), isWide)

                        Screen.StoryPaused -> RenderExplore(syntheticStoryPausedState(offerResume = false), isWide)

                        Screen.ResumeSheet -> RenderExplore(syntheticStoryPausedState(offerResume = true), isWide)
                    }
                }
            }
            onRoot().captureRoboImage("$baseline.png")
        }
    }

    @androidx.compose.runtime.Composable
    private fun RenderExplore(state: ExploreUiState, isWide: Boolean) {
        val callbacks = ExploreCallbacks(
            onOpenIndex = {},
            onOpenStory = {},
            onOpenEvent = {},
            onOpenYearPage = {},
            onOpenReaderSituation = { _, _ -> },
            onPickTime = { _, _ -> },
            onJumpPrevEventYear = {},
            onJumpNextEventYear = {},
            onResetNorth = {},
            onFocusEventArea = {},
            onSetEventsLayerVisible = {},
            onSetPlacesLayerVisible = {},
            onSetShowIntroductions = {},
            onOpenMapOptions = {},
            onOpenYearSummary = {},
            onOpenYearPicker = {},
            onExploreSituations = {},
            onOpenVerseDialog = {},
            onConfirmReplaceStory = {},
            onDismissReplaceStory = {},
            onDismissContentUpdatedNotice = {},
            onRetryUserData = {},
            onContinueWithoutSavedSession = {},
            onViewportPaddingChange = {},
        )
        ExploreScreen(
            state = state,
            isWideWindow = isWide,
            callbacks = callbacks,
            mapSlot = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(SeerahTheme.colors.surfaceBase),
                )
            },
        )
    }

    enum class Device(val qualifiers: String) {
        PHONE("w430dp-h932dp-port"),
        TABLET("w1194dp-h834dp-land"),
    }

    enum class Mode(val qualifier: String) {
        DAY("notnight"),
        NIGHT("night"),
    }

    enum class Screen {
        Home,
        YearSummary,
        EmptyYear,
        EventsHidden,
        MapOptions,
        YearPicker,
        YearPage,
        PlaceSheet,
        EventOpened,
        SituationPlaceUnknown,
        SituationGeneralPlace,
        StoryActive,
        StoryEndOfStory,
        StoryPaused,
        ResumeSheet,
    }

    companion object {
        private val year1Bh = TimelinePoint(CalendarAxis.PRE_HIJRA, year = 1)
        private val year1Ah = TimelinePoint(CalendarAxis.HIJRI, year = 1)
        private val year3Ah = TimelinePoint(CalendarAxis.HIJRI, year = 3)

        private fun syntheticCorpus(): ExplorationCorpus {
            val placeA = Place(
                id = "place-a",
                kind = PlaceKind.SETTLEMENT,
                location = PlaceLocation.OnMap(KnownAccuracy.GENERAL, GeoPoint(20.62, 58.91)),
                visibility = Visibility.ALWAYS,
                prominence = 1,
                states = listOf(PlaceState(StateStart.Baseline, "مصيرة أ", exists = true)),
            )
            val sitUnknown =
                Situation("sit-unknown", 1, "موقف بلا موضع للمعاينة", PlaceReference.Unknown, listOf("txt-1"))
            val sitGeneral = Situation(
                "sit-general",
                2,
                "موقف عام للمعاينة",
                PlaceReference.Known(KnownAccuracy.GENERAL, "place-a"),
                listOf("txt-1"),
            )
            val event1 = SeerahEvent(
                id = "event-1",
                phaseId = "phase-1",
                order = 1,
                kind = EventKind.FOUNDING,
                depth = EventDepth.DEEP,
                title = "حدث للمعاينة",
                date = HistoricalDate.Year(year1Ah),
                where = EventLocation.SinglePlace("place-a", KnownAccuracy.GENERAL),
                visibility = Visibility.ALWAYS,
                prominence = 1,
                leadIn = "ملخص للمعاينة على جزيرة مصيرة.",
                situations = listOf(sitUnknown, sitGeneral),
                eventTextIds = listOf("txt-1"),
            )
            return ExplorationCorpus(
                summary = ContentPackageSummary(1, "0.0.1-test", 1, 1L, year1Bh, year3Ah),
                phases = listOf(Phase("phase-1", 1, "مرحلة للمعاينة")),
                sources = mapOf(
                    "src-1" to SourceWork("src-1", SourceKind.SEERAH_BOOK, "مصدر للمعاينة"),
                ),
                places = listOf(placeA),
                areas = emptyList(),
                routes = emptyList(),
                events = listOf(event1),
                storySummaries = emptyList(),
            )
        }

        private fun syntheticEventDetail(): EventDetail {
            val corpus = syntheticCorpus()
            val text = ContentText(
                id = "txt-1",
                eventId = "event-1",
                kind = TextKind.QURAN,
                body = "نص للمعاينة",
                source = SourceCitation("src-1", "١"),
            )
            return EventDetail(event = corpus.events[0], texts = listOf(text))
        }

        private fun syntheticHomeState(
            yearSummaryOpen: Boolean = false,
            eventsHidden: Boolean = false,
            mapOptionsOpen: Boolean = false,
            yearPickerOpen: Boolean = false,
        ): ExploreUiState {
            val corpus = syntheticCorpus()
            val buckets = TimelineAxis.buildBuckets(corpus.events, year1Bh, year3Ah)
            return ExploreUiState(
                isRestored = true,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = year1Ah,
                mapScene = MapScene.Empty,
                showEventsLayer = !eventsHidden,
                showPlacesLayer = true,
                canJumpPreviousEventYear = false,
                canJumpNextEventYear = false,
                yearSummaryData = YearChangesResolver.resolve(corpus, year1Ah),
                isMapOptionsOpen = mapOptionsOpen,
                isYearSummaryOpen = yearSummaryOpen,
                isYearPickerOpen = yearPickerOpen,
                certaintyNotes = listOf(CertaintyNote.EndOfYearView(year1Ah)),
                followAlong = FollowAlongSession.Inactive,
                scaleMeters = 50_000,
                scaleWidthPx = 80,
            )
        }

        private fun syntheticEmptyYearState(): ExploreUiState {
            val corpus = syntheticCorpus()
            val buckets = TimelineAxis.buildBuckets(corpus.events, year1Bh, year3Ah)
            return ExploreUiState(
                isRestored = true,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = year3Ah,
                isCurrentYearEmpty = true,
                canJumpPreviousEventYear = true,
                canJumpNextEventYear = false,
                yearSummaryData = YearChangesResolver.resolve(corpus, year3Ah),
                scaleMeters = 50_000,
                scaleWidthPx = 80,
            )
        }

        private fun syntheticStoryActiveState(finalStep: Boolean): ExploreUiState {
            val corpus = exampleRichExplorationCorpus()
            val richStory = exampleRichStory()
            val scene = richStory.chapters.first().scenes.first()
            val detail = exampleRichEventDetail()
            val step = if (finalStep) scene.steps.last() else scene.steps.first()
            val stepState = FollowAlongEngine.start(richStory, atStepId = step.id)
            val byId = detail.texts.associateBy { it.id }
            val texts = step.panel.textIds.mapNotNull { byId[it] }
            val buckets = TimelineAxis.buildBuckets(corpus.events, year1Bh, year3Ah)
            return ExploreUiState(
                isRestored = true,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = year1Ah,
                mapScene = MapScene.Empty,
                showEventsLayer = true,
                showPlacesLayer = true,
                followAlong = FollowAlongSession.Active(
                    story = richStory,
                    state = stepState,
                    sceneEventId = scene.eventId,
                    step = step,
                ),
                activeStorySceneTitle = scene.title,
                activeStoryChapterTitle = richStory.chapters.first().title,
                activeStoryTexts = texts,
                scaleMeters = 50_000,
                scaleWidthPx = 80,
            )
        }

        private fun syntheticStoryPausedState(offerResume: Boolean): ExploreUiState {
            val corpus = exampleRichExplorationCorpus()
            val richStory = exampleRichStory()
            val started = FollowAlongEngine.start(richStory)
            val buckets = TimelineAxis.buildBuckets(corpus.events, year1Bh, year3Ah)
            return ExploreUiState(
                isRestored = true,
                corpus = corpus,
                timelineBuckets = buckets,
                exploreTime = year1Ah,
                mapScene = MapScene.Empty,
                showEventsLayer = true,
                showPlacesLayer = true,
                followAlong = FollowAlongSession.Suspended(
                    story = richStory,
                    state = FollowAlongState.Suspended(started.bookmark, offerResume = offerResume),
                    offerResume = offerResume,
                ),
                scaleMeters = 50_000,
                scaleWidthPx = 80,
            )
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}-{3}")
        fun cases(): List<Array<Any>> = buildList {
            for (device in Device.entries) {
                for (mode in Mode.entries) {
                    for (scale in listOf(1f, 2f)) {
                        for (screen in Screen.entries) {
                            add(arrayOf(device, mode, scale, screen))
                        }
                    }
                }
            }
        }
    }
}
