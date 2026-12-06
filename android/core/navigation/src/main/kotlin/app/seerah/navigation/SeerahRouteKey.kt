package app.seerah.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * Shared Navigation 3 route keys for the Seerah shell ([v1-app-shell-spec](../../../docs/design/v1-app-shell-spec.md)).
 *
 * Keys are serialized into saved instance state so the panel stack survives configuration changes,
 * sheet-to-pane switches, and background process death.
 */
sealed interface SeerahRouteKey : NavKey {
    @Serializable
    data object IndexKey : SeerahRouteKey

    @Serializable
    data class EventKey(val eventId: String) : SeerahRouteKey {
        init {
            require(eventId.isNotBlank()) { "EventKey eventId must not be blank." }
        }
    }

    @Serializable
    data class EventReaderKey(val eventId: String) : SeerahRouteKey {
        init {
            require(eventId.isNotBlank()) { "EventReaderKey eventId must not be blank." }
        }
    }

    @Serializable
    data class SituationKey(val eventId: String, val situationId: String) : SeerahRouteKey {
        init {
            require(eventId.isNotBlank()) { "SituationKey eventId must not be blank." }
            require(situationId.isNotBlank()) { "SituationKey situationId must not be blank." }
        }
    }

    @Serializable
    data class PlaceKey(val placeId: String) : SeerahRouteKey {
        init {
            require(placeId.isNotBlank()) { "PlaceKey placeId must not be blank." }
        }
    }

    @Serializable
    data class SourceKey(val textId: String) : SeerahRouteKey {
        init {
            require(textId.isNotBlank()) { "SourceKey textId must not be blank." }
        }
    }

    @Serializable
    data class YearKey(val continuousYear: Int) : SeerahRouteKey

    @Serializable
    data object SettingsKey : SeerahRouteKey

    @Serializable
    data object UpdatesKey : SeerahRouteKey

    @Serializable
    data object SourcesAndEditionsKey : SeerahRouteKey

    @Serializable
    data object PrivacyKey : SeerahRouteKey

    @Serializable
    data object FeedbackKey : SeerahRouteKey

    @Serializable
    data object TextSettingsKey : SeerahRouteKey
}

/** Polymorphic serializers module covering all [SeerahRouteKey] entries for Navigation 3 state saving. */
val SeerahNavigationSerializersModule = SerializersModule {
    polymorphic(NavKey::class) {
        subclass(SeerahRouteKey.IndexKey::class)
        subclass(SeerahRouteKey.EventKey::class)
        subclass(SeerahRouteKey.EventReaderKey::class)
        subclass(SeerahRouteKey.SituationKey::class)
        subclass(SeerahRouteKey.PlaceKey::class)
        subclass(SeerahRouteKey.SourceKey::class)
        subclass(SeerahRouteKey.YearKey::class)
        subclass(SeerahRouteKey.SettingsKey::class)
        subclass(SeerahRouteKey.UpdatesKey::class)
        subclass(SeerahRouteKey.SourcesAndEditionsKey::class)
        subclass(SeerahRouteKey.PrivacyKey::class)
        subclass(SeerahRouteKey.FeedbackKey::class)
        subclass(SeerahRouteKey.TextSettingsKey::class)
    }
    polymorphic(SeerahRouteKey::class) {
        subclass(SeerahRouteKey.IndexKey::class)
        subclass(SeerahRouteKey.EventKey::class)
        subclass(SeerahRouteKey.EventReaderKey::class)
        subclass(SeerahRouteKey.SituationKey::class)
        subclass(SeerahRouteKey.PlaceKey::class)
        subclass(SeerahRouteKey.SourceKey::class)
        subclass(SeerahRouteKey.YearKey::class)
        subclass(SeerahRouteKey.SettingsKey::class)
        subclass(SeerahRouteKey.UpdatesKey::class)
        subclass(SeerahRouteKey.SourcesAndEditionsKey::class)
        subclass(SeerahRouteKey.PrivacyKey::class)
        subclass(SeerahRouteKey.FeedbackKey::class)
        subclass(SeerahRouteKey.TextSettingsKey::class)
    }
}
