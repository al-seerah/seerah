package app.seerah.event

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.seerah.testing.exampleRichEventDetail
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShareAndCopyFormatterTest {
    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun formatForSharing_alwaysIncludesSourceWithEditionForNarrationsAndVerses() {
        val detail = exampleRichEventDetail()
        val verse = detail.texts.first { it.id == "example-verse-1" }
        val excerpt = detail.texts.first { it.id == "example-excerpt-1" }
        val editorial = detail.texts.first { it.id == "example-editorial-2" }

        val formatted = ShareAndCopyFormatter.formatForSharing(
            context = context,
            heading = detail.event.title,
            texts = listOf(verse, excerpt, editorial),
            sources = detail.sources,
            expandedExplanationIds = emptySet(),
        )

        assertTrue(formatted.contains(detail.event.title))
        assertTrue(formatted.contains(verse.body))
        assertTrue(formatted.contains(excerpt.body))
        assertTrue(formatted.contains(editorial.body))

        val quranWork = detail.sources.getValue("example-quran")
        val bookWork = detail.sources.getValue("example-book")
        assertTrue(formatted.contains(quranWork.work))
        assertTrue(formatted.contains(bookWork.work))
        assertTrue(formatted.contains(bookWork.edition!!))

        // Unexpanded explanation and its commentary citation stay omitted until requested.
        assertFalse(formatted.contains(excerpt.explanation!!))
    }

    @Test
    fun formatForSharing_includesExpandedExplanationAndExplanationSourceWhenRequested() {
        val detail = exampleRichEventDetail()
        val fullNarration = detail.texts.first { it.id == "example-narration-full" }

        val formatted = ShareAndCopyFormatter.formatForSharing(
            context = context,
            heading = detail.event.title,
            texts = listOf(fullNarration),
            sources = detail.sources,
            expandedExplanationIds = setOf(fullNarration.id),
        )

        assertTrue(formatted.contains(fullNarration.body))
        assertTrue(formatted.contains(fullNarration.explanation!!))
        assertTrue(formatted.contains(detail.sources.getValue("example-sharh").work))
    }
}
