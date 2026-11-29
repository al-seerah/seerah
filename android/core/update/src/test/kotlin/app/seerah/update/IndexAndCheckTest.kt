package app.seerah.update

import androidx.datastore.core.DataStore
import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.Ed25519Verifier
import app.seerah.content.InstalledPackageInfo
import app.seerah.content.InstalledPackageState
import app.seerah.content.InvalidPackageCause
import app.seerah.content.KeyRingState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import app.seerah.content.TrustedPublicKey
import app.seerah.content.VerifyOutcome
import java.io.IOException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test

class IndexAndCheckTest {
    @Test
    fun pythonIndexAndReaderCorpusVerifyInKotlin() {
        val keyFile = Json.parseToJsonElement(fixture("trusted-keys.json").decodeToString()).jsonObject
        val key = keyFile.getValue("keys").jsonArray.single().jsonObject
        val publicBytes = Base64.getDecoder().decode(key.getValue("public_key_base64").jsonPrimitive.content)
        val public = KeyFactory.getInstance("Ed25519").generatePublic(
            X509EncodedKeySpec(
                "302a300506032b6570032100".chunked(2).map {
                    it.toInt(16).toByte()
                }.toByteArray() + publicBytes,
            ),
        )
        val identity = TestKey(key.getValue("key_id").jsonPrimitive.content, public)
        val verifier = verifier { listOf(identity) }
        val parser = UpdateIndexParser(verifier, UpdateChannel.TEST)
        val golden = IndexBytes(fixture("valid-index-v1.json"), fixture("valid-index-v1.sig"))
        val verified = parser.parse(golden)
        assertEquals(1, verified.serial)
        assertEquals(listOf(PackageKind.CONTENT, PackageKind.MAP), verified.entries.map { it.kind })
        for (entry in verified.entries) {
            val archive = fixture("valid-${entry.kind.wireName}-v1.zip")
            assertEquals(archive.size.toLong(), entry.size)
            assertEquals(fingerprint(archive), entry.sha256)
        }
        val cases = Json.parseToJsonElement(fixture("index-parity/expected.json").decodeToString()).jsonObject
        for ((name, expected) in cases) {
            val bytes = IndexBytes(fixture("index-parity/$name.raw"), fixture("index-parity/$name.sig"))
            assertIs<VerifyOutcome.Verified>(verifier.verify(bytes.signature, bytes.json), name)
            if (expected.jsonPrimitive.boolean) {
                assertEquals(verified.entries.map { it.kind }, parser.parse(bytes).entries.map { it.kind }, name)
            } else {
                assertFailsWith<CheckFailed>(name) { parser.parse(bytes) }
            }
        }
    }

    @Test
    fun verifiesBeforeParsingAndDistinguishesUnsupportedFormats() {
        val key = TestKey.generate("test-key")
        val parser = UpdateIndexParser(verifier { listOf(key) }, UpdateChannel.TEST)
        val badUtf = IndexBytes(byteArrayOf(0xff.toByte()), ByteArray(INDEX_SIGNATURE_BYTES))
        assertEquals(UpdateCheckFailure.INDEX_SIGNATURE, assertFailsWith<CheckFailed> { parser.parse(badUtf) }.reason)
        val unsupported = key.index(serial = 1, format = 2)
        assertEquals(
            UpdateCheckFailure.UNSUPPORTED_FORMAT,
            assertFailsWith<CheckFailed> {
                parser.parse(unsupported)
            }.reason,
        )
        val stableParser = UpdateIndexParser(verifier { listOf(key) }, UpdateChannel.STABLE)
        assertEquals(
            UpdateCheckFailure.INVALID_INDEX,
            assertFailsWith<CheckFailed> {
                stableParser.parse(key.index(1))
            }.reason,
        )
    }

