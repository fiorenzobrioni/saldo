package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.ui.graphics.vector.ImageVector
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.money.MoneyFormatter
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

/**
 * A ring card in the reader's language: every line it could print, in every form it could take,
 * for [RingFit] to choose from. Lists run from the fullest to the shortest.
 */
internal data class RingCard(
    val art: RingArt,
    /** Beside a tall card's ring: whose figure this is. */
    val name: String,
    /** The same among the last words, where it has no room of its own. */
    val shortName: String = name,
    val figure: String,
    val figureOver: Boolean = false,
    /** The figure is a number alone: a row prints it as a hero, where words stay a step quieter. */
    val figureIsNumber: Boolean = false,
    /** Under a one-cell ring. */
    val cellFigure: String? = null,
    val rowLines: List<String>,
    /** A row's far edge. */
    val far: List<String> = emptyList(),
    /** What stands at the far edge is the card's sentence, in the strong ink. */
    val farIsSentence: Boolean = false,
    val notes: List<String> = emptyList(),
    /** The figure and its line on a row too narrow for the two as they are. */
    val narrow: Pair<String, String>? = null,
    /**
     * The last words, their parts to be set on one line or broken between them: as they are said
     * inside a line, since only whoever places them knows which one begins it ([CardWords.starting]).
     */
    val last: List<String> = emptyList(),
    /** The last fact alone, for a third line beside the ring of a tall card with the days. */
    val lastFact: String? = null,
    /** What each day of the month cost, and how many days it has; null for a card without them. */
    val days: MonthDays? = null,
    val others: List<BudgetSlot> = emptyList(),
    /** What a screen reader says for the card. */
    val description: String,
)

internal data class MonthDays(val spends: List<Float>, val length: Int)

/** Another budget at the foot of a card. */
internal data class BudgetSlot(
    val budget: CardBudget,
    val icon: ImageVector,
    val figure: String,
    val label: String,
    val over: Boolean,
    val ink: FillInk,
    val mark: Float?,
    val description: String,
)

/** «In words» in the reader's language. */
internal data class WordsCard(
    val eyebrows: List<String>,
    val figure: String,
    val figureOver: Boolean = false,
    val sentences: List<String> = emptyList(),
    val charges: List<ChargeLine> = emptyList(),
    /** The first charge in a few words, for a card with no room for the table. */
    val fact: String? = null,
    val description: String,
)

internal data class ChargeLine(val day: String, val name: String, val amount: String)

/**
 * The words of the cards (ADR 61). Kept apart from the views so a renderer only places what this
 * says. With [hidden] (the app lock, or the reader's own switch) no line carries an amount: a card
 * says the same things by a share, a word, a day.
 */
