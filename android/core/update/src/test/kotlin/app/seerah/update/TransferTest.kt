package app.seerah.update

import app.seerah.content.AppVersionCodeProvider
import app.seerah.content.InstalledPackageInfo
import app.seerah.content.InstalledPackageState
import app.seerah.content.KeyRingState
import app.seerah.content.PackageFailure
import app.seerah.content.PackageInstaller
import app.seerah.content.PackageKind
import app.seerah.content.PackageResult
import app.seerah.content.PackageStorage
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val MIRROR_ONE = "https://release.example/content.zip"
private const val MIRROR_TWO = "https://mirror.example/content.zip"

class TransferTest {
    @get:Rule
    val files = TemporaryFolder()

    @Test
    fun resumesFromTheOriginalMirrorAndIgnoresACancelFromTheOldAttempt() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        val interrupted = harness.token()
        harness.run(
            PackageSource { url, offset, consume ->
                assertEquals(MIRROR_ONE, url)
                assertEquals(0L, offset)
                consume(body(200, byteArrayOf(1, 2)))
            },
        )
        assertEquals(TransferState.Paused(TransferFailure.NETWORK, true), harness.state())
        assertEquals(2L, harness.partial().length())
        assertEquals(UpdateTransferResult.Started, harness.coordinator.resume())
        assertNotEquals(interrupted.attempt, harness.token().attempt)
        assertEquals(UpdateTransferResult.NoActiveTransfer, harness.coordinator.cancel(interrupted))
        harness.run(
            PackageSource { url, offset, consume ->
                assertEquals(MIRROR_ONE, url)
                assertEquals(2L, offset)
                consume(body(206, byteArrayOf(3, 4), "bytes 2-3/4"))
            },
        )
        assertEquals(TransferState.Complete, harness.state())
        assertEquals(1, harness.installs)
        assertNull(harness.store.data.value.transfer)
        assertTrue(harness.directory.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun completingATransferRefreshesTheCachedOfferToUpToDate() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        assertEquals(4L, harness.offer()?.totalDownloadBytes)
        assertEquals(UpdateAvailability.AVAILABLE, harness.offer()?.packages?.single()?.availability)
        harness.run(PackageSource { _, _, consume -> consume(body(200, harness.archive)) })
        assertEquals(TransferState.Complete, harness.state())
        assertEquals(0L, harness.offer()?.totalDownloadBytes)
        val refreshed = harness.offer()?.packages?.single()
        assertEquals(UpdateAvailability.UP_TO_DATE, refreshed?.availability)
        assertEquals(1, refreshed?.installedVersion)
    }

    @Test
    fun badRangeGetsOneFreshRequestAndOverlongResponsesDoNotLeaveBytes() = runTest {
        val directory = files.newFolder()
        val file = File(directory, "fixture").apply { writeBytes(byteArrayOf(1, 2)) }
        val payload = byteArrayOf(1, 2, 3, 4)
        val entry = entry(payload, MIRROR_ONE)
        val offsets = mutableListOf<Long>()
        val runner = PackageDownloadRunner { 100L }
        val rangeThenFull = PackageSource { _, offset, consume ->
            offsets += offset
            if (offset > 0) {
                consume(body(206, byteArrayOf(3, 4), "bytes 1-3/4"))
            } else {
                consume(body(200, payload))
            }
        }
        runner.download(entry, file, rangeThenFull, MIRROR_ONE, {}, {})
        assertEquals(listOf(2L, 0L), offsets)
        assertContentEquals(payload, file.readBytes())

        file.delete()
        val oversized = PackageSource { _, _, consume -> consume(body(200, payload + 5.toByte())) }
        val error = assertFailsWith<TransferProblem> {
            runner.download(entry, file, oversized, MIRROR_ONE, {}, {})
        }
        assertEquals(TransferFailure.INTEGRITY, error.failure)
        assertFalse(file.exists())
    }

