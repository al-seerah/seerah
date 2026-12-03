package app.seerah.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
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
    fun indexPanel_isReachableAndOpensEventWithoutMap() {
        val corpus = exampleExplorationCorpus()
        val targetEvent = corpus.events.first()
        var openedEventId: String? = null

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
                                callbacks = noopCallbacks(onOpenEvent = { openedEventId = it }),
                                exploreContent = { _, _, _ -> Text("map-slot") },
                            )
                        }
                    }
                }
            }

            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
            onNodeWithTag(TAG_PERSISTENT_MAP_HOST).assert(hasHideFromAccessibility())
            onAllNodesWithText(targetEvent.title).onFirst().performClick()
            assertEquals(targetEvent.id, openedEventId)
        }
    }

    private fun hasHideFromAccessibility(): SemanticsMatcher = SemanticsMatcher("hideFromAccessibility") { node ->
        SemanticsProperties.HideFromAccessibility in node.config
    }

    private fun noopCallbacks(onOpenEvent: (String) -> Unit = {}) = ShellCallbacks(
        onOpenEvent = onOpenEvent,
        onClosePanel = {},
        onPickTime = { _, _ -> },
        onStartStory = {},
        onExploreSituations = {},
        onOpenVerseDialog = {},
        onOpenYearPicker = {},
    )
}
