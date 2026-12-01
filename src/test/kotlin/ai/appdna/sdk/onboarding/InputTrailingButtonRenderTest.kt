package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 — a button inside an input_text field, RENDERED and OPERATED through the real [ContentBlockRendererView]:
 * the capsule sits inside the field at its trailing edge; tapping it while the field is empty does nothing; after
 * typing, a "next" button advances (the step's action sink receives "next") and the typed value is stored, while a
 * "submit" button stores the value and does NOT advance. Control: no `trailing_button` = no button. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class InputTrailingButtonRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val actions = mutableListOf<String>()
    private val inputs = mutableMapOf<String, Any>()

    private fun render(fc: Map<String, Any>) {
        val block = mapOf<String, Any>("id" to "tx", "type" to "input_text", "field_id" to "code", "field_placeholder" to "Code", "field_config" to fc)
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = { actions.add(it) }, toggleValues = mutableMapOf(), inputValues = inputs)
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun aNextButtonInsideTheFieldAdvancesOnlyOnceSomethingIsTyped() {
        render(mapOf("trailing_button" to mapOf("text" to "Submit", "action" to "next", "bg_color" to "#222222")))
        compose.onRoot().captureRoboImage("build/tmp/input-trailing/empty.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val field = compose.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        val button = compose.onNodeWithTag("input.trailing_button", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the button is inside the field: $button in $field", button.left > field.left && button.right <= field.right && button.top >= field.top && button.bottom <= field.bottom)
        assertTrue("trailing half", button.left > (field.left + field.right) / 2)
        compose.onNodeWithTag("input.trailing_button", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("disabled while empty", emptyList<String>(), actions)
        compose.onNode(hasSetTextAction()).performTextInput("SAMPLE1")
        compose.waitForIdle()
        compose.onNodeWithTag("input.trailing_button", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(listOf("next"), actions)
        assertEquals("SAMPLE1", inputs["code"])
    }

    @Test fun aSubmitButtonStoresTheValueAndStays() {
        render(mapOf("trailing_button" to mapOf("text" to "Apply", "action" to "submit")))
        compose.onNode(hasSetTextAction()).performTextInput("SAMPLE2")
        compose.waitForIdle()
        compose.onNodeWithTag("input.trailing_button", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(emptyList<String>(), actions)
        assertEquals("SAMPLE2", inputs["code"])
    }

    @Test fun controlWithoutATrailingButtonThereIsNone() {
        render(emptyMap())
        compose.onAllNodesWithTag("input.trailing_button", useUnmergedTree = true).assertCountEquals(0)
    }
}
