package com.callbackdev.saldo.feature.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.backup.BackupFile
import com.callbackdev.saldo.core.domain.backup.BackupSummary
import com.callbackdev.saldo.core.domain.usecase.ExportBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.ImportBackupUseCase
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/** The export across the destination picker: a file asked for encrypted is never written in the clear. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class BackupViewModelTest {

    private val clock: Clock = Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneId.of("Europe/Rome"))
    private val uri = mockk<Uri>()
    private val written = ByteArrayOutputStream()
    private var existing = ByteArray(0)
    private val resolver = mockk<ContentResolver> {
        every { openOutputStream(uri, "wt") } returns written
        every { openInputStream(uri) } answers { existing.inputStream() }
    }
    private val screens = ViewModelStore()
    private val preferences = mockk<UserPreferencesRepository>(relaxUnitFun = true) {
        every { lastBackupAtEpochMilli } returns flowOf(null)
        every { backupEncryptionEnabled } returns flowOf(true)
    }
    private val summary = BackupSummary(
        exportedAt = clock.instant(),
        appVersion = null,
        accounts = 1,
        categories = 1,
        transactions = 1,
        recurringRules = 0,
        tags = 0,
    )

    /** What the export was given, copied at the call: the view model wipes the array afterwards. */
    private val passphrases = mutableListOf<String?>()
    private val exportBackup = mockk<ExportBackupUseCase> {
        coEvery { this@mockk.invoke(any(), any()) } coAnswers {
            val passphrase = secondArg<CharArray?>()?.concatToString()
            passphrases += passphrase
            ExportBackupUseCase.Export(if (passphrase == null) "plain" else "sealed", summary)
        }
    }

    private val importBackup = mockk<ImportBackupUseCase>(relaxUnitFun = true)

    private fun viewModel() = BackupViewModel(
        context = mockk<Context> { every { contentResolver } returns resolver },
        exportBackup = exportBackup,
        importBackup = importBackup,
        eraseAllData = mockk(),
        generateRecurringMovements = mockk { coEvery { this@mockk.invoke(any()) } returns emptyList() },
        userPreferences = preferences,
        clock = clock,
        ioDispatcher = UnconfinedTestDispatcher(),
        defaultDispatcher = UnconfinedTestDispatcher(),
        applicationScope = CoroutineScope(UnconfinedTestDispatcher()),
    ).also { screens.put("backup", it) }

    @BeforeEach
    fun setUp() {
        mockkStatic(DocumentsContract::class)
        every { DocumentsContract.deleteDocument(any(), any()) } returns true
    }

    @AfterEach
    fun tearDown() = unmockkStatic(DocumentsContract::class)

    @Test
    fun `an encrypted export uses the passphrase just confirmed`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onExportPassphraseConfirmed("correct horse")
            assertEquals(BackupEvent.LaunchExportPicker(encrypted = true), awaitItem())
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            assertEquals(BackupEvent.ExportCompleted(summary), awaitItem())
        }
        assertEquals(listOf<String?>("correct horse"), passphrases)
        assertEquals("sealed", written.toString())
    }

    /** The process died behind the picker: the screen is back, its view model is a new one. */
    @Test
    fun `an encrypted export with no passphrase left writes nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            assertEquals(BackupEvent.ExportPassphraseLost, awaitItem())
        }
        assertEquals("", written.toString())
        assertEquals(emptyList<String?>(), passphrases)
        verify { DocumentsContract.deleteDocument(resolver, uri) }
        coVerify(exactly = 0) { preferences.setLastBackupAt(any()) }
    }

    /** The picker can also give back an older backup, to write over: nothing written, nothing lost. */
    @Test
    fun `a refused or failed export never deletes a file that was already there`() = runTest {
        existing = "an older backup".toByteArray()
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            assertEquals(BackupEvent.ExportPassphraseLost, awaitItem())
            coEvery { exportBackup(any(), any()) } throws IOException("no data")
            viewModel.onExportDestinationPicked(uri, encrypted = false)
            assertEquals(BackupEvent.ExportFailed, awaitItem())
        }
        verify(exactly = 0) { DocumentsContract.deleteDocument(any(), any()) }
    }

    @Test
    fun `an export goes on when its screen is left`() = runTest {
        val isBuilt = CompletableDeferred<Unit>()
        coEvery { exportBackup(any(), any()) } coAnswers {
            isBuilt.await()
            ExportBackupUseCase.Export("late", summary)
        }
        viewModel().onExportDestinationPicked(uri, encrypted = false)
        screens.clear()
        isBuilt.complete(Unit)
        assertEquals("late", written.toString())
        coVerify { preferences.setLastBackupAt(clock.millis()) }
    }

    /** Two pickers opened one after the other: the first takes the passphrase. */
    @Test
    fun `a second destination for one passphrase is refused, and the next export works`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onExportPassphraseConfirmed("correct horse")
            awaitItem()
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            awaitItem()
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            assertEquals(BackupEvent.ExportPassphraseLost, awaitItem())
            viewModel.onExportPassphraseConfirmed("battery staple")
            awaitItem()
            viewModel.onExportDestinationPicked(uri, encrypted = true)
            assertEquals(BackupEvent.ExportCompleted(summary), awaitItem())
        }
        assertEquals(listOf<String?>("correct horse", "battery staple"), passphrases)
    }

    @Test
    fun `a plain export needs no passphrase`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onExportDestinationPicked(uri, encrypted = false)
            assertEquals(BackupEvent.ExportCompleted(summary), awaitItem())
        }
        assertEquals("plain", written.toString())
    }

    /** The copy of another phone is answered only once its data is in: before that it may be the only one. */
    @Test
    fun `what follows a restore waits for the confirmation, and belongs to its source`() = runTest {
        val file = mockk<BackupFile>()
        every { importBackup.inspect(any()) } returns ImportBackupUseCase.Inspection.Valid(file, summary)
        var adopted = 0
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onRestoreFrom(onRestored = { adopted++ }) { "from the phone's backup" }
            assertEquals(0, adopted)
            viewModel.onRestoreConfirmed()
            assertEquals(BackupEvent.RestoreCompleted(summary), awaitItem())
            assertEquals(1, adopted)
            // A file picked afterwards says nothing about that copy.
            viewModel.onRestoreFilePicked(uri)
            viewModel.onRestoreConfirmed()
            assertEquals(BackupEvent.RestoreCompleted(summary), awaitItem())
        }
        assertEquals(1, adopted)
    }
}
