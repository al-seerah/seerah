package app.seerah.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Returns a click wrapper enforcing Owner Decision D12: ask `POST_NOTIFICATIONS` on Android 13+
 * on the user's first download tap, then always run [onProceed] even if permission was denied.
 */
@Composable
fun rememberDownloadPermissionLauncher(onProceed: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnProceed by rememberUpdatedState(onProceed)
    var askedPermission by rememberSaveable { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        currentOnProceed()
    }

    return {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !askedPermission &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            askedPermission = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            currentOnProceed()
        }
    }
}
