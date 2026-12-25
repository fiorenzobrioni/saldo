package com.callbackdev.saldo.core.common.autobackup

import android.app.KeyguardManager
import android.content.Context
import com.callbackdev.saldo.core.common.di.IoDispatcher
import com.callbackdev.saldo.core.domain.backup.SystemBackupCopy
import com.callbackdev.saldo.core.domain.backup.SystemBackupHandover
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.inject.Inject

/** Where the copy for Android's backup lives. Plain files, because the backup agent has nothing else (ADR 68). */
class SystemBackupFiles(context: Context) {

    /** The folder `data_extraction_rules.xml` names: whatever is in it goes to Android. */
    private val folder = File(context.filesDir, "system_backup")
    private val copy = File(folder, "saldo-backup.json.gz")

    /** Never backed up: it is about this phone. */
    private val handover = File(context.noBackupFilesDir, "system_backup_handover")
    private val draft = File(context.noBackupFilesDir, "system_backup_draft")

    fun read(): String? {
        if (copy.length() == 0L) return null
        return try {
            GZIPInputStream(copy.inputStream()).bufferedReader().use { it.readText() }
        } catch (_: IOException) {
            null
        }
    }

    /** Written aside and moved into place: Android never meets half a copy. */
    fun write(content: String) {
        GZIPOutputStream(draft.outputStream()).bufferedWriter().use { it.write(content) }
        folder.mkdirs()
        if (!draft.renameTo(copy)) throw IOException("The copy could not be put in place")
    }

    fun blank() {
        if (copy.exists()) copy.writeBytes(ByteArray(0))
        handover.delete()
    }

    /** Called by the agent; an empty or missing copy is no handover. */
    fun noteHandover(atEpochMilli: Long, isToCloud: Boolean) {
        if (copy.length() > 0L) handover.writeText("$atEpochMilli $isToCloud")
    }

    fun lastHandover(): SystemBackupHandover? {
        if (!handover.exists()) return null
        val parts = handover.readText().split(' ')
        val at = parts.first().toLongOrNull() ?: return null
        return SystemBackupHandover(Instant.ofEpochMilli(at), isToCloud = parts.getOrNull(1).toBoolean())
    }
}

/** [SystemBackupCopy] over [SystemBackupFiles], off the main thread. */
class FileSystemBackupCopy @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : SystemBackupCopy {

    private val files by lazy { SystemBackupFiles(context) }

    override suspend fun read(): String? = withContext(ioDispatcher) { files.read() }
    override suspend fun write(content: String) = withContext(ioDispatcher) { files.write(content) }
    override suspend fun blank() = withContext(ioDispatcher) { files.blank() }
    override suspend fun lastHandover(): SystemBackupHandover? = withContext(ioDispatcher) { files.lastHandover() }

    override fun isEncryptionPossible(): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
}
