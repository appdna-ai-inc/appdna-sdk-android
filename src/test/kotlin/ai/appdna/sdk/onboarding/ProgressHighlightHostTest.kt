package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

/**
 * `progress_highlight_color` draws a lighter strip inside the continuous bar's fill, through the REAL parser and flow
 * host, read off the frame: in the fill's middle column, red above the strip, blue for its height, red below. RED before:
 * the fill was one colour. THE CONTROL: without the key no blue pixel is drawn. Mirrors iOS `ProgressHighlightRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ProgressHighlightHostTest {
    @get:Rule val compose = createComposeRule()

    private fun frame(extra: Map<String, Any>): android.graphics.Bitmap {
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to true, "progress_style" to "continuous_bar", "progress_height" to 20,
                "progress_color" to "#FF0000", "progress_track_color" to "#00FF00") + extra,
            "steps" to listOf("a", "b").map { mapOf("id" to it, "type" to "content", "content_blocks" to listOf(mapOf("id" to "h$it", "type" to "heading", "text" to "Screen"))) },
        ))
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(flow = flow, viewModel = null, delegate = null, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                    onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/progress-highlight/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun rgb(b: android.graphics.Bitmap, x: Int, y: Int) = b.getPixel(x, y) and 0xFFFFFF

    @Test fun theStripIsDrawnInsideTheFillAtItsAuthoredSize() {
        val b = frame(mapOf("progress_highlight_color" to "#0000FF", "progress_highlight_height" to 4, "progress_highlight_top" to 3))
        // The bar is inset 16dp and half full: x = 60dp is inside the fill, past its rounded end.
        val column = (0 until b.height).map { rgb(b, 120, it) }
        val top = column.indexOf(0xFF0000)
        assertTrue("harness: the fill is visible", top >= 0)
        val blue = column.indices.filter { column[it] == 0x0000FF }
        println("[progress-highlight] fill top=$top blue=${blue.firstOrNull()}..${blue.lastOrNull()}")
        assertEquals("3dp below the fill's top", top + 6, blue.first())
        assertEquals("4dp tall", 8, blue.size)
        assertEquals("the fill shows under the strip", 0xFF0000, column[blue.last() + 3])
        val row = (0 until b.width).filter { rgb(b, it, blue.first() + 4) == 0x0000FF }
        println("[progress-highlight] strip x=${row.first()}..${row.last()}")
        assertEquals("it starts half the bar's thickness inside the fill (16 + 10 dp)", 52f, row.first().toFloat(), 2f)
    }

    @Test fun theControlUnsetDrawsOneFlatFill() {
        val b = frame(emptyMap())
        val blue = (0 until b.height).sumOf { y -> (0 until b.width).count { rgb(b, it, y) == 0x0000FF } }
        assertEquals("no strip", 0, blue)
    }
}
