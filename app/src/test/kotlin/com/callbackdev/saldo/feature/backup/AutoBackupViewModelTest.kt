package com.callbackdev.saldo.feature.backup

import app.cash.turbine.test
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.backup.BackupFolderRef
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.usecase.AutoBackupOutcome
import com.callbackdev.saldo.core.domain.usecase.ConfigureAutoBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.RunAutoBackupUseCase
import com.callbackdev.saldo.testing.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Turning the automatic copy on, across the folder picker, and offering it (Fase 63). */
@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class AutoBackupViewModelTest {

    /** What it was turned on with, copied at the call: the array is wiped afterwards. */
    private val turnedOn = mutableListOf<Pair<String, String?>>()
    private val configure = mockk<ConfigureAutoBackupUseCase>(relaxUnitFun = true) {
        coEvery { turnOn(any(), any()) } coAnswers { turnedOn += firstArg<String>() to secondArg<CharArray?>()?.concatToString() }
    }
    private val runCopy = mockk<RunAutoBackupUseCase> { coEvery { this@mockk.invoke(any()) } returns AutoBackupOutcome.Written }

    private fun viewModel() = AutoBackupViewModel(
        store = mockk { every { state } returns flowOf(AutoBackupState()) },
        configure = configure,
        runAutoBackup = runCopy,
        applicationScope = CoroutineScope(UnconfinedTestDispatcher()),
    )

    @Test
    fun `with a passphrase the folder is asked after it, and the first copy is made at once`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onTurnOnRequested(encrypted = true)
            expectNoEvents()
            viewModel.onPassphraseConfirmed("correct horse")
            assertEquals(AutoBackupEvent.LaunchFolderPicker(FolderRequest.TURN_ON_ENCRYPTED), awaitItem())
            viewModel.onFolderPicked("tree", FolderRequest.TURN_ON_ENCRYPTED)
            assertEquals(AutoBackupEvent.Ran(AutoBackupOutcome.Written), awaitItem())
        }
        assertEquals(listOf<Pair<String, String?>>("tree" to "correct horse"), turnedOn)
    }

    /** The process died behind the picker: copies asked for encrypted are never made in the clear. */
    @Test
    fun `a folder that comes back without its passphrase turns nothing on`() = runTest {
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onFolderPicked("tree", FolderRequest.TURN_ON_ENCRYPTED)
            assertEquals(AutoBackupEvent.PassphraseLost, awaitItem())
        }
        assertEquals(emptyList<Pair<String, String?>>(), turnedOn)
        coVerify(exactly = 0) { runCopy.invoke(any()) }
    }

    @Test
    fun `a folder the system would not give is said, and nothing runs`() = runTest {
        coEvery { configure.changeFolder(any()) } throws SecurityException("no")
        val viewModel = viewModel()
        viewModel.events.test {
            viewModel.onFolderPicked("tree", FolderRequest.CHANGE)
            assertEquals(AutoBackupEvent.SetupFailed, awaitItem())
        }
        coVerify(exactly = 0) { runCopy.invoke(any()) }
    }

    @Test
    fun `the offer is for who has used the app a week and has no copy of any kind`() = runTest {
        val now = Instant.parse("2026-12-25T09:00:00Z")
        suspend fun isOffered(
            createdAt: String = "2026-12-18T09:00:00Z",
            lastBackup: Long? = null,
            isDismissed: Boolean = false,
            isInSystemBackup: Boolean = false,
            state: AutoBackupState = AutoBackupState(),
        ): Boolean {
            val account = mockk<Account> { every { this@mockk.createdAt } returns Instant.parse(createdAt) }
            val offer = BackupOfferViewModel(
                store = mockk<AutoBackupStore> {
                    every { this@mockk.state } returns flowOf(state)
                    every { isOfferDismissed } returns flowOf(isDismissed)
                    every { this@mockk.isInSystemBackup } returns flowOf(isInSystemBackup)
                },
                userPreferences = mockk<UserPreferencesRepository> {
                    every { lastBackupAtEpochMilli } returns flowOf(lastBackup)
                },
                accountRepository = mockk<AccountRepository> { every { observeAccounts() } returns flowOf(listOf(account)) },
                clock = Clock.fixed(now, ZoneOffset.UTC),
            )
            var offered = false
            offer.isOffered.test { offered = expectMostRecentItem(); cancelAndIgnoreRemainingEvents() }
            return offered
        }
        assertEquals(true, isOffered())
        assertEquals(false, isOffered(createdAt = "2026-12-19T09:00:00Z"))
        assertEquals(false, isOffered(lastBackup = 1L))
        assertEquals(false, isOffered(isDismissed = true))
        assertEquals(false, isOffered(isInSystemBackup = true))
        assertEquals(false, isOffered(state = AutoBackupState(BackupFolderRef("tree", "Copies", true))))
    }
}
