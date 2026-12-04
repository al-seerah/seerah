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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.seerah.designsystem.SeerahSheetHeader
import app.seerah.designsystem.SeerahTheme
import app.seerah.model.ContentText
import app.seerah.model.SourceKind
import app.seerah.model.SourceWork
import app.seerah.model.TextKind
import app.seerah.ui.toArabicIndicDigits

/**
 * Sheet displaying complete bibliography metadata for a narration or Quran verse
 * (Penpot `Reading / Narration source sheet` and `Reading / Verse source sheet`).
 */
@Composable
fun SourceDetailSheet(
    text: ContentText?,
    sourceWork: SourceWork?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography
    val sheetTitle = if (text?.kind == TextKind.QURAN) {
        stringResource(R.string.reader_source_verse_title)
    } else {
        stringResource(R.string.reader_source_narration_title)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SeerahSheetHeader(
            title = sheetTitle,
            closeDescription = stringResource(R.string.reader_close),
            onClose = onClose,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
        ) {
            val citation = text?.source
            if (citation == null) {
                Text(
                    text = stringResource(R.string.reader_source_missing),
                    style = typography.body,
                    color = colors.textSecondary,
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SeerahTheme.radius.md),
                    color = colors.surfaceSunken,
                    border = BorderStroke(SeerahTheme.borderWidths.hairline, colors.borderSubtle),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(spacing.s4),
                        verticalArrangement = Arrangement.spacedBy(spacing.s3),
                    ) {
                        SourceField(
                            label = stringResource(R.string.reader_source_work_label),
                            value = sourceWork?.work ?: citation.sourceWorkId,
                        )
                        SourceField(
                            label = stringResource(R.string.reader_source_locator_label),
                            value = citation.locator.toArabicIndicDigits(),
                        )
                        sourceWork?.edition?.let { edition ->
                            SourceField(
                                label = stringResource(R.string.reader_source_edition_label),
                                value = edition,
                            )
                        }
                        sourceWork?.kind?.let { kind ->
                            SourceField(
                                label = stringResource(R.string.reader_source_kind_label),
                                value = stringResource(kind.labelRes()),
                            )
                        }
                        val url = citation.url ?: sourceWork?.url
                        if (!url.isNullOrBlank()) {
                            SourceField(
                                label = stringResource(R.string.reader_source_link_label),
                                value = url,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(spacing.s4))
        }
    }
}

@Composable
private fun SourceField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(SeerahTheme.spacing.s1)) {
        Text(
            text = label,
            style = SeerahTheme.typography.supporting,
            color = SeerahTheme.colors.textSecondary,
        )
        Text(
            text = value,
            style = SeerahTheme.typography.label,
            color = SeerahTheme.colors.textPrimary,
        )
    }
}

private fun SourceKind.labelRes(): Int = when (this) {
    SourceKind.QURAN -> R.string.reader_source_kind_quran
    SourceKind.HADITH -> R.string.reader_source_kind_hadith
    SourceKind.SEERAH_BOOK -> R.string.reader_source_kind_seerah
    SourceKind.ATLAS -> R.string.reader_source_kind_atlas
    SourceKind.SHAMAIL -> R.string.reader_source_kind_shamail
    SourceKind.COMMENTARY -> R.string.reader_source_kind_commentary
}
