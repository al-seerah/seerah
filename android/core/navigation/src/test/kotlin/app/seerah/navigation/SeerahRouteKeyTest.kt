package app.seerah.navigation

import androidx.navigation3.runtime.NavKey
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.serialization.json.Json
import org.junit.Test

class SeerahRouteKeyTest {
    private val json = Json { serializersModule = SeerahNavigationSerializersModule }

    private val allKeys = listOf(
        SeerahRouteKey.IndexKey,
        SeerahRouteKey.EventKey("example-first-event"),
        SeerahRouteKey.EventReaderKey("example-first-event"),
        SeerahRouteKey.SituationKey("example-first-event", "example-situation"),
        SeerahRouteKey.PlaceKey("example-port"),
        SeerahRouteKey.SourceKey("example-text"),
        SeerahRouteKey.YearKey(continuousYear = -1),
        SeerahRouteKey.SettingsKey,
        SeerahRouteKey.UpdatesKey,
        SeerahRouteKey.SourcesAndEditionsKey,
        SeerahRouteKey.PrivacyKey,
        SeerahRouteKey.FeedbackKey,
        SeerahRouteKey.TextSettingsKey,
    )

    @Test
    fun allRouteKeys_roundTripPolymorphicallyAsNavKeyAndSeerahRouteKey() {
        for (key in allKeys) {
            val encodedAsNavKey = json.encodeToString<NavKey>(key)
            val decodedFromNavKey = json.decodeFromString<NavKey>(encodedAsNavKey)
            assertEquals(key, decodedFromNavKey)

            val encodedAsRouteKey = json.encodeToString<SeerahRouteKey>(key)
            val decodedFromRouteKey = json.decodeFromString<SeerahRouteKey>(encodedAsRouteKey)
            assertEquals(key, decodedFromRouteKey)
        }
    }

    @Test
    fun blankIdentifiers_areRejected() {
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.EventKey(" ") }
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.EventReaderKey(" ") }
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.SituationKey("", "sit") }
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.SituationKey("ev", " ") }
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.PlaceKey("") }
        assertFailsWith<IllegalArgumentException> { SeerahRouteKey.SourceKey("\t") }
    }
}
