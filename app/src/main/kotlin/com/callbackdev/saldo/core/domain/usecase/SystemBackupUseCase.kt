package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.domain.backup.SystemBackupCopy
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The copy of Saldo inside Android's own backup (Fase 66, ADR 68), off until the
 * user asks for it. Saldo writes a file and Android takes it when it backs the
 * phone up: no network and no account of the app's.
 *
 * A copy found here with the choice off came from another phone. It is kept as
 * it is until the user restores or discards it, and nothing is written over it:
 * it may be the only one there is.
 */
@Singleton
class SystemBackupUseCase @Inject constructor(
    private val store: AutoBackupStore,
    private val copy: SystemBackupCopy,
    private val exportBackup: ExportBackupUseCase,
    private val accountRepository: AccountRepository,
    private val clock: Clock,
) {

    private val mutex = Mutex()

    /** The copy another phone left, as an encoded backup; null when there is none waiting. */
    suspend fun waitingCopy(): String? = if (store.isInSystemBackup.first()) null else copy.read()

    /** Starts, writing the first copy at once; false when it could not be written. */
    suspend fun turnOn(appVersion: String?): Boolean {
        store.setInSystemBackup(true)
        return sync(appVersion)
    }

    /** Stops, and empties the copy so that the next phone backup replaces the one already taken. */
    suspend fun turnOff() = mutex.withLock {
        store.setInSystemBackup(false)
        copy.blank()
    }

    /**
     * Brings the copy up to date, when it is wanted and something changed. An app
     * with no accounts leaves the last copy alone. False when the write failed:
     * the next day tries again.
     */
    suspend fun sync(appVersion: String?): Boolean = mutex.withLock {
        if (!store.isInSystemBackup.first() || accountRepository.observeAccounts().first().isEmpty()) {
            return@withLock true
        }
        suspendRunCatching {
            val file = exportBackup.snapshot(appVersion)
            val fingerprint = file.fingerprint()
            if (fingerprint != store.systemBackupFingerprint.first() || copy.read() == null) {
                copy.write(exportBackup.encode(file, passphrase = null))
                store.setSystemBackupFingerprint(fingerprint)
            }
        }.isSuccess
    }

    /** Whether Android took the copy to the cloud lately enough to count on it. */
    suspend fun isCovering(): Boolean {
        val handover = copy.lastHandover() ?: return false
        return store.isInSystemBackup.first() && handover.isToCloud &&
            Duration.between(handover.at, clock.instant()) <= FRESH
    }

    private companion object {
        /** Android goes by nights; a week leaves room for a phone rarely on charge. */
        val FRESH: Duration = Duration.ofDays(7)
    }
}
