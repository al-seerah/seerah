package app.seerah.event

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.designsystem.SeerahTheme
import app.seerah.domain.CertaintyNote
import app.seerah.testing.exampleRichEventDetail
import app.seerah.userdata.ReaderTextSize
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val EVENT_SCREENSHOT_SDK = 36

/**
 * Screenshot baselines for [EventReaderScreen], [SourceDetailSheet], and [TextSettingsSheet]
 * across RTL Day/Night, Phone/Tablet, and 1.0x/2.0x accessibility font scale.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [EVENT_SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class EventReaderScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val screen: Screen,
) {
    @Test
    fun captureEventScreen() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${screen.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                SeerahTheme {
                    when (screen) {
                        Screen.Loading,
                        Screen.Reader,
                        Screen.ReaderExpanded,
                        Screen.ReaderStoryBar,
                        -> Box(Modifier.fillMaxSize()) {
                            EventReaderScreen(
                                state = readerState(screen),
                                callbacks = noopReaderCallbacks(),
                            )
                        }

                        Screen.SourceSheet -> {
                            val detail = exampleRichEventDetail()
                            val text = detail.texts.first { it.id == "example-narration-full" }
                            val work = detail.sources[text.source?.sourceWorkId]
                            Box(Modifier.fillMaxWidth()) {
                                SourceDetailSheet(
                                    text = text,
                                    sourceWork = work,
                                    onClose = {},
                                )
                            }
                        }

                        Screen.TextSettings -> Box(Modifier.fillMaxWidth()) {
                            TextSettingsSheet(
                                selectedSize = ReaderTextSize.LARGE,
                                onSelectSize = {},
                                onClose = {},
                            )
                        }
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
        Loading,
        Reader,
        ReaderExpanded,
        SourceSheet,
        TextSettings,
        ReaderStoryBar,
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

private fun readerState(screen: EventReaderScreenshotTest.Screen): EventReaderUiState {
    val detail = exampleRichEventDetail()
    if (screen == EventReaderScreenshotTest.Screen.Loading) {
        return EventReaderUiState(
            eventId = detail.event.id,
            situationId = null,
            content = EventReaderContentState.Loading,
        )
    }
    val expanded = screen == EventReaderScreenshotTest.Screen.ReaderExpanded
    val byId = detail.texts.associateBy { it.id }
    val verse = byId.getValue("example-verse-1")
    val excerpt = byId.getValue("example-excerpt-1")
    val fullNarration = byId.getValue("example-narration-full")
    val editorial = byId.getValue("example-editorial-2")
    return EventReaderUiState(
        eventId = detail.event.id,
        situationId = null,
        textSize = if (expanded) ReaderTextSize.EXTRA_LARGE else ReaderTextSize.MEDIUM,
        content = EventReaderContentState.Ready(
            detail = detail,
            activeSituation = null,
            textBlocks = listOf(
                ReaderTextBlock(
                    displayText = verse,
                    isExcerptExpanded = false,
                    hasFullVersion = false,
                    isExplanationExpanded = false,
                ),
                ReaderTextBlock(
                    displayText = if (expanded) fullNarration else excerpt,
                    isExcerptExpanded = expanded,
                    hasFullVersion = true,
                    isExplanationExpanded = expanded,
                ),
                ReaderTextBlock(
                    displayText = editorial,
                    isExcerptExpanded = false,
                    hasFullVersion = false,
                    isExplanationExpanded = false,
                ),
            ),
            certaintyNotes = listOf(CertaintyNote.OffMapLocation),
            isOffMap = true,
        ),
        storyBar = if (screen == EventReaderScreenshotTest.Screen.ReaderStoryBar) {
            ReaderStoryBarState(
                storyTitle = "مسار المتابعة التجريبي الكامل",
                stepIndex = 0,
                totalSteps = 2,
                isPaused = false,
                canGoBack = false,
                canGoNext = true,
            )
        } else {
            null
        },
    )
}

private fun noopReaderCallbacks() = EventReaderCallbacks(
    onBack = {},
    onCopy = {},
    onShare = {},
    onOpenTextSettings = {},
    onToggleFullNarration = {},
    onToggleExplanation = {},
    onOpenSource = {},
    onOpenSituation = { _, _ -> },
    onOpenEvent = {},
    onRetry = {},
    onDismissContentUpdatedNotice = {},
)
