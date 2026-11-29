package app.seerah.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.seerah.update.di.updateTransferPlatform
import kotlinx.coroutines.launch

/** Receives the attempt-specific private notification action. */
class UpdateCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val data = intent.data ?: return
        if (data.scheme != "seerah-update" || data.authority != "cancel") return
        val path = data.pathSegments
        if (path.size != 3) return
        val token = transferToken(path[0], path[1], path[2]) ?: return
        val platform = updateTransferPlatform(context.applicationContext)
        val pending = goAsync()
        platform.scope.launch {
            try {
                platform.transfers.cancel(token)
            } finally {
                pending.finish()
            }
        }
    }
}
