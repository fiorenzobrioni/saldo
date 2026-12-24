package com.callbackdev.saldo.core.designsystem.theme

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** The attention cards are read at a glance: their ink stands out on their amber in both themes. */
class MoneyColorsTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun `the ink reads on the attention ground`(dark: Boolean) {
        val scheme = if (dark) BrandDarkColorScheme else BrandLightColorScheme
        val colors = moneyColors(scheme, dark)
        val ground = colors.warningContainer
        val tile = colors.onWarningContainer.copy(alpha = 0.10f).compositeOver(ground)
        for (surface in listOf(ground, tile)) {
            val lights = listOf(surface.luminance(), colors.onWarningContainer.luminance()).sorted()
            assertTrue((lights[1] + 0.05f) / (lights[0] + 0.05f) >= 7f)
        }
    }
}
