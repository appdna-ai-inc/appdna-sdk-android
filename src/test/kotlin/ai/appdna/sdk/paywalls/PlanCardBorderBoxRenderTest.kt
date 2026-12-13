package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A plan card's border sits OUTSIDE its card_padding, as the console's border-box card draws it: border + card_padding +
 * content + card_padding + border, 2 on the selected card and 1 on the others. Measured through the real `PaywallScreen`
 * as the card's own bounds (its radio-button node). Two plans with the same one-line content, so the selected card is
 * exactly 2 dp taller than the unselected one (2+2 vs 1+1). RED before: the border was drawn inside the padding, so both
 * cards were the same height. THE CONTROL: 8 more card_padding makes a card 16 taller, so the harness sees the box.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PlanCardBorderBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    /** The paywall on screen; a test that reads two configs swaps it here (a compose rule takes one setContent). */
    private val shown = androidx.compose.runtime.mutableStateOf<PaywallConfig?>(null)

    private val radio = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    private fun heights(display: String, padding: Int, extra: Map<String, Any> = emptyMap()): Pair<Float, Float> {
        val plans = listOf(
            mapOf("id" to "a", "product_id" to "app.synthetic.a", "label" to "Alpha", "price_display" to "\$5", "use_store_price" to false, "is_default" to true),
            mapOf("id" to "b", "product_id" to "app.synthetic.b", "label" to "Bravo", "price_display" to "\$5", "use_store_price" to false, "is_default" to false),
        )
        val doc = mapOf<String, Any>("id" to "pw_bb", "name" to "bb", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans, "plan_display_style" to display,
                "card_padding" to padding, "selected_border_color" to "#00AA00", "unselected_border_color" to "#00AA00") + extra)),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_bb", doc) ?: error("no parse")
        val first = shown.value == null
        shown.value = cfg
        if (first) {
            compose.mainClock.autoAdvance = false
            compose.setContent {
                val c = shown.value
                if (c != null) androidx.compose.runtime.key(c) { PaywallScreen(config = c, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        fun h(name: String) = compose.onNode(radio and hasText(name, substring = true)).getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
        return h("Alpha") to h("Bravo")
    }

    @Test fun theSelectedCardsBorderIsOutsideItsPadding() {
        val (sel, unsel) = heights("vertical_stack", 12)
        println("[bb] vertical_stack selected $sel unselected $unsel")
        assertEquals("selected (2 + 2) minus unselected (1 + 1)", 2f, sel - unsel, 0.6f)
    }

    @Test fun controlPaddingGrowsTheCard() {
        val (a, _) = heights("vertical_stack", 12)
        val (b, _) = heights("vertical_stack", 20)
        assertEquals("8 more padding on both sides", 16f, b - a, 0.6f)
    }

    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/plan-border/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    /** The top border of each plan card in dp (mdpi), read down the middle of the page: a card gives two runs, top and bottom. */
    private fun topEdges(): List<Int> {
        val b = frame()
        val runs = mutableListOf<Int>()
        var n = 0
        for (y in 0 until b.height) {
            if (b.getPixel(b.width / 2, y) and 0xFFFFFF == 0x00AA00) n++ else if (n > 0) { runs += n; n = 0 }
        }
        check(runs.size >= 3) { "harness: two cards are drawn, got $runs" }
        return listOf(runs[0], runs[2])
    }

    private fun show(display: String, extra: Map<String, Any>): List<Int> { runCatching { heights(display, 12, extra) }; return topEdges() }

    /** `selected_border_width` / `unselected_border_width`: drawn at the authored width on both cards, outside the padding. */
    @Test fun authoredWidthsAreDrawnOutsideThePadding() {
        val authored = mapOf("selected_border_width" to 5, "unselected_border_width" to 3)
        for (display in listOf("vertical_stack", "radio_list")) {
            val unset = show(display, emptyMap())
            val set = show(display, authored)
            println("[plan-border] $display unset=$unset set=$set")
            assertEquals("CONTROL $display: 2 selected, 1 not", listOf(2, 1), unset)
            assertEquals("$display: the authored widths", listOf(5, 3), set)
        }
        val (a0, b0) = heights("vertical_stack", 12)
        val (a1, b1) = heights("vertical_stack", 12, authored)
        assertEquals("3 more on both sides", 6f, a1 - a0, 0.6f)
        assertEquals("2 more on both sides", 4f, b1 - b0, 0.6f)
    }
}
