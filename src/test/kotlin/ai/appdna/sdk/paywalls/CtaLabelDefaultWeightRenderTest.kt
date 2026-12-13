package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A paywall CTA label with no authored `cta_font_weight` draws bold (700), as the console preview draws an unstyled
 * CTA. Read back from the style the DRAWN label received, through the real `PaywallScreen`.
 * RED before: semibold (600). THE CONTROL: an authored `semibold` still draws 600, so the reader sees the weight.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class CtaLabelDefaultWeightRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun weightOf(ctaWeight: String?): FontWeight? {
        val plans = listOf(mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
            "use_store_price" to false, "is_default" to true))
        val ctaData = mutableMapOf<String, Any>("cta_action" to "purchase")
        if (ctaWeight != null) ctaData["cta_font_weight"] = ctaWeight
        val doc = mapOf<String, Any>("id" to "pw_w", "name" to "w", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans)),
                mapOf("id" to "c", "type" to "cta", "data" to ctaData)),
            "cta" to mapOf("text" to "Start now"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_w", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val node = compose.onAllNodesWithText("Start now", substring = true, useUnmergedTree = true).fetchSemanticsNodes().first()
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return (out.firstOrNull() ?: error("no layout")).layoutInput.style.fontWeight
    }

    @Test fun anUnstyledCtaLabelIsBold() {
        assertEquals(FontWeight.Bold, weightOf(null))
    }

    @Test fun controlAnAuthoredSemiboldIsKept() {
        assertEquals(FontWeight.SemiBold, weightOf("semibold"))
    }
}
