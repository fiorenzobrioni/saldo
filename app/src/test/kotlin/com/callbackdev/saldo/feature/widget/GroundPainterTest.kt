package com.callbackdev.saldo.feature.widget

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.test.core.app.ApplicationProvider
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.designsystem.theme.WidgetGround
import com.callbackdev.saldo.core.designsystem.theme.oklabDistance
import com.callbackdev.saldo.core.designsystem.theme.oklchChroma
import com.callbackdev.saldo.core.designsystem.theme.oklchLightness
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A finished ground as it is painted and as a card carries it (ADR 58): what the whole card
 * shows, which the palette's own test cannot say. A finish's farthest colour may stand at full
 * strength in one corner only: the first aurora on a green card reached 0.066 from the flat card
 * there and 0.034 over the card, the faintest of the three (review of 1 Dec 2026).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "en-rGB-w411dp-h891dp-xhdpi")
class GroundPainterTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val finishes = WidgetFinish.entries - WidgetFinish.FLAT

    private class Card(val name: String, val card: WidgetCardColor, val background: WidgetBackground) {
        fun palette(finish: WidgetFinish, opacityPct: Int = 100): WidgetPalette =
            WidgetRendering.palette(card, finish, background, opacityPct)

        fun ground(finish: WidgetFinish, opacityPct: Int = 100): WidgetGround? = palette(finish, opacityPct).finished?.day

        val flat: Color get() = Color(palette(WidgetFinish.FLAT).background.light)
    }

    private val colours = WidgetCardColor.entries.map { Card("$it", it, WidgetBackground.COLOR) }

    private val surfaces = listOf(WidgetBackground.LIGHT, WidgetBackground.DARK).map {
        Card("$it", WidgetCardColor.TEAL, it)
    }

    /** A four-by-one and a two-by-two, in the pixels of a 2.6 density phone. */
    private val sizes = listOf(890 to 222, 416 to 494)

    private fun pixels(bitmap: Bitmap): IntArray = IntArray(bitmap.width * bitmap.height).also {
        bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    }

    private fun painted(card: Card, finish: WidgetFinish, width: Int, height: Int): IntArray =
        pixels(GroundPainter.paintGround(checkNotNull(card.ground(finish)), width, height, PIXELS))

    private fun apart(one: IntArray, other: IntArray): Double =
        one.indices.map { oklabDistance(Color(one[it]), Color(other[it])) }.average()

    /** Every ground at every size: the cases the whole-card tests walk. */
    private val grounds: List<Pair<Card, Pair<Int, Int>>>
        get() = (colours + surfaces).flatMap { card -> sizes.map { card to it } }

    @Test
    fun `every finish changes the whole card, not a corner of it`() {
        for ((card, size) in grounds) {
            val (width, height) = size
            for (finish in finishes) {
                val mean = painted(card, finish, width, height).map { oklabDistance(Color(it), card.flat) }.average()
                // A white pane of glass has the least room of all: its top is white already,
                // and its foot stops where the quiet ink would drop under the bar.
                val quiet = finish == WidgetFinish.GLASS && card.background == WidgetBackground.LIGHT
                val bar = if (quiet) QUIET_SEEN else SEEN
                assertTrue("$finish on ${card.name}, $width by $height, moves the card by $mean only", mean >= bar)
            }
        }
    }

    @Test
    fun `the three finishes are three pictures, on every ground`() {
        val pairs = finishes.flatMap { first -> finishes.filter { it.ordinal > first.ordinal }.map { first to it } }
        for ((card, size) in grounds) {
            val (width, height) = size
            val pictures = finishes.associateWith { painted(card, it, width, height) }
            for ((first, second) in pairs) {
                val mean = apart(pictures.getValue(first), pictures.getValue(second))
                assertTrue("$first and $second on ${card.name}, $width by $height, are $mean apart only", mean >= SEEN)
            }
        }
    }

    @Test
    fun `on a colour the aurora is told from the glow at a glance`() {
        // The two that were mistaken for each other: Glow is depth, a light over a ground that
        // deepens; an aurora deepens nothing. On green, terracotta and ochre they stood 0.05
        // apart, card for card, when the aurora's second corner was the colour made deeper.
        for (card in colours) {
            for ((width, height) in sizes) {
                val mean = apart(
                    painted(card, WidgetFinish.GLOW, width, height),
                    painted(card, WidgetFinish.AURORA, width, height),
                )
                assertTrue("Glow and Aurora on ${card.name}, $width by $height, are $mean apart only", mean >= 2 * SEEN)
            }
        }
    }

    @Test
    fun `a finish is one picture at every opacity, and the opacity only thins it`() {
        for (card in colours + surfaces + Card("SYSTEM", WidgetCardColor.TEAL, WidgetBackground.SYSTEM)) {
            for (finish in finishes) {
                val solid = card.palette(finish).finished
                // Either side of the opacity where the card stops being its inks' ground.
                assertEquals(solid, card.palette(finish, InkTrustFloorPct).finished)
                assertEquals(solid, card.palette(finish, InkTrustFloorPct - 1).finished)
                assertEquals(solid, card.palette(finish, 5).finished)
            }
        }
        // The opacity is the card's image alpha, on the ground as on its thread.
        assertEquals(102, colours.first().palette(WidgetFinish.GLASS, 40).backgroundAlpha)
    }

    @Test
    fun `a flat card and a card with no ground left have nothing to paint`() {
        val card = colours.first()
        assertNull(card.palette(WidgetFinish.FLAT).finished)
        for (finish in finishes) assertNull(card.palette(finish, opacityPct = 0).finished)
    }

    @Test
    fun `the thread's three pieces are the strip's own ends and run`() {
        val width = 890
        val radius = 28 * 2.625f
        val stroke = 2.625f
        for (top in listOf(true, false)) {
            val edge = WidgetGround.Edge(Color.White.copy(alpha = 0.26f), top)
            val strip = GroundPainter.paintEdge(edge, width, radius, stroke, alpha = 1f)
            val thread = GroundPainter.paintThread(edge, width, radius, stroke, alpha = 1f)
            val corner = thread.start.width
            assertEquals(corner, thread.end.width)
            assertEquals(setOf(strip.height), setOf(thread.start.height, thread.run.height, thread.end.height))

            fun slice(from: Int, columns: Int) = pixels(Bitmap.createBitmap(strip, from, 0, columns, strip.height))
            assertSamePicture(pixels(thread.start), slice(0, corner))
            assertSamePicture(pixels(thread.end), slice(width - corner, corner))
            // Every column of the run is the one the row stretches.
            val run = pixels(thread.run)
            for (x in corner until width - corner step 37) {
                assertSamePicture(IntArray(strip.height) { run[it * thread.run.width] }, slice(x, 1))
            }
            assertTrue(run.any { Color(it).alpha > 0f })
        }
    }

    /**
     * What the committente saw on the phone (22 Dec 2026): a greyish stripe a third of the way down
     * a turquoise pane, and an edge at it. Down a pane nothing may turn back: not its lightness, not
     * its colour, and no row may be paler than the one under it.
     */
    @Test
    fun `a pane of glass runs from its head to its foot without a stripe`() {
        for (card in colours) {
            val stops = checkNotNull(checkNotNull(card.ground(WidgetFinish.GLASS)).linear).stops.map { it.second }
            val lightness = stops.map { oklchLightness(it) }
            val chroma = stops.map { oklchChroma(it) }
            val steps = lightness.zipWithNext { above, below -> above - below }
            assertTrue("${card.name} turns back: $lightness", steps.all { it > 0f })
            // The colour goes with the light, one way, a rounding of eight bits aside.
            assertTrue("${card.name} pales and comes back: $chroma", chroma.zipWithNext { a, b -> a - b }.all { it > -0.002f })
            // No corner: the slope of one stretch is near the next one's.
            val corner = steps.zipWithNext { a, b -> abs(a - b) }.max()
            assertTrue("${card.name} has a corner of $corner", corner < 0.004f)
        }
    }

    /**
     * Rounded to eight bits, a pane is some forty flat strips; painted with grain, the average of a
     * row is the colour that row should have, so no strip has an edge to see. Measured on the green,
     * the channel the eye reads lightness by.
     */
    @Test
    fun `the grain keeps every row at its own colour, not at the nearest of forty`() {
        val width = 893
        val height = 437
        val glass = checkNotNull(colours.first { it.name == "TEAL" }.ground(WidgetFinish.GLASS))
        val stops = checkNotNull(glass.linear).stops
        val painted = pixels(GroundPainter.paintGround(glass, width, height))
        var worst = 0.0
        for (y in 0 until height) {
            val at = (y + 0.5f) / height
            val next = stops.indexOfFirst { it.first >= at }.coerceAtLeast(1)
            val (from, above) = stops[next - 1]
            val (to, below) = stops[next]
            val true255 = (above.green + (below.green - above.green) * (at - from) / (to - from)) * 255
            val row = (0 until width).sumOf { (painted[y * width + it] shr 8) and 0xFF } / width.toDouble()
            worst = maxOf(worst, abs(row - true255))
        }
        // Rounded to the nearest level a row is up to half a level off, all along it.
        assertTrue("a row is $worst levels off", worst < 0.1)
    }

    @Test
    fun `the same card is painted the same twice`() {
        val ground = checkNotNull(colours.first().ground(WidgetFinish.AURORA))
        assertArrayEquals(pixels(GroundPainter.paintGround(ground, 200, 100)), pixels(GroundPainter.paintGround(ground, 200, 100)))
    }

    @Test
    fun `the thread's pieces weigh a fraction of the strip they are cut from`() {
        // A four-by-two card on a 2.6 density phone whose launcher rounds its cards by 28 dp.
        val width = (340 * 2.625f).roundToInt()
        val edge = checkNotNull(checkNotNull(colours.first().ground(WidgetFinish.GLASS)).edge)
        val strip = GroundPainter.paintEdge(edge, width, 28 * 2.625f, 2.625f, alpha = 1f)
        val thread = GroundPainter.paintThread(edge, width, 28 * 2.625f, 2.625f, alpha = 1f)
        val pieces = thread.start.byteCount + thread.run.byteCount + thread.end.byteCount
        assertTrue(pieces < strip.byteCount / 5)
    }

    @Test
    fun `a card narrower than two corners still gets a thread that fits it`() {
        val edge = WidgetGround.Edge(Color.White.copy(alpha = 0.26f), top = true)
        val thread = GroundPainter.paintThread(edge, widthPx = 40, radiusPx = 56f, strokePx = 2f, alpha = 1f)
        assertTrue(thread.start.width + thread.end.width <= 40)
    }

    /** A row as a launcher holds it: inflated once, then repainted onto the same views. */
    private fun repainted(vararg palettes: WidgetPalette): Bitmap {
        val size = WidgetSize(ROW_WIDTH, ROW_HEIGHT)
        // A launcher lays its cards out in the direction of the phone's language.
        val host = FrameLayout(context).apply { layoutDirection = View.LAYOUT_DIRECTION_LOCALE }
        fun views(palette: WidgetPalette) = CardRenderer.render(
            context, SaldoWidgetKind.WORDS, WidgetRendering.data(), WidgetConfig(), palette, size,
        )
        val card = views(palettes.first()).apply(context, host)
        host.addView(card)
        palettes.drop(1).forEach { views(it).reapply(context, card) }
        WidgetRendering.layout(host, ROW_WIDTH, ROW_HEIGHT)
        return WidgetRendering.draw(host)
    }

    /**
     * A launcher repaints a card it holds onto the views it already inflated, and a flat card's
     * tint stayed on them: it covered a finished ground whole, so a card changed from flat to a
     * finish stayed flat until the launcher inflated it again.
     */
    @Test
    fun `a card repainted from flat to a finish shows the finish, and back`() {
        val flat = WidgetRendering.palette(WidgetCardColor.TEAL, WidgetFinish.FLAT)
        for (finish in finishes) {
            val finished = WidgetRendering.palette(WidgetCardColor.TEAL, finish)
            assertSamePicture(pixels(repainted(flat, finished)), pixels(repainted(finished)))
            assertSamePicture(pixels(repainted(finished, flat)), pixels(repainted(flat)))
            assertSamePicture(pixels(repainted(finished, flat, finished)), pixels(repainted(finished)))
        }
        assertTrue(apart(pixels(repainted(flat)), pixels(repainted(flat, WidgetRendering.palette(WidgetCardColor.TEAL, WidgetFinish.AURORA)))) > SEEN / 2)
    }

    /**
     * How much lighter the card is where the thread crosses the diagonal of its corner than
     * beside it on the same row, where the other corner's piece would cross if the two were set
     * the wrong way round. [left] or right corner, top edge.
     */
    private fun threadOverGround(card: Bitmap, left: Boolean): Float {
        val radius = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
        val on = (radius * 0.293f).roundToInt()
        val beside = (radius * 0.707f).roundToInt()
        fun at(x: Int) = Color(card.getPixel(if (left) x else card.width - 1 - x, on)).luminance()
        return at(on) - at(beside)
    }

    private fun glassRow(): Bitmap = repainted(WidgetRendering.palette(WidgetCardColor.TEAL, WidgetFinish.GLASS))

    @Test
    fun `the thread in three pieces follows both corners`() {
        val card = glassRow()
        assertTrue(threadOverGround(card, left = true) > THREAD_SEEN)
        assertTrue(threadOverGround(card, left = false) > THREAD_SEEN)
    }

    /**
     * A row laid out from the right sets its first piece on the right: the thread's two ends,
     * each in the other's corner, turned the wrong way. The row is pinned left to right.
     */
    @Test
    @Config(qualifiers = "ar-w411dp-h891dp-xhdpi")
    fun `where the phone reads right to left the thread still follows both corners`() {
        assertEquals(View.LAYOUT_DIRECTION_RTL, context.resources.configuration.layoutDirection)
        val card = glassRow()
        assertTrue(threadOverGround(card, left = true) > THREAD_SEEN)
        assertTrue(threadOverGround(card, left = false) > THREAD_SEEN)
    }

    /**
     * The same pixels, to a level or two: the antialiasing of the same curve rounds a coverage
     * differently in a strip of another width (32 against 33 of 255, at one pixel).
     */
    private fun assertSamePicture(actual: IntArray, expected: IntArray) {
        assertEquals(expected.size, actual.size)
        for (i in actual.indices) {
            val one = actual[i]
            val other = expected[i]
            val far = (0..24 step 8).any { abs(((one ushr it) and 0xFF) - ((other ushr it) and 0xFF)) > 2 }
            if (far && (one ushr 24 > 0 || other ushr 24 > 0)) {
                assertEquals("pixel $i", Integer.toHexString(other), Integer.toHexString(one))
            }
        }
    }

    private companion object {
        /**
         * The least a card must change on average, pixel by pixel, to be another card: one and a
         * half times the 0.02 an eye tells apart side by side, over the whole card.
         */
        const val SEEN = 0.03

        /** What the quietest finish on the quietest ground is held to: measured at 0.0296. */
        const val QUIET_SEEN = 0.025

        /** The scale the whole-card measures are taken at: an average needs no more pixels than that. */
        const val PIXELS = 4

        /** The thread over the ground beside it, in luminance: about half of what it gives. */
        const val THREAD_SEEN = 0.004f

        /** A four-by-one row's grant, in dp. */
        const val ROW_WIDTH = 340f
        const val ROW_HEIGHT = 85f
    }
}
