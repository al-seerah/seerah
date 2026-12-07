package app.seerah.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahIcon
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahReaderLoadingSkeleton
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToggleRow
import app.seerah.ui.toArabicIndicDigits

private val ONBOARDING_MAX_WIDTH = 480.dp

/** Connects [FirstLaunchViewModel] to [FirstLaunchScreen]. */
@Composable
fun FirstLaunchRoute(modifier: Modifier = Modifier, viewModel: FirstLaunchViewModel = hiltViewModel()) {
    val step by viewModel.step.collectAsStateWithLifecycle()
    val analyticsEnabled by viewModel.analyticsEnabled.collectAsStateWithLifecycle()
    FirstLaunchScreen(
        step = step,
        analyticsSupported = viewModel.analyticsSupported,
        analyticsEnabled = analyticsEnabled,
        onToggleAnalytics = viewModel::onSetAnalyticsEnabled,
        onStartSetup = viewModel::onStartSetup,
        onStartDownload = viewModel::onStartDownload,
        onResumeDownload = viewModel::onResumeDownload,
        onCancelDownload = viewModel::onCancelDownload,
        modifier = modifier,
    )
}

/**
 * Guided first-launch setup downloading both content and map packages before entering the app
 * (Penpot `Onboarding / Welcome`, `Download content`, `Downloading (option A · wait)`, and
 * `No connection on first download` per Owner Decisions D1 & D12, plus D2a analytics opt-in).
 */
@Composable
fun FirstLaunchScreen(
    step: FirstLaunchStep,
    analyticsSupported: Boolean,
    analyticsEnabled: Boolean,
    onToggleAnalytics: (Boolean) -> Unit,
    onStartSetup: () -> Unit,
    onStartDownload: (String) -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    val offerId = (step as? FirstLaunchStep.DownloadReady)?.offer?.id
    val requestDownloadWithPermission = rememberDownloadPermissionLauncher(
        onProceed = {
            offerId?.let(onStartDownload)
        },
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage)
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = ONBOARDING_MAX_WIDTH)
                .verticalScroll(rememberScrollState())
                .padding(spacing.s6),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (step) {
                FirstLaunchStep.Welcome -> {
                    SeerahIcon(SeerahIcons.Book, contentDescription = null, tint = colors.iconSecondary)
                    Text(
                        text = stringResource(R.string.onboarding_welcome_title),
                        style = typography.appTitle,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.onboarding_welcome_body),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_welcome_setup_note),
                        style = typography.supporting,
                        color = colors.textAccent,
                        textAlign = TextAlign.Center,
                    )
                    OnboardingAnalyticsConsentCard(
                        analyticsSupported = analyticsSupported,
                        analyticsEnabled = analyticsEnabled,
                        onToggleAnalytics = onToggleAnalytics,
                    )
                    SeerahPrimaryButton(
                        label = stringResource(R.string.onboarding_start_action),
                        onClick = onStartSetup,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                FirstLaunchStep.Checking -> {
                    SeerahReaderLoadingSkeleton(
                        contentDescription = stringResource(R.string.onboarding_checking_body),
                    )
                    Text(
                        text = stringResource(R.string.onboarding_checking_body),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }

                is FirstLaunchStep.DownloadReady -> {
                    SeerahIcon(SeerahIcons.Download, contentDescription = null, tint = colors.iconSecondary)
                    Text(
                        text = stringResource(R.string.onboarding_download_title),
                        style = typography.headline,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.onboarding_download_body),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    SettingsCard {
                        step.offer.packages.filter {
                            it.availability == SettingsOfferAvailability.AVAILABLE
                        }.forEach { pkg ->
                            Text(
                                text = "${packageKindLabel(pkg.kind)} · ${
                                    formatArabicFileSize(context, pkg.archiveBytes)
                                }",
                                style = typography.bodySmall,
                                color = colors.textPrimary,
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.updates_total_size,
                                formatArabicFileSize(context, step.offer.totalDownloadBytes),
                            ),
                            style = typography.label,
                            color = colors.textAccent,
                        )
                    }
                    OnboardingAnalyticsConsentCard(
                        analyticsSupported = analyticsSupported,
                        analyticsEnabled = analyticsEnabled,
                        onToggleAnalytics = onToggleAnalytics,
                    )
                    SeerahPrimaryButton(
                        label = stringResource(R.string.onboarding_download_action),
                        onClick = requestDownloadWithPermission,
                        icon = SeerahIcons.Download,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is FirstLaunchStep.Transferring -> {
                    TransferStatusCard(
                        status = step.status,
                        context = context,
                        onResume = onResumeDownload,
                        onCancel = onCancelDownload,
                        onRecheck = onStartSetup,
                    )
                }

                is FirstLaunchStep.NoConnection -> {
                    SeerahIcon(SeerahIcons.Info, contentDescription = null, tint = colors.iconSecondary)
                    Text(
                        text = stringResource(R.string.onboarding_no_connection_title),
                        style = typography.headline,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.onboarding_no_connection_body),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = checkFailureMessage(step.reason),
                        style = typography.supporting,
                        color = colors.textAccent,
                        textAlign = TextAlign.Center,
                    )
                    SeerahPrimaryButton(
                        label = stringResource(R.string.updates_retry_action),
                        onClick = onStartSetup,
                        icon = SeerahIcons.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                FirstLaunchStep.EmptyChannel -> {
                    SeerahIcon(SeerahIcons.Info, contentDescription = null, tint = colors.iconSecondary)
                    Text(
                        text = stringResource(R.string.onboarding_empty_channel_title),
                        style = typography.headline,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.onboarding_empty_channel_body),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    SeerahSecondaryButton(
                        label = stringResource(R.string.updates_retry_action),
                        onClick = onStartSetup,
                        icon = SeerahIcons.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                is FirstLaunchStep.NeedsAppUpdate -> {
                    SeerahIcon(SeerahIcons.Info, contentDescription = null, tint = colors.iconSecondary)
                    Text(
                        text = stringResource(R.string.updates_needs_app_update_title),
                        style = typography.headline,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(
                            R.string.updates_needs_app_update_body,
                            step.requiredAppVersion.toArabicIndicDigits(),
                        ),
                        style = typography.body,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    SeerahPrimaryButton(
                        label = stringResource(R.string.updates_open_store_action),
                        onClick = { openPlayStoreForApp(context) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingAnalyticsConsentCard(
    analyticsSupported: Boolean,
    analyticsEnabled: Boolean,
    onToggleAnalytics: (Boolean) -> Unit,
) {
    if (analyticsSupported) {
        SettingsCard {
            SeerahToggleRow(
                title = stringResource(R.string.privacy_analytics_toggle_label),
                checked = analyticsEnabled,
                onCheckedChange = onToggleAnalytics,
            )
            Text(
                text = stringResource(R.string.onboarding_analytics_consent_summary),
                style = SeerahTheme.typography.supporting,
                color = SeerahTheme.colors.textSecondary,
            )
        }
    } else {
        SeerahInfoBanner(message = stringResource(R.string.privacy_analytics_unsupported_notice))
    }
}
