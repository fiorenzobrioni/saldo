package com.callbackdev.saldo.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.BuildConfig
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.common.di.ApplicationScope
import com.callbackdev.saldo.core.domain.backup.AutoBackupState
import com.callbackdev.saldo.core.domain.usecase.AutoBackupOutcome
import com.callbackdev.saldo.core.domain.usecase.ConfigureAutoBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.RunAutoBackupUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why the folder picker was opened: what to do with the folder it gives back. */
enum class FolderRequest { TURN_ON, TURN_ON_ENCRYPTED, CHANGE }

data class AutoBackupUiState(
    val isLoaded: Boolean = false,
    val backup: AutoBackupState = AutoBackupState(),
    val isWorking: Boolean = false,
    val isAskingPassphrase: Boolean = false,
)

sealed interface AutoBackupEvent {
    /** The folder picker belongs to the screen; with encryption it opens once there is a passphrase. */
    data class LaunchFolderPicker(val request: FolderRequest) : AutoBackupEvent

    /** Android closed the app behind the picker and the passphrase with it: nothing was turned on. */
    data object PassphraseLost : AutoBackupEvent
    data object SetupFailed : AutoBackupEvent
    data class Ran(val outcome: AutoBackupOutcome) : AutoBackupEvent
}

/**
 * The automatic copy on the Backup screen (Fase 63): turning it on with a
 * folder and, if the user wants, a passphrase; the state of the last copy; a
 * copy on request. The passphrase lives here only across the folder picker,
 * exactly as in a manual export.
 */
@HiltViewModel
class AutoBackupViewModel @Inject constructor(
    store: AutoBackupStore,
    private val configure: ConfigureAutoBackupUseCase,
    private val runAutoBackup: RunAutoBackupUseCase,
    @param:ApplicationScope private val applicationScope: CoroutineScope,
) : ViewModel() {

    private val working = MutableStateFlow(false)
    private val askingPassphrase = MutableStateFlow(false)

    /** Alive only across the folder picker. */
    private var passphrase: CharArray? = null

    val uiState: StateFlow<AutoBackupUiState> = combine(
        store.state,
        working,
        askingPassphrase,
    ) { backup, isWorking, isAsking ->
        AutoBackupUiState(isLoaded = true, backup = backup, isWorking = isWorking, isAskingPassphrase = isAsking)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = AutoBackupUiState(),
    )

    private val _events = Channel<AutoBackupEvent>(Channel.BUFFERED)
    val events: Flow<AutoBackupEvent> = _events.receiveAsFlow()

    fun onTurnOnRequested(encrypted: Boolean) {
        if (working.value) return
        if (encrypted) askingPassphrase.value = true else launchPicker(FolderRequest.TURN_ON)
    }

    fun onPassphraseConfirmed(value: String) {
        clearPassphrase()
        passphrase = value.toCharArray()
        askingPassphrase.value = false
        launchPicker(FolderRequest.TURN_ON_ENCRYPTED)
    }

    fun onPassphraseDismissed() {
        askingPassphrase.value = false
        clearPassphrase()
    }

    fun onChangeFolderRequested() = launchPicker(FolderRequest.CHANGE)

    fun onPickerCancelled() = clearPassphrase()

    fun onFolderPicked(uri: String, request: FolderRequest) {
        val secret = passphrase
        passphrase = null
        if (request == FolderRequest.TURN_ON_ENCRYPTED && secret == null) {
            viewModelScope.launch { _events.send(AutoBackupEvent.PassphraseLost) }
            return
        }
        work {
            val setup = suspendRunCatching {
                when (request) {
                    FolderRequest.CHANGE -> configure.changeFolder(uri)
                    else -> configure.turnOn(uri, secret)
                }
            }
            secret?.fill(WIPED)
            if (setup.isSuccess) run() else _events.send(AutoBackupEvent.SetupFailed)
        }
    }

    fun onCopyNow() = work { run() }

    fun onTurnOff() = work { configure.turnOff() }

    private suspend fun run() {
        _events.send(AutoBackupEvent.Ran(runAutoBackup(BuildConfig.VERSION_NAME)))
    }

    private fun launchPicker(request: FolderRequest) {
        viewModelScope.launch { _events.send(AutoBackupEvent.LaunchFolderPicker(request)) }
    }

    /** One thing at a time, and to its end even if the screen is left. */
    private fun work(block: suspend () -> Unit) {
        if (!working.compareAndSet(expect = false, update = true)) return
        applicationScope.launch {
            try {
                block()
            } finally {
                working.value = false
            }
        }
    }

    override fun onCleared() = clearPassphrase()

    private fun clearPassphrase() {
        passphrase?.fill(WIPED)
        passphrase = null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val WIPED = '\u0000'
    }
}
