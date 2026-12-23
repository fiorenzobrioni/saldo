package com.callbackdev.saldo.core.common.money

/**
 * Reads an amount somebody wrote whole: a word of the quick text line, a figure
 * pasted from a bank's page. Unlike [MoneyInput.sanitize], which follows a
 * figure being typed key by key, here the separators have to be told apart:
 * the same point groups thousands in "1.234,56" and marks decimals in "12.50".
 *
 * Where the rules cannot settle honestly what a figure says the answer is null,
 * never a guess (ADR 42): "1.234" is one thousand in Italian and nothing sure
 * in English, where it has more decimals than the currency holds.
 */
object WrittenAmount {

    private const val GROUP_SIZE = 3

    /** Past this [MoneyInput] would cut the figure short. */
    private const val MAX_INTEGER_DIGITS = 12

    /** A figure grouped by spaces or apostrophes, or any run of digits, points and commas. */
    private val FIGURE = Regex("""\d{1,3}(?:[ \u00A0\u202F'’]\d{3})+(?:[.,]\d+)?(?!\d)|\d[\d.,]*""")
    private val LOOSE_GROUPING = Regex("""[ \u00A0\u202F'’]""")
    private val MINUS = setOf('-', '\u2212')

    /**
     * The one amount in [text] as canonical digits ("1234.56"), whatever
     * currency or words stand around it; null with no figure, with more than
     * one, or with one that can be read two ways. A minus is kept only when
     * [allowNegative]: an expense is copied from a statement with its sign and
     * typed in the editor without.
     */
    fun find(text: String, fractionDigits: Int, groupingSeparator: Char, allowNegative: Boolean): String? {
        val figure = FIGURE.findAll(text).singleOrNull() ?: return null
        val amount = read(figure.value.replace(LOOSE_GROUPING, ""), fractionDigits, groupingSeparator)
            ?.takeIf { it.substringBefore('.').length <= MAX_INTEGER_DIGITS }
            ?: return null
        val before = text.substring(0, figure.range.first).takeLastWhile { !it.isLetterOrDigit() }
        val isNegative = before.any { it in MINUS }
        return if (isNegative && allowNegative) "-$amount" else amount
    }

    /** [figure], digits with points and commas only, as canonical digits; null when ambiguous. */
    fun read(figure: String, fractionDigits: Int, groupingSeparator: Char): String? {
        // A trailing separator is someone mid-typing ("12,"): read the digits
        // typed so far instead of blanking the amount for a keystroke.
        val value = if (figure.last() == '.' || figure.last() == ',') figure.dropLast(1) else figure
        if (value.isEmpty() || value.first() == '.' || value.first() == ',') return null
        if (value.last() == '.' || value.last() == ',') return null
        val dots = value.count { it == '.' }
        val commas = value.count { it == ',' }
        return when {
            dots == 0 && commas == 0 -> value
            dots > 0 && commas > 0 -> mixedSeparators(value, fractionDigits)
            else -> singleSeparator(value, fractionDigits, groupingSeparator)
        }
    }

    /** Both separators present: the last one is the decimal, the other groups. */
    private fun mixedSeparators(figure: String, fractionDigits: Int): String? {
        val decimal = if (figure.lastIndexOf('.') > figure.lastIndexOf(',')) '.' else ','
        val grouping = if (decimal == '.') ',' else '.'
        if (figure.count { it == decimal } > 1) return null
        val (integer, written) = figure.split(decimal)
        if (!validGrouping(integer, grouping)) return null
        // "1,234.00" yen is 1234; decimals that say something the currency
        // cannot hold are not dropped in silence.
        val decimals = if (written.length > fractionDigits) written.trimEnd('0') else written
        if (decimals.length > fractionDigits) return null
        val digits = integer.replace(grouping.toString(), "")
        return if (decimals.isEmpty()) digits else "$digits.$decimals"
    }

    private fun singleSeparator(figure: String, fractionDigits: Int, groupingSeparator: Char): String? {
        val separator = if (figure.contains('.')) '.' else ','
        val occurrences = figure.count { it == separator }
        if (occurrences > 1) {
            return if (validGrouping(figure, separator)) figure.replace(separator.toString(), "") else null
        }
        val (integer, decimals) = figure.split(separator)
        val looksGrouped = decimals.length == GROUP_SIZE
        val fitsDecimals = fractionDigits > 0 && decimals.length <= fractionDigits
        return when {
            // "12,50" with two decimals, or "1.2" with one: a plain decimal,
            // whatever the locale calls that separator.
            fitsDecimals && !looksGrouped -> "$integer.$decimals"
            // Three digits after the separator can be thousands or (rarely)
            // too many decimals: the locale settles it. "1.234" is thousands
            // in Italian and ambiguous in English, where the point means
            // decimals the currency cannot hold. "0.500" and "1234.567" are
            // thousands in no locale.
            separator == groupingSeparator && validGrouping(figure, separator) -> integer + decimals
            looksGrouped && fitsDecimals -> "$integer.$decimals"
            else -> null
        }
    }

    private fun validGrouping(integerWithSeparators: String, separator: Char): Boolean {
        val groups = integerWithSeparators.split(separator)
        if (groups.any { it.isEmpty() }) return false
        if (groups[0].length > GROUP_SIZE) return false
        if (groups.size > 1 && groups[0].startsWith('0')) return false
        return groups.drop(1).all { it.length == GROUP_SIZE }
    }
}
