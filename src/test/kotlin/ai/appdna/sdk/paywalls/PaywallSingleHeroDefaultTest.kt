package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2887: a `single_hero` plans section heroes the authored DEFAULT plan, as iOS (`PaywallRenderer` single_hero) and the
 * console preview do; the other plans wait under "More options" in their order. Android heroed the first plan. Through
 * the real `PaywallScreen`, synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PaywallSingleHeroDefaultTest {
    @get:Rule val compose = createComposeRule()

    private fun show(defaultId: String?) {
        val plan = { id: String, label: String -> mapOf<String, Any>("id" to id, "product_id" to "app.synthetic.$id", "label" to label,
            "price_display" to "\$9", "use_store_price" to false, "is_default" to (id == defaultId)) }
        val plans = mapOf("id" to "p", "type" to "plans", "config" to mapOf("plan_display_style" to "single_hero",
            "plans" to listOf(plan("m", "Synthetic Monthly"), plan("y", "Synthetic Annual"), plan("w", "Synthetic Weekly"))))
        val doc = mapOf<String, Any>("id" to "pw_hero", "name" to "Hero", "layout" to mapOf("type" to "stack"),
            "sections" to listOf(plans, mapOf("id" to "c", "type" to "cta", "config" to mapOf<String, Any>())), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_hero", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    private fun shown(label: String) = compose.onAllNodesWithText(label, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun `the default plan is the hero and the others wait`() {
        show(defaultId = "y")
        assertEquals("hero", true, shown("Synthetic Annual") > 0)
        assertEquals("first plan hidden until More options", 0, shown("Synthetic Monthly"))
        assertEquals(0, shown("Synthetic Weekly"))
    }

    @Test fun `More options shows every other plan`() {
        show(defaultId = "y")
        compose.onNodeWithText("More options").performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        assertEquals(true, shown("Synthetic Monthly") > 0)
        assertEquals(true, shown("Synthetic Weekly") > 0)
        assertEquals("the hero is drawn once", 1, shown("Synthetic Annual").coerceAtMost(1))
    }

    @Test fun `control - with no default the first plan is the hero`() {
        show(defaultId = null)
        assertEquals(true, shown("Synthetic Monthly") > 0)
        assertEquals(0, shown("Synthetic Annual"))
    }
}
