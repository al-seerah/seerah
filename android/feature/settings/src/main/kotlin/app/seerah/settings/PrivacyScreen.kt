package app.seerah.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme
import app.seerah.designsystem.SeerahToggleRow

/** Connects [PrivacyViewModel] to [PrivacyScreen]. */
@Composable
fun PrivacyRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: PrivacyViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PrivacyScreen(
        state = state,
        onToggleAnalytics = viewModel::onSetAnalyticsEnabled,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Privacy and opt-in usage analytics screen (ADR 0010 D2a/D3a, Penpot `Settings / Privacy and analytics`):
 * exposes the opt-in toggle in signed telemetry builds, PRD §9 scope, never-collected invariants,
 * and ADR 0008 + ADR 0010 IP/timestamp disclosures.
 */
@Composable
fun PrivacyScreen(
    state: PrivacyUiState,
    onToggleAnalytics: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.privacy_title),
            backDescription = stringResource(R.string.settings_back),
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            if (state.analyticsSupported) {
                SettingsCard {
                    SeerahToggleRow(
                        title = stringResource(R.string.privacy_analytics_toggle_label),
                        checked = state.analyticsEnabled,
                        onCheckedChange = onToggleAnalytics,
                    )
                    Text(
                        text = stringResource(R.string.privacy_analytics_toggle_summary),
                        style = SeerahTheme.typography.supporting,
                        color = colors.textSecondary,
                    )
                }
            } else {
                SeerahInfoBanner(message = stringResource(R.string.privacy_analytics_unsupported_notice))
            }

            PrivacySectionCard(
                title = stringResource(R.string.privacy_what_measured_heading),
                body = stringResource(R.string.privacy_what_measured_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_never_collected_heading),
                body = stringResource(R.string.privacy_never_collected_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_local_data_heading),
                body = stringResource(R.string.privacy_local_data_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_updates_heading),
                body = stringResource(R.string.privacy_updates_body),
            )
        }
    }
}

@Composable
private fun PrivacySectionCard(title: String, body: String) {
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography
    SettingsCard {
        Text(
            text = title,
            style = typography.subtitle,
            color = colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = body,
            style = typography.body,
            color = colors.textSecondary,
        )
    }
}
