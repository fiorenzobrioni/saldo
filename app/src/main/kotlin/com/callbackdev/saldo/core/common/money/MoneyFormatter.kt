package com.callbackdev.saldo.core.common.money

import com.callbackdev.saldo.core.domain.money.MoneyMapper
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

/**
 * Formats domain amounts ([BigDecimal]) into localized strings for the UI.
 *
 * This is the only place where money becomes a [String] (domain rule: `Long`
 * in the DB, `BigDecimal` in the domain, localized `String` only in the UI).
 * Formatting always goes through [NumberFormat], never manual concatenation.
 */
object MoneyFormatter {

    /** Localized currency string, e.g. `1.234,56 €` for EUR in an Italian locale. */
    fun format(
        amount: BigDecimal,
        currency: Currency,
        locale: Locale = Locale.getDefault(),
    ): String = currencyFormat(currency, locale).format(amount)

    /**
     * An estimated countervalue, e.g. `≈ 115,30 €` (ADR 40). The `≈` is the
     * app-wide estimate marker (the forecast pill uses the same language):
     * every converted amount goes through here so no estimate can print as an
     * exact figure.
     */
    fun formatApprox(
        amount: BigDecimal,
        currency: Currency,
        locale: Locale = Locale.getDefault(),
    ): String = "≈ ${format(amount, currency, locale)}"

    /**
     * [amount] in whole units, e.g. `1.448 €`: the figure of a home-screen card, read from across a
     * room, where the cents are noise the app has a page for (ADR 61). Under [WHOLE_FROM] the cents
     * stay, because there they are the figure: three euros and a half are not four. [rounding] says
     * which way: what is left to spend is never rounded up.
     */
    fun formatWhole(
        amount: BigDecimal,
        currency: Currency,
        locale: Locale = Locale.getDefault(),
        rounding: RoundingMode = RoundingMode.HALF_UP,
    ): String {
        val whole = amount.setScale(0, rounding)
        val keepsCents = amount.abs() < WHOLE_FROM && amount.stripTrailingZeros().scale() > 0
        return if (keepsCents) format(amount, currency, locale) else currencyFormat(currency, locale, 0).format(whole)
    }

    private val WHOLE_FROM = BigDecimal.TEN

    /**
     * Like [format] but with an explicit leading `+` for positive amounts, for
     * places where the direction of the movement matters (e.g. adjustments).
     */
    fun formatSigned(
        amount: BigDecimal,
        currency: Currency,
        locale: Locale = Locale.getDefault(),
    ): String {
        val formatted = format(amount, currency, locale)
        return if (amount.signum() > 0) "+$formatted" else formatted
    }

    /**
     * Per-thread cache of configured formatters, keyed by currency and locale.
     * [NumberFormat] construction goes through ICU and is not free; money is
     * formatted once per row on every recomposition of a list, so rebuilding it
     * each time shows up while scrolling. [NumberFormat] is also not
     * thread-safe, hence a [ThreadLocal] map rather than a shared instance: each
     * thread reuses its own formatter with no locking on the format path.
     */
    private val cache = ThreadLocal.withInitial { HashMap<String, NumberFormat>() }

    private fun currencyFormat(
        currency: Currency,
        locale: Locale,
        digits: Int = MoneyMapper.fractionDigits(currency),
    ): NumberFormat {
        val key = "${currency.currencyCode}|${locale.toLanguageTag()}|$digits"
        return cache.get()!!.getOrPut(key) {
            NumberFormat.getCurrencyInstance(locale).apply {
                this.currency = currency
                minimumFractionDigits = digits
                maximumFractionDigits = digits
            }
        }
    }
}
