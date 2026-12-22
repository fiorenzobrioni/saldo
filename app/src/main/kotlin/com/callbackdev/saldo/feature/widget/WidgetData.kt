package com.callbackdev.saldo.feature.widget

import com.callbackdev.saldo.core.domain.budget.UsualSpend
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import com.callbackdev.saldo.core.domain.model.BudgetProgress
import com.callbackdev.saldo.core.domain.model.RecurringRule
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.recurrence.RecurrenceCalculator
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

/**
 * What the cards draw, read in one pass by [WidgetDataLoader] (ADR 61). A widget is drawn in the
 * launcher's process and cannot observe a flow, so it draws a snapshot and is redrawn when
 * something it shows changes ([WidgetRefreshWatcher]).
 *
 * Pure on purpose: which budget a card is about, how the month compares with the usual one and
 * which charges are ahead are decided here and pinned by JVM tests; [CardWords] only words them.
 */
data class WidgetData(
    val today: LocalDate,
    val currency: Currency,
    /** False before onboarding: with no account at all a card can only open the app. */
    val hasAccounts: Boolean,
    /** False while the app lock is on (ADR 54): a home screen is not behind the PIN. */
    val amountsAllowed: Boolean,
    val month: MonthSpend,
    /** The Dashboard's total balance. */
    val balance: CardAmount,
    /** The overall budget first, then the category ones, the closest to its limit first. */
    val budgets: List<CardBudget> = emptyList(),
    /** What is still safely spendable of the overall budget; null without one in [currency]. */
    val safe: SafeAmount? = null,
    /** The recurring charges ahead, the nearest first, one for each rule. */
    val charges: List<NextCharge> = emptyList(),
) {
    val overall: CardBudget? get() = budgets.firstOrNull { it.isOverall }

    /**
     * The budget [choice] names, or null: none set, or the one chosen is gone. Asked for the overall
     * one where there are only category budgets, the closest of those answers, so a card just placed
     * has something to say.
     */
    fun budget(choice: BudgetChoice): CardBudget? = when (choice) {
        BudgetChoice.Overall -> overall ?: closest
        BudgetChoice.Closest -> closest ?: overall
        is BudgetChoice.Of -> budgets.firstOrNull { it.id == choice.budgetId }
    }

    private val closest: CardBudget? get() = budgets.firstOrNull { !it.isOverall }
}

/** An amount and whether it includes some converted from other currencies, which wears a `≈` (ADR 40). */
data class CardAmount(val amount: BigDecimal, val estimated: Boolean = false)

/** The calendar month so far, in statistics spend. */
data class MonthSpend(
    val spent: CardAmount,
    /** What each day of the month cost, from the 1st through today. */
    val days: List<BigDecimal> = emptyList(),
    /** Null until there is a month to compare with. */
    val usual: UsualSpend? = null,
) {
    /** This month's spend against the usual by the same day. */
    val pace: Pace? get() = usual?.let { paceOf(spent.amount, it) }

    /** How much less (positive) or more (negative) than usual. */
    val lessThanUsual: BigDecimal get() = (usual?.byToday ?: spent.amount).subtract(spent.amount)

    /** The spend as a share of a whole usual month. */
    val share: Float get() = usual?.let { spent.amount.toFloat() / it.month.toFloat() } ?: 0f

    /** Where a usual month would be by today. */
    val usualShare: Float get() = usual?.let { it.byToday.toFloat() / it.month.toFloat() } ?: 0f
}

/** How the month is going against the usual one. */
enum class Pace { BELOW, USUAL, ABOVE }

/**
 * A difference under a twentieth of a usual month is no difference: a coffee either way must not
 * turn the card's sentence, or its colour, around.
 */
private fun paceOf(spent: BigDecimal, usual: UsualSpend): Pace {
    val tolerance = usual.month.multiply(PaceTolerance)
    val difference = spent.subtract(usual.byToday)
    return when {
        difference > tolerance -> Pace.ABOVE
        difference < tolerance.negate() -> Pace.BELOW
        else -> Pace.USUAL
    }
}

private val PaceTolerance = BigDecimal("0.05")

/** What is still safely spendable (the Dashboard's figure), and over each day left. */
data class SafeAmount(val remaining: BigDecimal, val perDay: BigDecimal?, val estimated: Boolean = false)

/** A budget as a card reads it. */
data class CardBudget(
    val id: Long,
    /** The category's name; null for the overall budget, which the card names in the reader's language. */
    val name: String?,
    val icon: String?,
    val categoryId: Long?,
    val currency: Currency,
    val period: BudgetPeriod,
    /** The cap of the period, with what the previous ones carried into it. */
    val limit: BigDecimal,
    val spent: BigDecimal,
    val fraction: Float,
    val level: BudgetLevel,
    val estimated: Boolean = false,
) {
    val isOverall: Boolean get() = categoryId == null
    val over: Boolean get() = spent > limit

    /** What is left, or by how much it is over: a magnitude either way. */
    val difference: BigDecimal get() = limit.subtract(spent).abs()

    fun elapsed(today: LocalDate): Float = period.daysElapsed(today).toFloat() / period.lengthInDays

    /** More of the budget gone than of its days, while it still holds. */
    fun ahead(today: LocalDate): Boolean = !over && fraction > elapsed(today)

    /** Whole percent spent, floored, so 79.9% never reads as 80. */
    val percent: Int get() = (fraction * 100).toInt().coerceAtLeast(0)

    companion object {
        fun of(progress: BudgetProgress) = CardBudget(
            id = progress.budget.id,
            name = progress.category?.name,
            icon = progress.category?.icon,
            categoryId = progress.budget.categoryId,
            currency = progress.budget.currency,
            period = progress.period,
            limit = progress.limit,
            spent = progress.spent,
            fraction = progress.fraction,
            level = progress.level,
            estimated = progress.includesConvertedSpend,
        )
    }
}

/** A recurring expense ahead: what, when, and how much when the amount is fixed. */
data class NextCharge(
    val name: String,
    val date: LocalDate,
    val amount: BigDecimal?,
    val currency: Currency,
)

/**
 * The next charge of every rule on or after [today], the nearest first. A rule's next charge
 * follows the hub's floor: an occurrence already recorded is behind it, so a charge that fired
 * today moves on to its next date the moment it is recorded, and one due today and not yet
 * recorded reads as today's. Paused rules charge nothing; incomes and transfers are not charges.
 * Past the first, only what falls within [ChargeHorizonDays]: a yearly fee ten months away is not
 * what a glance at the home screen is about.
 */
fun nextCharges(rules: List<RecurringRule>, today: LocalDate): List<NextCharge> = rules
    .asSequence()
    .filter { it.type == TransactionType.EXPENSE && !it.isPaused }
    .mapNotNull { rule ->
        RecurrenceCalculator.nextCharge(rule, today)?.let { date ->
            NextCharge(
                name = rule.name,
                date = date,
                amount = rule.amount.takeUnless { rule.isVariableAmount },
                currency = rule.currency,
            )
        }
    }
    // On the same day the larger charge, then the name, so two of one day keep their order.
    .sortedWith(
        compareBy<NextCharge> { it.date }
            .thenByDescending { it.amount ?: BigDecimal.ZERO }
            .thenBy { it.name },
    )
    .filterIndexed { index, charge -> index == 0 || charge.date <= today.plusDays(ChargeHorizonDays) }
    .take(WordsFit.RowsMax)
    .toList()

private const val ChargeHorizonDays = 31L
