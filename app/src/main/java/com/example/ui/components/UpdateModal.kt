package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AppReleaseConfig
import com.example.data.repository.ApkDownloadUrlValidator
import com.example.data.repository.ApkUrlValidationResult
import com.example.ui.isNewerAppVersion
import com.example.ui.theme.MonoFontFamily

@Composable
fun AppUpdateModal(
    installedVersionCode: Int,
    installedVersionName: String,
    releaseConfig: AppReleaseConfig?,
    allowDismiss: Boolean,
    isPreparingDownload: Boolean = false,
    downloadError: String? = null,
    onAdminBypass: (() -> Unit)? = null,
    onOpenInBrowser: ((String) -> Unit)? = null,
    onDownloadUpdate: (url: String, versionName: String) -> Unit,
    onDismiss: () -> Unit
) {
    val hasNewerVersionCode = releaseConfig != null && releaseConfig.latestVersionCode > installedVersionCode
    val urlValidation = releaseConfig?.let { ApkDownloadUrlValidator.validate(it.downloadUrl) }
    val updateAvailable = isNewerAppVersion(installedVersionCode, releaseConfig)
    val invalidStoredReleaseUrl = if (hasNewerVersionCode && urlValidation is ApkUrlValidationResult.Invalid) {
        urlValidation.reason
    } else null

    val effectiveError = downloadError ?: invalidStoredReleaseUrl
    val canDismiss = !updateAvailable || allowDismiss || releaseConfig?.forceUpdate != true || effectiveError != null

    AlertDialog(
        onDismissRequest = {
            if (canDismiss && !isPreparingDownload) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss && !isPreparingDownload,
            dismissOnClickOutside = canDismiss && !isPreparingDownload
        ),
        icon = {
            Icon(
                imageVector = when {
                    invalidStoredReleaseUrl != null -> Icons.Filled.ErrorOutline
                    updateAvailable -> Icons.Filled.SystemUpdate
                    else -> Icons.Filled.CheckCircle
                },
                contentDescription = null,
                tint = when {
                    invalidStoredReleaseUrl != null -> MaterialTheme.colorScheme.error
                    updateAvailable -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.tertiary
                },
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = when {
                    invalidStoredReleaseUrl != null -> "Update Link Unavailable"
                    updateAvailable -> "ClassHub Update Available"
                    else -> "ClassHub is Up to Date"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Installed",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "v$installedVersionName (Build $installedVersionCode)",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (releaseConfig != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Latest Cloud",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "v${releaseConfig.latestVersionName} (Build ${releaseConfig.latestVersionCode})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                                    color = if (updateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (hasNewerVersionCode && releaseConfig != null) {
                    if (releaseConfig.releaseNotes.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "What's New",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = releaseConfig.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (updateAvailable) {
                        Text(
                            text = if (releaseConfig.forceUpdate) {
                                "Your admin marked this update as required. Tap Download Update to download the APK directly."
                            } else {
                                "Tap Download Update to download the direct APK installer without losing your notes."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "You are already running the newest published ClassHub version.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                AnimatedVisibility(visible = effectiveError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_error_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = "Update download error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = effectiveError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (updateAvailable &&
                                urlValidation is ApkUrlValidationResult.Valid &&
                                onOpenInBrowser != null &&
                                !isPreparingDownload
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenInBrowser(urlValidation.normalizedUrl) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("open_apk_in_browser_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open Link in Browser")
                                }
                            }
                        }
                    }
                }

                if (onAdminBypass != null && !isPreparingDownload) {
                    TextButton(
                        onClick = onAdminBypass,
                        modifier = Modifier.testTag("admin_edit_release_bypass_button")
                    ) {
                        Text("Admin: Edit or Clear Update Link")
                    }
                }
            }
        },
        confirmButton = {
            if (updateAvailable && releaseConfig != null) {
                Button(
                    onClick = { onDownloadUpdate(releaseConfig.downloadUrl, releaseConfig.latestVersionName) },
                    enabled = !isPreparingDownload,
                    modifier = Modifier.testTag("download_app_update_button")
                ) {
                    if (isPreparingDownload) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Checking APK...")
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Download Update")
                    }
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_up_to_date_button")
                ) {
                    Text("OK")
                }
            }
        },
        dismissButton = {
            if (updateAvailable && canDismiss && !isPreparingDownload) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_app_update_button")
                ) {
                    Text("Later")
                }
            }
        }
    )
}
