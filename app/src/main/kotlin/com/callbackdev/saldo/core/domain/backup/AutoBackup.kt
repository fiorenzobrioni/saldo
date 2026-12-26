package com.callbackdev.saldo.core.domain.backup

import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** The folder the automatic copies go to, chosen once in the system's picker (ADR 17). */
data class BackupFolderRef(
    /** The tree URI the system granted, as text: the domain never looks inside. */
    val uri: String,
    val name: String,
    /**
     * Whether the folder lives on this phone. A copy there survives a mistake or
     * an uninstall and not the loss of the phone, and the app says so.
     */
    val isOnPhone: Boolean,
)

/** A copy this installation wrote. */
data class BackupCopy(val uri: String, val writtenAt: Instant)

enum class AutoBackupFailureReason {
    /** The folder is gone or the permission on it was taken back: only the user can fix it. */
    FOLDER_LOST,

    /** The folder is there but would not take the file: full, offline, busy. It may pass by itself. */
    WRITE_FAILED,

    /** The key that guards the passphrase is gone: the copies cannot be encrypted any more. */
    PASSPHRASE_LOST,
}

/** A failure still standing, and since when. */
data class AutoBackupFailure(val reason: AutoBackupFailureReason, val since: Instant)

/** The automatic copy as it stands; with no [folder] it is off. */
data class AutoBackupState(
    val folder: BackupFolderRef? = null,
    /** The passphrase of the copies, wrapped by [PassphraseVault]; null when they are not encrypted. */
    val sealedPassphrase: String? = null,
    /** The copies this installation wrote and still keeps, the only files it may delete. */
    val copies: List<BackupCopy> = emptyList(),
    /** What the last copy held, to write another only when something changed. */
    val fingerprint: String? = null,
    /** The last time the copies were found up to date. */
    val checkedAt: Instant? = null,
    val failure: AutoBackupFailure? = null,
    /** The day the standing failure was last announced. */
    val failureNotifiedOn: LocalDate? = null,
) {
    val isOn: Boolean get() = folder != null
    val isEncrypted: Boolean get() = sealedPassphrase != null
    val lastCopyAt: Instant? get() = copies.maxOfOrNull { it.writtenAt }

    /** Whether the data has an up-to-date copy that would survive the loss of this phone. */
    val protectsElsewhere: Boolean
        get() = folder?.isOnPhone == false && failure == null && lastCopyAt != null
}

/** The folder as the automatic copy uses it, on the system's document providers. */
interface BackupFolder {

    enum class Access { READY, LOST, UNREACHABLE }

    /** Keeps the permission on the folder just picked and says what it is. */
    suspend fun adopt(uri: String): BackupFolderRef

    /** Gives the permission back; the files stay. */
    suspend fun release(uri: String)

    suspend fun access(folder: BackupFolderRef): Access

    /** Writes a new document and reads it back; throws, leaving nothing behind, when it is not whole. */
    @Throws(IOException::class)
    suspend fun write(folder: BackupFolderRef, name: String, content: String): String

    suspend fun exists(uri: String): Boolean

    /** Deletes a copy; true when it is no longer there. */
    suspend fun delete(uri: String): Boolean
}

/**
 * Keeps the passphrase of the automatic copies on this phone and nowhere else
 * (ADR 44): what it returns is unreadable without a key that cannot leave the
 * device.
 */
interface PassphraseVault {
    fun seal(passphrase: CharArray): String

    /** The passphrase, for the caller to wipe; null when the key is gone. */
    fun open(sealed: String): CharArray?

    fun clear()
}

/**
 * Which copies to keep: the newest of each of the last [DAYS] days with a copy,
 * and the newest of each of the last [MONTHS] months. The days cover a mistake
 * noticed at once, the months one noticed late: five days of ordinary use would
 * otherwise be enough to replace every copy from before it.
 */
object BackupRotation {

    const val DAYS = 5
    const val MONTHS = 4

    fun expired(copies: List<BackupCopy>, zone: ZoneId): List<BackupCopy> {
        val newestFirst = copies.sortedByDescending { it.writtenAt }
        fun day(copy: BackupCopy): LocalDate = copy.writtenAt.atZone(zone).toLocalDate()
        val daily = newestFirst.distinctBy(::day).take(DAYS)
        val monthly = newestFirst.distinctBy { YearMonth.from(day(it)) }.take(MONTHS)
        return copies - (daily + monthly).toSet()
    }
}
