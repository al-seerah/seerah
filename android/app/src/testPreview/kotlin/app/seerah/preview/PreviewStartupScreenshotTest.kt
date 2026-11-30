package app.seerah.preview

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.RightToLeft
import app.seerah.content.preview.PreviewLoadStatus
import app.seerah.designsystem.SeerahTheme
import app.seerah.startup.StartupFailure
import app.seerah.startup.StartupScreen
import app.seerah.startup.StartupUiState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Captures the preview-only controls in RTL on a phone and a large-text tablet. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class PreviewStartupScreenshotTest(private val device: Device, private val screen: Screen) {
    @Test
    fun previewStartup() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-mdpi")
        RuntimeEnvironment.setFontScale(device.fontScale)
        runComposeUiTest {
            setContent {
                RightToLeft {
                    SeerahTheme {
                        StartupScreen(screen.state, previewControls = { state ->
                            PreviewControls(state, screen.status, onReload = {})
                        })
                    }
                }
            }
            onRoot().captureRoboImage("${device.name.lowercase()}-${screen.name.lowercase()}.png")
        }
    }

    enum class Device(val qualifiers: String, val fontScale: Float) {
        Phone("w430dp-h932dp-port-notnight", 1f),
        Tablet("w1194dp-h834dp-land-night", 2f),
    }

    enum class Screen(val state: StartupUiState, val status: PreviewLoadStatus) {
        Empty(StartupUiState.ContentNotInstalled, PreviewLoadStatus.Idle),
        Importing(StartupUiState.ContentNotInstalled, PreviewLoadStatus.Loading),
        Ready(StartupUiState.Ready("0.0.0-example", mapAvailable = false), PreviewLoadStatus.Loaded),
        Failed(StartupUiState.Failed(StartupFailure.NeedsRepair), PreviewLoadStatus.Failed),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun cases(): List<Array<Any>> = Device.entries.flatMap { device ->
            Screen.entries.map { screen -> arrayOf<Any>(device, screen) }
        }
    }
}
