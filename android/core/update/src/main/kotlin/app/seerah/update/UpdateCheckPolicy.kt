package app.seerah.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.provider.Settings
import java.util.concurrent.TimeUnit

internal fun interface UpdateClock {
    fun now(): UpdateCheckTime
}

internal class AndroidUpdateClock(private val context: Context) : UpdateClock {
    override fun now(): UpdateCheckTime {
        val bootCount = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
        } catch (_: SecurityException) {
            null
        }
        return UpdateCheckTime(bootCount, SystemClock.elapsedRealtime(), System.currentTimeMillis())
    }
}

internal fun interface AutomaticUpdateNetwork {
    fun skip(): UpdateCheckSkip?
}

internal class AndroidUpdateNetwork(context: Context) : AutomaticUpdateNetwork {
    private val service = context.getSystemService(ConnectivityManager::class.java)

    override fun skip(): UpdateCheckSkip? {
        val connectivity = service ?: return UpdateCheckSkip.OFFLINE
        val network = connectivity.activeNetwork ?: return UpdateCheckSkip.OFFLINE
        val capabilities = connectivity.getNetworkCapabilities(network) ?: return UpdateCheckSkip.OFFLINE
        val restriction = connectivity.restrictBackgroundStatus
        return networkSkip(
            validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            restricted = restriction == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED,
        )
    }
}

internal fun networkSkip(validated: Boolean, metered: Boolean, restricted: Boolean): UpdateCheckSkip? = when {
    !validated -> UpdateCheckSkip.OFFLINE
    metered && restricted -> UpdateCheckSkip.DATA_RESTRICTED
    else -> null
}

internal fun isCheckDue(previous: UpdateCheckTime?, now: UpdateCheckTime): Boolean {
    if (previous == null) return true
    val day = TimeUnit.DAYS.toMillis(1)
    if (now.bootCount != null && now.bootCount == previous.bootCount) {
        if (now.elapsedMillis >= previous.elapsedMillis) {
            return now.elapsedMillis - previous.elapsedMillis >= day
        }
    }
    val wallDelta = now.wallMillis - previous.wallMillis
    return wallDelta < 0 || wallDelta >= day
}
