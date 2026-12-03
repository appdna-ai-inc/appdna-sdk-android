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
 * DEFECTS calai-09 — the measurement ruler, RENDERED through the real [MeasurementWheelBlock]: with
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

    private fun render(extra: Map<String, Any>) {
        val cfg = mapOf<String, Any>("measurement_type" to "weight", "measurement_style" to "ruler", "measurement_default" to 77,
            "unit_default" to "kg", "units" to units) + extra
        val block = ContentBlock(id = "w", type = "wheel_picker", field_id = "weight", field_config = cfg)
        val config = parseMeasurementConfig(block) ?: error("measurement mode must resolve")
        compose.setContent { Box(Modifier.fillMaxWidth().background(Color.White)) { MeasurementWheelBlock(block, config, mutableMapOf()) } }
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

    // #2829 — `ruler_fill_color` shades the ruler band from its leading edge to the needle (red before: no such node).
    @Test fun rulerFillColorShadesTheLeadingHalfOfTheRuler() {
        render(mapOf("ruler_fill_color" to "#E4E4E8"))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val f = compose.onNodeWithTag("measurement.ruler_fill", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val mid = (root.left + root.right).value / 2
        assertTrue("from the leading edge: ${f.left}", kotlin.math.abs((f.left - root.left).value) < 1f)
        assertTrue("to the needle (centre $mid): ${f.right}", kotlin.math.abs(f.right.value - mid) < 1.5f)
        assertTrue("the ruler band's height (84dp): ${f.bottom - f.top}", kotlin.math.abs((f.bottom - f.top).value - 84f) < 1f)
    }

    @Test fun controlNoShadeWhenUnsetOrBlank() {
        render(emptyMap())
        compose.onAllNodesWithTag("measurement.ruler_fill", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun controlABlankColourIsNoShade() {
        render(mapOf("ruler_fill_color" to "   "))
        compose.onAllNodesWithTag("measurement.ruler_fill", useUnmergedTree = true).assertCountEquals(0)
    }

    // #2853 — authored tick geometry: minor 40dp / major 60dp long, 4dp wide, 10dp apart (red before: fixed 2 x 18 / 32 in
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

    @Test fun controlDefaultTicksKeepTodaysLook() {
        render(mapOf("ruler_labels" to false))
        val d = compose.density.density
        val minor = tickBounds("measurement.ruler_tick")
        assertTrue("minor 18dp", kotlin.math.abs(minor[0].height / d - 18f) < 1f)
        assertTrue("2dp wide", kotlin.math.abs(minor[0].width / d - 2f) < 0.6f)
        assertTrue("16dp apart", kotlin.math.abs((minor[1].left - minor[0].left) / d - 16f) < 1f)
    }

    // #2853 — `unit_font_weight` reaches the unit label: a black-weight "kg" is wider than the default medium one.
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

    // #2867 — the centre needle: 2dp x 70dp when authored (red before: fixed 2 x 46), and the ruler grows to a 100dp
    // needle. Control: unset keeps today's 2 x 46 in an 84dp ruler.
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
