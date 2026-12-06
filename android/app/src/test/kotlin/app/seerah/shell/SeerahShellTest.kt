package app.seerah.shell

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.savedstate.serialization.SavedStateConfiguration
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.RightToLeft
import app.seerah.designsystem.SeerahTheme
import app.seerah.explore.ExploreUiState
import app.seerah.navigation.SeerahNavigationSerializersModule
import app.seerah.navigation.SeerahRouteKey
import app.seerah.navigation.TAG_BOTTOM_SHEET
import app.seerah.navigation.TAG_FULL_READER
import app.seerah.navigation.TAG_SIDE_PANE
import app.seerah.session.OpenedItem
import app.seerah.startup.StartupUiState
import app.seerah.testing.exampleExplorationCorpus
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w1194dp-h834dp-land-mdpi")
@OptIn(ExperimentalTestApi::class)
class SeerahShellTest {
    @Test
    fun persistentMapHost_staysMountedAcrossPanelAndWidthTransitions() {
        val corpus = exampleExplorationCorpus()
        val firstEvent = corpus.events.first()
        val firstPlace = corpus.places.first()
        var shellState by mutableStateOf(
            ExploreUiState(
                isRestored = true,
                corpus = corpus,
                exploreTime = firstEvent.date.timelinePointOrNull,
            ),
        )
        var boxWidth by mutableStateOf(430.dp)
        var mapMounts by mutableIntStateOf(0)

        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(boxWidth, 834.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                            )
                            SeerahShellContent(
                                state = shellState,
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = true),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(),
                                panelSlots = testPanelSlots(corpus),
                                exploreContent = { _, _, _ ->
                                    LaunchedEffect(Unit) { mapMounts++ }
                                    Text("persistent-map")
                                },
                            )
                        }
                    }
                }
            }

            assertEquals(1, mapMounts)
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility().not())

            shellState = shellState.copy(openedItem = OpenedItem.Place(firstPlace.id))
            waitForIdle()
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            assertEquals(1, mapMounts)

            shellState = shellState.copy(openedItem = OpenedItem.Event(firstEvent.id))
            waitForIdle()
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            assertEquals(1, mapMounts)

            shellState = shellState.copy(
                openedItem = OpenedItem.Year(firstEvent.date.timelinePointOrNull!!),
            )
            waitForIdle()
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility())
            assertEquals(1, mapMounts)

            boxWidth = 800.dp
            waitForIdle()
            onNodeWithTag(TAG_SIDE_PANE).assertIsDisplayed()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility().not())
            assertEquals(1, mapMounts)

            boxWidth = 430.dp
            waitForIdle()
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            assertEquals(1, mapMounts)

            shellState = shellState.copy(openedItem = null)
            waitForIdle()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility().not())
            assertEquals(1, mapMounts)
        }
    }

    @Test
    fun indexPanel_isReachableAndOpensEventAndPlaceWithoutMap() {
        val corpus = exampleExplorationCorpus()
        val targetEvent = corpus.events.first()
        val targetPlace = corpus.places.first()
        var openedEventId: String? = null
        var openedPlaceId: String? = null

        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.IndexKey,
                            )
                            SeerahShellContent(
                                state = ExploreUiState(
                                    isRestored = true,
                                    corpus = corpus,
                                    exploreTime = targetEvent.date.timelinePointOrNull,
                                ),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = false),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(
                                    onOpenEvent = { openedEventId = it },
                                    onOpenPlace = { openedPlaceId = it },
                                ),
                                panelSlots = testPanelSlots(corpus),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility())
            onNodeWithText(targetEvent.title).performClick()
            assertEquals(targetEvent.id, openedEventId)
        }

        // Verify place action from Index pops IndexKey and notifies onOpenPlace.
        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.IndexKey,
                            )
                            SeerahShellContent(
                                state = ExploreUiState(
                                    isRestored = true,
                                    corpus = corpus,
                                    exploreTime = targetEvent.date.timelinePointOrNull,
                                ),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = false),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(
                                    onOpenEvent = { openedEventId = it },
                                    onOpenPlace = { openedPlaceId = it },
                                ),
                                panelSlots = testPanelSlots(corpus),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithText(targetPlace.id).performClick()
            assertEquals(targetPlace.id, openedPlaceId)
        }
    }

    @Test
    fun readerSourceAndTextSettings_pushAndPopWithoutClosingUnderlyingEventSheet() {
        val corpus = exampleExplorationCorpus()
        val firstEvent = corpus.events.first()
        var closePanelCount = 0
        var resolvedSourceOwner: String? = null

        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.EventKey(firstEvent.id),
                                SeerahRouteKey.EventReaderKey(firstEvent.id),
                            )
                            SeerahShellContent(
                                state = ExploreUiState(
                                    isRestored = true,
                                    corpus = corpus,
                                    openedItem = OpenedItem.Event(firstEvent.id),
                                ),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = true),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(onClosePanel = { closePanelCount++ }),
                                panelSlots = testPanelSlots(
                                    corpus = corpus,
                                    onSourceShown = { owner, _ -> resolvedSourceOwner = owner },
                                ),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            // Reader is full-screen on phone and hides map from TalkBack.
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility())

            // Opening SourceKey pushes SHEET and preserves owning EventReaderKey eventId.
            onNodeWithText("open-source").performClick()
            waitForIdle()
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            assertEquals(firstEvent.id, resolvedSourceOwner)

            // Closing SourceKey pops back to EventReaderKey without closing explore EventKey.
            onNodeWithText("close-source").performClick()
            waitForIdle()
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            assertEquals(0, closePanelCount)

            // Opening and closing TextSettingsKey pops cleanly back to EventReaderKey.
            onNodeWithText("open-text-settings").performClick()
            waitForIdle()
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            onNodeWithText("close-text-settings").performClick()
            waitForIdle()
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            assertEquals(0, closePanelCount)

            // Closing EventReaderKey returns to underlying EventKey sheet without calling onClosePanel.
            onNodeWithText("close-reader").performClick()
            waitForIdle()
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            assertEquals(0, closePanelCount)
            assertFalse(firstEvent.id.isEmpty())
        }
    }

    @Test
    fun systemBack_closesSingleEntryPanelBeforeExitingShell() {
        val corpus = exampleExplorationCorpus()
        val firstEvent = corpus.events.first()
        var closePanelCount = 0
        var dispatcher: OnBackPressedDispatcher? = null

        runComposeUiTest {
            setContent {
                dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.EventKey(firstEvent.id),
                            )
                            SeerahShellContent(
                                state = ExploreUiState(
                                    isRestored = true,
                                    corpus = corpus,
                                    openedItem = OpenedItem.Event(firstEvent.id),
                                ),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = true),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(onClosePanel = { closePanelCount++ }),
                                panelSlots = testPanelSlots(corpus),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
            runOnUiThread { dispatcher!!.onBackPressed() }
            waitForIdle()

            onNodeWithTag(TAG_BOTTOM_SHEET).assertDoesNotExist()
            assertEquals(1, closePanelCount)
        }
    }

    @Test
    fun indexRoute_onResumeStory_triggersCallbackAndClosesIndex() {
        val corpus = exampleExplorationCorpus()
        val firstEvent = corpus.events.first()
        var resumeCalls = 0
        var lastOpened: String? = null

        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.IndexKey,
                            )
                            SeerahShellContent(
                                state = ExploreUiState(isRestored = true, corpus = corpus),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = true),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(
                                    onOpenEvent = { lastOpened = it },
                                    onResumeStory = { resumeCalls++ },
                                ),
                                panelSlots = ShellPanelSlots(
                                    indexContent = { _, _, onOpenEvent, _, onResumeStory, onOpenSettings, _ ->
                                        Column {
                                            Button(onClick = onResumeStory) { Text("resume-story") }
                                            Button(onClick = onOpenSettings) { Text("open-settings") }
                                            Button(onClick = { onOpenEvent(firstEvent.id) }) { Text(firstEvent.title) }
                                        }
                                    },
                                    readerContent = { _, _, _, _, _, _, _ -> Text("reader") },
                                    sourceDetailContent = { _, _, _ -> Text("source") },
                                    textSettingsContent = { Text("settings") },
                                ),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            onNodeWithText("resume-story").performClick()
            waitForIdle()

            assertEquals(1, resumeCalls)
            assertEquals(null, lastOpened)
            onNodeWithTag(TAG_FULL_READER).assertDoesNotExist()
        }
    }

    @Test
    fun indexToSettingsAndSubPanels_navigateAndPopCleanly() {
        val corpus = exampleExplorationCorpus()

        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        Box(Modifier.size(430.dp, 800.dp)) {
                            val backStack = rememberNavBackStack(
                                SavedStateConfiguration { serializersModule = SeerahNavigationSerializersModule },
                                SeerahRouteKey.IndexKey,
                            )
                            SeerahShellContent(
                                state = ExploreUiState(isRestored = true, corpus = corpus),
                                readyState = StartupUiState.Ready("0.0.0-example", mapAvailable = true),
                                panelBackStack = backStack,
                                callbacks = noopCallbacks(),
                                panelSlots = ShellPanelSlots(
                                    indexContent = { _, _, _, _, _, onOpenSettings, _ ->
                                        Button(onClick = onOpenSettings) { Text("open-settings") }
                                    },
                                    readerContent = { _, _, _, _, _, _, _ -> Text("reader") },
                                    sourceDetailContent = { _, _, _ -> Text("source") },
                                    textSettingsContent = { onClose ->
                                        Button(onClick = onClose) { Text("close-text-settings") }
                                    },
                                    settingsContent = {
                                            onBack,
                                            onOpenUpdates,
                                            onOpenTextSettings,
                                            onOpenSources,
                                            onOpenPrivacy,
                                            onOpenFeedback,
                                        ->
                                        Column {
                                            Text("settings-root")
                                            Button(onClick = onOpenUpdates) { Text("go-updates") }
                                            Button(onClick = onOpenSources) { Text("go-sources") }
                                            Button(onClick = onOpenPrivacy) { Text("go-privacy") }
                                            Button(onClick = onOpenFeedback) { Text("go-feedback") }
                                            Button(onClick = onOpenTextSettings) { Text("go-text-settings") }
                                            Button(onClick = onBack) { Text("back-settings") }
                                        }
                                    },
                                    updatesContent = { onBack ->
                                        Button(onClick = onBack) { Text("updates-screen") }
                                    },
                                    sourcesAndEditionsContent = { onBack ->
                                        Button(onClick = onBack) { Text("sources-screen") }
                                    },
                                    privacyContent = { onBack ->
                                        Button(onClick = onBack) { Text("privacy-screen") }
                                    },
                                    feedbackContent = { onBack ->
                                        Button(onClick = onBack) { Text("feedback-screen") }
                                    },
                                ),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithText("open-settings").performClick()
            waitForIdle()
            onNodeWithText("settings-root").assertIsDisplayed()

            onNodeWithText("go-updates").performClick()
            waitForIdle()
            onNodeWithText("updates-screen").performClick()
            waitForIdle()
            onNodeWithText("settings-root").assertIsDisplayed()

            onNodeWithText("go-sources").performClick()
            waitForIdle()
            onNodeWithText("sources-screen").performClick()
            waitForIdle()

            onNodeWithText("go-privacy").performClick()
            waitForIdle()
            onNodeWithText("privacy-screen").performClick()
            waitForIdle()

            onNodeWithText("go-feedback").performClick()
            waitForIdle()
            onNodeWithText("feedback-screen").performClick()
            waitForIdle()

            onNodeWithText("go-text-settings").performClick()
            waitForIdle()
            onNodeWithText("close-text-settings").performClick()
            waitForIdle()
            onNodeWithText("settings-root").assertIsDisplayed()
        }
    }

    private fun testPanelSlots(
        corpus: app.seerah.model.ExplorationCorpus,
        onSourceShown: (String?, String) -> Unit = { _, _ -> },
    ): ShellPanelSlots = ShellPanelSlots(
        indexContent = { _, _, onOpenEvent, onOpenPlace, _, _, _ ->
            Column {
                corpus.events.forEach { ev ->
                    Button(onClick = { onOpenEvent(ev.id) }) { Text(ev.title) }
                }
                corpus.places.forEach { pl ->
                    Button(onClick = { onOpenPlace(pl.id) }) { Text(pl.id) }
                }
            }
        },
        readerContent = { eventId, _, onBack, onOpenSource, onOpenTextSettings, _, _ ->
            Column {
                Text("reader:$eventId")
                Button(onClick = { onOpenSource("example-text-1") }) { Text("open-source") }
                Button(onClick = onOpenTextSettings) { Text("open-text-settings") }
                Button(onClick = onBack) { Text("close-reader") }
            }
        },
        sourceDetailContent = { eventId, textId, onClose ->
            LaunchedEffect(eventId, textId) { onSourceShown(eventId, textId) }
            Column {
                Text("source:${eventId.orEmpty()}:$textId")
                Button(onClick = onClose) { Text("close-source") }
            }
        },
        textSettingsContent = { onClose ->
            Column {
                Text("text-settings")
                Button(onClick = onClose) { Text("close-text-settings") }
            }
        },
    )

    private fun hasHideFromAccessibility(): SemanticsMatcher = SemanticsMatcher("hideFromAccessibility") { node ->
        SemanticsProperties.HideFromAccessibility in node.config
    }

    private fun noopCallbacks(
        onOpenEvent: (String) -> Unit = {},
        onOpenPlace: (String) -> Unit = {},
        onClosePanel: () -> Unit = {},
        onResumeStory: () -> Unit = {},
    ) = ShellCallbacks(
        onOpenEvent = onOpenEvent,
        onOpenPlace = onOpenPlace,
        onClosePanel = onClosePanel,
        onPickTime = { _, _ -> },
        onStartStory = {},
        onExploreSituations = {},
        onOpenVerseDialog = {},
        onOpenYearPicker = {},
        onResumeStory = onResumeStory,
    )
}
