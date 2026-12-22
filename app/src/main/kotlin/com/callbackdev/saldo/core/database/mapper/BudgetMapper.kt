package com.callbackdev.saldo.core.database.mapper

import com.callbackdev.saldo.core.database.entity.BudgetEntity
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.money.MoneyMapper
import java.time.LocalDate
import java.util.Currency

fun BudgetEntity.toDomain(): Budget {
    val currency = Currency.getInstance(currency)
    return Budget(
        id = id,
        categoryId = categoryId,
        amount = MoneyMapper.toAmount(amountMinor, currency),
        currency = currency,
        periodRule = BudgetPeriodRule(periodType, periodAnchor),
        carryOver = carryOverSinceEpochDay?.let { since ->
            BudgetCarryOver(
                since = LocalDate.ofEpochDay(since),
                opening = MoneyMapper.toAmount(carryOverOpeningMinor, currency),
            )
        },
        lastNotified80Period = lastNotified80EpochDay?.let(LocalDate::ofEpochDay),
        lastNotified100Period = lastNotified100EpochDay?.let(LocalDate::ofEpochDay),
    )
}

fun Budget.toEntity(): BudgetEntity = BudgetEntity(
    id = id,
    categoryId = categoryId,
    amountMinor = MoneyMapper.toMinorUnits(amount, currency),
    currency = currency.currencyCode,
    periodType = periodRule.type,
    periodAnchor = periodRule.anchor,
    carryOverSinceEpochDay = carryOver?.since?.toEpochDay(),
    carryOverOpeningMinor = carryOver?.let { MoneyMapper.toMinorUnits(it.opening, currency) } ?: 0L,
    lastNotified80EpochDay = lastNotified80Period?.toEpochDay(),
    lastNotified100EpochDay = lastNotified100Period?.toEpochDay(),
)
