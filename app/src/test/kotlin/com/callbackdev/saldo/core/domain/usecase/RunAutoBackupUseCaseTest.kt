package com.callbackdev.saldo.core.domain.usecase

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.domain.backup.AutoBackupFailureReason
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.backup.BackupContent
import com.callbackdev.saldo.core.domain.backup.BackupCodec
import com.callbackdev.saldo.core.domain.backup.BackupCrypto
import com.callbackdev.saldo.core.domain.backup.BackupData
import com.callbackdev.saldo.core.domain.backup.BackupFolder
import com.callbackdev.saldo.core.domain.backup.BackupFolderRef
import com.callbackdev.saldo.core.domain.backup.PassphraseVault
import com.callbackdev.saldo.core.domain.backup.SettingsBackup
import com.callbackdev.saldo.core.domain.backup.TagBackup
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.BackupRepository
import com.callbackdev.saldo.core.domain.repository.SettingsBackupRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** The automatic copy, on a folder in memory and the real store, export and encryption (Fase 63). */
class RunAutoBackupUseCaseTest {

    /** A folder that can lose its permission, refuse a write, or have a file taken away from outside. */
    private class MemoryFolder(private val isOnPhone: Boolean = true) : BackupFolder {
        val files = linkedMapOf<String, String>()
        val released = mutableListOf<String>()
        var access = BackupFolder.Access.READY
        var isFull = false

        override suspend fun adopt(uri: String) = BackupFolderRef(uri, "Copies", isOnPhone)
        override suspend fun release(uri: String) { released += uri }
        override suspend fun access(folder: BackupFolderRef) = access
        override suspend fun write(folder: BackupFolderRef, name: String, content: String): String {
            if (isFull) throw IOException("full")
            check(name !in files) { "a copy is never written over another" }
            files[name] = content
            return name
        }
        override suspend fun exists(uri: String) = uri in files
        override suspend fun delete(uri: String): Boolean { files.remove(uri); return true }
    }

    private class MemoryVault : PassphraseVault {
        var hasKey = true
        override fun seal(passphrase: CharArray) = passphrase.concatToString().reversed()
        override fun open(sealed: String) = if (hasKey) sealed.reversed().toCharArray() else null
        override fun clear() { hasKey = false }
    }

    private class MemoryPreferences : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class MovingClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    private val clock = MovingClock(Instant.parse("2026-12-20T09:00:00Z"))
    private val folder = MemoryFolder()
    private val vault = MemoryVault()
    private val store = AutoBackupStore(MemoryPreferences())
    private var data = BackupData()
    private var accounts = listOf(mockk<Account>())
    private val configure = ConfigureAutoBackupUseCase(store, folder, vault)
    private val run = RunAutoBackupUseCase(
        store = store,
        folders = folder,
        vault = vault,
        exportBackup = ExportBackupUseCase(
            mockk<BackupRepository> { coEvery { createSnapshot() } answers { data } },
            mockk<SettingsBackupRepository> { coEvery { snapshotSettings() } returns SettingsBackup() },
            clock,
        ),
        accountRepository = mockk<AccountRepository> { every { observeAccounts() } answers { flowOf(accounts) } },
        clock = clock,
    )

    private suspend fun state(): AutoBackupState = store.state.first()
    private fun change(name: String) { data = BackupData(tags = listOf(TagBackup(id = 1L, name = name))) }
    private fun nextDay(days: Long = 1) { clock.now += Duration.ofDays(days) }

    @Test
    fun `off, or with nothing in the app, it writes nothing`() = runTest {
        assertEquals(AutoBackupOutcome.Idle, run("1"))
        configure.turnOn("tree", null)
        accounts = emptyList()
        assertEquals(AutoBackupOutcome.Idle, run("1"))
        assertTrue(folder.files.isEmpty())
    }

