package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2807 — a date wheel's `wheel_band_shape` and `wheel_column_layout`, by the REAL renderer. The columns are read from
 * their tagged nodes' bounds; the band (the green highlight at 10% over white) is read back as pixels. RED before: every
 * column took an equal weight of the full width and the band was radius 8, so its corner (4dp in, 2dp down) was tinted.
 * THE CONTROL (same file): unset, the columns still split the wheel and the corner is still tinted, so neither reader
 * reports a change it invents.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class WheelLayoutRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private class Shot(val columns: List<Rect>, val wheel: Rect, val bmp: android.graphics.Bitmap)

    private fun render(fc: Map<String, Any>, name: String): Shot {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "at", picker_mode = "time",
            highlight_color = "#00FF00", wheel_height = 252.0, font_size = 19.0,
            field_config = mapOf("time_format" to "12h", "wheel_text_color" to "#0000FF", "wheel_row_height" to 36, "wheel_selected_font_weight" to 400) + fc)
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White).padding(vertical = 40.dp)) { DateWheelPickerBlock(block, mutableMapOf()) }
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val columns = listOf("hour", "minute", "meridiem").map { compose.onNodeWithTag("date_wheel.$it").fetchSemanticsNode().boundsInRoot }
        val wheel = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/wheel-layout/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return Shot(columns, wheel, android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path"))
    }

    private fun isBand(c: Int): Boolean {
        val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
        return g - r > 8 && g - b > 8 && r > 150
    }

    /** Whether the band's top-left corner, 4dp in from its left edge and 2dp down from its top, is tinted (xhdpi: 2px/dp). */
    private fun cornerIsTinted(s: Shot): Boolean {
        val midY = ((s.columns[0].top + s.columns[0].bottom) / 2).toInt()
        val left = (0 until s.bmp.width).firstOrNull { isBand(s.bmp.getPixel(it, midY)) } ?: return false
        val probeX = left + 36
        val top = (midY downTo 0).firstOrNull { !isBand(s.bmp.getPixel(probeX, it)) }?.plus(1) ?: return false
        return isBand(s.bmp.getPixel(left + 8, top + 4))
    }

    @Test fun aCapsuleBandLeavesItsCornerUntinted() {
        assertFalse(cornerIsTinted(render(mapOf("wheel_band_shape" to "capsule"), "capsule")))
    }

    @Test fun packedColumnsAreContentWideGapApartAndCentred() {
        val s = render(mapOf("wheel_column_layout" to "packed", "wheel_column_gap" to 24), "packed")
        val (h, m, ap) = s.columns
        // Content-wide: each well under a third of the wheel; 24dp (48px at xhdpi) apart.
        for (c in s.columns) assertTrue("a packed column is content-wide (${c.width}px)", c.width < s.wheel.width / 5)
        assertEquals(48f, m.left - h.right, 2f)
        assertEquals(48f, ap.left - m.right, 2f)
        assertEquals("the group is centred", (s.wheel.left + s.wheel.right) / 2, (h.left + ap.right) / 2, 6f)
    }

    @Test fun theControlUnsetKeepsEvenColumnsAndARoundedBand() {
        val s = render(emptyMap(), "unset")
        for (c in s.columns) assertTrue("an even column takes about a third (${c.width}px)", c.width > s.wheel.width / 4)
        assertTrue(cornerIsTinted(s))
    }

    // #2859 — `wheel_band_color`: the band drawn in that colour as authored (a pure magenta), not the green highlight at
    // 10%. RED before: the band was always the highlight. Control: unset, the band reads green-tinted (isBand).
    @Test fun anAuthoredBandColourIsDrawnAsAuthored() {
        val s = render(mapOf("wheel_band_color" to "#FF00FF"), "band-color")
        val midY = ((s.columns[0].top + s.columns[0].bottom) / 2).toInt()
        val magenta = (0 until s.bmp.width).count { x ->
            val c = s.bmp.getPixel(x, midY)
            android.graphics.Color.red(c) > 230 && android.graphics.Color.blue(c) > 230 && android.graphics.Color.green(c) < 30
        }
        assertTrue("the band row is magenta across the wheel ($magenta px)", magenta > s.bmp.width / 3)
    }

    @Test fun theControlUnsetBandIsTheHighlightTint() {
        val s = render(emptyMap(), "band-color-control")
        val midY = ((s.columns[0].top + s.columns[0].bottom) / 2).toInt()
        assertTrue("unset: the band is the green tint", (0 until s.bmp.width).count { isBand(s.bmp.getPixel(it, midY)) } > s.bmp.width / 3)
    }
}
