package com.callbackdev.saldo.core.domain.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Currency

class SavingsGoalProgressTest {

    private fun percent(saved: String, target: String = "100.00"): Int = SavingsGoalProgress(
        goal = SavingsGoal(
            name = "Holidays",
            targetAmount = BigDecimal(target),
            currency = Currency.getInstance("EUR"),
            accountId = 1L,
        ),
        account = null,
        saved = BigDecimal(saved),
        remaining = BigDecimal.ZERO,
        fraction = 0f,
        isReached = false,
    ).percent

    @Test
    fun `the percent is exact, and a goal almost reached is not at 100`() {
        for (whole in 0..100) assertEquals(whole, percent("$whole.00"))
        assertEquals(99, percent("99.99"))
        assertEquals(150, percent("150.00"))
        assertEquals(0, percent("10.00", target = "0.00"))
    }
}
