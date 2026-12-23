package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.Account
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRunner
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/**
 * Archives an account or puts it back in use.
 *
 * An archived account stands still: the rules using it are out of force
 * ([RecurringRuleRepository.observeRulesInForce]), so nothing is written on it and
 * nothing about it is announced or forecast, while its history stays in the
 * statistics. Back in use, its rules start again from today: what they would
 * have charged meanwhile is given up, exactly as after a pause
 * ([com.callbackdev.saldo.core.domain.model.resumed]).
 */
class SetAccountArchivedUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val transactionRunner: TransactionRunner,
    private val clock: Clock,
) {
    suspend operator fun invoke(account: Account, archived: Boolean, today: LocalDate = LocalDate.now(clock)) {
        transactionRunner.inTransaction {
            accountRepository.upsert(account.copy(isArchived = archived))
            if (!archived) recurringRuleRepository.skipOccurrencesThrough(account.id, today.minusDays(1))
        }
    }
}
