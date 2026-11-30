package app.seerah.startup

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.RightToLeft
import app.seerah.designsystem.SeerahTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Robolectric SDK for captures. SDK 37 can return a blank frame with the pinned tools (Roborazzi issue #912). */
internal const val SCREENSHOT_SDK = 36

private const val STANDARD_FONT_SCALE = 1f
private const val LARGE_FONT_SCALE = 2f
private const val EXAMPLE_CONTENT_VERSION = "0.0.0-example"
private const val NEEDED_BYTES = 150L * 1024 * 1024

/**
 * Screenshots of every startup screen in RTL, Day and Night, on a phone and a tablet, at font scales 1.0 and 2.0.
 * Record the baselines with `./gradlew :app:recordRoborazziDebug`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class StartupScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val screen: Screen,
) {
    @Test
    fun startupScreen() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${screen.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                RightToLeft {
                    SeerahTheme {
                        StartupScreen(screen.state)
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

    enum class Screen(val state: StartupUiState) {
        Loading(StartupUiState.Loading),
        NoContent(StartupUiState.ContentNotInstalled),
        Ready(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = true)),
        ReadyWithoutMap(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false)),
        AppUpdateRequired(StartupUiState.Failed(StartupFailure.AppUpdateRequired)),
        BuildDefect(StartupUiState.Failed(StartupFailure.BuildDefect)),
        NotEnoughSpace(StartupUiState.Failed(StartupFailure.NotEnoughSpace(NEEDED_BYTES))),
        NotEnoughSpaceUnknownSize(StartupUiState.Failed(StartupFailure.NotEnoughSpace(requiredBytes = null))),
        NeedsRepair(StartupUiState.Failed(StartupFailure.NeedsRepair)),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}-{3}")
        fun cases(): List<Array<Any>> = buildList {
            for (device in Device.entries) {
                for (mode in Mode.entries) {
                    for (scale in listOf(STANDARD_FONT_SCALE, LARGE_FONT_SCALE)) {
                        for (screen in Screen.entries) {
                            add(arrayOf(device, mode, scale, screen))
                        }
                    }
                }
            }
        }
    }
}
