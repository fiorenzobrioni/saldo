package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.quickentry.QuickEntryParser
import com.callbackdev.saldo.core.domain.search.SearchText

/**
 * What a description says once the codes are gone. A bank writes the day, the card and a number
 * of its own into every line ("POS 12/08 CARTA 1234 ESSELUNGA MILANO"): with them two visits to
 * the same shop look like two different things.
 */
internal object StatementWords {

    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    /** The words of [description] in order, normalized, without the ones holding a digit. */
    fun of(description: String?): List<String> = SearchText.normalize(description.orEmpty())
        .split(SEPARATORS)
        .filter { word -> word.isNotEmpty() && word.none { it.isDigit() } }

    /** The words of [description] long enough to mean something. */
    fun meaningful(description: String?): Set<String> =
        of(description).filterTo(mutableSetOf()) { it.length >= QuickEntryParser.MIN_WORD_LENGTH }
}
