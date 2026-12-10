package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * SPEC-569 ("Phones adopt console"): paywall sections stack edge to edge, each in the console's box, with the authored
 * `style.margin` outside it. RENDERED through the real `PaywallScreen`, measured between text bounds:
 * - a header's text to a legal line below it = the header's spacing (16) + the legal's top 8 = 24 (was 16: a stack gap);
 * - an authored `style.margin.top` 10 on the lower legal adds 10 (Android drew no margin).
 * THE CONTROL: two legal lines are 8 + 8 = 16 apart (the old stack gap was also 16), so the harness is seen to measure
 * the gap between sections and not something else. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallSectionBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun legal(id: String, text: String, style: Map<String, Any>? = null): Map<String, Any> =
        mapOf("id" to id, "type" to "legal", "data" to mapOf("text" to text, "alignment" to "left")) + (style?.let { mapOf("style" to it) } ?: emptyMap())

    private fun gap(sections: List<Map<String, Any>>, upper: String, lower: String): Float {
        val doc = mapOf<String, Any>("id" to "pw_box", "name" to "box", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16), "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_box", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val a = compose.onNodeWithText(upper, useUnmergedTree = true).getBoundsInRoot()
        val b = compose.onNodeWithText(lower, useUnmergedTree = true).getBoundsInRoot()
        val g = (b.top - a.bottom).value
        println("[g10a2] $upper -> $lower: $g dp")
        return g
    }

    @Test fun aHeaderKeepsItsSpacingAndTheLegalItsBox() =
        assertEquals(24f, gap(listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Pick a plan")), legal("l", "Billed yearly")),
            "Pick a plan", "Billed yearly"), 1f)

    @Test fun anAuthoredMarginIsDrawnOutsideTheBox() =
        assertEquals(26f, gap(listOf(legal("a", "First line above"), legal("b", "Second line below", mapOf("margin" to mapOf("top" to 10)))),
            "First line above", "Second line below"), 1f)

    @Test fun controlTwoLegalLinesAreTheirTwoBoxesApart() =
        assertEquals(16f, gap(listOf(legal("a", "First line above"), legal("b", "Second line below")), "First line above", "Second line below"), 1f)
}
