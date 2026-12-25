package com.callbackdev.saldo.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import com.callbackdev.saldo.core.common.autobackup.SystemBackupFiles

/**
 * Android's backup of Saldo (ADR 68). What it may take is said by
 * `data_extraction_rules.xml`; this agent holds the cloud to encryption a second
 * time, and notes when the copy was handed over, so the Backup screen can say it
 * instead of hoping.
 *
 * It runs in a process of its own kind, where the app's `Application` is not
 * created: no Hilt here, only files.
 */
class SaldoBackupAgent : BackupAgent() {

    override fun onFullBackup(data: FullBackupDataOutput) {
        val isTransfer = data.transportFlags and FLAG_DEVICE_TO_DEVICE_TRANSFER != 0
        val isEncrypted = data.transportFlags and FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED != 0
        if (!isTransfer && !isEncrypted) return
        super.onFullBackup(data)
        SystemBackupFiles(this).noteHandover(System.currentTimeMillis(), isToCloud = !isTransfer)
    }

    // The key-value protocol, which `fullBackupOnly` leaves unused.
    override fun onBackup(old: ParcelFileDescriptor?, data: BackupDataOutput?, new: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
