package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The measurement ruler, RENDERED through the real [MeasurementWheelBlock]: with
 * `unit_toggle_style: "pill"` the unit toggle is a small pill that hugs its two labels, and with `ruler_labels: false`
 * the ruler draws no numbers (red before: neither key existed, so a flow could not reach the console's look).
 * Controls: absent keys keep today's look — numbers at the major ticks and the wide segmented bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MeasurementRulerLooksTest {
    @get:Rule val compose = createComposeRule()

    private val units = listOf(
        mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0),
        mapOf("id" to "lb", "label" to "lb", "min" to 66, "max" to 441, "step" to 0.2, "decimals" to 1, "factor" to 2.20462, "offset" to 0),
    )

    // `themed`: inside a MaterialTheme, as OnboardingActivity draws every step — its text style (a 24sp line) is what
    // an unstyled Text inherits on a device.
    private fun render(extra: Map<String, Any>, themed: Boolean = false) {
        val cfg = mapOf<String, Any>("measurement_type" to "weight", "measurement_style" to "ruler", "measurement_default" to 77,
            "unit_default" to "kg", "units" to units) + extra
        val block = ContentBlock(id = "w", type = "wheel_picker", field_id = "weight", field_config = cfg)
        val config = parseMeasurementConfig(block) ?: error("measurement mode must resolve")
        compose.setContent {
            val body = @androidx.compose.runtime.Composable {
                Box(Modifier.fillMaxWidth().background(Color.White)) { MeasurementWheelBlock(block, config, mutableMapOf()) }
            }
            if (themed) androidx.compose.material3.MaterialTheme { body() } else body()
        }
        compose.waitForIdle()
    }

    @Test fun withThePillStyleTheUnitToggleHugsItsLabels() {
        render(mapOf("unit_toggle_style" to "pill"))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val t = compose.onNodeWithTag("measurement.unit_toggle", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val w = (t.right - t.left).value
        assertTrue("the pill hugs two short labels: $w dp", w < 120f)
        assertTrue("centred", kotlin.math.abs((t.left + t.right).value / 2 - (root.left + root.right).value / 2) < 2f)
    }

    @Test fun controlTheDefaultToggleIsTodaysWideBar() {
        render(emptyMap())
        val t = compose.onNodeWithTag("measurement.unit_toggle", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("today's segmented bar: ${t.right - t.left}", (t.right - t.left).value > 200f)
    }

    @Test fun rulerLabelsFalseDrawsNoNumbers() {
        render(mapOf("ruler_labels" to false))
        compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun controlNumbersByDefault() {
        render(emptyMap())
        assertTrue(compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    // `ruler_fill_color` shades the ruler band from its leading edge to the needle (red before: no such node).
    @Test fun rulerFillColorShadesTheLeadingHalfOfTheRuler() {
        render(mapOf("ruler_fill_color" to "#E4E4E8"))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val f = compose.onNodeWithTag("measurement.ruler_fill", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val mid = (root.left + root.right).value / 2
        assertTrue("from the leading edge: ${f.left}", kotlin.math.abs((f.left - root.left).value) < 1f)
        assertTrue("to the needle (centre $mid): ${f.right}", kotlin.math.abs(f.right.value - mid) < 1.5f)
        // As tall as its tallest part, at least 56 (32dp majors + 14dp of numbers here), as the console draws it.
        assertTrue("the ruler band's height (56dp): ${f.bottom - f.top}", kotlin.math.abs((f.bottom - f.top).value - 56f) < 1f)
    }

    // A tape authored as the source screen draws it (ticks 30 / 50, a 70dp needle, a shaded band, no numbers): the
    // ticks stand on the band's foot, the needle runs from its top, and the selected tick sits under the needle. Red
    // before: the tape was centred in a fixed 84dp band (feet ~10dp above the foot, needle 7dp below the top) and the
    // row of columns was laid out from the band's left edge, so no tick sat under the needle. CONTROL: the band is the
    // needle's 70dp, so "on the foot" is measured against a band of known height.
    @Test fun ticksStandOnTheFootAndTheNeedleSpansTheBand() {
        render(mapOf("ruler_labels" to false, "tick_height" to 30, "major_tick_height" to 50, "needle_height" to 70, "ruler_fill_color" to "#E4E4E8"))
        val d = compose.density.density
        val band = compose.onNodeWithTag("measurement.ruler_fill", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the band is the needle's height: ${band.bottom - band.top}", kotlin.math.abs((band.bottom - band.top).value - 70f) < 1f)
        val n = needle()
        assertTrue("the needle starts at the band's top (${n.top} vs ${band.top})", kotlin.math.abs((n.top - band.top).value) < 1f)
        val ticks = tickBounds("measurement.ruler_tick") + tickBounds("measurement.ruler_tick_major")
        assertTrue("ticks drawn", ticks.size > 10)
        for (t in ticks) assertTrue("a tick's foot is the band's foot (${t.bottom / d} vs ${band.bottom.value})", kotlin.math.abs(t.bottom / d - band.bottom.value) < 1f)
        val needleX = (n.left + n.right).value / 2
        val nearest = ticks.minOf { kotlin.math.abs((it.left + it.right) / 2 / d - needleX) }
        assertTrue("a tick sits under the needle (nearest ${nearest}dp off)", nearest < 1f)
    }

    @Test fun controlNoShadeWhenUnsetOrBlank() {
        render(emptyMap())
        compose.onAllNodesWithTag("measurement.ruler_fill", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun controlABlankColourIsNoShade() {
        render(mapOf("ruler_fill_color" to "   "))
        compose.onAllNodesWithTag("measurement.ruler_fill", useUnmergedTree = true).assertCountEquals(0)
    }

    // authored tick geometry: minor 40dp / major 60dp long, 4dp wide, 10dp apart (red before: fixed 2 x 18 / 32 in
    // 16dp columns). Control: the default ticks keep today's 2 x 18 / 32 at a 16dp pitch.
    private fun tickBounds(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        .map { it.boundsInRoot }.filter { it.width > 0f && it.height > 0f }.sortedBy { it.left } // ticks clipped off the ruler's edges have empty bounds

    @Test fun authoredTickGeometryIsDrawn() {
        render(mapOf("ruler_labels" to false, "tick_width" to 4, "tick_height" to 40, "major_tick_height" to 60, "tick_spacing" to 10, "major_tick_interval" to 10))
        val d = compose.density.density
        val minor = tickBounds("measurement.ruler_tick"); val major = tickBounds("measurement.ruler_tick_major")
        assertTrue("minor ticks drawn", minor.size > 10)
        assertTrue("minor 40dp long: ${minor[0].height / d}", kotlin.math.abs(minor[0].height / d - 40f) < 1f)
        assertTrue("4dp wide: ${minor[0].width / d}", kotlin.math.abs(minor[0].width / d - 4f) < 0.6f)
        assertTrue("major 60dp long: ${major[0].height / d}", kotlin.math.abs(major[0].height / d - 60f) < 1f)
        assertTrue("10dp apart: ${(minor[1].left - minor[0].left) / d}", kotlin.math.abs((minor[1].left - minor[0].left) / d - 10f) < 1f)
        // a major every 10: between two majors, nine minors
        val m0 = major[0].left; val m1 = major[1].left
        assertTrue("major every 10 ticks", minor.count { it.left > m0 && it.left < m1 } == 9)
    }

    // With the numbers ON, a tall major tick is drawn at its authored length: the numbers' row is the 14dp the band
    // makes room for. Red before: the 10sp label took the theme's 24sp line, the column overflowed the band and the
    // band clipped the top of the major (48 -> 46.1dp under a 70dp needle, 48 -> 38dp with the default needle).
    // CONTROL: the same ticks with `ruler_labels: false` (no numbers' row) are 48dp either way.
    private fun majorHeightWithNumbers(extra: Map<String, Any>): Float {
        render(mapOf<String, Any>("tick_width" to 1, "tick_height" to 22, "major_tick_height" to 48, "tick_spacing" to 10,
            "major_tick_interval" to 10, "ruler_fill_color" to "#E4E4E8") + extra, themed = true)
        val d = compose.density.density
        // the band is the fill's bounds (the ruler clips to it); a major's VISIBLE length is its part inside the band
        val band = compose.onNodeWithTag("measurement.ruler_fill", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val major = tickBounds("measurement.ruler_tick_major")
        assertTrue("major ticks drawn", major.isNotEmpty())
        val visible = major.maxOf { minOf(it.bottom / d, band.bottom.value) - maxOf(it.top / d, band.top.value) }
        val labels = compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot.height / d }
        println("RULER2853 extra=$extra band=${band.top}..${band.bottom} major=${major.map { it.top / d to it.bottom / d }.take(2)} visible=$visible labelH=${labels.take(2)}")
        return visible
    }

    @Test fun aTallMajorTickIsWholeWithNumbersOnUnderALongNeedle() {
        val h = majorHeightWithNumbers(mapOf("needle_width" to 3, "needle_height" to 70))
        assertTrue("major 48dp with numbers on and a 70dp needle: $h", kotlin.math.abs(h - 48f) < 1f)
    }

    @Test fun aTallMajorTickIsWholeWithNumbersOnUnderTheDefaultNeedle() {
        val h = majorHeightWithNumbers(emptyMap())
        assertTrue("major 48dp with numbers on and the default needle: $h", kotlin.math.abs(h - 48f) < 1f)
    }

    @Test fun controlATallMajorTickWithoutNumbers() {
        val h = majorHeightWithNumbers(mapOf("ruler_labels" to false))
        assertTrue("CONTROL: major 48dp with no numbers' row: $h", kotlin.math.abs(h - 48f) < 1f)
    }

    // The numbers still sit above their majors, whole: the label is not clipped by its 14dp row or by the band.
    @Test fun theNumbersStillSitWholeAboveTheirMajors() {
        render(mapOf<String, Any>("major_tick_height" to 48, "needle_height" to 70, "needle_width" to 3), themed = true)
        val labels = compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.width > 0f && it.height > 0f }
        val major = tickBounds("measurement.ruler_tick_major")
        assertTrue("labels drawn", labels.isNotEmpty())
        val d = compose.density.density
        for (l in labels) assertTrue("a label at least 10dp tall: ${l.height / d}", l.height / d >= 10f)
        val nearest = labels.minBy { kotlin.math.abs(it.center.x - major[0].center.x) }
        assertTrue("the label is above its major (${nearest.bottom / d} <= ${major[0].top / d})", nearest.bottom <= major[0].top + 1f)
    }

    @Test fun controlDefaultTicksKeepTodaysLook() {
        render(mapOf("ruler_labels" to false))
        val d = compose.density.density
        val minor = tickBounds("measurement.ruler_tick")
        assertTrue("minor 18dp", kotlin.math.abs(minor[0].height / d - 18f) < 1f)
        assertTrue("2dp wide", kotlin.math.abs(minor[0].width / d - 2f) < 0.6f)
        assertTrue("16dp apart", kotlin.math.abs((minor[1].left - minor[0].left) / d - 16f) < 1f)
    }

    // `unit_font_weight` reaches the unit label: a black-weight "kg" is wider than the default medium one.
    @Test fun unitFontWeightWidensTheUnitLabel() {
        fun block(extra: Map<String, Any>): Pair<ContentBlock, MeasurementConfig> {
            val cfg = mapOf<String, Any>("measurement_type" to "weight", "measurement_style" to "ruler", "measurement_default" to 77,
                "unit_default" to "kg", "units" to units, "unit_font_size" to 40) + extra
            val b = ContentBlock(id = "w", type = "wheel_picker", field_id = "weight", field_config = cfg)
            return b to (parseMeasurementConfig(b) ?: error("measurement mode must resolve"))
        }
        val (mb, mc) = block(emptyMap()); val (hb, hc) = block(mapOf("unit_font_weight" to 900))
        compose.setContent {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth().background(Color.White)) {
                MeasurementWheelBlock(mb, mc, mutableMapOf()); MeasurementWheelBlock(hb, hc, mutableMapOf())
            }
        }
        compose.waitForIdle()
        val w = compose.onAllNodesWithTag("measurement.unit", useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.width }
        assertTrue("two unit labels: $w", w.size == 2)
        assertTrue("black kg wider than medium: $w", w[1] > w[0] + 1f)
    }

    // the centre needle: 2dp x 70dp when authored (red before: fixed 2 x 46), and the ruler grows to a 100dp
    // needle. Control: unset keeps today's 2 x 46.
    private fun needle() = compose.onNodeWithTag("measurement.ruler_needle", useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test fun authoredNeedleIsDrawn() {
        render(mapOf("ruler_labels" to false, "needle_width" to 4, "needle_height" to 70))
        val n = needle()
        assertTrue("70dp long: ${n.bottom - n.top}", kotlin.math.abs((n.bottom - n.top).value - 70f) < 1f)
        assertTrue("4dp wide: ${n.right - n.left}", kotlin.math.abs((n.right - n.left).value - 4f) < 0.6f)
    }

    @Test fun aLongNeedleGrowsTheRuler() {
        render(mapOf("ruler_labels" to false, "needle_height" to 100))
        val n = needle()
        assertTrue("100dp long, not clipped to 84: ${n.bottom - n.top}", kotlin.math.abs((n.bottom - n.top).value - 100f) < 1f)
    }

    @Test fun controlDefaultNeedleKeepsTodaysLook() {
        render(mapOf("ruler_labels" to false))
        val n = needle()
        assertTrue("46dp long: ${n.bottom - n.top}", kotlin.math.abs((n.bottom - n.top).value - 46f) < 1f)
        assertTrue("2dp wide: ${n.right - n.left}", kotlin.math.abs((n.right - n.left).value - 2f) < 0.6f)
    }
}
