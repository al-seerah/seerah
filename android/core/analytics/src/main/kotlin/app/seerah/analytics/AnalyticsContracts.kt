package app.seerah.analytics

import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Records opt-in PRD §9 usage analytics events and tracks the active foreground mode. */
interface AnalyticsTracker {
    fun record(event: AnalyticsEvent)

    fun setActiveMode(mode: AnalyticsMode)

    suspend fun flushIfEligible()
}

/** Controls explicit opt-in consent (`OFF` by default per ADR 0010 D2a). */
interface AnalyticsConsentRepository {
    val isSupported: Boolean
    val consentEnabled: StateFlow<Boolean>

    suspend fun setConsentEnabled(enabled: Boolean)
}

/** Attaches foreground session timing to a process/shell lifecycle. */
interface AnalyticsSessionHost {
    fun attach(foreground: Lifecycle)
}

/** Supplies current installed package metadata and form factor across module boundaries. */
interface TelemetryMetadataProvider {
    suspend fun currentContentVersion(): Int?

    suspend fun currentMapVersion(): Int?

    fun formFactor(): TelemetryFormFactor
}

/** Safe default [AnalyticsTracker] for isolated tests and non-telemetry build types. */
object NoOpAnalyticsTracker : AnalyticsTracker {
    override fun record(event: AnalyticsEvent) = Unit

    override fun setActiveMode(mode: AnalyticsMode) = Unit

    override suspend fun flushIfEligible() = Unit
}

/** Disabled consent store bound in `preview`, `benchmark`, and release-benchmark builds. */
object UnsupportedAnalyticsConsentRepository : AnalyticsConsentRepository {
    override val isSupported: Boolean = false
    override val consentEnabled: StateFlow<Boolean> = MutableStateFlow(false)

    override suspend fun setConsentEnabled(enabled: Boolean) = Unit
}

/** No-op lifecycle host bound in non-telemetry builds. */
object NoOpAnalyticsSessionHost : AnalyticsSessionHost {
    override fun attach(foreground: Lifecycle) = Unit
}
