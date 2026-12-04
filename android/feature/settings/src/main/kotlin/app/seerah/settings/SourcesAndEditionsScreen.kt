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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahTheme
import app.seerah.model.SourceKind
import app.seerah.model.SourceWork

/** Connects [SettingsViewModel] to [SourcesAndEditionsScreen]. */
@Composable
fun SourcesAndEditionsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SourcesAndEditionsScreen(sources = state.sources, onBack = onBack, modifier = modifier)
}

/** Displays all bibliography works and editions bundled in the active content package. */
@Composable
fun SourcesAndEditionsScreen(sources: List<SourceWork>, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.sources_title),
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
            if (sources.isEmpty()) {
                SeerahInfoBanner(message = stringResource(R.string.sources_empty))
            } else {
                sources.forEach { work ->
                    SettingsCard {
                        Text(
                            text = sourceKindLabel(work.kind),
                            style = typography.label,
                            color = colors.textAccent,
                        )
                        Text(
                            text = work.work,
                            style = typography.subtitle,
                            color = colors.textPrimary,
                        )
                        work.edition?.let { edition ->
                            Text(
                                text = stringResource(R.string.sources_edition_label, edition),
                                style = typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        work.url?.let { url ->
                            Text(
                                text = url,
                                style = typography.supporting,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun sourceKindLabel(kind: SourceKind): String = when (kind) {
    SourceKind.QURAN -> stringResource(R.string.sources_kind_quran)
    SourceKind.HADITH -> stringResource(R.string.sources_kind_hadith)
    SourceKind.SEERAH_BOOK -> stringResource(R.string.sources_kind_seerah)
    SourceKind.ATLAS -> stringResource(R.string.sources_kind_atlas)
    SourceKind.SHAMAIL -> stringResource(R.string.sources_kind_shamail)
    SourceKind.COMMENTARY -> stringResource(R.string.sources_kind_commentary)
}
