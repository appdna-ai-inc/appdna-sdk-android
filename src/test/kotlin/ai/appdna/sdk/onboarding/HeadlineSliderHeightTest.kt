package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithTag
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A headline slider (`slider_style: headline`) is iOS's 31pt tall, so the block under it sits as close
 * to its stop icons as on iOS and in the console. Material's 48dp touch minimum put the stop icons ~60dp above the
 * track and the labels under it ~40dp below. Measured as the distance from the stop row's foot to the next block's top:
 * 4 + 6 + 31 + the 12dp block gap = 53 (it was 4 + 6 + 48 + 12 = 70). CONTROL: a 44dp `slider_thumb_size` grows the
 * slider to 44, and the same distance follows it (~66), so the measurement reads the slider's height.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class HeadlineSliderHeightTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fc: Map<String, Any>) {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "sl", "type" to "input_slider", "field_id" to "sl",
                    "field_config" to mapOf("min_value" to 0, "max_value" to 10, "step" to 1, "default_value" to 5) + fc),
                mapOf("id" to "t", "type" to "text", "text" to "Below"),
            ))),
        )!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
    }

    private fun gaps(): Triple<Float, Float, Float> {
        val stop = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val below = compose.onNodeWithText("Below").getUnclippedBoundsInRoot()
        val track = compose.onNodeWithTag("slider.track", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[slider-row] stop foot=${stop.bottom} next=${below.top} track=${track.top}..${track.bottom}")
        return Triple((below.top - stop.bottom).value, (track.bottom - track.top).value, ((track.top + track.bottom) / 2 - stop.bottom).value)
    }

    /** 12 to the track, the track's 4, 12 to the next block: the console's figures. */
    @Test fun headlineSliderTakesOnlyItsTracksHeight() {
        show(mapOf("slider_style" to "headline", "stop_icons" to listOf("star", "heart")))
        val (gap, _, centre) = gaps()
        assertEquals("stop row foot to the next block (it was 53)", 28f, gap, 1f)
        assertEquals("the track's centre is 12 + 2 under the stops", 14f, centre, 0.7f)
    }

    /** The drawn track spans the row, as the console's does: Material insets its own by half the thumb. Read off pixels. */
    @Test fun theDrawnTrackSpansTheRow() {
        show(mapOf("slider_style" to "headline", "stop_icons" to listOf("star", "heart"), "default_value" to 5))
        val path = "build/tmp/slider-row/track.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val stops = (compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true).fetchSemanticsNodes() +
            compose.onAllNodesWithTag("slider.stop_active", useUnmergedTree = true).fetchSemanticsNodes()).map { it.boundsInRoot }
        val track = compose.onNodeWithTag("slider.track", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val y = track.center.y.toInt()
        val page = b.getPixel(2, y)
        val inked = (0 until b.width).filter { b.getPixel(it, y) != page }
        println("[slider-row] drawn track ${inked.first()}..${inked.last()} row ${stops.minOf { it.left }}..${stops.maxOf { it.right }} px")
        assertEquals(stops.minOf { it.left }, inked.first().toFloat(), 4f)
        assertEquals(stops.maxOf { it.right }, inked.last() + 1f, 4f)
    }

    @Test fun aBigThumbOverhangsWithoutMovingTheNextBlock() {
        show(mapOf("slider_style" to "headline", "stop_icons" to listOf("star", "heart"), "slider_thumb_size" to 48))
        assertEquals("the thumb takes no layout", 28f, gaps().first, 1f)
    }

    private fun tapAt(dy: Float) {
        show(mapOf("slider_style" to "headline", "min_value" to 0, "max_value" to 10, "default_value" to 0))
        compose.onNodeWithTag("slider.track", useUnmergedTree = true).performTouchInput { down(Offset(width * 0.9f, height / 2f + dy.dp.toPx())); up() }
        compose.waitForIdle()
        assertTrue("the value is drawn after a tap $dy dp off the track", listOf("8", "9", "10").any { compose.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() })
    }

    /** A tap 20dp off the track, far outside its 4dp of layout, still moves the thumb: the 48dp touch area. */
    @Test fun aTap20dpUnderTheTrackMovesTheThumb() = tapAt(20f)

    @Test fun aTap20dpAboveTheTrackMovesTheThumb() = tapAt(-20f)

    @Test fun controlAPlainSliderKeepsItsRow() {
        show(emptyMap())
        val track = compose.onNodeWithTag("slider.track", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val below = compose.onNodeWithText("Below").getUnclippedBoundsInRoot()
        assertTrue("the next block starts under the whole row", below.top >= track.bottom)
    }
}
