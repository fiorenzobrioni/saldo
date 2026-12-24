package com.callbackdev.saldo.screenshots

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.printToString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.callbackdev.saldo.R
import com.callbackdev.saldo.core.common.prefs.ThemePreferences
import com.callbackdev.saldo.core.designsystem.theme.SaldoTheme
import com.callbackdev.saldo.core.designsystem.theme.WidgetCardColor
import com.callbackdev.saldo.core.designsystem.theme.WidgetFinish
import com.callbackdev.saldo.core.domain.model.TransactionType
import com.callbackdev.saldo.core.domain.repository.CategoryRepository
import com.callbackdev.saldo.feature.guide.GuideScreen
import com.callbackdev.saldo.feature.rates.ExchangeRatesScreen
import com.callbackdev.saldo.feature.recurring.RecurrencesScreen
import com.callbackdev.saldo.feature.widget.CardRenderer
import com.callbackdev.saldo.feature.widget.QuickEntryRoute
import com.callbackdev.saldo.feature.widget.QuickEntrySheet
import com.callbackdev.saldo.feature.widget.QuickEntryViewModel
import com.callbackdev.saldo.feature.widget.SaldoWidgetKind
import com.callbackdev.saldo.feature.widget.WidgetConfig
import com.callbackdev.saldo.feature.widget.WidgetConfigScreen
import com.callbackdev.saldo.feature.widget.WidgetConfigUiState
import com.callbackdev.saldo.feature.widget.WidgetData
import com.callbackdev.saldo.feature.widget.WidgetDataLoader
import com.callbackdev.saldo.feature.widget.WidgetSize
import com.callbackdev.saldo.feature.widget.resolveWidgetTheme
import com.callbackdev.saldo.navigation.SaldoApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import java.io.File
import java.util.Currency
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The README's pictures (docs/screenshots), drawn from the real app on the
 * [SampleLedger]. Run with `./gradlew testDebugUnitTest -PupdateScreenshots`;
 * without the property Gradle leaves this class out and CI never runs it.
 *
 * The top-level tabs are reached the way a user reaches them, through the
 * bottom bar of [SaldoApp]; screens pushed on top of a tab are shown on their
 * own, as they appear with their back arrow.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = HiltTestApplication::class,
    qualifiers = "en-rGB-w393dp-h852dp-xhdpi",
)
class ReadmeScreenshots {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val registerActivity = RegisterHiltTestActivityRule()

    @get:Rule(order = 2)
    val compose = createAndroidComposeRule<HiltTestActivity>()

    @Inject
    lateinit var ledger: SampleLedger

    @Inject
    lateinit var widgetData: WidgetDataLoader

    @Inject
    lateinit var categories: CategoryRepository

    @Inject
    @ApplicationContext
    lateinit var context: Context

    private val output = System.getProperty("saldo.readmeScreenshots")

    @Before
    fun setUp() {
        assumeTrue("Run with -PupdateScreenshots", output != null)
        Locale.setDefault(Locale.UK)
        TimeZone.setDefault(TimeZone.getTimeZone(SampleLedger.ZONE))
        hilt.inject()
        runBlocking { ledger.seed() }
    }

    @Test
    fun dashboard() {
        showApp()
        save("dashboard")
    }

    @Test
    fun dashboardCards() {
        showApp()
        // Below the latest movements: the month comparison, the budgets, the
        // recurring movements, the savings goals.
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(DASHBOARD_CARDS_INDEX)
        quiet()
        save("dashboard-cards")
    }

    @Test
    fun dashboardDark() {
        showApp(dark = true)
        save("dashboard-dark")
    }

    @Test
    fun transactions() {
        showApp()
        openTab(R.string.nav_transactions)
        waitFor("Esselunga")
        save("transactions")
    }

    @Test
    fun stats() {
        showApp()
        openTab(R.string.nav_stats)
        quiet()
        save("stats")
    }

    @Test
    fun recurrences() {
        show {
            RecurrencesScreen(
                onNavigateBack = {},
                onNavigateToNewRule = {},
                onNavigateToEditRule = {},
                onNavigateToUpcoming = {},
                onNavigateToSuggestedRule = {},
            )
        }
        waitFor("Rent")
        save("recurrences")
    }

