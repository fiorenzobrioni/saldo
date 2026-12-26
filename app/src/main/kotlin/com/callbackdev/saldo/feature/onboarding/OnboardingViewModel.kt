package com.callbackdev.saldo.feature.onboarding

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.BuildConfig
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.common.di.DefaultDispatcher
import com.callbackdev.saldo.core.common.di.IoDispatcher
import com.callbackdev.saldo.core.common.money.MoneyInput
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.designsystem.visuals.AccountVisuals
import com.callbackdev.saldo.core.domain.backup.BackupFile
import com.callbackdev.saldo.core.domain.backup.BackupSummary
import com.callbackdev.saldo.core.domain.backup.EncryptedBackup
import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.model.AccountType
import com.callbackdev.saldo.core.domain.model.fallbackCurrency
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.usecase.GenerateRecurringMovementsUseCase
import com.callbackdev.saldo.core.domain.usecase.ImportBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.SystemBackupUseCase
import com.callbackdev.saldo.feature.backup.UnlockRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject

/** The onboarding pages, in presentation order (ordinal = pager index). */
/** The four pages (ADR 55): the privacy page's points are the welcome's promises since 18 Oct 2026. */
enum class OnboardingPage { WELCOME, CURRENCY, ACCOUNT, NOTIFICATIONS }

/** Immutable state of the onboarding flow. */
data class OnboardingUiState(
    val page: OnboardingPage = OnboardingPage.WELCOME,
    val selectedCurrency: Currency = fallbackCurrency,
    val accountName: String = "",
    val balanceInput: String = "",
    /** A validated backup awaiting the user's confirmation, or null. */
    val pendingRestore: BackupSummary? = null,
    /**
     * Set while a picked encrypted backup waits for its passphrase (Fase 22).
     * The onboarding needs this as much as the Backup screen does: restoring on
     * a new phone is exactly when an encrypted file gets picked, and without it
     * the guided flow would be the one place that cannot read it.
     */
    val unlockRequest: UnlockRequest? = null,
    /** True while a write or restore is running (CTAs are disabled). */
    val isWorking: Boolean = false,
    /**
     * The first account exists, created here or restored: the pages before are
     * done with. Going back to them would offer to create it a second time.
     */
    val isSetUp: Boolean = false,
) {
    /** Where back has no page to go to it leaves the app. */
    val canGoBack: Boolean get() = page != OnboardingPage.WELCOME && !isSetUp

    val isAccountNameValid: Boolean get() = accountName.isNotBlank()
}

/** One-shot outcomes surfaced as snackbars. */
sealed interface OnboardingEvent {
    data object AccountSaveFailed : OnboardingEvent
    data class RestoreInvalid(val error: ImportBackupUseCase.Error) : OnboardingEvent
    data object RestoreFailed : OnboardingEvent
    data class RestoreCompleted(val summary: BackupSummary) : OnboardingEvent
}

/**
 * Drives the first-launch onboarding: currency choice (persisted as the
 * primary-currency override), inline creation of the first account, and the
 * optional restore from a backup file (same two-step inspect/confirm flow as
 * the Backup screen). Completion itself is owned by the caller
 * ([com.callbackdev.saldo.MainViewModel]), which flips the launch gate.
 */
