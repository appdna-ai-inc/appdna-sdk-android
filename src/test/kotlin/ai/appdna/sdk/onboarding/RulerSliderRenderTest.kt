package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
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
 * #2433 — RENDERED through the real `ContentBlockRendererView`: an `input_slider` with `slider_style: "ruler"` draws a
 * large value over a tick ruler, and DRAGGING the ruler changes the value and the stored answer (left = more, as the
 * ruler slides under the marker). Control: the same block without the style draws the ordinary track, no ruler.
 * Frames under build/tmp/ruler-slider/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RulerSliderRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun block(style: String?): ContentBlock {
        val fc = mutableMapOf<String, Any>("min_value" to 30, "max_value" to 200, "step" to 1, "default_value" to 70)
        if (style != null) fc["slider_style"] = style
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "w", "type" to "input_slider", "field_id" to "weight", "field_label" to "Your weight", "unit" to " kg",
            "field_config" to fc,
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    private val inputs = mutableMapOf<String, Any>()

    private fun show(style: String?) {
        val b = block(style)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                    ContentBlockRendererView(blocks = listOf(b), onAction = {}, toggleValues = mutableMapOf(), inputValues = inputs)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun snap(name: String) {
        val path = "build/tmp/ruler-slider/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun theRulerDrawsALargeValueAndDraggingChangesIt() {
        show("ruler")
        snap("ruler-70")
        compose.onNodeWithTag(RulerSlider.TAG_TRACK).assertExists()
        compose.onNodeWithText("70").assertExists()
        assertEquals(70.0, (inputs["weight"] as Number).toDouble(), 0.001)
        // A big value: 44sp at xhdpi is well over 80px tall.
        val h = compose.onNodeWithText("70").fetchSemanticsNode().boundsInRoot.height
        assertTrue("value height ${h}px", h > 80f)

        compose.onNodeWithTag(RulerSlider.TAG_TRACK).performTouchInput { swipeLeft(startX = centerX + 120f, endX = centerX - 120f) }
        compose.waitForIdle()
        val afterLeft = (inputs["weight"] as Number).toDouble()
        assertTrue("dragging left increases the value: $afterLeft", afterLeft > 70.0)
        compose.onNodeWithText(RulerSlider.label(afterLeft, 1.0)).assertExists()
        snap("ruler-after-left")

        compose.onNodeWithTag(RulerSlider.TAG_TRACK).performTouchInput { swipeRight(startX = centerX - 300f, endX = centerX + 300f) }
        compose.waitForIdle()
        val afterRight = (inputs["weight"] as Number).toDouble()
        assertTrue("dragging right decreases it: $afterRight < $afterLeft", afterRight < afterLeft)
        assertTrue("never below min: $afterRight", afterRight >= 30.0)
    }

    @Test fun controlWithoutTheStyleTheOrdinaryTrackDraws() {
        show(null)
        assertEquals(0, compose.onAllNodesWithTag(RulerSlider.TAG_TRACK).fetchSemanticsNodes().size)
        compose.onNodeWithText("70 kg").assertExists()
    }
}
