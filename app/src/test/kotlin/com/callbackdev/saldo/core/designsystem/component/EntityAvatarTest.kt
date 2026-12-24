package com.callbackdev.saldo.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.callbackdev.saldo.core.designsystem.visuals.AccountVisuals
import com.callbackdev.saldo.core.designsystem.visuals.CategoryVisuals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EntityAvatarTest {

    private val cards = listOf(Color.White, Color(0xFF1D2021))
    private val palette = AccountVisuals.colors.map { AccountVisuals.color(it) } +
        CategoryVisuals.colors.map { CategoryVisuals.color(it) }

    @Test
    fun `every color of the palettes reads on its own tint, in both themes`() {
        for (card in cards) for (color in palette) for (contrast in listOf(3f, 4.5f)) {
            val ink = readableInk(color, card, contrast)
            assertTrue(contrastOf(ink, avatarGround(color).compositeOver(card)) >= contrast, "$color on $card")
        }
    }

    @Test
    fun `a color that already reads is left as it is`() {
        val deepPurple = CategoryVisuals.color(0x7E57C2)
        assertEquals(deepPurple, readableInk(deepPurple, Color.White, 3f))
    }
}
