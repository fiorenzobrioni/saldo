package com.callbackdev.saldo.feature.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.callbackdev.saldo.core.designsystem.theme.BrandDarkColorScheme
import com.callbackdev.saldo.core.designsystem.theme.BrandLightColorScheme
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.designsystem.theme.moneyColors
import com.callbackdev.saldo.core.domain.budget.UsualSpend
import com.callbackdev.saldo.core.domain.model.BudgetLevel
import com.callbackdev.saldo.core.domain.model.BudgetPeriod
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Currency
import kotlin.math.roundToInt

/**
 * Draws a card the way a launcher does: the renderer's `RemoteViews` at the size granted, inflated
 * by `RemoteViews.apply` into ordinary views, laid out at that size and drawn.
 */
internal object WidgetRendering {

    /**
     * The reference grants, in dp: what a portrait home screen gives a widget of one to four
     * columns and one to four rows; and a two-by-two of a real phone, narrower than its cells say.
     */
    val Widths = listOf(85f, 159f, 250f, 340f)
    val Heights = listOf(85f, 189f, 293f, 397f)
    val Grants: List<Pair<Float, Float>> = Heights.flatMap { h -> Widths.map { it to h } } + (188f to 218f)

    fun palette(
        card: WidgetCardColor = WidgetCardColor.TEAL,
        finish: WidgetFinish = WidgetFinish.FLAT,
        background: WidgetBackground = WidgetBackground.COLOR,
        opacityPct: Int = 100,
    ): WidgetPalette = widgetPalette(
        dress = WidgetDress(
            lightScheme = BrandLightColorScheme,
            darkScheme = BrandDarkColorScheme,
            lightMoney = moneyColors(BrandLightColorScheme, darkTheme = false),
            darkMoney = moneyColors(BrandDarkColorScheme, darkTheme = true),
        ),
        background = background,
        cardColor = card,
        opacityPct = opacityPct,
        wallpaperCarriesDarkInk = false,
        finish = finish,
    )

    val Today: LocalDate = LocalDate.of(2026, 9, 24)
    private val Euro: Currency = Currency.getInstance("EUR")
    private val September = BudgetPeriod.calendarMonthOf(Today)

    fun budget(
        id: Long,
        name: String?,
        icon: String?,
        limit: String,
        spent: String,
        period: BudgetPeriod = September,
    ): CardBudget {
        val fraction = if (BigDecimal(limit).signum() == 0) 1f else spent.toFloat() / limit.toFloat()
        return CardBudget(
            id = id,
            name = name,
            icon = icon,
            categoryId = name?.let { id },
            currency = Euro,
            period = period,
            limit = BigDecimal(limit),
            spent = BigDecimal(spent),
            fraction = fraction,
            level = if (fraction >= 1f) BudgetLevel.OVER else BudgetLevel.UNDER,
        )
    }

    val Overall = budget(1, null, null, "2000.00", "1448.20")
    val Categories = listOf(
        budget(2, "Restaurants & bars", "restaurant", "150.00", "161.40"),
        budget(3, "Groceries", "shopping_cart", "420.00", "382.10"),
        budget(4, "Transport", "commute", "80.00", "50.90"),
        budget(5, "Car & fuel", "local_gas_station", "140.00", "65.30"),
        budget(6, "Health", "health_and_safety", "120.00", "0.00"),
    )

    /** The 24th of a month that has cost a little less than usual, with a budget that holds. */
    fun data(
        amounts: Boolean = true,
        ready: Boolean = true,
        spent: String = "1448.20",
        usual: UsualSpend? = UsualSpend(BigDecimal("1950.00"), BigDecimal("1560.40"), 3, false),
        budgets: List<CardBudget> = listOf(Overall) + Categories,
        safe: SafeAmount? = SafeAmount(BigDecimal("436.05"), BigDecimal("62.29")),
        charges: List<NextCharge> = charge("Gym", "Netflix", "Electricity bill", "Phone"),
        balance: String = "5223.11",
        estimated: Boolean = false,
    ) = WidgetData(
        today = Today,
        currency = Euro,
        hasAccounts = ready,
        amountsAllowed = amounts,
        month = MonthSpend(
            spent = CardAmount(BigDecimal(spent), estimated),
            days = listOf(142, 18, 0, 96, 31, 64, 12, 140, 55, 120, 0, 38, 72, 26, 110, 48, 9, 83, 150, 34, 61, 17, 92, 30)
                .map { BigDecimal(it) },
            usual = usual,
        ),
        balance = CardAmount(BigDecimal(balance), estimated),
        budgets = budgets,
        safe = safe,
        charges = charges,
    )

