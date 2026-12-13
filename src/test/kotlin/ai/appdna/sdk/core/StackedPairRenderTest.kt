package ai.appdna.sdk.core

import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.RenderBlock
import ai.appdna.sdk.paywalls.PaywallConfig
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallScreen
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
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
 * RENDERED: the before/after pair (`chart_type: "stacked_pair"`), from a block parsed by the real step parser and drawn
 * through the real block renderer (mdpi: 1dp = 1px). In a 200×100 pair with no texts the plot runs y 10..90; panel 0
 * is x 0..94, panel 1 x 106..200, one day each, a 0.56-wide bar centred at x 47 and x 153. Panel 0's bar is red 5 under
 * green 5 (full height: red y 50..90, green y 10..50); panel 1's is blue 5, so on ONE scale it is half height (y 50..90)
 * and white above. THE CONTROLS: the same config as a `bar` chart draws nothing (the pair is what drew), and between
 * the panels is white. Synthetic data only. The same assertions as iOS `StackedPairRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h400dp-mdpi")
class StackedPairRenderTest {
    @get:Rule val compose = createComposeRule()

    private val pair = mapOf(
        "chart_type" to "stacked_pair", "show_labels" to false, "animate" to false,
        "panels" to listOf(
            mapOf("days" to listOf(mapOf("label" to "a", "segments" to listOf(mapOf("value" to 5, "color" to "#FF0000"), mapOf("value" to 5, "color" to "#00FF00"))))),
            mapOf("days" to listOf(mapOf("label" to "a", "segments" to listOf(mapOf("value" to 5, "color" to "#0000FF"))))),
        ),
    )

    private fun block(fc: Map<String, Any>) = OnboardingConfigParser.parseStepForTest(
        mapOf("id" to "s", "type" to "custom", "config" to mapOf("content_blocks" to listOf(mapOf("id" to "c", "type" to "chart", "height" to 100, "field_config" to fc)))),
    )?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    private fun frame(name: String): Bitmap {
        compose.waitForIdle()
        val path = "build/chart-render/pair-$name-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun render(fc: Map<String, Any>, name: String): Bitmap {
        val b = block(fc)
        compose.setContent {
            Box(Modifier.size(200.dp, 100.dp).background(Color.White)) { RenderBlock(b, onAction = {}, toggleValues = mutableMapOf()) }
        }
        return frame(name)
    }

    private fun rgb(b: Bitmap, x: Int, y: Int): Triple<Int, Int, Int> = b.getPixel(x, y).let { Triple((it shr 16) and 0xFF, (it shr 8) and 0xFF, it and 0xFF) }
    private fun isRed(c: Triple<Int, Int, Int>) = c.first > 200 && c.second < 80 && c.third < 80
    private fun isGreen(c: Triple<Int, Int, Int>) = c.second > 200 && c.first < 80 && c.third < 80
    private fun isBlue(c: Triple<Int, Int, Int>) = c.third > 200 && c.first < 80 && c.second < 80
    private fun isWhite(c: Triple<Int, Int, Int>) = c.first > 240 && c.second > 240 && c.third > 240

    @Test
    fun bothPanelsStackTheirSegmentsOnOneScale() {
        val f = render(pair, "pair")
        assertTrue("panel 0's bottom segment is red: ${rgb(f, 47, 70)}", isRed(rgb(f, 47, 70)))
        assertTrue("panel 0's top segment is green, stacked on the red: ${rgb(f, 47, 30)}", isGreen(rgb(f, 47, 30)))
        assertTrue("panel 1's bar is blue: ${rgb(f, 153, 70)}", isBlue(rgb(f, 153, 70)))
        assertTrue("panel 1's bar is half height on the shared scale: ${rgb(f, 153, 30)}", isWhite(rgb(f, 153, 30)))
        assertTrue("control: between the panels is white: ${rgb(f, 100, 70)}", isWhite(rgb(f, 100, 70)))
    }

    @Test
    fun controlTheSameConfigAsABarChartDrawsNothing() {
        val f = render(pair + mapOf("chart_type" to "bar"), "bar")
        assertTrue("control: no pair is drawn for chart_type bar: ${rgb(f, 47, 70)}", isWhite(rgb(f, 47, 70)))
    }

    @Test
    fun anAverageLineAndTheModelAgree() {
        val withAvg = pair + mapOf("panels" to listOf(
            (pair["panels"] as List<*>)[0]!!,
            mapOf("average" to 10, "days" to listOf(mapOf("segments" to listOf(mapOf("value" to 5, "color" to "#0000FF"))))),
        ), "average_color" to "#FF0000")
        val m = StackedPairModel.from(block(withAvg).field_config)!!
        assertEquals(listOf(-1.0, 1.0), m.panels.map { it.averageFraction })
        val f = render(withAvg, "avg")
        // the dashed line sits at the plot top (y=10) across panel 1's bars: some red along it, none in panel 0's row.
        val red = (116..190).count { isRed(rgb(f, it, 10)) }
        assertTrue("panel 1 draws its average line at y=10 ($red red px)", red > 10)
        assertEquals("control: panel 0 has no average", 0, (10..84).count { isRed(rgb(f, it, 10)) })
    }

    @Test
    fun aPaywallChartSectionDrawsThePair() {
        val config: PaywallConfig = PaywallConfigParser.parseSinglePaywall(
            "pw_pair",
            mapOf(
                "id" to "pw_pair", "name" to "Pair",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "c", "type" to "chart", "config" to pair + mapOf("height" to 120))),
                "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
        compose.onAllNodesWithTag("appdna_chart_pair", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithTag("appdna_chart", useUnmergedTree = true).assertCountEquals(0)
    }

    private fun isYellow(c: Triple<Int, Int, Int>) = c.first > 200 && c.second > 200 && c.third < 80

    /** `panels_joined`: one card across the gap between the panels, and a divider down its middle (x 100). */
    @Test
    fun joinedPanelsDrawOneCardAcrossTheGapAndADivider() {
        val f = render(pair + mapOf("panel_color" to "#FFFF00", "panels_joined" to true, "divider_color" to "#0000FF"), "joined")
        assertTrue("the gap between the panels is card: ${rgb(f, 96, 70)}", isYellow(rgb(f, 96, 70)))
        assertTrue("the gap's other side is card: ${rgb(f, 104, 70)}", isYellow(rgb(f, 104, 70)))
        // a 1dp line on a pixel boundary antialiases over two columns: count the columns where blue shows through the yellow card.
        val blue = (98..101).count { x -> rgb(f, x, 50).third > 60 }
        assertTrue("a blue divider at x 100 ($blue px)", blue >= 1)
        val blueTop = (98..101).count { x -> rgb(f, x, 2).third > 60 }
        assertTrue("the divider runs the pair's full height ($blueTop px at y 2)", blueTop >= 1)
    }

    @Test
    fun controlUnjoinedPanelsLeaveTheGapAndDrawNoDivider() {
        val f = render(pair + mapOf("panel_color" to "#FFFF00", "divider_color" to "#0000FF"), "unjoined")
        assertTrue("control: the gap is white: ${rgb(f, 100, 70)}", isWhite(rgb(f, 100, 70)))
        assertTrue("control: each panel has its card: ${rgb(f, 20, 70)}", isYellow(rgb(f, 20, 70)))
    }

    /** Panel 0 titled on two lines in black; the ink of line 1 (y 0..22) and line 2 (y 22..44) over x 0..94. */
    private fun titleInk(weights: List<Int>?, name: String): Pair<Int, Int> {
        val panels = pair["panels"] as List<*>
        val fc = pair + mapOf("title_color" to "#000000", "panels" to listOf((panels[0] as Map<*, *>) + mapOf("title" to "MMM\nMMM"), panels[1])) +
            (weights?.let { mapOf("title_font_weights" to it) } ?: emptyMap())
        val f = render(fc, name)
        fun ink(y0: Int, y1: Int) = (0 until 94).sumOf { x -> (y0 until y1).sumOf { y -> 255 - rgb(f, x, y).first } }
        return ink(0, 22) to ink(22, 44)
    }

    /** RENDERED: `title_font_weights` [200, 900] draws the same word light on line 1 and heavy on line 2. */
    @Test
    fun eachTitleLineIsDrawnAtItsOwnWeight() {
        val (l1, l2) = titleInk(listOf(200, 900), "title-weights")
        assertTrue("line 2 at 900 lays down more ink than line 1 at 200 ($l2 vs $l1)", l2 > l1 * 1.15)
    }

    /** CONTROL, standalone: unset draws both title lines at the same (medium) weight, and the harness sees them. */
    @Test
    fun controlUnsetTitleLinesAreDrawnAlike() {
        val (l1, l2) = titleInk(null, "title-unset")
        assertTrue("harness: line 1 is drawn ($l1)", l1 > 1_000)
        assertTrue("unset: both lines at one weight ($l1 vs $l2)", kotlin.math.abs(l1 - l2) <= l1 * 0.05)
    }

    @Test
    fun titleWeightsAreReadPerLine() {
        val m = StackedPairModel.from(pair + mapOf("title_font_weights" to listOf(300, 700)))!!
        assertEquals(listOf(300, 700), m.titleWeights)
        assertEquals("control: unset is medium on both lines", listOf(500, 500), StackedPairModel.from(pair)!!.titleWeights)
    }

    /** panel 1's average at 8 of 10 sits at y 26; the longest run of dark columns along it, x 110..196. */
    private fun averageRun(f: Bitmap): Pair<Int, Int> {
        val dark = (110..196).map { x -> (25..27).minOf { y -> rgb(f, x, y).first } < 160 }
        var best = 0; var run = 0
        for (d in dark) { run = if (d) run + 1 else 0; best = maxOf(best, run) }
        return best to dark.count { it }
    }
    private val withAverage = pair + mapOf("average_color" to "#000000", "panels" to listOf(
        (pair["panels"] as List<*>)[0],
        mapOf("average" to 8, "days" to listOf(mapOf("label" to "a", "segments" to listOf(mapOf("value" to 5, "color" to "#0000FF"))))),
    ))

    @Test
    fun dottedAverageDrawsDotsNotDashes() {
        val (longest, inked) = averageRun(render(withAverage + mapOf("average_line_style" to "dotted"), "avg-dotted"))
        assertTrue("dots: no dark run longer than 2 px (longest $longest)", longest <= 2)
        assertTrue("dots: the line is still drawn ($inked dark columns)", inked >= 10)
    }

    @Test
    fun controlUnsetAverageIsDashed() {
        val (longest, inked) = averageRun(render(withAverage, "avg-dashed"))
        assertTrue("control: a 4-on-3 dash has runs of 3+ px (longest $longest)", longest >= 3)
        assertTrue("control: the harness sees the line ($inked dark columns)", inked >= 20)
    }

    /**
     * `value_font_weight`: a heavier figure lays down more ink than a light one, same text and colour. One
     * composition (a test may set content once), the block swapped from weight 200 to 900.
     */
    @Test
    fun valueWeightThickensTheFigure() {
        fun fc(weight: Int) = pair + mapOf("value_color" to "#000000", "value_font_weight" to weight, "panels" to listOf(
            ((pair["panels"] as List<*>)[0] as Map<*, *>) + mapOf("value_text" to "88h 88m"),
            (pair["panels"] as List<*>)[1],
        ))
        var b by androidx.compose.runtime.mutableStateOf(block(fc(200)))
        compose.setContent {
            Box(Modifier.size(200.dp, 100.dp).background(Color.White)) { RenderBlock(b, onAction = {}, toggleValues = mutableMapOf()) }
        }
        // ink = how much darker than white, summed: a thin weight antialiases to grey, so a dark-pixel count misses it.
        fun ink(f: Bitmap) = (0 until 94).sumOf { x -> (0 until 40).sumOf { y -> 255 - rgb(f, x, y).first } }
        val light = ink(frame("value-200"))
        b = block(fc(900))
        val heavy = ink(frame("value-900"))
        assertTrue("control: the figure is drawn at all (ink $light at 200)", light > 3_000)
        assertTrue("900 lays down more ink than 200 ($heavy vs $light)", heavy > light * 1.15)
        assertEquals("control: unset is semibold", 600, StackedPairModel.from(pair)!!.valueWeight)
    }

    @Test
    fun talkBackReadsTheTitlesAndFigures() {
        val m = StackedPairModel.from(mapOf(
            "chart_type" to "stacked_pair",
            "panels" to listOf(mapOf("title" to "Before\nus", "value_text" to "6h"), mapOf("title" to "After", "value_text" to "2h")),
        ))!!
        assertEquals("Chart: Before us 6h, After 2h.", m.accessibilityLabel)
    }
}
