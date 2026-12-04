package app.seerah.userdata

import androidx.datastore.core.Serializer
import app.seerah.model.CalendarAxis
import app.seerah.model.FollowAlongBookmark
import app.seerah.model.TimelinePoint
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object ExploreSessionSerializer : Serializer<ExploreSession> {
    override val defaultValue = ExploreSession()

    override suspend fun readFrom(input: InputStream): ExploreSession =
        parseVersionedJsonObject(input.readBytes()) { root ->
            root.requireFields("version", "time", "focus", "bookmark")
            ExploreSession(
                time = root.optionalObject("time")?.toTimelinePoint(),
                focus = root.optionalObject("focus")?.toFocus(),
                bookmark = root.optionalObject("bookmark")?.toBookmark(),
            )
        }

    override suspend fun writeTo(t: ExploreSession, output: OutputStream) {
        val root = buildJsonObject {
            put("version", CURRENT_USER_DATA_VERSION)
            t.time?.let { time ->
                put(
                    "time",
                    buildJsonObject {
                        put("axis", time.axis.wireName)
                        put("year", time.year)
                        time.month?.let { put("month", it) }
                        time.day?.let { put("day", it) }
                    },
                )
            }
            t.focus?.let { focus ->
                put(
                    "focus",
                    buildJsonObject {
                        put(
                            "kind",
                            when (focus) {
                                is ExploreFocus.Place -> "place"
                                is ExploreFocus.Event -> "event"
                            },
                        )
                        put("id", focus.id)
                    },
                )
            }
            t.bookmark?.let { bookmark ->
                put(
                    "bookmark",
                    buildJsonObject {
                        put("storyId", bookmark.storyId)
                        put("chapterId", bookmark.chapterId)
                        put("sceneId", bookmark.sceneId)
                        put("stepId", bookmark.stepId)
                        put("fallbackStepIndex", bookmark.fallbackStepIndex)
                    },
                )
            }
        }
        output.write(root.toString().encodeToByteArray())
    }

    private fun JsonObject.toTimelinePoint(): TimelinePoint {
        requireFields("axis", "year", "month", "day")
        val axisName = requiredString("axis")
        val axis = CalendarAxis.entries.firstOrNull { it.wireName == axisName }
            ?: throw IllegalArgumentException("Unknown calendar axis.")
        return TimelinePoint(
            axis = axis,
            year = requiredInt("year"),
            month = optionalValue("month")?.asInt("month"),
            day = optionalValue("day")?.asInt("day"),
        )
    }

    private fun JsonObject.toFocus(): ExploreFocus {
        requireFields("kind", "id")
        val id = requiredString("id")
        return when (requiredString("kind")) {
            "place" -> ExploreFocus.Place(id)
            "event" -> ExploreFocus.Event(id)
            else -> throw IllegalArgumentException("Unknown exploration focus kind.")
        }
    }

    private fun JsonObject.toBookmark(): FollowAlongBookmark {
        requireFields("storyId", "chapterId", "sceneId", "stepId", "fallbackStepIndex")
        return FollowAlongBookmark(
            storyId = requiredString("storyId"),
            chapterId = requiredString("chapterId"),
            sceneId = requiredString("sceneId"),
            stepId = requiredString("stepId"),
            fallbackStepIndex = requiredInt("fallbackStepIndex"),
        )
    }
}
