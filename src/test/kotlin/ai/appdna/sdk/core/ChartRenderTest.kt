package ai.appdna.sdk.core

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.onboarding.ContentBlock
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.RenderBlock
import ai.appdna.sdk.paywalls.PaywallConfigParser
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED: the real chart, from a block parsed by the real step parser, drawn into pixels (mdpi: 1dp = 1px).
 * A line from 0 to 10 in a 200×100 chart (no fill, no labels) has its plot from y=10 to y=94, so the smooth curve
 * crosses x=100 at y=52: red there, white well above and below. Bars: the highlighted bar is full red, the others
 * 35% red. A highlight label draws its bubble at the top right. THE CONTROLS: a chart with nothing to draw is white
 * everywhere, and an unknown block type draws nothing through the same renderer — so "red at (100, 52)" cannot pass
 * because the harness paints everything. The same assertions as iOS `ChartRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h400dp-mdpi")
class ChartRenderTest {
    @get:Rule val compose = createComposeRule()

    private val line = mapOf(
        "chart_type" to "line", "color" to "#FF0000", "show_fill" to false, "show_labels" to false, "animate" to false,
        "points" to listOf(mapOf("label" to "a", "value" to 0), mapOf("label" to "b", "value" to 10)),
    )

    private fun block(fc: Map<String, Any>, type: String = "chart"): ContentBlock {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "config" to mapOf("content_blocks" to listOf(mapOf("id" to "c", "type" to type, "height" to 100, "field_config" to fc)))),
        ) ?: error("step did not parse")
        return step.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    private var shot = 0
    // setContent may run once per test: later renders swap the block through state.
    private var shown: androidx.compose.runtime.MutableState<Pair<ContentBlock, Boolean>?>? = null
    private var themed = false
    private fun render(b: ContentBlock, throughRenderer: Boolean = false): Bitmap {
        val st = shown
        if (st == null) {
            val state = androidx.compose.runtime.mutableStateOf<Pair<ContentBlock, Boolean>?>(b to throughRenderer)
            shown = state
            compose.setContent {
                val cur = state.value
                // a test may draw inside a MaterialTheme, as a host app does (Material's body style is what Text inherits)
                if (themed) androidx.compose.material3.MaterialTheme { ChartBox(cur) } else ChartBox(cur)
            }
        } else {
            st.value = b to throughRenderer
        }
        return capture()
    }

    @androidx.compose.runtime.Composable
    private fun ChartBox(cur: Pair<ContentBlock, Boolean>?) {
                Box(Modifier.size(200.dp, 100.dp).background(Color.White)) {
                    if (cur != null) {
                        androidx.compose.runtime.key(cur) {
                            if (cur.second) {
                                RenderBlock(cur.first, onAction = {}, toggleValues = mutableMapOf())
                            } else {
                                ChartModel.from(cur.first.field_config, cur.first.height)?.let { ChartView(it) }
                            }
                        }
                    }
                }
    }

    private fun capture(): Bitmap {
        compose.waitForIdle()
        val path = "build/chart-render/${System.nanoTime()}-${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun rgb(b: Bitmap, x: Int, y: Int): Triple<Int, Int, Int> = b.getPixel(x, y).let { Triple((it shr 16) and 0xFF, (it shr 8) and 0xFF, it and 0xFF) }
    private fun isRed(c: Triple<Int, Int, Int>) = c.first > 200 && c.second < 80 && c.third < 80
    private fun isWhite(c: Triple<Int, Int, Int>) = c.first > 240 && c.second > 240 && c.third > 240
    private fun redNear(b: Bitmap, x: Int, y: Int) = (-3..3).any { dx -> (-3..3).any { dy -> isRed(rgb(b, x + dx, y + dy)) } }
    private fun redCount(b: Bitmap) = (0 until b.width).sumOf { x -> (0 until b.height).count { y -> isRed(rgb(b, x, y)) } }

    @Test
    fun controlNothingToDrawIsWhite() {
        val f = render(block(mapOf("points" to listOf(mapOf("label" to "a", "value" to 1)), "color" to "#FF0000", "animate" to false)))
        for ((x, y) in listOf(100 to 52, 8 to 94, 192 to 10, 160 to 4)) assertTrue("a one-point chart draws nothing at ($x, $y)", isWhite(rgb(f, x, y)))
    }

    @Test
    fun theLineRunsFromTheLowestToTheHighestPoint() {
        val f = render(block(line))
        assertTrue("the smooth curve crosses the middle at y=52", redNear(f, 100, 52))
        assertTrue("it starts at the bottom left", redNear(f, 10, 94))
        assertTrue("it ends at the top right", redNear(f, 190, 10))
        assertTrue("control: above the curve at the middle is white", isWhite(rgb(f, 100, 20)))
        assertTrue("control: below the curve at the middle is white (no fill)", isWhite(rgb(f, 100, 85)))
    }

    @Test
    fun theFillShadesUnderTheLineOnly() {
        val f = render(block(line + mapOf("show_fill" to true)))
        val under = rgb(f, 150, 40)
        val over = rgb(f, 50, 30)
        assertTrue("under the line is tinted red: $under", under.first > 240 && under.second < 230)
        assertTrue("above the line is white: $over", isWhite(over))
    }

    @Test
    fun theHighlightBubbleIsDrawnAtTheHighlightedPoint() {
        val f = render(block(line + mapOf("highlight_index" to "last", "highlight_label" to "Goal")))
        assertTrue("the bubble (48dp wide, clamped to the right edge) is filled red at its left end", isRed(rgb(f, 156, 4)))
        assertTrue("control: no bubble at the left", isWhite(rgb(f, 20, 4)))
        val plain = render(block(line))
        assertTrue("control: without a highlight label there is no bubble", isWhite(rgb(plain, 156, 4)))
    }

    @Test
    fun barsDimEveryBarButTheHighlightedOne() {
        val f = render(block(mapOf(
            "chart_type" to "bar", "color" to "#FF0000", "show_labels" to false, "animate" to false, "highlight_index" to 0,
            "points" to listOf(mapOf("label" to "a", "value" to 10), mapOf("label" to "b", "value" to 5), mapOf("label" to "c", "value" to 10)),
        )))
        val first = rgb(f, 33, 80); val third = rgb(f, 167, 80); val gap = rgb(f, 66, 80); val halfBarTop = rgb(f, 100, 30)
        assertTrue("the highlighted bar is full red: $first", isRed(first))
        assertTrue("an other bar is 35% red: $third", third.first > 240 && third.second in 121..199)
        assertTrue("control: between bars is white: $gap", isWhite(gap))
        assertTrue("the half-height bar does not reach y=30: $halfBarTop", isWhite(halfBarTop))
    }

    @Test
    fun theBlockRendererDrawsAChartBlock() {
        assertTrue("a chart block draws its line through the block renderer", redCount(render(block(line), throughRenderer = true)) > 100)
        assertEquals("control: an unknown block type draws nothing", 0, redCount(render(block(line, type = "chart_v9"), throughRenderer = true)))
    }

    @Test
    fun aPaywallChartSectionKeepsItsConfigForTheChart() {
        val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
            "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
            "sections" to listOf(
                mapOf("type" to "chart", "id" to "s", "config" to mapOf("chart_type" to "bar", "highlight_index" to "last",
                    "points" to listOf(mapOf("label" to "a", "value" to 1), mapOf("label" to "b", "value" to "3")))),
                mapOf("type" to "header", "config" to mapOf("title" to "x")),
            ),
        )))["p"]!!
        val sections = pw.sections
        val m = ChartModel.from(sections.first { it.type == "chart" }.config)
        assertNotNull(m)
        assertEquals("bar", m!!.type); assertEquals(listOf(0.333, 1.0), m.fractions); assertEquals(1, m.highlightIndex)
        assertNull("control: only a chart section keeps a raw config", sections.first { it.type == "header" }.config)
    }

    @Test
    fun talkBackReadsThePoints() {
        val m = ChartModel.from(block(line + mapOf("highlight_index" to 1, "highlight_label" to "Goal")).field_config)!!
        assertEquals("Chart: a 0, b 10. Goal: b.", m.accessibilityLabel)
    }

    private fun isGreen(c: Triple<Int, Int, Int>) = c.second > 200 && c.first < 80 && c.third < 80

    @Test
    fun aComparisonLineSharesTheScaleWithTheMainLine() {
        // main flat at 0, comparison flat at 10: on one scale the main line runs along the bottom (y=94) in blue and
        // the comparison along the top (y=10) in red.
        val f = render(block(mapOf(
            "chart_type" to "line", "color" to "#0000FF", "compare_color" to "#FF0000", "show_fill" to false, "show_labels" to false, "animate" to false,
            "points" to listOf(mapOf("label" to "a", "value" to 0), mapOf("label" to "b", "value" to 0)),
            "compare_points" to listOf(mapOf("value" to 10), mapOf("value" to 10)),
        )))
        assertTrue("the comparison line is red along the top", redNear(f, 100, 10))
        assertTrue("control: no red along the bottom (the main line is blue there)", !redNear(f, 100, 94))
        val plain = render(block(mapOf(
            "chart_type" to "line", "color" to "#0000FF", "compare_color" to "#FF0000", "show_fill" to false, "show_labels" to false, "animate" to false,
            "points" to listOf(mapOf("label" to "a", "value" to 0), mapOf("label" to "b", "value" to 0)),
        )))
        assertEquals("control: without compare_points nothing is red", 0, redCount(plain))
    }

    @Test
    fun aTrackedBarSitsAtTheBottomOfItsColumn() {
        // 2 slots of 100dp, bars 56dp wide (x 22..78, 122..178), plot y 10..94; the first bar is half height (y 52..94).
        val f = render(block(mapOf(
            "chart_type" to "bar", "color" to "#FF0000", "bar_track_color" to "#00FF00", "show_labels" to false, "animate" to false,
            "points" to listOf(mapOf("label" to "a", "value" to 5), mapOf("label" to "b", "value" to 10)),
        )))
        assertTrue("the column shows above the short bar: ${rgb(f, 50, 30)}", isGreen(rgb(f, 50, 30)))
        assertTrue("the short bar fills the column's bottom: ${rgb(f, 50, 80)}", isRed(rgb(f, 50, 80)))
        assertTrue("the full bar fills its column: ${rgb(f, 150, 30)}", isRed(rgb(f, 150, 30)))
        assertTrue("control: between the columns is white: ${rgb(f, 100, 50)}", isWhite(rgb(f, 100, 50)))
        val untracked = render(block(mapOf(
            "chart_type" to "bar", "color" to "#FF0000", "show_labels" to false, "animate" to false,
            "points" to listOf(mapOf("label" to "a", "value" to 5), mapOf("label" to "b", "value" to 10)),
        )))
        assertTrue("control: without a track, above the short bar is white", isWhite(rgb(untracked, 50, 30)))
    }

    // a comparison fill, and the series badge. Main line blue, comparison red, on one scale.
    private fun twoLines(mainValue: Int, compareValue: Int, extra: Map<String, Any> = emptyMap()) = mapOf(
        "chart_type" to "line", "color" to "#0000FF", "compare_color" to "#FF0000", "show_fill" to false, "show_labels" to false, "animate" to false,
        "points" to listOf(mapOf("label" to "a", "value" to mainValue), mapOf("label" to "b", "value" to mainValue)),
        "compare_points" to listOf(mapOf("value" to compareValue), mapOf("value" to compareValue)),
    ) + extra

    @Test
    fun aComparisonFillShadesItsSideOfTheLine() {
        val plain = render(block(twoLines(0, 10)))
        assertTrue("control: no fill, the middle is white", isWhite(rgb(plain, 100, 50)))
        val below = render(block(twoLines(0, 10, mapOf("compare_fill" to "below", "compare_fill_opacity" to 1))))
        assertTrue("below the top comparison line is red: ${rgb(below, 100, 50)}", isRed(rgb(below, 100, 50)))
        val above = render(block(twoLines(10, 0, mapOf("compare_fill" to "above", "compare_fill_opacity" to 1))))
        assertTrue("above the bottom comparison line is red: ${rgb(above, 100, 50)}", isRed(rgb(above, 100, 50)))
        val half = render(block(twoLines(0, 10, mapOf("compare_fill" to "below"))))
        val c = rgb(half, 100, 50)
        assertTrue("unset opacity is a faint tint (0.15): $c", c.first > 240 && c.second in 200..235)
    }

    private fun isBlue(c: Triple<Int, Int, Int>) = c.third > 200 && c.first < 80 && c.second < 80

    @Test
    fun aSeriesBadgeIsDrawnAtTheBottomLeft() {
        val plain = render(block(twoLines(0, 10)))
        assertEquals("control: no blue above the bottom line at the left", 0, (8..60).count { isBlue(rgb(plain, it, 82)) })
        val f = render(block(twoLines(0, 10, mapOf("series_badge_text" to "WWW"))))
        assertTrue("the blue pill sits at the bottom-left", (8..60).count { isBlue(rgb(f, it, 82)) } > 10)
        assertTrue("control: nothing at the right", (150..190).none { isBlue(rgb(f, it, 82)) })
    }

    private fun isDark(c: Triple<Int, Int, Int>) = c.first < 90 && c.second < 90 && c.third < 90
    private fun isYellow(c: Triple<Int, Int, Int>) = c.first > 220 && c.second > 200 && c.third < 120
    private fun inPill(b: Bitmap, pred: (Triple<Int, Int, Int>) -> Boolean) = (4..80).sumOf { x -> (74..90).count { y -> pred(rgb(b, x, y)) } }

    // #2997: the pill holds its whole word: a 16dp pill (2 + 12 + 2, the console's) with blue under the lowest ink row,
    // descender included. Red before: the Material 24sp line made the pill 28dp tall in the 18dp row, so the row cut it
    // through the text and the word's bottom was missing. CONTROL: ink is found at all (the white "Wg" on the blue pill).
    @Test
    fun theBadgePillHoldsItsWholeWord() {
        themed = true
        val f = render(block(twoLines(0, 10, mapOf("series_badge_text" to "Wg"))))
        assertTrue("control: the blue pill is drawn", (8..60).count { isBlue(rgb(f, it, 82)) } > 10)
        // the word's own layout: with Material's 24sp body line in the 18dp badge row its text box is cut, and the
        // layout says so (didOverflowHeight); with the 12sp line it fits whole.
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onNodeWithText("Wg", useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val r = results.first()
        assertFalse("the word is laid out whole, not cut by its row (line ${r.layoutInput.style.lineHeight}, height ${r.size.height}px)", r.didOverflowHeight)
    }

    // The pill's text is read off the pill's fill (the series colour): dark ink on a light fill, white on a dark one.
    @Test
    fun theBadgePillTextIsReadOffItsFill() {
        val light = render(block(twoLines(0, 10, mapOf("color" to "#FFFF00", "series_badge_text" to "WWW"))))
        assertTrue("the yellow pill is drawn", inPill(light, ::isYellow) > 20)
        assertTrue("dark ink on the yellow pill: ${inPill(light, ::isDark)} dark px", inPill(light, ::isDark) > 5)
        val dark = render(block(twoLines(0, 10, mapOf("series_badge_text" to "WWW"))))
        assertTrue("control: the blue pill is drawn", (8..60).count { isBlue(rgb(dark, it, 82)) } > 10)
        assertEquals("control: white ink on the blue pill, no dark px", 0, inPill(dark, ::isDark))
    }

    // `compare_fill: above_baseline`. The comparison line starts mid-plot (5 of 0-10), dips to 0, ends at 10;
    // the main line is flat at 0. Plot y 10…94, x 8 / 100 / 192, straight segments: the baseline is y 52, and at x 170
    // the rising line is at y ≈ 30.
    private fun dipAndRise(fill: String) = mapOf(
        "chart_type" to "line", "color" to "#0000FF", "compare_color" to "#FF0000", "show_fill" to false, "show_labels" to false,
        "animate" to false, "smooth" to false, "compare_fill" to fill, "compare_fill_opacity" to 1,
        "points" to listOf(mapOf("label" to "a", "value" to 0), mapOf("label" to "b", "value" to 0), mapOf("label" to "c", "value" to 0)),
        "compare_points" to listOf(mapOf("value" to 5), mapOf("value" to 0), mapOf("value" to 10)),
    )

    @Test
    fun aBaselineFillShadesOnlyWhereTheLineRisesAboveItsStart() {
        val f = render(block(dipAndRise("above_baseline")))
        assertTrue("between the risen line and the baseline is red: ${rgb(f, 170, 42)}", isRed(rgb(f, 170, 42)))
        assertTrue("above the line stays white: ${rgb(f, 170, 20)}", isWhite(rgb(f, 170, 20)))
        assertTrue("where the line dips under its start, nothing is filled: ${rgb(f, 50, 62)}", isWhite(rgb(f, 50, 62)))
        val above = render(block(dipAndRise("above")))
        assertTrue("control: `above` fills over the line to the top: ${rgb(above, 170, 20)}", isRed(rgb(above, 170, 20)))
        val none = render(block(dipAndRise("above-baseline")))
        assertTrue("control: a hyphenated spelling draws no fill: ${rgb(none, 170, 42)}", isWhite(rgb(none, 170, 42)))
    }

    // `grid_top_value`: the main line runs 0 -> 10 (plot y 10…94, no labels), guide lines in pure green at 35%. With the
    // top guide line at 5 the lines sit at y 52 / 73 / 94 (red before: always 10 / 52 / 94). Control: unset keeps y 10.
    private fun gridLine(b: Bitmap, y: Int) = (0 until b.width).any { x ->
        (-1..1).any { dy -> rgb(b, x, y + dy).let { it.second > 240 && it.first < 235 && it.third < 235 && it.first > 60 } }
    }
    private fun gridChart(extra: Map<String, Any>) = mapOf(
        "chart_type" to "line", "color" to "#FF0000", "label_color" to "#00FF00", "show_fill" to false, "show_labels" to false,
        "animate" to false, "show_grid" to true,
        "points" to listOf(mapOf("label" to "a", "value" to 0), mapOf("label" to "b", "value" to 10)),
    ) + extra

    @Test
    fun theTopGuideLineSitsAtTheAuthoredValue() {
        val f = render(block(gridChart(mapOf("grid_top_value" to 5))))
        assertTrue("a guide line at the value's level (y 52)", gridLine(f, 52))
        assertTrue("the middle one halfway to the bottom (y 73)", gridLine(f, 73))
        assertTrue("none at the plot's top (y 10)", !gridLine(f, 10))
        val plain = render(block(gridChart(emptyMap())))
        assertTrue("control: unset keeps a guide line at the plot's top (y 10)", gridLine(plain, 10))
        assertTrue("control: and none at y 73", !gridLine(plain, 73))
    }
}
