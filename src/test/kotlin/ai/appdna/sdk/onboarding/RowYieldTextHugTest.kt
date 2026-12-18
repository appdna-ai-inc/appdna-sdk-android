package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A centred horizontal row of a content-sized text and an `auto` text button ("a question | Skip") draws the PAIR in the
 * middle of the row, as iOS's HStack and the console do. Before, the text child (which yields width to its siblings)
 * took all the width the button left, so the button sat at the row's end and the group read ~55 px right of the axis.
 *
 * Measured through the real `ContentBlockRendererView` in a 360 dp box: the space left of the text and right of the
 * button must match. THE CONTROL: the same row with `row_distribution: start` keeps the text at the row's start edge,
 * which shows the measurement reads where the text really is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class RowYieldTextHugTest {
    @get:Rule val rule = createComposeRule()

    private fun row(distribution: String): ContentBlock =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "r", "type" to "row", "row_direction" to "horizontal", "spacing" to 6, "row_distribution" to distribution,
            "align_items" to "center", "row_child_fill" to false,
            "children" to listOf(
                mapOf("id" to "t", "type" to "text", "text" to "Would you rather wait?", "style" to mapOf("font_size" to 14, "alignment" to "right")),
                mapOf("id" to "b", "type" to "button", "text" to "Later", "action" to "next", "variant" to "text", "element_width" to "auto",
                    "button_height" to 18, "style" to mapOf("font_size" to 14, "font_weight" to 700)),
            ),
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    /** (space left of the text's box, space right of the button's own clickable box), in dp, in a 360 dp row. */
    private fun gaps(distribution: String): Pair<Float, Float> {
        rule.setContent { Box(Modifier.width(360.dp)) { ContentBlockRendererView(blocks = listOf(row(distribution)), onAction = {}, toggleValues = mutableMapOf()) } }
        val text = rule.onNodeWithText("Would you rather wait?", useUnmergedTree = true).getBoundsInRoot()
        val button = rule.onNode(hasText("Later") and hasClickAction()).getBoundsInRoot()
        return text.left.value to (360f - button.right.value)
    }

    @Test
    fun `a centred row centres its text and button as one group`() {
        val (left, right) = gaps("center")
        println("[g10a2] center: left of text $left dp, right of button $right dp")
        assertTrue("the text took the whole row (left gap $left)", left > 40f)
        assertEquals("the pair is not centred: left $left vs right $right", left, right, 4f)
    }

    @Test
    fun `control - a start row keeps the text at its start`() {
        val (left, right) = gaps("start")
        println("[g10a2] start: left of text $left dp, right of button $right dp")
        assertTrue("control: a start row moved its text off the start (left $left)", left < 30f)
    }
    /** The space between the text's box and the button's LABEL, in dp: the row's 6 dp gap, as iOS and the console draw it. */
    private fun labelGap(): Float {
        rule.setContent { Box(Modifier.width(360.dp)) { ContentBlockRendererView(blocks = listOf(row("center")), onAction = {}, toggleValues = mutableMapOf()) } }
        val text = rule.onNodeWithText("Would you rather wait?", useUnmergedTree = true).getBoundsInRoot()
        val label = rule.onNodeWithText("Later", useUnmergedTree = true).getBoundsInRoot()
        val button = rule.onNode(hasText("Later") and hasClickAction()).getBoundsInRoot()
        println("[g10a2] text ${text.left.value}..${text.right.value} button ${button.left.value}..${button.right.value} label ${label.left.value}..${label.right.value}")
        return label.left.value - text.right.value
    }

    @Test
    fun `a text button's label sits right after the text, with no pill padding`() {
        val gap = labelGap()
        println("[g10a2] text -> label gap $gap dp")
        assertEquals("the label sits the row's 6 dp after the text (gap $gap)", 6f, gap, 2f)
    }
}

