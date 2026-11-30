package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.LayoutDirection
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val SCREENSHOT_SDK = 36
private const val STANDARD_FONT_SCALE = 1f
private const val LARGE_FONT_SCALE = 2f

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ThemeScreenshotTest(private val device: Device, private val mode: Mode, private val fontScale: Float) {
    @Test
    fun colorSwatches() {
        capture("colors", systemMode = mode) {
            SeerahTheme {
                SpecimenCanvas {
                    assertEquals(mode.colors, SeerahTheme.colors)
                    assertEquals(SeerahTheme.colors.actionPrimaryBg, MaterialTheme.colorScheme.primary)
                    ColorSwatches(tablet = device == Device.TABLET)
                }
            }
        }
    }

    @Test
    fun typographySpecimen() {
        // Start the system in the opposite mode to exercise the explicit theme override.
        capture("typography", systemMode = if (mode == Mode.NIGHT) Mode.DAY else Mode.NIGHT) {
            SeerahTheme(isNight = mode == Mode.NIGHT) {
                SpecimenCanvas {
                    assertEquals(mode.colors, SeerahTheme.colors)
                    assertEquals(SeerahTheme.typography.body, MaterialTheme.typography.bodyMedium)
                    TypographySpecimen()
                }
            }
        }
    }

    private fun capture(specimen: String, systemMode: Mode, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${systemMode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
            }
            onRoot().captureRoboImage("${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-$specimen.png")
        }
    }

    @Composable
    private fun SpecimenCanvas(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        ) {
            content()
        }
    }

    enum class Device(val qualifiers: String) {
        PHONE("w430dp-h932dp-port"),
        TABLET("w1194dp-h834dp-land"),
    }

    enum class Mode(val qualifier: String, val colors: SeerahColors) {
        DAY("notnight", SeerahColorTokens.day),
        NIGHT("night", SeerahColorTokens.night),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}")
        fun cases(): List<Array<Any>> = buildList {
            for (device in Device.entries) {
                for (mode in Mode.entries) {
                    for (scale in listOf(STANDARD_FONT_SCALE, LARGE_FONT_SCALE)) {
                        add(arrayOf(device, mode, scale))
                    }
                }
            }
        }
    }
}
