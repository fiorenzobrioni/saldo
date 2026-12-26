@file:Suppress("MatchingDeclarationName") // The card is the file; its actions are declared beside it.

package com.callbackdev.saldo.feature.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.component.SettingsSwitchRow
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailureReason
import com.callbackdev.saldo.core.domain.backup.AutoBackupState

/** The user's actions on the automatic copy, grouped so the card's signature stays readable. */
internal data class AutoBackupActions(
    val onTurnOn: (encrypted: Boolean) -> Unit,
    val onChangeFolder: () -> Unit,
    val onCopyNow: () -> Unit,
    val onTurnOff: () -> Unit,
)

/**
 * The automatic copy (Fase 63). Off, it says what it does and asks for a folder;
 * on, it says where the copies go and when the last one was made, or plainly
 * what is wrong. A folder on this phone is told apart from one that is not:
 * believing in a copy that would be lost with the phone is worse than knowing
 * there is none. Not said to who has Saldo in the phone's own backup.
 */
@Composable
internal fun AutoBackupCard(
    uiState: AutoBackupUiState,
    isInSystemBackup: Boolean,
    actions: AutoBackupActions,
    modifier: Modifier = Modifier,
) {
    SaldoCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Column(modifier = Modifier.padding(SaldoDimens.cardPadding)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.auto_backup_title),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    if (uiState.isWorking) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.auto_backup_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                !uiState.isLoaded -> Unit
                uiState.backup.isOn -> OnContent(
                    backup = uiState.backup,
                    warnsOfPhone = !isInSystemBackup,
                    enabled = !uiState.isWorking,
                    actions = actions,
                )
                else -> OffContent(enabled = !uiState.isWorking, onTurnOn = actions.onTurnOn)
            }
        }
    }
}

@Composable
private fun OffContent(enabled: Boolean, onTurnOn: (Boolean) -> Unit) {
    var isEncrypted by rememberSaveable { mutableStateOf(false) }
    FilledTonalButton(
        onClick = { onTurnOn(isEncrypted) },
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SaldoDimens.cardPadding, end = SaldoDimens.cardPadding, bottom = SaldoDimens.cardPadding),
    ) {
        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.auto_backup_choose_folder))
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    SettingsSwitchRow(
        title = stringResource(R.string.backup_encryption_title),
        hint = stringResource(R.string.auto_backup_encryption_hint),
        checked = isEncrypted,
        onCheckedChange = { isEncrypted = it },
    )
}

@Composable
private fun OnContent(
    backup: AutoBackupState,
    warnsOfPhone: Boolean,
    enabled: Boolean,
    actions: AutoBackupActions,
) {
    val folder = backup.folder ?: return
    Column(modifier = Modifier.padding(horizontal = SaldoDimens.cardPadding)) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        StatusLine(Icons.Outlined.FolderOpen, muted, stringResource(R.string.auto_backup_folder, folder.name))
        val lastCopy = backup.lastCopyAt
            ?.let { stringResource(R.string.auto_backup_last_copy, formatBackupInstant(it)) }
            ?: stringResource(R.string.auto_backup_no_copy)
        val failure = backup.failure
        if (failure == null) {
            StatusLine(Icons.Outlined.CheckCircle, MaterialTheme.colorScheme.primary, lastCopy)
        } else {
            StatusLine(
                icon = Icons.Outlined.ErrorOutline,
                tint = MaterialTheme.colorScheme.error,
                text = stringResource(failure.reason.message()) + " " + lastCopy,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (backup.isEncrypted) {
            StatusLine(Icons.Outlined.Lock, muted, stringResource(R.string.auto_backup_encrypted))
        }
        if (folder.isOnPhone && warnsOfPhone) {
            StatusLine(Icons.Outlined.PhoneAndroid, muted, stringResource(R.string.auto_backup_on_phone))
        }
    }
    FlowRow(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        TextButton(onClick = actions.onCopyNow, enabled = enabled) {
            Text(stringResource(R.string.auto_backup_copy_now))
        }
        TextButton(onClick = actions.onChangeFolder, enabled = enabled) {
            Text(stringResource(R.string.auto_backup_change_folder))
        }
        TextButton(onClick = actions.onTurnOff, enabled = enabled) {
            Text(stringResource(R.string.auto_backup_turn_off))
        }
    }
}

private fun AutoBackupFailureReason.message(): Int = when (this) {
    AutoBackupFailureReason.FOLDER_LOST -> R.string.auto_backup_error_folder_lost
    AutoBackupFailureReason.WRITE_FAILED -> R.string.auto_backup_error_write_failed
    AutoBackupFailureReason.PASSPHRASE_LOST -> R.string.auto_backup_error_passphrase_lost
}

/** One fact about a copy, with its sign. */
@Composable
internal fun StatusLine(
    icon: ImageVector,
    tint: Color,
    text: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(10.dp))
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}