@HiltViewModel
// One callback per form field/CTA is the natural shape of a guided flow.
@Suppress("LongParameterList", "TooManyFunctions")
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountRepository: AccountRepository,
    private val userPreferences: UserPreferencesRepository,
    private val importBackup: ImportBackupUseCase,
    private val generateRecurringMovements: GenerateRecurringMovementsUseCase,
    private val systemBackup: SystemBackupUseCase,
    private val clock: Clock,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    private val _events = Channel<OnboardingEvent>(Channel.BUFFERED)
    val events: Flow<OnboardingEvent> = _events.receiveAsFlow()

    /** A validated file held between inspection and confirmation. */
    private var pendingFile: BackupFile? = null

    /** Whether [pendingFile] is the copy of Android's backup: restored, this phone goes on giving it one. */
    private var isFromSystemBackup = false

    /** The container of a picked file, held while its passphrase is asked. */
    private var lockedEnvelope: EncryptedBackup? = null

    /** Guards against a double-tap creating two accounts; reset on failure. */
    private var isSaving = false

    init {
        // Prefilled so the typical path is amount + one tap; still editable.
        _uiState.update {
            it.copy(accountName = context.getString(R.string.onboarding_account_default_name))
        }
        offerCopyFromAnotherPhone()
    }

    /**
     * A copy Android brought here with its own backup (ADR 68) is offered at
     * once: on a new phone it is what the user is waiting for. Turned down, it
     * stays where it is and the Backup screen offers it again.
     */
    private fun offerCopyFromAnotherPhone() {
        viewModelScope.launch {
            val content = suspendRunCatching { systemBackup.waitingCopy() }.getOrNull() ?: return@launch
            val inspection = withContext(defaultDispatcher) { importBackup.inspect(content) }
            if (inspection is ImportBackupUseCase.Inspection.Valid) {
                isFromSystemBackup = true
                onInspected(inspection)
            }
        }
    }

    fun next() {
        _uiState.update { state ->
            val nextOrdinal = (state.page.ordinal + 1)
                .coerceAtMost(OnboardingPage.entries.lastIndex)
            state.copy(page = OnboardingPage.entries[nextOrdinal])
        }
    }

    /** Steps one page back; returns false where there is none ([OnboardingUiState.canGoBack]). */
    fun back(): Boolean {
        val state = _uiState.value
        if (!state.canGoBack) return false
        _uiState.update { it.copy(page = OnboardingPage.entries[state.page.ordinal - 1]) }
        return true
    }

    fun onCurrencySelected(currency: Currency) {
        _uiState.update { state ->
            state.copy(
                selectedCurrency = currency,
                balanceInput = rescale(state.balanceInput, currency),
            )
        }
    }

    /** Persists the currency choice (VISION: picked in onboarding) and advances. */
    fun confirmCurrency() {
        viewModelScope.launch {
            suspendRunCatching {
                userPreferences.setPrimaryCurrencyOverride(_uiState.value.selectedCurrency)
            }
            next()
        }
    }

    fun onAccountNameChanged(name: String) {
        _uiState.update { it.copy(accountName = name) }
    }

    fun onBalanceChanged(raw: String) {
        _uiState.update {
            it.copy(
                balanceInput = MoneyInput.sanitize(
                    raw,
                    MoneyMapper.fractionDigits(it.selectedCurrency),
                ),
            )
        }
    }

    /** Creates the first account with sensible defaults and moves on. */
    fun createAccount() {
        val state = _uiState.value
        if (isSaving || !state.isAccountNameValid) return
        isSaving = true
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val account = Account(
                name = state.accountName.trim(),
                type = AccountType.CHECKING,
                currency = state.selectedCurrency,
                initialBalance = MoneyInput.parse(state.balanceInput) ?: BigDecimal.ZERO,
                color = AccountVisuals.defaultColorFor(AccountType.CHECKING),
                icon = AccountVisuals.defaultIconFor(AccountType.CHECKING),
                isIncludedInTotal = true,
                isIncludedInBudget = true,
                createdAt = clock.instant(),
            )
            val result = suspendRunCatching { accountRepository.upsert(account) }
            isSaving = false
            _uiState.update { it.copy(isWorking = false) }
            result
                .onSuccess {
                    _uiState.update { it.copy(page = OnboardingPage.NOTIFICATIONS, isSetUp = true) }
                }
                .onFailure { _events.send(OnboardingEvent.AccountSaveFailed) }
        }
    }

    /** Skips account creation; the dashboard empty state offers it again later. */
    fun skipAccount() {
        _uiState.update { it.copy(page = OnboardingPage.NOTIFICATIONS) }
    }

    /**
     * Validates the picked backup: a plain file goes to the confirmation step, an
     * encrypted one asks for its passphrase first.
     */
    fun onRestoreFilePicked(uri: Uri) {
        if (_uiState.value.isWorking) return
        isFromSystemBackup = false
        _uiState.update { it.copy(isWorking = true) }
        viewModelScope.launch {
            val inspection = suspendRunCatching {
                val content = readDocument(uri)
                withContext(defaultDispatcher) { importBackup.inspect(content) }
            }
            _uiState.update { it.copy(isWorking = false) }
            inspection
                .onSuccess { outcome -> onInspected(outcome) }
                .onFailure { _events.send(OnboardingEvent.RestoreFailed) }
        }
    }

    /** Opens the picked container; a rejected passphrase keeps the dialog open. */
    fun onUnlockPassphraseSubmitted(passphrase: String) {
        val envelope = lockedEnvelope ?: return
        if (_uiState.value.unlockRequest?.isUnlocking == true) return
        _uiState.update { it.copy(unlockRequest = UnlockRequest(isUnlocking = true)) }
        viewModelScope.launch {
            val characters = passphrase.toCharArray()
            val inspection = withContext(defaultDispatcher) {
                importBackup.unlock(envelope, characters)
            }
            characters.fill('\u0000')
            if (inspection is ImportBackupUseCase.Inspection.Invalid &&
                inspection.error == ImportBackupUseCase.Error.WRONG_PASSPHRASE
            ) {
                _uiState.update { it.copy(unlockRequest = UnlockRequest(failed = true)) }
            } else {
                lockedEnvelope = null
                _uiState.update { it.copy(unlockRequest = null) }
                onInspected(inspection)
            }
        }
    }

    fun onUnlockDismissed() {
        lockedEnvelope = null
        _uiState.update { it.copy(unlockRequest = null) }
    }

    private suspend fun onInspected(inspection: ImportBackupUseCase.Inspection) {
        when (inspection) {
            is ImportBackupUseCase.Inspection.Valid -> {
                pendingFile = inspection.file
                _uiState.update { it.copy(pendingRestore = inspection.summary) }
            }

            is ImportBackupUseCase.Inspection.Locked -> {
                lockedEnvelope = inspection.envelope
                _uiState.update { it.copy(unlockRequest = UnlockRequest()) }
            }

            is ImportBackupUseCase.Inspection.Invalid ->
                _events.send(OnboardingEvent.RestoreInvalid(inspection.error))
        }
    }

    /** Restores the confirmed backup, then skips account creation entirely. */
    fun onRestoreConfirmed() {
        val file = pendingFile ?: return
        val summary = _uiState.value.pendingRestore ?: return
        pendingFile = null
        _uiState.update { it.copy(pendingRestore = null, isWorking = true) }
        viewModelScope.launch {
            val result = suspendRunCatching { importBackup.restore(file) }
            // Catch up restored rules right away (a backup may be days old);
            // failures here do not fail the restore (the launch catch-up retries).
            result.onSuccess {
                suspendRunCatching { generateRecurringMovements(LocalDate.now(clock)) }
                if (isFromSystemBackup) suspendRunCatching { systemBackup.turnOn(BuildConfig.VERSION_NAME) }
            }
            _uiState.update { it.copy(isWorking = false) }
            result
                .onSuccess {
                    _events.send(OnboardingEvent.RestoreCompleted(summary))
                    _uiState.update { it.copy(page = OnboardingPage.NOTIFICATIONS, isSetUp = true) }
                }
                .onFailure { _events.send(OnboardingEvent.RestoreFailed) }
        }
    }

    fun onRestoreDismissed() {
        pendingFile = null
        _uiState.update { it.copy(pendingRestore = null) }
    }

    /** Rescales a typed amount when the currency allows fewer decimals (e.g. JPY). */
    private fun rescale(input: String, currency: Currency): String {
        val digits = MoneyMapper.fractionDigits(currency)
        val parsed = MoneyInput.parse(input) ?: return input
        return if (parsed.scale() > digits) {
            parsed.setScale(digits, RoundingMode.HALF_UP).toPlainString()
        } else {
            input
        }
    }

    private suspend fun readDocument(uri: Uri): String =
        withContext(ioDispatcher) {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Cannot open $uri for reading")
            stream.bufferedReader().use { it.readText() }
        }
}
