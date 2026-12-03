package app.seerah.benchmarks

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val TARGET_PACKAGE = "app.seerah"
private const val GESTURE_MARGIN_DIVISOR = 4
private const val PAN_STEPS = 20

/**
 * Generates the startup + explore Baseline Profile merged into `:app` when run on a connected device
 * via `./gradlew :app:generateBaselineProfile`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(
            packageName = TARGET_PACKAGE,
            includeInStartupProfile = true,
            filterPredicate = { profileRule ->
                profileRule.contains("Lapp/seerah/") || profileRule.contains("Lorg/maplibre/")
            },
        ) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            val w = device.displayWidth
            val h = device.displayHeight
            val margin = w / GESTURE_MARGIN_DIVISOR
            device.swipe(w - margin, h / 2, margin, h / 2, PAN_STEPS)
            device.waitForIdle()
        }
    }
}
