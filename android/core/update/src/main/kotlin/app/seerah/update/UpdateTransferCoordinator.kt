package app.seerah.update

import app.seerah.content.PackageFailure
import app.seerah.content.PackageInstaller
import app.seerah.content.PackageResult
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal interface UpdateTransferActions {
    suspend fun start(offer: OfferId): UpdateTransferResult
    suspend fun resume(): UpdateTransferResult
    suspend fun cancel(): UpdateTransferResult
}

/** Owns one persisted authorization and one archive writer in this process. */
internal class UpdateTransferCoordinator(
    private val runtime: UpdateRuntime,
    private val config: UpdateConfig,
    private val eligibility: UpdateEligibility,
    private val scheduler: TransferScheduler,
    private val installer: PackageInstaller,
    private val download: PackageDownloadRunner,
    private val directory: File,
) : UpdateTransferActions {
    private val lock = runtime.coordinator
    private val store = runtime.store
    private val io = runtime.scope.coroutineContext.minusKey(Job)

    private var owner: Writer? = null

    @Volatile
    private var runnable: TransferToken? = null

    private val restore = runtime.scope.launch {
        doAction {
            val saved = store.data.first()
            val plan = saved.transfer
            if (plan != null) {
                try {
                    val pending = pending(saved, plan)
                    when {
                        pending.isEmpty() -> finish(TransferState.Complete)

                        plan.paused != null ->
                            state(TransferState.Paused(plan.paused, true, plan.pausedNeededBytes))

                        scheduler.pending(plan.token(config.channel)) -> {
                            runnable = plan.token(config.channel)
                            state(TransferState.Queued(plan.totalBytes))
                        }

                        else -> pause(plan, TransferFailure.INTERRUPTED)
                    }
                } catch (problem: TransferProblem) {
                    if (problem.failure == TransferFailure.OFFER_CHANGED) finish(stale()) else throw problem
                }
            }
            cleanFiles(store.data.first().transfer?.partial?.fileName)
            UpdateTransferResult.NoActiveTransfer
        }
    }

    override suspend fun start(offer: OfferId): UpdateTransferResult = afterRestore {
        val saved = store.data.first()
        val previous = saved.transfer
        if (busy(previous)) {
            return@afterRestore if (previous?.offer == offer.digest && runnable != null) {
                UpdateTransferResult.AlreadyActive
            } else {
                UpdateTransferResult.Busy
            }
        }
        val approved = saved.accepted ?: return@afterRestore UpdateTransferResult.StaleOffer
        val keys = eligibility.trustedKeys()
        if (!approved.signer.isTrusted(keys)) return@afterRestore UpdateTransferResult.StaleOffer
        val index = eligibility.read(approved)
        val current = eligibility.evaluate(index, approved.bytes(), keys)
        runtime.state.update { it.copy(offer = current) }
        if (current.id != offer || current.totalDownloadBytes == 0L) return@afterRestore UpdateTransferResult.StaleOffer
        val selected = current.packages.filter { it.availability == UpdateAvailability.AVAILABLE }
        val retained = previous?.takeIf { it.offer == offer.digest }?.partial
        val plan = TransferPlan(
            previous?.takeIf { it.offer == offer.digest }?.id ?: newId(),
            newId(),
            offer.digest,
            approved,
            selected.map { it.kind.wireName },
            current.totalDownloadBytes,
            retained,
        )
        dispatch(plan, current.totalDownloadBytes)
    }

    override suspend fun resume(): UpdateTransferResult = afterRestore {
        val saved = store.data.first()
        val previous = saved.transfer ?: return@afterRestore UpdateTransferResult.NoActiveTransfer
        if (busy(previous)) return@afterRestore UpdateTransferResult.AlreadyActive
        val pending = try {
            pending(saved, previous)
        } catch (problem: TransferProblem) {
            if (problem.failure != TransferFailure.OFFER_CHANGED) throw problem
            finish(stale())
            return@afterRestore UpdateTransferResult.StaleOffer
        }
        if (pending.isEmpty()) {
            finish(TransferState.Complete)
            return@afterRestore UpdateTransferResult.NoActiveTransfer
        }
        val partial = previous.partial
        val resumableEntry = pending.firstOrNull { fileName(it) == partial?.fileName && partial.mirror in it.urls }
        val onDisk = resumableEntry?.let { File(directory, fileName(it)).length().coerceAtMost(it.size) } ?: 0L
        dispatch(
            previous.copy(attempt = newId(), paused = null, pausedNeededBytes = null),
            (pending.sumOf { it.size } - onDisk).coerceAtLeast(0),
        )
    }

    override suspend fun cancel(): UpdateTransferResult = cancel(null)

    suspend fun cancel(token: TransferToken?): UpdateTransferResult = afterRestore {
        val saved = store.data.first()
        val plan = saved.transfer ?: return@afterRestore UpdateTransferResult.NoActiveTransfer
        val current = plan.token(config.channel)
        if (token != null && token != current) return@afterRestore UpdateTransferResult.NoActiveTransfer
        save(null)
        val refreshedOffer = refreshOffer(saved.accepted)
        runtime.state.update { it.copy(offer = refreshedOffer, transfer = TransferState.Cancelled) }
        owner?.takeIf { it.token == current }?.job?.cancel()
        if (owner == null) cleanFiles(null)
        scheduler.cancel(current)
        UpdateTransferResult.Cancelled
    }

    fun mayRetry(token: TransferToken): Boolean = token == runnable

    suspend fun isAuthorized(token: TransferToken): Boolean {
        restore.join()
        return try {
            lock.withLock { activePlan(token) != null }
        } catch (_: IOException) {
            localFailure()
            false
        } catch (_: UnsupportedUpdateStateVersion) {
            localFailure()
            false
        }
    }

    fun stopped(token: TransferToken, reason: TransferFailure) {
        runtime.scope.launch {
            interrupt(token, reason)
        }
    }

    suspend fun interrupt(token: TransferToken, reason: TransferFailure) {
        afterRestore {
            activePlan(token)?.let { pause(it, reason) }
            UpdateTransferResult.NoActiveTransfer
        }
    }

    suspend fun run(token: TransferToken, source: PackageSource) {
        withContext(io) {
            try {
                runAttempt(token, source)
            } catch (_: IOException) {
                localFailure()
            } catch (_: UnsupportedUpdateStateVersion) {
                localFailure()
            } catch (problem: TransferProblem) {
                state(TransferState.Failed(problem.failure))
            }
        }
    }

    private suspend fun runAttempt(token: TransferToken, source: PackageSource) {
        restore.join()
        val job = currentCoroutineContext().job
        lock.withLock { owner?.job?.takeIf { it.isCancelled } }?.join()
        val acquired = lock.withLock {
            if (owner != null || activePlan(token) == null) {
                false
            } else {
                job.ensureActive()
                owner = Writer(token, job)
                true
            }
        }
        if (!acquired) return
        try {
            transfer(token, source)
        } catch (problem: TransferProblem) {
            lock.withLock {
                val plan = activePlan(token) ?: return@withLock
                when (problem.failure) {
                    TransferFailure.OFFER_CHANGED -> finish(stale())

                    TransferFailure.PACKAGE_REJECTED, TransferFailure.INTEGRITY ->
                        finish(TransferState.Failed(problem.failure))

                    else -> pause(plan, problem.failure, problem.neededBytes)
                }
            }
        } catch (_: CheckFailed) {
            lock.withLock { activePlan(token)?.let { pause(it, TransferFailure.LOCAL_STATE) } }
        } catch (_: IOException) {
            // A failed durable write cannot be reported as a successful transfer.
            lock.withLock { activePlan(token)?.let { pause(it, TransferFailure.LOCAL_STATE) } }
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    owner = null
                    val current = store.data.first().transfer
                    cleanFiles(current?.partial?.fileName)
                }
            }
        }
    }

    private suspend fun transfer(token: TransferToken, source: PackageSource) {
        while (true) {
            val work = lock.withLock {
                val saved = store.data.first()
                val plan = saved.transfer?.takeIf { it.token(config.channel) == token && it.paused == null }
                    ?: return
                val pending = pending(saved, plan)
                if (pending.isEmpty()) {
                    finish(TransferState.Complete)
                    return
                }
                val entry = pending.first()
                val existing = plan.partial?.takeIf { it.fileName == fileName(entry) }?.mirror
                TransferWork(entry, plan.totalBytes, plan.totalBytes - pending.sumOf { it.size }, existing)
            }
            val file = File(directory, fileName(work.entry))
            download.download(work.entry, file, source, work.mirror, selectMirror = { mirror ->
                lock.withLock {
                    val current = activePlan(token) ?: throw TransferProblem(TransferFailure.INTERRUPTED)
                    val partial = TransferPartial(file.name, mirror)
                    if (current.partial != partial) {
                        file.remove()
                        cleanFiles(null)
                        save(current.copy(partial = partial))
                    }
                }
            }) { bytes ->
                runtime.state.update { current ->
                    if (runnable == token) {
                        current.copy(transfer = TransferState.Running(work.completed + bytes, work.total))
                    } else {
                        current
                    }
                }
            }
            val installNeeded = lock.withLock {
                val saved = store.data.first()
                val plan = saved.transfer?.takeIf { it.token(config.channel) == token && it.paused == null }
                    ?: return
                pending(saved, plan).any { it.kind == work.entry.kind }
            }
            // Verifying and unpacking a large archive must not block cancel or checks. The writer
            // slot still fences this file, and the installer cleans up if cancellation stops it.
            if (installNeeded) {
                if (runnable == token) state(TransferState.Installing(work.entry.kind))
                install(file, work.entry)
            }
            lock.withLock {
                val plan = activePlan(token) ?: return
                file.remove()
                save(plan.copy(partial = null))
                val refreshedOffer = refreshOffer(store.data.first().accepted)
                runtime.state.update { it.copy(offer = refreshedOffer) }
            }
        }
    }

    private suspend fun install(file: File, entry: IndexEntry) {
        val failed = installer.install(file, entry.kind, entry.version) as? PackageResult.Failure ?: return
        when (val failure = failed.reason) {
            is PackageFailure.DowngradeOrSameVersion -> if (!eligibility.installed(entry)) {
                throw TransferProblem(TransferFailure.PACKAGE_REJECTED)
            }

            is PackageFailure.InsufficientStorage ->
                throw TransferProblem(
                    TransferFailure.STORAGE,
                    neededBytes = failure.requiredBytes.takeIf { it > 0L },
                )

            is PackageFailure.IoFailure ->
                throw TransferProblem(TransferFailure.STORAGE)

            else -> throw TransferProblem(TransferFailure.PACKAGE_REJECTED)
        }
    }

    private suspend fun pending(saved: SavedUpdateState, plan: TransferPlan): List<IndexEntry> {
        val keys = eligibility.trustedKeys()
        val latest = saved.accepted ?: throw TransferProblem(TransferFailure.OFFER_CHANGED)
        if (!plan.approved.signer.isTrusted(keys) || !latest.signer.isTrusted(keys)) {
            throw TransferProblem(TransferFailure.OFFER_CHANGED)
        }
        val approved = eligibility.read(plan.approved).entries.filter { it.kind.wireName in plan.kinds }
        val available = eligibility.read(latest).entries.associateBy { it.kind }
        if (approved.size != plan.kinds.size || approved.sumOf { it.size } != plan.totalBytes) {
            throw TransferProblem(TransferFailure.LOCAL_STATE)
        }
        val verified = approved.map { entry ->
            val current = available[entry.kind] ?: throw TransferProblem(TransferFailure.OFFER_CHANGED)
            if (entry.copy(urls = current.urls) != current) throw TransferProblem(TransferFailure.OFFER_CHANGED)
            current
        }
        return eligibility.pending(verified, keys)
    }

    private suspend fun busy(plan: TransferPlan?): Boolean =
        owner != null || (plan != null && scheduler.pending(plan.token(config.channel)))

    private suspend fun dispatch(plan: TransferPlan, bytes: Long): UpdateTransferResult {
        cleanFiles(plan.partial?.fileName)
        save(plan)
        state(TransferState.Queued(plan.totalBytes))
        if (scheduler.schedule(plan.token(config.channel), bytes)) return UpdateTransferResult.Started
        pause(plan, TransferFailure.SCHEDULER)
        return UpdateTransferResult.Failed(TransferFailure.SCHEDULER)
    }

    private suspend fun activePlan(token: TransferToken): TransferPlan? =
        store.data.first().transfer?.takeIf { it.token(config.channel) == token && it.paused == null }

    private suspend fun pause(plan: TransferPlan, reason: TransferFailure, neededBytes: Long? = null) {
        save(plan.copy(paused = reason, pausedNeededBytes = neededBytes))
        state(TransferState.Paused(reason, true, neededBytes))
    }

    private suspend fun finish(terminal: TransferState) {
        val refreshedOffer = refreshOffer(store.data.first().accepted)
        save(null)
        cleanFiles(null)
        runtime.state.update { it.copy(offer = refreshedOffer, transfer = terminal) }
    }

    private suspend fun refreshOffer(accepted: AcceptedUpdate?): UpdateOffer? = try {
        accepted?.let { saved ->
            val keys = eligibility.trustedKeys()
            if (saved.signer.isTrusted(keys)) {
                eligibility.evaluate(eligibility.read(saved), saved.bytes(), keys)
            } else {
                null
            }
        }
    } catch (_: CheckFailed) {
        null
    }

    private suspend fun save(plan: TransferPlan?) {
        store.updateData { it.copy(transfer = plan) }
        runnable = plan?.takeIf { it.paused == null }?.token(config.channel)
    }

    private fun state(value: TransferState) = runtime.state.update { it.copy(transfer = value) }

    private fun cleanFiles(keep: String?) {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw TransferProblem(TransferFailure.STORAGE)
        }
        directory.listFiles().orEmpty().filter { PART_NAME.matches(it.name) && it.name != keep }.forEach { it.remove() }
    }

    private suspend fun afterRestore(action: suspend () -> UpdateTransferResult): UpdateTransferResult {
        restore.join()
        return doAction(action)
    }

    private suspend fun doAction(action: suspend () -> UpdateTransferResult): UpdateTransferResult =
        withContext(io + NonCancellable) {
            lock.withLock {
                try {
                    action()
                } catch (problem: TransferProblem) {
                    state(TransferState.Failed(problem.failure))
                    UpdateTransferResult.Failed(problem.failure)
                } catch (_: IOException) {
                    localFailure()
                } catch (_: CheckFailed) {
                    localFailure()
                } catch (_: UnsupportedUpdateStateVersion) {
                    localFailure()
                }
            }
        }

    private fun localFailure(): UpdateTransferResult {
        state(TransferState.Failed(TransferFailure.LOCAL_STATE))
        return UpdateTransferResult.Failed(TransferFailure.LOCAL_STATE)
    }

    private fun stale() = TransferState.Paused(TransferFailure.OFFER_CHANGED, false)

    private data class Writer(val token: TransferToken, val job: Job)

    private data class TransferWork(val entry: IndexEntry, val total: Long, val completed: Long, val mirror: String?)

    private companion object {
        fun newId(): String = UUID.randomUUID().toString()
        fun fileName(entry: IndexEntry): String =
            "${entry.kind.wireName}-${entry.version}-${entry.size}-${entry.sha256}$PART_SUFFIX"
    }
}
