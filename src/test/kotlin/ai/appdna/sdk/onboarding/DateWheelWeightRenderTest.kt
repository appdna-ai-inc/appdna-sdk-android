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
 * #2784 — a date wheel's band row takes `field_config.wheel_selected_font_weight`, and every row the authored
 * `font_size`, by the REAL renderer read back as pixels. The band row is drawn in green (`highlight_color`) and the
 * others in blue (`wheel_text_color`), so the band row's ink and the row above it can be told apart.
 *
 * RED before: the band row was bold whatever was authored (so the 400 case carried as much ink as the bold one), and
 * the rows ignored `font_size` (18 in the band, 14 elsewhere), so the band's digits stood ~28% taller than the row above.
 * THE CONTROLS (same file): an authored 700 carries the same ink as unset, which proves the reader measures weight; and
 * unset keeps the 18 / 14 rows, which proves it measures height.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelWeightRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private var frame = 0

    private class Ink(val bandMass: Int, val bandHeight: Int, val aboveHeight: Int)

    /** The wheel on screen; a test that reads several looks swaps it here (a compose rule takes one setContent). */
    private val shown = androidx.compose.runtime.mutableStateOf<ContentBlock?>(null)

    private fun read(fontSize: Double?, fc: Map<String, Any>): Ink {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
            default_date_value = "2000-01-15", min_date = "1950-01-01", max_date = "2025-12-31", highlight_color = "#00FF00",
            wheel_height = 200.0, font_size = fontSize,
            field_config = mapOf("wheel_text_color" to "#0000FF", "picker_variant" to "wheel", "wheel_column_order" to "dmy") + fc)
        val first = shown.value == null
        shown.value = block
        if (first) compose.setContent {
            val current = shown.value
            if (current != null) androidx.compose.runtime.key(current) {
                Box(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 40.dp)) {
                    DateWheelPickerBlock(current, mutableMapOf())
                }
            }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val col = compose.onNodeWithTag("date_wheel.year").fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/date-wheel-weight/frame-${frame++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        val mid = ((col.top + col.bottom) / 2).toInt()
        val row = 80 // a 40dp row at xhdpi
        var mass = 0
        var gTop = Int.MAX_VALUE; var gBottom = -1; var bTop = Int.MAX_VALUE; var bBottom = -1
        for (y in (mid - row / 2 - row) until (mid + row / 2)) for (x in col.left.toInt() until col.right.toInt().coerceAtMost(bmp.width)) {
            val c = bmp.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            if (y >= mid - row / 2 && g - r > 60 && g - b > 60) { mass += g - maxOf(r, b); gTop = minOf(gTop, y); gBottom = maxOf(gBottom, y) }
            if (y < mid - row / 2 && b - r > 40 && b - g > 40) { bTop = minOf(bTop, y); bBottom = maxOf(bBottom, y) }
        }
        return Ink(mass, gBottom - gTop + 1, bBottom - bTop + 1)
    }

    @Test fun anAuthoredRegularWeightCarriesLessInkThanBold() {
        val bold = read(18.0, emptyMap())
        val regular = read(18.0, mapOf("wheel_selected_font_weight" to 400))
        val authoredBold = read(18.0, mapOf("wheel_selected_font_weight" to 700))
        assertTrue("harness control: the band row is drawn (${bold.bandMass})", bold.bandMass > 1000)
        assertEquals("control: an authored 700 is the bold it always was", 1.0, authoredBold.bandMass.toDouble() / bold.bandMass, 0.03)
        assertTrue("a 400 band row (${regular.bandMass}) carries clearly less ink than bold (${bold.bandMass})", regular.bandMass < bold.bandMass * 0.85)
    }

    @Test fun anAuthoredFontSizeDrawsEveryRowAtThatSize() {
        val sized = read(19.0, mapOf("wheel_selected_font_weight" to 400))
        assertTrue("the row above the band is drawn (${sized.aboveHeight})", sized.aboveHeight > 10)
        // "2000" in the band and "1999" above it: the same digits' height at the same size.
        assertEquals(1.0, sized.bandHeight.toDouble() / sized.aboveHeight, 0.08)
    }

    @Test fun theControlUnsetKeepsTheLargerBandRow() {
        val unset = read(null, emptyMap())
        assertTrue("unset: 18 in the band over 14 above (${unset.bandHeight} / ${unset.aboveHeight})", unset.bandHeight.toDouble() / unset.aboveHeight > 1.15)
    }
}
