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
 * #2798 — a date wheel's `wheel_row_height` and `wheel_row_angle`, by the REAL renderer read back as pixels. Below the
 * band, the year column's rows are blue; each row's digits form one band of ink, whose height is the row's scale and
 * whose centre is where the row is drawn. RED before: rows were a flat 40dp whatever was authored, so the second row
 * below the band was as tall as the first and two pitches (80dp) from the band. THE CONTROL (same file): unset, the two
 * rows' digits are the same height, so the reader is not reporting a shrink it invents.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class WheelCurveRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    /** (centre dp below the band centre, height dp) of each band of blue ink below the band, nearest first. */
    private fun rowsBelow(fc: Map<String, Any>, name: String): List<Pair<Float, Float>> {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
            default_date_value = "2000-01-15", min_date = "1950-01-01", max_date = "2025-12-31", highlight_color = "#00FF00",
            wheel_height = 260.0, font_size = 19.0,
            field_config = mapOf("wheel_text_color" to "#0000FF", "picker_variant" to "wheel", "wheel_column_order" to "dmy") + fc)
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 40.dp)) { DateWheelPickerBlock(block, mutableMapOf()) }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val col = compose.onNodeWithTag("date_wheel.year").fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/wheel-curve/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        val mid = ((col.top + col.bottom) / 2).toInt()
        val inked = ((mid + 24) until col.bottom.toInt()).map { y ->
            (col.left.toInt() until col.right.toInt().coerceAtMost(bmp.width)).any { x ->
                val c = bmp.getPixel(x, y)
                android.graphics.Color.blue(c) - android.graphics.Color.red(c) > 40 && android.graphics.Color.blue(c) - android.graphics.Color.green(c) > 40
            }
        }
        val out = ArrayList<Pair<Float, Float>>()
        var start = -1
        inked.forEachIndexed { i, on ->
            if (on && start < 0) start = i
            if (!on && start >= 0) { out += ((mid + 24 + (start + i - 1) / 2f) - mid) / 2f to (i - start) / 2f; start = -1 }
        }
        return out
    }

    @Test fun aCurvedWheelShrinksAndBunchesTheRowsAwayFromTheBand() {
        val rows = rowsBelow(mapOf("wheel_row_height" to 33, "wheel_row_angle" to 20), "curved")
        assertTrue("two rows below the band are drawn ($rows)", rows.size >= 2)
        val (c1, h1) = rows[0]; val (c2, h2) = rows[1]
        // cos 40° / cos 20° = 0.815; the flat wheel's ratio is 1.
        assertEquals("the second row is scaled down against the first", 0.815, (h2 / h1).toDouble(), 0.08)
        // Drawn at R·sin(d·20°) from the band, R = 33 / 0.349: 32.3dp and 60.8dp (a flat 33dp pitch would be 33 and 66).
        assertEquals(32.3, c1.toDouble(), 2.5)
        assertEquals(60.8, c2.toDouble(), 2.5)
    }

    @Test fun theControlUnsetKeepsFlatRows() {
        val rows = rowsBelow(emptyMap(), "flat")
        assertTrue("two rows below the band are drawn ($rows)", rows.size >= 2)
        assertEquals(1.0, (rows[1].second / rows[0].second).toDouble(), 0.08)
        assertEquals(40.0, rows[0].first.toDouble(), 2.5)
        assertEquals(80.0, rows[1].first.toDouble(), 2.5)
    }
}
