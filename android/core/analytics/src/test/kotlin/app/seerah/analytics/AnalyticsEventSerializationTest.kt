package app.seerah.analytics

import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import org.junit.Test

class AnalyticsEventSerializationTest {
    @Test
    fun encodesAllEightAllowedEventPayloadsWithSnakeCaseAndExplicitNulls() {
        val cases = listOf(
            AnalyticsEvent.SessionStarted(AnalyticsMode.STORY) to
                """{"mode":"story"}""",
            AnalyticsEvent.SessionEnded(exploreSeconds = 120, storySeconds = 45) to
                """{"explore_seconds":120,"story_seconds":45}""",
            AnalyticsEvent.EventOpened("taif") to
                """{"event_id":"taif"}""",
            AnalyticsEvent.SituationOpened("hijra", "cave_thawr", AnalyticsMode.EXPLORE) to
                """{"event_id":"hijra","situation_id":"cave_thawr","mode":"explore"}""",
            AnalyticsEvent.StoryStarted("hijra_main", resumed = true) to
                """{"story_id":"hijra_main","resumed":true}""",
            AnalyticsEvent.StoryStepViewed("hijra_main", stepIndex = 1, totalSteps = 4, isLastStep = false) to
                """{"story_id":"hijra_main","step_index":1,"total_steps":4,"is_last_step":false}""",
            AnalyticsEvent.EventCompleted("badr") to
                """{"event_id":"badr"}""",
            AnalyticsEvent.TextDetailOpened(
                kind = TextDetailKind.FULL_NARRATION,
                eventId = "taif",
                situationId = null,
                textId = "ibn_hisham_1",
            ) to """{"kind":"full_narration","event_id":"taif","situation_id":null,"text_id":"ibn_hisham_1"}""",
        )

        for ((event, expectedJson) in cases) {
            val encoded = event.encodePayloadJson()
            assertEquals(Json.parseToJsonElement(expectedJson), Json.parseToJsonElement(encoded))
        }

        val detailObj = Json.parseToJsonElement(
            AnalyticsEvent.TextDetailOpened(
                kind = TextDetailKind.EXPLANATION,
                eventId = "taif",
                situationId = null,
                textId = "bukhari_1",
            ).encodePayloadJson(),
        ).jsonObject
        assertEquals(JsonNull, detailObj["situation_id"])
    }
}
