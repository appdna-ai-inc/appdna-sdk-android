package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A header right under another header never draws its title on the one above, whatever margins the two carry.
 * Real `PaywallScreen`; the gap is the second title's top minus the first title's bottom (text boxes, so 0 or more means no
 * ink can touch). Four shapes, each with a short, a longer and a wrapping pair of titles (iOS `HeaderStackOverlapRenderTests`):
 * g1 a `-40` top margin cancelling the 40; g2 `-60` bottom over `52` top; g3 `-60` bottom over nothing (iPhone overlapped);
 * g4 no margins, `layout.spacing` `-60`. This side draws no `style.margin` yet, so g1-g3 are its spacing + 40 today;
 * the test is what keeps them clear once margins draw. CONTROLS: the harness reads both titles in order, and the lift does
 * not move a header under a non-header section (only its own 40 does). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class HeaderStackOverlapRenderTest {
    @get:Rule val compose = createComposeRule()
    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private val titles = listOf(
        "Plan ahead" to "Go further",
        "Plan your week ahead" to "Go much further now",
        "Plan your whole week ahead with every list in one place" to "Go much further with every list and every note together",
    )

    private class Shape(val spacing: Int, val padding: Int, val h1: Map<String, Int>?, val h2: Map<String, Int>?)
    private val shapes = linkedMapOf(
        "g1" to Shape(16, 20, mapOf("top" to 32, "bottom" to 0, "left" to 20, "right" to 20), mapOf("top" to -40, "bottom" to 0, "left" to 20, "right" to 20)),
        "g2" to Shape(16, 20, mapOf("top" to 0, "bottom" to -60, "left" to 0, "right" to 0), mapOf("top" to 52, "bottom" to 0, "left" to 0, "right" to 0)),
        "g3" to Shape(24, 32, mapOf("top" to 0, "bottom" to -60, "left" to 0, "right" to 0), mapOf("top" to 0, "bottom" to 52, "left" to 0)),
        "g4" to Shape(-60, 20, null, null),
    )

    private fun gap(shape: Shape, t: Pair<String, String>, firstType: String = "header", secondTopInset: Int? = null): Float {
        fun section(id: String, type: String, config: Map<String, Any>, margin: Map<String, Int>?) =
            mapOf("id" to id, "type" to type, "config" to config) + (margin?.let { mapOf("style" to mapOf("margin" to it)) } ?: emptyMap())
        val first = if (firstType == "header") section("h1", "header", mapOf("title" to t.first,
            "title_style" to mapOf("alignment" to "center", "font_size" to 28, "font_weight" to 700, "color" to "#D00000")), shape.h1)
        else section("h1", "legal", mapOf("text" to t.first), shape.h1)
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "layout" to mapOf("type" to "stack", "spacing" to shape.spacing, "padding" to shape.padding,
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(
                    first,
                    section("h2", "header", mapOf("title" to t.second,
                        "title_style" to mapOf("alignment" to "center", "font_size" to 32, "font_weight" to 700, "color" to "#0000D0"),
                        "subtitle" to "Keep every list and note together in one place") + (secondTopInset?.let { mapOf("top_inset" to it) } ?: emptyMap()), shape.h2),
                    mapOf("id" to "f", "type" to "features", "config" to mapOf("items" to listOf(mapOf("title" to "First row")))),
                    mapOf("id" to "c", "type" to "cta", "config" to emptyMap<String, Any>()),
                )),
            "plans" to listOf(mapOf("id" to "a", "product_id" to "app.synthetic.a", "label" to "Yearly", "price_display" to "$10/year", "is_default" to true, "sort_order" to 0)),
            "cta" to mapOf("text" to "Continue"), "dismiss" to mapOf("type" to "x_button", "allowed" to true))) ?: error("paywall did not parse")
        val st = current
        if (st == null) {
            val state = androidx.compose.runtime.mutableStateOf<PaywallConfig?>(config); current = state
            compose.setContent { state.value?.let { c -> androidx.compose.runtime.key(c) { PaywallScreen(config = c, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } } }
        } else st.value = config
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val a = compose.onNodeWithText(t.first, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText(t.second, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("CONTROL: the harness reads both titles in order", b.top.value > a.top.value)
        return b.top.value - a.bottom.value
    }

    @Test fun `no header title draws on the header above, in any shape or length`() {
        val failures = mutableListOf<String>()
        for ((name, shape) in shapes) for ((n, t) in titles.withIndex()) {
            val g = gap(shape, t)
            println("[header-stack] android $name t$n gap=$g")
            if (g < 0f) failures += "$name t$n: $g"
        }
        assertTrue("text on text (gap below 0): $failures", failures.isEmpty())
    }

    @Test fun `control - a header under a non-header section is not lifted`() {
        // A legal line with an `-8` bottom margin over a header: the lift is header-on-header only, so the second header's 40 is
        // all that moves it (with a lift, a top_inset of 0 would be lifted back by the shortfall and the difference would shrink).
        // -8, not g3's -60: once margins draw, -60 would put the header above the line, which is a different defect.
        val shape = Shape(24, 32, mapOf("top" to 0, "bottom" to -8, "left" to 0, "right" to 0), mapOf("top" to 0, "bottom" to 52, "left" to 0))
        val withInset = gap(shape, titles[0], firstType = "legal")
        val noInset = gap(shape, titles[0], firstType = "legal", secondTopInset = 0)
        assertEquals(40f, withInset - noInset, 0.6f)
    }
}
