package com.callbackdev.saldo.feature.transactions.importer

import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.quickentry.CategorySuggester

/** A past movement the user filed: what it said and where it went. */
data class FiledMovement(
    val type: TransactionType,
    val description: String,
    val categoryId: Long,
)

/**
 * Proposes the category of the rows that have none, a bank's whole statement, from how the user
 * filed the same words before (ADR 67). The rule is that of the quick text entry (ADR 42): no
 * dictionary, and silence whenever the signal is weak or contested, because a wrong category is
 * found out a month later in a wrong statistic.
 *
 * Words that say nothing about the expense ("pagamento", "carta") are told by their being
 * everywhere: they are left out when more than a quarter of the different descriptions hold
 * them, in the file or in the ledger.
 */
internal class StatementCategorizer(history: List<FiledMovement>, descriptions: List<String>) {

    private val candidates: Set<String> =
        descriptions.flatMapTo(mutableSetOf()) { StatementWords.meaningful(it) } -
            boilerplateOf(descriptions) - boilerplateOf(history.map { it.description })

    /** Per movement type, the categories each word of the file was filed under. */
    private val usage: Map<TransactionType, Map<String, List<Long>>> = history
        .groupBy { it.type }
        .mapValues { (_, filed) ->
            filed
                .flatMap { movement ->
                    StatementWords.meaningful(movement.description)
                        .filter { it in candidates }
                        .map { it to movement.categoryId }
                }
                .groupBy({ it.first }, { it.second })
        }

    /** The category of a movement of [type] described like this, or null when it is not clear. */
    fun categoryFor(type: TransactionType, description: String): Long? {
        val words = StatementWords.meaningful(description).filter { it in candidates }
        return CategorySuggester.fromStatement(words, usage[type].orEmpty())
    }

    private fun boilerplateOf(descriptions: List<String>): Set<String> {
        // Different descriptions, not rows: a shop visited every day is a habit, not a formula.
        val wordings = descriptions.map { StatementWords.meaningful(it) }.filterTo(mutableSetOf()) { it.isNotEmpty() }
        val limit = maxOf(MIN_SHARED, wordings.size / SHARED_DENOMINATOR)
        return wordings.flatten().groupingBy { it }.eachCount().filterValues { it > limit }.keys
    }

    private companion object {
        const val MIN_SHARED = 2
        const val SHARED_DENOMINATOR = 4
    }
}