    @Test
    fun exchangeRates() {
        show { ExchangeRatesScreen(onNavigateBack = {}) }
        waitFor(Currency.getInstance("GBP").getDisplayName(Locale.UK))
        // A price seen abroad, typed on the converter's keypad, then the keypad
        // put away so the board shows.
        compose.onNode(hasContentDescription(context.getString(R.string.editor_amount))).performClick()
        quiet()
        pressKeys("5", "5")
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        quiet()
        save("exchange-rates")
    }

    @Test
    fun widgets() {
        val home = homeScreenWidgets()
        show(applyBackground = false) { HomeScreen(home) }
        quiet()
        save("widgets")
    }

    /** The guide, from the card at the top of Settings: its opening and the map of the four screens. */
    @Test
    fun guide() {
        show { GuideScreen(onNavigateBack = {}) }
        quiet()
        save("guide")
    }

    /**
     * «Budget»'s own settings, as the launcher's reconfigure flow opens them: the real card at the
     * top at the sizes it can be given, then which budget it is about and its background.
     */
    @Test
    fun widgetSettings() {
        val config = WidgetConfig.defaultFor(SaldoWidgetKind.BUDGET)
        val data = runBlocking { widgetData.load() }
        show {
            WidgetConfigScreen(
                state = WidgetConfigUiState(isLoading = false, config = config, data = data),
                kind = SaldoWidgetKind.BUDGET,
                theme = resolveWidgetTheme(context, ThemePreferences(), config),
                placed = null,
                onChange = {},
                onOpacityDrag = {},
                onOpacityDone = {},
                onReset = {},
                onDone = {},
            )
        }
        quiet()
        save("widget-settings")
    }

    /**
     * What a touch on a card about the dining budget opens: the quick-entry
     * sheet over the home screen, with an amount half typed on its keypad.
     */
    @Test
    fun quickEntry() {
        val home = homeScreenWidgets()
        val diningName = context.getString(R.string.seed_category_dining)
        val dining = runBlocking { categories.observeCategories().first().first { it.name == diningName } }
        val route = QuickEntryRoute(type = TransactionType.EXPENSE, categoryId = dining.id)
        show(applyBackground = false) {
            HomeScreen(home)
            QuickEntrySheet(
                viewModel = hiltViewModel<QuickEntryViewModel, QuickEntryViewModel.Factory>(
                    creationCallback = { factory -> factory.create(route) },
                ),
                onDismiss = {},
            )
        }
        waitFor(diningName)
        pressKeys("1", "2", ".", "5", "0")
        quiet()
        save("quick-entry")
    }

    /** Taps the app's amount keypad (the amount field above it shows the same digits). */
    private fun pressKeys(vararg keys: String) {
        val amountField = hasContentDescription(context.getString(R.string.editor_amount), substring = true)
        keys.forEach { key -> compose.onNode(hasText(key) and hasClickAction() and !amountField).performClick() }
    }

    private fun showApp(dark: Boolean = false) {
        show(dark = dark) { SaldoApp() }
        waitFor(context.getString(R.string.dashboard_balance_total))
    }

