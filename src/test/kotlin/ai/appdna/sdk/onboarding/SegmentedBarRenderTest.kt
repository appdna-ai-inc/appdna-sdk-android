package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * a segmented `progress_bar`'s proportional fill and capsule track, drawn by the REAL renderer and read back
 * from the frame: a magenta fill on a pale track. Each test keeps its CONTROL in the same test — the same bar with the
 * key unset draws whole segments with square (radius 0) ends — so a harness that could not see the bar, or a parse that
 * dropped the key, fails rather than passes. Synthetic data only. Mirrors iOS `SegmentedBarRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SegmentedBarRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(fc: Map<String, Any>, extra: Map<String, Any> = emptyMap()): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf(
                    "id" to "pb", "type" to "progress_bar", "progress_variant" to "segmented", "total_segments" to 6,
                    "filled_segments" to 2, "bar_height" to 12, "corner_radius" to 0, "segment_gap" to 8,
                    "bar_color" to "#FF00FF", "track_color" to "#DDDDDD", "show_label" to false, "field_config" to fc,
                ) + extra,
            )),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private var shot = 0

    private fun frame(list: List<ContentBlock>): android.graphics.Bitmap {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val path = "build/tmp/segmented-bar/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun magenta(c: Int) = android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) > 200
    private fun track(c: Int) = android.graphics.Color.red(c) in 200..235 && android.graphics.Color.green(c) in 200..235

    /** [left, top, right, bottom] of the pixels matching [m], or null. */
    private fun box(f: android.graphics.Bitmap, m: (Int) -> Boolean): IntArray? {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until f.height) for (x in 0 until f.width) if (m(f.getPixel(x, y))) {
            if (x < l) l = x; if (y < t) t = y; if (x > r) r = x; if (y > b) b = y
        }
        return if (r < 0) null else intArrayOf(l, t, r, b)
    }

    @Test
    fun aProportionalFillEndsPartWayThroughASegment() {
        val whole = frame(blocks(emptyMap(), mapOf("progress_value" to 0.45)))
        val c = box(whole, ::magenta) ?: error("harness: the magenta fill is not visible")
        val bar = box(whole) { magenta(it) || track(it) }!!
        val d = compose.density.density
        val gap = 8 * d
        val seg = ((bar[2] - bar[0] + 1) - 5 * gap) / 6f
        // control: unset ignores progress_value and fills exactly two whole segments
        assertTrue("control: two whole segments (${c[2] - bar[0]} vs ${2 * seg + gap})", Math.abs((c[2] - bar[0] + 1) - (2 * seg + gap)) < 3)
        val p = box(frame(blocks(mapOf("segment_fill" to "proportional"), mapOf("progress_value" to 0.45))), ::magenta)!!
        val expected = 2 * (seg + gap) + 0.7f * seg
        println("[segmented-bar] seg=$seg wholeRight=${c[2] - bar[0]} propRight=${p[2] - bar[0]} expected=$expected")
        assertTrue("the fill ends 70% into the third segment (${p[2] - bar[0] + 1} vs $expected)", Math.abs((p[2] - bar[0] + 1) - expected) < 3)
    }

    @Test
    fun aCapsuleTrackRoundsOnlyItsOuterEnds() {
        val full = mapOf<String, Any>("filled_segments" to 6)
        val square = frame(blocks(emptyMap(), full))
        val s = box(square, ::magenta)!!
        assertTrue("control: radius 0 draws a square outer corner", magenta(square.getPixel(s[0], s[1])))
        val capsule = frame(blocks(mapOf("segment_track_shape" to "capsule"), full))
        val b = box(capsule, ::magenta)!!
        assertFalse("the outer top-left corner is rounded away", magenta(capsule.getPixel(b[0], b[1])))
        assertFalse("the outer top-right corner is rounded away", magenta(capsule.getPixel(b[2], b[1])))
        assertTrue("the left end is still drawn at mid-height", magenta(capsule.getPixel(b[0] + 1, (b[1] + b[3]) / 2)))
        // the second segment's top-left corner: the first magenta column after the first gap, at the top row
        var x = b[0]; while (magenta(capsule.getPixel(x, (b[1] + b[3]) / 2))) x++
        while (!magenta(capsule.getPixel(x, (b[1] + b[3]) / 2))) x++
        assertTrue("an inner segment end is square (x=$x)", magenta(capsule.getPixel(x, b[1])))
    }

    // `segment_weights`: six segments in a 25/25/25/10/10/5 track, all filled; the magenta runs along the bar's centre row
    // have the weighted widths (red before: six equal segments). Control: unset draws six equal runs.
    private fun runs(f: android.graphics.Bitmap): List<Int> {
        val b = box(f, ::magenta) ?: error("harness: the magenta fill is not visible")
        val y = (b[1] + b[3]) / 2
        val out = mutableListOf<Int>(); var n = 0
        for (x in b[0]..b[2] + 1) { if (x <= b[2] && magenta(f.getPixel(x, y))) n++ else if (n > 0) { out.add(n); n = 0 } }
        return out
    }

    @Test
    fun weightedSegmentsShareTheTrackByWeight() {
        val full = mapOf<String, Any>("filled_segments" to 6)
        val equal = runs(frame(blocks(emptyMap(), full)))
        assertTrue("control: six equal runs $equal", equal.size == 6 && equal.max() - equal.min() <= 2)
        val w = runs(frame(blocks(mapOf("segment_weights" to listOf(25, 25, 25, 10, 10, 5)), full)))
        println("[segment-weights] equal=$equal weighted=$w")
        assertTrue("six runs $w", w.size == 6)
        val unit = w.sum() / 100f
        listOf(25, 25, 25, 10, 10, 5).forEachIndexed { i, k ->
            assertTrue("run $i is $k% of the track: ${w[i]} vs ${k * unit}", Math.abs(w[i] - k * unit) < 3)
        }
    }
}
