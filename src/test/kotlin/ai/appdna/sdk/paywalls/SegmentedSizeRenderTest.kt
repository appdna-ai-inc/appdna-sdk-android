package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2736 — the segmented capsule control's size (`segmented_height`, `segmented_font_size`), RENDERED through the real
 * `PaywallScreen`: each segment's laid-out height (xhdpi, 2 px per dp). Each check runs its CONTROL — the same paywall
 * without the key — in the same test. iOS `SegmentedSizeRenderTests` is the same; the rule is pinned by the shared
 * fixture `paywall_purchase_elements` (`segmented_size`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SegmentedSizeRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(extra: Map<String, Any>) {
        val plans = listOf(
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "use_store_price" to false, "is_default" to true),
            mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99", "use_store_price" to false, "is_default" to false),
        )
        val data = mapOf<String, Any>("plans" to plans, "plan_display_style" to "segmented_toggle", "segmented_width" to "hug",
            "selected_bg_color" to "#3C3A3B", "selected_border_color" to "#3C3A3B", "selected_text_color" to "#FFFFFF",
            "unselected_bg_color" to "#F5F0EC") + extra
        val doc = mapOf<String, Any>("id" to "pw_seg", "name" to "Segmented size",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to data)), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_seg", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun segmentHeights(): List<Float> =
        compose.onAllNodesWithTag(SEGMENTED_SEGMENT_TAG, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.height }

    @Test fun `segmented_height sets each segment to the control height less its 3dp inset`() {
        render(emptyMap())
        val control = segmentHeights()
        assertEquals("CONTROL: two segments", 2, control.size)
        assertTrue("CONTROL: today's segment (9dp above and below a 15sp name) is over 30dp: $control", control[0] > 60f)
        render(mapOf("segmented_height" to 34, "segmented_font_size" to 13))
        val sized = segmentHeights()
        assertEquals(2, sized.size)
        sized.forEach { assertEquals("a 34dp control holds a 28dp segment: $sized vs $control", 56f, it, 1f) }
    }

    @Test fun `segmented_size clamps and is null when unset`() {
        assertEquals(null to null, PaywallPurchaseElements.segmentedSize(PaywallSectionData()))
        assertEquals(24f to 24f, PaywallPurchaseElements.segmentedSize(PaywallSectionData(segmented = PaywallSegmentedToggleLook(segmented_height = 10f, segmented_font_size = 40f))))
    }
}
