package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #3147: a `row` of an `icon` with a px `element_width` and a text with a `%` width, which is the "icon + text" info row
 * generated onboarding uses for notes, tips and the plan summary. On Android the icon filled the whole row and the
 * text got 0 width: an empty box, with no text drawn and no accessibility node (G11 run 4, screens 2, 9 and 15).
 *
 * Measured on the REAL renderer: the text node exists, is displayed, starts right of the icon, and has real width.
 * CONTROL in the same file: the same text with NO icon beside it is drawn (the harness can see the text).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class IconTextRowRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private fun render(children: List<Map<String, Any>>) {
        val row = mapOf(
            "id" to "r", "type" to "row", "row_child_fill" to false, "vertical_align" to "center", "horizontal_align" to "left",
            "row_distribution" to "start", "children" to children,
            "block_style" to mapOf("padding_top" to 16, "padding_left" to 16, "padding_right" to 16, "padding_bottom" to 16,
                "border_radius" to 16, "background_color" to "#F3F7F5"),
        )
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(row)))
            ?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(1_000)
    }

    private fun icon(width: String) = mapOf(
        "id" to "i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to "flag", "color" to "#1E6B4E"),
        "icon_size" to 24, "element_width" to width, "icon_alignment" to "center",
        "block_style" to mapOf("padding_top" to 12, "padding_left" to 12, "padding_right" to 12, "padding_bottom" to 12,
            "border_radius" to 24, "background_color" to "#E6F0EB"),
    )

    @Test
    fun `an icon of 48px beside a rich text of 80 percent - the text is drawn with real width`() {
        render(listOf(icon("48px"), mapOf("id" to "t", "type" to "rich_text", "element_width" to "80%",
            "markdown_content" to "What it is for\n\n**Synthetic value**", "block_style" to mapOf("margin_left" to 12))))
        val node = compose.onNodeWithText("Synthetic value", substring = true, useUnmergedTree = true)
        node.assertIsDisplayed()
        val b = node.getUnclippedBoundsInRoot()
        println("MEASURE rich text in icon row: left=${b.left} width=${b.right - b.left}")
        assertTrue("the text must have real width beside the icon (width ${b.right - b.left})", b.right - b.left > Dp(100f))
        assertTrue("the text must start right of the 48 dp icon (left ${b.left})", b.left > Dp(48f))
    }

    @Test
    fun `an icon of 40px beside a text of 78 percent - the text is drawn with real width`() {
        render(listOf(icon("40px"), mapOf("id" to "t", "type" to "text", "element_width" to "78%",
            "text" to "Small steady synthetic payments add up.", "style" to mapOf("font_size" to 17))))
        val node = compose.onNodeWithText("Small steady synthetic payments add up.", useUnmergedTree = true)
        node.assertIsDisplayed()
        val b = node.getUnclippedBoundsInRoot()
        println("MEASURE text in icon row: left=${b.left} width=${b.right - b.left}")
        assertTrue("the text must have real width beside the icon (width ${b.right - b.left})", b.right - b.left > Dp(100f))
    }

    @Test
    fun `control - the same text with no icon beside it is drawn`() {
        render(listOf(mapOf("id" to "t", "type" to "text", "element_width" to "78%", "text" to "Small steady synthetic payments add up.")))
        val b = compose.onNodeWithText("Small steady synthetic payments add up.", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("MEASURE control text alone: width=${b.right - b.left}")
        assertTrue("control: the harness sees the text (width ${b.right - b.left})", b.right - b.left > Dp(100f))
    }

    /** The generated plan-summary row: element_height 72, 16 padding, a 48px icon, and a two-paragraph rich text. */
    @Test
    fun `a row with element_height 72 grows to show both lines of its text`() {
        val row = mapOf(
            "id" to "r", "type" to "row", "row_child_fill" to false, "vertical_align" to "center", "element_height" to "72",
            "element_width" to "100%", "children" to listOf(icon("48px"), mapOf("id" to "t", "type" to "rich_text", "element_width" to "80%",
                "markdown_content" to "Synthetic label\n\n**Synthetic answer one, answer two**", "block_style" to mapOf("margin_left" to 12),
                "style" to mapOf("font_size" to 15, "line_height" to 1.3))),
            "block_style" to mapOf("padding_top" to 16, "padding_left" to 16, "padding_right" to 16, "padding_bottom" to 16,
                "border_radius" to 16, "background_color" to "#F3F7F5"),
        )
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(row)))
            ?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(1_000)
        val b = compose.onNodeWithText("Synthetic answer", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val h = b.bottom - b.top
        println("MEASURE plan-summary rich text height=$h (two paragraphs at 15 sp need > 40 dp)")
        assertTrue("both paragraphs must be laid out, not clipped to the fixed 72 dp row (text height $h)", h > Dp(45f))
    }

    /** #3150 (owner, 8 Dec 2026): the 12 dp start inset only in a row with no left padding. Three rows in ONE composition:
     *  a text alone (the base x), an unpadded icon row, a padded (16) icon row. Measured: where each text starts. */
    private fun insetRows(): Triple<Dp, Dp, Dp> {
        fun row(id: String, label: String, withIcon: Boolean, padLeft: Int?): Map<String, Any> {
            val style = mutableMapOf<String, Any>("background_color" to "#F3F7F5"); if (padLeft != null) style["padding_left"] = padLeft
            val kids = (if (withIcon) listOf(icon("48px") + mapOf("id" to "i$id")) else emptyList()) +
                listOf(mapOf("id" to "t$id", "type" to "text", "element_width" to "70%", "text" to label))
            return mapOf("id" to id, "type" to "row", "row_child_fill" to false, "vertical_align" to "center", "children" to kids, "block_style" to style)
        }
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
            row("a", "Inset base text", false, null), row("b", "Inset bare text", true, null), row("c", "Inset padded text", true, 16))))
            ?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(1_000)
        fun left(t: String) = compose.onNodeWithText(t, useUnmergedTree = true).getUnclippedBoundsInRoot().left
        return Triple(left("Inset base text"), left("Inset bare text"), left("Inset padded text"))
    }

    @Test
    fun `a padded row places its px icon at the padding - no extra inset`() {
        val (base, _, padded) = insetRows()
        println("MEASURE inset padded: base=$base text=$padded (expected base + 16 padding + 48 icon + 8 row gap)")
        assertTrue("padded row: text at base + 16 + 48 + 8 gap (got ${padded - base} past base)", kotlin.math.abs((padded - base).value - 72f) < 1.5f)
    }

    @Test
    fun `an unpadded row keeps the 12 dp inset before its px icon`() {
        val (base, bare, _) = insetRows()
        println("MEASURE inset unpadded: base=$base text=$bare (expected base + 12 inset + 48 icon + 8 row gap)")
        assertTrue("unpadded row: text at base + 12 + 48 + 8 gap (got ${bare - base} past base)", kotlin.math.abs((bare - base).value - 68f) < 1.5f)
    }
}
