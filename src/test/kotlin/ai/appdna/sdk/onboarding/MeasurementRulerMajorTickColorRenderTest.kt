package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A measurement ruler's `major_tick_color`, RENDERED through the real [MeasurementWheelBlock] and read back as pixels:
 * with green minor ticks and magenta majors the ruler lays down magenta (red before: every tick drew `tick_color`).
 * CONTROL in the same file: unset draws no magenta and the green ticks are visible, so the harness can see a tick.
 * Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MeasurementRulerMajorTickColorRenderTest {
    @org.junit.Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val units = listOf(
        mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0),
    )

    /** (magenta, green) pixel counts of the ruler. */
    private fun ink(extra: Map<String, Any>): Pair<Int, Int> {
        val cfg = mapOf<String, Any>("measurement_type" to "weight", "measurement_style" to "ruler", "measurement_default" to 77,
            "unit_default" to "kg", "units" to units, "ruler_labels" to false, "tick_color" to "#00C000",
            "needle_color" to "#0000FF", "major_tick_interval" to 10) + extra
        val block = ContentBlock(id = "w", type = "wheel_picker", field_id = "weight", field_config = cfg)
        val config = parseMeasurementConfig(block) ?: error("measurement mode must resolve")
        val path = "build/tmp/ruler-major-tick/${extra.hashCode()}.png"
        java.io.File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Box(Modifier.fillMaxWidth().background(Color.White)) { MeasurementWheelBlock(block, config, mutableMapOf()) }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var magenta = 0; var green = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            if (r > 200 && g < 80 && b > 200) magenta++
            if (r < 80 && g > 150 && b < 80) green++
        }
        return magenta to green
    }

    @Test fun authoredMajorTicksTakeTheirOwnColour() {
        val (magenta, green) = ink(mapOf("major_tick_color" to "#FF00FF"))
        assertTrue("major ticks drawn magenta: $magenta", magenta > 50)
        assertTrue("minor ticks still green: $green", green > 50)
    }

    @Test fun controlUnsetOrBlankKeepsEveryTickInTickColor() {
        for (extra in listOf(emptyMap(), mapOf<String, Any>("major_tick_color" to "  "))) {
            val (magenta, green) = ink(extra)
            assertTrue("no magenta when unset: $magenta", magenta == 0)
            assertTrue("the harness sees the ticks: $green", green > 50)
        }
    }
}
