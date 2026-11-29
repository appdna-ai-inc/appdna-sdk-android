package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2388 — A PRICE NEVER BREAKS INSIDE THE NUMBER, on Android too.
 *
 * iOS drew "$14.9 /month" with a stray "9" on the next line in a narrow side-by-side plan card:
 * its price and period sat in a bare HStack that compressed both. Android's renderer is different
 * code (Rule 8), so this measures it rather than assuming: the REAL `PaywallSectionView` over a
 * plans section on a narrow (320dp) screen, with long localised prices, in every plan-card layout
 * that puts plans side by side, and reads each price's laid-out LINE COUNT back.
 *
 * NATIVE graphics, so the text is measured with real glyph widths, not Robolectric's stub.
 * The control draws a price in a box too narrow for it and requires the harness to see 2+ lines.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h700dp-xhdpi")
class PlanPriceWrapTest {

    @get:Rule
    val compose = createComposeRule()

    private fun paywallMap(style: String, price: String): Map<String, Any> = mapOf(
        "id" to "pw_price_wrap",
        "name" to "Price wrap",
        "layout" to mapOf(
            "type" to "stack",
            "sections" to listOf(
                mapOf(
                    "id" to "sec_plans",
                    "type" to "plans",
                    "config" to mapOf(
                        "plan_display_style" to style,
                        "card_height" to 100,
                        "plans" to listOf(
                            mapOf(
                                "id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly",
                                "price_display" to price, "period" to "/month", "is_default" to true, "sort_order" to 0,
                            ),
                            mapOf(
                                "id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual",
                                "price_display" to "$79.99", "period" to "/year", "is_default" to false, "sort_order" to 1,
                            ),
                        ),
                    ),
                ),
            ),
        ),
    )

    private fun lines(text: String): Int {
        val out = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!(out)
        return out.first().lineCount
    }

    private val case = androidx.compose.runtime.mutableStateOf("grid" to "$14.99")

    private fun render(style: String, price: String, first: Boolean) {
        case.value = style to price
        if (first) {
            compose.setContent {
                val (st, pr) = case.value
                val config = PaywallConfigParser.parseSinglePaywall("pw_price_wrap", paywallMap(st, pr))
                    ?: error("paywall did not parse")
                val section = config.sections.first { it.type == "plans" }
                androidx.compose.runtime.key(st, pr) {
                    Column {
                        PaywallSectionView(
                            section = section,
                            config = config,
                            selectedPlanId = "m",
                            isPurchasing = false,
                            onPlanSelect = {},
                            onCTATap = {},
                            onRestore = {},
                            loc = { _, fallback -> fallback },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `THE CONTROL - a price in a box too narrow for it is seen on more than one line`() {
        compose.setContent { Box(Modifier.width(30.dp)) { Text("R$ 1.249,90") } }
        compose.waitForIdle()
        val n = lines("R$ 1.249,90")
        println("[price-wrap] android control lines=$n")
        assert(n >= 2) { "the control must wrap, or a count of 1 below proves nothing (got $n)" }
    }

    @Test
    fun `a long price stays on one line in every side-by-side plan layout`() {
        var first = true
        for (style in listOf("grid", "horizontal_scroll")) {
            for (price in listOf("$14.99", "CHF 149.90", "R$ 1.249,90", "14,99 €")) {
                render(style, price, first)
                first = false
                val price1 = lines(price)
                val period1 = lines("/month")
                println("[price-wrap] android style=$style price=$price priceLines=$price1 periodLines=$period1")
                assertEquals("$style: $price wrapped inside the number", 1, price1)
                assertEquals("$style: the period beside $price wrapped inside the word", 1, period1)
            }
        }
    }
}
