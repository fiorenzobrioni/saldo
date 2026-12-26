package com.callbackdev.saldo.core.domain.usecase

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.autobackup.FileSystemBackupCopy
import com.callbackdev.saldo.core.common.autobackup.SystemBackupFiles
import com.callbackdev.saldo.core.domain.backup.BackupCodec
import com.callbackdev.saldo.core.domain.backup.BackupData
import com.callbackdev.saldo.core.domain.backup.SettingsBackup
import com.callbackdev.saldo.core.domain.backup.TagBackup
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BackupRepository
import com.callbackdev.saldo.core.domain.repository.SettingsBackupRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

/** The copy for Android's own backup, on the real files the agent and the extraction rules look at (ADR 68). */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SystemBackupUseCaseTest {

    @get:Rule
    val disk = TemporaryFolder()

    private val now = Instant.parse("2026-12-25T09:00:00Z")
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.filesDir, "system_backup")
    private val files = SystemBackupFiles(context)
    private val store by lazy {
        AutoBackupStore(PreferenceDataStoreFactory.create { File(disk.root, "auto.preferences_pb") })
    }
    private var data = BackupData()
    private var accounts = listOf(mockk<Account>())
    private val systemBackup by lazy {
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        SystemBackupUseCase(
            store = store,
            copy = FileSystemBackupCopy(context, Dispatchers.Unconfined),
            exportBackup = ExportBackupUseCase(
                mockk<BackupRepository> { coEvery { createSnapshot() } answers { data } },
                mockk<SettingsBackupRepository> { coEvery { snapshotSettings() } returns SettingsBackup() },
                clock,
            ),
            accountRepository = mockk<AccountRepository> { every { observeAccounts() } answers { flowOf(accounts) } },
            clock = clock,
        )
    }

    private fun tagNames() = BackupCodec.decode(checkNotNull(files.read())).data.tags.map { it.name }

    @Test
    fun `until it is asked for there is nothing for Android to take`() = runBlocking {
        assertTrue(systemBackup.sync("1"))
        assertFalse(folder.exists())
    }

    @Test
    fun `on, the folder holds the copy and nothing else, kept up to date`() = runBlocking {
        assertTrue(systemBackup.turnOn("1"))
        assertEquals(listOf("saldo-backup.json.gz"), folder.list()?.toList())
        data = BackupData(tags = listOf(TagBackup(1L, "Città")))
        systemBackup.sync("1")
        assertEquals(listOf("Città"), tagNames())
        // Its own copy is not one from another phone.
        assertNull(systemBackup.waitingCopy())
    }

    @Test
    fun `off, an empty copy is left to replace the one Android has`() = runBlocking {
        systemBackup.turnOn("1")
        files.noteHandover(now.toEpochMilli(), isToCloud = true)
        systemBackup.turnOff()
        assertEquals(0L, File(folder, "saldo-backup.json.gz").length())
        assertNull(files.read())
        assertNull(files.lastHandover())
        assertNull(systemBackup.waitingCopy())
        assertFalse(store.isInSystemBackup.first())
    }

    @Test
    fun `a copy from another phone waits, and the daily run does not touch it`() = runBlocking {
        files.write("from the old phone")
        assertEquals("from the old phone", systemBackup.waitingCopy())
        systemBackup.sync("1")
        assertEquals("from the old phone", files.read())
    }

    @Test
    fun `an app left without accounts keeps its last copy`() = runBlocking {
        data = BackupData(tags = listOf(TagBackup(1L, "Holiday")))
        systemBackup.turnOn("1")
        accounts = emptyList()
        data = BackupData()
        systemBackup.sync("1")
        assertEquals(listOf("Holiday"), tagNames())
    }

    @Test
    fun `it counts as a backup only when lately taken to the cloud`() = runBlocking {
        systemBackup.turnOn("1")
        assertFalse(systemBackup.isCovering())
        files.noteHandover(now.minus(Duration.ofDays(6)).toEpochMilli(), isToCloud = true)
        assertTrue(systemBackup.isCovering())
        files.noteHandover(now.minus(Duration.ofDays(6)).toEpochMilli(), isToCloud = false)
        assertFalse(systemBackup.isCovering())
        files.noteHandover(now.minus(Duration.ofDays(8)).toEpochMilli(), isToCloud = true)
        assertFalse(systemBackup.isCovering())
        assertNotNull(files.lastHandover())
    }
}
