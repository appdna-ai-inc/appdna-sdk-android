package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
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
 * flows10 #2600 — an image block's `overlay_gradient`, RENDERED through the real [ContentBlockRendererView] on a white
 * page: a transparent → black (to the bottom) scrim leaves the top of the image box light and makes its foot dark,
 * clipped to the image's box. Control: no `overlay_gradient` = no scrim node. The photo itself does not load in
 * Robolectric, so the box is white under the scrim — which is what makes the gradient countable. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class OverlayGradientRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(fc: Map<String, Any>) {
        val block = mapOf<String, Any>("id" to "im", "type" to "image", "image_url" to "https://cdn.example.com/a.jpg", "height" to 240, "field_config" to fc)
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().background(Color.White)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun aScrimDarkensTheFootOfTheImageAndLeavesTheTopLight() {
        render(mapOf("aspect_ratio" to "16:9", "overlay_gradient" to mapOf("direction" to "to_bottom",
            "stops" to listOf(mapOf("color" to "#000000", "position" to 0, "opacity" to 0), mapOf("color" to "#000000", "position" to 100, "opacity" to 1)))))
        val path = "build/tmp/overlay-gradient/scrim.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val box = compose.onNodeWithTag("image.overlay_gradient", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the scrim has a size: $box", (box.bottom - box.top).value > 100f)
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val d = bmp.width / (root.right - root.left).value
        val x = ((box.left.value + box.right.value) / 2 * d).toInt()
        val top = bmp.getPixel(x, ((box.top.value + 4) * d).toInt())
        val foot = bmp.getPixel(x, ((box.bottom.value - 4) * d).toInt())
        assertTrue("top stays light: ${android.graphics.Color.red(top)}", android.graphics.Color.red(top) > 200)
        assertTrue("foot is dark: ${android.graphics.Color.red(foot)}", android.graphics.Color.red(foot) < 50)
    }

    @Test fun controlWithoutAScrimThereIsNone() {
        render(mapOf("aspect_ratio" to "16:9"))
        compose.onAllNodesWithTag("image.overlay_gradient", useUnmergedTree = true).assertCountEquals(0)
    }
}
