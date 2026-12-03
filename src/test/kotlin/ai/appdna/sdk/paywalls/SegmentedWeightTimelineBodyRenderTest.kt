package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2834 — RENDERED through the real `PaywallScreen` (xhdpi, 2 px per dp), each check with its CONTROL in the same test:
 *   - `segmented_font_weight: bold` draws every plan name bold, so the unselected (medium by default) segment grows;
 *   - `item_subtitle_font_size` sets an icon-disc timeline step's body size, so its line grows from 14 to 18.
 * iOS `SegmentedWeightTimelineBodyRenderTests` is the same; the rules are pinned by `paywall_purchase_elements`
 * (`segmented_weight`, `timeline_subtitle_size`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SegmentedWeightTimelineBodyRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private val plans = listOf(
        mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "use_store_price" to false, "is_default" to true),
        mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99", "use_store_price" to false, "is_default" to false),
    )

    private fun render(sections: List<Map<String, Any>>) {
        val doc = mapOf<String, Any>("id" to "pw_2834", "name" to "Looks",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2834", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun plansSection(extra: Map<String, Any>) = mapOf("id" to "p", "type" to "plans", "data" to (mapOf<String, Any>(
        "plans" to plans, "plan_display_style" to "segmented_toggle", "segmented_width" to "hug",
        "selected_bg_color" to "#3C3A3B", "selected_border_color" to "#3C3A3B", "selected_text_color" to "#FFFFFF",
        "unselected_bg_color" to "#F5F0EC") + extra))

    private fun timelineSection(extra: Map<String, Any>) = mapOf("id" to "t", "type" to "timeline", "data" to (mapOf<String, Any>(
        "marker_style" to "icon_disc", "items" to listOf(
            mapOf("title" to "Today", "subtitle" to "Step body one", "icon" to "unlock"),
            mapOf("title" to "Later", "subtitle" to "Step body two", "icon" to "bell"))) + extra))

    private fun segmentWidths(): List<Float> =
        compose.onAllNodesWithTag(SEGMENTED_SEGMENT_TAG, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.width }

    @Test fun `segmented_font_weight bold widens the unselected name`() {
        render(listOf(plansSection(emptyMap())))
        val control = segmentWidths()
        assertEquals("CONTROL: two segments", 2, control.size)
        render(listOf(plansSection(mapOf("segmented_font_weight" to "bold"))))
        val bold = segmentWidths()
        assertTrue("the unselected (medium by default) name is wider in bold: $bold vs $control", bold[1] > control[1] + 1f)
    }

    @Test fun `item_subtitle_font_size grows the step body`() {
        render(listOf(timelineSection(emptyMap())))
        val control = compose.onNodeWithText("Step body one", useUnmergedTree = true).getBoundsInRoot()
        render(listOf(timelineSection(mapOf("item_subtitle_font_size" to 18))))
        val big = compose.onNodeWithText("Step body one", useUnmergedTree = true).getBoundsInRoot()
        val h0 = (control.bottom - control.top).value; val h1 = (big.bottom - big.top).value
        assertTrue("18 is taller than the 14 default: $h1 vs $h0", h1 > h0 + 3f)
    }

    @Test fun `the resolvers clamp and default`() {
        assertEquals(null, PaywallPurchaseElements.segmentedFontWeight(null))
        assertEquals(700, PaywallPurchaseElements.segmentedFontWeight(PaywallSectionLooks(segmented_font_weight = "Bold")))
        assertEquals(null, PaywallPurchaseElements.segmentedFontWeight(PaywallSectionLooks(segmented_font_weight = "heavy")))
        assertEquals(14f, PaywallPurchaseElements.timelineSubtitleSize(null))
    }
}
