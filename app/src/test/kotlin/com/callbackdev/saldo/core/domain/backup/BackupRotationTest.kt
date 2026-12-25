package com.callbackdev.saldo.core.domain.backup

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Which automatic copies stay (Fase 63). */
class BackupRotationTest {

    private fun copy(day: String, hour: Int = 9) =
        BackupCopy("$day-$hour", LocalDate.parse(day).atTime(hour, 0).toInstant(ZoneOffset.UTC))

    private fun kept(copies: List<BackupCopy>) =
        (copies - BackupRotation.expired(copies, ZoneOffset.UTC).toSet()).map { it.uri }.toSet()

    @Test
    fun `a year of daily copies thins out to five days and three months before`() {
        // Written one a day and thinned out each time, as the app does.
        var copies = emptyList<BackupCopy>()
        var day = LocalDate.of(2026, 1, 1)
        while (day <= LocalDate.of(2026, 12, 25)) {
            copies = copies + copy(day.toString())
            copies = copies - BackupRotation.expired(copies, ZoneOffset.UTC).toSet()
            day = day.plusDays(1)
        }
        assertEquals(
            setOf(
                "2026-12-25-9", "2026-12-24-9", "2026-12-23-9", "2026-12-22-9", "2026-12-21-9",
                "2026-11-30-9", "2026-10-31-9", "2026-09-30-9",
            ),
            copies.map { it.uri }.toSet(),
        )
    }

    @Test
    fun `of one day only the last copy stays`() {
        assertEquals(setOf("2026-12-25-18"), kept(listOf(copy("2026-12-25", 9), copy("2026-12-25", 18))))
    }

    @Test
    fun `days without a copy do not count, so a quiet year loses nothing`() {
        val rare = listOf(copy("2026-01-10"), copy("2026-04-02"), copy("2026-08-20"), copy("2026-12-01"))
        assertTrue(BackupRotation.expired(rare, ZoneOffset.UTC).isEmpty())
    }
}
