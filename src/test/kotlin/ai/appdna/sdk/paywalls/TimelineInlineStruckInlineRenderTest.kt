package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * two paywall keys, RENDERED through the real `PaywallScreen`:
 *  - an icon-disc timeline's `title_inline: true` draws each item's title and subtitle as ONE text ("Today: Everything
 *    opens."), the title's span in its weight; CONTROL: unset draws them as two texts;
 *  - a stacked plan card's `strikethrough_position: before_subtitle` draws the struck original price at the start of the
 *    subtitle line ("$99.99 $79.99 billed yearly", the first span struck), and no longer with the price; CONTROL: unset
 *    keeps the struck price as its own text beside the price.
 * RED before: neither key was read, so the inline nodes were never drawn. iOS `TimelineInlineStruckInlineRenderTests` is
 * the same; the rules are pinned by `paywall_purchase_elements` (`timeline_inline`, `strike_position`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TimelineInlineStruckInlineRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun show(sections: List<Map<String, Any>>) {
        val doc = mapOf<String, Any>("id" to "pw_2823", "name" to "Inline",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "cta" to mapOf("text" to "Continue"),
            "layout" to mapOf("type" to "stack", "sections" to sections))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2823", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun timeline(extra: Map<String, Any>) = mapOf("id" to "t", "type" to "timeline", "config" to (mapOf<String, Any>(
        "marker_style" to "icon_disc",
        "items" to listOf(
            mapOf("title" to "Today:", "subtitle" to "Everything opens.", "icon" to "lock"),
            mapOf("title" to "Day 5:", "subtitle" to "A reminder.", "icon" to "bell"),
        )) + extra))

    private fun plans(extra: Map<String, Any>) = mapOf("id" to "p", "type" to "plans", "config" to (mapOf<String, Any>(
        "plan_display_style" to "vertical_stack", "show_plan_subtitles" to true, "strikethrough_color" to "#FF00FF",
        "plans" to listOf(mapOf("id" to "y", "product_id" to "app.yearly", "label" to "Yearly", "price_display" to "$6.66/mo",
            "original_price_display" to "$99.99", "description" to "$79.99 billed yearly", "is_default" to true, "sort_order" to 0)),
    ) + extra))

    private fun texts(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        .map { n -> n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull() }

    @Test fun `title_inline draws each timeline item as one paragraph`() {
        show(listOf(timeline(emptyMap())))
        assertEquals("CONTROL: no inline paragraph without the key", 0, texts(PaywallPurchaseElements.TAG_TIMELINE_INLINE).size)
        assertEquals("CONTROL: the title is its own text", 1, compose.onAllNodesWithText("Today:", useUnmergedTree = true).fetchSemanticsNodes().size)
        show(listOf(timeline(mapOf("title_inline" to true))))
        val paras = texts(PaywallPurchaseElements.TAG_TIMELINE_INLINE)
        assertEquals(2, paras.size)
        assertEquals("Today: Everything opens.", paras[0]?.text)
        val titleSpan = paras[0]!!.spanStyles.first { it.start == 0 }
        assertEquals("the title span ends before the subtitle", "Today:".length, titleSpan.end)
        assertTrue("the title keeps its semibold weight: ${titleSpan.item.fontWeight}", (titleSpan.item.fontWeight?.weight ?: 0) >= 600)
        assertEquals("the title is no longer a text of its own", 0, compose.onAllNodesWithText("Today:", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun `strikethrough_position before_subtitle leads the subtitle line with the struck price`() {
        show(listOf(plans(emptyMap())))
        assertEquals("CONTROL: no inline struck line without the key", 0, texts(PaywallPurchaseElements.TAG_STRUCK_INLINE).size)
        assertEquals("CONTROL: the struck price is its own text", 1, compose.onAllNodesWithText("$99.99", useUnmergedTree = true).fetchSemanticsNodes().size)
        show(listOf(plans(mapOf("strikethrough_position" to "before_subtitle"))))
        val lines = texts(PaywallPurchaseElements.TAG_STRUCK_INLINE)
        assertEquals(1, lines.size)
        assertEquals("$99.99 $79.99 billed yearly", lines[0]?.text)
        val struck = lines[0]!!.spanStyles.first { it.start == 0 }
        assertEquals("$99.99".length, struck.end)
        assertEquals(TextDecoration.LineThrough, struck.item.textDecoration)
        assertEquals("the struck price is no longer drawn with the price", 0, compose.onAllNodesWithText("$99.99", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
