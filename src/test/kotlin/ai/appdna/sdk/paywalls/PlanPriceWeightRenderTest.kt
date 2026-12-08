package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * a plan's own price weight (`price_font_weight`) on its `vertical_stack` card, RENDERED through the real
 * `PaywallScreen`: the weight each price is LAID OUT with, read from its text layout (the host font's widths barely
 * move with weight, so a width could not tell regular from semibold). Each check runs its CONTROL — the same paywall without the key — in the same test, on the inline
 * price and on `price_layout: trailing_stacked`. The rule is pinned by the shared fixture `paywall_purchase_elements`
 * (`plan_price_weight`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanPriceWeightRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(layout: String?, aExtra: Map<String, Any>, bExtra: Map<String, Any>) {
        val plans = listOf(
            mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$12.75/mo", "use_store_price" to false, "is_default" to false) + aExtra,
            mapOf("id" to "b", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$12.75/mo ", "use_store_price" to false, "is_default" to true) + bExtra,
        )
        val data = mutableMapOf<String, Any>("plans" to plans, "plan_display_style" to "vertical_stack")
        if (layout != null) data["price_layout"] = layout
        val style = mapOf("elements" to mapOf("price" to mapOf("text_style" to mapOf("font_size" to 16, "font_weight" to 600))))
        val doc = mapOf<String, Any>("id" to "pw_price_weight", "name" to "Price weight",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to data, "style" to style)), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_price_weight", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    /** The weight plan A's and plan B's prices are laid out with (the two texts differ by a trailing space only). */
    private fun weights(): Pair<FontWeight?, FontWeight?> {
        fun w(t: String): FontWeight? {
            val nodes = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("one node drawing '$t'", 1, nodes.size)
            val out = mutableListOf<TextLayoutResult>()
            nodes.first().config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            return out.first().layoutInput.style.fontWeight
        }
        return w("\$12.75/mo") to w("\$12.75/mo ")
    }

    private fun check(layout: String?) {
        render(layout, emptyMap(), emptyMap())
        assertEquals("[$layout] CONTROL: the section's 600", FontWeight(600) to FontWeight(600), weights())
        render(layout, mapOf("price_font_weight" to "regular"), mapOf("price_font_weight" to "bold"))
        assertEquals("[$layout] each plan at its own weight", FontWeight(400) to FontWeight(700), weights())
    }

    @Test fun `price_font_weight draws each plan's price at its own weight, inline`() = check(null)

    @Test fun `price_font_weight draws each plan's price at its own weight, trailing_stacked`() = check("trailing_stacked")

    @Test fun `planPriceWeight maps the four names in any case and ignores anything else`() {
        val p = PaywallConfigParser.parsePlanForTest(mapOf("id" to "a", "product_id" to "a", "label" to "A", "price_display" to "\$1"))
        assertNull(PaywallPurchaseElements.planPriceWeight(p))
        assertNull(PaywallPurchaseElements.planPriceWeight(p.copy(price_font_weight = "heavy")))
        assertEquals(400, PaywallPurchaseElements.planPriceWeight(p.copy(price_font_weight = "Regular")))
        assertEquals(700, PaywallPurchaseElements.planPriceWeight(p.copy(price_font_weight = "bold")))
    }
}
