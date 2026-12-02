package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2789 — an `input_select` with `display_style: "wheel"` drawn by the REAL `ContentBlockRendererView` and OPERATED:
 * it opens on its placeholder row with nothing stored, a tap on a row records that option, and a swipe spins it to a
 * later row and records that. THE CONTROL, in the same test: the same block as a dropdown draws no wheel (all the old
 * renderer could draw for "wheel" was the dropdown). Mirrors iOS `SelectTextWheelRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SelectTextWheelRenderTest {
    @get:Rule val compose = createComposeRule()

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private val values = mutableMapOf<String, Any>()

    private fun show(fc: Map<String, Any>) {
        current.value = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "w", "type" to "input_select", "field_id" to "w", "field_placeholder" to "Select",
                        "field_options" to listOf(
                            mapOf("id" to "none", "label" to "None"), mapOf("id" to "pill", "label" to "A daily pill"),
                            mapOf("id" to "ring", "label" to "A ring"), mapOf("id" to "other", "label" to "Something else"),
                        ),
                        "field_config" to fc,
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = values)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun state(): String? = compose.onNodeWithTag("select_wheel").fetchSemanticsNode().config
        .getOrElseNullable(SemanticsProperties.StateDescription) { null }

    @Test fun aWheelOpensOnItsPlaceholderAndRecordsWhatIsPickedOrSpunTo() {
        show(mapOf("display_style" to "dropdown"))
        assertEquals("CONTROL: a dropdown draws no wheel", 0, compose.onAllNodesWithTag("select_wheel").fetchSemanticsNodes().size)

        show(mapOf("display_style" to "wheel"))
        assertEquals("the wheel opens on its placeholder row", "Select", state())
        assertTrue("nothing is stored yet (${values["w"]})", (values["w"] as? String).isNullOrEmpty())
        val band = compose.onNodeWithTag("select_wheel").getUnclippedBoundsInRoot()
        assertEquals("five 32dp rows", 160f, (band.bottom - band.top).value, 1f)

        compose.onNodeWithTag("select_wheel_row_2").performClick()
        compose.waitForIdle()
        assertEquals("a tap on a row records that option", "pill", values["w"])
        assertEquals("A daily pill", state())

        compose.onNodeWithTag("select_wheel").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertTrue("a swipe up spins the wheel on to a later option (${values["w"]})", values["w"] == "ring" || values["w"] == "other")
    }
}
