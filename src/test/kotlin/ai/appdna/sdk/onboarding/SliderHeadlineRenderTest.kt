package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.SemanticsMatcher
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
 * flows10 — the input_slider headline style, RENDERED and OPERATED through the real [ContentBlockRendererView]: the
 * value is drawn large ("1.0 kg") above three stop icons, the middle one highlighted; setting the slider to its
 * maximum (the accessibility SetProgress action, what TalkBack and a drag both drive) moves the value text and the
 * highlight to the last stop and stores the answer. Control: without the style the inline value row is drawn and no
 * stops. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SliderHeadlineRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val inputs = mutableMapOf<String, Any>()

    private fun render(fc: Map<String, Any>) {
        val block = mapOf<String, Any>("id" to "sl", "type" to "input_slider", "field_id" to "speed", "unit" to " kg", "field_label" to "Speed per week", "field_config" to fc)
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = inputs)
                }
            }
        }
        compose.waitForIdle()
    }

    private val headline = mapOf<String, Any>(
        "slider_style" to "headline", "min_value" to 0.1, "max_value" to 1.5, "step" to 0.1, "default_value" to 1.0,
        "value_font_size" to 44, "stop_icons" to listOf("🐢", "🐇", "🐆"),
    )

    @Test fun theValueIsLargeAboveThreeStopsAndTheNearestIsHighlighted() {
        render(headline)
        compose.onRoot().captureRoboImage("build/tmp/slider-headline/headline.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.onNodeWithText("1.0 kg").fetchSemanticsNode()
        val v = compose.onNodeWithTag("slider.headline_value", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("value drawn at its size: ${v.bottom - v.top}", (v.bottom - v.top).value >= 44f)
        compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true).assertCountEquals(2)
        val active = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val stops = compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true)
        val left = stops[0].getUnclippedBoundsInRoot(); val right = stops[1].getUnclippedBoundsInRoot()
        assertTrue("the middle stop is highlighted", active.left > left.left && active.left < right.left)
        assertTrue("stops sit under the value", active.top >= v.bottom)
    }

    @Test fun movingTheSliderToTheEndMovesTheValueAndTheHighlight() {
        render(headline)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))[0]
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.5f) }
        compose.waitForIdle()
        compose.onNodeWithText("1.5 kg").fetchSemanticsNode()
        assertEquals(1.5, (inputs["speed"] as Number).toDouble(), 0.001)
        val active = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val stops = compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true)
        assertTrue("the highlight is right of both others", active.left > stops[1].getUnclippedBoundsInRoot().left)
    }

    @Test fun controlWithoutTheStyleTheInlineValueStays() {
        render(mapOf("min_value" to 0, "max_value" to 10, "default_value" to 4))
        compose.onAllNodesWithTag("slider.headline_value", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("slider.stop_active", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("4 kg").fetchSemanticsNode()
    }

    // DEFECTS calai-10 — the stepped Material slider dotted its track at every step (a dashed look). Red before the
    // fix: the inactive track right of the thumb carried tick-coloured pixels.
    @Test fun theInactiveTrackIsSolid() {
        render(headline + mapOf("default_value" to 0.3))
        val path = "build/tmp/slider-headline/track.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        // the track row: the row whose pixels near the right edge are the authored track colour #E5E7EB default
        val x0 = (bmp.width * 0.55).toInt(); val x1 = (bmp.width * 0.88).toInt()
        var trackRow = -1
        for (y in bmp.height - 1 downTo 0) {
            val c = bmp.getPixel(x1, y)
            if (kotlin.math.abs(android.graphics.Color.red(c) - 0xE5) < 6 && kotlin.math.abs(android.graphics.Color.blue(c) - 0xEB) < 6) { trackRow = y; break }
        }
        assertTrue("found the inactive track", trackRow >= 0)
        var off = 0
        for (x in x0..x1) {
            val c = bmp.getPixel(x, trackRow)
            if (kotlin.math.abs(android.graphics.Color.red(c) - 0xE5) > 20) off++
        }
        assertEquals("no tick dots on the inactive track", 0, off)
    }
}