    @Test
    fun anUnreachableMirrorFallsBackWithAnEmptyFile() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder(), listOf(MIRROR_ONE, MIRROR_TWO))
        assertEquals(UpdateTransferResult.Started, harness.start())
        harness.run(PackageSource { _, _, consume -> consume(body(200, byteArrayOf(1, 2))) })
        assertEquals(UpdateTransferResult.Started, harness.coordinator.resume())
        val attempts = mutableListOf<Pair<String, Long>>()
        harness.run(
            PackageSource { url, offset, consume ->
                attempts += url to offset
                if (url == MIRROR_ONE) throw IOException("unreachable")
                consume(body(200, harness.archive))
            },
        )
        assertEquals(listOf(MIRROR_ONE to 2L, MIRROR_TWO to 0L), attempts)
        assertEquals(TransferState.Complete, harness.state())
    }

    @Test
    fun sameSerialChangesAreRevalidatedBeforeInstalling() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        harness.run(
            PackageSource { _, _, consume ->
                harness.accept(version = 2)
                consume(body(200, harness.archive))
            },
        )
        assertEquals(0, harness.installs)
        assertEquals(TransferState.Paused(TransferFailure.OFFER_CHANGED, false), harness.state())
        assertNull(harness.store.data.value.transfer)
    }

    @Test
    fun revokedMirrorDoesNotKeepItsPartial() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        harness.run(PackageSource { _, _, consume -> consume(body(200, byteArrayOf(1, 2))) })
        harness.accept(mirrors = listOf(MIRROR_TWO))
        assertEquals(UpdateTransferResult.Started, harness.coordinator.resume())
        harness.run(
            PackageSource { url, offset, consume ->
                assertEquals(MIRROR_TWO, url)
                assertEquals(0L, offset)
                consume(body(200, harness.archive))
            },
        )
        assertEquals(1, harness.installs)
    }

    @Test
    fun installSpaceFailureKeepsACompleteArchiveForTheNextTap() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        harness.installFailure = PackageFailure.InsufficientStorage(10, 1)
        assertEquals(UpdateTransferResult.Started, harness.start())
        harness.run(PackageSource { _, _, consume -> consume(body(200, harness.archive)) })
        assertEquals(TransferState.Paused(TransferFailure.STORAGE, true, neededBytes = 10L), harness.state())
        assertContentEquals(harness.archive, harness.partial().readBytes())
        harness.open()
        assertEquals(TransferState.Paused(TransferFailure.STORAGE, true, neededBytes = 10L), harness.state())
        harness.installFailure = null
        assertEquals(UpdateTransferResult.Started, harness.coordinator.resume())
        harness.run(PackageSource { _, _, _ -> error("already downloaded") })
        assertEquals(1, harness.installs)
        assertEquals(TransferState.Complete, harness.state())
    }

    @Test
    fun installedSlotIsTheAuthorityWhenRestartingAfterACommit() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        val token = harness.token()
        harness.installed = installed(1, harness.key)
        val reopened = harness.open()
        assertFalse(reopened.isAuthorized(token))
        assertEquals(TransferState.Complete, harness.state())
        assertNull(harness.store.data.value.transfer)
        assertEquals(UpdateTransferResult.NoActiveTransfer, reopened.resume())
    }

    @Test
    fun cancellationDuringDispatchRevokesAuthorizationBeforeStoppingTheOsJob() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        val dispatch = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        harness.scheduler.enqueue = {
            dispatch.complete(Unit)
            release.await()
        }
        val start = async { harness.start() }
        dispatch.await()
        val token = harness.token()
        val cancel = async { harness.coordinator.cancel() }
        release.complete(Unit)
        assertEquals(UpdateTransferResult.Started, start.await())
        assertEquals(UpdateTransferResult.Cancelled, cancel.await())
        assertFalse(harness.coordinator.isAuthorized(token))
        assertNull(harness.scheduler.scheduled)
        harness.coordinator.run(token, PackageSource { _, _, _ -> error("revoked callback") })
    }

    @Test
    fun cancellationWaitsForTheWriterBeforeReleasingItsFile() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val runner = async {
            harness.run(
                PackageSource { _, _, consume ->
                    consume(body(200, harness.archive))
                    entered.complete(Unit)
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) { release.await() }
                    }
                },
            )
        }
        entered.await()
        val file = harness.partial()
        try {
            assertEquals(UpdateTransferResult.Cancelled, harness.coordinator.cancel())
            assertTrue(file.exists())
            assertEquals(UpdateTransferResult.Busy, harness.start())
            assertEquals(TransferState.Cancelled, harness.state())
        } finally {
            release.complete(Unit)
        }
        runner.join()
        assertFalse(file.exists())
        assertEquals(0, harness.installs)
    }

    @Test
    fun cancelDoesNotWaitForARunningInstall() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        val installing = CompletableDeferred<Unit>()
        harness.installGate = {
            installing.complete(Unit)
            awaitCancellation()
        }
        assertEquals(UpdateTransferResult.Started, harness.start())
        val runner = async { harness.run(PackageSource { _, _, consume -> consume(body(200, harness.archive)) }) }
        installing.await()
        val file = harness.partial()
        assertEquals(UpdateTransferResult.Cancelled, harness.coordinator.cancel())
        runner.join()
        assertEquals(TransferState.Cancelled, harness.state())
        assertEquals(0, harness.installs)
        assertNull(harness.store.data.value.transfer)
        assertFalse(file.exists())
    }

    @Test
    fun connectivityStopCancelsTheWriterAndSameTokenRetryWaitsForCleanup() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        assertEquals(UpdateTransferResult.Started, harness.start())
        val token = harness.token()
        val running = RunningUpdateJobs()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val interrupted = launch(start = CoroutineStart.LAZY) {
            harness.coordinator.run(
                token,
                PackageSource { _, _, _ ->
                    entered.complete(Unit)
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) { release.await() }
                    }
                },
            )
        }
        running.start(token, interrupted)
        interrupted.start()
        entered.await()

        val retried = CompletableDeferred<Unit>()
        val retryToken = token.copy()
        val retry = launch(start = CoroutineStart.LAZY) {
            harness.coordinator.run(
                retryToken,
                PackageSource { _, offset, consume ->
                    assertEquals(0L, offset)
                    retried.complete(Unit)
                    consume(body(200, harness.archive))
                },
            )
        }
        try {
            // The platform delivers stop with a different callback object carrying the same token.
            running.stop(token.copy())
            assertTrue(interrupted.isCancelled)
            assertTrue(harness.coordinator.mayRetry(retryToken))
            running.start(retryToken, retry)
            retry.start()
            testScheduler.runCurrent()
            assertFalse(retried.isCompleted)
            assertFalse(retry.isCompleted)
        } finally {
            release.complete(Unit)
        }
        interrupted.join()
        retry.join()
        assertFalse(running.removeIfOwner(token, interrupted))
        assertTrue(running.removeIfOwner(token, retry))
        assertTrue(retried.isCompleted)
        assertEquals(TransferState.Complete, harness.state())
        assertEquals(1, harness.installs)
    }

    @Test
    fun installationEmitsInstallingStateAndDownloadSpacePrecheckCarriesNeededBytes() = runTest {
        val harness = TransferHarness(backgroundScope, files.newFolder())
        val enteredInstall = CompletableDeferred<Unit>()
        val releaseInstall = CompletableDeferred<Unit>()
        harness.installGate = {
            enteredInstall.complete(Unit)
            releaseInstall.await()
        }
        assertEquals(UpdateTransferResult.Started, harness.start())
        val job = launch { harness.run(PackageSource { _, _, consume -> consume(body(200, harness.archive)) }) }
        enteredInstall.await()
        assertEquals(TransferState.Installing(PackageKind.CONTENT), harness.state())
        releaseInstall.complete(Unit)
        job.join()
        assertEquals(TransferState.Complete, harness.state())

        val lowSpaceDir = files.newFolder()
        val entry = entry(harness.archive, MIRROR_ONE)
        val runner = PackageDownloadRunner { 2L }
        val error = assertFailsWith<TransferProblem> {
            runner.download(entry, File(lowSpaceDir, "low"), PackageSource { _, _, _ -> }, null, {}, {})
        }
        assertEquals(TransferFailure.STORAGE, error.failure)
        assertEquals(harness.archive.size.toLong(), error.neededBytes)
    }
}