    @Test
    fun checkedStateSurvivesNetworkAndStorageFailureAndRejectsLowerSerial() = runTest {
        val key = TestKey.generate("test-key")
        val harness = Harness(key, backgroundScope)
        harness.next = key.index(4)
        val first = assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow())
        val stored = harness.store.data.value
        harness.next = key.index(3)
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.STALE_INDEX), harness.repo.checkNow())
        harness.read = { throw IOException("offline") }
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK), harness.repo.checkNow())
        harness.read = { key.index(5) }
        harness.store.rejectWrites = true
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE), harness.repo.checkNow())
        assertEquals(stored, harness.store.data.value)
        assertEquals(first.offer, harness.repo.observeState().value.offer)
        harness.store.rejectWrites = false
        harness.read = { key.index(4, version = 2) }
        val changed = assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow())
        assertNotEquals(first.offer.id, changed.offer.id)
        assertEquals(2, changed.offer.packages.single().availableVersion)
    }

    @Test
    fun aSavedIndexTheParserNowRejectsKeepsItsSerialFloorAndCanBeReplaced() = runTest {
        val key = TestKey.generate("test-key")
        val rejected = key.index(5, format = 2)
        val saved = AcceptedUpdate(
            payload = Base64.getEncoder().encodeToString(rejected.json),
            signature = Base64.getEncoder().encodeToString(rejected.signature),
            serial = 5,
            keyId = key.id,
            fingerprint = key.trusted.publicKeySha256,
            checkedAt = UpdateCheckTime(1, 1, 1),
        )
        val harness = Harness(key, backgroundScope, MemoryStore(SavedUpdateState(accepted = saved)))
        harness.next = key.index(4)
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.STALE_INDEX), harness.repo.checkNow())
        harness.next = key.index(6)
        assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow())
        assertEquals(6, harness.store.data.value.accepted?.serial)
    }

    @Test
    fun keyRemovalResetsTheSerialFloorAndInstalledFingerprintControlsEligibility() = runTest {
        val old = TestKey.generate("same-id")
        val replacement = TestKey.generate("same-id")
        val harness = Harness(old, backgroundScope)
        harness.next = old.index(50)
        assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow())
        harness.keys = listOf(replacement)
        harness.installed = installed(10, old)
        harness.next = replacement.index(1, minAppVersion = 2)
        val incompatible = assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow()).offer
        assertEquals(UpdateAvailability.NEEDS_NEWER_APP, incompatible.packages.single().availability)
        harness.next = replacement.index(1)
        val offer = assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow()).offer
        assertEquals(UpdateAvailability.AVAILABLE, offer.packages.single().availability)
        assertEquals(42L, offer.totalDownloadBytes)
        harness.installed = installed(10, replacement)
        val upToDate = assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow()).offer
        assertEquals(UpdateAvailability.UP_TO_DATE, upToDate.packages.single().availability)
        assertEquals(0L, upToDate.totalDownloadBytes)
    }

    @Test
    fun savedOfferIsReverifiedAndUnconfiguredRingDoesNotFetch() = runTest {
        val key = TestKey.generate("key")
        val harness = Harness(key, backgroundScope)
        assertIs<UpdateCheckResult.Checked>(harness.repo.checkNow())
        val saved = requireNotNull(harness.store.data.value.accepted)
        val tampered = saved.copy(signature = Base64.getEncoder().encodeToString(ByteArray(64)))
        val reopened = Harness(key, backgroundScope, MemoryStore(SavedUpdateState(accepted = tampered)))
        val restored = reopened.repo.observeState().first { !it.isLoading }
        assertNull(restored.offer)
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.LOCAL_STATE), restored.latestCheck)
        reopened.keys = emptyList()
        assertEquals(UpdateCheckResult.Failed(UpdateCheckFailure.KEY_RING_UNAVAILABLE), reopened.repo.checkNow())
        assertEquals(0, reopened.requests)
    }

    @Test
    fun manualAndAutomaticShareOneRequestAfterGatesAllowJoining() = runTest {
        val key = TestKey.generate("key")
        val harness = Harness(key, backgroundScope)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        harness.read = {
            started.complete(Unit)
            release.await()
            key.index(1)
        }
        val manual = async { harness.repo.checkNow() }
        started.await()
        harness.skip = UpdateCheckSkip.DATA_RESTRICTED
        assertEquals(UpdateCheckResult.Skipped(UpdateCheckSkip.DATA_RESTRICTED), harness.repo.checkIfDue())
        harness.skip = null
        val automatic = async { harness.repo.checkIfDue() }
        testScheduler.runCurrent()
        release.complete(Unit)
        assertIs<UpdateCheckResult.Checked>(manual.await())
        assertEquals(manual.await(), automatic.await())
        assertEquals(1, harness.requests)
        assertEquals(UpdateCheckResult.Skipped(UpdateCheckSkip.NOT_DUE), harness.repo.checkIfDue())
    }

    @Test
    fun foregroundPolicyUsesElapsedTimeAndRebootFallsBackToWallTime() {
        val day = 86_400_000L
        val saved = UpdateCheckTime(1, 100, day)
        assertEquals(false, isCheckDue(saved, UpdateCheckTime(1, day, day * 2)))
        assertEquals(true, isCheckDue(saved, UpdateCheckTime(1, day + 100, 0)))
        assertEquals(true, isCheckDue(saved, UpdateCheckTime(2, 10, day * 2)))
        assertEquals(true, isCheckDue(saved, UpdateCheckTime(null, 10, day - 1)))
        assertEquals(UpdateCheckSkip.OFFLINE, networkSkip(validated = false, metered = true, restricted = true))
        assertEquals(UpdateCheckSkip.DATA_RESTRICTED, networkSkip(validated = true, metered = true, restricted = true))
        assertNull(networkSkip(validated = true, metered = false, restricted = true))
        assertNull(networkSkip(validated = true, metered = true, restricted = false))
    }

    @Test
    fun transportKeepsTheIndexOnItsOriginAndSendsNoIdentifiers() = runBlocking {
        val received = mutableListOf<String>()
        val builder = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            received.add(request.url.encodedPath)
            assertEquals("identity", request.header("Accept-Encoding"))
            assertEquals("Seerah-Update/1", request.header("User-Agent"))
            for (header in listOf("Cookie", "Authorization", "If-None-Match", "If-Modified-Since")) {
                assertNull(request.header(header))
            }
            val result = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
            when (request.url.encodedPath) {
                "/v1/test/index.json" -> result.code(302).header("Location", "/current.json").body("".toResponseBody())
                "/current.json" -> result.code(200).body("body".toResponseBody())
                else -> result.code(200).body(ByteArray(64).toResponseBody())
            }
            result.build()
        }
        val config = UpdateConfig("https://example.test/v1/test/", UpdateChannel.TEST)
        val bytes = UpdateHttpClient(config, builder).fetch()
        assertContentEquals("body".encodeToByteArray(), bytes.json)
        assertEquals(listOf("/v1/test/index.json", "/current.json", "/v1/test/index.sig"), received)
        for (location in listOf("https://elsewhere.test/index.json", "http://example.test/index.json", "/data?key=1")) {
            val redirects = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(302).message("test").header("Location", location).body("".toResponseBody()).build()
            }
            assertFailsWith<IOException> { UpdateHttpClient(config, redirects).fetch() }
        }
    }
}

