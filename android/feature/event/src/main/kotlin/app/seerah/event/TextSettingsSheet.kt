package app.seerah.event

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahTextSizeControl
import app.seerah.designsystem.SeerahTheme
import app.seerah.userdata.ReaderTextSize

/** Connects [TextSettingsViewModel] to [TextSettingsSheet]. */
@Composable
fun TextSettingsRoute(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TextSettingsViewModel = hiltViewModel(),
) {
    val selected by viewModel.selectedSize.collectAsStateWithLifecycle()
    TextSettingsSheet(
        selectedSize = selected,
        onSelectSize = viewModel::onSelectSize,
        onClose = onClose,
        modifier = modifier,
    )
}

/** Reader text-size selector sheet (Penpot `Reading / Text settings`). */
@Composable
fun TextSettingsSheet(
    selectedSize: ReaderTextSize,
    onSelectSize: (ReaderTextSize) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val optionDescriptions = listOf(
        stringResource(R.string.reader_text_settings_size_small),
        stringResource(R.string.reader_text_settings_size_medium),
        stringResource(R.string.reader_text_settings_size_large),
        stringResource(R.string.reader_text_settings_size_extra_large),
    )

    Column(modifier = modifier.fillMaxWidth()) {
        SeerahSheetHeader(
            title = stringResource(R.string.reader_text_settings_title),
            closeDescription = stringResource(R.string.reader_close),
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            Text(
                text = stringResource(R.string.reader_text_settings_size_label),
                style = typography.label,
                color = colors.textSecondary,
            )
            SeerahTextSizeControl(
                sample = stringResource(R.string.reader_text_settings_sample_glyph),
                optionDescriptions = optionDescriptions,
                selectedIndex = selectedSize.ordinal,
                onSelect = { index ->
                    ReaderTextSize.entries.getOrNull(index)?.let(onSelectSize)
                },
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(SeerahTheme.radius.md),
                color = colors.surfaceSunken,
                border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
            ) {
                Text(
                    text = stringResource(R.string.reader_text_settings_preview_sample),
                    style = typography.narration.copy(
                        fontSize = typography.narration.fontSize * selectedSize.scaleFactor,
                        lineHeight = typography.narration.lineHeight * selectedSize.scaleFactor,
                        letterSpacing = 0.sp,
                    ),
                    color = colors.textPrimary,
                    modifier = Modifier.padding(spacing.s4),
                )
            }
            SeerahPrimaryButton(
                label = stringResource(R.string.reader_text_settings_done),
                onClick = onClose,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(spacing.s3))
        }
    }
}
