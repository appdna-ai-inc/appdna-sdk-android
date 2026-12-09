package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
 * A badge authored to overhang its block (a chip offset past a tile's edge, inside a row that only carries side margins
 * in its `block_style`) is drawn whole, as iOS and the console draw it. Before, `block_style` clipped every block to its
 * box even with no corner radius, so the part of the chip past the row's edge was cut off.
 *
 * Read off a real render of `ContentBlockRendererView`: red badge ink to the right of the row's own box. THE CONTROL: the
 * same row with `border_radius: 12` is a rounded box, which does clip, and no red is found past its edge; so the reader
 * is not finding red that was never clipped in either case.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class BlockStyleOverhangRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0

    private fun row(radius: Int?): ContentBlock {
        val style = buildMap<String, Any> { put("margin_left", 60); put("margin_right", 60); if (radius != null) put("border_radius", radius) }
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "r", "type" to "row", "row_direction" to "vertical", "spacing" to 0, "block_style" to style,
            "children" to listOf(
                mapOf("id" to "label", "type" to "text", "text" to "Row edge", "style" to mapOf("font_size" to 14)),
                mapOf("id" to "st", "type" to "stack", "height" to 60, "alignment" to "top_center", "stack_children" to listOf(
                    mapOf("id" to "chip", "type" to "badge", "badge_text" to "OVERHANGING CHIP", "badge_bg_color" to "#FF0000",
                        "badge_text_color" to "#FF0000", "field_config" to mapOf("stack_align" to "top_trailing", "stack_offset_x" to 50)),
                )),
            ),
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    /** Red pixels to the right of the row's box (the row is the label's width: a vertical row fills its column). */
    private fun redPastEdge(radius: Int?): Int {
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White)) {
                ContentBlockRendererView(blocks = listOf(row(radius)), onAction = {}, toggleValues = mutableMapOf())
            }
        }
        compose.waitForIdle()
        val label = compose.onNodeWithText("Row edge", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val path = "build/tmp/overhang/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val px = 2f
        // the row's right edge: the root width minus its 60 dp right margin
        val rowRight = ((393f - 60f) * px).toInt()
        val top = (label.top.value * px).toInt()
        var n = 0
        for (y in maxOf(0, top) until minOf(bmp.height, top + (120 * px).toInt())) for (x in rowRight + 4 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            if (r > 200 && g < 80 && b < 80) n++
        }
        return n
    }

    @Test fun aSquareBlockStyleDrawsTheOverhangingChipWhole() {
        val n = redPastEdge(null)
        println("[g10a2] square block_style: $n red px past the row edge")
        assertTrue("the chip past the row's edge was clipped ($n px)", n > 50)
    }

    @Test fun controlARoundedBlockStyleStillClips() {
        val n = redPastEdge(12)
        println("[g10a2] rounded block_style: $n red px past the row edge")
        assertEquals("control: a rounded box clips its content", 0, n)
    }
}
