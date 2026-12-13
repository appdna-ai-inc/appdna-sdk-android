package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A sized text block, plain or as a bordered card panel, (element_width 160, element_height 160) with a block_style background: the console draws the
 * background over the WHOLE sized box (border-box), with the padding inside it. Measured through the real
 * ContentBlockRendererView (xhdpi): the red background's box in dp. It hugged the text (160 x 51). THE CONTROL: the same
 * text with no size keeps its content-height background, so the harness sees a box that is not a sized one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SizedBlockBorderBoxRenderTest {
    private fun box(type: String, sized: Boolean = true): IntArray {
        val b = mutableMapOf<String, Any>("id" to "t", "type" to type, "text" to "Tile", 
            "block_style" to mapOf("background_color" to "#FF0000", "padding_top" to 16, "padding_bottom" to 16, "padding_left" to 16, "padding_right" to 16))
        if (sized) { b["element_width"] = "160"; b["element_height"] = "160" }
        // a "card" here is a bordered, padded text panel (there is no card block type): border 1, radius 16
        if (type == "card") { b["type"] = "text"; b["block_style"] = (b["block_style"] as Map<*, *>) + mapOf("border_width" to 1, "border_color" to "#E5A50A", "border_radius" to 16) }
        val block = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(b)))
            ?.config?.content_blocks?.firstOrNull() ?: error("no block")
        val path = "build/tmp/tile-probe/$type-${System.nanoTime()}.png"; File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Box(Modifier.width(390.dp).background(Color.White)) { ContentBlockRendererView(blocks = listOf(block), onAction = {}, toggleValues = mutableMapOf()) }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val bl = p and 0xFF
            if (r > 220 && g < 40 && bl < 40) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        }
        val out = intArrayOf((x1 - x0 + 1) / 2, (y1 - y0 + 1) / 2)
        println("[g10a3-3267] $type sized=$sized bg: ${out[0]} x ${out[1]} dp")
        return out
    }

    @Test fun textTile() { val (w, h) = box("text").toList(); assertTrue("text bg $w x $h", w in 158..162 && h in 158..162) }
    @Test fun controlAnUnsizedTextHugsItsText() { val (w, h) = box("text", sized = false).toList(); assertTrue("control: unsized text bg $w x $h (expected the column width, text height)", w > 300 && h in 30..80) }
    @Test fun cardTile() { val (w, h) = box("card").toList(); assertTrue("card bg $w x $h", w in 158..162 && h in 158..162) }
}