    @Test
    fun `a copy is written when something changed, whatever the app's version`() = runTest {
        configure.turnOn("tree", null)
        assertEquals(AutoBackupOutcome.Written, run("1"))
        nextDay()
        assertEquals(AutoBackupOutcome.UpToDate, run("2"))
        assertEquals(clock.now, state().checkedAt)
        assertEquals(1, folder.files.size)
        change("Holiday")
        assertEquals(AutoBackupOutcome.Written, run("2"))
        assertEquals(setOf("saldo-auto-2026-12-20-090000.json", "saldo-auto-2026-12-21-090000.json"), folder.files.keys)
        assertTrue(BackupCodec.read(folder.files.values.last()) is BackupContent.Plain)
    }

    @Test
    fun `a copy taken away from the folder is written again`() = runTest {
        configure.turnOn("tree", null)
        run("1")
        folder.files.clear()
        nextDay()
        assertEquals(AutoBackupOutcome.Written, run("1"))
    }

    @Test
    fun `an encrypted copy opens with the passphrase and nothing else`() = runTest {
        configure.turnOn("tree", "correct horse".toCharArray())
        assertEquals(AutoBackupOutcome.Written, run("1"))
        val (name, content) = folder.files.entries.single()
        assertTrue(name.endsWith("-enc.json"))
        val envelope = (BackupCodec.read(content) as BackupContent.Encrypted).envelope
        assertEquals(data.tags, BackupCodec.decode(BackupCrypto.open(envelope, "correct horse".toCharArray())).data.tags)

        // Never in the clear once the passphrase cannot be read.
        vault.hasKey = false
        change("Holiday")
        nextDay()
        assertEquals(AutoBackupOutcome.Failed(AutoBackupFailureReason.PASSPHRASE_LOST, isAlertDue = true), run("1"))
        assertEquals(1, folder.files.size)
    }

    @Test
    fun `only the copies of this installation are thinned out`() = runTest {
        folder.files["saldo-auto-2026-01-01-090000.json"] = "the old phone's"
        configure.turnOn("tree", null)
        repeat(10) { day ->
            change("day $day")
            run("1")
            nextDay()
        }
        assertTrue("saldo-auto-2026-01-01-090000.json" in folder.files)
        assertEquals(state().copies.map { it.uri }.toSet() + "saldo-auto-2026-01-01-090000.json", folder.files.keys)
        assertEquals(5, state().copies.size)
    }

    @Test
    fun `a failed copy touches none of the old ones, and passes when the folder is back`() = runTest {
        configure.turnOn("tree", null)
        run("1")
        change("Holiday")
        folder.isFull = true
        nextDay()
        assertEquals(AutoBackupOutcome.Failed(AutoBackupFailureReason.WRITE_FAILED, isAlertDue = false), run("1"))
        assertEquals(1, folder.files.size)
        folder.isFull = false
        assertEquals(AutoBackupOutcome.Written, run("1"))
        assertNull(state().failure)
    }

    @Test
    fun `a failure that may pass is announced after three days, then every week`() = runTest {
        configure.turnOn("tree", null)
        folder.access = BackupFolder.Access.UNREACHABLE
        val alerts = (0 until 12).filter {
            val outcome = run("1") as AutoBackupOutcome.Failed
            nextDay()
            outcome.isAlertDue
        }
        assertEquals(listOf(3, 10), alerts)
    }

    @Test
    fun `a lost folder is announced at once, even with nothing new to copy`() = runTest {
        configure.turnOn("tree", null)
        run("1")
        folder.access = BackupFolder.Access.LOST
        assertEquals(AutoBackupOutcome.Failed(AutoBackupFailureReason.FOLDER_LOST, isAlertDue = true), run("1"))
        assertEquals(AutoBackupOutcome.Failed(AutoBackupFailureReason.FOLDER_LOST, isAlertDue = false), run("1"))
    }

    @Test
    fun `another folder starts afresh with the same passphrase, and off forgets everything`() = runTest {
        configure.turnOn("tree", "correct horse".toCharArray())
        run("1")
        configure.changeFolder("other")
        assertEquals(listOf("tree"), folder.released)
        assertTrue(state().isEncrypted)
        assertTrue(state().copies.isEmpty())
        nextDay()
        assertEquals(AutoBackupOutcome.Written, run("1"))
        assertEquals(2, folder.files.size)

        configure.turnOff()
        assertEquals(AutoBackupState(), state())
        assertFalse(vault.hasKey)
        assertEquals(2, folder.files.size)
    }
}
