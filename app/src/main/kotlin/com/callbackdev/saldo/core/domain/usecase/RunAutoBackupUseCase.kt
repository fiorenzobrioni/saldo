package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailure
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailureReason
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.backup.BackupCopy
import com.callbackdev.saldo.core.domain.backup.BackupFile
import com.callbackdev.saldo.core.domain.backup.BackupFolder
import com.callbackdev.saldo.core.domain.backup.BackupFolderRef
import com.callbackdev.saldo.core.domain.backup.BackupRotation
import com.callbackdev.saldo.core.domain.backup.PassphraseVault
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** What a run of the automatic copy did. */
sealed interface AutoBackupOutcome {
    /** Off, or nothing in the app to protect. */
    data object Idle : AutoBackupOutcome
    data object UpToDate : AutoBackupOutcome
    data object Written : AutoBackupOutcome

    /** [isAlertDue] when the user is to be told today; the state on the Backup screen always says it. */
    data class Failed(val reason: AutoBackupFailureReason, val isAlertDue: Boolean) : AutoBackupOutcome
}

/**
 * The automatic copy (Fase 63, ADR 17): the same document as a manual export,
 * written in the user's folder when something changed since the last one.
 *
 * It never puts a good copy at risk. Each copy is a new file, checked before
 * the older ones are thinned out ([BackupRotation]), and only files this
 * installation wrote are ever deleted: a new phone pointed at the old folder
 * leaves the old copies alone. An app with no accounts writes nothing.
 *
 * Runs from the daily worker and from the Backup screen, one at a time.
 */
@Singleton
@Suppress("LongParameterList") // Hilt wiring: one dependency per concern.
class RunAutoBackupUseCase @Inject constructor(
    private val store: AutoBackupStore,
    private val folders: BackupFolder,
    private val vault: PassphraseVault,
    private val exportBackup: ExportBackupUseCase,
    private val accountRepository: AccountRepository,
    private val clock: Clock,
) {

    private val mutex = Mutex()

    private class CopyFailure(val reason: AutoBackupFailureReason) : Exception(reason.name)

    suspend operator fun invoke(appVersion: String?): AutoBackupOutcome = mutex.withLock {
        val state = store.state.first()
        val folder = state.folder
        if (folder == null || accountRepository.observeAccounts().first().isEmpty()) {
            return@withLock AutoBackupOutcome.Idle
        }
        suspendRunCatching { copy(state, folder, appVersion) }.getOrElse { error ->
            fail(folder, (error as? CopyFailure)?.reason ?: AutoBackupFailureReason.WRITE_FAILED)
        }
    }

    private suspend fun copy(state: AutoBackupState, folder: BackupFolderRef, appVersion: String?): AutoBackupOutcome {
        // Asked even with nothing to write: a folder that went away is found out
        // the next day, not at the next movement.
        when (folders.access(folder)) {
            BackupFolder.Access.READY -> Unit
            BackupFolder.Access.LOST -> throw CopyFailure(AutoBackupFailureReason.FOLDER_LOST)
            BackupFolder.Access.UNREACHABLE -> throw CopyFailure(AutoBackupFailureReason.WRITE_FAILED)
        }
        val file = exportBackup.snapshot(appVersion)
        val fingerprint = file.fingerprint()
        val latest = state.copies.maxByOrNull { it.writtenAt }
        if (fingerprint == state.fingerprint && latest != null && folders.exists(latest.uri)) {
            record(folder) { it.copy(checkedAt = clock.instant(), failure = null, failureNotifiedOn = null) }
            return AutoBackupOutcome.UpToDate
        }
        val written = write(state, folder, file)
        val copies = state.copies + written
        val kept = copies - BackupRotation.expired(copies, clock.zone).filter { folders.delete(it.uri) }.toSet()
        record(folder) {
            it.copy(
                copies = kept,
                fingerprint = fingerprint,
                checkedAt = written.writtenAt,
                failure = null,
                failureNotifiedOn = null,
            )
        }
        return AutoBackupOutcome.Written
    }

    private suspend fun write(state: AutoBackupState, folder: BackupFolderRef, file: BackupFile): BackupCopy {
        val passphrase = state.sealedPassphrase?.let {
            vault.open(it) ?: throw CopyFailure(AutoBackupFailureReason.PASSPHRASE_LOST)
        }
        try {
            val now = clock.instant()
            val content = exportBackup.encode(file, passphrase)
            val stamp = NAME_FORMAT.format(now.atZone(clock.zone))
            val name = "saldo-auto-$stamp${if (passphrase == null) "" else "-enc"}.json"
            return BackupCopy(uri = folders.write(folder, name, content), writtenAt = now)
        } finally {
            passphrase?.fill(WIPED)
        }
    }

    /**
     * Records the failure. One that only the user can fix is announced at once,
     * one that may pass by itself after [PATIENCE_DAYS]; both again every
     * [REPEAT_DAYS] for as long as they stand.
     */
    private suspend fun fail(folder: BackupFolderRef, reason: AutoBackupFailureReason): AutoBackupOutcome {
        val today = LocalDate.now(clock)
        var isAlertDue = false
        record(folder) { state ->
            val failure = state.failure?.takeIf { it.reason == reason } ?: AutoBackupFailure(reason, clock.instant())
            val standing = ChronoUnit.DAYS.between(failure.since.atZone(clock.zone).toLocalDate(), today)
            val silentUntil = state.failureNotifiedOn?.plusDays(REPEAT_DAYS)
            isAlertDue = (reason != AutoBackupFailureReason.WRITE_FAILED || standing >= PATIENCE_DAYS) &&
                (silentUntil == null || today >= silentUntil)
            state.copy(
                failure = failure,
                failureNotifiedOn = if (isAlertDue) today else state.failureNotifiedOn,
            )
        }
        return AutoBackupOutcome.Failed(reason, isAlertDue)
    }

    /** Writes what a run found out, unless the copy was moved or turned off meanwhile: it is about another folder. */
    private suspend fun record(folder: BackupFolderRef, change: (AutoBackupState) -> AutoBackupState) =
        store.update { state -> if (state.folder == folder) change(state) else state }

    private companion object {
        const val PATIENCE_DAYS = 3L
        const val REPEAT_DAYS = 7L
        const val WIPED = '\u0000'
        val NAME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    }
}
