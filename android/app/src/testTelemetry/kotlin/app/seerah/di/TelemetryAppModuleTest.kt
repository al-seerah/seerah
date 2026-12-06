package app.seerah.di

import app.seerah.BuildConfig
import app.seerah.telemetry.TelemetryChannel
import app.seerah.telemetry.TelemetryEndpointConfig
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

private const val TEST_TELEMETRY_URL = "https://seerah-telemetry.seerah.workers.dev/v1/test/"
private const val STABLE_TELEMETRY_URL = "https://seerah-telemetry.seerah.workers.dev/v1/stable/"

class TelemetryAppModuleTest {
    @Test
    fun theBuildType_selectsTheEndpointAndChannel() {
        val expected = if (BuildConfig.DEBUG) {
            TelemetryEndpointConfig(
                TEST_TELEMETRY_URL,
                TelemetryChannel.TEST,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            )
        } else {
            TelemetryEndpointConfig(
                STABLE_TELEMETRY_URL,
                TelemetryChannel.STABLE,
                BuildConfig.VERSION_NAME,
                BuildConfig.VERSION_CODE,
            )
        }

        assertEquals(expected, TelemetryAppModule.provideTelemetryEndpointConfig())
    }

    @Test
    fun theEndpointUrl_isHttpsAndEndsWithASlash() {
        val url = TelemetryAppModule.provideTelemetryEndpointConfig().baseUrl

        assertTrue(url.startsWith("https://"), url)
        assertTrue(url.endsWith("/"), url)
    }

    @Test
    fun theConfig_followsTheBuildFieldsAndRejectsUnknownChannel() {
        assertEquals(
            TelemetryEndpointConfig(TEST_TELEMETRY_URL, TelemetryChannel.TEST, "1.0.0", 1),
            telemetryConfigFor(TEST_TELEMETRY_URL, "TEST", "1.0.0", 1),
        )
        assertEquals(
            TelemetryEndpointConfig(STABLE_TELEMETRY_URL, TelemetryChannel.STABLE, "1.0.0", 1),
            telemetryConfigFor(STABLE_TELEMETRY_URL, "STABLE", "1.0.0", 1),
        )
        assertFailsWith<IllegalArgumentException> {
            telemetryConfigFor(STABLE_TELEMETRY_URL, "DISABLED", "1.0.0", 1)
        }
    }
}
