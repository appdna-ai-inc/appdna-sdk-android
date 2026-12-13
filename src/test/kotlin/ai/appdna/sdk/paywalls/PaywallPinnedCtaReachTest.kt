package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2662's bar on Android, the same as iOS `PaywallPinnedCtaScrollTests`: on an image or a video page whose body is taller
 * than the room above the pinned group (a guarantee row and the CTA, both `zone: bottom`), touch swipes scroll the body,
 * its LAST section (wrapped chips) ends whole above the pinned group once scrolled to the end, a swipe back brings the
 * top back, and the CTA still buys. A colour page is the control. Real touch input on the real `PaywallScreen`.
 * Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xhdpi")
class PaywallPinnedCtaReachTest {
    @get:Rule val compose = createComposeRule()
    private val bought = mutableListOf<String>()

    private fun paywall(background: Map<String, Any>, spacer: Int): PaywallConfig {
        val sections = listOf(
            mapOf("id" to "sp", "type" to "spacer", "data" to mapOf("height" to spacer)),
            mapOf("id" to "hdr", "type" to "header", "data" to mapOf("title" to "A synthetic headline\nacross two lines",
                "subtitle" to "A synthetic subtitle sentence that is long enough to wrap onto a second line")),
            mapOf("id" to "pl", "type" to "plans", "data" to mapOf("plan_display_style" to "grouped_list", "show_radio" to true)),
            mapOf("id" to "inc", "type" to "features", "data" to mapOf("title" to "Included", "layout_type" to "chips",
                "items" to listOf("Chart reading", "Round-the-clock chat", "Personal programme", "Night readings").map { mapOf("text" to it) },
                "item_font_size" to 14)),
            mapOf("id" to "gt", "type" to "guarantee", "zone" to "bottom", "data" to mapOf("guarantee_text" to "No commitment. Cancel any time.")),
            mapOf("id" to "cta", "type" to "cta", "zone" to "bottom", "data" to mapOf("show_restore" to true, "restore_text" to "Restore")),
        )
        return PaywallConfigParser.parseSinglePaywall("pw_2662", mapOf(
            "id" to "pw_2662", "name" to "reach",
            "layout" to mapOf("type" to "stack"),
            "background" to background,
            "sections" to sections,
            "plans" to listOf(
                mapOf("id" to "w", "product_id" to "app.synthetic.week", "label" to "Weekly", "price_display" to "\$4.99", "period" to "per week", "use_store_price" to false, "sort_order" to 0),
                mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Annually", "price_display" to "\$28.99", "period" to "per year", "use_store_price" to false, "is_default" to true, "sort_order" to 1),
                mapOf("id" to "l", "product_id" to "app.synthetic.life", "label" to "Lifetime", "price_display" to "\$59.99", "period" to "one-time", "use_store_price" to false, "sort_order" to 2),
            ),
            "cta" to mapOf("text" to "Continue"),
            "dismiss" to mapOf("allowed" to true, "style" to "text_link"),
        )) ?: error("paywall did not parse")
    }

    private fun top(text: String): Float? {
        val nodes = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.firstOrNull()?.positionInRoot?.y
    }

    private fun check(background: Map<String, Any>, spacer: Int) {
        compose.setContent { PaywallScreen(config = paywall(background, spacer), onPlanSelected = { p, _ -> bought += p.id }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val d = compose.density.density
        val headlineAtRest = top("A synthetic headline")
        val guaranteeTop = top("No commitment") ?: error("CONTROL: the pinned guarantee row is composed")
        // CONTROL (the instrument can see "under the group"): on the tall page, at rest the last chip is not yet above
        // the pinned group: either not composed, or its bottom is below the group's top.
        val chipAtRest = compose.onAllNodesWithText("Night readings", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        val chipRestBottom = chipAtRest?.let { it.positionInRoot.y + it.size.height }
        println("[pw2662-and] bg=${background["type"]} spacer=$spacer rest: lastChipBottom=${chipRestBottom?.div(d)} guaranteeTop=${guaranteeTop / d}")
        if (spacer >= 400) assertTrue("CONTROL: at rest the last chip is below the group's top (${chipRestBottom?.div(d)})",
            chipRestBottom == null || chipRestBottom > guaranteeTop)
        val body = compose.onAllNodes(hasScrollAction()).onFirst()
        repeat(6) { body.performTouchInput { swipeUp() }; compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
        val chip = compose.onAllNodesWithText("Night readings", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("the last chip is composed at the end of the body", chip.isNotEmpty())
        val chipBottom = chip.first().let { it.positionInRoot.y + it.size.height }
        val headlineAtEnd = top("A synthetic headline")
        println("[pw2662-and] bg=${background["type"]} spacer=$spacer headline rest=${headlineAtRest?.div(d)} end=${headlineAtEnd?.div(d)} " +
            "lastChipBottom=${chipBottom / d} guaranteeTop=${guaranteeTop / d} (dp)")
        if (spacer >= 400) {
            assertTrue("the body scrolled under touch: headline ${headlineAtRest?.div(d)} -> ${headlineAtEnd?.div(d)}",
                headlineAtEnd == null || (headlineAtRest != null && headlineAtEnd < headlineAtRest - 50 * d))
        }
        assertTrue("the last chip row ends whole above the pinned group: chip bottom ${chipBottom / d}dp, group top ${guaranteeTop / d}dp",
            chipBottom <= guaranteeTop)
        // and back to the top
        repeat(6) { body.performTouchInput { swipeDown() }; compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }
        val headlineBack = top("A synthetic headline")
        assertTrue("a swipe back brings the top back: ${headlineBack?.div(d)} vs ${headlineAtRest?.div(d)}",
            headlineBack != null && headlineAtRest != null && kotlin.math.abs(headlineBack - headlineAtRest) < 2 * d)
        // The CTA reads "Continue — Annually" (the selected plan's name is appended).
        compose.onAllNodesWithText("Continue", substring = true, useUnmergedTree = true).onFirst().performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals("the CTA buys the default plan", listOf("y"), bought)
    }

    @Test fun `image page, a little taller than the room`() = check(mapOf("type" to "image", "value" to ""), 120)
    @Test fun `image page, far taller than the room`() = check(mapOf("type" to "image", "value" to ""), 500)
    @Test fun `video page, far taller than the room`() = check(mapOf("type" to "video", "video_url" to ""), 500)
    @Test fun `CONTROL colour page, far taller than the room`() = check(mapOf("type" to "color", "value" to "#2040A0"), 500)
}
