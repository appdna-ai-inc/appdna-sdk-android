package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * SPEC-569 §2.3 ("Phones adopt console"): paywall text the author gives no line height is drawn on the console's line,
 * `PaywallTextPitch.lineHeight(role, size)`, not the font's natural line nor Material's 24sp body line. RENDERED
 * through the real `PaywallScreen`, measured on THREE-line texts as the distance between the 2nd and 3rd line tops (the first line's top can be trimmed) (a one-line
 * Text's box ignores the line height under Robolectric, so its bounds prove nothing). The size is read back from the
 * drawn layout, so the expectation is the role's line at the size the text really draws.
 * THE CONTROL: an authored `line_height` still wins (2.0 x 20 = 40, where the header's own line would be 24).
 * Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallTextPitchRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(sections: List<Map<String, Any>>) {
        val doc = mapOf<String, Any>("id" to "pw_pitch", "name" to "pitch", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16), "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_pitch", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull() ?: error("no text layout for '$text'")
    }

    /** (drawn pitch, expected pitch) in dp (mdpi: 1 px = 1 dp). */
    private fun pitch(text: String, role: String): Pair<Float, Float> {
        val layout = layoutOf(text)
        assertEquals("'$text' should draw on three lines", 3, layout.lineCount)
        // the MIDDLE line: an authored line height keeps Compose's default trim of the first line's top, which moves line 0 only
        val drawn = layout.getLineTop(2) - layout.getLineTop(1)
        val size = layout.layoutInput.style.fontSize.value.toDouble()
        val expected = PaywallTextPitch.lineHeight(role, size)!!.toFloat()
        println("[p2b] $role @ ${size}sp: drawn $drawn, console $expected")
        return drawn to expected
    }

    private fun assertPitch(text: String, role: String) {
        val (drawn, expected) = pitch(text, role)
        assertEquals("$role line pitch", expected, drawn, 1f)
    }

    @Test fun aHeaderTitleIsOnTheConsoleLine() {
        render(listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Every lesson\nin one place\nfor you"))))
        assertPitch("Every lesson\nin one place\nfor you", "header.title")
    }

    @Test fun aLegalTextIsOnTheConsoleLine() {
        render(listOf(mapOf("id" to "l", "type" to "legal", "data" to mapOf("text" to "Renews each year\nCancel any time\nNo fees", "alignment" to "left"))))
        assertPitch("Renews each year\nCancel any time\nNo fees", "legal.text")
    }

    @Test fun aFeaturesItemIsOnTheConsoleLine() {
        render(listOf(mapOf("id" to "f", "type" to "features", "data" to mapOf("features" to listOf("Unlimited saves\nacross devices\nand apps")))))
        assertPitch("Unlimited saves\nacross devices\nand apps", "features.item")
    }

    @Test fun aTestimonialQuoteIsOnTheConsoleLine() {
        render(listOf(mapOf("id" to "t", "type" to "testimonial",
            "data" to mapOf("layout" to "quote", "quote" to "It changed my mornings\nand my evenings\nand weekends", "author_name" to "A reader"))))
        assertPitch("It changed my mornings\nand my evenings\nand weekends", "testimonial.quote@quote")
    }

    @Test fun controlAnAuthoredLineHeightStillWins() {
        render(listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf(
            "title" to "Every lesson\nin one place\nfor you",
            "title_style" to mapOf("font_size" to 20, "line_height" to 2.0),
        ))))
        val (drawn, console) = pitch("Every lesson\nin one place\nfor you", "header.title")
        assertEquals("authored 2.0 x 20", 40f, drawn, 1f)
        assertNotEquals("the console's own line (24) is not what an authored line_height draws", console, drawn, 1f)
    }
}
