package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import java.io.File

/**
 * An icon block authored as a TILE: `element_width` 160px x `element_height` 160 (a bare number), a 48 top margin, block_style
 * padding 48 / 40, a 40 radius and a fill, and `icon_size` 56. The console draws a 160 x 160 tile with a 56 glyph inside; the
 * tile is the authored box (its margin outside it) and `icon_size` is the glyph. Rendered through the real `ContentBlockRendererView` (xhdpi,
 * 2 px per dp) and read back as pixels: the tile's fill bounds and the glyph's ink bounds inside it. Synthetic block.
 * THE CONTROL: the same icon with no box keeps its 56 glyph, so the glyph reader is shown to see a 56 glyph at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class IconTileSizeRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun block(tile: Boolean): ContentBlock {
        val b = mutableMapOf<String, Any>("id" to "ic", "type" to "icon", "icon_ref" to mapOf("name" to "layers", "library" to "lucide", "color" to "#1F3D33"),
            "icon_size" to 56)
        if (tile) {
            b["element_width"] = "160px"; b["element_height"] = "160"; b["horizontal_align"] = "center"; b["icon_alignment"] = "center"
            b["block_style"] = mapOf("margin_top" to 48, "padding_top" to 48, "padding_bottom" to 48, "padding_left" to 40, "padding_right" to 40,
                "border_radius" to 40, "background_color" to "#DDE9E4")
        }
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(b)))
            ?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    /** (tile w, tile h, glyph w, glyph h, tile top) in dp; tile = the #DDE9E4 fill, glyph = dark ink. */
    private fun measure(tile: Boolean): List<Int> {
        compose.setContent { Box(Modifier.width(390.dp).background(Color.White)) { ContentBlockRendererView(blocks = listOf(block(tile)), onAction = {}, toggleValues = mutableMapOf()) } }
        val path = "build/tmp/icon-tile/${if (tile) "tile" else "bare"}-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var fx0 = Int.MAX_VALUE; var fx1 = -1; var fy0 = Int.MAX_VALUE; var fy1 = -1
        var gx0 = Int.MAX_VALUE; var gx1 = -1; var gy0 = Int.MAX_VALUE; var gy1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val bl = p and 0xFF
            if (kotlin.math.abs(r - 0xDD) < 6 && kotlin.math.abs(g - 0xE9) < 6 && kotlin.math.abs(bl - 0xE4) < 6) {
                fx0 = minOf(fx0, x); fx1 = maxOf(fx1, x); fy0 = minOf(fy0, y); fy1 = maxOf(fy1, y)
            }
            if (r < 110 && g < 140 && bl < 120) { gx0 = minOf(gx0, x); gx1 = maxOf(gx1, x); gy0 = minOf(gy0, y); gy1 = maxOf(gy1, y) }
        }
        val out = listOf((fx1 - fx0 + 1) / 2, (fy1 - fy0 + 1) / 2, (gx1 - gx0 + 1) / 2, (gy1 - gy0 + 1) / 2, fy0 / 2)
        println("[g10a2] icon ${if (tile) "tile" else "bare"}: tile ${out[0]}x${out[1]} dp at y=${out[4]}, glyph ${out[2]}x${out[3]} dp")
        return out
    }

    @Test fun anAuthoredTileIsTheAuthoredBoxWithTheAuthoredGlyph() {
        val m = measure(tile = true); val tw = m[0]; val th = m[1]; val gw = m[2]; val gh = m[3]
        assertEquals("the 48 top margin sits above the tile", 48, m[4], 3)
        assertEquals("tile width", 160, tw, 3)
        assertEquals("tile height: the painted box fills the whole 160 size (shared contract sized_block, owner: fill the whole box)", 160, th, 3)
        assertTrue("the glyph shrank: ${gw}x$gh dp, authored 56", maxOf(gw, gh) >= 40)
    }

    @Test fun controlABareIconDrawsItsGlyph() {
        val m = measure(tile = false); val gw = m[2]; val gh = m[3]
        assertTrue("control: the reader sees no 56 glyph (${gw}x$gh)", maxOf(gw, gh) >= 40)
    }

    private fun assertEquals(msg: String, expected: Int, actual: Int, tol: Int) =
        assertTrue("$msg: expected $expected ±$tol, was $actual", kotlin.math.abs(expected - actual) <= tol)
}
