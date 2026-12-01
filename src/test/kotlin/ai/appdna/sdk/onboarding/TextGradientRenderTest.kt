package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * flows10 — a heading filled with `style.text_gradient`, RENDERED through the real [ContentBlockRendererView] and
 * counted in pixels: a red → blue left-to-right gradient puts red-dominant glyph pixels on the LEFT half of the words
 * and blue-dominant ones on the RIGHT half. Control: the same heading in flat black has neither. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TextGradientRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    /** [redLeft, blueLeft, redRight, blueRight] glyph pixels. */
    private fun render(style: Map<String, Any>, name: String): IntArray {
        val block = mapOf<String, Any>("id" to "hd", "type" to "heading", "text" to "WWWWWW", "style" to style)
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
        val path = "build/tmp/text-gradient/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        // the text's horizontal extent: every non-white pixel
        var minX = bmp.width; var maxX = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.red(c) < 230 || android.graphics.Color.green(c) < 230 || android.graphics.Color.blue(c) < 230) { if (x < minX) minX = x; if (x > maxX) maxX = x }
        }
        val mid = (minX + maxX) / 2
        val out = IntArray(4)
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            val red = r > 150 && b < 110 && g < 110
            val blue = b > 150 && r < 110 && g < 110
            val left = x < mid
            if (red) out[if (left) 0 else 2]++
            if (blue) out[if (left) 1 else 3]++
        }
        return out
    }

    @Test fun aLeftToRightGradientIsRedOnTheLeftAndBlueOnTheRight() {
        val n = render(mapOf("font_size" to 48, "font_weight" to 800, "alignment" to "center",
            "text_gradient" to mapOf("type" to "linear", "angle" to 90, "stops" to listOf(mapOf("color" to "#FF0000", "position" to 0), mapOf("color" to "#0000FF", "position" to 100)))), "gradient")
        assertTrue("red on the left: ${n.toList()}", n[0] > 200)
        assertTrue("blue on the right: ${n.toList()}", n[3] > 200)
        assertTrue("little blue on the left: ${n.toList()}", n[1] < n[0] / 4)
        assertTrue("little red on the right: ${n.toList()}", n[2] < n[3] / 4)
        compose.onAllNodesWithTag("text.gradient", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun controlAFlatHeadingHasNoGradientColours() {
        val n = render(mapOf("font_size" to 48, "font_weight" to 800, "color" to "#000000"), "flat")
        assertEquals(0, n[0] + n[1] + n[2] + n[3])
        compose.onAllNodesWithTag("text.gradient", useUnmergedTree = true).assertCountEquals(0)
    }
}
