package com.callbackdev.saldo.feature.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.designsystem.component.SaldoAlertDialog
import com.callbackdev.saldo.core.designsystem.component.SaldoCard
import com.callbackdev.saldo.core.designsystem.component.SettingsSwitchRow
import com.callbackdev.saldo.core.designsystem.theme.SaldoDimens
import java.time.Instant

/**
 * Saldo inside Android's own backup (Fase 66): one switch, off by default, and
 * under it what is true now. Saldo cannot make Android back the phone up, so it
 * says when its copy was last taken and what Android waits for until then.
 *
 * A copy that came from another phone takes the card over until it has an
 * answer: turning the switch on would write over it.
 */
@Composable
internal fun SystemBackupCard(
    uiState: SystemBackupUiState,
    enabled: Boolean,
    onIncludedChange: (Boolean) -> Unit,
    onRestoreWaiting: () -> Unit,
    onDiscardWaiting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!uiState.isLoaded) return
    SaldoCard(modifier = modifier.fillMaxWidth()) {
        val waiting = uiState.waitingCopyOf
        if (waiting != null) {
            WaitingCopy(waiting, enabled = enabled, onRestore = onRestoreWaiting, onDiscard = onDiscardWaiting)
            return@SaldoCard
        }
        Column {
            SettingsSwitchRow(
                title = stringResource(R.string.system_backup_title),
                hint = stringResource(R.string.system_backup_hint),
                checked = uiState.isOn,
                onCheckedChange = onIncludedChange,
            )
            if (uiState.isOn) {
                Column(
                    modifier = Modifier.padding(
                        start = SaldoDimens.cardPadding,
                        end = SaldoDimens.cardPadding,
                        bottom = SaldoDimens.cardPadding,
                    ),
                ) { Status(uiState) }
            }
        }
    }
}

/** Where the words of a [StatusLine] begin, past its sign. */
private val STATUS_TEXT_START = 28.dp

@Composable
private fun Status(uiState: SystemBackupUiState) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (!uiState.isEncryptionPossible) {
        StatusLine(
            icon = Icons.Outlined.WarningAmber,
            tint = MaterialTheme.colorScheme.error,
            text = stringResource(R.string.system_backup_no_lock),
        )
    }
    val handover = uiState.lastHandover
    if (handover == null) {
        StatusLine(Icons.Outlined.Schedule, muted, stringResource(R.string.system_backup_not_yet))
    } else {
        StatusLine(
            icon = Icons.Outlined.CheckCircle,
            tint = MaterialTheme.colorScheme.primary,
            text = stringResource(
                if (handover.isToCloud) R.string.system_backup_taken else R.string.system_backup_transferred,
                formatBackupInstant(handover.at),
            ),
        )
        // Said here and not in a notification: this is where one is thinking of backups, and the
        // way to another phone is Android's to decide. An exported file does not depend on it.
        if (handover.isToCloud) {
            Text(
                text = stringResource(R.string.system_backup_export_too),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(start = STATUS_TEXT_START),
            )
        }
    }
}

@Composable
private fun WaitingCopy(day: Instant, enabled: Boolean, onRestore: () -> Unit, onDiscard: () -> Unit) {
    var isDiscarding by rememberSaveable { mutableStateOf(false) }
    Column {
        Column(modifier = Modifier.padding(SaldoDimens.cardPadding)) {
            Text(
                text = stringResource(R.string.system_backup_waiting_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.system_backup_waiting_body, formatBackupInstant(day)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FlowRow(modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) {
            TextButton(onClick = onRestore, enabled = enabled) {
                Text(stringResource(R.string.backup_restore_confirm))
            }
            TextButton(onClick = { isDiscarding = true }, enabled = enabled) {
                Text(stringResource(R.string.system_backup_discard))
            }
        }
    }
    if (isDiscarding) {
        SaldoAlertDialog(
            onDismissRequest = { isDiscarding = false },
            title = { Text(stringResource(R.string.system_backup_discard_title)) },
            text = { Text(stringResource(R.string.system_backup_discard_body)) },
            confirmButton = {
                TextButton(onClick = { isDiscarding = false; onDiscard() }) {
                    Text(stringResource(R.string.system_backup_discard))
                }
            },
            dismissButton = {
                TextButton(onClick = { isDiscarding = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
