package ai.appdna.sdk.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A stacked select option authored `text_alignment: center` whose title wraps to two lines centres EVERY line, as the
 * console draws it. Before, the column centred the title's box, but a wrapped title fills the column, so its lines kept
 * the Text's default start alignment: the second line began at the left edge of the card.
 *
 * Read from the title's own text layout through the real `ContentBlockRendererView`: in a centred option the shorter
 * second line starts further right than the first; in a start-aligned option (the control) both lines start at 0, which
 * shows the harness can tell the two apart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class WrappedOptionLabelAlignTest {
    @get:Rule val rule = createComposeRule()

    private val longLabel = "Yes, I would like to try a much longer answer that runs on and on, well past the width of the card, so it wraps onto a second line and then a third."

    private fun select(alignment: String): ContentBlock =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "question", "content_blocks" to listOf(buildMap<String, Any> {
            put("id", "sel"); put("type", "input_select"); put("field_id", "pick")
            put("field_config", mapOf("display_style" to "stacked", "text_alignment" to alignment, "title_font_size" to 13, "option_height" to 66))
            put("field_options", listOf(mapOf("id" to "a", "label" to longLabel), mapOf("id" to "b", "label" to "No")))
        })))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    private fun layout(alignment: String): TextLayoutResult {
        rule.setContent { ContentBlockRendererView(blocks = listOf(select(alignment)), onAction = {}, toggleValues = mutableMapOf()) }
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithTag("option.0.title", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test
    fun `a centred option centres both lines of a wrapped title`() {
        val l = layout("center")
        val first = l.getLineLeft(0); val last = l.lineCount - 1; val second = l.getLineLeft(last)
        val width = l.size.width.toFloat()
        println("[g10a2] text='${l.layoutInput.text}' maxW=${l.layoutInput.constraints.maxWidth}"); println("[g10a2] center lines=${l.lineCount} width=$width left0=$first left1=$second rightLast=${l.getLineRight(last)}")
        assertTrue("the title did not wrap: ${l.lineCount} lines", l.lineCount >= 2)
        assertTrue("the shorter last line is not centred (left $second, first $first)", second > first + 8f)
        // centred: the space either side of the second line is the same
        assertEquals("the last line is not centred in the title", second, width - l.getLineRight(last), 2f)
    }

    @Test
    fun `control - a start-aligned option keeps both lines at the left`() {
        val l = layout("left")
        println("[g10a2] left lines=${l.lineCount} left0=${l.getLineLeft(0)} left1=${l.getLineLeft(1)}")
        assertTrue("control: the title did not wrap", l.lineCount >= 2)
        assertEquals(0f, l.getLineLeft(0), 0.5f)
        assertEquals(0f, l.getLineLeft(l.lineCount - 1), 0.5f)
    }
}
