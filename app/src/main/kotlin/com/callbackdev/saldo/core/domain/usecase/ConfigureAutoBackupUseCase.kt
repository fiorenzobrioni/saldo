package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.backup.BackupFolder
import com.callbackdev.saldo.core.domain.backup.PassphraseVault
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/** Turns the automatic copy on, moves it to another folder, turns it off (Fase 63). */
class ConfigureAutoBackupUseCase @Inject constructor(
    private val store: AutoBackupStore,
    private val folders: BackupFolder,
    private val vault: PassphraseVault,
) {

    /** Starts copying to [folderUri], encrypted when there is a [passphrase]; the caller wipes it. */
    suspend fun turnOn(folderUri: String, passphrase: CharArray?) {
        val folder = folders.adopt(folderUri)
        val sealed = passphrase?.let(vault::seal)
        // A state from scratch: the copies of another folder, or readable with
        // another passphrase, are no longer this one's to thin out.
        replace(AutoBackupState(folder = folder, sealedPassphrase = sealed))
    }

    /** The same copies, encrypted or not as before, in another folder. */
    suspend fun changeFolder(folderUri: String) {
        val folder = folders.adopt(folderUri)
        replace(AutoBackupState(folder = folder, sealedPassphrase = store.state.first().sealedPassphrase))
    }

    /** Stops. The copies already written stay where they are. */
    suspend fun turnOff() {
        replace(AutoBackupState())
        vault.clear()
    }

    private suspend fun replace(state: AutoBackupState) {
        val old = store.state.first().folder
        store.update { state }
        if (old != null && old.uri != state.folder?.uri) folders.release(old.uri)
    }
}
