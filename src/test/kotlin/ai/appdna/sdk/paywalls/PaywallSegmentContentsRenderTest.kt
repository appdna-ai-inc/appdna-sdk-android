package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A `segmented_toggle` plans section with `segment_contents: "full"`, by the REAL [PaywallScreen]: each plan is a segment
 * card holding its name, struck original price, price, trial and savings; no price line is drawn under the control; a tap
 * selects the segment and the CTA buys it. Pixels too: the authored selected fill (#00C853) is drawn on the selected card.
 * RED before: the key was not read, so the Material segmented row drew the names only and the price under it.
 * THE CONTROL: unset draws no segment card, no trial or savings, and keeps the price line, in ink readable on the page
 * (it was white on every page: RED before that fix, 0 dark pixels).
 * iOS twin `PaywallSegmentContentsRenderTests`; rule pinned by `dto_parsing/paywall_segment_contents`. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallSegmentContentsRenderTest {
    @get:Rule val compose = createComposeRule()
    private val bought = mutableListOf<String>()

    private fun render(extra: Map<String, Any>) {
        val plans = listOf(
            mapOf("id" to "m", "product_id" to "app.synthetic.month", "label" to "Monthly", "price_display" to "\$9.99", "period" to "month",
                "use_store_price" to false, "is_default" to false, "trial" to mapOf("duration_days" to 7, "label" to "7-day free trial")),
            mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Annual", "price_display" to "\$59.99", "period" to "year",
                "use_store_price" to false, "is_default" to true, "original_price_display" to "\$119.88", "savings_text" to "Save 50%"),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_seg", mapOf(
            "id" to "pw_seg", "name" to "Segments",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to (mapOf("plan_display_style" to "segmented_toggle", "show_savings" to true, "plans" to plans) + extra)),
                mapOf("id" to "c", "type" to "cta", "data" to mapOf("cta_action" to "purchase")),
            ),
            "cta" to mapOf("text" to "Continue"),
        )) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { plan, _ -> bought += plan.id }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    private fun segments() = compose.onAllNodesWithTag(SEGMENTED_FULL_SEGMENT_TAG, useUnmergedTree = true).fetchSemanticsNodes()
    /**
     * How many pixels of [tag]'s frame match [match] (r, g, b 0-255). Captured through Roborazzi, with the task type on
     * the call only (no JVM-wide record property): `captureToImage` never settles under Robolectric here and timed out
     * after 2000 ms even with the clock paused.
     */
    private fun count(tag: String, match: (Int, Int, Int) -> Boolean): Int {
        val path = "build/tmp/segment-contents/$tag-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onNodeWithTag(tag, useUnmergedTree = true)
            .captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame for $tag")
        var n = 0
        for (x in 0 until bmp.width) for (y in 0 until bmp.height) {
            val c = bmp.getPixel(x, y)
            if (match(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c))) n++
        }
        return n
    }
    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun fullSegmentsHoldPriceTrialAndSavingsAndSelect() {
        render(mapOf("segment_contents" to "full", "selected_bg_color" to "#00C853"))
        assertEquals("a card per plan", 2, segments().size)
        for (t in listOf("Monthly", "\$9.99", "7-day free trial", "Annual", "\$119.88", "\$59.99", "Save 50%")) assertTrue("draws $t", has(t))
        assertTrue("no price line under the control", !has("/ year"))
        val green = count(SEGMENTED_FULL_TAG) { r, g, b -> kotlin.math.abs(r - 0x00) < 8 && kotlin.math.abs(g - 0xC8) < 8 && kotlin.math.abs(b - 0x53) < 8 }
        println("[segment-contents] android selected-fill px=$green")
        assertTrue("the selected card's authored fill is drawn ($green px)", green > 300)
        val selectedBefore = segments().map { it.config.getOrNull(SemanticsProperties.Selected) }
        assertEquals(listOf(false, true), selectedBefore)
        compose.onAllNodesWithTag(SEGMENTED_FULL_SEGMENT_TAG, useUnmergedTree = true)[0].performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals("the tapped segment is selected", listOf(true, false), segments().map { it.config.getOrNull(SemanticsProperties.Selected) })
        compose.onNodeWithText("Continue", substring = true, useUnmergedTree = true).performClick()  // the CTA reads "Continue — <plan>"
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals("the CTA buys the tapped segment's plan", "m", bought.lastOrNull())
    }

    @Test fun theControlUnsetKeepsTheNamesAndThePriceLine() {
        render(emptyMap())
        assertTrue("no segment cards without the opt-in", segments().isEmpty())
        assertTrue("no trial or savings in the names-only control", !has("Save 50%") && !has("7-day free trial"))
        assertTrue("the selected price line stays", has("\$59.99 / year"))
        // ...and it is VISIBLE on the white page: its ink is dark, not the white priceStyle starts from.
        val dark = count(SEGMENTED_PRICE_LINE_TAG) { r, g, b -> r < 102 && g < 102 && b < 102 }
        println("[segment-contents] android names-only price-line dark px=$dark")
        assertTrue("the price line is drawn in readable ink on the white page ($dark dark px)", dark > 50)
    }
}
