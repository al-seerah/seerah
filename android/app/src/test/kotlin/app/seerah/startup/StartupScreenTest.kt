package app.seerah.startup

import android.text.format.Formatter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.R
import app.seerah.RightToLeft
import app.seerah.designsystem.SeerahTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment

private const val EXAMPLE_CONTENT_VERSION = "0.0.0-example"
private const val NEEDED_BYTES = 150L * 1024 * 1024

/** Checks what each startup screen says and that none of them offers an action that does not exist yet. */
@RunWith(AndroidJUnit4::class)
class StartupScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var state by mutableStateOf<StartupUiState>(StartupUiState.Loading)

    @Test
    fun readyScreen_showsTheTitleAndTheContentVersion_withoutAMapNotice() {
        show(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = true))

        composeRule.onNodeWithText(text(R.string.app_name)).assertIsDisplayed()
        composeRule.onNodeWithText(
            text(R.string.startup_content_version, EXAMPLE_CONTENT_VERSION.leftToRightIsolated()),
        ).assertIsDisplayed()
        composeRule.onAllNodesWithText(text(R.string.startup_map_unavailable)).assertCountEquals(0)
    }

    @Test
    fun readyScreen_withoutTheMap_showsTheNotice() {
        show(StartupUiState.Ready(EXAMPLE_CONTENT_VERSION, mapAvailable = false))

        composeRule.onNodeWithText(text(R.string.startup_map_unavailable)).assertIsDisplayed()
        composeRule.onNodeWithText(
            text(R.string.startup_content_version, EXAMPLE_CONTENT_VERSION.leftToRightIsolated()),
        ).assertIsDisplayed()
    }

    @Test
    fun noContentScreen_saysNoContentIsInstalled() {
        show(StartupUiState.ContentNotInstalled)

        composeRule.onNodeWithText(text(R.string.startup_no_content_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.startup_no_content_message)).assertIsDisplayed()
    }

    @Test
    fun notEnoughSpace_showsTheSizeNeeded_whenItIsKnown() {
        show(StartupUiState.Failed(StartupFailure.NotEnoughSpace(NEEDED_BYTES)))

        composeRule.onNodeWithText(text(R.string.startup_space_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.startup_space_needed, sizeText(NEEDED_BYTES))).assertIsDisplayed()
    }

    @Test
    fun notEnoughSpace_hidesTheSizeLine_whenItIsNotKnown() {
        show(StartupUiState.Failed(StartupFailure.NotEnoughSpace(requiredBytes = null)))

        val sizeLabel = text(R.string.startup_space_needed, "").trim()
        composeRule.onNodeWithText(text(R.string.startup_space_title)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.startup_space_message)).assertIsDisplayed()
        composeRule.onAllNodesWithText(sizeLabel, substring = true).assertCountEquals(0)
    }

    @Test
    fun failureScreens_sayWhatIsWrong_andOfferNoAction() {
        val titles = mapOf(
            StartupFailure.AppUpdateRequired to R.string.startup_app_update_title,
            StartupFailure.BuildDefect to R.string.startup_build_defect_title,
            StartupFailure.NotEnoughSpace(NEEDED_BYTES) to R.string.startup_space_title,
            StartupFailure.NeedsRepair to R.string.startup_repair_title,
        )
        show(StartupUiState.Loading)

        for ((failure, title) in titles) {
            state = StartupUiState.Failed(failure)
            composeRule.waitForIdle()

            composeRule.onNodeWithText(text(title)).assertIsDisplayed()
            composeRule.onAllNodes(hasClickAction()).assertCountEquals(0)
        }
    }

    @Test
    fun retryButton_isShownAndInvokedOnRecoverableFailuresWhenCallbackProvided() {
        var retried = 0
        composeRule.setContent {
            RightToLeft {
                SeerahTheme {
                    StartupScreen(
                        state = StartupUiState.Failed(StartupFailure.NeedsRepair),
                        onRetry = { retried++ },
                    )
                }
            }
        }
        composeRule.onNodeWithText(text(R.string.startup_retry_action)).performClick()
        kotlin.test.assertEquals(1, retried)
    }

    private fun show(initial: StartupUiState) {
        state = initial
        composeRule.setContent {
            RightToLeft {
                SeerahTheme {
                    StartupScreen(state)
                }
            }
        }
    }

    private fun text(id: Int, vararg args: Any): String = RuntimeEnvironment.getApplication().getString(id, *args)

    private fun sizeText(bytes: Long): String = Formatter.formatFileSize(RuntimeEnvironment.getApplication(), bytes)
}
