package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2811 — a plan's own name type (`label_color`, `label_font_size`, `label_font_weight`) on its `vertical_stack` card,
 * RENDERED through the real `PaywallScreen`: each name's laid-out height (xhdpi, 2 px per dp). Each check runs its
 * CONTROL — the same paywall without the keys — in the same test. iOS `PlanLabelTypeRenderTests` is the same; the rule
 * is pinned by the shared fixture `paywall_purchase_elements` (`plan_label`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanLabelTypeRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(yearlyExtra: Map<String, Any>) {
        val plans = listOf(
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Yearly", "price_display" to "\$4.00", "use_store_price" to false, "is_default" to true) + yearlyExtra,
            mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.00", "use_store_price" to false, "is_default" to false),
        )
        val data = mapOf<String, Any>("plans" to plans, "plan_display_style" to "vertical_stack")
        val doc = mapOf<String, Any>("id" to "pw_plan_label", "name" to "Plan label",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to data)), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_plan_label", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun nameHeights(): List<Float> =
        compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_PLAN_NAME, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.height }

    @Test fun `label_font_size draws the plan's name larger than the other plan's`() {
        render(emptyMap())
        val control = nameHeights()
        assertEquals("CONTROL: two plan names", 2, control.size)
        assertEquals("CONTROL: both names one size: $control", control[0], control[1], 1f)
        render(mapOf("label_font_size" to 30, "label_font_weight" to "bold", "label_color" to "#7C3C70"))
        val sized = nameHeights()
        assertTrue("a 30sp name is taller than the 16sp one beside it: $sized", sized[0] > sized[1] * 1.5f)
        assertEquals("the other plan is unchanged: $sized vs $control", control[1], sized[1], 1f)
    }

    @Test fun `planLabelLook clamps, ignores an unknown weight and is null when unset`() {
        val p = PaywallConfigParser.parsePlanForTest(mapOf("id" to "a", "product_id" to "a", "label" to "A", "price_display" to "\$1"))
        assertNull(PaywallPurchaseElements.planLabelLook(p))
        assertNull(PaywallPurchaseElements.planLabelLook(p.copy(label_font_weight = "heavy")))
        assertEquals(PaywallPurchaseElements.PlanLabelLook("#555555", 48f, 500),
            PaywallPurchaseElements.planLabelLook(p.copy(label_color = " #555555 ", label_font_size = 99f, label_font_weight = "Medium")))
    }
}
