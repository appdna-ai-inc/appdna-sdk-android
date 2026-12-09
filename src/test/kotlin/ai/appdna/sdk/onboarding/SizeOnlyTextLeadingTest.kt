package ai.appdna.sdk.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3112 (clue-09): a wrapped grid tile title (15 x 0.85 = 12.75sp) is spaced at 1.3x its size, as the source and the
 * console space it, not Material's fixed 24sp body line (~1.9x).
 *
 * And the round-B regression it must not bring back: 77ad65fa80 dropped the inherited line height for EVERY size-only
 * text in a step, which tightened a stacked option's two-line subtitle and shrank an option's corner badge
 * (duolingo-14/15 went faithful -> close). Those keep their line pitch: a 15sp subtitle at >= 1.35x, the badge's text at
 * >= 20dp tall. Red: with the step-wide override the subtitle pitched at ~1.17x and the badge text ~13dp.
 *
 * Read off each text's own layout (pitch = height / lineCount), inside a MaterialTheme as a host draws it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class SizeOnlyTextLeadingTest {
    @get:Rule val compose = createComposeRule()

    private fun show(block: Map<String, Any>) {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(block))),
        )!!
        compose.setContent { androidx.compose.material3.MaterialTheme { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) } }
        compose.waitForIdle()
    }

    private fun layout(text: String): TextLayoutResult {
        val out = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.first()
    }

    private fun pitchOverSize(r: TextLayoutResult): Float {
        val d = compose.density
        val pitchSp = with(d) { (r.size.height.toFloat() / r.lineCount).toSp().value }
        return pitchSp / r.layoutInput.style.fontSize.value
    }

    @Test fun aTwoLineGridTitleIsSpacedAt1_3xItsSize() {
        show(mapOf("id" to "g", "type" to "input_select", "field_id" to "g",
            "field_options" to listOf(mapOf("id" to "a", "label" to "First line\nSecond line"), mapOf("id" to "b", "label" to "Single")),
            "field_config" to mapOf("display_style" to "grid", "grid_columns" to 2, "title_font_size" to 15, "option_height" to 150)))
        val r = layout("First line\nSecond line")
        val k = pitchOverSize(r)
        assertTrue("two lines (${r.lineCount})", r.lineCount == 2)
        assertTrue("a 1.3x line, not Material's 24sp (~1.9x) (was ${k}x)", k in 1.2f..1.45f)
    }

    private val subtitle = "An option subtitle long enough that it has to wrap onto a second line in its row"

    @Test fun aStackedOptionSubtitleKeepsItsLineHeight() {
        show(mapOf("id" to "o", "type" to "input_select", "field_id" to "o",
            "field_options" to listOf(mapOf("id" to "a", "label" to "Option title", "subtitle" to subtitle,
                "badge" to mapOf("text" to "TAGGED", "bg_color" to "#1CB0F6", "text_color" to "#FFFFFF", "position" to "corner_tab"))),
            "field_config" to mapOf("display_style" to "stacked", "subtitle_font_size" to 15, "option_height" to 104)))
        val r = layout(subtitle)
        val k = pitchOverSize(r)
        assertTrue("it wraps (${r.lineCount})", r.lineCount >= 2)
        assertTrue("a subtitle's lines keep their leading, >= 1.35x (was ${k}x)", k >= 1.35f)
        val badge = layout("TAGGED")
        val h = with(compose.density) { badge.size.height.toDp().value }
        assertTrue("the corner badge's text keeps its height (was ${h}dp)", h >= 20f)
    }
}
