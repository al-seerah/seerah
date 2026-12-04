package app.seerah.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.seerah.designsystem.SeerahIcons
import app.seerah.designsystem.SeerahInfoBanner
import app.seerah.designsystem.SeerahPrimaryButton
import app.seerah.designsystem.SeerahReaderLoadingSkeleton
import app.seerah.designsystem.SeerahScreenTopBar
import app.seerah.designsystem.SeerahSecondaryButton
import app.seerah.designsystem.SeerahTheme
import app.seerah.ui.toArabicIndicDigits

/** Connects [SettingsViewModel] to [UpdatesScreen]. */
@Composable
fun UpdatesRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    UpdatesScreen(
        state = state,
        onBack = onBack,
        onCheckNow = viewModel::onCheckNow,
        onStartDownload = viewModel::onStartDownload,
        onResumeDownload = viewModel::onResumeDownload,
        onCancelDownload = viewModel::onCancelDownload,
        modifier = modifier,
    )
}

/**
 * Offline package manager & update flow (Penpot `Offline / Content on device`, `Update downloading`,
 * `Update verifying`, `Update done`, `Update paused`, `Not enough space`).
 */
@Composable
fun UpdatesScreen(
    state: SettingsUiState,
    onBack: () -> Unit,
    onCheckNow: () -> Unit,
    onStartDownload: (String) -> Unit,
    onResumeDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = SeerahTheme.colors
    val spacing = SeerahTheme.spacing
    val typography = SeerahTheme.typography

    val offer = state.updateSnapshot.offer
    val transfer = state.updateSnapshot.transfer
    val activeTransfer = transfer is SettingsTransferStatus.Queued ||
        transfer is SettingsTransferStatus.Downloading ||
        transfer is SettingsTransferStatus.Installing ||
        transfer is SettingsTransferStatus.Paused ||
        transfer is SettingsTransferStatus.Failed

    val requestDownloadWithPermission = rememberDownloadPermissionLauncher(
        onProceed = {
            offer?.id?.let(onStartDownload)
        },
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfacePage),
    ) {
        SeerahScreenTopBar(
            title = stringResource(R.string.updates_title),
            backDescription = stringResource(R.string.settings_back),
            onBack = onBack,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.s6, vertical = spacing.s3),
            verticalArrangement = Arrangement.spacedBy(spacing.s4),
        ) {
            SettingsCard {
                Text(
                    text = stringResource(R.string.updates_installed_heading),
                    style = typography.label,
                    color = colors.textAccent,
                    modifier = Modifier.semantics { heading() },
                )
                InstalledPackageRow(
                    title = stringResource(R.string.updates_package_content),
                    version = state.installedContentPackageVersion,
                )
                InstalledPackageRow(
                    title = stringResource(R.string.updates_package_map),
                    version = state.installedMapPackageVersion,
                )
            }

            if (!state.updatesSupported) {
                SeerahInfoBanner(message = stringResource(R.string.updates_preview_notice))
                return@Column
            }

            val checkError = state.oneShotCheckError ?: state.updateSnapshot.latestCheckFailure
            if (checkError != null) {
                SettingsCard {
                    Text(
                        text = checkFailureMessage(checkError),
                        style = typography.body,
                        color = colors.textSecondary,
                    )
                    SeerahSecondaryButton(
                        label = stringResource(R.string.updates_retry_action),
                        onClick = onCheckNow,
                        enabled = !state.isCheckingNow,
                        icon = SeerahIcons.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (activeTransfer) {
                TransferStatusCard(
                    status = transfer,
                    context = context,
                    onResume = onResumeDownload,
                    onCancel = onCancelDownload,
                    onRecheck = onCheckNow,
                )
            } else {
                if (transfer is SettingsTransferStatus.Complete) {
                    SeerahInfoBanner(message = stringResource(R.string.updates_done_banner))
                }

                if (state.isCheckingNow) {
                    SettingsCard {
                        SeerahReaderLoadingSkeleton(
                            contentDescription = stringResource(R.string.onboarding_checking_body),
                        )
                        Text(
                            text = stringResource(R.string.onboarding_checking_body),
                            style = typography.supporting,
                            color = colors.textSecondary,
                        )
                    }
                } else {
                    val availablePackages = offer?.packages?.filter {
                        it.availability == SettingsOfferAvailability.AVAILABLE
                    }.orEmpty()
                    val needsAppPackage = offer?.packages?.firstOrNull {
                        it.availability == SettingsOfferAvailability.NEEDS_NEWER_APP
                    }

                    when {
                        availablePackages.isNotEmpty() -> {
                            SettingsCard {
                                Text(
                                    text = stringResource(R.string.updates_available_heading),
                                    style = typography.subtitle,
                                    color = colors.textPrimary,
                                )
                                availablePackages.forEach { pkg ->
                                    Text(
                                        text = "${packageKindLabel(pkg.kind)} · ${
                                            stringResource(
                                                R.string.updates_version_value,
                                                pkg.availableVersion.toArabicIndicDigits(),
                                            )
                                        }",
                                        style = typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.updates_total_size,
                                        formatArabicFileSize(context, offer!!.totalDownloadBytes),
                                    ),
                                    style = typography.supporting,
                                    color = colors.textAccent,
                                )
                                SeerahPrimaryButton(
                                    label = stringResource(R.string.updates_download_action),
                                    onClick = requestDownloadWithPermission,
                                    icon = SeerahIcons.Download,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        needsAppPackage != null -> {
                            SettingsCard {
                                Text(
                                    text = stringResource(R.string.updates_needs_app_update_title),
                                    style = typography.subtitle,
                                    color = colors.textPrimary,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.updates_needs_app_update_body,
                                        needsAppPackage.requiredAppVersion.toArabicIndicDigits(),
                                    ),
                                    style = typography.body,
                                    color = colors.textSecondary,
                                )
                                SeerahPrimaryButton(
                                    label = stringResource(R.string.updates_open_store_action),
                                    onClick = { openPlayStoreForApp(context) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        offer != null && checkError == null && transfer !is SettingsTransferStatus.Complete -> {
                            SeerahInfoBanner(message = stringResource(R.string.updates_up_to_date_banner))
                        }
                    }

                    SeerahSecondaryButton(
                        label = stringResource(R.string.updates_check_action),
                        onClick = onCheckNow,
                        enabled = !state.isCheckingNow,
                        icon = SeerahIcons.Refresh,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun InstalledPackageRow(title: String, version: Int?) {
    val colors = SeerahTheme.colors
    val typography = SeerahTheme.typography
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = typography.label,
            color = colors.textPrimary,
        )
        Text(
            text = if (version != null) {
                stringResource(R.string.updates_version_value, version.toArabicIndicDigits())
            } else {
                stringResource(R.string.updates_not_installed)
            },
            style = typography.supporting,
            color = colors.textSecondary,
        )
    }
}
