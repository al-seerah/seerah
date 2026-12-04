package app.seerah.update

import kotlinx.serialization.Serializable

@Serializable
internal data class TransferPlan(
    val id: String,
    val attempt: String,
    val offer: String,
    val approved: AcceptedUpdate,
    val kinds: List<String>,
    val totalBytes: Long,
    val partial: TransferPartial? = null,
    val paused: TransferFailure? = null,
    val pausedNeededBytes: Long? = null,
) {
    fun token(channel: UpdateChannel): TransferToken = TransferToken(channel, id, attempt)
}

@Serializable
internal data class TransferPartial(val fileName: String, val mirror: String)

internal data class TransferToken(val channel: UpdateChannel, val id: String, val attempt: String)

internal const val PART_SUFFIX = ".part"
internal val PART_NAME = Regex("(content|map)-[1-9][0-9]*-[1-9][0-9]*-[0-9a-f]{64}\\.part")
internal val TRANSFER_ID = Regex("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")

internal interface TransferScheduler {
    suspend fun pending(token: TransferToken): Boolean
    suspend fun schedule(token: TransferToken, bytes: Long): Boolean
    suspend fun cancel(token: TransferToken)
}
