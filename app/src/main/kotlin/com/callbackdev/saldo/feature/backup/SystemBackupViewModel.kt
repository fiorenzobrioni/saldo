package com.callbackdev.saldo.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.BuildConfig
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.coroutines.suspendRunCatching
import com.callbackdev.saldo.core.common.di.DefaultDispatcher
import com.callbackdev.saldo.core.domain.backup.SystemBackupCopy
import com.callbackdev.saldo.core.domain.backup.SystemBackupHandover
import com.callbackdev.saldo.core.domain.usecase.ImportBackupUseCase
import com.callbackdev.saldo.core.domain.usecase.SystemBackupUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

data class SystemBackupUiState(
    val isLoaded: Boolean = false,
    val isOn: Boolean = false,
    /** Without a screen lock Android cannot encrypt, and gets nothing for the cloud. */
    val isEncryptionPossible: Boolean = true,
    val lastHandover: SystemBackupHandover? = null,
    /** The day of a copy another phone left here, waiting for an answer; null when there is none. */
    val waitingCopyOf: Instant? = null,
)

/**
 * Saldo inside Android's own backup, on the Backup screen (Fase 66). Everything
 * but the choice is read from files another process may have touched, so it is
 * read again each time the screen comes to the front ([refresh]).
 */
@HiltViewModel
class SystemBackupViewModel @Inject constructor(
    store: AutoBackupStore,
    private val copy: SystemBackupCopy,
    private val systemBackup: SystemBackupUseCase,
    private val importBackup: ImportBackupUseCase,
    @param:DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val phone = MutableStateFlow<SystemBackupUiState?>(null)

    val uiState: StateFlow<SystemBackupUiState> = combine(store.isInSystemBackup, phone) { isOn, phone ->
        phone?.copy(isLoaded = true, isOn = isOn) ?: SystemBackupUiState()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SystemBackupUiState(),
    )

    private val _writeFailed = Channel<Unit>(Channel.BUFFERED)

    /** The first copy could not be written: the choice stands, the next day tries again. */
    val writeFailed: Flow<Unit> = _writeFailed.receiveAsFlow()

    fun refresh() {
        viewModelScope.launch { load() }
    }

    fun onIncludedChange(isIncluded: Boolean) {
        viewModelScope.launch {
            if (!isIncluded) {
                systemBackup.turnOff()
            } else if (!systemBackup.turnOn(BuildConfig.VERSION_NAME)) {
                _writeFailed.send(Unit)
            }
            load()
        }
    }

    /** The waiting copy, for the restore steps the screen already has. */
    suspend fun readWaitingCopy(): String = systemBackup.waitingCopy() ?: throw IOException("No copy is waiting")

    /** The waiting copy is this app now: it goes on being kept, as on the phone it came from. */
    suspend fun onWaitingCopyRestored() {
        systemBackup.turnOn(BuildConfig.VERSION_NAME)
        load()
    }

    fun onWaitingCopyDiscarded() {
        viewModelScope.launch {
            systemBackup.turnOff()
            load()
        }
    }

    private suspend fun load() {
        phone.value = SystemBackupUiState(
            isEncryptionPossible = copy.isEncryptionPossible(),
            lastHandover = copy.lastHandover(),
            waitingCopyOf = suspendRunCatching { systemBackup.waitingCopy()?.let { dayOf(it) } }.getOrNull(),
        )
    }

    /** One that does not read as a backup is no copy to offer. */
    private suspend fun dayOf(content: String): Instant? = withContext(defaultDispatcher) {
        (importBackup.inspect(content) as? ImportBackupUseCase.Inspection.Valid)?.summary?.exportedAt
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
