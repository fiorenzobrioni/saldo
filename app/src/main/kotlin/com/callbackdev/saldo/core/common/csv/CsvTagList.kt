package com.callbackdev.saldo.core.common.csv

/**
 * The tags of a movement in the one CSV cell they share, separated by commas.
 * A name holding a separator is quoted, or it would come back as two tags.
 */
object CsvTagList {

    private const val QUOTE = '"'
    private const val SEPARATORS = ",;"

    fun join(names: List<String>): String = names.joinToString(", ") { name ->
        if (name.any { it in SEPARATORS } || name.startsWith(QUOTE)) {
            QUOTE + name.replace("$QUOTE", "$QUOTE$QUOTE") + QUOTE
        } else {
            name
        }
    }

    /** The names in [cell], by comma or semicolon; a quote never closed is part of a name. */
    fun split(cell: String): List<String> =
        (splitQuoted(cell) ?: cell.split(',', ';')).map { it.trim() }.filter { it.isNotEmpty() }

    private fun splitQuoted(cell: String): List<String>? {
        val names = mutableListOf<String>()
        val name = StringBuilder()
        var isQuoted = false
        var index = 0
        while (index < cell.length) {
            val char = cell[index]
            when {
                isQuoted && char == QUOTE && cell.getOrNull(index + 1) == QUOTE -> {
                    name.append(QUOTE)
                    index++
                }
                isQuoted && char == QUOTE -> isQuoted = false
                isQuoted -> name.append(char)
                char == QUOTE && name.isBlank() -> isQuoted = true
                char in SEPARATORS -> {
                    names += name.toString()
                    name.setLength(0)
                }
                else -> name.append(char)
            }
            index++
        }
        names += name.toString()
        return names.takeUnless { isQuoted }
    }
}
