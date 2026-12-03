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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2826 — a date wheel's `wheel_selected_font_size` and `wheel_row_scale`, by the REAL renderer read back as pixels. In
 * the year column the band row is green and the rows below it blue: the band row's ink height is its size, and a blue
 * row's ink width is its horizontal scale. RED before: the band row was drawn at `font_size` whatever was authored, and a
 * curved row shrank on both axes, so the row two below the band was narrower than the one next to it. THE CONTROLS (same
 * file): unset, the band row is the control's height and the far row is narrower. Mirrors iOS `WheelRowsRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class WheelRowsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val current = androidx.compose.runtime.mutableStateOf<ContentBlock?>(null)
    private var started = false

    private data class Ink(val bandHeight: Float, val widthsBelow: List<Float>)

    private fun ink(fc: Map<String, Any>, name: String): Ink {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
            default_date_value = "2000-01-15", min_date = "1950-01-01", max_date = "2025-12-31", highlight_color = "#00FF00",
            wheel_height = 260.0, font_size = 19.0,
            field_config = mapOf("wheel_text_color" to "#0000FF", "picker_variant" to "wheel", "wheel_column_order" to "dmy",
                "wheel_row_height" to 33, "wheel_row_angle" to 20) + fc)
        // One setContent per test (Compose allows no second); a later look swaps the block the same tree draws.
        current.value = block
        if (!started) {
            started = true
            compose.setContent {
                Box(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 40.dp)) {
                    androidx.compose.runtime.key(current.value) { current.value?.let { DateWheelPickerBlock(it, mutableMapOf()) } }
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val col = compose.onNodeWithTag("date_wheel.year").fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/wheel-rows/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        val xs = col.left.toInt() until col.right.toInt().coerceAtMost(bmp.width)
        fun px(x: Int, y: Int) = bmp.getPixel(x, y).let { Triple(android.graphics.Color.red(it), android.graphics.Color.green(it), android.graphics.Color.blue(it)) }
        val blue = { p: Triple<Int, Int, Int> -> p.third - p.first > 40 && p.third - p.second > 40 }
        val green = { p: Triple<Int, Int, Int> -> p.second - p.first > 120 && p.second - p.third > 120 }
        val greenRows = (col.top.toInt() until col.bottom.toInt().coerceAtMost(bmp.height)).count { y -> xs.any { green(px(it, y)) } }
        val mid = ((col.top + col.bottom) / 2).toInt()
        val widths = ArrayList<Float>()
        var inRun = false; var lo = Int.MAX_VALUE; var hi = Int.MIN_VALUE
        for (y in (mid + 24) until col.bottom.toInt().coerceAtMost(bmp.height)) {
            val on = xs.filter { blue(px(it, y)) }
            if (on.isNotEmpty()) { inRun = true; lo = minOf(lo, on.first()); hi = maxOf(hi, on.last()) }
            else if (inRun) { widths += (hi - lo + 1) / 2f; inRun = false; lo = Int.MAX_VALUE; hi = Int.MIN_VALUE }
        }
        return Ink(greenRows / 2f, widths)
    }

    @Test fun theBandRowTakesTheSelectedFontSize() {
        val control = ink(emptyMap(), "control").bandHeight
        val big = ink(mapOf("wheel_selected_font_size" to 30), "big").bandHeight
        assertTrue("the harness sees the band row's ink ($control)", control > 5f)
        assertEquals(30.0 / 19.0, (big / control).toDouble(), 0.15)
    }

    @Test fun verticalSquashKeepsTheFarRowsWidth() {
        val rows = ink(mapOf("wheel_row_scale" to "vertical"), "vertical").widthsBelow
        assertTrue("two rows below the band are drawn ($rows)", rows.size >= 2)
        // no shrink: the digits' own widths differ by a few percent (2001 vs 2002); uniform would be 0.815
        assertEquals(1.0, (rows[1] / rows[0]).toDouble(), 0.12)
    }

    @Test fun theControlUnsetShrinksTheFarRowUniformly() {
        val rows = ink(emptyMap(), "uniform").widthsBelow
        assertTrue("two rows below the band are drawn ($rows)", rows.size >= 2)
        // cos 40° / cos 20° = 0.815
        assertEquals(0.815, (rows[1] / rows[0]).toDouble(), 0.08)
    }
}
