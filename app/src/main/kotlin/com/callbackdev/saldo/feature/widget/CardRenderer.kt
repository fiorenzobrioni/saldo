package com.callbackdev.saldo.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.core.net.toUri
import com.callbackdev.saldo.MainActivity
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.domain.model.TransactionType

/**
 * Builds the `RemoteViews` of the three cards (ADR 61). Every card is drawn at the very sizes the
 * launcher granted it (`cardSizes`), so its circle is the family's circle for that size; which form
 * it takes is [RingFit]'s and [WordsFit]'s, what it says is [CardWords]'s, and this only places it.
 */
internal object CardRenderer {

    /** The card at each of [sizes], the launcher picking the one it is showing. */
    fun sizeMap(
        context: Context,
        kind: SaldoWidgetKind,
        data: WidgetData,
        config: WidgetConfig,
        palette: WidgetPalette,
        sizes: List<WidgetSize>,
        appWidgetId: Int,
    ): RemoteViews {
        val budget = GroundBudget()
        val cards = sizes.map { it to render(context, kind, data, config, palette, it, budget, appWidgetId) }
        return cards.singleOrNull()?.second
            ?: RemoteViews(cards.associate { (size, card) -> SizeF(size.width, size.height) to card })
    }

    fun render(
        context: Context,
        kind: SaldoWidgetKind,
        data: WidgetData,
        config: WidgetConfig,
        palette: WidgetPalette,
        size: WidgetSize,
        grounds: GroundBudget = GroundBudget(),
        /** The widget the card is on, whose settings a card with no budget left to show opens. */
        appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    ): RemoteViews = CardBuilder(context, data, config, palette, size, grounds, appWidgetId).build(kind)
}

