package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A paywall text with an authored `line_height` TIGHTER than its font's natural line takes exactly lines x line height,
 * its glyphs centred in each line as CSS half-leading centres them (the console's box; the glyphs may reach past it).
 * Android kept the font's full ascent above the first line and descent below the last, so a two-line 30sp title at
 * 1.03 drew a box ~4.5 dp taller than the console's 61.8 and pushed every section below it down (walk r10: a timeline
 * under such a title 8.5 dp low). RENDERED through the real `PaywallScreen`; the text's laid-out height is read back.
 * THE CONTROL: an unauthored title keeps the console's 1.2 line (2 x 33.6). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class AuthoredLineHeightBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun height(titleStyle: Map<String, Any>?): Float {
        val data = buildMap<String, Any> { put("title", "Every lesson\nin one place"); titleStyle?.let { put("title_style", it) } }
        val doc = mapOf<String, Any>("id" to "pw_lh", "name" to "lh", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16), "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to data)),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_lh", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val node = compose.onNodeWithText("Every lesson\nin one place", useUnmergedTree = true).fetchSemanticsNode()
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        val l = out.first()
        assertEquals(2, l.lineCount)
        val h = l.size.height.toFloat()
        println("[g10a2] title box ${titleStyle ?: "unauthored"}: $h")
        return h
    }

    @Test fun aTightAuthoredLineHeightIsLinesTimesLineHeight() =
        assertEquals(2 * 30f * 1.03f, height(mapOf("font_size" to 30, "line_height" to 1.03)), 1f)

    @Test fun controlTheUnauthoredTitleKeepsTheConsoleLine() =
        assertEquals(2 * 28f * 1.2f, height(null), 1f)
}
