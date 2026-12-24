package com.callbackdev.saldo.core.domain.usecase

import com.callbackdev.saldo.core.domain.model.MonthlyBalance
import com.callbackdev.saldo.core.domain.rates.CurrencyConverter
import com.callbackdev.saldo.core.domain.rates.RateTable
import com.callbackdev.saldo.core.domain.repository.AccountRepository
import com.callbackdev.saldo.core.domain.repository.TransactionRepository
import java.math.BigDecimal
import java.time.YearMonth
import java.util.Currency
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * End-of-month total balance of the included accounts for a window of months:
 * `Σ initialBalance + cumulative net effect` of every movement up to each
 * month's end (ADR 3: balances are always computed, never stored). The last
 * point of the series equals the current total balance shown on the dashboard.
 *
 * The series starts with the first month that holds a movement: before it there is
 * only the opening balance, and a line at that height would be a past nobody recorded.
 *
 * Like the dashboard total, the series is a cash figure over today's account
 * set: archiving an account or excluding it from the total rewrites history
 * retroactively, which keeps the two figures consistent with each other.
 *
 * With conversion on (ADR 40) the walk also runs per foreign currency of the
 * included accounts, each month-end balance converting at the rate in force
 * on that month's last day (a stock is valued at the rate of the day it
 * refers to; the current month naturally resolves to the latest known rate).
 * A currency without rates contributes nothing, as before the feature.
 */
class ObserveBalanceHistoryUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
) {

    /** Balances at the end of each of [months] (ascending) since the first one recorded, in [currency]. */
    operator fun invoke(
        currency: Currency,
        months: List<YearMonth>,
        foreignCurrencies: List<Currency> = emptyList(),
        rates: RateTable = RateTable.EMPTY,
    ): Flow<List<MonthlyBalance>> {
        if (months.isEmpty()) return flowOf(emptyList())
        val primary = seriesIn(currency, months)
        val foreign = foreignCurrencies.distinct().filter { it != currency }
        if (foreign.isEmpty()) return primary.map { it.recorded() }
        val series = listOf(primary) + foreign.map { seriesIn(it, months) }
        return combine(series) { walked ->
            val counted = foreign.filter { CurrencyConverter.canConvert(it.currencyCode, currency.currencyCode, rates) }
            val start = walked
                .filterIndexed { index, _ -> index == 0 || foreign[index - 1] in counted }
                .mapNotNull { it.start }
                .minOrNull()
            val balances = months.mapIndexed { index, month ->
                var total = walked[0].balances[index].balance
                foreign.forEachIndexed { c, foreignCurrency ->
                    val balance = walked[c + 1].balances[index].balance
                    val estimate = CurrencyConverter.convertOn(
                        balance,
                        foreignCurrency,
                        currency,
                        month.atEndOfMonth(),
                        rates,
                    )
                    if (estimate != null) total = total.add(estimate.amount)
                }
                MonthlyBalance(month, total)
            }
            Walk(balances, start).recorded()
        }
    }

    /** The balances of every month asked for, and the first month with a movement (null without any). */
    private data class Walk(val balances: List<MonthlyBalance>, val start: YearMonth?) {
        fun recorded(): List<MonthlyBalance> =
            if (start == null) emptyList() else balances.dropWhile { it.month < start }
    }

    /** The plain single-currency walk the pre-conversion statistics ran. */
    private fun seriesIn(
        currency: Currency,
        months: List<YearMonth>,
    ): Flow<Walk> = combine(
        accountRepository.observeInitialBalanceTotal(currency),
        transactionRepository.observeMonthlyNetChanges(currency),
    ) { initialTotal, changes ->
        val netByMonth = changes.associate { it.month to it.net }
        val first = months.first()
        var running = changes
            .filter { it.month < first }
            .fold(initialTotal) { acc, change -> acc.add(change.net) }
        val balances = months.map { month ->
            running = running.add(netByMonth[month] ?: BigDecimal.ZERO)
            MonthlyBalance(month, running)
        }
        Walk(balances, changes.minOfOrNull { it.month })
    }
}
