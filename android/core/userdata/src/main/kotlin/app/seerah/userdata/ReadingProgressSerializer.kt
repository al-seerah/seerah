package app.seerah.userdata

import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object ReadingProgressSerializer : Serializer<ReadingProgress> {
    override val defaultValue = ReadingProgress()

    override suspend fun readFrom(input: InputStream): ReadingProgress =
        parseVersionedJsonObject(input.readBytes()) { root ->
            root.requireFields("version", "openedEventIds", "openedSituationsByEvent", "skippedPhaseIds")
            val openedEvents = root.optionalArray("openedEventIds")
                ?.requiredNonBlankStrings("openedEventIds")
                .orEmpty()
            val skippedPhases = root.optionalArray("skippedPhaseIds")
                ?.requiredNonBlankStrings("skippedPhaseIds")
                .orEmpty()
            val situationsMap = root.optionalObject("openedSituationsByEvent")?.let { obj ->
                buildMap {
                    for ((eventId, value) in obj) {
                        require(eventId.isNotBlank()) { "openedSituationsByEvent key must not be blank." }
                        val array = value as? JsonArray
                            ?: throw IllegalArgumentException("Expected array in openedSituationsByEvent[$eventId].")
                        put(eventId, array.requiredNonBlankStrings("openedSituationsByEvent[$eventId]"))
                    }
                }
            }.orEmpty()
            ReadingProgress(
                openedEventIds = openedEvents,
                openedSituationsByEvent = situationsMap,
                skippedPhaseIds = skippedPhases,
            )
        }

    override suspend fun writeTo(t: ReadingProgress, output: OutputStream) {
        val root = buildJsonObject {
            put("version", CURRENT_USER_DATA_VERSION)
            if (t.openedEventIds.isNotEmpty()) {
                put("openedEventIds", buildJsonArray { t.openedEventIds.sorted().forEach(::add) })
            }
            if (t.openedSituationsByEvent.isNotEmpty()) {
                put(
                    "openedSituationsByEvent",
                    buildJsonObject {
                        for (eventId in t.openedSituationsByEvent.keys.sorted()) {
                            val situations = t.openedSituationsByEvent.getValue(eventId)
                            if (situations.isNotEmpty()) {
                                put(eventId, buildJsonArray { situations.sorted().forEach(::add) })
                            }
                        }
                    },
                )
            }
            if (t.skippedPhaseIds.isNotEmpty()) {
                put("skippedPhaseIds", buildJsonArray { t.skippedPhaseIds.sorted().forEach(::add) })
            }
        }
        output.write(root.toString().encodeToByteArray())
    }
}
