package app.seerah.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Determines whether background analytics batch uploads are allowed right now (ADR 0010 D4a). */
fun interface TelemetryNetworkPolicy {
    fun canUpload(): Boolean
}

internal class AndroidTelemetryNetworkPolicy(context: Context) : TelemetryNetworkPolicy {
    private val connectivityManager = context.getSystemService(ConnectivityManager::class.java)

    override fun canUpload(): Boolean {
        val manager = connectivityManager ?: return false
        val activeNetwork = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(activeNetwork) ?: return false
        val validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        val restricted = manager.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        return isUploadNetworkAllowed(validated = validated, metered = metered, restricted = restricted)
    }
}

internal fun isUploadNetworkAllowed(validated: Boolean, metered: Boolean, restricted: Boolean): Boolean =
    validated && (!metered || !restricted)
