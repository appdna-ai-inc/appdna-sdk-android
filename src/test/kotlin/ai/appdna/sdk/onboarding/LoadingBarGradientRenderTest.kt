package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
import java.io.File

/**
 * flows10 — `loading_bar_gradient` on the animated_loading linear bar, RENDERED through the real
 * [ContentBlockRendererView] with a held progress of 50: the filled half is red at its left end and blue at its right
 * end (the gradient spans the FILLED part), and it is half the track wide. Control: without the key the bar is the
 * flat Material indicator (no gradient node). Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LoadingBarGradientRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(fc: Map<String, Any>) {
        val block = mapOf<String, Any>("id" to "ld", "type" to "animated_loading", "loading_variant" to "linear", "progress_value" to 50, "field_config" to fc)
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
    }

    @Test fun theFilledPartRunsRedToBlueOverHalfTheTrack() {
        render(mapOf("loading_bar_height" to 12, "loading_order" to listOf("bar"),
            "loading_bar_gradient" to mapOf("stops" to listOf(mapOf("color" to "#FF0000", "position" to 0), mapOf("color" to "#0000FF", "position" to 100)))))
        val path = "build/tmp/loading-bar-gradient/bar.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val fill = compose.onNodeWithTag("animated_loading.bar_gradient", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val track = (root.right - root.left).value - 48f
        assertEquals("half the track", track / 2, (fill.right - fill.left).value, 2f)
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val d = bmp.width / (root.right - root.left).value
        val y = (((fill.top + fill.bottom) / 2).value * d).toInt()
        val left = bmp.getPixel(((fill.left.value + 8) * d).toInt(), y)
        val right = bmp.getPixel(((fill.right.value - 8) * d).toInt(), y)
        assertTrue("red at the left end", android.graphics.Color.red(left) > 180 && android.graphics.Color.blue(left) < 90)
        assertTrue("blue at the right end", android.graphics.Color.blue(right) > 180 && android.graphics.Color.red(right) < 90)
    }

    @Test fun controlWithoutTheKeyTheBarIsFlat() {
        render(mapOf("loading_order" to listOf("bar")))
        compose.onAllNodesWithTag("animated_loading.bar_gradient", useUnmergedTree = true).assertCountEquals(0)
    }
}
