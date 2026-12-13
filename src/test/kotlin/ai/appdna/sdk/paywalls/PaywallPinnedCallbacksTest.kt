package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A section does the same thing wherever it sits: a one-tap `product_as_cta` plan buys and a promo code reaches the host
 * when the section is pinned to the bottom zone, or sits in the pitch pane of a wide window. Each case has a control with
 * the same section in the scrolling body. Through the real `PaywallScreen`. Synthetic products and copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallPinnedCallbacksTest {
    @get:Rule val compose = createComposeRule()
    private val bought = mutableListOf<String>()
    private val submitted = mutableListOf<String>()

    private fun plans(zone: String?, style: String? = null): Map<String, Any?> = mapOf("id" to "p", "type" to "plans", "zone" to zone, "data" to mapOf(
        "plan_display_style" to style,
        "plans" to listOf(
            mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99", "use_store_price" to false, "features" to listOf("Basics")),
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "use_store_price" to false, "is_default" to true, "features" to listOf("Extras")),
        )))

    private fun promo(zone: String?) = mapOf("id" to "pr", "type" to "promo_input", "zone" to zone,
        "data" to mapOf("placeholder" to "Promo code", "button_text" to "Apply", "success_text" to "Code applied!", "error_text" to "Invalid code"))

    private fun show(vararg sections: Map<String, Any?>, wide: Boolean = false) {
        val doc = mapOf<String, Any>("id" to "pw_cb", "name" to "Callbacks", "layout" to mapOf("type" to "stack"),
            "sections" to sections.map { s -> s.filterValues { it != null } }, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_cb", doc) ?: error("paywall did not parse")
        compose.setContent {
            Box(if (wide) Modifier.size(900.dp, 640.dp) else Modifier) {
                PaywallScreen(config = cfg, onPlanSelected = { p, _ -> bought += p.id }, onRestore = {}, onDismiss = {},
                    onPromoCodeSubmit = { code, done -> submitted += code; done(true) })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private val cta = mapOf("id" to "c", "type" to "cta", "data" to mapOf<String, Any>())
    private val header = mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Pitch"))

    private fun tapPlan(zone: String?) {
        show(header, plans(zone, "product_as_cta"), cta)
        compose.onAllNodesWithText("Monthly", substring = true, useUnmergedTree = true)[0].performClick()
        compose.waitForIdle()
    }

    private fun applyCode() {
        compose.onNode(hasSetTextAction()).performTextInput("SYNTH10")
        compose.onNodeWithText("Apply").performClick()
        compose.waitForIdle()
        assertEquals("the code reached the host", listOf("SYNTH10"), submitted)
        compose.onNodeWithText("Code applied!").assertExists()
    }

    @Test fun `a one-tap plan pinned to the bottom zone buys`() { tapPlan("bottom"); assertEquals(listOf("m"), bought) }

    @Test fun `control - the same one-tap plan in the body buys`() { tapPlan(null); assertEquals(listOf("m"), bought) }

    @Test fun `a promo code in a section pinned to the bottom zone reaches the host`() { show(header, plans(null), promo("bottom"), cta); applyCode() }

    @Test fun `control - the same promo code in the body reaches the host`() { show(header, promo(null), plans(null), cta); applyCode() }

    private val bound = mapOf("id" to "f", "type" to "features", "data" to mapOf("features" to listOf("Basics", "Extras"), "plan_filter" to "included"))

    private fun assertOnlyTheSelectedPlansRow() {
        compose.onAllNodesWithText("Extras", useUnmergedTree = true).also { assertEquals(1, it.fetchSemanticsNodes().size) }
        compose.onAllNodesWithText("Basics", useUnmergedTree = true).also { assertEquals(0, it.fetchSemanticsNodes().size) }
    }

    @Test @Config(sdk = [34], qualifiers = "w900dp-h700dp-land-mdpi")
    fun `a promo code in the pitch pane of a wide window reaches the host`() {
        show(header, promo(null), plans(null), cta, wide = true)
        compose.onNode(androidx.compose.ui.test.hasTestTag("appdna_split_lead")).assertExists()
        applyCode()
    }

    @Test @Config(sdk = [34], qualifiers = "w900dp-h700dp-land-mdpi")
    fun `a plan-bound features list in the pitch pane follows the selected plan`() {
        show(header, bound, plans(null), cta, wide = true)
        compose.onNode(androidx.compose.ui.test.hasTestTag("appdna_split_lead")).assertExists()
        assertOnlyTheSelectedPlansRow()
    }

    @Test fun `control - the same features list on a phone follows the selected plan`() { show(header, bound, plans(null), cta); assertOnlyTheSelectedPlansRow() }
}
