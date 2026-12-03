package app.seerah.navigation

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.designsystem.SeerahTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
@OptIn(ExperimentalTestApi::class)
class SeerahPanelSceneStrategyTest {
    @Test
    fun selectScene_returnsNullWhenEmpty() {
        val strategy = SeerahPanelSceneStrategy(isWideWindow = false)
        assertNull(strategy.selectScene(emptyList()))
    }

    @Test
    fun compactWindow_sheetAndFullReader_renderThroughNavDisplay() {
        val sheetEntry = NavEntry<NavKey>(
            key = SeerahRouteKey.PlaceKey("place-a"),
            metadata = panelPresentationMetadata(PanelPresentation.SHEET),
        ) { Text("sheet") }
        val readerEntry = NavEntry<NavKey>(
            key = SeerahRouteKey.YearKey(1),
            metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
        ) { Text("reader") }

        val coverCalls = mutableListOf<Boolean>()
        val strategy = SeerahPanelSceneStrategy(isWideWindow = false, onCoverMapChange = { coverCalls += it })

        val panelSheet = assertNotNull(strategy.selectScene(listOf(sheetEntry)))
        assertFalse(panelSheet.coversMap)

        val fullReader = assertNotNull(strategy.selectScene(listOf(sheetEntry, readerEntry)))
        assertTrue(fullReader.coversMap)
        assertEquals(listOf(sheetEntry), fullReader.previousEntries)

        runComposeUiTest {
            setContent {
                SeerahTheme {
                    NavDisplay(
                        backStack = listOf<NavKey>(SeerahRouteKey.PlaceKey("place-a")),
                        onBack = {},
                        sceneStrategies = listOf(strategy),
                        entryProvider = entryProvider {
                            entry<SeerahRouteKey.PlaceKey>(
                                metadata = panelPresentationMetadata(PanelPresentation.SHEET),
                            ) { Text("sheet") }
                        },
                    )
                }
            }
            onNodeWithTag(TAG_BOTTOM_SHEET).assertIsDisplayed()
        }
        assertTrue(coverCalls.last() == false)

        runComposeUiTest {
            setContent {
                SeerahTheme {
                    NavDisplay(
                        backStack = listOf<NavKey>(SeerahRouteKey.YearKey(1)),
                        onBack = {},
                        sceneStrategies = listOf(strategy),
                        entryProvider = entryProvider {
                            entry<SeerahRouteKey.YearKey>(
                                metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                            ) { Text("reader") }
                        },
                    )
                }
            }
            onNodeWithTag(TAG_FULL_READER).assertIsDisplayed()
        }
        assertTrue(coverCalls.contains(true))
    }

    @Test
    fun wideWindow_alwaysUsesNonCoveringSidePaneSceneThroughNavDisplay() {
        val strategy = SeerahPanelSceneStrategy(isWideWindow = true)
        val entry = NavEntry<NavKey>(
            key = SeerahRouteKey.YearKey(1),
            metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
        ) { Text("wide") }
        assertFalse(assertNotNull(strategy.selectScene(listOf(entry))).coversMap)

        runComposeUiTest {
            setContent {
                SeerahTheme {
                    NavDisplay(
                        backStack = listOf<NavKey>(SeerahRouteKey.YearKey(1)),
                        onBack = {},
                        sceneStrategies = listOf(strategy),
                        entryProvider = entryProvider {
                            entry<SeerahRouteKey.YearKey>(
                                metadata = panelPresentationMetadata(PanelPresentation.FULL_READER),
                            ) { Text("wide-panel") }
                        },
                    )
                }
            }
            onNodeWithTag(TAG_SIDE_PANE).assertIsDisplayed()
        }
    }
}