@Suppress("TooManyFunctions") // One vocabulary, a function per phrase.
internal class CardWords(
    private val context: Context,
    private val data: WidgetData,
    private val config: WidgetConfig,
) {
    private val locale: Locale = context.resources.configuration.locales[0]
    private val hidden = config.hideAmounts || !data.amountsAllowed

    private fun string(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun money(
        amount: BigDecimal,
        currency: Currency = data.currency,
        estimated: Boolean = false,
        rounding: RoundingMode = RoundingMode.HALF_UP,
    ): String {
        val figure = MoneyFormatter.formatWhole(amount, currency, locale, rounding)
        // Never the mark at the end of a line and its amount on the next.
        return if (estimated) "≈\u00A0$figure" else figure
    }

    private fun money(amount: CardAmount): String = money(amount.amount, estimated = amount.estimated)

    /**
     * [text] as it begins a line of a card: with a capital, whatever stands above it. A name the
     * reader typed is never passed through here.
     */
    fun starting(text: String): String = text.replaceFirstChar { it.titlecase(locale) }

    private fun String.capital(): String = starting(this)

    private fun describe(vararg parts: String?): String =
        parts.filterNotNull().filter { it.isNotEmpty() }.joinToString(", ")

    // ---- Days ----

    private fun shortDay(date: LocalDate): String = pattern(date, "dMMM")

    private fun pattern(date: LocalDate, skeleton: String): String =
        date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))

    private fun daysTo(date: LocalDate): Long = ChronoUnit.DAYS.between(data.today, date)

    /** «oggi», «domani», a weekday within the week, else the day and the month. */
    private fun day(date: LocalDate): String = when (val days = daysTo(date)) {
        in Long.MIN_VALUE..0L -> string(R.string.widget_month_today)
        1L -> string(R.string.widget_month_tomorrow)
        in 2L until Week -> date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        else -> shortDay(date)
    }

    /** The same in a table's narrow column: «dom 27» within the week. */
    private fun tableDay(date: LocalDate): String =
        if (daysTo(date) in 2L until Week) pattern(date, "EEEd") else day(date)

    /** «fino a domenica», «fino al 30 set», «ultimo giorno». */
    private fun until(budget: CardBudget): String {
        val last = budget.period.lastDay
        return when (daysTo(last)) {
            in Long.MIN_VALUE..0L -> string(R.string.widget_until_today)
            in 1L until Week -> string(R.string.widget_until_day, day(last))
            else -> string(R.string.widget_until_date, shortDay(last))
        }
    }

    /** «riparte lunedì», «riparte il 1 ott». */
    private fun again(budget: CardBudget): String {
        val next = budget.period.endExclusive
        return when (daysTo(next)) {
            1L -> string(R.string.widget_again_tomorrow)
            in 2L until Week -> string(R.string.widget_again_day, day(next))
            else -> string(R.string.widget_again_date, shortDay(next))
        }
    }

    private val monthName: String get() = data.today.month.getDisplayName(TextStyle.FULL, locale)

    /** The month under the day in the ring, as a calendar's leaf has it: «dic», with no full stop. */
    private val shortMonth: String
        get() = data.today.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale).trimEnd('.')

    /** Italian says «a settembre» but «ad aprile»: the one preposition a month's first letter changes. */
    private fun inMonth(@StringRes plain: Int, @StringRes beforeA: Int): String =
        string(if (monthName.startsWith("a", ignoreCase = true)) beforeA else plain, monthName)

    private val spentInMonth: String get() = inMonth(R.string.widget_spent_in, R.string.widget_spent_in_a)

    // ---- «At a glance» ----

    /** «112 € meno del solito»; without an amount, or with no difference worth one, the word alone. */
    private fun usualNote(): String? = when (data.month.pace) {
        null -> null
        Pace.USUAL -> string(R.string.widget_as_usual)
        Pace.BELOW -> string(R.string.widget_less_than_usual, difference())
        Pace.ABOVE -> string(R.string.widget_more_than_usual, difference())
    }

    private fun difference(): String = money(
        data.month.lessThanUsual.abs(),
        estimated = data.month.spent.estimated || data.month.usual?.includesConverted == true,
    )

    fun glance(): RingCard = if (hidden) hiddenGlance() else openGlance()

    private fun openGlance(): RingCard {
        val balance = string(R.string.widget_balance, money(data.balance)).takeIf { config.showBalance }
        val spent = money(data.month.spent)
        val note = usualNote().takeIf { config.showSentence }
        val name = spentInMonth.capital()
        return RingCard(
            art = glanceRing(),
            name = name,
            figure = spent,
            figureIsNumber = true,
            cellFigure = spent,
            rowLines = listOf(name, inMonth(R.string.widget_in_month, R.string.widget_in_month_a).capital()),
            far = listOfNotNull((note ?: balance)?.capital()),
            farIsSentence = note != null,
            notes = listOfNotNull(note?.capital()),
            last = listOfNotNull(balance),
            lastFact = balance?.capital().takeIf { note != null },
            days = monthDays(),
            description = describe(name, spent, note, balance),
        )
    }

    /**
     * With the amounts hidden the card still says how the month goes; before there is a month to
     * compare with, only which day of it this is.
     */
    private fun hiddenGlance(): RingCard {
        val figure = when (data.month.pace) {
            null -> monthName.capital()
            Pace.BELOW -> string(R.string.widget_below_usual)
            Pace.USUAL -> string(R.string.widget_like_usual)
            Pace.ABOVE -> string(R.string.widget_above_usual)
        }
        val day = data.today.dayOfMonth
        val length = data.today.lengthOfMonth()
        val compared = data.month.usual != null
        val fact = if (compared) {
            string(R.string.widget_share_of_usual, usualPercent)
        } else {
            string(R.string.widget_day_of_month, day, length)
        }
        return RingCard(
            art = glanceRing(),
            name = monthName.capital(),
            figure = figure,
            rowLines = listOf(
                fact.capital(),
                if (compared) string(R.string.widget_percent, usualPercent) else "$day/$length",
            ),
            last = listOf(fact),
            days = monthDays(),
            description = describe(monthName.capital(), figure, fact),
        )
    }

    private val usualPercent: Int get() = (data.month.share * 100).toInt()

    /**
     * The spend against a usual month; before there is one, the days gone by, with today's date in
     * the middle: a day alone reads as a quantity.
     */
    private fun glanceRing(): RingArt {
        val month = data.month
        val today = data.today
        if (month.usual == null) {
            return RingArt(
                share = today.dayOfMonth / today.lengthOfMonth().toFloat(),
                mark = null,
                ink = FillInk.ACCENT,
                centre = RingArt.Centre.Date(today.dayOfMonth.toString(), shortMonth),
            )
        }
        return RingArt(
            share = month.share,
            mark = month.usualShare,
            ink = if (month.pace == Pace.ABOVE) FillInk.ATTENTION else FillInk.ACCENT,
            centre = RingArt.Centre.Words(string(R.string.widget_percent, usualPercent)),
        )
    }

    private fun monthDays(): MonthDays? =
        if (config.showDays) MonthDays(data.month.days.map { it.toFloat() }, data.today.lengthOfMonth()) else null

    // ---- «Budget» ----

    private fun name(budget: CardBudget): String = budget.name ?: string(R.string.widget_budget_overall)

    /** The same where it shares its line: the overall one is «Totale» on a card already named «Budget». */
    private fun shortName(budget: CardBudget): String = budget.name ?: string(R.string.widget_budget_overall_short)

    private fun icon(budget: CardBudget): ImageVector =
        if (budget.isOverall) Icons.Outlined.AccountBalanceWallet else CategoryVisuals.icon(budget.icon)

    private fun ink(budget: CardBudget): FillInk = when {
        budget.over -> FillInk.OVER
        budget.ahead(data.today) -> FillInk.ATTENTION
        else -> FillInk.ACCENT
    }

    private fun mark(budget: CardBudget): Float? = budget.elapsed(data.today).takeUnless { budget.over }

    private fun amountLeft(budget: CardBudget): String = money(
        budget.difference,
        budget.currency,
        budget.estimated,
        // What is left is never rounded up, nor what is over down.
        if (budget.over) RoundingMode.UP else RoundingMode.DOWN,
    )

    /** «ancora 552 €», «oltre 12 €»; hidden, where the budget stands. */
    fun figureOf(budget: CardBudget): String = when {
        hidden && budget.over -> string(R.string.widget_hidden_over)
        hidden && budget.ahead(data.today) -> string(R.string.widget_hidden_ahead)
        hidden -> string(R.string.widget_hidden_within)
        budget.over -> string(R.string.widget_over, amountLeft(budget))
        else -> string(R.string.widget_left, amountLeft(budget))
    }

    /**
     * What a day may still cost: of the overall budget, the Dashboard's own figure, which counts the
     * charges already committed; null when there is nothing to share out, or the amounts are hidden.
     */
    private fun perDay(budget: CardBudget): String? {
        val safe = data.safe?.takeIf { budget.isOverall && budget.currency == data.currency }
        val amount = if (safe != null) {
            safe.perDay
        } else {
            budget.difference.divide(BigDecimal(budget.period.daysLeft(data.today)), 2, RoundingMode.FLOOR)
        }
        val nothing = amount == null || amount.signum() <= 0
        if (hidden || budget.over || nothing) return null
        return money(amount, budget.currency, budget.estimated || safe?.estimated == true, RoundingMode.DOWN)
    }

    /** The budget's sentence, fullest first; empty where there is nothing to add to the figure. */
    private fun notes(budget: CardBudget): List<String> {
        val day = perDay(budget)
        val committed = !hidden && budget.isOverall && data.safe?.remaining?.let { it.signum() <= 0 } == true
        return when {
            budget.over -> emptyList()
            committed -> listOf(string(R.string.widget_all_committed))
            budget.ahead(data.today) && hidden -> emptyList()
            budget.ahead(data.today) -> listOfNotNull(
                day?.let { string(R.string.widget_ahead_per_day, it) },
                string(R.string.widget_ahead),
            )
            day != null -> listOf(string(R.string.widget_per_day, day), string(R.string.widget_words_day_rate, day))
                // An estimate already says «about» with its mark.
                .drop(if (day.startsWith("≈")) 1 else 0)
            else -> emptyList()
        }
    }

    private fun lastDay(budget: CardBudget): String = if (budget.over) again(budget) else until(budget)

    /** The card for [budget], with the [others] it may keep at its foot. */
    fun budget(budget: CardBudget, others: List<CardBudget>): RingCard {
        val figure = figureOf(budget)
        val notes = if (config.showSentence) notes(budget) else emptyList()
        val whole = if (hidden) {
            string(R.string.widget_used, budget.percent)
        } else {
            string(R.string.widget_of, money(budget.limit, budget.currency))
        }
        val lines = notes.map { it.capital() }
        // The far edge is a row's short phrase: about how much a day, or ahead of the days.
        val far = if (budget.ahead(data.today)) lines.takeLast(1) else lines
        return RingCard(
            art = RingArt(
                share = if (budget.over) 1f else budget.fraction,
                mark = mark(budget),
                ink = ink(budget),
                centre = RingArt.Centre.Icon(icon(budget)),
            ),
            name = name(budget),
            shortName = shortName(budget),
            figure = figure.capital(),
            figureOver = budget.over,
            cellFigure = if (hidden) string(R.string.widget_percent, budget.percent) else figure.capital(),
            rowLines = listOf(
                "${shortName(budget)}$Separator${lastDay(budget)}",
                lastDay(budget).capital(),
                name(budget),
            ),
            far = far,
            notes = lines,
            narrow = if (hidden || budget.over) {
                null
            } else {
                amountLeft(budget) to string(R.string.widget_left_word).capital()
            },
            last = listOf(whole, lastDay(budget)),
            others = others.map(::slot),
            description = describe(name(budget), figure, whole, lastDay(budget), notes.firstOrNull()),
        )
    }

    /** Over is said in words in the name's place: the icon says which budget it is. */
    private fun slot(budget: CardBudget): BudgetSlot = BudgetSlot(
        budget = budget,
        icon = icon(budget),
        figure = if (hidden) string(R.string.widget_percent, budget.percent) else amountLeft(budget),
        label = if (budget.over) overWord else shortName(budget),
        over = budget.over,
        ink = ink(budget),
        mark = mark(budget),
        description = describe(name(budget), figureOf(budget), lastDay(budget)),
    )

    /** The word that takes the icon's place in a one-cell ring with no room for its figure. */
    val overWord: String get() = string(R.string.widget_over_word).capital()

    // ---- «In words» ----

    fun words(): WordsCard {
        val budget = data.overall?.takeIf { it.currency == data.currency }
        val safe = data.safe
        val lead = when {
            budget != null && hidden -> hiddenBudget(budget)
            budget != null && safe != null -> canSpend(budget, safe)
            !hidden -> spent()
            else -> hiddenCharges()
        }
        val charges = if (config.showCharges) data.charges else emptyList()
        // Hidden and with no budget the card's figure already is the next charge.
        val listed = if (budget == null && hidden) charges.drop(1) else charges
        val fact = listed.firstOrNull()?.let(::chargeFact)
        val sentences = if (config.showSentence || budget == null && hidden) lead.sentences else emptyList()
        return lead.copy(
            sentences = sentences,
            charges = listed.map { ChargeLine(tableDay(it.date).capital(), it.name, amountOf(it).orEmpty()) },
            fact = fact?.capital(),
            description = describe(lead.eyebrows.first(), lead.figure, sentences.firstOrNull(), fact),
        )
    }

    private fun card(eyebrows: List<String>, figure: String, sentences: List<String>, over: Boolean = false) =
        WordsCard(eyebrows, figure, over, sentences, description = "")

    /** What is still safe to spend: the Dashboard's figure, with the charges of the period counted. */
    private fun canSpend(budget: CardBudget, safe: SafeAmount): WordsCard {
        val left = budget.period.daysLeft(data.today)
        if (safe.remaining.signum() < 0) {
            val byCharges = !budget.over
            return card(
                eyebrows = listOf(string(R.string.widget_words_over)),
                figure = money(safe.remaining.abs(), estimated = safe.estimated, rounding = RoundingMode.UP),
                sentences = listOf(
                    (if (byCharges) string(R.string.widget_words_with_charges) else again(budget)).capital(),
                ),
                over = true,
            )
        }
        val day = safe.perDay?.let { money(it, estimated = safe.estimated, rounding = RoundingMode.DOWN) }
        return card(
            eyebrows = listOf(string(R.string.widget_words_can_spend), string(R.string.widget_words_can_spend_short)),
            figure = money(safe.remaining, estimated = safe.estimated, rounding = RoundingMode.DOWN),
            sentences = when {
                safe.remaining.signum() == 0 || day == null -> listOf(again(budget).capital())
                left == 1 -> listOf(
                    string(R.string.widget_words_last_day).capital(),
                    string(R.string.widget_until_today).capital(),
                )
                else -> listOf(
                    context.resources.getQuantityString(R.plurals.widget_words_day_rate_days, left, day, left),
                    string(R.string.widget_words_day_rate, day),
                )
            },
        )
    }

    private fun hiddenBudget(budget: CardBudget): WordsCard = if (budget.over) {
        card(
            eyebrows = listOf(name(budget)),
            figure = string(R.string.widget_words_exceeded),
            sentences = listOf(again(budget).capital()),
            over = true,
        )
    } else {
        val left = budget.period.daysLeft(data.today)
        val daysLeft = context.resources.getQuantityString(R.plurals.widget_words_days_left, left, left)
        card(
            eyebrows = listOf(string(R.string.widget_words_budget_used)),
            figure = string(R.string.widget_percent, budget.percent),
            sentences = listOf(daysLeft.capital()),
        )
    }

    /** No budget: what the month has cost, and how that compares with the usual one. */
    private fun spent(): WordsCard = card(
        eyebrows = listOf(spentInMonth.capital(), string(R.string.widget_words_spent_short)),
        figure = money(data.month.spent),
        sentences = listOfNotNull(usualNote()?.capital()),
    )

    /**
     * No budget and no amounts: the next charge is all there is to say. With the
     * charges switched off not even that, and "none" would be untrue: the card
     * says how the month goes, as «At a glance» does under the same lock.
     */
    private fun hiddenCharges(): WordsCard {
        if (!config.showCharges) return hiddenMonth()
        val next = data.charges.firstOrNull()
        return card(
            eyebrows = listOf(string(R.string.widget_words_next_charge)),
            figure = next?.let { day(it.date).capital() } ?: string(R.string.widget_words_none),
            sentences = listOfNotNull(next?.name),
        )
    }

    private fun hiddenMonth(): WordsCard {
        val day = string(R.string.widget_day_of_month, data.today.dayOfMonth, data.today.lengthOfMonth()).capital()
        val pace = when (data.month.pace) {
            null -> null
            Pace.BELOW -> string(R.string.widget_below_usual)
            Pace.USUAL -> string(R.string.widget_like_usual)
            Pace.ABOVE -> string(R.string.widget_above_usual)
        }
        return card(
            eyebrows = listOf(monthName.capital()),
            figure = pace ?: day,
            sentences = listOfNotNull(day.takeIf { pace != null }),
        )
    }

    private fun amountOf(charge: NextCharge): String? =
        charge.amount?.takeUnless { hidden }?.let { money(it, charge.currency) }

    /** «domani Palestra, 39 €». */
    private fun chargeFact(charge: NextCharge): String {
        val amount = amountOf(charge)
        return if (amount != null) {
            string(R.string.widget_words_charge_amount, day(charge.date), charge.name, amount)
        } else {
            string(R.string.widget_words_charge, day(charge.date), charge.name)
        }
    }

    companion object {
        const val Separator = " · "
        private const val Week = 7L
    }
}
