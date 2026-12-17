package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * RENDERED through the real `PaywallScreen` and OPERATED: a plans section with `more_plans_label` draws ONE plan (the
 * default) as a plain summary under the link, a tap on the link reveals every plan and hides the link. Controls: no label and a blank label draw every plan and no link. Synthetic products.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallMorePlansRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(label: String?, style: String = "vertical_stack") {
        val config = mutableMapOf<String, Any>(
            "plan_display_style" to style,
            "plans" to listOf(
                mapOf("id" to "month", "product_id" to "app.synthetic.month", "label" to "Monthly", "price_display" to "\$9.99", "use_store_price" to false, "is_default" to false),
                mapOf("id" to "year", "product_id" to "app.synthetic.year", "label" to "\$49.99 a year", "description" to "Share with up to 5 people", "price_display" to "\$49.99", "use_store_price" to false, "is_default" to true),
            ),
        )
        if (label != null) config["more_plans_label"] = label
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_more",
            mapOf(
                "id" to "pw_more", "name" to "More plans",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to config)),
                "cta" to mapOf("text" to "Continue"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun `one plan as a summary under the link and a tap reveals every plan`() {
        render("Show other plans")
        assertEquals("the link is drawn", 1, tagged(PaywallMorePlans.LINK_TAG))
        assertEquals("one summary", 1, tagged(PaywallMorePlans.SUMMARY_TAG))
        assertTrue("the default plan is the summary", shown("\$49.99 a year"))
        assertTrue("with its description", shown("Share with up to 5 people"))
        assertTrue("the other plan waits behind the link", !shown("Monthly"))
        compose.onNodeWithTag(PaywallMorePlans.LINK_TAG, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals("the link hides", 0, tagged(PaywallMorePlans.LINK_TAG))
        assertTrue("every plan is drawn", shown("Monthly") && shown("\$49.99 a year"))
    }

    @Test fun `CONTROL without a label every plan is drawn and there is no link`() {
        render(null)
        assertEquals(0, tagged(PaywallMorePlans.LINK_TAG))
        assertTrue(shown("Monthly") && shown("\$49.99 a year"))
    }

    @Test fun `CONTROL a blank label is no collapse`() {
        render("   ")
        assertEquals(0, tagged(PaywallMorePlans.LINK_TAG))
        assertTrue(shown("Monthly"))
    }

    /**
     * #2844 (owner decision 3 Dec): one tap on the link shows the plans the author put in the section, the same on iOS and
     * Android. A single-hero section used to reveal only the hero again, the rest behind a second "More options" toggle.
     */
    @Test fun `on a single-hero section one tap on the link shows every plan, with no second toggle`() {
        render("Show other plans", style = "single_hero")
        compose.onNodeWithTag(PaywallMorePlans.LINK_TAG, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertTrue("every plan is drawn after one tap", shown("Monthly") && shown("\$49.99 a year"))
        assertTrue("no second disclosure toggle", !shown("More options"))
    }

    /** #2887: without a label, the hero is the DEFAULT plan (as on iOS and in the console) and "More options" shows the rest. */
    @Test fun `a single-hero section with no label heroes the default plan and its toggle shows the others`() {
        render(null, style = "single_hero")
        assertTrue("the default plan is the hero", shown("\$49.99 a year"))
        assertTrue("the other plan waits behind the toggle", !shown("Monthly"))
        assertTrue("the hero layout's own toggle", shown("More options"))
        compose.onNodeWithTag(PaywallSingleHero.TOGGLE_TAG, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertTrue("the other plan after the toggle", shown("Monthly"))
    }


    /** A paywall whose plans section (collapsed behind the link) and CTA are pinned to the bottom zone. */
    private fun renderPinned(defaultYear: Boolean) {
        val plans = listOf(
            mapOf("id" to "month", "product_id" to "app.synthetic.month", "label" to "Monthly", "price_display" to "\$9.99", "use_store_price" to false, "is_default" to false),
            mapOf("id" to "year", "product_id" to "app.synthetic.year", "label" to "\$49.99 a year", "description" to "Share with up to 5 people", "price_display" to "\$49.99", "use_store_price" to false, "is_default" to defaultYear),
        )
        val layout = mapOf<String, Any>(
            "type" to "stack",
            "background" to mapOf("type" to "color", "value" to "#E5E7EB"),
            "sections" to listOf(
                mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Go further")),
                mapOf("id" to "p", "type" to "plans", "zone" to "bottom", "data" to mapOf("plan_display_style" to "vertical_stack", "more_plans_label" to "Show other plans", "plans" to plans)),
                mapOf("id" to "c", "type" to "cta", "zone" to "bottom", "data" to emptyMap<String, Any>()),
            ),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_pin", mapOf("id" to "pw_pin", "name" to "Pinned", "layout" to layout, "cta" to mapOf("text" to "Get {price}")))
            ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** Whether the collapsed summary (and only it) draws [text]. */
    private fun inSummary(text: String) = compose.onAllNodes(
        androidx.compose.ui.test.hasText(text, substring = true) and
            androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.hasTestTag(PaywallMorePlans.SUMMARY_TAG)),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().isNotEmpty()

    /** What you see is what you buy: the summary is the plan the CTA would purchase (its `{price}`), default or not. */
    @Test fun `the summary is the plan the CTA buys`() {
        renderPinned(defaultYear = true)
        assertTrue("the summary is the yearly plan", inSummary("\$49.99 a year"))
        assertTrue("the CTA buys the summary's plan", shown("Get \$49.99"))
        compose.onNodeWithTag(PaywallMorePlans.LINK_TAG, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        compose.onAllNodesWithText("Monthly", substring = true, useUnmergedTree = true).onFirst().performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertTrue("choosing another plan after the reveal changes what the CTA buys", shown("Get \$9.99"))
    }

    @Test fun `with no default the summary is the first plan, which is what the CTA buys`() {
        renderPinned(defaultYear = false)
        assertTrue("the summary is the first plan", inSummary("Monthly"))
        assertTrue(shown("Get \$9.99"))
    }
}
