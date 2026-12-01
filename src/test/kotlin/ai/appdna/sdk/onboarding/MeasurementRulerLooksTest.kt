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
 * DEFECTS calai-09 — the measurement ruler, RENDERED through the real [MeasurementWheelBlock]: the unit toggle is a
 * small pill that hugs its two labels (it was a bar spanning most of the width), and the ruler draws no numbers under
 * its ticks unless `ruler_labels: true` (it always drew them; the console never did). Red before the fix on both.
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

    @Test fun theUnitToggleIsASmallPill() {
        render(emptyMap())
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val t = compose.onNodeWithTag("measurement.unit_toggle", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val w = (t.right - t.left).value
        assertTrue("the pill hugs two short labels: $w dp", w < 120f)
        assertTrue("centred", kotlin.math.abs((t.left + t.right).value / 2 - (root.left + root.right).value / 2) < 2f)
    }

    @Test fun noNumbersUnderTheRulerByDefault() {
        render(emptyMap())
        compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun numbersWithRulerLabels() {
        render(mapOf("ruler_labels" to true))
        assertTrue(compose.onAllNodesWithTag("measurement.ruler_label", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }
}