    private fun show(dark: Boolean = false, applyBackground: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            SaldoTheme(darkTheme = dark, applyBackground = applyBackground) { content() }
        }
    }

    private fun openTab(label: Int) {
        compose.onNode(hasText(context.getString(label)) and hasClickAction()).performClick()
        quiet()
    }

    /**
     * Waits for the screen to show the ledger: Room answers on its own
     * threads, so idle Compose is not yet a loaded screen. First [text], then
     * a few quiet rounds for the parts that load after it.
     */
    private fun waitFor(text: String) {
        try {
            compose.waitUntil(timeoutMillis = LOAD_TIMEOUT_MS) {
                compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: ComposeTimeoutException) {
            // What the screen shows instead, in the test report.
            println(compose.onRoot(useUnmergedTree = true).printToString())
            throw e
        }
        quiet()
    }

    /** A few idle rounds, for what Room delivers after the first frame. */
    private fun quiet() {
        repeat(QUIET_ROUNDS) {
            Thread.sleep(QUIET_ROUND_MS)
            compose.waitForIdle()
        }
    }

    /**
     * The cards as the launcher gets them, the real `RemoteViews` (ADR 61): «At a glance» on a row
     * and with the days of the month, «Budget» and «In words» side by side between them. The pair is
     * in two others of the seven colours and the rest on the default turquoise, one of them as
     * glass: the picture shows the choice as well as the cards.
     */
    private fun homeScreenWidgets(): List<List<PlacedCard>> {
        val data = runBlocking { widgetData.load() }
        val glass = WidgetFinish.GLASS
        return listOf(
            listOf(card(data, SaldoWidgetKind.GLANCE, WideCard, ROW_DP) { copy(finish = glass) }),
            listOf(
                card(data, SaldoWidgetKind.BUDGET, HalfCard, TALL_DP) { copy(cardColor = WidgetCardColor.OCHRE) },
                card(data, SaldoWidgetKind.WORDS, HalfCard, TALL_DP) { copy(cardColor = WidgetCardColor.BLUE) },
            ),
            listOf(card(data, SaldoWidgetKind.BUDGET, WideCard, TALL_DP)),
            listOf(card(data, SaldoWidgetKind.GLANCE, WideCard, TALL_DP) { copy(finish = glass) }),
        )
    }

    private fun card(
        data: WidgetData,
        kind: SaldoWidgetKind,
        width: Float,
        height: Float,
        change: WidgetConfig.() -> WidgetConfig = { this },
    ): PlacedCard {
        val config = WidgetConfig.defaultFor(kind).change()
        val palette = resolveWidgetTheme(context, ThemePreferences(), config).palette
        return PlacedCard(CardRenderer.render(context, kind, data, config, palette, WidgetSize(width, height)), height)
    }

    /**
     * Draws every window on screen, in stacking order: the activity, and any
     * sheet or dialog above it (a modal bottom sheet is a window of its own).
     * Drawn by hand rather than with `captureToImage()`, which waits for a
     * hardware frame that Robolectric never delivers to this activity.
     */
    private fun save(name: String) {
        compose.waitForIdle()
        val decor = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        windowRoots().forEach { root ->
            val location = IntArray(2).also(root::getLocationOnScreen)
            canvas.save()
            canvas.translate(location[0].toFloat(), location[1].toFloat())
            root.draw(canvas)
            canvas.restore()
        }
        val dir = File(checkNotNull(output)).apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The root views of the process's windows, bottom first (framework internals, test only). */
    private fun windowRoots(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal")
        val instance = global.getMethod("getInstance").invoke(null)
        val views = global.getDeclaredField("mViews").apply { isAccessible = true }.get(instance)
        return (views as List<*>).filterIsInstance<View>().filter { it.isShown }
    }

    private class PlacedCard(val views: RemoteViews, val heightDp: Float)

    /** A plain wallpaper with the cards placed on it, four cells wide. */
    @Composable
    private fun HomeScreen(rows: List<List<PlacedCard>>) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(WallpaperTop, WallpaperBottom)))
                .padding(horizontal = 16.dp, vertical = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            rows.forEach { cards ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    cards.forEach { Placed(it, Modifier.weight(1f)) }
                }
            }
        }
    }

    /**
     * Clipped here to the launcher's corner: a card clips a finished ground by its outline, which a
     * hardware canvas honours and the one these pictures are drawn on does not.
     */
    @Composable
    private fun Placed(card: PlacedCard, modifier: Modifier) {
        val corner = with(LocalDensity.current) {
            context.resources.getDimension(android.R.dimen.system_app_widget_background_radius).toDp()
        }
        AndroidView(
            factory = { context -> FrameLayout(context).apply { addView(card.views.apply(context, this)) } },
            modifier = modifier.height(card.heightDp.dp).clip(RoundedCornerShape(corner)),
        )
    }

    private companion object {
        const val DASHBOARD_CARDS_INDEX = 4
        const val LOAD_TIMEOUT_MS = 10_000L
        const val QUIET_ROUNDS = 5
        const val QUIET_ROUND_MS = 200L

        /** Four cells on this screen, and two: half the row less the gap; one row of a launcher, and two. */
        const val WideCard = 361f
        const val HalfCard = 172.5f
        const val ROW_DP = 85f
        const val TALL_DP = 189f
        val WallpaperTop = Color(0xFF1F4E5A)
        val WallpaperBottom = Color(0xFFD9895B)
    }
}
