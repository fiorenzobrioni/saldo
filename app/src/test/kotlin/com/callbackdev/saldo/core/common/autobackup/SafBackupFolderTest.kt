package com.callbackdev.saldo.core.common.autobackup

import android.app.Application
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.domain.backup.BackupFolder.Access
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** The automatic copy's folder against a real document provider, over files on disk (Fase 63). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SafBackupFolderTest {

    /** The least a provider must do to hold a tree of documents; the document id is the path under [root]. */
    class DiskProvider : DocumentsProvider() {
        lateinit var root: File
        var truncates = false

        override fun onCreate() = true
        override fun queryRoots(projection: Array<out String>?): Cursor = MatrixCursor(arrayOf("root_id"))
        override fun queryChildDocuments(parent: String, projection: Array<out String>?, order: String?): Cursor =
            MatrixCursor(COLUMNS)

        override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor {
            val file = file(documentId)
            return MatrixCursor(COLUMNS).apply { addRow(arrayOf(documentId, file.name)) }
        }

        override fun isChildDocument(parent: String, child: String) = child.startsWith(parent)
        override fun createDocument(parent: String, mimeType: String, name: String): String =
            "$parent/$name".also { File(root, it).createNewFile() }

        override fun deleteDocument(documentId: String) {
            file(documentId).delete()
        }

        override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
            // Reading back a file this provider keeps cutting short gives something else.
            if (truncates && mode == "r") file(id).writeText("half")
            return ParcelFileDescriptor.open(file(id), ParcelFileDescriptor.parseMode(mode))
        }

        private fun file(id: String) = File(root, id).takeIf { it.exists() } ?: throw FileNotFoundException(id)

        private companion object {
            val COLUMNS = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME)
        }
    }

    @get:Rule
    val disk = TemporaryFolder()

    private lateinit var provider: DiskProvider
    private lateinit var directory: File
    private val folders = SafBackupFolder(ApplicationProvider.getApplicationContext(), Dispatchers.Unconfined)

    private fun tree(authority: String = CLOUD): String =
        DocumentsContract.buildTreeDocumentUri(authority, "Copies").toString()

    private fun install(authority: String) {
        provider = Robolectric.buildContentProvider(DiskProvider::class.java).create(
            ProviderInfo().apply {
                this.authority = authority
                exported = true
                grantUriPermissions = true
                readPermission = android.Manifest.permission.MANAGE_DOCUMENTS
                writePermission = android.Manifest.permission.MANAGE_DOCUMENTS
            },
        ).get().also { it.root = disk.root }
    }

    @Before
    fun setUp() {
        directory = disk.newFolder("Copies")
        install(CLOUD)
    }

    @Test
    fun `a folder is adopted, written, read back and thinned out`() = runBlocking {
        val folder = folders.adopt(tree())
        assertEquals("Copies", folder.name)
        assertFalse(folder.isOnPhone)
        assertEquals(Access.READY, folders.access(folder))

        val copy = folders.write(folder, "saldo-auto.json", "{\"città\":1}")
        assertEquals("{\"città\":1}", File(directory, "saldo-auto.json").readText())
        assertTrue(folders.exists(copy))
        assertTrue(folders.delete(copy))
        assertFalse(folders.exists(copy))
        assertFalse(File(directory, "saldo-auto.json").exists())
        // Already gone counts as deleted: the list must not keep it for ever.
        assertTrue(folders.delete(copy))
    }

    @Test
    fun `a copy that does not read back whole is taken away`() = runBlocking {
        val folder = folders.adopt(tree())
        provider.truncates = true
        assertThrows(IOException::class.java) {
            runBlocking { folders.write(folder, "saldo-auto.json", "a whole backup") }
        }
        assertTrue(directory.list().orEmpty().isEmpty())
    }

    @Test
    fun `without the permission the folder is lost, unanswering it is only away`() = runBlocking {
        val folder = folders.adopt(tree())
        directory.deleteRecursively()
        assertEquals(Access.UNREACHABLE, folders.access(folder))
        folders.release(folder.uri)
        assertEquals(Access.LOST, folders.access(folder))
    }

    @Test
    fun `a folder of the phone is told apart, and lost when deleted`() = runBlocking {
        install(PHONE)
        val folder = folders.adopt(tree(PHONE))
        assertTrue(folder.isOnPhone)
        assertEquals(Access.READY, folders.access(folder))
        directory.deleteRecursively()
        assertEquals(Access.LOST, folders.access(folder))
    }

    private companion object {
        const val CLOUD = "org.example.cloud.documents"
        const val PHONE = "com.android.externalstorage.documents"
    }
}
