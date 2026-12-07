package app.seerah.telemetry

import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import app.seerah.analytics.AnalyticsConsentRepository
import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.analytics.AnalyticsSessionHost
import app.seerah.analytics.AnalyticsTracker
import app.seerah.analytics.TelemetryMetadataProvider
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call

internal const val FOREGROUND_FLUSH_COOLDOWN_MS = 10 * 60 * 1_000L
internal const val FOREGROUND_FLUSH_EVENT_THRESHOLD = 10
internal const val BASE_BACKOFF_MS = 30 * 1_000L
internal const val MAX_BACKOFF_MS = 6 * 60 * 60 * 1_000L
internal const val MAX_CONSECUTIVE_FAILURES = 12
private const val MAX_ACTIVE_SECONDS = 86_400

internal interface TelemetryClock {
    fun elapsedMillis(): Long
    fun wallMillis(): Long
}

internal object SystemTelemetryClock : TelemetryClock {
    override fun elapsedMillis(): Long = SystemClock.elapsedRealtime()
    override fun wallMillis(): Long = System.currentTimeMillis()
}

/**
 * Signed-build implementation of [AnalyticsTracker], [AnalyticsConsentRepository], and [AnalyticsSessionHost].
 *
 * All persistence uses `noBackupFilesDir/analytics/state.json`, off the main thread (`StrictMode`-safe), and
 * [stateMutex] is never held across blocking HTTP I/O so opt-out cancels and wipes immediately.
 */
