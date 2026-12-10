package ai.appdna.sdk.paywalls

import androidx.compose.runtime.mutableStateOf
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
 * A paywall header title with an authored `line_height` TIGHTER than its font's natural line takes exactly lines x line
 * height, as the console's CSS line boxes do (the glyphs may reach past them). Compose keeps the line boxes tight but
 * pads the layout above the first line and below the last so the glyphs are not clipped, so a two-line 30 sp title at
 * 1.03 took ~4.5 dp more than the console's 61.8 and pushed every section below it down (walk r10: a timeline under
 * such a title 8.5 dp low, 4.5 of it this).
 *
 * RENDERED through the real `PaywallScreen`, measured as where the NEXT section's text lands: the same title at 1.03
 * and at 1.5 (a line taller than the font, so Compose adds no padding there); the difference must be
 * 2 x 30 x (1.5 - 1.03) = 28.2. With the glyph padding it is ~24. (The title's own text layout is not the measure: the
 * padding is still in it, only no longer in the room the title takes.)
 * THE CONTROL: the harness sees the line height at all: 1.5 against 2.0 moves the line below by 2 x 30 x 0.5 = 30
 * (no padding either way). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class AuthoredLineHeightBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun cfg(lineHeight: Double): PaywallConfig {
        val doc = mapOf<String, Any>("id" to "pw_lh", "name" to "lh", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(
                mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Every lesson\nin one place",
                    "title_style" to mapOf("font_size" to 30, "line_height" to lineHeight))),
                mapOf("id" to "l", "type" to "legal", "data" to mapOf("text" to "Line below", "alignment" to "left"))),
            "cta" to mapOf("text" to "Continue"))
        return PaywallConfigParser.parseSinglePaywall("pw_lh", doc) ?: error("no parse")
    }

    /** Where the line below the title lands, at each line height in turn (one composition, the config swapped). */
    private fun belowTops(vararg lineHeights: Double): List<Float> {
        val state = mutableStateOf(cfg(lineHeights.first()))
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = state.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        return lineHeights.map { lh ->
            state.value = cfg(lh)
            compose.mainClock.advanceTimeBy(1_500)
            compose.waitForIdle()
            val y = compose.onNodeWithText("Line below", useUnmergedTree = true).getBoundsInRoot().top.value
            println("[lh] line_height $lh: line below at $y")
            y
        }
    }

    @Test fun aTightAuthoredLineHeightTakesLinesTimesLineHeight() {
        val (tight, loose) = belowTops(1.03, 1.5)
        assertEquals("1.5 vs 1.03, 30 sp x 2 lines", 2 * 30f * (1.5f - 1.03f), loose - tight, 1f)
    }

    @Test fun controlTheHarnessSeesTheLineHeight() {
        val (a, b) = belowTops(1.5, 2.0)
        assertEquals("2.0 vs 1.5, 30 sp x 2 lines", 30f, b - a, 1f)
    }
}
