package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Android layout defects found by the flows10 judging pass, each driven through the REAL renderer with the block
 * shapes the rebuilt screens author (synthetic copy). Every test was red on the code before its fix.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class Flows10LayoutDefectsRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private fun show(list: List<ContentBlock>) {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
    private fun textBounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    /** #1 / #2 — an avatar authored `"44"` (a bare number) beside a column of texts: the text keeps a real width. */
    @Test
    fun aBareNumberWidthImageLeavesTheTextBesideItItsWidth() {
        show(
            blocks(
                mapOf(
                    "id" to "r", "type" to "row", "row_direction" to "horizontal", "align_items" to "top", "spacing" to 16,
                    "row_child_fill" to false,
                    "stack_children" to listOf(
                        mapOf("id" to "r_i", "type" to "image", "image_url" to "https://example.com/a.png", "height" to 44, "element_width" to "44", "corner_radius" to 9999),
                        mapOf(
                            "id" to "r_c", "type" to "row", "row_direction" to "vertical", "spacing" to 4, "align_items" to "leading",
                            "stack_children" to listOf(
                                mapOf("id" to "r_h", "type" to "heading", "text" to "A short heading"),
                                mapOf("id" to "r_b", "type" to "text", "text" to "A line of body copy that wraps onto a second line."),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val image = bounds("appdna_block_r_i")
        assertEquals("the image is its authored 44 wide", 44f, (image.right - image.left).value, 1f)
        val heading = textBounds("A short heading")
        assertTrue("the heading is laid out on one line, not one letter per line (w=${heading.right - heading.left})", (heading.right - heading.left).value > 100f)
        assertTrue("the text sits beside the image", heading.left >= image.right)
    }

    /** #1 (clue 06 / centr 11) — an icon beside rich text, unsized or 36px: the text keeps its width. */
    @Test
    fun anIconBesideTextLeavesTheTextItsWidth() {
        show(
            blocks(
                mapOf(
                    "id" to "r", "type" to "row", "row_direction" to "horizontal", "align_items" to "top", "spacing" to 14,
                    "row_child_fill" to false,
                    "stack_children" to listOf(
                        mapOf("id" to "r_i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to "lock", "size" to 22)),
                        mapOf("id" to "r_t", "type" to "text", "text" to "A sentence about how data is kept private."),
                    ),
                ),
                mapOf(
                    "id" to "q", "type" to "row", "row_direction" to "horizontal", "spacing" to 12,
                    "children" to listOf(
                        mapOf("id" to "q_i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to "check-circle", "size" to 30), "element_width" to "36px"),
                        mapOf("id" to "q_t", "type" to "text", "text" to "Your plan is ready"),
                    ),
                ),
            ),
        )
        val t1 = textBounds("A sentence about how data is kept private.")
        assertTrue("unsized icon: the text has room (w=${t1.right - t1.left})", (t1.right - t1.left).value > 150f)
        val t2 = textBounds("Your plan is ready")
        assertTrue("36px icon: the text has room (w=${t2.right - t2.left})", (t2.right - t2.left).value > 100f)
        val icon = bounds("appdna_block_q_i")
        assertTrue("the 36px icon is not wider than its slot", (icon.right - icon.left).value <= 36f + 12f + 1f)
    }

    /** #8 — [image (no width), speech_bubble "fill"]: the bubble keeps a real width, so nothing below is pushed away. */
    @Test
    fun aFillChildBesideAnUnsizedImageKeepsItsWidth() {
        show(
            blocks(
                mapOf(
                    "id" to "h", "type" to "row", "spacing" to 12, "align_items" to "center", "row_child_fill" to false,
                    "children" to listOf(
                        mapOf("id" to "h_m", "type" to "image", "image_url" to "https://example.com/m.png", "height" to 110, "image_fit" to "contain"),
                        mapOf("id" to "h_b", "type" to "speech_bubble", "text" to "Which one do you want to learn?", "element_width" to "fill"),
                    ),
                ),
                mapOf("id" to "below", "type" to "text", "text" to "The block below the row"),
            ),
        )
        val bubble = bounds("appdna_bubble_text_h_b")
        assertTrue("the bubble copy has real width (w=${bubble.right - bubble.left})", (bubble.right - bubble.left).value > 100f)
        val below = textBounds("The block below the row")
        assertTrue("the block below stays on screen (top=${below.top})", below.top.value < 844f)
    }

    /** #5 / #6 — a 24-tall text button keeps its label; one inside a row is drawn. */
    @Test
    fun aShortTextButtonDrawsItsWholeLabel() {
        show(
            blocks(
                mapOf(
                    "id" to "why", "type" to "button", "text" to "Why do we ask this?", "action" to "next", "variant" to "text",
                    "button_height" to 24, "element_width" to "auto", "horizontal_align" to "left", "style" to mapOf("font_size" to 13),
                ),
                mapOf(
                    "id" to "row", "type" to "row", "row_direction" to "horizontal", "spacing" to 6,
                    "children" to listOf(
                        mapOf("id" to "t", "type" to "text", "text" to "Prefer to sign in later?", "style" to mapOf("font_size" to 14, "alignment" to "right")),
                        mapOf("id" to "skip", "type" to "button", "text" to "Skip", "action" to "next", "variant" to "text", "button_height" to 24, "element_width" to "auto", "style" to mapOf("font_size" to 14)),
                    ),
                ),
            ),
        )
        val why = textBounds("Why do we ask this?")
        assertTrue("the label is its full line height (h=${why.bottom - why.top})", (why.bottom - why.top).value >= 14f)
        val skip = textBounds("Skip")
        assertTrue("the Skip label is drawn (h=${skip.bottom - skip.top}, w=${skip.right - skip.left})", (skip.bottom - skip.top).value >= 14f && (skip.right - skip.left).value > 10f)
    }

    /** #7 — an `auto`-width centre-tail bubble hugs its copy. Control: an unsized bubble spans the width. */
    @Test
    fun anAutoWidthBubbleHugsItsCopy() {
        show(
            blocks(
                mapOf("id" to "hug", "type" to "speech_bubble", "text" to "Hi there!", "element_width" to "auto", "horizontal_align" to "center", "field_config" to mapOf("bubble_tail" to "center")),
                mapOf("id" to "wide", "type" to "speech_bubble", "text" to "Hi there!", "field_config" to mapOf("bubble_tail" to "center")),
            ),
        )
        val hugTail = bounds("appdna_bubble_tail_hug")
        val wideTail = bounds("appdna_bubble_tail_wide")
        val hugText = bounds("appdna_bubble_text_hug")
        assertTrue("the hugging bubble's copy is short (w=${hugText.right - hugText.left})", (hugText.right - hugText.left).value < 150f)
        // Both tails are centred under their bubble; the hugging bubble is centred on the column, so both line up.
        assertEquals((wideTail.left + wideTail.right).value / 2f, (hugTail.left + hugTail.right).value / 2f, 2f)
    }

    /** #9 — a spacer drawn as a pill (container fill) in a 4:1 row has width and its fill. */
    @Test
    fun aSpacerPillInARowHasWidth() {
        show(
            blocks(
                mapOf(
                    "id" to "r0", "type" to "row", "column_ratios" to "4:1",
                    "children" to listOf(
                        mapOf("id" to "r0_l", "type" to "text", "text" to "Rent"),
                        mapOf("id" to "r0_p", "type" to "spacer", "spacer_height" to 22, "field_config" to mapOf("container_bg_color" to "#F1EEE8", "container_corner_radius" to 11)),
                    ),
                ),
            ),
        )
        val pill = bounds("appdna_block_r0_p")
        assertTrue("the pill is as wide as its column (w=${pill.right - pill.left})", (pill.right - pill.left).value > 40f)
        assertEquals(22f, (pill.bottom - pill.top).value, 1f)
    }

    /** #3 — a vertical wheel's values draw in the authored text colour, not the pale highlight (band) colour. */
    @Test
    fun aVerticalWheelDrawsValuesInTheTextColour() {
        show(
            blocks(
                mapOf(
                    "id" to "year", "type" to "wheel_picker", "field_id" to "birth_year", "min_value" to 1990, "max_value" to 2010,
                    "step_value" to 1, "default_value" to 2000, "visible_items" to 7, "highlight_color" to "#F0EFEB",
                    "wheel_orientation" to "vertical", "style" to mapOf("font_size" to 22, "color" to "#3A3A3A"),
                ),
            ),
        )
        val node = compose.onNodeWithText("2000", useUnmergedTree = true).fetchSemanticsNode()
        val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
        val ink = layout.first().layoutInput.style.color
        assertEquals("the selected value is drawn in style.color", Color(0xFF3A3A3A), ink)
        val neighbour = compose.onNodeWithText("1999", useUnmergedTree = true).fetchSemanticsNode()
        val nLayout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        neighbour.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(nLayout)
        assertEquals("a neighbour is the text colour, faded", Color(0xFF3A3A3A).copy(alpha = 0.45f), nLayout.first().layoutInput.style.color)
    }

    /**
     * #4 — the renderer hands a ZWJ emoji to the text engine whole. If the frame shows two glyphs, the harness font
     * lacks the sequence; a device's emoji font draws it as one.
     */
    @Test
    fun aZwjEmojiIsPassedToTheTextEngineWhole() {
        val zwj = "🧑‍💻"
        show(
            blocks(
                mapOf(
                    "id" to "job", "type" to "input_select", "field_id" to "occupation",
                    "field_config" to mapOf("display_style" to "stacked"),
                    "field_options" to listOf(mapOf("id" to "dev", "label" to "Engineering", "value" to "dev", "icon" to zwj)),
                ),
            ),
        )
        compose.onNodeWithText(zwj, useUnmergedTree = true).assertExists()
        // The harness: Robolectric's host font measures the sequence as its parts (a device font ligates it).
        val paint = android.graphics.Paint().apply { textSize = 40f }
        val whole = paint.measureText(zwj)
        val single = paint.measureText("🧑")
        println("[zwj] harness widths: sequence=$whole single=$single")
    }

    /**
     * #2655 — a centred, non-filling row of [text, auto text button]: the text laid itself out full width first, so the
     * button was 0 wide — not drawn, no accessibility node, a dead end. The button must be drawn AND tappable.
     */
    @Test
    fun anAutoTextButtonBesideTextInANonFillingRowIsDrawnAndTappable() {
        val actions = mutableListOf<String>()
        val list = blocks(
            mapOf(
                "id" to "row", "type" to "row", "row_direction" to "horizontal", "spacing" to 6,
                "row_distribution" to "center", "align_items" to "center", "row_child_fill" to false,
                "children" to listOf(
                    mapOf("id" to "t", "type" to "text", "text" to "Prefer to sign in later?", "style" to mapOf("font_size" to 14, "alignment" to "right")),
                    mapOf(
                        "id" to "skip", "type" to "button", "text" to "Skip", "action" to "next", "variant" to "text",
                        "button_height" to 24, "element_width" to "auto", "style" to mapOf("font_size" to 14, "font_weight" to 700),
                    ),
                ),
            ),
        )
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = list, onAction = { actions.add(it) }, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
        val skip = textBounds("Skip")
        assertTrue("the Skip label has width (w=${skip.right - skip.left})", (skip.right - skip.left).value > 10f)
        assertTrue("the Skip label has height (h=${skip.bottom - skip.top})", (skip.bottom - skip.top).value >= 14f)
        compose.onNodeWithText("Skip", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("tapping Skip runs its action", listOf("next"), actions)
        val prompt = textBounds("Prefer to sign in later?")
        assertTrue("the prompt sits before the button", prompt.right <= skip.left + 1f)
    }
}
