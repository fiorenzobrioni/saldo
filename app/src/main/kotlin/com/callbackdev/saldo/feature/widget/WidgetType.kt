package com.callbackdev.saldo.feature.widget

/**
 * **The widgets' type scale** (13 Oct 2026, widget review, ADR 52): the sizes a
 * home-screen card prints in, by role, so a label or a message is the same size
 * on every card. Six steps, each a role:
 *
 * - [CAPTION]: read last (the days under the month's bars).
 * - [LABEL]: a label (a budget's name in a slot, the figure under a one-cell ring).
 * - [BODY]: the lines: a sentence, a fact, a name, the message of a card with
 *   nothing to show yet.
 * - [TITLE]: a figure where a hero has no room.
 * - [DISPLAY]: the figure of a one-row card.
 * - [HERO]: the figure of a tall one.
 *
 * A size the grant decides (a figure that grows with its card, a line that
 * gives a point before it is cut) is not a step. A `RemoteViews` layout cannot
 * read a Kotlin constant, so the steps the cards use are mirrored as
 * `@dimen/widget_type_*` (res/values/widget_type.xml), and every `textSize` of
 * a widget layout names one of them. `WidgetTypeTest` holds both: no literal
 * size in a layout, no dimen off its step.
 */
internal object WidgetType {
    const val CAPTION = 11f
    const val LABEL = 13f
    const val BODY = 16f
    const val TITLE = 22f
    const val DISPLAY = 30f
    const val HERO = 34f

    /** Every step, for the test that holds the cards to them. */
    val steps: Set<Float> = setOf(CAPTION, LABEL, BODY, TITLE, DISPLAY, HERO)
}
