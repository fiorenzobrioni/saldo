package com.callbackdev.saldo.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.callbackdev.saldo.core.common.autobackup.AutoBackupStore
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

/**
 * Whether the Dashboard offers the automatic copy (Fase 63): once, to who has
 * used the app for [USE_DAYS] days and has no copy of any kind. By then there is
 * something to lose, and the backup is a thing nobody looks for before losing it.
 */
@HiltViewModel
class BackupOfferViewModel @Inject constructor(
    private val store: AutoBackupStore,
    userPreferences: UserPreferencesRepository,
    accountRepository: AccountRepository,
    private val clock: Clock,
) : ViewModel() {

    val isOffered: StateFlow<Boolean> = combine(
        store.state,
        combine(store.isOfferDismissed, store.isInSystemBackup) { dismissed, included -> dismissed || included },
        userPreferences.lastBackupAtEpochMilli,
        accountRepository.observeAccounts(),
    ) { backup, isAnswered, lastBackup, accounts ->
        val since = accounts.minOfOrNull { it.createdAt }
        !backup.isOn && !isAnswered && lastBackup == null &&
            since != null && Duration.between(since, clock.instant()) >= Duration.ofDays(USE_DAYS)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = false,
    )

    fun dismiss() {
        viewModelScope.launch { store.dismissOffer() }
    }

    private companion object {
        const val USE_DAYS = 7L
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
