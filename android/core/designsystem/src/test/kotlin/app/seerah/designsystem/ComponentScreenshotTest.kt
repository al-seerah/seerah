package app.seerah.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import app.seerah.designsystem.ThemeScreenshotTest.Device
import app.seerah.designsystem.ThemeScreenshotTest.Mode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class ComponentScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val gallery: Gallery,
) {
    @Test
    fun gallery() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${gallery.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    SeerahTheme {
                        GalleryCanvas(gallery)
                    }
                }
            }
            onNodeWithTag(GALLERY_END_TAG).assertIsDisplayed()
            onRoot().captureRoboImage("$baseline.png")

            val pressTag = gallery.pressTag
            if (pressTag != null) {
                val target = onNodeWithTag(pressTag)
                target.performTouchInput { down(center) }
                onRoot().captureRoboImage("$baseline-pressed.png")
                target.performTouchInput { cancel() }
            }
            if (gallery == Gallery.Inputs) {
                onNodeWithTag(FIELD_FOCUS_TAG)
                    .performSemanticsAction(SemanticsActions.RequestFocus)
                    .assertIsFocused()
                onRoot().captureRoboImage("$baseline-focused.png")
            }
        }
    }

    enum class Gallery(val content: @Composable () -> Unit, val tablet: Boolean = false, val pressTag: String? = null) {
        Icons({ IconGallery() }),
        Buttons({ ButtonGallery() }, pressTag = BUTTON_PRESS_TAG),
        Rows({ RowGallery() }, pressTag = ROW_PRESS_TAG),
        Reader({ ReaderGallery() }),
        Bars({ BarGallery() }, tablet = true),
        Inputs({ InputGallery() }),
        CardsAndBanners({ CardGallery() }, tablet = true),
        Overlays({ OverlayGallery() }),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}-{2}-{3}")
        fun cases(): List<Array<Any>> = buildList {
            for ((device, mode, scale) in ThemeScreenshotTest.cases()) {
                for (gallery in Gallery.entries) {
                    if (device == Device.PHONE || gallery.tablet) add(arrayOf(device, mode, scale, gallery))
                }
            }
        }
    }
}

@Composable
private fun GalleryCanvas(gallery: ComponentScreenshotTest.Gallery) {
    // Bars carry their own horizontal insets. The other groups have room for their outlines and shadows.
    val spacing = SeerahTheme.spacing
    val inset = when (gallery) {
        ComponentScreenshotTest.Gallery.Bars -> Dp.Hairline
        ComponentScreenshotTest.Gallery.CardsAndBanners, ComponentScreenshotTest.Gallery.Buttons -> spacing.s5
        else -> spacing.s6
    }
    Box(Modifier.fillMaxSize().background(SeerahTheme.colors.surfacePage)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = inset, vertical = spacing.s5),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            gallery.content()
            Box(Modifier.fillMaxWidth().height(SeerahTheme.borderWidths.hairline).testTag(GALLERY_END_TAG))
        }
    }
}
