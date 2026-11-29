package app.seerah.update

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.KeyRingState
import app.seerah.content.PackageInstaller
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedKeyRingSource
import app.seerah.update.di.UpdateConnection
import app.seerah.update.di.UpdateNetworkModule
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.signature.Ed25519PrivateKey
import com.google.crypto.tink.signature.Ed25519PublicKey
import com.google.crypto.tink.subtle.Ed25519Sign
import com.google.crypto.tink.util.Bytes
import com.google.crypto.tink.util.SecretBytes
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import java.io.File
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@HiltAndroidTest
@UninstallModules(UpdateNetworkModule::class)
@RunWith(AndroidJUnit4::class)
class UpdateDeviceTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @BindValue
    lateinit var config: UpdateConfig

    @BindValue
    @field:UpdateConnection
    lateinit var https: OkHttpClient

    @Inject
    lateinit var repository: UpdateRepository

    @Inject
    lateinit var storage: PackageStorage

    @Inject
    lateinit var installer: PackageInstaller

    @Inject
    lateinit var keyRing: TrustedKeyRingSource

    @Inject
    lateinit var appVersion: AppVersionCodeProvider

    @Test
    fun visibleUserActionSchedulesAndResumesARealSignedUpdate() = runBlocking {
        MockWebServer().use { server ->
            val address = InetAddress.getByName("127.0.0.1")
            val certificate = HeldCertificate.Builder().addSubjectAlternativeName(address.hostAddress!!).build()
            val serverTls = HandshakeCertificates.Builder().heldCertificate(certificate).build()
            server.useHttps(serverTls.sslSocketFactory())
            server.start(address, 0)
            val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
            // Call the method retained by the minified library directly.
            https = updateClient(OkHttpClient.Builder())
                .sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
                .build()
            config = UpdateConfig("https://127.0.0.1:${server.port}/v1/test/", UpdateChannel.TEST)
            val context = ApplicationProvider.getApplicationContext<Context>()
            assertIs<HiltTestApplication>(context.applicationContext)
            assertTrue(File(context.filesDir, "content").deleteRecursively())
            assertTrue(File(context.noBackupFilesDir, "updates/test").deleteRecursively())
            hilt.inject()
            assertTrue(appVersion.currentVersionCode() >= 1L)
            val key = assertIs<KeyRingState.Configured>(keyRing.currentKeyRing()).keys.single()
            assertEquals("rfc8032-test-1", key.keyId)
            val previous = File(context.cacheDir, "installed-content.zip").apply {
                writeBytes(fixture("valid-content-v1.zip"))
            }
            assertIs<PackageResult.Success<*>>(installer.install(previous, PackageKind.CONTENT, 1))
            assertEquals(1, storage.currentInstalled(PackageKind.CONTENT)?.version)
            val archive = fixture("valid-content-v2.zip")
            val hash = MessageDigest.getInstance("SHA-256").digest(archive).toHexString()
            val url = "https://127.0.0.1:${server.port}/content.zip"
            val json = """
                {"format":1,"channel":"test","serial":1,"created":"2026-01-01T00:00:00Z","key_id":"${key.keyId}",
                "packages":[{"kind":"content","version":2,"min_app_version":1,"sha256":"$hash",
                "size":${archive.size},"urls":["$url"]}]}
            """.trimIndent().encodeToByteArray()
            val publicKey = Ed25519PublicKey.create(Bytes.copyFrom(key.copyBytes()))
            // Public RFC 8032 Test 1 seed. This is confined to the isolated test APK.
            val seed = "9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60".hexToByteArray()
            val privateKey = Ed25519PrivateKey.create(
                publicKey,
                SecretBytes.copyFrom(seed, InsecureSecretKeyAccess.get()),
            )
            val signature = Ed25519Sign.create(privateKey).sign(json)
            val split = archive.size / 2
            val archiveRequests = AtomicInteger()
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val data = when (request.url.encodedPath) {
                        "/v1/test/index.json" -> json

                        "/v1/test/index.sig" -> signature

                        "/content.zip" -> return when (archiveRequests.incrementAndGet()) {
                            1 -> MockResponse.Builder().body(Buffer().write(archive))
                                .onResponseBody(SocketEffect.CloseSocket()).build()

                            2 -> if (request.headers["Range"] == "bytes=$split-") {
                                MockResponse.Builder().code(206)
                                    .addHeader("Content-Range", "bytes $split-${archive.lastIndex}/${archive.size}")
                                    .body(Buffer().write(archive, split, archive.size - split)).build()
                            } else {
                                MockResponse.Builder().code(400).build()
                            }

                            else -> MockResponse.Builder().code(400).build()
                        }

                        else -> return MockResponse.Builder().code(404).build()
                    }
                    return MockResponse.Builder().body(Buffer().write(data)).build()
                }
            }

            ActivityScenario.launch(UpdateTestActivity::class.java).use {
                val offer = assertIs<UpdateCheckResult.Checked>(repository.checkNow()).offer
                assertEquals(archive.size.toLong(), offer.totalDownloadBytes)
                assertEquals(UpdateTransferResult.Started, repository.startDownload(offer.id))
                assertEquals(TransferState.Paused(TransferFailure.NETWORK, true), awaitTransfer())
                val partial = File(context.noBackupFilesDir, "updates/test/archives").listFiles().orEmpty().single()
                assertEquals(split.toLong(), partial.length(), "Saved partial archive size")
                assertEquals(1, storage.currentInstalled(PackageKind.CONTENT)?.version)
                val resumed = withTimeout(10_000) {
                    var result = repository.resumeDownload()
                    while (result == UpdateTransferResult.AlreadyActive) {
                        delay(100)
                        result = repository.resumeDownload()
                    }
                    result
                }
                assertEquals(UpdateTransferResult.Started, resumed)
                assertEquals(TransferState.Complete, awaitTransfer())
                assertEquals(2, storage.currentInstalled(PackageKind.CONTENT)?.version)
                assertEquals(2, archiveRequests.get())
            }
        }
    }

    private suspend fun awaitTransfer(): TransferState = withTimeout(60_000) {
        repository.observeState().first {
            it.transfer is TransferState.Complete || it.transfer is TransferState.Failed ||
                it.transfer is TransferState.Paused
        }.transfer
    }

    private fun fixture(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/fixtures/$name")).use { it.readBytes() }
}
