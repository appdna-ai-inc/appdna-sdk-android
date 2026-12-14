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
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 block looks drawn by the REAL renderer (`ContentBlockRendererView`), each with a control in the same test:
 * the same block with nothing authored draws what it always drew.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class BlockLooksRenderTest {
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

    @Test
    fun buttonIconSitsAfterTheLabelWhenTrailingAndBeforeItWhenLeading() {
        show(
            blocks(
                mapOf(
                    "id" to "t", "type" to "button", "text" to "Continue", "element_width" to "auto",
                    "field_config" to mapOf(
                        "button_icon" to mapOf("library" to "lucide", "name" to "circle-arrow-right"),
                        "button_icon_position" to "trailing",
                    ),
                ),
            ),
        )
        val label = compose.onNodeWithText("Continue", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val icon = compose.onNodeWithTag("appdna_button_icon_t", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("trailing icon right of the label: icon ${icon.left} label ${label.right}", icon.left >= label.right)
        // The tag sits inside the gap padding (padding → testTag → size), so the node is the 20dp icon itself.
        assertEquals(20f, (icon.right - icon.left).value, 0.6f)
    }

    @Test
    fun leadingIconAndTheNoIconControl() {
        show(
            blocks(
                mapOf(
                    "id" to "l", "type" to "button", "text" to "Go",
                    "field_config" to mapOf("button_icon" to mapOf("library" to "material", "name" to "arrow_forward", "size" to 24)),
                ),
                mapOf("id" to "plain", "type" to "button", "text" to "Plain"),
            ),
        )
        val label = compose.onNodeWithText("Go", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val icon = compose.onNodeWithTag("appdna_button_icon_l", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("leading icon left of the label", icon.right <= label.left)
        // Control: the plain button has no icon node at all.
        assertEquals(0, compose.onAllNodesWithTag("appdna_button_icon_plain", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun aChunkyEdgeAddsItsWidthUnderTheButtonAndTheOptionCards() {
        show(
            blocks(
                mapOf("id" to "plain", "type" to "button", "text" to "Plain", "bg_color" to "#58CC02"),
                mapOf(
                    "id" to "chunky", "type" to "button", "text" to "Chunky", "bg_color" to "#58CC02",
                    "field_config" to mapOf("border_bottom_width" to 6),
                ),
                mapOf(
                    "id" to "sel", "type" to "input_select", "field_id" to "lvl",
                    "field_config" to mapOf("display_style" to "stacked", "border_bottom_width" to 4, "border_color" to "#E5E5E5"),
                    "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a")),
                ),
                mapOf(
                    "id" to "sel0", "type" to "input_select", "field_id" to "lvl0",
                    "field_config" to mapOf("display_style" to "stacked", "border_color" to "#E5E5E5"),
                    "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a")),
                ),
            ),
        )
        fun h(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot().let { it.bottom - it.top }.value
        assertEquals("the button grows by the edge", 6f, h("appdna_block_chunky") - h("appdna_block_plain"), 0.6f)
        assertEquals("the option card grows by the edge", 4f, h("appdna_block_sel") - h("appdna_block_sel0"), 0.6f)
    }

    /**
     * `bubble_corner_radius`, read off pixels: how far in the fill starts 3 under the bubble's top, for a circle of that radius
     * (16 unset: 6.7; 30: 16.9; 0: 0). Four lines of copy, so half the bubble's height does not cap the 30.
     */
    @Test
    fun aBubblesCornerRadiusIsDrawnAndUnsetKeeps16() {
        fun bubble(id: String, color: String, radius: Int?) = mapOf(
            "id" to id, "type" to "speech_bubble", "text" to "One\nTwo\nThree\nFour", "bg_color" to color,
            "field_config" to (if (radius == null) emptyMap() else mapOf("bubble_corner_radius" to radius)),
        )
        show(blocks(bubble("a", "#0000FF", null), bubble("b", "#FF0000", 30), bubble("c", "#00FF00", 0)))
        val path = "build/bubble-corner.png"
        java.io.File(path).delete()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val scale = b.width / 390f
        fun inset(rgb: Int): Float {
            fun left(y: Int) = (0 until b.width).firstOrNull { b.getPixel(it, y) and 0xFFFFFF == rgb }
            val top = (0 until b.height).first { left(it) != null }
            val edge = (0 until b.height).mapNotNull { left(it) }.min()
            return (left(top + (3 * scale).toInt())!! - edge) / scale
        }
        val got = listOf(0x0000FF, 0xFF0000, 0x00FF00).map { inset(it) }
        println("[bubble-corner] unset/30/0 -> $got")
        assertEquals("unset keeps 16", 6.7f, got[0], 1.2f)
        assertEquals("30 is drawn", 16.9f, got[1], 1.5f)
        assertEquals("0 is square", 0f, got[2], 0.6f)
    }

    /**
     * `bubble_line_height` and the two `bubble_padding_*`: the body is exactly lines x line height x size + twice the vertical
     * space high, the first and the last line included, and the copy starts the horizontal space in. Control: nothing authored
     * keeps 12 and 16.
     */
    @Test
    fun aBubblesLineHeightAndInnerSpaceAreDrawnExactly() {
        fun bubble(id: String, lines: Int, authored: Boolean) = mapOf("id" to id, "type" to "speech_bubble", "text" to (1..lines).joinToString("\n") { "Line $it" },
            "field_config" to (mapOf<String, Any>("bubble_font_size" to 19) + if (authored) mapOf("bubble_line_height" to 1.45, "bubble_padding_vertical" to 14, "bubble_padding_horizontal" to 21.5) else emptyMap()))
        show(blocks(bubble("a1", 1, true), bubble("a2", 2, true), bubble("a3", 3, true), bubble("u2", 2, false)))
        fun body(id: String) = compose.onNodeWithTag("appdna_bubble_body_$id", useUnmergedTree = true).getUnclippedBoundsInRoot()
        fun text(id: String) = compose.onNodeWithTag("appdna_bubble_text_$id", useUnmergedTree = true).getUnclippedBoundsInRoot()
        for (n in 1..3) {
            val h = (body("a$n").bottom - body("a$n").top).value
            println("[bubble-space] $n line(s): $h")
            // Compose draws a line on whole pixels, rounded up: 27.55 is 28 at this density, the same on every line
            assertEquals("$n lines", n * 28f + 28f, h, 0.6f)
        }
        assertEquals("21.5 at the side", 21.5f, (text("a2").left - body("a2").left).value, 0.6f)
        assertEquals("14 above", 14f, (text("a2").top - body("a2").top).value, 0.6f)
        println("[bubble-space] unset, 2 lines: ${(body("u2").bottom - body("u2").top).value}")
        assertEquals("CONTROL: 16 at the side", 16f, (text("u2").left - body("u2").left).value, 0.6f)
        assertEquals("CONTROL: 12 above", 12f, (text("u2").top - body("u2").top).value, 0.6f)
    }

    /** A dashed border's dash and gap, read along the top edge of a square box. Control: unset is 8 and 4. */
    @Test
    fun aDashedBordersDashAndGapAreDrawn() {
        fun box(id: String, color: String, extra: Map<String, Any>) = mapOf("id" to id, "type" to "text", "text" to "Boxed",
            "block_style" to (mapOf<String, Any>("border_style" to "dashed", "border_width" to 2, "border_color" to color, "padding_top" to 20, "padding_bottom" to 20) + extra))
        show(blocks(box("a", "#FF0000", emptyMap()), box("b", "#0000FF", mapOf("border_dash_length" to 5.5, "border_dash_gap" to 5))))
        val path = "build/border-dash.png"
        java.io.File(path).delete()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val scale = b.width / 390f
        /** The median run of ink and of no ink along the first row that holds the colour, in dp. */
        fun runs(rgb: Int): Pair<Float, Float> {
            fun hit(x: Int, y: Int): Boolean { val p = b.getPixel(x, y); return if (rgb == 0xFF0000) (p and 0xFF) < 128 && (p shr 16 and 0xFF) > 128 else (p shr 16 and 0xFF) < 128 && (p and 0xFF) > 128 }
            val y = (0 until b.height).first { yy -> (0 until b.width).count { hit(it, yy) } > b.width / 4 }
            val on = mutableListOf<Int>(); val off = mutableListOf<Int>(); var start = 0; var last = hit(0, y)
            for (x in 1 until b.width) { val h = hit(x, y); if (h != last) { (if (last) on else off) += x - start; start = x; last = h } }
            return on.drop(1).dropLast(1).sorted().let { it[it.size / 2] } / scale to off.drop(1).sorted().let { it[it.size / 2] } / scale
        }
        val unset = runs(0xFF0000); val authored = runs(0x0000FF)
        println("[border-dash] unset=$unset authored=$authored")
        assertEquals("CONTROL: 8 on", 8f, unset.first, 0.6f); assertEquals("CONTROL: 4 off", 4f, unset.second, 0.6f)
        assertEquals("5.5 on", 5.5f, authored.first, 0.6f); assertEquals("5 off", 5f, authored.second, 0.6f)
    }

    @Test
    fun aLeadingTailSitsBeforeTheBubbleAndOverlapsItByTheBorder() {
        show(
            blocks(
                mapOf(
                    "id" to "lb", "type" to "speech_bubble", "text" to "Pick a [goal](color:58CC02) today",
                    "field_config" to mapOf("bubble_tail" to "leading", "bubble_border_width" to 2, "bubble_font_size" to 18),
                ),
                mapOf("id" to "plain", "type" to "speech_bubble", "text" to "Hello"),
            ),
        )
        val tail = compose.onNodeWithTag("appdna_bubble_tail_lb", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text = compose.onNodeWithTag("appdna_bubble_text_lb", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the tail is left of the copy", tail.right <= text.left)
        // tail_length 9 + border 2 drawn (2 of it under the bubble's edge; the slot it takes in the row is 9).
        assertEquals(11f, (tail.right - tail.left).value, 0.6f)
        assertEquals("vertically centred on the bubble", (text.top + text.bottom).value / 2f, (tail.top + tail.bottom).value / 2f, 2f)
        // The colour run draws as the plain words.
        compose.onNodeWithText("Pick a goal today", useUnmergedTree = true).assertExists()
        // Control: the plain bubble keeps its tail UNDER the copy.
        val plainTail = compose.onNodeWithTag("appdna_bubble_tail_plain", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val plainText = compose.onNodeWithTag("appdna_bubble_text_plain", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("default tail below the copy", plainTail.top >= plainText.bottom)
        assertEquals(9f, (plainTail.bottom - plainTail.top).value, 0.6f)
    }

    @Test
    fun anImageBledToTheSidesIsWiderByTheStepInsetOnEachSide() {
        show(
            blocks(
                mapOf("id" to "plain", "type" to "image", "image_url" to "https://example.com/a.png", "alt" to "plain image", "height" to 120),
                mapOf(
                    "id" to "bled", "type" to "image", "image_url" to "https://example.com/a.png", "alt" to "bled image", "height" to 120,
                    "field_config" to mapOf("bleed_sides" to true),
                ),
            ),
        )
        val plain = compose.onNodeWithContentDescription("plain image", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val bled = compose.onNodeWithContentDescription("bled image", useUnmergedTree = true).getUnclippedBoundsInRoot()
        // `surfaceColumnWidthDp()` is composable; the column here is the whole w390dp screen.
        val inset = BlockFullBleed.stepHorizontalInset(390.0).toFloat()
        assertEquals("left reaches out by the step inset", plain.left.value - inset, bled.left.value, 1f)
        assertEquals("right reaches out by the step inset", plain.right.value + inset, bled.right.value, 1f)
    }

    @Test
    fun aStackedRowDrawsAFlushTrailingImageAndAChevron() {
        show(
            blocks(
                mapOf(
                    "id" to "s", "type" to "input_select", "field_id" to "kit",
                    "field_config" to mapOf(
                        "display_style" to "stacked", "option_image_position" to "trailing_flush",
                        "option_image_size" to 88, "option_height" to 88, "option_accessory" to "chevron",
                    ),
                    "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a", "image_url" to "https://example.com/a.png")),
                ),
            ),
        )
        val card = compose.onNodeWithTag("option.0.row.bg", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val image = compose.onNodeWithTag("option.0.image", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val chevron = compose.onNodeWithTag("option.0.chevron", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("flush with the card's trailing edge", card.right.value, image.right.value, 0.6f)
        assertEquals("the card's full height", (card.bottom - card.top).value, (image.bottom - image.top).value, 0.6f)
        assertEquals(88f, (image.right - image.left).value, 0.6f)
        assertTrue("the chevron sits before the image", chevron.right <= image.left)
    }

    @Test
    fun theDefaultRowKeepsItsLeadingImageAndNoChevron() {
        show(
            blocks(
                mapOf(
                    "id" to "s", "type" to "input_select", "field_id" to "kit",
                    "field_config" to mapOf("display_style" to "stacked"),
                    "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a", "image_url" to "https://example.com/a.png")),
                ),
            ),
        )
        assertEquals(0, compose.onAllNodesWithTag("option.0.chevron", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag("option.0.image", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun roundTwoOptionLooksDrawABoxALibraryIconAndACornerTab() {
        show(
            blocks(
                mapOf(
                    "id" to "s", "type" to "input_select", "field_id" to "kit",
                    "field_config" to mapOf("display_style" to "stacked", "radio_shape" to "square", "option_icon_disc_color" to "#F3F4F6"),
                    "field_options" to listOf(
                        mapOf(
                            "id" to "a", "label" to "Alpha", "value" to "a",
                            "icon_ref" to mapOf("library" to "lucide", "name" to "check"),
                            "badge" to mapOf("text" to "TOP", "position" to "corner_tab"),
                        ),
                    ),
                ),
            ),
        )
        compose.onNodeWithTag("select_indicator_box", useUnmergedTree = true).assertExists()
        val icon = compose.onNodeWithTag("option.0.icon", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the disc is size + 16", 36f, (icon.right - icon.left).value, 0.6f)
        val card = compose.onNodeWithTag("option.0.row.bg", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val badge = compose.onNodeWithTag("option.0.badge", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the tab is flush with the card's right edge", card.right.value, badge.right.value, 0.6f)
        assertEquals("…and its top edge", card.top.value, badge.top.value, 0.6f)
    }

    @Test
    fun aCheckIndicatorShowsOnlyOnceAnOptionIsPicked() {
        show(
            blocks(
                mapOf(
                    "id" to "s", "type" to "input_select", "field_id" to "kit",
                    "field_config" to mapOf("display_style" to "stacked", "selection_indicator" to "check"),
                    "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a"), mapOf("id" to "b", "label" to "Beta", "value" to "b")),
                ),
            ),
        )
        assertEquals(0, compose.onAllNodesWithTag("option.0.check", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithTag("select_indicator_ring", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Beta", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("option.1.check", useUnmergedTree = true).assertExists()
        assertEquals(0, compose.onAllNodesWithTag("option.0.check", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test
    fun anAnswerButtonStoresItsValueBeforeItsAction() {
        val values = androidx.compose.runtime.mutableStateMapOf<String, Any>()
        var seenOnAction: Any? = null
        val list = blocks(
            mapOf(
                "id" to "yes", "type" to "button", "text" to "Yes", "action" to "next",
                "field_config" to mapOf("answer_field" to "likes_games", "answer_value" to "yes"),
            ),
        )
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                ContentBlockRendererView(
                    blocks = list, onAction = { seenOnAction = values["likes_games"] },
                    toggleValues = mutableMapOf(), inputValues = values,
                )
            }
        }
        compose.onNodeWithText("Yes", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("yes", values["likes_games"])
        assertEquals("stored BEFORE the action ran", "yes", seenOnAction)
    }
}
