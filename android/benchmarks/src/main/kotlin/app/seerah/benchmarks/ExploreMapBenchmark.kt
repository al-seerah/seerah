package app.seerah.benchmarks

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TARGET_PACKAGE = "app.seerah"
private const val ITERATIONS = 5
private const val GESTURE_MARGIN_DIVISOR = 4
private const val PAN_STEPS = 25
private const val NO_CONTENT_TITLE = "لا يوجد محتوى"

/**
 * Explore screen Macrobenchmark measuring UI + MapLibre frame timings during idle render and pan gestures.
 * Expects content and map packages installed on the test device for full explore map interaction.
 */
@RunWith(AndroidJUnit4::class)
class ExploreMapBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun panExploreMapPartial() {
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            iterations = ITERATIONS,
            startupMode = StartupMode.WARM,
            compilationMode = CompilationMode.Partial(),
            setupBlock = {
                pressHome()
                startActivityAndWait()
                device.waitForIdle()
                assumeFalse(
                    "Signed content package must be installed in app.seerah to measure Explore map frames.",
                    device.hasObject(By.text(NO_CONTENT_TITLE)),
                )
            },
        ) {
            device.waitForIdle()
            val w = device.displayWidth
            val h = device.displayHeight
            val margin = w / GESTURE_MARGIN_DIVISOR
            device.swipe(w - margin, h / 2, margin, h / 2, PAN_STEPS)
            device.waitForIdle()
            device.swipe(margin, h / 2, w - margin, h / 2, PAN_STEPS)
            device.waitForIdle()
        }
    }
}
