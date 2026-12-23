package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Which of the statements found by a run of [ProcessDueCreditCardStatementsUseCase]
 * deserve a notification. A statement charged by itself is news every time; one
 * waiting to be paid is found again by every daily run, and is announced
 * **once**, like a renewal. It stays on the Accounts screen until it is paid.
 *
 * Only the statements still waiting are remembered, so the memory empties by
 * itself as they are paid. It advances even when the notification is later
 * suppressed (permission revoked), as the other reminders do.
 */
class SelectStatementsToAnnounceUseCase @Inject constructor(
    private val userPreferences: UserPreferencesRepository,
) {
    suspend operator fun invoke(statements: List<DueStatement>): List<DueStatement> {
        val announced = userPreferences.notifiedStatements.first()
        val waiting = statements.filterNot { it.autoPosted }.mapTo(mutableSetOf()) { it.key }
        if (waiting != announced) userPreferences.setNotifiedStatements(waiting)
        return statements.filter { it.autoPosted || it.key !in announced }
    }

    private val DueStatement.key: String get() = "$accountId:${cycle.closing.toEpochDay()}"
}
