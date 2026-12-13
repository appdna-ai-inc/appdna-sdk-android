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

    /** The value is one line exactly its font size (the console's `leading-none`): 44 high at 44, not 1.2 x 44 = 52.8. */
    @Test fun theValueLineIsItsFontSize() {
        render(headline)
        val v = compose.onNodeWithTag("slider.headline_value", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val h = (v.bottom - v.top).value
        println("[g10a2] headline value 44: box $h dp")
        assertEquals("the value line is its font size (leading-none)", 44f, h, 1f)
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

    // The stepped Material slider dotted its track at every step (a dashed look). Red before the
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

    // an image stop is drawn as an image at the stop size (32dp), in place of an icon; a blank one is dropped.
    @Test fun imageStopsAreDrawnAtTheStopSize() {
        render(headline + mapOf("stop_icons" to listOf(mapOf("image_url" to "https://cdn.example.com/slow.png"), mapOf("image_url" to " "), "🐇",
            mapOf("image_url" to "https://cdn.example.com/fast.png"))))
        val imgs = compose.onAllNodesWithTag("slider.stop_image", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("two image stops", 2, imgs.size)
        imgs.forEach { assertEquals("32dp wide", 32f, it.boundsInRoot.width / 2f, 1f) }
        compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun controlIconStopsDrawNoImage() {
        render(headline)
        compose.onAllNodesWithTag("slider.stop_image", useUnmergedTree = true).assertCountEquals(0)
    }

    /** Dark pixels (luma < 110) inside the first inactive stop's box. */
    private fun darkInFirstStop(): Int {
        val path = "build/tmp/slider-headline/opacity.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val b = compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        var n = 0
        for (y in (b.top.value * 2).toInt() until (b.bottom.value * 2).toInt().coerceAtMost(bmp.height))
            for (x in (b.left.value * 2).toInt() until (b.right.value * 2).toInt().coerceAtMost(bmp.width)) {
                val c = bmp.getPixel(x, y)
                if ((android.graphics.Color.red(c) * 299 + android.graphics.Color.green(c) * 587 + android.graphics.Color.blue(c) * 114) / 1000 < 110) n++
            }
        return n
    }

    // stop_icon_inactive_opacity 1 draws the other stops solid; unset (0.35) cannot reach a dark pixel.
    // (One render per test: setContent runs once per test.)
    private val starStops = mapOf("stop_icons" to listOf(mapOf("library" to "material", "name" to "star"), mapOf("library" to "material", "name" to "star"), mapOf("library" to "material", "name" to "star")))

    @Test fun controlUnsetOpacityFadesTheOtherStops() {
        render(headline + starStops)
        assertEquals("CONTROL: at 0.35 no inactive pixel is dark", 0, darkInFirstStop())
        assertEquals(0.35f, SliderHeadline.inactiveOpacity(null), 0f)
    }

    @Test fun inactiveOpacityOneDrawsTheOtherStopsSolid() {
        render(headline + starStops + mapOf("stop_icon_inactive_opacity" to 1))
        assertTrue("at 1 the inactive stop is solid ink: ${darkInFirstStop()}", darkInFirstStop() > 40)
        assertEquals(1f, SliderHeadline.inactiveOpacity(mapOf("stop_icon_inactive_opacity" to 3)), 0f)
    }

    /** The slider's own box overhangs its drawn track by half of Material's 20dp thumb, less the track's 2dp round cap, on each side. */
    private val THUMB_HALF = 8f

    // `stop_icon_size` sizes each stop's box (+8) and `slider_track_inset` insets the track from each side while
    // the stop row keeps the full width (red before: fixed 40dp boxes, a full-width track). Control: unset keeps both.
    @Test fun stopIconSizeAndTrackInsetAreDrawn() {
        render(headline + mapOf("stop_icon_size" to 56, "slider_track_inset" to 25))
        val a = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("stop box 64dp: ${a.right - a.left}", kotlin.math.abs((a.right - a.left).value - 64f) < 1f)
        val stops = compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true)
        val left = stops[0].getUnclippedBoundsInRoot(); val right = stops[1].getUnclippedBoundsInRoot()
        val t = compose.onNodeWithTag("slider.track", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("track starts 25dp inside the stop row: ${t.left - left.left}", kotlin.math.abs((t.left - left.left).value + THUMB_HALF - 25f) < 1f)
        assertTrue("track ends 25dp inside the stop row: ${right.right - t.right}", kotlin.math.abs((right.right - t.right).value + THUMB_HALF - 25f) < 1f)
    }

    @Test fun controlUnsetKeepsTodaysStopsAndTrack() {
        render(headline)
        val a = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("stop box 40dp: ${a.right - a.left}", kotlin.math.abs((a.right - a.left).value - 40f) < 1f)
        val left = compose.onAllNodesWithTag("slider.stop", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        val t = compose.onNodeWithTag("slider.track", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("track spans the row: ${t.left - left.left}", kotlin.math.abs((t.left - left.left).value + THUMB_HALF) < 1f)
    }

    // The headline slider's own thumb: `slider_thumb_size` draws a circular 28dp thumb, and a shadow colour lays a dark halo
    // under it (red before: the Material thumb only). Control: unset keeps the Material thumb (no custom node).
    @Test fun authoredThumbSizeAndShadowAreDrawn() {
        render(headline + mapOf("slider_thumb_size" to 28, "slider_thumb_shadow_color" to "#000000", "slider_thumb_shadow_blur" to 16,
            "slider_thumb_shadow_y" to 4, "default_value" to 0.8))
        val t = compose.onNodeWithTag("slider.thumb", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("thumb 28dp wide: ${t.right - t.left}", kotlin.math.abs((t.right - t.left).value - 28f) < 1f)
        assertTrue("thumb 28dp tall: ${t.bottom - t.top}", kotlin.math.abs((t.bottom - t.top).value - 28f) < 1f)
        // the shadow: below the thumb (y 4, blur 16) the pixels darken; a sized thumb with no colour keeps a faint one
        val path = "build/tmp/slider-thumb/authored.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val d = compose.density.density
        val cx = ((t.left + t.right).value / 2 * d).toInt(); val below = ((t.bottom.value + 6f) * d).toInt()
        val lum = android.graphics.Color.red(bmp.getPixel(cx, below))
        assertTrue("a dark shadow under the thumb: red $lum", lum < 235)
    }

    @Test fun controlUnsetThumbIsTheMaterialThumb() {
        render(headline)
        compose.onAllNodesWithTag("slider.thumb", useUnmergedTree = true).assertCountEquals(0)
    }
}
