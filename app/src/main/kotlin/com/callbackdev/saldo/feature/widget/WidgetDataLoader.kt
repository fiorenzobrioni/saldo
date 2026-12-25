package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.common.applock.AppLockRepository
import com.callbackdev.saldo.core.common.prefs.UserPreferencesRepository
import com.callbackdev.saldo.core.domain.budget.BudgetProgressCalculator
import com.callbackdev.saldo.core.domain.budget.UsualSpendCalculator
import com.callbackdev.saldo.core.domain.model.SpendDayTotal
import com.callbackdev.saldo.core.domain.model.primaryCurrency
import com.callbackdev.saldo.core.domain.rates.ConvertedAggregates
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
 * Reads what the cards draw, once per refresh whatever is placed (ADR 61). The figures are the
 * app's own, through the same use cases, so a card and the app can never disagree: the budgets'
 * progress, what is still safely spendable, the statistics spend, the total balance, the
 * recurring charges.
 *
 * One-shot reads (`first()`), never a held subscription: what keeps a card current is
 * [WidgetRefreshWatcher], which only listens while one is placed and asks for a fresh pass.
 */
@Singleton
class WidgetDataLoader @Inject constructor(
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

    suspend fun load(): WidgetData {
        val today = LocalDate.now(clock)
        val accounts = accountRepository.observeAccountsWithBalance().first()
        val currency = primaryCurrency(accounts, userPreferences.primaryCurrencyOverride.first())
        val conversion = observeConversionState().first()
        val rates = if (conversion.active) conversion.rates else RateTable.EMPTY
        val balance = ConvertedAggregates.convertTotalBalance(accounts, currency, rates)
        val days = transactionRepository
            .observeStatsSpendByCurrencyDay(UsualSpendCalculator.firstDay(today), today.plusDays(1))
            .first()
        val safe = observeSafeToSpend(currency, conversion).first()
        return WidgetData(
            today = today,
            currency = currency,
            hasAccounts = accounts.any { !it.account.isArchived },
            amountsAllowed = !appLockRepository.lockEnabled.first(),
            month = month(days, today, currency, rates),
            balance = CardAmount(balance.total, balance.rateDay != null),
            budgets = observeBudgetProgress(currency, conversion).first().map(CardBudget::of),
            safe = safe?.let { SafeAmount(it.remaining, it.perDay, it.includesEstimates) },
            charges = nextCharges(recurringRuleRepository.observeRulesInForce().first(), today),
        )
    }

    private fun month(days: List<SpendDayTotal>, today: LocalDate, currency: Currency, rates: RateTable): MonthSpend {
        val byDay = days.filter { it.day >= today.withDayOfMonth(1) && it.day <= today }.groupBy { it.day }
        val spent = BudgetProgressCalculator.spendIn(currency, byDay.values.flatten(), rates)
        return MonthSpend(
            spent = CardAmount(spent.amount, spent.includesConverted),
            days = (1..today.dayOfMonth).map { day ->
                BudgetProgressCalculator.spendIn(currency, byDay[today.withDayOfMonth(day)].orEmpty(), rates).amount
            },
            usual = UsualSpendCalculator.usual(currency, days, today, rates),
        )
    }
}
