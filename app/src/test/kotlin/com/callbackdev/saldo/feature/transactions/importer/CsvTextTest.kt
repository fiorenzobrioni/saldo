package com.callbackdev.saldo.feature.transactions.importer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.charset.Charset

/** What a file's bytes and quotes are taken for, before any row is a movement. */
class CsvTextTest {

    @Test
    fun `a quote inside an unquoted field is text and swallows no row`() {
        val rows = CsvReader.parse("2026-07-01;Monitor 27\" LG;-150\n2026-07-02;Pane;-3\n", ';')
        assertEquals(
            listOf(listOf("2026-07-01", "Monitor 27\" LG", "-150"), listOf("2026-07-02", "Pane", "-3")),
            rows,
        )
    }

    @Test
    fun `quoted fields keep separators, line breaks and doubled quotes`() {
        val rows = CsvReader.parse("a;\"x;\ny\";\"27\"\" LG\"\n \"b\";\"\";c", ';')
        assertEquals(listOf("a", "x;\ny", "27\" LG"), rows[0])
        assertEquals(listOf("b", "", "c"), rows[1].map { it.trim() })
    }

    @Test
    fun `the separator is found past a stray quote and never inside a quoted name`() {
        assertEquals(',', CsvSeparatorSniffer.detect("Size 27\",Date,Amount"))
        assertEquals(',', CsvSeparatorSniffer.detect("\"a;b;c;d\",Date,Amount"))
    }

    @Test
    fun `accented text reads the same from every encoding a bank or Excel writes`() {
        val text = "Società;Caffè;10 €"
        val windows = Charset.forName("windows-1252")
        assertEquals(text, CsvTextDecoder.decode(text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, CsvTextDecoder.decode(byteArrayOf(-17, -69, -65) + text.toByteArray(Charsets.UTF_8)))
        assertEquals(text, CsvTextDecoder.decode(text.toByteArray(windows)))
        assertEquals(text, CsvTextDecoder.decode(byteArrayOf(-1, -2) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, CsvTextDecoder.decode(byteArrayOf(-2, -1) + text.toByteArray(Charsets.UTF_16BE)))
        assertEquals("", CsvTextDecoder.decode(ByteArray(0)))
    }
}