@Suppress("TooManyFunctions") // One card, a function per form.
private class CardBuilder(
    private val context: Context,
    private val data: WidgetData,
    private val config: WidgetConfig,
    private val palette: WidgetPalette,
    private val size: WidgetSize,
    private val grounds: GroundBudget,
    private val appWidgetId: Int,
) {
    private val measure = CardMeasure(context)
    private val painter = RingPainter(measure)
    private val words = CardWords(context, data, config)
    private val scale = measure.fontScale
    private val inner = size.width - RingFit.Padding * 2

    fun build(kind: SaldoWidgetKind): RemoteViews = when {
        !data.hasAccounts -> message(R.string.widget_setup, openApp())
        kind == SaldoWidgetKind.GLANCE -> ringCard(words.glance(), tap(null))
        kind == SaldoWidgetKind.WORDS -> wordsCard(words.words())
        else -> budgetCard()
    }

    private fun budgetCard(): RemoteViews {
        val shown = data.budget(config.budget) ?: return if (data.budgets.isEmpty()) {
            message(R.string.widget_budget_setup, openBudgets())
        } else {
            message(R.string.widget_budget_gone, openSettings())
        }
        val others = if (config.showOthers && RingFit.holdsOthers(size.width, size.height)) {
            data.budgets.filter { it.id != shown.id }
        } else {
            emptyList()
        }
        return ringCard(words.budget(shown, others), tap(shown))
    }

    // ---- The ring cards ----

    private fun ringCard(card: RingCard, tap: PendingIntent): RemoteViews {
        val named = RingFit.nameBeside(size.width, size.height, scale)
        val last = lastForms(card.last, card.shortName.takeUnless { named })
        val beside = RingFit.beside(size.width, size.height, scale)
        val besideLast = if (card.others.isEmpty()) emptyList() else lastForms(card.last.takeLast(1), card.shortName)
        val besideNotes = if (card.others.isEmpty()) emptyList() else card.notes
        val rowFace = if (card.figureIsNumber) TextWeight.BOLD else TextWeight.MEDIUM
        val plan = RingFit.plan(
            RingSpec(
                width = size.width,
                height = size.height,
                fontScale = scale,
                heroEm = measure.em(card.figure, TextWeight.BOLD),
                rowFigureEm = measure.em(card.figure, rowFace),
                rowFigureSizes = if (card.figureIsNumber) RingFit.NumberFigureSizes else RingFit.WordFigureSizes,
                cellFigureEm = card.cellFigure?.let { measure.em(it, TextWeight.MEDIUM) } ?: 0f,
                rowLineEms = card.rowLines.map { measure.em(it, TextWeight.REGULAR) },
                nameEms = measure.ems(card.name, TextWeight.MEDIUM),
                farEms = card.far.map { measure.em(it, TextWeight.MEDIUM) },
                farTwoLineEms = card.far.map { measure.twoLineEm(it, TextWeight.MEDIUM) },
                noteLines = card.notes.map { measure.lines(it, inner) },
                detailLines = last.map { it.lines(inner) },
                lastEm = card.lastFact?.let { measure.em(it, TextWeight.REGULAR) } ?: 0f,
                days = card.days != null,
                others = card.others.size,
                besideDetailLines = besideLast.map { it.lines(beside) },
                besideNoteLines = besideNotes.map { measure.lines(it, beside) },
            ),
        )
        if (plan.form == RingForm.ROW && plan.figureSp < RingFit.NarrowFigureMin && card.narrow != null) {
            val (figure, line) = card.narrow
            return ringCard(card.copy(figure = figure, rowLines = listOf(line), far = emptyList(), narrow = null), tap)
        }
        return when (plan.form) {
            RingForm.CELL -> ringCell(card, plan)
            RingForm.ROW -> ringRow(card, plan)
            RingForm.DAYS -> ringDays(card, plan)
            RingForm.TALL -> ringTall(card, plan, last, tap)
            RingForm.OTHERS -> ringTall(card, plan, if (plan.words == OthersWords.BESIDE) besideLast else last, tap)
        }.apply {
            setContentDescription(R.id.widget_root, card.description)
            setOnClickPendingIntent(R.id.widget_root, tap)
        }
    }

    /** One way to set a card's last words, [name] before them: on one line, or each on a line of its own. */
    private inner class LastForm(name: String?, facts: List<String>, private val broken: Boolean) {
        /** What begins a line takes a capital; the name is the reader's own, and stays as it is. */
        private val parts: List<String> = listOfNotNull(name) + facts.mapIndexed { index, fact ->
            if (broken || name == null && index == 0) words.starting(fact) else fact
        }
        val text: String = parts.joinToString(if (broken) "\n" else CardWords.Separator)

        /** The lines it takes across [width]; none a card has when a line of it would break again. */
        fun lines(width: Float): Int {
            val lines = measure.lines(text, width)
            return if (lines == (if (broken) parts.size else 1) || parts.size == 1) lines else Int.MAX_VALUE
        }
    }

    /** The last words, fullest first: on one line, broken, the last part alone; [name] first where they carry it. */
    private fun lastForms(parts: List<String>, name: String?): List<LastForm> {
        // Two parts at most: with the name among them, the day says more than the whole.
        val facts = if (name != null) parts.takeLast(1) else parts
        val size = facts.size + if (name != null) 1 else 0
        return buildList {
            if (size == 0) return@buildList
            add(LastForm(name, facts, broken = false))
            if (size > 1) {
                add(LastForm(name, facts, broken = true))
                add(LastForm(null, facts.takeLast(1), broken = false))
            }
        }
    }

    private fun ringCell(card: RingCard, plan: RingPlan) = card(R.layout.widget_ring_cell) {
        // Over is said in words, never by the ring's colour alone: with no room for the figure, the
        // word takes the icon's place.
        val art = if (card.figureOver && !plan.cellFigure) {
            card.art.copy(centre = RingArt.Centre.Words(words.overWord, over = true))
        } else {
            card.art
        }
        ring(plan.circle, art)
        text(R.id.widget_ring_figure, card.cellFigure.takeIf { plan.cellFigure }, plan.figureSp, figureInk(card))
    }

    private fun ringRow(card: RingCard, plan: RingPlan) = card(R.layout.widget_ring_row) {
        ring(plan.circle, card.art)
        val hero = card.figureIsNumber && plan.figureSp >= WidgetType.TITLE
        text(R.id.widget_ring_figure, card.figure.takeUnless { hero }, plan.figureSp, figureInk(card))
        text(R.id.widget_ring_figure_hero, card.figure.takeIf { hero }, plan.figureSp, figureInk(card))
        text(R.id.widget_ring_line, card.rowLines.getOrNull(plan.line), plan.lineSp, palette.quietInk)
        val far = card.far.getOrNull(plan.far)
        text(R.id.widget_ring_far, far.takeIf { card.farIsSentence }, WidgetType.BODY, palette.ink)
        text(R.id.widget_ring_far_quiet, far.takeUnless { card.farIsSentence }, WidgetType.BODY, palette.quietInk)
        listOf(R.id.widget_ring_far, R.id.widget_ring_far_quiet).forEach { id ->
            setInt(id, "setMaxLines", plan.farLines.coerceAtLeast(1))
            setViewLayoutWidth(id, plan.farWidth, TypedValue.COMPLEX_UNIT_DIP)
        }
    }

    private fun ringDays(card: RingCard, plan: RingPlan) = card(R.layout.widget_ring_days) {
        val days = checkNotNull(card.days)
        ring(plan.circle, card.art)
        setViewLayoutHeight(R.id.widget_ring_header, plan.headerHeight, TypedValue.COMPLEX_UNIT_DIP)
        text(R.id.widget_ring_figure, card.figure, plan.figureSp, figureInk(card))
        text(R.id.widget_ring_line, card.rowLines.getOrNull(plan.line), plan.lineSp, palette.quietInk)
        val farInk = if (card.farIsSentence) palette.ink else palette.quietInk
        text(R.id.widget_ring_far, card.far.getOrNull(plan.far), WidgetType.BODY, farInk)
        setInt(R.id.widget_ring_far, "setMaxLines", plan.farLines.coerceAtLeast(1))
        setViewLayoutWidth(R.id.widget_ring_far, plan.farWidth, TypedValue.COMPLEX_UNIT_DIP)
        text(R.id.widget_ring_last, card.lastFact.takeIf { plan.lastUnderLine }, WidgetType.BODY, palette.quietInk)
        // The bars are the month's own colour whatever the ring's says.
        val bars = pair(FillInk.ACCENT) { painter.days(inner, plan.barsHeight, days.spends, days.length, it) }
        setImage(R.id.widget_ring_bars, bars.first, bars.second)
        setViewLayoutHeight(
            R.id.widget_ring_bars,
            plan.barsHeight + RingFit.barsLabelHeight(scale),
            TypedValue.COMPLEX_UNIT_DIP,
        )
    }

    private fun ringTall(card: RingCard, plan: RingPlan, last: List<LastForm>, tap: PendingIntent) =
        card(R.layout.widget_ring_tall) {
            ring(plan.circle, card.art)
            text(R.id.widget_ring_name, card.name.takeIf { plan.nameBeside }, plan.nameSp, palette.ink)
            setInt(R.id.widget_ring_name, "setMaxLines", plan.nameLines.coerceAtLeast(1))
            setViewLayoutWidth(
                R.id.widget_ring_name,
                RingFit.beside(size.width, size.height, scale).coerceAtLeast(1f),
                TypedValue.COMPLEX_UNIT_DIP,
            )
            text(R.id.widget_ring_figure, card.figure, plan.heroSp, figureInk(card))
            val beside = plan.words == OthersWords.BESIDE
            text(R.id.widget_ring_note, card.notes.getOrNull(plan.note), WidgetType.BODY, palette.ink)
            setInt(R.id.widget_ring_note, "setMaxLines", plan.noteLines.coerceAtLeast(1))
            text(R.id.widget_ring_last, last.getOrNull(plan.detail)?.text, WidgetType.BODY, palette.quietInk)
            setInt(R.id.widget_ring_last, "setMaxLines", plan.detailLines.coerceAtLeast(1))
            // Beside the ring the words start at the card's top, level with it.
            setInt(R.id.widget_ring_words, "setGravity", if (beside) Gravity.TOP else Gravity.BOTTOM)
            // The ring stands at the end of the line, which is the left in a right-to-left language.
            val end = if (beside) context.px(plan.circle + RingFit.CircleGap) else 0
            val isRtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            setViewPadding(R.id.widget_ring_words, if (isRtl) end else 0, 0, if (isRtl) 0 else end, 0)
            slots(card, plan, tap)
        }

    /** The other budgets, each a door of its own; the last slot counts the ones that do not fit. */
    private fun RemoteViews.slots(card: RingCard, plan: RingPlan, tap: PendingIntent) {
        val slots = plan.slots
        removeAllViews(R.id.widget_ring_slots)
        setViewVisibility(R.id.widget_ring_slots, if (slots == null) View.GONE else View.VISIBLE)
        if (slots == null) {
            setViewLayoutHeight(R.id.widget_ring_zone, MatchParent, TypedValue.COMPLEX_UNIT_PX)
            return
        }
        setViewLayoutHeight(R.id.widget_ring_zone, plan.zone, TypedValue.COMPLEX_UNIT_DIP)
        setOnClickPendingIntent(R.id.widget_ring_zone, tap)
        val width = (inner - RingFit.SlotGap * (slots.slots - 1)) / slots.slots
        card.others.take(slots.shown).forEachIndexed { index, slot ->
            addView(R.id.widget_ring_slots, slot(slot, width, slots.names, first = index == 0))
        }
        if (slots.more > 0) {
            addView(
                R.id.widget_ring_slots,
                RemoteViews(context.packageName, R.layout.widget_budget_slot).apply {
                    slotFrame(width, first = slots.shown == 0)
                    setViewVisibility(R.id.widget_slot_icon, View.GONE)
                    setViewVisibility(R.id.widget_slot_label, View.GONE)
                    setViewVisibility(R.id.widget_slot_bar, View.GONE)
                    val more = context.getString(R.string.widget_more_budgets, slots.more)
                    text(R.id.widget_slot_figure, more, WidgetType.BODY, palette.quietInk)
                    setOnClickPendingIntent(R.id.widget_slot, openBudgets())
                },
            )
        }
    }

    private fun RemoteViews.slotFrame(width: Float, first: Boolean) {
        setViewLayoutWidth(R.id.widget_slot, width, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutMargin(
            R.id.widget_slot,
            RemoteViews.MARGIN_START,
            if (first) 0f else RingFit.SlotGap,
            TypedValue.COMPLEX_UNIT_DIP,
        )
    }

    private fun slot(slot: BudgetSlot, width: Float, names: Boolean, first: Boolean) =
        RemoteViews(context.packageName, R.layout.widget_budget_slot).apply {
            slotFrame(width, first)
            val glyph = CategoryIconBitmaps.glyph(slot.icon, context.px(RingFit.SlotIcon))
            setImageViewBitmap(R.id.widget_slot_icon, glyph)
            setColorInt(R.id.widget_slot_icon, "setColorFilter", palette.ink.light, palette.ink.dark)
            // With no line for its name, an over budget says so in its figure.
            val figure = if (slot.over && !names) words.starting(words.figureOf(slot.budget)) else slot.figure
            val sp = RingFit.slotFigureSp(width, measure.em(figure, TextWeight.MEDIUM), scale)
            text(R.id.widget_slot_figure, figure, sp, if (slot.over) palette.over else palette.ink)
            text(
                R.id.widget_slot_label,
                slot.label.takeIf { names },
                WidgetType.LABEL,
                if (slot.over) palette.over else palette.quietInk,
            )
            val bar = pair(slot.ink) { painter.bar(width, if (slot.over) 1f else slot.budget.fraction, slot.mark, it) }
            setImage(R.id.widget_slot_bar, bar.first, bar.second)
            setContentDescription(R.id.widget_slot, slot.description)
            setOnClickPendingIntent(R.id.widget_slot, tap(slot.budget))
        }

    private fun figureInk(card: RingCard): WidgetColor = if (card.figureOver) palette.over else palette.ink

    private fun RemoteViews.ring(side: Float, art: RingArt) {
        setViewVisibility(R.id.widget_ring, if (side > 0f) View.VISIBLE else View.GONE)
        if (side <= 0f) return
        setViewLayoutWidth(R.id.widget_ring, side, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutHeight(R.id.widget_ring, side, TypedValue.COMPLEX_UNIT_DIP)
        val (day, night) = pair(art.ink) { painter.ring(side, art, it) }
        setImage(R.id.widget_ring, day, night)
    }

    /** [paint] in the day's inks and, only where they differ, in the night's. */
    private fun pair(fill: FillInk, paint: (ArtInks) -> Bitmap): Pair<Bitmap, Bitmap?> {
        val color = when (fill) {
            FillInk.ACCENT -> palette.accent
            FillInk.ATTENTION -> palette.attention
            FillInk.OVER -> palette.over
        }
        val day = ArtInks(color.light, palette.track.light, palette.ink.light, palette.over.light)
        val night = ArtInks(color.dark, palette.track.dark, palette.ink.dark, palette.over.dark)
        return paint(day) to if (night == day) null else paint(night)
    }

    // ---- «In words» ----

    private fun wordsCard(card: WordsCard): RemoteViews {
        val row = size.height < RingFit.TallMinHeight
        // A row has two or three lines for its far edge: the rate alone, and the next charge.
        val sentences = if (row) card.sentences.takeLast(1) else card.sentences
        val plan = WordsFit.plan(
            WordsSpec(
                width = size.width,
                height = size.height,
                fontScale = scale,
                heroEm = measure.em(card.figure, TextWeight.BOLD),
                eyebrowEms = card.eyebrows.map { measure.em(it, TextWeight.REGULAR) },
                sentenceEms = sentences.map { measure.em(it, TextWeight.MEDIUM) },
                sentenceTwoLineEms = sentences.map { measure.twoLineEm(it, TextWeight.MEDIUM) },
                factEm = card.fact?.let { measure.em(it, TextWeight.REGULAR) } ?: 0f,
                factTwoLineEm = card.fact?.let { measure.twoLineEm(it, TextWeight.REGULAR) } ?: 0f,
                charges = card.charges.size,
            ),
        )
        val figureInk = if (card.figureOver) palette.over else palette.ink
        val sentence = sentences.getOrNull(plan.sentence)
        val layout = if (row) R.layout.widget_words_row else R.layout.widget_words_tall
        return card(layout) {
            text(R.id.widget_words_eyebrow, card.eyebrows.getOrNull(plan.eyebrow), plan.eyebrowSp, palette.quietInk)
            text(R.id.widget_words_figure, card.figure, plan.heroSp, figureInk)
            text(R.id.widget_words_fact, card.fact.takeIf { plan.factLines > 0 }, WidgetType.BODY, palette.quietInk)
            setInt(R.id.widget_words_fact, "setMaxLines", plan.factLines.coerceAtLeast(1))
            val beside = plan.form == WordsForm.TABLE && plan.farWidth > 0f
            text(R.id.widget_words_sentence, sentence.takeUnless { beside }, WidgetType.BODY, palette.ink)
            setInt(R.id.widget_words_sentence, "setMaxLines", plan.sentenceLines.coerceAtLeast(1))
            if (row) {
                val far = plan.form == WordsForm.ROW
                setViewVisibility(R.id.widget_words_far, if (far) View.VISIBLE else View.GONE)
                setViewLayoutWidth(R.id.widget_words_far, plan.farWidth, TypedValue.COMPLEX_UNIT_DIP)
            } else {
                text(R.id.widget_words_beside, sentence.takeIf { beside }, WidgetType.BODY, palette.ink)
                setInt(R.id.widget_words_beside, "setMaxLines", plan.sentenceLines.coerceAtLeast(1))
                setViewLayoutWidth(R.id.widget_words_beside, plan.farWidth, TypedValue.COMPLEX_UNIT_DIP)
                // Its last line on the figure's baseline: a large line keeps more room under its own.
                val lift = (plan.heroSp - WidgetType.BODY) * DescentEm * scale
                setViewPadding(R.id.widget_words_beside, 0, 0, 0, context.px(lift))
                table(card.charges.take(plan.rows))
            }
            setContentDescription(R.id.widget_root, card.description)
            setOnClickPendingIntent(R.id.widget_root, tap(null))
        }
    }

    private fun RemoteViews.table(charges: List<ChargeLine>) {
        val table = charges.isNotEmpty()
        setViewVisibility(R.id.widget_words_spring_top, if (table) View.GONE else View.VISIBLE)
        setViewVisibility(R.id.widget_words_spring_foot, if (table) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_words_table, if (table) View.VISIBLE else View.GONE)
        removeAllViews(R.id.widget_words_table)
        if (!table) return
        val column = charges.maxOf { widthOf(measure.em(it.day, TextWeight.REGULAR), WidgetType.BODY, scale) } + DayGap
        charges.forEach { charge ->
            addView(
                R.id.widget_words_table,
                RemoteViews(context.packageName, R.layout.widget_words_charge).apply {
                    setViewLayoutWidth(R.id.widget_charge_day, column, TypedValue.COMPLEX_UNIT_DIP)
                    text(R.id.widget_charge_day, charge.day, WidgetType.BODY, palette.quietInk)
                    text(R.id.widget_charge_name, charge.name, WidgetType.BODY, palette.ink)
                    text(R.id.widget_charge_amount, charge.amount.ifEmpty { null }, WidgetType.BODY, palette.ink)
                },
            )
        }
    }

    // ---- A card with nothing to show yet ----

    private fun message(@StringRes message: Int, tap: PendingIntent) = card(R.layout.widget_message) {
        val tall = size.height >= RingFit.TallMinHeight
        val side = if (size.width < RingFit.CellMaxWidth) RingFit.CellPadding else RingFit.Padding
        val edge = if (tall) RingFit.Padding else RingFit.PaddingSnug
        setViewPadding(R.id.widget_content, context.px(side), context.px(edge), context.px(side), context.px(edge))
        setViewVisibility(R.id.widget_message_mark, if (tall) View.VISIBLE else View.GONE)
        if (tall) {
            setImageViewBitmap(
                R.id.widget_message_mark,
                CategoryIconBitmaps.appMark(context, R.drawable.ic_app_mark, context.px(MarkSize)),
            )
        }
        val words = context.getString(message)
        val room = size.height - edge * 2 - if (tall) MarkSize + MarkGap else 0f
        val width = size.width - side * 2
        val word = measure.ems(words, TextWeight.MEDIUM).last()
        // As large as it is read whole: on one cell a sentence is small rather than cut.
        val sp = MessageSizes.firstOrNull { sp ->
            widthOf(word, sp, scale) <= width &&
                linesHeight(sp, measure.lines(words, width, TextWeight.MEDIUM, sp), scale) <= room
        } ?: MessageSizes.last()
        text(R.id.widget_message_text, words, sp, palette.ink)
        setOnClickPendingIntent(R.id.widget_root, tap)
    }

    // ---- Shared ----

    private fun card(layout: Int, bind: RemoteViews.() -> Unit): RemoteViews =
        RemoteViews(context.packageName, layout).apply {
            paintCardGround(context, palette, size, grounds)
            bind()
        }

    /** Shows [text] at [sp] in [color], or hides the view: a card is repainted onto the views it left. */
    private fun RemoteViews.text(id: Int, text: String?, sp: Float, color: WidgetColor) {
        setViewVisibility(id, if (text == null) View.GONE else View.VISIBLE)
        if (text == null) return
        setTextViewText(id, text)
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sp)
        setColorInt(id, "setTextColor", color.light, color.dark)
    }

    private fun Context.px(dp: Float): Int = (dp * resources.displayMetrics.density).toInt()

    // ---- Doors ----

    /** What touching the card, or one of its budgets, does: the reader's choice. */
    private fun tap(budget: CardBudget?): PendingIntent = when (config.tap) {
        WidgetTap.ADD_EXPENSE -> addExpense(budget?.categoryId)
        WidgetTap.OPEN_APP -> if (budget != null) openBudgets() else openApp()
    }

    private fun openApp(): PendingIntent = activity(app(), "app")

    private fun openBudgets(): PendingIntent = activity(app().setAction(MainActivity.ACTION_OPEN_BUDGETS), "budgets")

    /** This widget's own settings: where another budget is chosen when its own is gone. */
    private fun openSettings(): PendingIntent =
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            openBudgets()
        } else {
            val settings = Intent(context, WidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            activity(settings, "settings/$appWidgetId")
        }

    private fun app(): Intent = Intent(context, MainActivity::class.java).addFlags(
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
    )

    /** The keypad over the home screen, on [categoryId] when the budget touched is a category's. */
    private fun addExpense(categoryId: Long?): PendingIntent = activity(
        QuickEntryActivity.intent(context, TransactionType.EXPENSE, categoryId),
        "expense/${categoryId ?: "any"}",
    )

    /** The door's address tells it from the others: extras alone do not tell two pending intents apart. */
    private fun activity(intent: Intent, door: String): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        intent.setData("saldo://widget/$door".toUri()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        /** `ViewGroup.LayoutParams.MATCH_PARENT`, as the float a `RemoteViews` takes. */
        const val MatchParent = -1f
        const val MarkSize = 36f
        const val MarkGap = 8f
        val MessageSizes = listOf(WidgetType.BODY, 14f, WidgetType.LABEL, 12f, WidgetType.CAPTION, 10f, 9f)

        /** The air between a charge's day and its name. */
        const val DayGap = 6f

        /** What a line box keeps under its baseline, in ems of the system face. */
        const val DescentEm = 0.271f
    }
}
