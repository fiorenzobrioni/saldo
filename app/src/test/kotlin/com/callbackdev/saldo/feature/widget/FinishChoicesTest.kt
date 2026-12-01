package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.callbackdev.saldo.core.designsystem.theme.BrandDarkColorScheme
import com.callbackdev.saldo.core.designsystem.theme.BrandLightColorScheme
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The «Finish» group of both widgets' settings (ADR 58): four tiles, each the card's own ground
 * so finished, one of them chosen. Drawn in the group it lives in, so the widths are the page's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35], qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class FinishChoicesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var finish by mutableStateOf(WidgetFinish.FLAT)

    private val dress = WidgetDress(
        lightScheme = BrandLightColorScheme,
        darkScheme = BrandDarkColorScheme,
        lightMoney = moneyColors(BrandLightColorScheme, darkTheme = false),
        darkMoney = moneyColors(BrandDarkColorScheme, darkTheme = true),
    )

    private val names = listOf("Flat", "Glow", "Glass", "Aurora")

    private fun show(background: WidgetBackground = WidgetBackground.COLOR) {
        compose.setContent {
            SaldoTheme(darkTheme = false) {
                ConfigGroup {
                    FinishChoices(finish, background, WidgetCardColor.TEAL, dress) { finish = it }
                }
            }
        }
        compose.waitForIdle()
    }

    /**
     * The group as drawn, to `app/build/screenshots`, to be looked at after a change to the tiles.
     * Drawn by hand: `captureToImage()` waits for a hardware frame Robolectric never delivers.
     */
    private fun save(name: String) {
        compose.waitForIdle()
        val decor = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        val dir = File("build/screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun tops(): List<Float> = names.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot().top.value }

    @Test
    fun `every finish has its tile, from the quietest to the liveliest`() {
        assertEquals(WidgetFinish.entries.toList(), WidgetFinishChoices.map { it.first })
    }

    @Test
    fun `a finish is picked from its tile, on whichever ground`() {
        show(WidgetBackground.DARK)
        compose.onNodeWithText("Flat").assertIsSelected()
        compose.onNodeWithText("Aurora").performClick()
        assertEquals(WidgetFinish.AURORA, finish)
        compose.onNodeWithText("Aurora").assertIsSelected()
        compose.onNodeWithText("Flat").assertIsNotSelected()
        compose.onNodeWithText("Glass").performClick()
        assertEquals(WidgetFinish.GLASS, finish)
        save("widget-finish-tiles-dark")
    }

    /** The four tiles side by side, from the narrowest phone in use up. */
    @Test
    @Config(qualifiers = "en-rGB-w360dp-h891dp-xhdpi")
    fun `the four finishes stand in one row on a 360dp phone`() {
        show()
        assertEquals(1, tops().toSet().size)
        save("widget-finish-tiles-360")
    }

    @Test
    @Config(fontScale = 2f)
    fun `at twice the text size the four finishes are two over two, never three and one`() {
        show()
        val tops = tops()
        assertEquals(tops[0], tops[1], 0.01f)
        assertEquals(tops[2], tops[3], 0.01f)
        assertTrue(tops[2] > tops[0])
        save("widget-finish-tiles-large-text")
    }

    @Test
    fun `the finishes keep one row while each tile keeps its width at the text size`() {
        // The group on a 411dp and a 360dp phone: the screen less the group's margins and its own.
        assertEquals(4, finishTilesPerRow(4, 411.dp - 32.dp - 24.dp, fontScale = 1f))
        assertEquals(4, finishTilesPerRow(4, 360.dp - 32.dp - 24.dp, fontScale = 1f))
        assertEquals(2, finishTilesPerRow(4, 411.dp - 32.dp - 24.dp, fontScale = 1.3f))
        assertEquals(2, finishTilesPerRow(4, 360.dp - 32.dp - 24.dp, fontScale = 1.15f))
        assertEquals(2, finishTilesPerRow(4, 100.dp, fontScale = 1f))
    }
}
