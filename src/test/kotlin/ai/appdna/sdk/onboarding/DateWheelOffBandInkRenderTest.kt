package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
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

/**
 * A date wheel's rows off the band draw the authored ink at 0.55, as iOS (`ThemedDateWheel.styleRows`) and the console
 * preview (`opacity: 0.55`) do; the band's row takes `highlight_color` at full strength. Read back as pixels from the REAL
 * renderer: black ink (`text_color`) on white, so the darkest pixel of the row above the band is ~0.45 x 255 when faded.
 * RED before: the authored ink drew at full strength (darkest pixel ~0), every row as strong as the band.
 * THE CONTROLS: the row above the band is drawn at all (its darkest pixel is well below the white page), and the band's
 * row is the full highlight green.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelOffBandInkRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun rowsOffTheBandDrawTheAuthoredInkAt055() {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
            default_date_value = "2000-01-15", min_date = "1950-01-01", max_date = "2025-12-31", highlight_color = "#00FF00",
            text_color = "#000000", wheel_height = 200.0, font_size = 19.0,
            field_config = mapOf("picker_variant" to "wheel", "wheel_column_order" to "dmy", "wheel_band_color" to "#FFFFFF"))
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 40.dp)) { DateWheelPickerBlock(block, mutableMapOf()) }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val col = compose.onNodeWithTag("date_wheel.year").fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/date-wheel-offband/frame.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        val mid = ((col.top + col.bottom) / 2).toInt()
        val row = 80 // a 40dp row at xhdpi
        var aboveDarkest = 255; var bandGreen = 0
        for (x in col.left.toInt() until col.right.toInt().coerceAtMost(bmp.width)) {
            for (y in (mid - row / 2 - row) until (mid - row / 2)) {
                val c = bmp.getPixel(x, y)
                aboveDarkest = minOf(aboveDarkest, maxOf(android.graphics.Color.red(c), android.graphics.Color.green(c), android.graphics.Color.blue(c)))
            }
            for (y in (mid - row / 2) until (mid + row / 2)) {
                val c = bmp.getPixel(x, y)
                if (android.graphics.Color.red(c) < 60 && android.graphics.Color.blue(c) < 60) bandGreen = maxOf(bandGreen, android.graphics.Color.green(c))
            }
        }
        assertTrue("control: the band row is the full highlight green ($bandGreen)", bandGreen >= 235)
        assertTrue("control: the row above the band is drawn ($aboveDarkest)", aboveDarkest < 200)
        // 0.55 black over white = 0.45 x 255 = ~115 at the glyph's core; full-strength ink is ~0.
        assertTrue("the row above the band draws the ink at 0.55 (darkest $aboveDarkest, expected ~115)", aboveDarkest in 95..140)
    }
}
