package app.seerah.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import app.seerah.content.PackageKind
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahProgressBar
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.ui.toArabicIndicDigits

internal fun formatArabicFileSize(context: Context, bytes: Long): String =
    Formatter.formatFileSize(context, bytes.coerceAtLeast(0L)).toArabicIndicDigits()

internal fun Context.appVersionLabel(): String = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0L))
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0)
    }
    info.versionName ?: "0.1.0"
}.getOrDefault("0.1.0")

internal fun openPlayStoreForApp(context: Context) {
    val packageId = context.packageName.removeSuffix(".test").removeSuffix(".preview")
    val marketIntent = Intent(Intent.ACTION_VIEW, "market://details?id=$packageId".toUri())
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        "https://play.google.com/store/apps/details?id=$packageId".toUri(),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(webIntent)
        } catch (_: ActivityNotFoundException) {
            // No browser or store app available on device.
        }
    }
}

@Composable
internal fun packageKindLabel(kind: PackageKind): String = when (kind) {
    PackageKind.CONTENT -> stringResource(R.string.updates_package_content)
    PackageKind.MAP -> stringResource(R.string.updates_package_map)
}

@Composable
internal fun checkFailureMessage(failure: SettingsCheckFailure): String = when (failure) {
    SettingsCheckFailure.KEY_RING_UNAVAILABLE -> stringResource(R.string.updates_failure_keyring)
    SettingsCheckFailure.NETWORK -> stringResource(R.string.updates_failure_network)
    SettingsCheckFailure.INDEX_SIGNATURE -> stringResource(R.string.updates_failure_signature)
    SettingsCheckFailure.INVALID_INDEX -> stringResource(R.string.updates_failure_invalid_index)
    SettingsCheckFailure.UNSUPPORTED_FORMAT -> stringResource(R.string.updates_failure_unsupported_format)
    SettingsCheckFailure.STALE_INDEX -> stringResource(R.string.updates_failure_stale_index)
    SettingsCheckFailure.LOCAL_STATE -> stringResource(R.string.updates_failure_local_state)
}

@Composable
internal fun transferFailureMessage(failure: SettingsTransferFailure): String = when (failure) {
    SettingsTransferFailure.NETWORK -> stringResource(R.string.updates_failure_network)
    SettingsTransferFailure.HTTP -> stringResource(R.string.updates_failure_http)
    SettingsTransferFailure.BAD_RANGE -> stringResource(R.string.updates_failure_bad_range)
    SettingsTransferFailure.INTEGRITY -> stringResource(R.string.updates_failure_integrity)
    SettingsTransferFailure.STORAGE -> stringResource(R.string.updates_failure_storage)
    SettingsTransferFailure.LOCAL_STATE -> stringResource(R.string.updates_failure_local_state)
    SettingsTransferFailure.PACKAGE_REJECTED -> stringResource(R.string.updates_failure_package_rejected)
    SettingsTransferFailure.OFFER_CHANGED -> stringResource(R.string.updates_failure_offer_changed)
    SettingsTransferFailure.SCHEDULER -> stringResource(R.string.updates_failure_scheduler)
    SettingsTransferFailure.INTERRUPTED -> stringResource(R.string.updates_failure_interrupted)
}

@Composable
internal fun SettingsCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val spacing = SeerahTheme.spacing
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(SeerahTheme.radius.lg),
        color = SeerahTheme.colors.surfaceCard,
        border = BorderStroke(SeerahTheme.borderWidths.hairline, SeerahTheme.colors.borderSubtle),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.s4),
            verticalArrangement = Arrangement.spacedBy(spacing.s3),
            content = content,
        )
    }
}

/** Shared card showing download progress, verification/install status, or paused/storage recovery controls. */
@Composable
internal fun TransferStatusCard(
    status: SettingsTransferStatus,
    context: Context,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography
    SettingsCard(modifier = modifier) {
        when (status) {
            is SettingsTransferStatus.Queued -> {
                Text(
                    text = stringResource(R.string.updates_queued_status),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                SeerahProgressBar(progress = 0f)
                SeerahSecondaryButton(
                    label = stringResource(R.string.updates_cancel_action),
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is SettingsTransferStatus.Downloading -> {
                val safeTotal = status.totalBytes.coerceAtLeast(1L)
                val fraction = (status.transferredBytes.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
                val percent = ((status.transferredBytes * 100L) / safeTotal).toInt().coerceIn(0, 100)
                Text(
                    text = stringResource(R.string.updates_downloading_title),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                SeerahProgressBar(progress = fraction)
                Text(
                    text = stringResource(
                        R.string.updates_downloading_bytes,
                        formatArabicFileSize(context, status.transferredBytes),
                        formatArabicFileSize(context, safeTotal),
                        percent.toArabicIndicDigits(),
                    ),
                    style = typography.supporting,
                    color = colors.textSecondary,
                )
                SeerahSecondaryButton(
                    label = stringResource(R.string.updates_cancel_action),
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is SettingsTransferStatus.Installing -> {
                Text(
                    text = stringResource(R.string.updates_verifying_title),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                SeerahProgressBar(progress = 1f)
                Text(
                    text = stringResource(R.string.updates_verifying_body, packageKindLabel(status.kind)),
                    style = typography.supporting,
                    color = colors.textSecondary,
                )
                SeerahSecondaryButton(
                    label = stringResource(R.string.updates_cancel_action),
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            is SettingsTransferStatus.Paused -> {
                if (status.reason == SettingsTransferFailure.STORAGE) {
                    Text(
                        text = stringResource(R.string.updates_space_title),
                        style = typography.subtitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.updates_space_body),
                        style = typography.body,
                        color = colors.textSecondary,
                    )
                    status.neededBytes?.let { needed ->
                        Text(
                            text = stringResource(R.string.updates_space_needed, formatArabicFileSize(context, needed)),
                            style = typography.supporting,
                            color = colors.textAccent,
                        )
                    }
                    SeerahPrimaryButton(
                        label = stringResource(R.string.updates_retry_action),
                        onClick = if (status.canResume) onResume else onRecheck,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SeerahSecondaryButton(
                        label = stringResource(R.string.updates_cancel_action),
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.updates_paused_title),
                        style = typography.subtitle,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = transferFailureMessage(status.reason),
                        style = typography.body,
                        color = colors.textSecondary,
                    )
                    SeerahPrimaryButton(
                        label = stringResource(
                            if (status.canResume) R.string.updates_resume_action else R.string.updates_recheck_action,
                        ),
                        onClick = if (status.canResume) onResume else onRecheck,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SeerahSecondaryButton(
                        label = stringResource(R.string.updates_cancel_action),
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            is SettingsTransferStatus.Failed -> {
                Text(
                    text = stringResource(R.string.updates_failed_title),
                    style = typography.subtitle,
                    color = colors.textPrimary,
                )
                Text(
                    text = transferFailureMessage(status.reason),
                    style = typography.body,
                    color = colors.textSecondary,
                )
                SeerahPrimaryButton(
                    label = stringResource(R.string.updates_retry_action),
                    onClick = onRecheck,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            SettingsTransferStatus.Idle,
            SettingsTransferStatus.Complete,
            SettingsTransferStatus.Cancelled,
            -> Unit
        }
    }
}
