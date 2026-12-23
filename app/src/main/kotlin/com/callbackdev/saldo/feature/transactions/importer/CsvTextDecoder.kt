package com.callbackdev.saldo.feature.transactions.importer

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * The text of a CSV file, whose encoding nothing declares. A byte order mark
 * settles it; otherwise it is UTF-8 when it reads as UTF-8 to the last byte,
 * and Windows-1252 when it does not: what Excel and many banks write in western
 * Europe. Accented text in one is practically never valid in the other, so the
 * strict attempt tells them apart, where a lenient one would turn every "à"
 * into a replacement mark without a word.
 */
object CsvTextDecoder {

    private val WINDOWS_1252: Charset = Charset.forName("windows-1252")
    private val UTF_8_MARK = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private val UTF_16_LE_MARK = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val UTF_16_BE_MARK = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    fun decode(bytes: ByteArray): String = when {
        bytes.startsWith(UTF_8_MARK) -> bytes.text(UTF_8_MARK.size, Charsets.UTF_8)
        bytes.startsWith(UTF_16_LE_MARK) -> bytes.text(UTF_16_LE_MARK.size, Charsets.UTF_16LE)
        bytes.startsWith(UTF_16_BE_MARK) -> bytes.text(UTF_16_BE_MARK.size, Charsets.UTF_16BE)
        else -> strictUtf8(bytes) ?: bytes.toString(WINDOWS_1252)
    }

    private fun strictUtf8(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }

    private fun ByteArray.startsWith(mark: ByteArray): Boolean =
        size >= mark.size && mark.indices.all { this[it] == mark[it] }

    private fun ByteArray.text(from: Int, charset: Charset): String = String(this, from, size - from, charset)
}