private fun fixture(name: String): ByteArray =
    requireNotNull(IndexAndCheckTest::class.java.getResourceAsStream("/fixtures/$name")).use { it.readBytes() }

private fun fingerprint(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

internal data class TestKey(val id: String, val public: PublicKey, val private: PrivateKey? = null) {
    private val raw = public.encoded.takeLast(32).toByteArray()
    val trusted = TrustedPublicKey(id, raw, fingerprint(raw))

    fun index(
        serial: Int,
        version: Int = 1,
        minAppVersion: Int = 1,
        format: Int = 1,
        archive: ByteArray? = null,
        mirrors: List<String> = listOf("https://release.example/content.zip"),
    ): IndexBytes {
        val digest = archive?.let(::fingerprint) ?: "0".repeat(64)
        val size = archive?.size ?: 42
        val urls = JsonArray(mirrors.map(::JsonPrimitive))
        val json = """
            {"format":$format,"channel":"test","serial":$serial,"created":"2026-01-01T00:00:00Z","key_id":"$id",
             "packages":[{"kind":"content","version":$version,"min_app_version":$minAppVersion,
             "sha256":"$digest","size":$size,"urls":$urls}]}
        """.trimIndent().encodeToByteArray()
        val signature = Signature.getInstance("Ed25519").run {
            initSign(requireNotNull(private))
            update(json)
            sign()
        }
        return IndexBytes(json, signature)
    }

    companion object {
        fun generate(id: String): TestKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair().let {
            TestKey(id, it.public, it.private)
        }
    }
}

internal fun verifier(keys: () -> List<TestKey>): Ed25519Verifier = object : Ed25519Verifier {
    override fun verify(rawSignature: ByteArray, rawManifestBytes: ByteArray): VerifyOutcome {
        val signer = keys().find {
            Signature.getInstance("Ed25519").run {
                initVerify(it.public)
                update(rawManifestBytes)
                try {
                    verify(rawSignature)
                } catch (_: java.security.SignatureException) {
                    false
                }
            }
        }
        return if (signer != null) {
            VerifyOutcome.Verified(signer.id, signer.trusted.publicKeySha256)
        } else {
            VerifyOutcome.Failed(PackageFailure.InvalidPackage(InvalidPackageCause.INVALID_SIGNATURE, "No match."))
        }
    }
}

internal class MemoryStore(initial: SavedUpdateState = SavedUpdateState()) : DataStore<SavedUpdateState> {
    override val data = MutableStateFlow(initial)
    var rejectWrites = false
    override suspend fun updateData(transform: suspend (SavedUpdateState) -> SavedUpdateState): SavedUpdateState {
        if (rejectWrites) throw IOException("check storage write failed")
        return transform(data.value).also { data.value = it }
    }
}

private class Harness(initial: TestKey, scope: CoroutineScope, val store: MemoryStore = MemoryStore()) {
    var keys = listOf(initial)
    var next = initial.index(1)
    var skip: UpdateCheckSkip? = null
    var requests = 0
    var installed: InstalledPackageInfo? = null
    var read: suspend () -> IndexBytes = { next }
    private val parser = UpdateIndexParser(verifier { keys }, UpdateChannel.TEST)
    val repo = DefaultUpdateRepository(
        source = {
            requests++
            read()
        },
        parser = parser,
        runtime = UpdateRuntime(store, scope),
        eligibility = UpdateEligibility(
            parser,
            keyRing = {
                if (keys.isEmpty()) KeyRingState.Unconfigured else KeyRingState.Configured(keys.map { it.trusted })
            },
            packages = object : PackageStorage {
                override suspend fun currentInstalled(kind: PackageKind) = installed
                override fun observeInstalled(kind: PackageKind) = MutableStateFlow(InstalledPackageState.NotInstalled)
                override suspend fun readActiveMapMetadata(info: InstalledPackageInfo) = error("unused in checker")
            },
            appVersion = object : AppVersionCodeProvider {
                override suspend fun currentVersionCode() = 1L
            },
        ),
        clock = { UpdateCheckTime(1, 100, 10_000) },
        network = { skip },
        transfers = object : UpdateTransferActions {
            override suspend fun start(offer: OfferId): UpdateTransferResult = error("unused in checker")
            override suspend fun resume(): UpdateTransferResult = error("unused in checker")
            override suspend fun cancel(): UpdateTransferResult = error("unused in checker")
        },
    )
}

internal fun installed(version: Int, key: TestKey) = InstalledPackageInfo(
    kind = PackageKind.CONTENT,
    version = version,
    generation = 1,
    keyId = key.id,
    publicKeySha256 = key.trusted.publicKeySha256,
    rootDirPath = "content",
    dataDirPath = "content/data",
    retainedArchivePath = "content/package.zip",
)
