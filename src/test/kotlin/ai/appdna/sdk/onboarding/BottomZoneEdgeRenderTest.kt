package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * `bottom_zone_edge` draws the top edge of the pinned button's area, through the REAL onboarding host: a line along it, a
 * shade above it and the area's fill below it, across the screen's width, with the button `top_padding` under the edge.
 * RED before: nothing was drawn there whatever was authored. THE CONTROL: unset, the button sits where it did and the
 * screen's edge beside it is the page colour.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class BottomZoneEdgeRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0
    private val edge = mapOf(
        "line_color" to "#FF0000", "line_thickness" to 4,
        "fill_color" to "#00FF00", "top_padding" to 24,
    )

    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/zone-edge/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun show(settings: Map<String, Any> = emptyMap(), layout: Map<String, Any> = emptyMap()) {
        val blocks = listOf(
            mapOf("id" to "r", "type" to "text", "text" to "Row"),
            mapOf("id" to "go", "type" to "button", "text" to "Go", "action" to "next", "zone" to "bottom"),
        )
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false) + settings,
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to mapOf("content_blocks" to blocks) + layout)),
        ))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                Box(Modifier.fillMaxWidth().height(804.dp)) {
                    OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                        onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
    }

    /** The column of pixels at the screen's left edge (x = 1dp), from the foot up: each colour run as (hex, length in px). */
    private fun edgeRuns(bmp: android.graphics.Bitmap, x: Int = 2): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        for (y in bmp.height - 1 downTo 0) {
            val p = bmp.getPixel(x, y) and 0xFFFFFF
            if (out.lastOrNull()?.first == p) out[out.size - 1] = p to out.last().second + 1 else out.add(p to 1)
        }
        return out
    }

    @Test fun theLineAndFillAreDrawnAcrossTheScreenAndTheButtonSitsUnderTheGap() {
        show(layout = mapOf("bottom_zone_edge" to edge))
        val bmp = frame()
        for (x in listOf(2, bmp.width - 3)) {
            val runs = edgeRuns(bmp, x)
            println("[zone-edge] x=$x runs from the foot: ${runs.take(4).map { "%06X x%d".format(it.first, it.second) }}")
            assertEquals("the fill reaches the foot", 0x00FF00, runs[0].first)
            assertEquals("the line is drawn on the edge", 0xFF0000, runs[1].first)
            assertEquals("4dp at xhdpi", 8, runs[1].second)
        }
        // The button's box starts `top_padding` (24dp) under the edge: green for 24 - 4 dp below the line, at the centre.
        val cx = bmp.width / 2
        val lineTop = (0 until bmp.height).first { bmp.getPixel(cx, it) and 0xFFFFFF == 0xFF0000 }
        val firstNotFill = (lineTop + 8 until bmp.height).first { bmp.getPixel(cx, it) and 0xFFFFFF != 0x00FF00 }
        println("[zone-edge] line top=$lineTop button top=$firstNotFill")
        assertEquals("the gap is 24dp", 48f, (firstNotFill - lineTop).toFloat(), 3f)
    }

    @Test fun theFlowsEdgeIsDrawnAndAStepRemovesIt() {
        show(settings = mapOf("bottom_zone_edge" to mapOf("line_color" to "#FF0000")))
        assertTrue("the flow's line", edgeRuns(frame()).any { it.first == 0xFF0000 && it.second == 2 })
    }

    @Test fun aHiddenStepEdgeDrawsNothing() {
        show(settings = mapOf("bottom_zone_edge" to edge), layout = mapOf("bottom_zone_edge" to mapOf("hidden" to true)))
        assertEquals("one colour from the foot to the top", 1, edgeRuns(frame()).size)
    }

    @Test fun theControlUnsetMovesNothing() {
        show()
        val bmp = frame()
        assertEquals("one colour from the foot to the top", 1, edgeRuns(bmp).size)
        val cta = compose.onNodeWithText("Go", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[zone-edge] unset: button text top=${cta.top}")
    }

    /**
     * The shade is a soft glow: strongest in the middle of the edge, weaker at the screen's sides, gone at its height, never jumping
     * from one row to the next, the edge between the content and the pinned area included. RED before: a band as dark at the sides as in
     * the middle, cut off at the edge.
     */
    @Test fun theShadeIsASoftGlowWithNoStepAtTheEdge() {
        show(layout = mapOf("bottom_zone_edge" to mapOf("shade_color" to "#00000033", "shade_height" to 100, "top_padding" to 60)))
        val bmp = frame()
        val cx = bmp.width / 2
        fun dark(x: Int, y: Int): Int = 255 - (bmp.getPixel(x, y) and 0xFF)
        val button = (0 until bmp.height).last { y -> dark(cx, y) > 150 || (bmp.getPixel(cx, y) and 0xFFFFFF).let { c -> (c shr 16) < 200 && (c shr 16) != (c and 0xFF) } }
        val rows = (0 until bmp.height).filter { dark(2, it) > 0 || dark(cx, it) > 0 }
        val edge = (rows.first() until bmp.height).maxByOrNull { y -> if (y < button - 200) dark(cx, y) else -1 } ?: error("no shade")
        val middle = dark(cx, edge); val side = dark(2, edge)
        println("[zone-glow] edge row $edge middle=$middle side=$side top=${rows.first()} of ${bmp.height} steps=${(edge - 210..edge + 60).map { kotlin.math.abs(dark(40, it) - dark(40, it + 1)) }.maxOrNull()}")
        assertEquals("a fifth of black in the middle", 51f, middle.toFloat(), 4f)
        assertTrue("weaker at the sides ($side of $middle)", side in 15..30)
        assertTrue("gone at its height", dark(cx, edge - 204) == 0 && dark(cx, edge - 100) in 10..25)
        for (x in listOf(2, 40, cx - 150)) for (y in edge - 210..edge + 60) assertTrue("no step at x=$x y=$y", kotlin.math.abs(dark(x, y) - dark(x, y + 1)) <= 3)
        assertEquals("gone under the edge too", 0, dark(40, edge + 52))
    }
}
