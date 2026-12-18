package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3470: the pinned group degrades ONE step per measurement of the group it measured. A synthetic paywall whose level-0
 * group (three tall plans + CTA + an after-CTA trust line + legal) is over the cap and whose level-1 group (trust line +
 * CTA + legal) is well under it must settle at level 1: the trust line stays OUTSIDE the scroll body (pinned) while the
 * plans are inside it. Before the fix the next composition judged the level-0 group's stale height against level 1 and
 * stepped to 2, putting the trust line in the scroll body. NEGATIVE CONTROL: the trust line authored BEFORE the CTA goes
 * back to the body at level 1. All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class PinnedDegradeLatchRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(trustAfterCta: Boolean) {
        val plan = { id: String, label: String -> mapOf("id" to id, "product_id" to id, "label" to label, "price_display" to "$9.99",
            "subtitle" to "A synthetic second line", "features" to listOf("One", "Two")) }
        val plans = mapOf("id" to "plans", "type" to "plans", "zone" to "bottom", "config" to mapOf("plan_display_style" to "vertical_stack",
            "card_padding" to 28, "plans" to listOf(plan("a", "Alpha"), plan("b", "Beta"), plan("c", "Gamma"))))
        val trust = mapOf("id" to "trust", "type" to "guarantee", "zone" to "bottom", "config" to mapOf("text" to "Synthetic trust line"))
        val cta = mapOf("id" to "cta", "type" to "cta", "zone" to "bottom", "config" to emptyMap<String, Any>())
        val legal = mapOf("id" to "legal", "type" to "legal", "zone" to "bottom", "config" to mapOf("text" to "Synthetic legal line."))
        val features = mapOf("id" to "f", "type" to "features", "config" to mapOf("items" to (1..8).map { mapOf("title" to "Synthetic feature $it", "icon" to "check") }))
        val header = mapOf("id" to "hdr", "type" to "header", "config" to mapOf("title" to "A synthetic headline"))
        val foot = if (trustAfterCta) listOf(plans, cta, trust, legal) else listOf(plans, trust, cta, legal)
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF")),
            "sections" to listOf(header, features) + foot, "cta" to mapOf("text" to "Start now"))) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle()
    }

    /** Drawn OUTSIDE the scroll body, i.e. pinned. (An off-screen body row of a lazy body is not composed, so the body
     *  side cannot be counted; the pinned side always is.) */
    private fun pinned(text: String): Int = compose.onAllNodes(hasText(text, substring = true) and !hasAnyAncestor(hasScrollAction()), useUnmergedTree = true)
        .fetchSemanticsNodes().size

    private fun inBody(text: String): Int = compose.onAllNodes(hasText(text, substring = true) and hasAnyAncestor(hasScrollAction()), useUnmergedTree = true)
        .fetchSemanticsNodes().size

    @Test fun anAfterCtaLineStaysPinnedWhenOneStepIsEnough() {
        render(trustAfterCta = true)
        val trust = pinned("Synthetic trust line"); val plans = inBody("Alpha")
        println("[degrade-latch] after-CTA: trust pinned=$trust plans in body=$plans")
        assertEquals("CONTROL: level 1 returned the plans to the scroll body", true, plans > 0)
        assertEquals("the after-CTA trust line stays pinned (level 1), not sent to the scroll body (level 2)", 1, trust)
    }

    @Test fun control_aBeforeCtaLineGoesBackToTheBody() {
        render(trustAfterCta = false)
        val trust = pinned("Synthetic trust line")
        println("[degrade-latch] before-CTA: trust pinned=$trust")
        assertEquals("CONTROL: a before-CTA trust line is not pinned at level 1", 0, trust)
    }
}
