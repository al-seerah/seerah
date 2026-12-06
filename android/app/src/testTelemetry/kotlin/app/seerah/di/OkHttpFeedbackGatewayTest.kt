package app.seerah.di

import app.seerah.analytics.TelemetryFormFactor
import app.seerah.analytics.TelemetryMetadataProvider
import app.seerah.settings.FeedbackCategory
import app.seerah.settings.FeedbackSubmission
import app.seerah.settings.FeedbackSubmitResult
import app.seerah.telemetry.TelemetryChannel
import app.seerah.telemetry.TelemetryEndpointConfig
import java.net.InetAddress
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OkHttpFeedbackGatewayTest {
    private lateinit var server: MockWebServer
    private lateinit var clientCertificates: HandshakeCertificates

    @Before
    fun setUp() {
        val rootCa = HeldCertificate.Builder()
            .certificateAuthority(0)
            .commonName("Seerah Feedback Test Root CA")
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
        server.close()
    }

    @Test
    fun `submit posts expected feedback wire json with 20s hardened client`() = runTest {
        server.enqueue(MockResponse.Builder().code(201).body("""{"status":"created"}""").build())
        val gateway = createGateway(contentVersion = 4, mapVersion = null, coroutineContext)

        assertEquals(20_000, gateway.client.connectTimeoutMillis)
        assertEquals(20_000, gateway.client.readTimeoutMillis)
        assertEquals(20_000, gateway.client.writeTimeoutMillis)
        assertFalse(gateway.client.followRedirects)
        assertEquals(CookieJar.NO_COOKIES, gateway.client.cookieJar)

        val outcome = gateway.submit(
            FeedbackSubmission(
                submissionId = "7f3c8a10-2222-4111-9000-abcdef123456",
                category = FeedbackCategory.SUGGESTION,
                message = "نرجو إضافة توضيح إضافي للموقع.",
            ),
        )
        assertIs<FeedbackSubmitResult.Sent>(outcome)

        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/feedback", recorded.url.encodedPath)
        assertEquals("Seerah-Telemetry/1", recorded.headers["User-Agent"])

        val body = Json.parseToJsonElement(recorded.body!!.utf8()).jsonObject
        assertEquals(1, body["schema_version"]?.jsonPrimitive?.int)
        assertEquals("7f3c8a10-2222-4111-9000-abcdef123456", body["submission_id"]?.jsonPrimitive?.content)
        assertEquals("suggestion", body["category"]?.jsonPrimitive?.content)
        assertEquals("نرجو إضافة توضيح إضافي للموقع.", body["message"]?.jsonPrimitive?.content)
        assertEquals("1.0.0", body["app_version"]?.jsonPrimitive?.content)
        assertEquals(5, body["app_version_code"]?.jsonPrimitive?.int)
        assertEquals(4, body["content_version"]?.jsonPrimitive?.int)
        assertEquals(JsonNull, body["map_version"])
    }

    @Test
    fun `submit maps 200 400 413 429 503 and io failure cleanly`() = runTest {
        server.enqueue(MockResponse.Builder().code(200).build())
        server.enqueue(MockResponse.Builder().code(400).build())
        server.enqueue(MockResponse.Builder().code(413).build())
        server.enqueue(MockResponse.Builder().code(429).build())
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build())

        val gateway = createGateway(contentVersion = null, mapVersion = 2, coroutineContext)
        val submission = FeedbackSubmission("sub-1", null, "test feedback")

        assertIs<FeedbackSubmitResult.Sent>(gateway.submit(submission))
        assertIs<FeedbackSubmitResult.ValidationError>(gateway.submit(submission))
        assertIs<FeedbackSubmitResult.ValidationError>(gateway.submit(submission))
        assertIs<FeedbackSubmitResult.RateLimited>(gateway.submit(submission))
        assertIs<FeedbackSubmitResult.ServerError>(gateway.submit(submission))
        assertIs<FeedbackSubmitResult.NetworkError>(gateway.submit(submission))
    }

    private fun createGateway(
        contentVersion: Int?,
        mapVersion: Int?,
        testContext: kotlin.coroutines.CoroutineContext,
    ): OkHttpFeedbackGateway {
        val baseClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .cookieJar(CookieJar.NO_COOKIES)
            .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
            .build()
        return OkHttpFeedbackGateway(
            baseClient = baseClient,
            config = TelemetryEndpointConfig(
                baseUrl = server.url("/").toString(),
                channel = TelemetryChannel.TEST,
                appVersion = "1.0.0",
                appVersionCode = 5,
            ),
            metadataProvider = object : TelemetryMetadataProvider {
                override suspend fun currentContentVersion(): Int? = contentVersion
                override suspend fun currentMapVersion(): Int? = mapVersion
                override fun formFactor(): TelemetryFormFactor = TelemetryFormFactor.PHONE
            },
            ioDispatcher = UnconfinedTestDispatcher(testContext[kotlinx.coroutines.test.TestCoroutineScheduler]),
        )
    }
}