class DefaultTelemetryRuntime internal constructor(
    private val stateStore: DataStore<PersistedAnalyticsState>,
    private val metadataProvider: TelemetryMetadataProvider,
    private val networkPolicy: TelemetryNetworkPolicy,
    private val uploader: OkHttpAnalyticsUploader,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: TelemetryClock = SystemTelemetryClock,
    private val uuidProvider: () -> String = { UUID.randomUUID().toString() },
    private val jitterProvider: () -> Double = { Random.nextDouble(-0.2, 0.2) },
) : AnalyticsTracker,
    AnalyticsConsentRepository,
    AnalyticsSessionHost {

    override val isSupported: Boolean = true

    private val _consentEnabled = MutableStateFlow(false)
    override val consentEnabled: StateFlow<Boolean> = _consentEnabled.asStateFlow()

    private val stateMutex = Mutex()
    private val flushMutex = Mutex()
    private val attached = AtomicBoolean(false)
    private val inFlightTasks = MutableStateFlow(0)

    private var hydrated = false
    private var cachedState = PersistedAnalyticsState()
    private var consentGeneration = 0L

    private var activeCall: Call? = null
    private var isForeground = false
    private var currentSessionId: String? = null
    private var currentMode = AnalyticsMode.EXPLORE
    private var segmentStartElapsedMs: Long? = null
    private var exploreMillis = 0L
    private var storyMillis = 0L
    private var eventsRecordedSinceFlush = 0

    init {
        launchWork {
            withContext(ioDispatcher) {
                stateMutex.withLock { ensureHydratedLocked() }
            }
        }
    }

    override fun attach(foreground: Lifecycle) {
        if (!attached.compareAndSet(false, true)) return
        foreground.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    val elapsed = clock.elapsedMillis()
                    val wall = clock.wallMillis()
                    launchWork { onForegroundStarted(elapsed, wall) }
                }

                override fun onStop(owner: LifecycleOwner) {
                    val elapsed = clock.elapsedMillis()
                    val wall = clock.wallMillis()
                    launchWork { onForegroundStopped(elapsed, wall) }
                }
            },
        )
    }

    override fun record(event: AnalyticsEvent) {
        val elapsed = clock.elapsedMillis()
        val wall = clock.wallMillis()
        launchWork { recordInternal(event, elapsed, wall) }
    }

    override fun setActiveMode(mode: AnalyticsMode) {
        val elapsed = clock.elapsedMillis()
        val wall = clock.wallMillis()
        launchWork { setActiveModeInternal(mode, elapsed, wall) }
    }

    override suspend fun flushIfEligible() {
        flushInternal(bypassForegroundCooldown = false, resetFailureWindow = false)
    }

    override suspend fun setConsentEnabled(enabled: Boolean) {
        val elapsed = clock.elapsedMillis()
        val wall = clock.wallMillis()
        withContext(ioDispatcher) {
            var shouldCancelCall: Call? = null
            stateMutex.withLock {
                ensureHydratedLocked()
                if (cachedState.consentEnabled == enabled) return@withLock
                consentGeneration += 1L
                _consentEnabled.value = enabled
                if (!enabled) {
                    shouldCancelCall = activeCall
                    activeCall = null
                    currentSessionId = null
                    segmentStartElapsedMs = null
                    exploreMillis = 0L
                    storyMillis = 0L
                    eventsRecordedSinceFlush = 0
                    cachedState = persistLocked(PersistedAnalyticsState(consentEnabled = false))
                } else {
                    val freshInstallId = cachedState.installId ?: uuidProvider()
                    cachedState = persistLocked(
                        cachedState.copy(
                            consentEnabled = true,
                            installId = freshInstallId,
                        ),
                    )
                    if (isForeground && currentSessionId == null) {
                        startForegroundSessionLocked(elapsed, wall)
                    }
                }
            }
            shouldCancelCall?.cancel()
        }
    }

    private fun launchWork(block: suspend CoroutineScope.() -> Unit) {
        inFlightTasks.update { it + 1 }
        scope.launch {
            try {
                block()
            } finally {
                inFlightTasks.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    @VisibleForTesting
    internal suspend fun awaitIdle() {
        inFlightTasks.first { it == 0 }
    }

    private suspend fun onForegroundStarted(elapsedMs: Long, wallMs: Long) {
        val hasPending = withContext(ioDispatcher) {
            stateMutex.withLock {
                ensureHydratedLocked()
                isForeground = true
                if (!cachedState.consentEnabled) return@withLock false

                // If previous process died before ON_STOP, finalize the orphaned checkpoint as session_ended.
                val orphan = cachedState.activeCheckpoint
                if (orphan != null) {
                    val ended = AnalyticsEvent.SessionEnded(
                        exploreSeconds = orphan.exploreSeconds.coerceIn(0, MAX_ACTIVE_SECONDS),
                        storySeconds = orphan.storySeconds.coerceIn(0, MAX_ACTIVE_SECONDS),
                    )
                    cachedState = persistLocked(
                        cachedState.copy(
                            pendingEvents = appendBoundedEvent(
                                cachedState.pendingEvents,
                                ended.toBuffered(orphan.sessionId, orphan.lastTsUtc),
                            ),
                            activeCheckpoint = null,
                        ),
                    )
                }

                if (currentSessionId == null) {
                    val hadPendingBeforeStart = cachedState.pendingEvents.isNotEmpty()
                    startForegroundSessionLocked(elapsedMs, wallMs)
                    return@withLock hadPendingBeforeStart
                }
                cachedState.pendingEvents.isNotEmpty()
            }
        }
        if (hasPending) {
            // New launch resets the foreground cooldown & allows one immediate flush attempt if due.
            flushInternal(bypassForegroundCooldown = true, resetFailureWindow = false)
        }
    }

    private suspend fun onForegroundStopped(elapsedMs: Long, wallMs: Long) {
        val shouldFlush = withContext(ioDispatcher) {
            stateMutex.withLock {
                ensureHydratedLocked()
                isForeground = false
                val sid = currentSessionId
                if (!cachedState.consentEnabled || sid == null) return@withLock false

                rolloverModeSegmentLocked(elapsedMs)
                val exploreSec = (exploreMillis / 1_000L).toInt().coerceIn(0, MAX_ACTIVE_SECONDS)
                val storySec = (storyMillis / 1_000L).toInt().coerceIn(0, MAX_ACTIVE_SECONDS)
                val ended = AnalyticsEvent.SessionEnded(
                    exploreSeconds = exploreSec,
                    storySeconds = storySec,
                )
                cachedState = persistLocked(
                    cachedState.copy(
                        pendingEvents = appendBoundedEvent(
                            cachedState.pendingEvents,
                            ended.toBuffered(sid, wallMs / 1_000L),
                        ),
                        activeCheckpoint = null,
                    ),
                )
                currentSessionId = null
                segmentStartElapsedMs = null
                exploreMillis = 0L
                storyMillis = 0L
                cachedState.pendingEvents.isNotEmpty()
            }
        }
        if (shouldFlush) {
            flushInternal(bypassForegroundCooldown = true, resetFailureWindow = false)
        }
    }

    private suspend fun setActiveModeInternal(mode: AnalyticsMode, elapsedMs: Long, wallMs: Long) {
        withContext(ioDispatcher) {
            stateMutex.withLock {
                ensureHydratedLocked()
                if (currentMode == mode) return@withLock
                if (cachedState.consentEnabled && isForeground && currentSessionId != null) {
                    rolloverModeSegmentLocked(elapsedMs)
                    currentMode = mode
                    persistCheckpointLocked(wallMs)
                } else {
                    currentMode = mode
                }
            }
        }
    }

    private suspend fun recordInternal(event: AnalyticsEvent, elapsedMs: Long, wallMs: Long) {
        val triggerFlush = withContext(ioDispatcher) {
            stateMutex.withLock {
                ensureHydratedLocked()
                if (!cachedState.consentEnabled) return@withLock false

                val sid = currentSessionId ?: uuidProvider()
                val buffered = event.toBuffered(sid, wallMs / 1_000L)
                var nextState = cachedState.copy(
                    pendingEvents = appendBoundedEvent(cachedState.pendingEvents, buffered),
                )
                if (isForeground && currentSessionId != null) {
                    rolloverModeSegmentLocked(elapsedMs)
                    nextState = nextState.copy(activeCheckpoint = buildCheckpointLocked(wallMs))
                }
                cachedState = persistLocked(nextState)
                eventsRecordedSinceFlush += 1
                eventsRecordedSinceFlush >= FOREGROUND_FLUSH_EVENT_THRESHOLD
            }
        }
        if (triggerFlush) {
            flushInternal(bypassForegroundCooldown = false, resetFailureWindow = false)
        }
    }

    private suspend fun flushInternal(bypassForegroundCooldown: Boolean, resetFailureWindow: Boolean) {
        if (!networkPolicy.canUpload()) return
        flushMutex.withLock {
            withContext(ioDispatcher) {
                while (true) {
                    if (!networkPolicy.canUpload()) break
                    val nowWall = clock.wallMillis()
                    val snapshot = stateMutex.withLock {
                        ensureHydratedLocked()
                        if (!cachedState.consentEnabled) return@withLock null
                        val installId = cachedState.installId ?: return@withLock null
                        if (cachedState.pendingEvents.isEmpty()) return@withLock null

                        if (!resetFailureWindow && nowWall < cachedState.nextAllowedRetryWallMs) {
                            return@withLock null
                        }
                        if (!bypassForegroundCooldown &&
                            isForeground &&
                            nowWall - cachedState.lastFlushWallMs < FOREGROUND_FLUSH_COOLDOWN_MS
                        ) {
                            return@withLock null
                        }
                        FlushBatchSnapshot(
                            generation = consentGeneration,
                            installId = installId,
                            batch = cachedState.pendingEvents.take(MAX_BATCH_SIZE),
                        )
                    } ?: break

                    val contentVersion = metadataProvider.currentContentVersion()
                    val formFactor = metadataProvider.formFactor()
                    val outcome = uploader.uploadBatch(
                        installId = snapshot.installId,
                        contentVersion = contentVersion,
                        formFactor = formFactor,
                        events = snapshot.batch,
                        onCallStarted = { call -> activeCall = call },
                    )
                    activeCall = null

                    val uploadedIds = snapshot.batch.mapTo(HashSet(snapshot.batch.size)) { it.recordId }
                    val finishedWall = clock.wallMillis()
                    val shouldContinue = stateMutex.withLock {
                        if (consentGeneration != snapshot.generation || !cachedState.consentEnabled) {
                            return@withLock false
                        }
                        when (outcome) {
                            UploadOutcome.Accepted, UploadOutcome.PermanentClientError -> {
                                eventsRecordedSinceFlush = 0
                                cachedState = persistLocked(
                                    cachedState.copy(
                                        pendingEvents = cachedState.pendingEvents.filterNot {
                                            it.recordId in uploadedIds
                                        },
                                        lastFlushWallMs = finishedWall,
                                        consecutiveFailures = 0,
                                        nextAllowedRetryWallMs = 0L,
                                    ),
                                )
                                cachedState.pendingEvents.isNotEmpty()
                            }

                            is UploadOutcome.RetryableError -> {
                                val nextFailures = (cachedState.consecutiveFailures + 1)
                                    .coerceAtMost(MAX_CONSECUTIVE_FAILURES)
                                val delayMs = computeRetryDelayMs(
                                    consecutiveFailures = nextFailures,
                                    retryAfterSeconds = outcome.retryAfterSeconds,
                                    jitterFactor = jitterProvider(),
                                )
                                cachedState = persistLocked(
                                    cachedState.copy(
                                        consecutiveFailures = nextFailures,
                                        nextAllowedRetryWallMs = finishedWall + delayMs,
                                    ),
                                )
                                false
                            }
                        }
                    }
                    if (!shouldContinue) break
                }
            }
        }
    }

    private suspend fun startForegroundSessionLocked(elapsedMs: Long, wallMs: Long) {
        val sid = uuidProvider()
        currentSessionId = sid
        segmentStartElapsedMs = elapsedMs
        exploreMillis = 0L
        storyMillis = 0L
        val started = AnalyticsEvent.SessionStarted(currentMode)
        cachedState = persistLocked(
            cachedState.copy(
                pendingEvents = appendBoundedEvent(
                    cachedState.pendingEvents,
                    started.toBuffered(sid, wallMs / 1_000L),
                ),
                activeCheckpoint = buildCheckpointLocked(wallMs),
            ),
        )
    }

    private suspend fun persistCheckpointLocked(wallMs: Long) {
        cachedState = persistLocked(cachedState.copy(activeCheckpoint = buildCheckpointLocked(wallMs)))
    }

    private fun buildCheckpointLocked(wallMs: Long): ActiveSessionCheckpoint? {
        val sid = currentSessionId ?: return null
        return ActiveSessionCheckpoint(
            sessionId = sid,
            lastTsUtc = wallMs / 1_000L,
            exploreSeconds = (exploreMillis / 1_000L).toInt().coerceIn(0, MAX_ACTIVE_SECONDS),
            storySeconds = (storyMillis / 1_000L).toInt().coerceIn(0, MAX_ACTIVE_SECONDS),
        )
    }

    private fun rolloverModeSegmentLocked(nowElapsedMs: Long) {
        val start = segmentStartElapsedMs ?: nowElapsedMs
        val delta = (nowElapsedMs - start).coerceAtLeast(0L)
        when (currentMode) {
            AnalyticsMode.EXPLORE -> exploreMillis += delta
            AnalyticsMode.STORY -> storyMillis += delta
        }
        segmentStartElapsedMs = nowElapsedMs
    }

    private suspend fun ensureHydratedLocked() {
        if (hydrated) return
        cachedState = stateStore.data.first()
        hydrated = true
        _consentEnabled.value = cachedState.consentEnabled
    }

    private suspend fun persistLocked(next: PersistedAnalyticsState): PersistedAnalyticsState =
        stateStore.updateData { next }.also { cachedState = it }

    private fun AnalyticsEvent.toBuffered(sessionId: String, tsUtc: Long): BufferedAnalyticsEvent =
        BufferedAnalyticsEvent(
            recordId = uuidProvider(),
            sessionId = sessionId,
            clientTsUtc = tsUtc,
            type = eventTypeName,
            payloadJson = encodePayloadJson(),
        )

    private data class FlushBatchSnapshot(
        val generation: Long,
        val installId: String,
        val batch: List<BufferedAnalyticsEvent>,
    )
}

internal fun computeRetryDelayMs(consecutiveFailures: Int, retryAfterSeconds: Long?, jitterFactor: Double): Long {
    if (retryAfterSeconds != null && retryAfterSeconds > 0L) {
        return (retryAfterSeconds * 1_000L).coerceAtMost(MAX_BACKOFF_MS)
    }
    val shift = (consecutiveFailures - 1).coerceIn(0, 10)
    val raw = (BASE_BACKOFF_MS shl shift).coerceAtMost(MAX_BACKOFF_MS)
    val clampedJitter = jitterFactor.coerceIn(-0.2, 0.2)
    return (raw * (1.0 + clampedJitter)).toLong().coerceIn(1_000L, MAX_BACKOFF_MS)
}
