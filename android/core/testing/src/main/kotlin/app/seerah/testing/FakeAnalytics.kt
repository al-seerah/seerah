package app.seerah.testing

import androidx.lifecycle.Lifecycle
import app.seerah.analytics.AnalyticsConsentRepository
import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.analytics.AnalyticsTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** In-memory [AnalyticsTracker] recording all emitted events and mode transitions for unit tests. */
class FakeAnalyticsTracker : AnalyticsTracker {
    val recordedEvents: MutableList<AnalyticsEvent> = mutableListOf()
    val modeTransitions: MutableList<AnalyticsMode> = mutableListOf()
    var activeMode: AnalyticsMode = AnalyticsMode.EXPLORE
        private set
    var flushCalls: Int = 0
        private set

    override fun record(event: AnalyticsEvent) {
        recordedEvents += event
    }

    override fun setActiveMode(mode: AnalyticsMode) {
        activeMode = mode
        modeTransitions += mode
    }

    override suspend fun flushIfEligible() {
        flushCalls += 1
    }

    fun clear() {
        recordedEvents.clear()
        modeTransitions.clear()
        flushCalls = 0
    }
}

/** In-memory [AnalyticsConsentRepository] for testing opt-in/opt-out flows without persistence. */
class FakeAnalyticsConsentRepository(override val isSupported: Boolean = true, initialConsent: Boolean = false) :
    AnalyticsConsentRepository {
    private val _consentEnabled = MutableStateFlow(initialConsent)
    override val consentEnabled: StateFlow<Boolean> = _consentEnabled.asStateFlow()

    val consentChanges: MutableList<Boolean> = mutableListOf()

    override suspend fun setConsentEnabled(enabled: Boolean) {
        consentChanges += enabled
        _consentEnabled.value = enabled
    }
}

/** No-op [AnalyticsSessionHost] recording whether [attach] was invoked. */
class FakeAnalyticsSessionHost : AnalyticsSessionHost {
    var attachCalls: Int = 0
        private set
    var lastLifecycle: Lifecycle? = null
        private set

    override fun attach(foreground: Lifecycle) {
        attachCalls += 1
        lastLifecycle = foreground
    }
}
