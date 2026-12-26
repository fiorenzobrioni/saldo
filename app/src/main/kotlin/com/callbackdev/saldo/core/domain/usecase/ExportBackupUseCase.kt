package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.backup.BackupCodec
import com.callbackdev.saldo.core.domain.backup.BackupCrypto
import com.callbackdev.saldo.core.domain.backup.BackupFile
import com.callbackdev.saldo.core.domain.backup.BackupSummary
import com.callbackdev.saldo.core.domain.backup.summary
import com.callbackdev.saldo.core.domain.repository.BackupRepository
import com.callbackdev.saldo.core.domain.repository.SettingsBackupRepository
import java.security.MessageDigest
import java.time.Clock
import javax.inject.Inject

/**
 * Builds a complete backup as a versioned JSON document (PLANNING ADR 5/13):
 * every table of the database plus the settings the user chose, so the file is a
 * picture of the app and not only of its data.
 *
 * With a passphrase the same document is sealed inside the encrypted container
 * (Fase 22, ADR 44) - the payload is identical, the container only wraps it. The
 * caller decides where the bytes go (a SAF document today, a cloud object in a
 * future phase); this use case only produces them.
 */
class ExportBackupUseCase @Inject constructor(
    private val backupRepository: BackupRepository,
    private val settingsRepository: SettingsBackupRepository,
    private val clock: Clock,
) {

    /** The encoded document plus what it contains, for user feedback. */
    data class Export(
        val content: String,
        val summary: BackupSummary,
    )

    /**
     * @param appVersion the app's `versionName`, recorded in the file for diagnostics.
     * @param passphrase when non-null, the file is encrypted with it. Not
     *   retained: the caller owns wiping the array afterwards.
     */
    suspend operator fun invoke(appVersion: String?, passphrase: CharArray? = null): Export {
        val file = snapshot(appVersion)
        return Export(content = encode(file, passphrase), summary = file.summary(isEncrypted = passphrase != null))
    }

    /** The document an export would write now, not encoded yet. */
    suspend fun snapshot(appVersion: String?): BackupFile = BackupFile(
        version = BackupFile.CURRENT_VERSION,
        exportedAtEpochMilli = clock.millis(),
        appVersion = appVersion,
        data = backupRepository.createSnapshot().copy(
            settings = settingsRepository.snapshotSettings(),
        ),
    )

    /** [file] as text, sealed when there is a [passphrase]; the same terms as [invoke]. */
    fun encode(file: BackupFile, passphrase: CharArray?): String {
        val json = BackupCodec.encode(file)
        return passphrase?.let { BackupCodec.encode(BackupCrypto.seal(json, it)) } ?: json
    }
}

/**
 * What the file holds, in a few characters: two files with the same data and
 * settings have the same one, whenever and by whichever version they were made.
 */
internal fun BackupFile.fingerprint(): String {
    val content = BackupCodec.encode(copy(exportedAtEpochMilli = 0L, appVersion = null))
    return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).joinToString("") { "%02x".format(it) }
}
