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
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * PROBE (prints only): a sheet's drag handle authored as a 36-wide horizontal row with a background and a 5-tall spacer
 * inside, centred in a stacked row. Does Android draw it, and how big? Prints the red ink box.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class GrabberRowProbeTest {
    @get:Rule val rule = createComposeRule()
    @Before fun record() { System.setProperty("roborazzi.test.record", "true") }
    @After fun clear() { System.clearProperty("roborazzi.test.record") }

    @Test fun probe() {
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "sheet", "type" to "row", "row_direction" to "vertical", "spacing" to 0,
            "children" to listOf(
                mapOf("id" to "sp0", "type" to "spacer", "spacer_height" to 1),
                mapOf("id" to "grab", "type" to "row", "row_direction" to "horizontal", "horizontal_align" to "center", "element_width" to 36,
                    "field_config" to mapOf("bg_color" to "#FF0000", "corner_radius" to 3),
                    "children" to listOf(mapOf("id" to "gsp", "type" to "spacer", "spacer_height" to 5))),
                mapOf("id" to "sp1", "type" to "spacer", "spacer_height" to 7),
            ),
        ))))?.config?.content_blocks ?: error("did not parse")
        rule.setContent { Box(Modifier.width(300.dp).background(Color.White)) { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf()) } }
        rule.waitForIdle()
        val path = "build/tmp/grabber-probe/frame-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        rule.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if (((p shr 16) and 0xFF) > 200 && ((p shr 8) and 0xFF) < 60 && (p and 0xFF) < 60) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        }
        println("[g10a2] grabber probe: red ink " + (if (x1 < 0) "NONE" else "x $x0..$x1 y $y0..$y1 (${(x1 - x0 + 1) / 2}x${(y1 - y0 + 1) / 2} dp)") + " in ${bmp.width}x${bmp.height}")
    }
}
