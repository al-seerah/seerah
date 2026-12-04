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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme

/** Route wrapper for [PrivacyScreen]. */
@Composable
fun PrivacyRoute(onBack: () -> Unit, modifier: Modifier = Modifier) {
    PrivacyScreen(onBack = onBack, modifier = modifier)
}

/** Explains local-only data storage, zero analytics/tracking (D5), and update-host IP/time visibility (ADR 0008). */
@Composable
fun PrivacyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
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
            PrivacySectionCard(
                title = stringResource(R.string.privacy_offline_heading),
                body = stringResource(R.string.privacy_offline_body),
            )
            PrivacySectionCard(
                title = stringResource(R.string.privacy_no_tracking_heading),
                body = stringResource(R.string.privacy_no_tracking_body),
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
