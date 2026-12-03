package app.seerah.ui

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.seerah.designsystem.SeerahTheme
import app.seerah.model.SourceCitation
import app.seerah.model.SourceWork

/** Formats [citation] paired with optional [work] metadata into a readable Arabic attribution string. */
fun formatSourceCitation(
    context: Context,
    citation: SourceCitation,
    work: SourceWork?,
    includeEdition: Boolean = false,
): String {
    val workLabel = buildString {
        append(work?.work ?: citation.sourceWorkId)
        val edition = work?.edition
        if (includeEdition && !edition.isNullOrBlank()) {
            append(" (")
            append(edition)
            append(")")
        }
    }
    return context.getString(R.string.source_citation_full, workLabel, citation.locator.toArabicIndicDigits())
}

/** Displays a formatted source attribution in supporting typography. */
@Composable
fun SourceCitationText(
    citation: SourceCitation,
    modifier: Modifier = Modifier,
    work: SourceWork? = null,
    includeEdition: Boolean = false,
) {
    val label = formatSourceCitation(LocalContext.current, citation, work, includeEdition)
    Text(
        text = label,
        modifier = modifier,
        style = SeerahTheme.typography.supporting,
        color = SeerahTheme.colors.textSecondary,
    )
}