    fun charge(vararg names: String): List<NextCharge> = names.mapIndexed { index, name ->
        NextCharge(
            name = name,
            date = Today.plusDays(1L + index * index),
            amount = listOf("39.00", "12.99", "64.20", null)[index % 4]?.let(::BigDecimal),
            currency = Euro,
        )
    }

    /** Every situation a kind of card can be in, by name. */
    fun cases(kind: SaldoWidgetKind): List<Case> {
        val plain = WidgetConfig.defaultFor(kind)
        val over = Overall.copy(spent = BigDecimal("2045.20"), fraction = 1.02f, level = BudgetLevel.OVER)
        val shared = listOf(
            Case("plain", data(), plain),
            Case("locked", data(amounts = false), plain),
            Case("setup", data(ready = false), plain),
            Case(
                "large and estimated",
                data(spent = "21448.20", balance = "-105223.11", estimated = true, safe = SafeAmount(BigDecimal("12436.05"), BigDecimal("1062.29"), true)),
                plain,
            ),
        )
        val own = when (kind) {
            SaldoWidgetKind.GLANCE -> listOf(
                Case("above usual", data(spent = "1848.20"), plain),
                Case("as usual", data(spent = "1550.20"), plain),
                Case("first month", data(usual = null), plain),
                Case("first month locked", data(usual = null, amounts = false), plain),
                Case("bare", data(), plain.copy(showSentence = false, showBalance = false, showDays = false)),
                Case("no days", data(), plain.copy(showDays = false)),
            )

            SaldoWidgetKind.BUDGET -> listOf(
                Case("alone", data(), plain.copy(showOthers = false)),
                Case("ahead", data(), plain.copy(budget = BudgetChoice.Of(3))),
                Case("ahead alone", data(), plain.copy(budget = BudgetChoice.Of(3), showOthers = false)),
                Case("over", data(), plain.copy(budget = BudgetChoice.Closest)),
                Case("over alone", data(), plain.copy(budget = BudgetChoice.Closest, showOthers = false)),
                Case("committed", data(safe = SafeAmount(BigDecimal("-20"), null)), plain.copy(showOthers = false)),
                Case("overall over", data(budgets = listOf(over)), plain),
                Case("own period", data(budgets = listOf(Overall.copy(period = OwnPeriod)) + Categories), plain),
                Case("no budget", data(budgets = emptyList()), plain),
                Case("gone", data(), plain.copy(budget = BudgetChoice.Of(99))),
            )

            SaldoWidgetKind.WORDS -> listOf(
                Case("over", data(budgets = listOf(over), safe = SafeAmount(BigDecimal("-162.40"), null)), plain),
                Case("over by charges", data(safe = SafeAmount(BigDecimal("-62.40"), null)), plain),
                Case("used up", data(safe = SafeAmount(BigDecimal.ZERO, null)), plain),
                Case("no budget", data(budgets = emptyList(), safe = null), plain),
                Case("no budget locked", data(budgets = emptyList(), safe = null, amounts = false), plain),
                Case("nothing", data(budgets = emptyList(), safe = null, amounts = false, charges = emptyList()), plain),
                Case("no charges", data(charges = emptyList()), plain),
                Case("charges off locked", data(budgets = emptyList(), safe = null, amounts = false), plain.copy(showCharges = false)),
                Case("charges off first month locked", data(budgets = emptyList(), safe = null, amounts = false, usual = null), plain.copy(showCharges = false)),
                Case("over locked", data(budgets = listOf(over), amounts = false), plain),
            )
        }
        return shared + own
    }

    class Case(val name: String, val data: WidgetData, val config: WidgetConfig)

    /** A month from the 27th: its last day is a date to say, not a month's end. */
    private val OwnPeriod = BudgetPeriod(LocalDate.of(2026, 8, 27), LocalDate.of(2026, 9, 27))

    /** The card inflated and laid out at the granted size, [stretch] widening every line. */
    fun inflate(
        context: Context,
        kind: SaldoWidgetKind,
        width: Float,
        height: Float,
        data: WidgetData = data(),
        config: WidgetConfig = WidgetConfig.defaultFor(kind),
        palette: WidgetPalette = palette(),
        stretch: Float = 1f,
    ): View {
        val host = FrameLayout(context)
        val views = CardRenderer.render(context, kind, data, config, palette, WidgetSize(width, height))
        host.addView(views.apply(context, host))
        if (stretch != 1f) texts(host).forEach { it.textScaleX = stretch }
        layout(host, width, height)
        return host
    }

