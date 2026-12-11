package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A `segmented_toggle` through the real `PaywallScreen`: the selected segment draws no check mark (iOS's native picker
 * and the console draw none). The check sat before the selected name and pushed it aside, so selecting a segment moved
 * its name; without it the name stays where it is. Synthetic plans.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SegmentedToggleNoCheckMarkTest {
    @get:Rule val compose = createComposeRule()

    private fun render(extra: Map<String, Any> = emptyMap()) {
        val plans = listOf(
            mapOf("id" to "w", "product_id" to "app.synthetic.week", "label" to "Weekly", "price_display" to "\$6.98",
                "use_store_price" to false, "is_default" to false),
            mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Annually", "price_display" to "\$29.99",
                "use_store_price" to false, "is_default" to true),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_seg",
            mapOf(
                "id" to "pw_seg", "name" to "seg",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to (mapOf<String, Any>(
                    "plans" to plans, "plan_display_style" to "segmented_toggle", "show_selected_price" to false) + extra))),
                "cta" to mapOf("text" to "Continue"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun centreX(text: String) =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.center.x

    @Test fun `selecting a segment does not move its name - no check mark is drawn`() {
        render()
        val before = centreX("Weekly")
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertEquals("the name stays put when its segment becomes selected", before, centreX("Weekly"), 0.5f)
    }

    @Test fun `with the section's colours set the name does not move either`() {
        render(mapOf("selected_bg_color" to "#3C3A3B", "selected_text_color" to "#FFFFFF", "unselected_bg_color" to "#F5F0EC"))
        val before = centreX("Weekly")
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(800); compose.waitForIdle()
        assertEquals(before, centreX("Weekly"), 0.5f)
    }

    /** Control: the harness sees both names and the tap reaches the control. */
    @Test fun `the control - both names draw`() {
        render()
        assertTrue(compose.onAllNodesWithText("Weekly", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("Annually", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
