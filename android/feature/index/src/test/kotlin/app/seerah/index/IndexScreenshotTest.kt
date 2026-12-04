package app.seerah.index

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.designsystem.SeerahTheme
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.userdata.EventReadingStatus
import app.seerah.userdata.PhaseReadingProgress
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val INDEX_SCREENSHOT_SDK = 36

/** Screenshot baselines for [IndexScreen] (Penpot `Index / Phases`) in RTL Day/Night, phone/tablet, 1x/2x font. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [INDEX_SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class IndexScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val screen: Screen,
) {
    @Test
    fun captureIndexScreen() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${screen.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                SeerahTheme {
                    Box(Modifier.fillMaxSize()) {
                        IndexScreen(
                            state = when (screen) {
                                Screen.Phases -> syntheticPhasesState()
                                Screen.Places -> syntheticPlacesState()
                            },
                            callbacks = IndexCallbacks(
                                onBack = {},
                                onSelectTab = {},
                                onOpenEvent = {},
                                onOpenPlace = {},
                                onResumeStory = {},
                                onToggleSkipPhase = {},
                                onRetryProgress = {},
                                onDismissProgressNotice = {},
                            ),
                        )
                    }
                }
            }
            onRoot().captureRoboImage("$baseline.png")
        }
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
        Phases,
        Places,
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}-{3}")
        fun cases(): List<Array<Any>> = Device.entries.flatMap { device ->
            Mode.entries.flatMap { mode ->
                listOf(1.0f, 2.0f).flatMap { scale ->
                    Screen.entries.map { screen -> arrayOf<Any>(device, mode, scale, screen) }
                }
            }
        }
    }
}

private fun syntheticPhasesState(): IndexUiState {
    val corpus = exampleRichExplorationCorpus()
    val introPhase = corpus.phases[0]
    val mainPhase = corpus.phases[1]
    val introEvent = corpus.events[0]
    val richEvent = corpus.events[1]
    return IndexUiState(
        selectedTab = IndexTab.PHASES,
        resumeItem = IndexResumeItem.SavedEvent(richEvent),
        phases = listOf(
            IndexPhaseSection(
                phaseId = introPhase.id,
                title = introPhase.title,
                skippable = introPhase.skippable,
                progress = PhaseReadingProgress(introPhase.id, completedEvents = 1, totalEvents = 1, isSkipped = false),
                events = listOf(
                    IndexEventItem(
                        event = introEvent,
                        status = EventReadingStatus.COMPLETE,
                        isOffMap = false,
                        isLocationUnknown = true,
                    ),
                ),
            ),
            IndexPhaseSection(
                phaseId = mainPhase.id,
                title = mainPhase.title,
                skippable = mainPhase.skippable,
                progress = PhaseReadingProgress(mainPhase.id, completedEvents = 0, totalEvents = 1, isSkipped = false),
                events = listOf(
                    IndexEventItem(
                        event = richEvent,
                        status = EventReadingStatus.IN_PROGRESS,
                        isOffMap = true,
                        isLocationUnknown = false,
                    ),
                ),
            ),
        ),
        places = emptyList(),
    )
}

private fun syntheticPlacesState(): IndexUiState = IndexUiState(
    selectedTab = IndexTab.PLACES,
    places = listOf(
        IndexPlaceItem(
            placeId = "example-port",
            activeName = "ميناء مصيرة التجريبي",
            relatedEventCount = 1,
            isOffMap = false,
            isUnknownLocation = false,
        ),
        IndexPlaceItem(
            placeId = "example-offmap-place",
            activeName = "بلدة تجريبية خارج النطاق",
            relatedEventCount = 1,
            isOffMap = true,
            isUnknownLocation = false,
        ),
    ),
)
