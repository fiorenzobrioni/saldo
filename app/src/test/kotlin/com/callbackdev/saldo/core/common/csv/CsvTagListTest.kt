package com.callbackdev.saldo.core.common.csv

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CsvTagListTest {

    @Test
    fun `every name comes back as it went`() {
        val names = listOf("casa, mare", "viaggi", "a;b", "\"quoted\"", "say \"hi\"", "27\", LG")
        assertEquals(names, CsvTagList.split(CsvTagList.join(names)))
        assertEquals("casa, mare".let { "\"$it\", viaggi" }, CsvTagList.join(listOf("casa, mare", "viaggi")))
    }

    @Test
    fun `plain lists of other apps split on commas and semicolons`() {
        assertEquals(listOf("casa", "mare", "lavoro"), CsvTagList.split("casa, mare;lavoro ,"))
        assertEquals(emptyList<String>(), CsvTagList.split("  "))
        // A quote that never closes is part of a name, not the end of the list.
        assertEquals(listOf("\"casa", "mare"), CsvTagList.split("\"casa, mare"))
    }
}
