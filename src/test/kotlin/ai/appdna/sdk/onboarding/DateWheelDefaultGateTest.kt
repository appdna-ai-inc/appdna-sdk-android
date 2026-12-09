package ai.appdna.sdk.onboarding

import ai.appdna.sdk.AppDNA
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A date wheel left on its authored default does not satisfy a CTA gated on it (owner decision on the date wheel): the
 * default is still stored under `field_id`, so an ungated flow submits it, but it is marked `<field_id>_untouched` and
 * the gate reads that as nothing picked. Moving the wheel removes the marker and the gate holds. A restored answer
 * (the user came back to the step) is theirs and carries no marker.
 *
 * Driven through the real `DateWheelPickerBlock` (what it stores) and the real `CtaDependencies.met` (what the button
 * reads). THE CONTROL is the moved wheel: the same reader then reports the gate met, so "not met" is not a reader that
 * never sees the answer.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelDefaultGateTest {
    @get:Rule val compose = createComposeRule()
    private var savedZone: String? = null
    @Before fun save() { savedZone = AppDNA.appTimeZoneId; AppDNA.appTimeZoneId = null }
    @After fun restore() { AppDNA.appTimeZoneId = savedZone }

    private val wheel = ContentBlock(id = "dw", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
        default_date_value = "2000-01-01", wheel_height = 200.0, field_config = mapOf("picker_variant" to "wheel"))
    private val button = ContentBlock(id = "go", type = "button", text = "Continue",
        field_config = mapOf("cta_dependencies" to listOf(mapOf("block_id" to "dw", "condition" to "answered"))))

    private fun show(inputs: MutableMap<String, Any>) {
        compose.setContent { DateWheelPickerBlock(wheel, inputs) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    @Test fun anUntouchedDefaultIsStoredButDoesNotOpenTheGate() {
        val inputs = mutableMapOf<String, Any>()
        show(inputs)
        assertEquals("the default is still the stored answer", "2000-01-01", inputs["born"])
        assertEquals(true, inputs["born_untouched"])
        assertFalse("an untouched default opened the gate", CtaDependencies.met(button, listOf(wheel, button), inputs))
    }

    @Test fun theControlAMovedWheelOpensTheGate() {
        val inputs = mutableMapOf<String, Any>()
        show(inputs)
        compose.onNode(hasText("2") and hasAnyAncestor(hasTestTag("date_wheel.day"))).performClick()
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        assertEquals("2000-01-02", inputs["born"])
        assertFalse("the marker survived a move", inputs.containsKey("born_untouched"))
        assertTrue("a moved wheel did not open the gate", CtaDependencies.met(button, listOf(wheel, button), inputs))
    }

    @Test fun aRestoredAnswerCountsAsTouched() {
        val inputs = mutableMapOf<String, Any>("born" to "1995-06-15")
        show(inputs)
        assertEquals("1995-06-15", inputs["born"])
        assertFalse(inputs.containsKey("born_untouched"))
        assertTrue(CtaDependencies.met(button, listOf(wheel, button), inputs))
    }

    @Test fun aRestoredUntouchedDefaultKeepsItsMark() {
        val inputs = mutableMapOf<String, Any>("born" to "2000-01-01", "born_untouched" to true)
        show(inputs)
        assertEquals(true, inputs["born_untouched"])
        assertFalse(CtaDependencies.met(button, listOf(wheel, button), inputs))
    }
}
