package app.seerah.telemetry

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import app.seerah.analytics.AnalyticsEvent
import app.seerah.analytics.AnalyticsMode
import app.seerah.analytics.TelemetryFormFactor
import app.seerah.analytics.TelemetryMetadataProvider
import java.io.File
import java.net.InetAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultTelemetryRuntimeTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var clientCertificates: HandshakeCertificates
    private val runtimeScopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        val rootCa = HeldCertificate.Builder()
            .certificateAuthority(0)
            .commonName("Seerah Runtime Test CA")
            .build()
        val serverCert = HeldCertificate.Builder()
            .signedBy(rootCa)
            .commonName("127.0.0.1")
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        val serverCerts = HandshakeCertificates.Builder()
            .heldCertificate(serverCert, rootCa.certificate)
            .build()
        clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(rootCa.certificate)
            .build()
        server = MockWebServer().apply {
            useHttps(serverCerts.sslSocketFactory())
            start(InetAddress.getByName("127.0.0.1"), 0)
        }
    }

    @After
    fun tearDown() {
        runtimeScopes.forEach { it.cancel() }
        server.close()
    }

    @Test
    fun `consent defaults to false and drops events without network calls`() = runBlocking {
        val harness = createHarness()
        val lifecycleOwner = TestLifecycleOwner()
        harness.runtime.attach(lifecycleOwner.lifecycle)

        lifecycleOwner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.record(AnalyticsEvent.EventOpened("badr"))
        harness.runtime.setActiveMode(AnalyticsMode.STORY)
        lifecycleOwner.moveTo(Lifecycle.State.CREATED)
        harness.runtime.awaitIdle()

        val state = harness.store.data.first()
        assertFalse(harness.runtime.consentEnabled.value)
        assertFalse(state.consentEnabled)
        assertNull(state.installId)
        assertEquals(emptyList(), state.pendingEvents)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `session uses monotonic clock split across explore and story modes`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(202).build())
        val clock = FakeClock(elapsedMs = 1_000L, wallMs = 1_765_000_000_000L)
        val harness = createHarness(clock = clock)
        val owner = TestLifecycleOwner()
        harness.runtime.attach(owner.lifecycle)

        harness.runtime.setConsentEnabled(true)
        owner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.awaitIdle()

        // Advance 12s monotonic in EXPLORE, jump wall clock backwards to prove monotonic immunity.
        clock.elapsedMs += 12_000L
        clock.wallMs -= 600_000L
        harness.runtime.setActiveMode(AnalyticsMode.STORY)
        harness.runtime.awaitIdle()

        // Advance 35s monotonic in STORY, jump wall clock ahead 5 hours before ON_STOP.
        clock.elapsedMs += 35_000L
        clock.wallMs += 18_000_000L
        owner.moveTo(Lifecycle.State.CREATED)
        harness.runtime.awaitIdle()

        val recorded = server.takeRequest(5, TimeUnit.SECONDS)!!
        val body = Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        val events = body["events"]!!.jsonArray
        assertEquals("session_started", events[0].jsonObject["type"]?.jsonPrimitive?.content)
        val ended = events[1].jsonObject
        assertEquals("session_ended", ended["type"]?.jsonPrimitive?.content)
        val endedPayload = ended["payload"]!!.jsonObject
        assertEquals(12, endedPayload["explore_seconds"]?.jsonPrimitive?.int)
        assertEquals(35, endedPayload["story_seconds"]?.jsonPrimitive?.int)
    }

    @Test
    fun `orphaned active checkpoint is recovered as session_ended on next launch`() = runBlocking {
        val stateFile = File(tempFolder.root, "recovery/state.json")
        val clock = FakeClock(elapsedMs = 5_000L, wallMs = 1_765_000_000_000L)

        // First process: start foreground, switch mode, accumulate 7s explore + 15s story, then "crash" (no ON_STOP).
        val firstHarness = createHarness(stateFile = stateFile, clock = clock, allowNetwork = { false })
        val owner1 = TestLifecycleOwner()
        firstHarness.runtime.attach(owner1.lifecycle)
        firstHarness.runtime.setConsentEnabled(true)
        owner1.moveTo(Lifecycle.State.STARTED)
        firstHarness.runtime.awaitIdle()
        clock.elapsedMs += 7_000L
        firstHarness.runtime.setActiveMode(AnalyticsMode.STORY)
        firstHarness.runtime.awaitIdle()
        clock.elapsedMs += 15_000L
        firstHarness.runtime.record(AnalyticsEvent.StoryStepViewed("hijrah", 0, 3, false))
        firstHarness.runtime.awaitIdle()

        // Cancel first process scope cleanly to simulate process death and release DataStore FileStorage lock.
        firstHarness.scope.coroutineContext[Job]!!.cancelAndJoin()

        // Second process on same stateFile: onStart flushes recovered session_ended + new session_started.
        server.enqueue(MockResponse.Builder().code(202).build())
        val secondHarness = createHarness(stateFile = stateFile, clock = clock)
        val owner2 = TestLifecycleOwner()
        secondHarness.runtime.attach(owner2.lifecycle)
        owner2.moveTo(Lifecycle.State.STARTED)
        secondHarness.runtime.awaitIdle()

        val recorded = server.takeRequest(5, TimeUnit.SECONDS)!!
        val events = Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject["events"]!!.jsonArray
        val types = events.map { it.jsonObject["type"]!!.jsonPrimitive.content }
        assertEquals(listOf("session_started", "story_step_viewed", "session_ended", "session_started"), types)
        val recoveredEnd = events[2].jsonObject["payload"]!!.jsonObject
        assertEquals(7, recoveredEnd["explore_seconds"]?.jsonPrimitive?.int)
        assertEquals(15, recoveredEnd["story_seconds"]?.jsonPrimitive?.int)
    }

    @Test
    fun `foreground flush coalesces within 10 minute cooldown after 10 events`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(202).build())
        server.enqueue(MockResponse.Builder().code(202).build())
        val clock = FakeClock(elapsedMs = 1_000L, wallMs = 1_765_000_000_000L)
        val harness = createHarness(clock = clock)
        val owner = TestLifecycleOwner()
        harness.runtime.attach(owner.lifecycle)
        harness.runtime.setConsentEnabled(true)
        owner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.awaitIdle()

        // Record 10 events: crosses FOREGROUND_FLUSH_EVENT_THRESHOLD, triggers flush #1.
        repeat(10) { i -> harness.runtime.record(AnalyticsEvent.EventOpened("ev-$i")) }
        harness.runtime.awaitIdle()
        val req1 = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals(11, Json.parseToJsonElement(req1.body!!.utf8()).jsonObject["events"]!!.jsonArray.size)

        // Record 10 more events 2 minutes later: inside 10 min cooldown -> buffered locally, no upload.
        clock.wallMs += 2 * 60 * 1_000L
        repeat(10) { i -> harness.runtime.record(AnalyticsEvent.EventOpened("ev-cooldown-$i")) }
        harness.runtime.awaitIdle()
        assertEquals(1, server.requestCount)

        // Advance past 10 minutes and record 1 more event -> flushes accumulated batch #2.
        clock.wallMs += 9 * 60 * 1_000L
        harness.runtime.record(AnalyticsEvent.EventOpened("ev-after-cooldown"))
        harness.runtime.awaitIdle()
        val req2 = server.takeRequest(5, TimeUnit.SECONDS)!!
        assertEquals(11, Json.parseToJsonElement(req2.body!!.utf8()).jsonObject["events"]!!.jsonArray.size)
    }

    @Test
    fun `data saver block skips flush without incrementing failure count`() = runBlocking {
        var allowUpload = false
        val clock = FakeClock(elapsedMs = 1_000L, wallMs = 1_765_000_000_000L)
        val harness = createHarness(clock = clock, allowNetwork = { allowUpload })
        val owner = TestLifecycleOwner()
        harness.runtime.attach(owner.lifecycle)
        harness.runtime.setConsentEnabled(true)
        owner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.awaitIdle()
        owner.moveTo(Lifecycle.State.CREATED)
        harness.runtime.awaitIdle()

        assertEquals(0, server.requestCount)
        val blockedState = harness.store.data.first()
        assertEquals(0, blockedState.consecutiveFailures)
        assertEquals(2, blockedState.pendingEvents.size)

        // Unblock Data Saver and flush manually -> uploads immediately.
        server.enqueue(MockResponse.Builder().code(202).build())
        allowUpload = true
        harness.runtime.flushIfEligible()
        harness.runtime.awaitIdle()
        assertEquals(1, server.requestCount)
        assertEquals(emptyList(), harness.store.data.first().pendingEvents)
    }

    @Test
    fun `retry backoff respects 429 Retry-After and resets after acceptance`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "90").build())
        server.enqueue(MockResponse.Builder().code(202).build())
        val clock = FakeClock(elapsedMs = 1_000L, wallMs = 1_765_000_000_000L)
        val harness = createHarness(clock = clock)
        val owner = TestLifecycleOwner()
        harness.runtime.attach(owner.lifecycle)
        harness.runtime.setConsentEnabled(true)
        owner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.awaitIdle()
        owner.moveTo(Lifecycle.State.CREATED)
        harness.runtime.awaitIdle()

        // First flush got 429 with Retry-After: 90s.
        assertEquals(1, server.requestCount)
        val failedState = harness.store.data.first()
        assertEquals(1, failedState.consecutiveFailures)
        assertEquals(clock.wallMs + 90_000L, failedState.nextAllowedRetryWallMs)

        // Attempt 30s later is suppressed by backoff gate.
        clock.wallMs += 30_000L
        harness.runtime.flushIfEligible()
        assertEquals(1, server.requestCount)

        // Attempt after 90s succeeds and resets consecutiveFailures.
        clock.wallMs += 60_000L
        harness.runtime.flushIfEligible()
        harness.runtime.awaitIdle()
        assertEquals(2, server.requestCount)
        val recoveredState = harness.store.data.first()
        assertEquals(0, recoveredState.consecutiveFailures)
        assertEquals(emptyList(), recoveredState.pendingEvents)
    }

    @Test
    fun `opt out mid-flight cancels http call and immediately wipes state`() = runBlocking {
        val requestStarted = CountDownLatch(1)
        val releaseServer = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requestStarted.countDown()
                releaseServer.await(5, TimeUnit.SECONDS)
                return MockResponse.Builder().code(202).build()
            }
        }

        val harness = createHarness()
        val owner = TestLifecycleOwner()
        harness.runtime.attach(owner.lifecycle)
        harness.runtime.setConsentEnabled(true)
        owner.moveTo(Lifecycle.State.STARTED)
        harness.runtime.awaitIdle()
        // Background stop triggers in-flight flush without holding stateMutex.
        owner.moveTo(Lifecycle.State.CREATED)

        assertTrue(requestStarted.await(5, TimeUnit.SECONDS), "Expected upload request to start")

        // Opt-out must complete immediately even while the server has not responded yet!
        harness.runtime.setConsentEnabled(false)
        assertFalse(harness.runtime.consentEnabled.value)

        val wipedState = harness.store.data.first()
        assertFalse(wipedState.consentEnabled)
        assertNull(wipedState.installId)
        assertEquals(emptyList(), wipedState.pendingEvents)
        assertNull(wipedState.activeCheckpoint)

        releaseServer.countDown()
        harness.runtime.awaitIdle()
        val afterServerRelease = harness.store.data.first()
        assertFalse(afterServerRelease.consentEnabled)
        assertNull(afterServerRelease.installId)
        assertEquals(emptyList(), afterServerRelease.pendingEvents)
    }

    private fun createHarness(
        stateFile: File = File(tempFolder.newFolder(), "analytics/state.json"),
        clock: FakeClock = FakeClock(elapsedMs = 1_000L, wallMs = 1_765_000_000_000L),
        allowNetwork: () -> Boolean = { true },
    ): RuntimeHarness {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO).also { runtimeScopes += it }
        val store = createAnalyticsStateStore(stateFile, scope.coroutineContext)
        val client = buildHardenedTelemetryOkHttpClient()
            .newBuilder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()
        val uploader = OkHttpAnalyticsUploader(
            client = client,
            config = TelemetryEndpointConfig(
                baseUrl = server.url("/").toString(),
                channel = TelemetryChannel.TEST,
                appVersion = "1.2.3",
                appVersionCode = 12,
            ),
        )
        var counter = 0
        val runtime = DefaultTelemetryRuntime(
            stateStore = store,
            metadataProvider = object : TelemetryMetadataProvider {
                override suspend fun currentContentVersion(): Int = 3
                override suspend fun currentMapVersion(): Int = 2
                override fun formFactor(): TelemetryFormFactor = TelemetryFormFactor.PHONE
            },
            networkPolicy = TelemetryNetworkPolicy(allowNetwork),
            uploader = uploader,
            scope = scope,
            ioDispatcher = Dispatchers.IO,
            clock = clock,
            uuidProvider = { "uuid-${++counter}" },
            jitterProvider = { 0.0 },
        )
        return RuntimeHarness(scope, store, runtime)
    }

    private data class RuntimeHarness(
        val scope: CoroutineScope,
        val store: androidx.datastore.core.DataStore<PersistedAnalyticsState>,
        val runtime: DefaultTelemetryRuntime,
    )

    private class FakeClock(var elapsedMs: Long, var wallMs: Long) : TelemetryClock {
        override fun elapsedMillis(): Long = elapsedMs
        override fun wallMillis(): Long = wallMs
    }

    private class TestLifecycleOwner : LifecycleOwner {
        private val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry

        fun moveTo(state: Lifecycle.State) {
            registry.currentState = state
        }
    }
}
