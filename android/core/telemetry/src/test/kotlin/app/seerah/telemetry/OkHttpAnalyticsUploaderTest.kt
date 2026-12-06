package app.seerah.telemetry

import app.seerah.analytics.TelemetryFormFactor
import java.net.InetAddress
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.CookieJar
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Test

class OkHttpAnalyticsUploaderTest {
    private lateinit var server: MockWebServer
    private lateinit var serverCertificates: HandshakeCertificates
    private lateinit var clientCertificates: HandshakeCertificates

    @Before
    fun setUp() {
        val localhost = InetAddress.getByName("127.0.0.1").canonicalHostName
        val rootCa = HeldCertificate.Builder()
            .certificateAuthority(0)
            .commonName("Seerah Test Root CA")
            .build()
        val serverCert = HeldCertificate.Builder()
            .signedBy(rootCa)
            .commonName(localhost)
            .addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1")
            .build()
        serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(serverCert, rootCa.certificate)
            .build()
        clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(rootCa.certificate)
            .build()
        server = MockWebServer().apply {
            useHttps(serverCertificates.sslSocketFactory())
            start(InetAddress.getByName("127.0.0.1"), 0)
        }
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun `hardened client disables redirects cookies and uses 15s timeouts`() {
        val client = buildHardenedTelemetryOkHttpClient()
        assertEquals(15_000, client.connectTimeoutMillis)
        assertEquals(15_000, client.readTimeoutMillis)
        assertEquals(15_000, client.writeTimeoutMillis)
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertEquals(CookieJar.NO_COOKIES, client.cookieJar)
    }

    @Test
    fun `uploadBatch posts exact wire json with explicit null content_version and User-Agent`() {
        server.enqueue(MockResponse.Builder().code(202).body("""{"accepted":1}""").build())

        val uploader = createUploader()
        val outcome = uploader.uploadBatch(
            installId = "11111111-1111-4111-8111-111111111111",
            contentVersion = null,
            formFactor = TelemetryFormFactor.PHONE,
            events = listOf(
                BufferedAnalyticsEvent(
                    recordId = "22222222-2222-4222-8222-222222222222",
                    sessionId = "33333333-3333-4333-8333-333333333333",
                    clientTsUtc = 1_765_000_000L,
                    type = "text_detail_opened",
                    payloadJson = """{"kind":"full_narration","event_id":"badr","situation_id":null,"text_id":"t1"}""",
                ),
            ),
        )

        assertIs<UploadOutcome.Accepted>(outcome)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/analytics", recorded.url.encodedPath)
        assertEquals("Seerah-Telemetry/1", recorded.headers["User-Agent"])

        val body = Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        assertEquals(1, body["schema_version"]?.jsonPrimitive?.int)
        assertEquals("11111111-1111-4111-8111-111111111111", body["install_id"]?.jsonPrimitive?.content)
        assertEquals("1.0.0", body["app_version"]?.jsonPrimitive?.content)
        assertEquals(7, body["app_version_code"]?.jsonPrimitive?.int)
        assertEquals(JsonNull, body["content_version"])
        assertEquals("phone", body["form_factor"]?.jsonPrimitive?.content)

        val events = body["events"]!!.jsonArray
        assertEquals(1, events.size)
        val eventObj = events[0].jsonObject
        assertEquals("22222222-2222-4222-8222-222222222222", eventObj["record_id"]?.jsonPrimitive?.content)
        assertEquals("33333333-3333-4333-8333-333333333333", eventObj["session_id"]?.jsonPrimitive?.content)
        assertEquals(1_765_000_000L, eventObj["client_ts_utc"]?.jsonPrimitive?.content?.toLong())
        assertEquals("text_detail_opened", eventObj["type"]?.jsonPrimitive?.content)
        val payloadObj = eventObj["payload"]!!.jsonObject
        assertEquals("full_narration", payloadObj["kind"]?.jsonPrimitive?.content)
        assertEquals(JsonNull, payloadObj["situation_id"])
    }

    @Test
    fun `uploadBatch classifies 400 and 413 as permanent and 429 or 503 as retryable`() {
        server.enqueue(MockResponse.Builder().code(400).build())
        server.enqueue(MockResponse.Builder().code(413).build())
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "42").build())
        server.enqueue(MockResponse.Builder().code(503).build())

        val uploader = createUploader()
        val batch = listOf(
            BufferedAnalyticsEvent(
                recordId = "rec-1",
                sessionId = "ses-1",
                clientTsUtc = 1_765_000_000L,
                type = "event_opened",
                payloadJson = """{"event_id":"hijrah"}""",
            ),
        )

        assertIs<UploadOutcome.PermanentClientError>(
            uploader.uploadBatch("inst-1", 4, TelemetryFormFactor.TABLET, batch),
        )
        assertIs<UploadOutcome.PermanentClientError>(
            uploader.uploadBatch("inst-1", 4, TelemetryFormFactor.TABLET, batch),
        )
        val rateLimited = assertIs<UploadOutcome.RetryableError>(
            uploader.uploadBatch("inst-1", 4, TelemetryFormFactor.TABLET, batch),
        )
        assertEquals(42L, rateLimited.retryAfterSeconds)

        val unavailable = assertIs<UploadOutcome.RetryableError>(
            uploader.uploadBatch("inst-1", 4, TelemetryFormFactor.TABLET, batch),
        )
        assertEquals(null, unavailable.retryAfterSeconds)
    }

    private fun createUploader(): OkHttpAnalyticsUploader {
        val baseUrl = server.url("/").toString()
        val client = buildHardenedTelemetryOkHttpClient()
            .newBuilder()
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()
        return OkHttpAnalyticsUploader(
            client = client,
            config = TelemetryEndpointConfig(
                baseUrl = baseUrl,
                channel = TelemetryChannel.TEST,
                appVersion = "1.0.0",
                appVersionCode = 7,
            ),
        )
    }
}
