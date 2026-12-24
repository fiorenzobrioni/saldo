package com.callbackdev.saldo.feature.transactions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ChipScrollTest {

    @Test
    fun `a chip already whole in the row stays where it is`() {
        assertEquals(0, chipScrollTarget(100..200, current = 0, viewport = 360, peek = 40))
        assertEquals(50, chipScrollTarget(100..200, current = 50, viewport = 360, peek = 40))
    }

    @Test
    fun `a chip cut by either side comes in, with some of its neighbour`() {
        assertEquals(80, chipScrollTarget(300..400, current = 0, viewport = 360, peek = 40))
        assertEquals(60, chipScrollTarget(100..200, current = 150, viewport = 360, peek = 40))
    }

    @Test
    fun `the first chip never asks for less than the row's start`() {
        assertEquals(0, chipScrollTarget(16..90, current = 120, viewport = 360, peek = 40))
    }

    @Test
    fun `nothing moves before the row has a size`() {
        assertEquals(0, chipScrollTarget(300..400, current = 0, viewport = 0, peek = 40))
    }
}