    fun layout(host: View, width: Float, height: Float) {
        val density = host.resources.displayMetrics.density
        val w = (width * density).roundToInt()
        val h = (height * density).roundToInt()
        host.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        host.layout(0, 0, w, h)
    }

    fun draw(view: View): Bitmap {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    fun texts(root: View): List<TextView> {
        val found = mutableListOf<TextView>()
        fun walk(view: View) {
            if (view is TextView) found += view
            if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(root)
        return found
    }

    /**
     * What the launcher would cut: a line ellipsized or wider than its room, a
     * text taller than its box, a visible view outside the card. A category
     * name the user typed is theirs and may be long, so [allowEllipsis] says
     * which texts may end in an ellipsis by design.
     */
    fun cuts(root: View, allowEllipsis: (TextView) -> Boolean = { false }): List<String> {
        val found = mutableListOf<String>()
        val card = Rect(0, 0, root.width, root.height)
        fun walk(view: View) {
            if (view.visibility != View.VISIBLE) return
            val rect = boundsIn(root, view)
            if (view.width > 0 && view.height > 0 && !card.contains(rect)) {
                val what = (view as? TextView)?.text?.let { "«$it»" } ?: view.javaClass.simpleName
                found += "$what outside the card (${rect.toShortString()} of ${card.toShortString()})"
            }
            if (view is TextView) textCut(view, allowEllipsis(view))?.let { found += it }
            if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i))
        }
        walk(root)
        return found
    }

    private fun boundsIn(root: View, view: View): Rect {
        var x = 0
        var y = 0
        var v: View? = view
        while (v != null && v !== root) {
            x += v.left
            y += v.top
            v = v.parent as? View
        }
        return Rect(x, y, x + view.width, y + view.height)
    }

    /** How [text] is cut, or null when every line of it is whole and in its box. */
    private fun textCut(text: TextView, mayEllipsize: Boolean): String? {
        val layout: Layout = text.layout ?: return null
        if (text.text.isEmpty()) return null
        val density = text.resources.displayMetrics.density
        val lines = 0 until layout.lineCount
        val room = text.width - text.totalPaddingLeft - text.totalPaddingRight
        val box = text.height - text.totalPaddingTop - text.totalPaddingBottom
        val ellipsized = lines.any { layout.getEllipsisCount(it) > 0 }
        val wide = lines.any { line ->
            val visible = text.text.subSequence(layout.getLineStart(line), layout.getLineVisibleEnd(line))
            Layout.getDesiredWidth(visible, text.paint) > room + 1
        }
        val how = "(%d lines, %.1f dp tall in %.1f dp)".format(layout.lineCount, layout.height / density, box / density)
        val cut = when {
            ellipsized -> if (mayEllipsize) null else "ellipsized"
            layout.lineCount > text.maxLines -> "loses lines past its ${text.maxLines}"
            wide -> "clipped"
            layout.height > box + 1 -> "taller than its box"
            else -> null
        }
        return cut?.let { "«${text.text}» $it $how" }
    }

    /** Cards on a stand-in wallpaper, with a caption under each, a few to a row. */
    class Board(private val context: Context, private val widthDp: Int = 860) {
        private val rows = mutableListOf<List<Pair<String, Bitmap>>>()

        fun row(vararg cards: Pair<String, Bitmap>) = apply { rows += cards.toList() }

        fun draw(): Bitmap {
            val d = context.resources.displayMetrics.density
            val gap = 16 * d
            val caption = 14 * d
            val height = rows.sumOf { row -> row.maxOf { it.second.height }.toDouble() + caption + gap } + gap
            val bitmap = Bitmap.createBitmap((widthDp * d).roundToInt(), height.roundToInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint().apply {
                shader = LinearGradient(
                    0f,
                    0f,
                    bitmap.width.toFloat(),
                    bitmap.height.toFloat(),
                    intArrayOf(Color.rgb(31, 78, 90), Color.rgb(217, 137, 91)),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
            val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 11 * d
            }
            var y = gap
            rows.forEach { row ->
                var x = gap
                row.forEach { (name, card) ->
                    canvas.drawText(name, x, y + 11 * d, label)
                    canvas.drawBitmap(card, x, y + caption, null)
                    x += card.width + gap
                }
                y += row.maxOf { it.second.height } + caption + gap
            }
            return bitmap
        }
    }

    fun Bitmap.saveTo(dir: File, name: String) {
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
