package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * OPERATES a step with a segmented unit choice and a bound number input through the real renderer: tapping the unit
 * converts the number, redraws its unit and stores both. Control: without the binding the number does not move.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UnitBindingRenderTest {
    @get:Rule val compose = createComposeRule()
    private val inputs = mutableStateMapOf<String, Any>()

    private fun show(type: String, bound: Boolean = true, style: String? = "ruler", default: Any? = 63.5, choiceFirst: Boolean = true) {
        val fc = mutableMapOf<String, Any>("min_value" to 80, "max_value" to 400, "step" to 1)
        default?.let { fc["default_value"] = it }
        style?.let { fc["slider_style"] = it }
        if (bound) fc["unit_binding"] = mapOf("field_id" to "unit", "units" to listOf(
            mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.5, "factor" to 1),
            mapOf("id" to "lbs", "label" to "lbs", "min" to 66, "max" to 441, "step" to 1, "factor" to 2.20462)))
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
            mapOf("id" to "u", "type" to "input_segmented", "field_id" to "unit", "field_options" to listOf(mapOf("id" to "lbs", "label" to "Pounds", "value" to "lbs"), mapOf("id" to "kg", "label" to "Kilos", "value" to "kg")), "field_config" to mapOf("default_value" to "lbs")),
            mapOf("id" to "w", "type" to type, "field_id" to "weight", "field_label" to "Weight", "field_config" to fc),
        ).let { if (choiceFirst) it else it.reversed() }))?.config?.content_blocks ?: error("did not parse")
        compose.setContent { MaterialTheme { Column { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = inputs) } } }
        compose.waitForIdle()
    }
    private fun weight() = (inputs["weight"] as Number).toDouble()
    private fun tap(t: String) { compose.onNodeWithText(t).performClick(); compose.waitForIdle() }

    @Test fun tappingTheUnitConvertsTheRulerAndStoresTheUnitShown() {
        show("input_slider")
        assertEquals(140.0, weight(), 0.0); assertEquals("lbs", inputs["weight_unit"]); compose.onNodeWithText("140").assertExists()
        tap("Kilos")
        compose.onNodeWithText("63.5").assertExists()
        assertEquals(63.5, weight(), 0.0); assertEquals("kg", inputs["weight_unit"]); assertEquals("kg", inputs["unit"])
        tap("Pounds"); tap("Kilos")
        assertEquals("there and back is the same number", 63.5, weight(), 0.0)
        compose.onNodeWithTag(RulerSlider.TAG_TRACK).performTouchInput { swipeLeft(startX = centerX + 120f, endX = centerX - 120f) }
        compose.waitForIdle()
        val kg = weight(); assertTrue("the drag moved it: $kg", kg > 63.5); assertEquals("kg", inputs["weight_unit"])
        tap("Pounds")
        assertEquals(Math.floor(kg * 2.20462 + 0.5), weight(), 0.0); assertEquals("lbs", inputs["weight_unit"])
    }
    @Test fun theStepperConverts() {
        show("input_stepper", style = null)
        compose.onNodeWithText("140 lbs").assertExists(); tap("Kilos"); compose.onNodeWithText("64 kg").assertExists()
        compose.onNodeWithContentDescription("Increase").performClick(); compose.waitForIdle()
        assertEquals(65.0, weight(), 0.0); tap("Pounds"); compose.onNodeWithText("143 lbs").assertExists(); assertEquals("lbs", inputs["weight_unit"])
    }
    @Test fun theNumberFieldConvertsWhatWasTyped() {
        show("input_number", style = null, default = null)
        assertNull(inputs["weight"])
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement("155"); compose.waitForIdle()
        assertEquals(155.0, weight(), 0.0); assertEquals("lbs", inputs["weight_unit"])
        tap("Kilos")
        compose.onNodeWithText("70.5").assertExists(); compose.onNodeWithTag("unit_binding.unit").assertExists()
        assertEquals(70.5, weight(), 0.0); assertEquals("kg", inputs["weight_unit"])
    }
    @Test fun repeatedTogglesDoNotDriftAndAnOutOfRangeResultIsClamped() {
        show("input_number", style = null, default = null)
        fun type(t: String) { compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement(t); compose.waitForIdle() }
        type("155")
        repeat(5) { tap("Kilos"); assertEquals(70.5, weight(), 0.0); tap("Pounds"); assertEquals(155.0, weight(), 0.0) }
        type("500"); tap("Kilos")
        assertEquals("500 lbs is 226.8 kg, clamped to 200", 200.0, weight(), 0.0); assertEquals("kg", inputs["weight_unit"])
        tap("Pounds"); assertEquals(441.0, weight(), 0.0)
    }
    /** The choice sets its own default while the number is starting: the start is not the user's edit, whichever block comes first. */
    @Test fun theNumberStartsRightWhenTheChoiceSetsItsDefaultFirst() = startsRight(true)
    @Test fun theNumberStartsRightWhenTheChoiceComesAfterIt() = startsRight(false)
    private fun startsRight(choiceFirst: Boolean) {
        show("input_slider", choiceFirst = choiceFirst)
        assertEquals("lbs", inputs["unit"]); assertEquals(140.0, weight(), 0.0); assertEquals("lbs", inputs["weight_unit"])
        compose.onNodeWithText("140").assertExists()
        tap("Kilos"); assertEquals(63.5, weight(), 0.0)
    }
    @Test fun theStepperStartsRightWhenTheChoiceComesAfterIt() {
        show("input_stepper", style = null, choiceFirst = false)
        assertEquals(140.0, weight(), 0.0); tap("Kilos"); assertEquals(64.0, weight(), 0.0)
    }
    /** Returning to the screen: the saved number is read in its saved unit, then shown in the unit the choice holds. */
    @Test fun aSavedNumberIsReadInItsSavedUnit() {
        inputs["weight"] = 65.5; inputs["weight_unit"] = "kg"; inputs["unit"] = "lbs"
        show("input_slider")
        assertEquals(144.0, weight(), 0.0); assertEquals("lbs", inputs["weight_unit"])
    }
    @Test fun thePlainTrackConverts() {
        show("input_slider", style = null); compose.onNodeWithText("140 lbs").assertExists(); tap("Kilos"); compose.onNodeWithText("63.5 kg").assertExists()
        // #3505 — the number is SEEN beside the label, not only present in the tree (it was measured at zero width).
        val v = compose.onNodeWithText("63.5 kg").fetchSemanticsNode()
        org.junit.Assert.assertTrue("the value has a width beside the label: ${v.size}", v.size.width > 0)
    }
    @Test fun controlWithoutTheBindingTheNumberDoesNotMove() {
        show("input_slider", bound = false, default = 140); tap("Kilos")
        assertEquals(140.0, weight(), 0.0); assertNull(inputs["weight_unit"]); assertEquals("kg", inputs["unit"])
        assertEquals(0, compose.onAllNodesWithText("63.5").fetchSemanticsNodes().size)
    }
}
