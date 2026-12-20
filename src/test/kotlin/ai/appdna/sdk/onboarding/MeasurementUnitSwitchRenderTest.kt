package ai.appdna.sdk.onboarding

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One two-sided switch drives two measurement wheels, RENDERED through the real [ContentBlockRendererView] on one step
 * answer map: tapping the switch's OFF label turns the height wheel into a feet + inches drum and the weight wheel into
 * pounds, each wheel keeps its stored base value, and tapping the ON label turns both back. CONTROL in the same file: a
 * wheel without `unit_source` keeps its own unit when the same switch flips, so a pass is the source being followed and
 * not every wheel reacting to any change. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MeasurementUnitSwitchRenderTest {

    @get:Rule val compose = createComposeRule()

    private val height = listOf(
        mapOf("id" to "cm", "label" to "cm", "min" to 120, "max" to 220, "step" to 1, "decimals" to 0, "factor" to 1, "offset" to 0),
        mapOf("id" to "in", "label" to "in", "min" to 47, "max" to 87, "step" to 1, "decimals" to 0, "factor" to 0.393701, "offset" to 0,
            "parts" to listOf(mapOf("label" to "ft", "factor" to 12), mapOf("label" to "in"))),
    )
    private val weight = listOf(
        mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 1, "decimals" to 0, "factor" to 1, "offset" to 0),
        mapOf("id" to "lb", "label" to "lb", "min" to 66, "max" to 441, "step" to 1, "decimals" to 0, "factor" to 2.20462, "offset" to 0),
    )

    private fun blocks(followWeight: Boolean): List<ContentBlock> = listOf(
        ContentBlock(id = "sw", type = "input_toggle", field_id = "metric", field_label = "Metric",
            field_config = mapOf("label_off" to "Imperial", "default_value" to true)),
        ContentBlock(id = "h", type = "wheel_picker", field_id = "height", field_config = mapOf(
            "measurement_type" to "height", "measurement_style" to "wheel", "measurement_default" to 168, "unit_default" to "cm",
            "show_value" to false, "units" to height,
            "unit_source" to mapOf("field_id" to "metric", "on" to "cm", "off" to "in"))),
        ContentBlock(id = "w", type = "wheel_picker", field_id = "weight", field_config = mapOf(
            "measurement_type" to "weight", "measurement_style" to "wheel", "measurement_default" to 70, "unit_default" to "kg",
            "show_value" to false, "units" to weight) +
            (if (followWeight) mapOf("unit_source" to mapOf("field_id" to "metric", "on" to "kg", "off" to "lb")) else emptyMap())),
    )

    @Test fun oneSwitchDrivesBothWheelsAndKeepsTheirValues() {
        val answers = mutableStateMapOf<String, Any>()
        compose.setContent { ContentBlockRendererView(blocks = blocks(followWeight = true), onAction = {}, toggleValues = mutableMapOf(), inputValues = answers) }
        compose.waitForIdle()
        // The switch draws both labels, and starts on Metric (its default).
        compose.onNodeWithTag("input_toggle.sides").assertExists()
        assertEquals(true, answers["metric"])
        assertEquals("cm", answers["height_display_unit"])
        assertEquals("kg", answers["weight_display_unit"])

        compose.onNodeWithText("Imperial").performClick()
        compose.waitForIdle()
        assertEquals(false, answers["metric"])
        assertEquals("in", answers["height_display_unit"])
        assertEquals("lb", answers["weight_display_unit"])
        // 168 cm = 66.14 in -> 5 ft 6 in, two columns; 70 kg = 154 lb. The stored base is unchanged.
        assertEquals(66L, answers["height_display_value"])
        assertEquals(168L, answers["height"])
        assertEquals(154L, answers["weight_display_value"])
        assertEquals(70L, answers["weight"])
        compose.onNodeWithTag("measurement.compound.major").assertExists()
        compose.onNodeWithTag("measurement.compound.minor").assertExists()
        assertTrue("the feet column shows 5 ft", compose.onAllNodesWithText("5 ft").fetchSemanticsNodes().isNotEmpty())
        assertTrue("the inches column shows 6 in", compose.onAllNodesWithText("6 in").fetchSemanticsNodes().isNotEmpty())
        assertTrue("the weight rows carry the unit (show_value false)", compose.onAllNodesWithText("154 lb").fetchSemanticsNodes().isNotEmpty())

        // A pick in the inches column keeps the feet: 5 ft 7 in = 67 in = 170.18 cm, stored 170.
        compose.onNode(hasText("7 in") and hasAncestorTag("measurement.compound.minor"), useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(67L, answers["height_display_value"])
        assertEquals(170L, answers["height"])

        compose.onNodeWithText("Metric").performClick()
        compose.waitForIdle()
        assertEquals(true, answers["metric"])
        assertEquals("cm", answers["height_display_unit"])
        assertEquals(170L, answers["height_display_value"])
        assertEquals("kg", answers["weight_display_unit"])
        assertEquals(70L, answers["weight"])
    }

    @Test fun controlAWheelWithoutUnitSourceKeepsItsUnit() {
        val answers = mutableStateMapOf<String, Any>()
        compose.setContent { ContentBlockRendererView(blocks = blocks(followWeight = false), onAction = {}, toggleValues = mutableMapOf(), inputValues = answers) }
        compose.waitForIdle()
        compose.onNodeWithText("Imperial").performClick()
        compose.waitForIdle()
        assertEquals("in", answers["height_display_unit"])
        assertEquals("kg", answers["weight_display_unit"])
        // Its own toggle is still drawn (no unit_source).
        assertTrue(compose.onAllNodesWithText("lb").fetchSemanticsNodes().isNotEmpty())
    }

    private fun hasAncestorTag(tag: String) = androidx.compose.ui.test.hasAnyAncestor(hasTestTag(tag))
}
