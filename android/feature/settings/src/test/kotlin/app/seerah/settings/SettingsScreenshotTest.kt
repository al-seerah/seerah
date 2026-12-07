package app.seerah.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import app.seerah.content.PackageKind
import app.seerah.designsystem.SeerahTheme
import app.seerah.testing.exampleMapMetadata
import app.seerah.testing.exampleRichExplorationCorpus
import app.seerah.userdata.ReaderTextSize
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

internal const val SETTINGS_SCREENSHOT_SDK = 36

/**
 * Screenshot baselines for every Phase 5 Settings, Updates, Sources, Privacy, and First-Launch
 * screen in RTL, Day/Night, Phone/Tablet, and 1.0x/2.0x accessibility font scale.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [SETTINGS_SCREENSHOT_SDK])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
class SettingsScreenshotTest(
    private val device: Device,
    private val mode: Mode,
    private val fontScale: Float,
    private val screen: Screen,
) {
    @Test
    fun captureSettingsScreen() {
        RuntimeEnvironment.setQualifiers("ar-rEG-ldrtl-${device.qualifiers}-${mode.qualifier}-mdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val baseline = "${device.name.lowercase()}-${mode.name.lowercase()}-$fontScale-${screen.name.lowercase()}"

        runComposeUiTest {
            setContent {
                assertEquals(fontScale, LocalDensity.current.fontScale)
                SeerahTheme {
                    Box(Modifier.fillMaxSize()) {
                        RenderScreen(screen)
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
        Settings,
        UpdatesAvailable,
        UpdatesDownloading,
        UpdatesVerifying,
        UpdatesDone,
        UpdatesPaused,
        UpdatesNotEnoughSpace,
        SourcesAndEditions,
        Privacy,
        FeedbackEmpty,
        FeedbackReady,
        FeedbackSending,
        FeedbackSent,
        FeedbackFailed,
        OnboardingWelcome,
        OnboardingDownload,
        OnboardingDownloading,
        OnboardingNoConnection,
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

@androidx.compose.runtime.Composable
private fun RenderScreen(screen: SettingsScreenshotTest.Screen) {
    val corpus = exampleRichExplorationCorpus()
    val sampleOffer = SettingsUpdateOffer(
        id = "offer-v2",
        packages = listOf(
            SettingsPackageOffer(
                kind = PackageKind.CONTENT,
                availability = SettingsOfferAvailability.AVAILABLE,
                installedVersion = 1,
                availableVersion = 2,
                requiredAppVersion = 1,
                archiveBytes = 12_500_000L,
            ),
            SettingsPackageOffer(
                kind = PackageKind.MAP,
                availability = SettingsOfferAvailability.AVAILABLE,
                installedVersion = 1,
                availableVersion = 2,
                requiredAppVersion = 1,
                archiveBytes = 94_000_000L,
            ),
        ),
        totalDownloadBytes = 106_500_000L,
    )
    val baseSettings = SettingsUiState(
        contentVersion = "0.0.0-example",
        installedContentPackageVersion = 1,
        installedMapPackageVersion = 1,
        textSize = ReaderTextSize.LARGE,
        sources = corpus.sources.values.sortedBy { it.kind.ordinal },
        mapCredits = exampleMapMetadata().credits,
        updatesSupported = true,
        updateSnapshot = SettingsUpdateSnapshot(offer = sampleOffer),
        analyticsSupported = true,
        analyticsEnabled = false,
        feedbackSupported = true,
    )

    when (screen) {
        SettingsScreenshotTest.Screen.Settings -> SettingsScreen(
            state = baseSettings,
            onBack = {},
            onOpenUpdates = {},
            onOpenTextSettings = {},
            onOpenSourcesAndEditions = {},
            onOpenPrivacy = {},
            onOpenFeedback = {},
        )

        SettingsScreenshotTest.Screen.UpdatesAvailable -> UpdatesScreen(
            state = baseSettings,
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.UpdatesDownloading -> UpdatesScreen(
            state = baseSettings.copy(
                updateSnapshot = baseSettings.updateSnapshot.copy(
                    transfer = SettingsTransferStatus.Downloading(
                        transferredBytes = 42_600_000L,
                        totalBytes = 106_500_000L,
                    ),
                ),
            ),
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.UpdatesVerifying -> UpdatesScreen(
            state = baseSettings.copy(
                updateSnapshot = baseSettings.updateSnapshot.copy(
                    transfer = SettingsTransferStatus.Installing(PackageKind.MAP),
                ),
            ),
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.UpdatesDone -> UpdatesScreen(
            state = baseSettings.copy(
                updateSnapshot = baseSettings.updateSnapshot.copy(
                    offer = null,
                    transfer = SettingsTransferStatus.Complete,
                ),
            ),
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.UpdatesPaused -> UpdatesScreen(
            state = baseSettings.copy(
                updateSnapshot = baseSettings.updateSnapshot.copy(
                    transfer = SettingsTransferStatus.Paused(
                        reason = SettingsTransferFailure.NETWORK,
                        canResume = true,
                    ),
                ),
            ),
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.UpdatesNotEnoughSpace -> UpdatesScreen(
            state = baseSettings.copy(
                updateSnapshot = baseSettings.updateSnapshot.copy(
                    transfer = SettingsTransferStatus.Paused(
                        reason = SettingsTransferFailure.STORAGE,
                        canResume = true,
                        neededBytes = 150_000_000L,
                    ),
                ),
            ),
            onBack = {},
            onCheckNow = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.SourcesAndEditions -> SourcesAndEditionsScreen(
            sources = baseSettings.sources,
            onBack = {},
        )

        SettingsScreenshotTest.Screen.Privacy -> PrivacyScreen(
            state = PrivacyUiState(analyticsSupported = true, analyticsEnabled = false),
            onToggleAnalytics = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.FeedbackEmpty -> FeedbackScreen(
            state = FeedbackUiState(isSupported = true, phase = FeedbackPhase.Editing),
            messageFieldState = rememberTextFieldState(),
            onSelectCategory = {},
            onSubmit = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.FeedbackReady -> FeedbackScreen(
            state = FeedbackUiState(
                isSupported = true,
                category = FeedbackCategory.SUGGESTION,
                message = "نقترح إضافة عرض مبسّط لخط سير الغزوة على الخريطة.",
                codePointCount = 50,
                phase = FeedbackPhase.Editing,
            ),
            messageFieldState = rememberTextFieldState("نقترح إضافة عرض مبسّط لخط سير الغزوة على الخريطة."),
            onSelectCategory = {},
            onSubmit = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.FeedbackSending -> FeedbackScreen(
            state = FeedbackUiState(
                isSupported = true,
                category = FeedbackCategory.ISSUE,
                message = "هناك ملاحظة حول موضع أحد الأعلام في مشهد الطائف.",
                codePointCount = 50,
                phase = FeedbackPhase.Sending,
            ),
            messageFieldState = rememberTextFieldState("هناك ملاحظة حول موضع أحد الأعلام في مشهد الطائف."),
            onSelectCategory = {},
            onSubmit = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.FeedbackSent -> FeedbackScreen(
            state = FeedbackUiState(isSupported = true, phase = FeedbackPhase.Sent),
            messageFieldState = rememberTextFieldState(),
            onSelectCategory = {},
            onSubmit = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.FeedbackFailed -> FeedbackScreen(
            state = FeedbackUiState(
                isSupported = true,
                category = FeedbackCategory.ISSUE,
                message = "لم أتمكّن من فتح تفاصيل المصدر الثاني في حدث الهجرة.",
                codePointCount = 53,
                phase = FeedbackPhase.Failed(FeedbackFailureKind.NETWORK),
            ),
            messageFieldState = rememberTextFieldState("لم أتمكّن من فتح تفاصيل المصدر الثاني في حدث الهجرة."),
            onSelectCategory = {},
            onSubmit = {},
            onBack = {},
        )

        SettingsScreenshotTest.Screen.OnboardingWelcome -> FirstLaunchScreen(
            step = FirstLaunchStep.Welcome,
            analyticsSupported = true,
            analyticsEnabled = false,
            onToggleAnalytics = {},
            onStartSetup = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.OnboardingDownload -> FirstLaunchScreen(
            step = FirstLaunchStep.DownloadReady(sampleOffer),
            analyticsSupported = true,
            analyticsEnabled = true,
            onToggleAnalytics = {},
            onStartSetup = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.OnboardingDownloading -> FirstLaunchScreen(
            step = FirstLaunchStep.Transferring(
                SettingsTransferStatus.Downloading(42_600_000L, 106_500_000L),
            ),
            analyticsSupported = true,
            analyticsEnabled = false,
            onToggleAnalytics = {},
            onStartSetup = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )

        SettingsScreenshotTest.Screen.OnboardingNoConnection -> FirstLaunchScreen(
            step = FirstLaunchStep.NoConnection(SettingsCheckFailure.NETWORK),
            analyticsSupported = true,
            analyticsEnabled = false,
            onToggleAnalytics = {},
            onStartSetup = {},
            onStartDownload = {},
            onResumeDownload = {},
            onCancelDownload = {},
        )
    }
}