private class TransferHarness(
    scope: CoroutineScope,
    val directory: File,
    private val mirrors: List<String> = listOf(MIRROR_ONE),
) {
    val key = TestKey.generate("test")
    val archive = byteArrayOf(1, 2, 3, 4)
    val store = MemoryStore()
    private val runtime = UpdateRuntime(store, scope)
    private val parser = UpdateIndexParser(verifier { listOf(key) }, UpdateChannel.TEST)
    private val config = UpdateConfig("https://index.example/v1/test/", UpdateChannel.TEST)
    val scheduler = TestScheduler()
    var installed: InstalledPackageInfo? = null
    var installFailure: PackageFailure? = null
    var installGate: suspend () -> Unit = {}
    var installs = 0
        private set

    private val eligibility = UpdateEligibility(
        parser,
        { KeyRingState.Configured(listOf(key.trusted)) },
        object : PackageStorage {
            override fun observeInstalled(kind: PackageKind) = MutableStateFlow(InstalledPackageState.NotInstalled)
            override suspend fun currentInstalled(kind: PackageKind) = installed
            override suspend fun readActiveMapMetadata(info: InstalledPackageInfo) = error("not needed")
        },
        object : AppVersionCodeProvider {
            override suspend fun currentVersionCode() = 1L
        },
    )

    val coordinator = open()

    fun open() = UpdateTransferCoordinator(
        runtime,
        config,
        eligibility,
        scheduler,
        object : PackageInstaller {
            override suspend fun install(
                archiveFile: File,
                expectedKind: PackageKind?,
                expectedVersion: Int?,
            ): PackageResult<InstalledPackageInfo> {
                assertContentEquals(archive, archiveFile.readBytes())
                assertEquals(PackageKind.CONTENT, expectedKind)
                installFailure?.let { return PackageResult.Failure(it) }
                installGate()
                installs++
                return PackageResult.Success(installed(requireNotNull(expectedVersion), key).also { installed = it })
            }
        },
        PackageDownloadRunner { 100L },
        directory,
    )

    suspend fun accept(version: Int = 1, mirrors: List<String> = this.mirrors): OfferId {
        val bytes = key.index(1, version = version, archive = archive, mirrors = mirrors)
        val index = parser.parse(bytes)
        store.updateData { it.copy(accepted = AcceptedUpdate.from(index, bytes, UpdateCheckTime(1, 1, 1))) }
        return eligibility.evaluate(index, bytes, listOf(key.trusted)).id
    }

    suspend fun start() = coordinator.start(accept())

    fun token() = requireNotNull(store.data.value.transfer).token(config.channel)

    fun offer() = runtime.state.value.offer

    fun state() = runtime.state.value.transfer

    fun partial() = File(directory, requireNotNull(store.data.value.transfer?.partial).fileName)

    suspend fun run(source: PackageSource) {
        coordinator.run(token(), source)
        scheduler.scheduled = null
    }
}

private class TestScheduler : TransferScheduler {
    var scheduled: TransferToken? = null
    var enqueue: suspend () -> Unit = {}
    override suspend fun pending(token: TransferToken): Boolean = scheduled == token
    override suspend fun schedule(token: TransferToken, bytes: Long): Boolean {
        enqueue()
        scheduled = token
        return true
    }
    override suspend fun cancel(token: TransferToken) {
        if (scheduled == token) scheduled = null
    }
}

private fun body(code: Int, bytes: ByteArray, range: String? = null): PackageResponse =
    PackageResponse(code, null, range, null, bytes.inputStream())

private fun entry(bytes: ByteArray, vararg mirrors: String): IndexEntry = IndexEntry(
    PackageKind.CONTENT,
    1,
    1,
    bytes.size.toLong(),
    MessageDigest.getInstance("SHA-256").digest(bytes).toHexString(),
    mirrors.toList(),
)
