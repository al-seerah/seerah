package app.seerah.content

import app.seerah.content.db.SeerahContentDatabase
import app.seerah.model.ExplorationCorpus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.StateFlow

/** Supplies the active database to the shared repository and handles a failed read. */
internal interface ContentDatabaseSource {
    val activeState: StateFlow<ActiveDbState>

    fun requestRepair(failedHandle: ActiveDbHandle)

    fun retry()
}

/** Protects an open Room database until every query on that generation has finished. */
internal open class ActiveDbHandle(val db: SeerahContentDatabase) {
    private val lock = Any()
    private var activeLeases = 0
    private var retired = false
    private val drainedDeferred = CompletableDeferred<Unit>()

    fun tryAcquireLease(): Boolean = synchronized(lock) {
        if (retired) return@synchronized false
        activeLeases += 1
        true
    }

    fun releaseLease() {
        val completeNow = synchronized(lock) {
            activeLeases -= 1
            retired && activeLeases == 0
        }
        if (completeNow) {
            drainedDeferred.complete(Unit)
        }
    }

    suspend inline fun <T> withLease(block: (SeerahContentDatabase) -> T): T? {
        if (!tryAcquireLease()) return null
        return try {
            block(db)
        } finally {
            releaseLease()
        }
    }

    suspend fun retireAndAwaitZeroLeases() {
        val alreadyDrained = synchronized(lock) {
            retired = true
            activeLeases == 0
        }
        if (alreadyDrained) {
            drainedDeferred.complete(Unit)
        }
        drainedDeferred.await()
    }
}

internal sealed interface ActiveDbState {
    data object Loading : ActiveDbState
    data object NotInstalled : ActiveDbState
    data class Ready(val handle: ActiveDbHandle, val corpus: ExplorationCorpus, val generation: Long) : ActiveDbState
    data class Error(val failure: PackageFailure) : ActiveDbState
}
