package app.seerah.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahListRow
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme
import app.seerah.ui.formatArabicFileSize
import app.seerah.ui.toArabicIndicDigits
import app.seerah.userdata.ReaderTextSize

/** Connects [SettingsViewModel] to [SettingsScreen]. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenTextSettings: () -> Unit,
    onOpenSourcesAndEditions: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenFeedback: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        onBack = onBack,
        onOpenUpdates = onOpenUpdates,
        onOpenTextSettings = onOpenTextSettings,
        onOpenSourcesAndEditions = onOpenSourcesAndEditions,
        onOpenPrivacy = onOpenPrivacy,
        onOpenFeedback = onOpenFeedback,
        modifier = modifier,
    )
}

/** Root settings screen (Penpot `Settings`) with updates, text size, sources, privacy, feedback, and notices. */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onOpenUpdates: () -> Unit,
    onOpenTextSettings: () -> Unit,
    onOpenSourcesAndEditions: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    val updatesSubtitle = when {
        !state.updatesSupported -> stringResource(R.string.settings_row_updates_preview_subtitle)

        state.updateSnapshot.offer?.packages?.any {
            it.availability == SettingsOfferAvailability.AVAILABLE
        } == true -> stringResource(
            R.string.settings_row_updates_available_subtitle,
            formatArabicFileSize(state.updateSnapshot.offer.totalDownloadBytes),
        )

        state.installedContentPackageVersion != null -> stringResource(
            R.string.settings_row_updates_uptodate_subtitle,
            state.installedContentPackageVersion.toArabicIndicDigits(),
        )

        else -> null
    }

    val textSizeLabel = when (state.textSize) {
        ReaderTextSize.SMALL -> stringResource(R.string.settings_text_size_small)
        ReaderTextSize.MEDIUM -> stringResource(R.string.settings_text_size_medium)
        ReaderTextSize.LARGE -> stringResource(R.string.settings_text_size_large)
        ReaderTextSize.EXTRA_LARGE -> stringResource(R.string.settings_text_size_extra_large)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.settings_title),
            backDescription = stringResource(R.string.settings_back),
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Text(
                text = stringResource(R.string.settings_section_general),
                style = typography.label,
                color = colors.textAccent,
                modifier = Modifier.semantics { heading() },
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                SeerahListRow(
                    title = stringResource(R.string.settings_row_updates_title),
                    subtitle = updatesSubtitle,
                    leadingIcon = SeerahIcons.Download,
                    onClick = onOpenUpdates,
                )
                SeerahListRow(
                    title = stringResource(R.string.settings_row_text_size_title),
                    subtitle = textSizeLabel,
                    leadingIcon = SeerahIcons.TextSize,
                    onClick = onOpenTextSettings,
                )
                SeerahListRow(
                    title = stringResource(R.string.settings_row_sources_title),
                    subtitle = if (state.sources.isNotEmpty()) {
                        stringResource(R.string.settings_row_sources_subtitle, state.sources.size.toArabicIndicDigits())
                    } else {
                        null
                    },
                    leadingIcon = SeerahIcons.Book,
                    onClick = onOpenSourcesAndEditions,
                )
                val privacySubtitle = when {
                    !state.analyticsSupported -> stringResource(R.string.settings_row_privacy_subtitle_unsupported)
                    state.analyticsEnabled -> stringResource(R.string.settings_row_privacy_subtitle_enabled)
                    else -> stringResource(R.string.settings_row_privacy_subtitle_disabled)
                }
                SeerahListRow(
                    title = stringResource(R.string.settings_row_privacy_title),
                    subtitle = privacySubtitle,
                    leadingIcon = SeerahIcons.Info,
                    onClick = onOpenPrivacy,
                )
                if (state.feedbackSupported) {
                    SeerahListRow(
                        title = stringResource(R.string.settings_row_feedback_title),
                        subtitle = stringResource(R.string.settings_row_feedback_subtitle),
                        leadingIcon = SeerahIcons.Feedback,
                        onClick = onOpenFeedback,
                    )
                }
            }

            HorizontalDivider(thickness = SeerahTheme.borderWidths.hairline, color = colors.borderSubtle)

            Text(
                text = stringResource(R.string.settings_section_notices),
                style = typography.label,
                color = colors.textAccent,
                modifier = Modifier.semantics { heading() },
            )

            SettingsCard {
                Text(
                    text = stringResource(R.string.settings_notices_map_credits_heading),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                if (state.mapCredits.isNotEmpty()) {
                    state.mapCredits.forEach { credit ->
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.s1)) {
                            Text(
                                text = credit.source,
                                style = typography.label,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = credit.attribution,
                                style = typography.supporting,
                                color = colors.textSecondary,
                            )
                            credit.liability?.let { liability ->
                                Text(
                                    text = liability,
                                    style = typography.supporting,
                                    color = colors.textSecondary,
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.settings_notices_map_credits_fallback),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }

                HorizontalDivider(thickness = SeerahTheme.borderWidths.hairline, color = colors.borderSubtle)

                Text(
                    text = stringResource(R.string.settings_notices_oss_body),
                    style = typography.supporting,
                    color = colors.textSecondary,
                )

                Text(
                    text = stringResource(
                        R.string.settings_version_footer,
                        "\u2066${context.appVersionLabel()}\u2069",
                    ),
                    style = typography.supporting,
                    color = colors.textAccent,
                )
                state.contentVersion?.let { version ->
                    Text(
                        text = stringResource(R.string.settings_content_version_footer, "\u2066$version\u2069"),
                        style = typography.supporting,
                        color = colors.textSecondary,
                    )
                }
            }
        }
    }
}
