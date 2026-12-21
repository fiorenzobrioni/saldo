package com.callbackdev.saldo.core.database.mapper

import com.callbackdev.saldo.core.database.entity.BudgetEntity
import com.callbackdev.saldo.core.domain.model.Budget
import com.callbackdev.saldo.core.domain.model.BudgetCarryOver
import com.callbackdev.saldo.core.domain.model.BudgetPeriodRule
import com.callbackdev.saldo.core.domain.model.BudgetPeriodType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency

class BudgetMapperTest {

    @Test
    fun `entity to domain scales minor units by the currency`() {
        val entity = BudgetEntity(
            id = 1L,
            categoryId = 7L,
            amountMinor = 80_000L,
            currency = "EUR",
        )

        val domain = entity.toDomain()

        assertEquals(BigDecimal("800.00"), domain.amount)
        assertEquals(Currency.getInstance("EUR"), domain.currency)
        assertEquals(7L, domain.categoryId)
    }

    @Test
    fun `zero fraction digit currencies keep whole amounts`() {
        val entity = BudgetEntity(
            id = 1L,
            categoryId = null,
            amountMinor = 80_000L,
            currency = "JPY",
        )

        assertEquals(BigDecimal("80000"), entity.toDomain().amount)
    }

    @Test
    fun `domain to entity and back is the identity`() {
        val domain = Budget(
            id = 3L,
            categoryId = null,
            amount = BigDecimal("450.50"),
            currency = Currency.getInstance("EUR"),
            periodRule = BudgetPeriodRule(BudgetPeriodType.WEEK, 7),
            carryOver = BudgetCarryOver(since = LocalDate.of(2026, 6, 28), opening = BigDecimal("-12.30")),
            lastNotified80Period = LocalDate.of(2026, 7, 5),
            lastNotified100Period = LocalDate.of(2026, 6, 28),
        )

        assertEquals(domain, domain.toEntity().toDomain())
    }

    @Test
    fun `overall flag follows the category id`() {
        val overall = BudgetEntity(id = 1L, categoryId = null, amountMinor = 1L, currency = "EUR")
        val scoped = BudgetEntity(id = 2L, categoryId = 9L, amountMinor = 1L, currency = "EUR")

        assertEquals(true, overall.toDomain().isOverall)
        assertEquals(false, scoped.toDomain().isOverall)
        assertNull(overall.toDomain().lastNotified80Period)
    }
}
