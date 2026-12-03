package app.seerah.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.model.SourceCitation
import app.seerah.model.SourceKind
import app.seerah.model.SourceWork
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SourceCitationFormatterTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun formatSourceCitation_combinesWorkEditionAndArabicIndicLocator() {
        val work = SourceWork(
            id = "src-synthetic",
            kind = SourceKind.SEERAH_BOOK,
            work = "كتاب للمعاينة",
            edition = "طبعة أولى",
        )
        val citation = SourceCitation(sourceWorkId = "src-synthetic", locator = "ج ٢ ص ١٤٥ / 42")

        assertEquals(
            "كتاب للمعاينة · ج ٢ ص ١٤٥ / ٤٢",
            formatSourceCitation(context, citation, work, includeEdition = false),
        )
        assertEquals(
            "كتاب للمعاينة (طبعة أولى) · ج ٢ ص ١٤٥ / ٤٢",
            formatSourceCitation(context, citation, work, includeEdition = true),
        )
        assertEquals(
            "src-synthetic · ج ٢ ص ١٤٥ / ٤٢",
            formatSourceCitation(context, citation, work = null),
        )
    }
}
