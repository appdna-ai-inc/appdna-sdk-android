package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * #2431 — RENDERED through the real `PaywallScreen` and OPERATED: plans sold as packs draw their count large over the
 * unit, a per-unit line in the drawn price's own spelling, and no selection circle; the CTA's `{price}` shows the
 * selected pack's total and changes when another pack is tapped. Found by text and tag, so this runs against the
 * previous renderer too, where every pack assertion fails. Each test carries its control. Synthetic products.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanPackRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun pack(id: String, qty: Int, price: String, default: Boolean) = mapOf(
        "id" to id, "product_id" to "app.synthetic.$id", "label" to "$qty boosts", "price_display" to price,
        "use_store_price" to false, "is_default" to default, "quantity" to qty, "unit_label" to "boosts",
    )

    private fun render(style: String, plans: List<Map<String, Any>>, cta: String) {
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_pack",
            mapOf(
                "id" to "pw_pack", "name" to "Packs",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "sec_plans", "type" to "plans", "data" to mapOf("plan_display_style" to style, "plans" to plans))),
                "cta" to mapOf("text" to cta),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun snap(name: String) {
        val path = "build/tmp/plan-pack/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun has(text: String) = compose.onAllNodesWithText(text, substring = false, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private val packs = listOf(pack("p15", 15, "\$9.99", true), pack("p30", 30, "\$14.99", false))

    @Test fun `vertical stack draws the count, the unit and the per-unit line, and no circle`() {
        render("vertical_stack", packs, "Get {price}")
        snap("vertical")
        assertEquals(2, tagged(PlanPackTags.QUANTITY).size)
        assertTrue("15 drawn", has("15")); assertTrue("30 drawn", has("30"))
        assertTrue("per-unit 15", has("\$0.67 each")); assertTrue("per-unit 30", has("\$0.50 each"))
        assertEquals("no selection circle on a pack", 0, tagged(PLAN_SELECTION_CIRCLE_TAG).size)
    }

    @Test fun `grid draws the same pack card`() {
        render("grid", packs, "Get {price}")
        snap("grid")
        assertEquals(2, tagged(PlanPackTags.QUANTITY).size)
        assertTrue(has("\$0.50 each"))
    }

    @Test fun `the CTA shows the selected pack's total and follows a tap`() {
        render("vertical_stack", packs, "Get {price}")
        assertTrue("CTA for the default pack", has("Get \$9.99"))
        compose.onNodeWithText("30", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        snap("vertical-tapped-30")
        assertTrue("CTA follows the tap", has("Get \$14.99"))
        assertTrue("the literal token is never drawn", !has("Get {price}"))
    }

    @Test fun `CONTROL an ordinary plan draws as before`() {
        render("vertical_stack", listOf(
            mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$4.99", "use_store_price" to false, "is_default" to true),
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$39.99", "use_store_price" to false, "is_default" to false),
        ), "Continue")
        assertEquals(0, tagged(PlanPackTags.QUANTITY).size)
        assertEquals(0, tagged(PlanPackTags.PER_UNIT).size)
        assertEquals(2, tagged(PLAN_SELECTION_CIRCLE_TAG).size)
        assertTrue(has("Monthly"))
    }
}
