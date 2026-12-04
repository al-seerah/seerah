package app.seerah.di

import app.seerah.BuildConfig
import app.seerah.update.UpdateChannel
import app.seerah.update.UpdateConfig
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.Test

private const val TEST_INDEX_URL = "https://seerah-updates.pages.dev/v1/test/"
private const val STABLE_INDEX_URL = "https://seerah-updates.pages.dev/v1/stable/"

class UpdateConfigModuleTest {
    @Test
    fun theBuildType_selectsTheIndexAndChannel() {
        val expected = if (BuildConfig.DEBUG) {
            UpdateConfig(TEST_INDEX_URL, UpdateChannel.TEST)
        } else {
            // Release, and the benchmark build type that copies it, read the stable channel.
            UpdateConfig(STABLE_INDEX_URL, UpdateChannel.STABLE)
        }

        assertEquals(expected, UpdateConfigModule.provideUpdateConfig())
    }

    @Test
    fun theApplicationId_carriesTestSuffixOnlyInDebugBuildType() {
        if (BuildConfig.DEBUG) {
            assertEquals("app.seerah.test", BuildConfig.APPLICATION_ID)
        } else {
            assertTrue(
                BuildConfig.APPLICATION_ID == "app.seerah" || BuildConfig.APPLICATION_ID == "app.seerah.benchmark",
                BuildConfig.APPLICATION_ID,
            )
        }
    }

    @Test
    fun theIndexDirectory_isHttpsAndEndsWithASlash() {
        val url = UpdateConfigModule.provideUpdateConfig().indexBaseUrl

        assertTrue(url.startsWith("https://"), url)
        assertTrue(url.endsWith("/"), url)
    }

    @Test
    fun theConfig_followsTheTwoBuildFields() {
        assertEquals(UpdateConfig(TEST_INDEX_URL, UpdateChannel.TEST), updateConfigFor(TEST_INDEX_URL, "TEST"))
        assertEquals(UpdateConfig(STABLE_INDEX_URL, UpdateChannel.STABLE), updateConfigFor(STABLE_INDEX_URL, "STABLE"))
    }

    @Test
    fun anUnknownChannelName_failsTheBuild() {
        assertFailsWith<IllegalArgumentException> { updateConfigFor(STABLE_INDEX_URL, "BETA") }
    }
}
