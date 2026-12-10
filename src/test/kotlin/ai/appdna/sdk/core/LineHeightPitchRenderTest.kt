package ai.appdna.sdk.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * An authored `line_height` puts two lines `line_height x font_size` apart, as the console draws it. RENDERED (xhdpi, 2 px
 * per dp) through the style the SDK resolves (`StyleEngine.applyTextStyle`) and read back as pixels: the distance between
 * the tops of two identical red lines ("H"). Shared fixture `line_height_pitch` measures the same through the laid-out
 * text. THE CONTROL: a 1.5 line height on the same 30 sp text puts the lines 45 apart, so the reader is seen to move with it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LineHeightPitchRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun pitch(lh: Double): Float {
        val style = StyleEngine.applyTextStyle(TextStyle(color = Color.Red), TextStyleConfig(font_size = 30.0, line_height = lh))
        compose.setContent { Box(Modifier.width(200.dp).background(Color.White)) { Text("H\nH", style = style) } }
        val path = "build/tmp/line-height/${lh}-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val inkRows = (0 until bmp.height).filter { y -> (0 until bmp.width).any { x -> val p = bmp.getPixel(x, y)
            ((p shr 16) and 0xFF) > 200 && ((p shr 8) and 0xFF) < 80 && (p and 0xFF) < 80 } }
        // the two glyph runs: the first ink row, and the first ink row after a gap
        val first = inkRows.first(); val second = inkRows.zipWithNext().first { (a, b) -> b - a > 1 }.second
        val dp = (second - first) / 2f
        println("[g10a2] line_height $lh at 30: line tops $dp dp apart")
        return dp
    }

    @Test fun aTightHeaderLineHeightPitchesTheLinesAtLhTimesSize() {
        val p = pitch(1.03)
        assertTrue("1.03 x 30 = 30.9, drawn $p", kotlin.math.abs(p - 30.9f) <= 1f)
    }

    @Test fun controlALooseLineHeightMovesTheLines() {
        val p = pitch(1.5)
        assertTrue("control: 1.5 x 30 = 45, drawn $p", kotlin.math.abs(p - 45f) <= 1f)
    }
}
