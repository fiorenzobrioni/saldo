package com.callbackdev.saldo.feature.budgets

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.date.withLocaleDateCasing
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.feature.transactions.periodLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The days a budget covers: "July 2026" for a calendar month, "27 Jul – 26 Aug" for any other period. */
@Composable
internal fun budgetPeriodLabel(period: BudgetPeriod, today: LocalDate): String {
    if (!period.isCalendarMonth) return periodLabel(period.start, period.lastDay, today).orEmpty()
    val locale = LocalConfiguration.current.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "yMMMM")
    return period.start.format(DateTimeFormatter.ofPattern(pattern, locale)).withLocaleDateCasing(locale)
}

/** What the previous periods changed in this one's cap, in words; null when they changed nothing. */
@Composable
internal fun carriedOverLabel(progress: BudgetProgress): String? {
    val amount = MoneyFormatter.format(progress.carriedOver.abs(), progress.budget.currency)
    return when (progress.carriedOver.signum()) {
        1 -> stringResource(R.string.budgets_carried_more, amount)
        -1 -> stringResource(R.string.budgets_carried_less, amount)
        else -> null
    }
}
