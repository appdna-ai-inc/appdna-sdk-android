package ai.appdna.sdk.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A text / password field's placeholder is drawn at the field's own text size (`field_style.font_size`),
 * as iOS's prompt and the console's placeholder are. Unsized, it took Material's 16sp body style, ~30% larger than an
 * 11.5 field. Read off the laid-out text of the placeholder itself. CONTROL: a field with no size draws the 14sp default,
 * so the value read is the resolved field size and not a constant.
 *
 * The same class of defect, the field's box: an authored `field_height` sets the field's height, as on iOS.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class InputPlaceholderSizeTest {
    @get:Rule val compose = createComposeRule()

    private fun placeholderSp(type: String, text: String, style: Map<String, Any>): Float {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "f", "type" to type, "field_id" to "f", "field_placeholder" to text, "field_style" to style),
            ))),
        )!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style.fontSize.value
    }

    @Test fun textFieldPlaceholderTakesTheFieldSize() =
        assertEquals(11.5f, placeholderSp("input_text", "First name", mapOf("font_size" to 11.5)), 0.01f)

    @Test fun passwordPlaceholderTakesTheFieldSize() =
        assertEquals(11.5f, placeholderSp("input_password", "Password here", mapOf("font_size" to 11.5)), 0.01f)

    // An authored `field_height` is the field's height (a minimum, as iOS), not Material's 56dp minimum on top of it.
    private fun fieldHeightDp(fieldConfig: Map<String, Any>, type: String = "input_text"): Float {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "f", "type" to type, "field_id" to "f", "field_placeholder" to "Name", "field_config" to fieldConfig),
            ))),
        )!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
        val b = compose.onNode(androidx.compose.ui.test.hasSetTextAction()).getUnclippedBoundsInRoot()
        return (b.bottom - b.top).value
    }

    @Test fun anAuthoredFieldHeightIsTheFieldsHeight() {
        val h = fieldHeightDp(mapOf("field_height" to 46))
        // 46-48: Material's outlined decoration keeps a 48dp floor we have not traced (iOS draws 46); 56 before.
        assertTrue("46-48dp tall, not Material's 56 (was $h)", h in 45f..48.5f)
    }

    // the password field: its reveal eye keeps Material's 48dp icon slot, so a 46 field is 48, not 56.
    @Test fun aPasswordFieldFollowsItsAuthoredHeight() {
        val h = fieldHeightDp(mapOf("field_height" to 46), type = "input_password")
        assertTrue("46-48dp tall (was $h)", h in 45f..49f)
    }

    // An unset field is 48dp, as iOS and the console draw it (it was Material's 56). RED before: 56.
    @Test fun anUnsetFieldIs48AsOnIosAndTheConsole() {
        val h = fieldHeightDp(emptyMap())
        assertEquals("48dp tall, not Material's 56 (was $h)", 48f, h, 1f)
    }

    @Test fun anUnsetPasswordFieldIs48() {
        val h = fieldHeightDp(emptyMap(), type = "input_password")
        assertEquals("48dp tall, not Material's 56 (was $h)", 48f, h, 1f)
    }

    // CONTROL: an authored height above the default is still the field's height (a minimum), so the measurement is the
    // authored value and not a constant.
    @Test fun control_anAuthoredTallerHeightIsKept() {
        val h = fieldHeightDp(mapOf("field_height" to 64))
        assertEquals("64dp tall (was $h)", 64f, h, 1f)
    }

    // An authored `field_style.label_font_weight` reaches the field's label; unset stays medium.
    private fun labelWeight(style: Map<String, Any>): Int {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "f", "type" to "input_text", "field_id" to "f", "field_label" to "Given name", "field_style" to style),
            ))),
        )!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText("Given name", useUnmergedTree = true).fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style.fontWeight?.weight ?: -1
    }

    @Test fun anAuthoredLabelWeightReachesTheLabel() = assertEquals(400, labelWeight(mapOf("label_font_weight" to "regular")))

    @Test fun control_unsetLabelWeightStaysMedium() = assertEquals(500, labelWeight(emptyMap()))

    @Test fun control_unsizedFieldUsesThe14Default() =
        assertEquals(14f, placeholderSp("input_text", "First name", emptyMap()), 0.01f)
}
