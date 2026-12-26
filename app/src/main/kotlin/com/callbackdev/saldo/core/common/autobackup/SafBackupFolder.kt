package com.callbackdev.saldo.core.common.autobackup

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.callbackdev.saldo.core.common.di.IoDispatcher
import com.callbackdev.saldo.core.domain.backup.BackupFolder
import com.callbackdev.saldo.core.domain.backup.BackupFolderRef
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/**
 * [BackupFolder] on the Storage Access Framework: a tree the user picked, with
 * the permission kept across restarts. Providers answer failures each in their
 * own way, so every call here takes any exception for the one thing it means.
 */
class SafBackupFolder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : BackupFolder {

    private val resolver: ContentResolver get() = context.contentResolver

    override suspend fun adopt(uri: String): BackupFolderRef = withContext(ioDispatcher) {
        val tree = uri.toUri()
        resolver.takePersistableUriPermission(tree, PERMISSIONS)
        BackupFolderRef(
            uri = uri,
            name = runCatching { nameOf(tree.asDocument()) }.getOrNull()
                ?: tree.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty(),
            isOnPhone = tree.authority in ON_PHONE,
        )
    }

    override suspend fun release(uri: String) {
        withContext(ioDispatcher) {
            runCatching { resolver.releasePersistableUriPermission(uri.toUri(), PERMISSIONS) }
        }
    }

    override suspend fun access(folder: BackupFolderRef): BackupFolder.Access = withContext(ioDispatcher) {
        val tree = folder.uri.toUri()
        val isGranted = resolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }
        val isThere = isGranted && runCatching { nameOf(tree.asDocument()) }.getOrNull() != null
        when {
            isThere -> BackupFolder.Access.READY
            // A folder of the phone that does not answer was deleted or moved; one
            // of a service may just be offline.
            !isGranted || folder.isOnPhone -> BackupFolder.Access.LOST
            else -> BackupFolder.Access.UNREACHABLE
        }
    }

    override suspend fun write(folder: BackupFolderRef, name: String, content: String): String =
        withContext(ioDispatcher) {
            val document = DocumentsContract.createDocument(resolver, folder.uri.toUri().asDocument(), MIME_TYPE, name)
                ?: throw IOException("The folder would not take a new document")
            val isWhole = runCatching {
                val stream = resolver.openOutputStream(document, "w") ?: throw IOException("Cannot open the copy")
                stream.bufferedWriter().use { it.write(content) }
                resolver.openInputStream(document)?.bufferedReader()?.use { it.readText() } == content
            }
            if (isWhole.getOrDefault(false)) return@withContext document.toString()
            // Half a copy is worse than none: it would be trusted on the wrong day.
            runCatching { DocumentsContract.deleteDocument(resolver, document) }
            throw IOException("The copy was not written whole", isWhole.exceptionOrNull())
        }

    override suspend fun exists(uri: String): Boolean = withContext(ioDispatcher) {
        runCatching { nameOf(uri.toUri()) }.getOrNull() != null
    }

    override suspend fun delete(uri: String): Boolean = withContext(ioDispatcher) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri.toUri()) }.getOrDefault(false) || !exists(uri)
    }

    private fun Uri.asDocument(): Uri =
        DocumentsContract.buildDocumentUriUsingTree(this, DocumentsContract.getTreeDocumentId(this))

    /** The name of a document, null when it is not there. */
    private fun nameOf(document: Uri): String? =
        resolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else null }

    private companion object {
        const val PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val MIME_TYPE = "application/json"

        /** The system's own providers: the storage of the phone, with its SD card, and the downloads. */
        val ON_PHONE = setOf(
            "com.android.externalstorage.documents",
            "com.android.providers.downloads.documents",
        )
    }
}
