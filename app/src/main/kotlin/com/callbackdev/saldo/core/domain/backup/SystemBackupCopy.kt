package com.callbackdev.saldo.core.domain.backup

import java.time.Instant

/** When Android last took the copy, and what for. */
data class SystemBackupHandover(
    val at: Instant,
    /** False when it was for a direct transfer to another phone. */
    val isToCloud: Boolean,
)

/**
 * The one file of Saldo that Android's own backup may take (ADR 68): the same
 * document as an export, compressed. It exists only by the user's choice, or
 * because Android brought it here from another phone.
 */
interface SystemBackupCopy {

    /** The document, null when there is none or it does not read. */
    suspend fun read(): String?

    suspend fun write(content: String)

    /**
     * Leaves an empty file in place of the copy. Not deleted, because with
     * nothing to take Android may well keep the last copy it took: an empty one
     * replaces it at the next backup.
     */
    suspend fun blank()

    suspend fun lastHandover(): SystemBackupHandover?

    /** Whether the phone has the screen lock Android needs to encrypt its backup. */
    fun isEncryptionPossible(): Boolean
}
