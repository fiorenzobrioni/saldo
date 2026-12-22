package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.budget.ConvertedSpend
import com.callbackdev.saldo.core.domain.model.DashboardWindows
import com.callbackdev.saldo.core.domain.model.primaryCurrency
import com.callbackdev.saldo.core.domain.rates.ConversionState
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.RecurringRuleRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import com.callbackdev.saldo.core.domain.usecase.ObserveBudgetProgressUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveConversionStateUseCase
import com.callbackdev.saldo.core.domain.usecase.ObserveSafeToSpendUseCase
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.LocalDate
import java.util.Currency
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads what the month widgets draw, once per refresh (ADR 54). The figures
 * are the dashboard's own, through the same use cases, so the card and the
 * app can never disagree: the overall budget's progress (the budget card), what
 * is still safely spendable (the safe-to-spend card), the statistics spend of
 * the month, and the next recurring charge (the hub's).
 *
 * One-shot reads (`first()`), never a held subscription: what keeps the card
 * current is [WidgetRefreshWatcher], which only listens while a month widget is
 * placed and asks for a fresh pass when the data moves.
 */
@Singleton
class MonthWidgetDataLoader @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val recurringRuleRepository: RecurringRuleRepository,
    private val userPreferences: UserPreferencesRepository,
    private val appLockRepository: AppLockRepository,
    private val observeConversionState: ObserveConversionStateUseCase,
    private val observeBudgetProgress: ObserveBudgetProgressUseCase,
    private val observeSafeToSpend: ObserveSafeToSpendUseCase,
    private val clock: Clock,
) {

    suspend fun load(): MonthWidgetData {
        val today = LocalDate.now(clock)
        val accounts = accountRepository.observeAccountsWithBalance().first()
        val currency = primaryCurrency(accounts, userPreferences.primaryCurrencyOverride.first())
        val conversion = observeConversionState().first()
        // With conversion on, a budget in another currency is listed too: its
        // figures are not in the card's, which then reads as with no budget.
        val progress = observeBudgetProgress(currency, conversion).first()
            .firstOrNull { it.budget.isOverall && it.budget.currency == currency }
        val safe = progress?.let { observeSafeToSpend(currency, conversion).first() }
        val budget = if (progress != null && safe != null) {
            MonthBudget(
                period = progress.period,
                limit = progress.limit,
                spent = progress.spent,
                fraction = progress.fraction,
                level = progress.level,
                safeToSpend = safe.remaining,
                perDay = safe.perDay,
            )
        } else {
            null
        }
        val spend = progress?.let { ConvertedSpend(it.spent, it.includesConvertedSpend) }
            ?: monthSpend(today, currency, conversion)
        return MonthWidgetData(
            today = today,
            currency = currency,
            hasAccounts = accounts.any { !it.account.isArchived },
            budget = budget,
            spent = spend.amount,
            next = nextCharge(recurringRuleRepository.observeRules().first(), today),
            amountsAllowed = !appLockRepository.lockEnabled.first(),
            includesEstimates = spend.includesConverted || safe?.includesEstimates == true,
        )
    }

    /**
     * The calendar month's statistics spend when there is no budget to carry it:
     * the fold the budget card uses, exact in [currency] and converted at each
     * day's rate for the rest when conversion is on (ADR 40).
     */
    private suspend fun monthSpend(today: LocalDate, currency: Currency, conversion: ConversionState): ConvertedSpend {
        val windows = DashboardWindows.around(today)
        return BudgetProgressCalculator.spendIn(
            target = currency,
            days = transactionRepository.observeSpendByCurrencyDay(windows.monthStart, windows.todayEnd).first(),
            rates = if (conversion.active) conversion.rates else RateTable.EMPTY,
        )
    }
}
