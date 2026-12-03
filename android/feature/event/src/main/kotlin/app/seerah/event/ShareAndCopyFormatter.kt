package app.seerah.event

import android.content.Context
import app.seerah.model.ContentText
import app.seerah.model.SourceWork
import app.seerah.model.TextKind
import app.seerah.ui.formatSourceCitation

/**
 * Formats reader texts for Clipboard copy and OS share sheets (Owner Decision D4):
 * every non-editorial text always carries its formatted source attribution.
 */
object ShareAndCopyFormatter {
    fun formatForSharing(
        context: Context,
        heading: String,
        texts: List<ContentText>,
        sources: Map<String, SourceWork>,
        expandedExplanationIds: Set<String> = emptySet(),
    ): String = buildString {
        append(heading.trim())
        texts.forEach { text ->
            append("\n\n")
            append(text.body.trim())
            val source = text.source
            if (text.kind != TextKind.EDITORIAL && source != null) {
                val work = sources[source.sourceWorkId]
                val citation = formatSourceCitation(context, source, work, includeEdition = true)
                append("\n")
                append(context.getString(R.string.reader_source_narration_title))
                append(": ")
                append(citation)
            }
            if (text.id in expandedExplanationIds && !text.explanation.isNullOrBlank()) {
                append("\n")
                append(text.explanation!!.trim())
                val expSource = text.explanationSource
                if (expSource != null) {
                    val work = sources[expSource.sourceWorkId]
                    val expCitation = formatSourceCitation(context, expSource, work, includeEdition = true)
                    append("\n")
                    append(context.getString(R.string.reader_explanation_source_prefix, expCitation))
                }
            }
        }
    }
}
