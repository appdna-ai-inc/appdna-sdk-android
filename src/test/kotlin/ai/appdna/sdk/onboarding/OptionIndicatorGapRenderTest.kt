package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2772 — `field_config.option_indicator_gap` sets the space between a stacked select option's indicator and its label,
 * by the REAL renderer. RED before: the row put a fixed 8dp Spacer after the indicator (no `select_indicator_gap`
 * node), so the label sat 8dp after the ring whatever was authored. THE CONTROL: unset keeps 8dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class OptionIndicatorGapRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fc: Map<String, Any>) {
        val list = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "sel", "type" to "input_select", "field_id" to "goal",
                        "field_config" to mapOf("display_style" to "stacked", "selection_indicator" to "radio", "radio_position" to "left",
                            "radio_size" to 22, "radio_border_color" to "#111111") + fc,
                        "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a")),
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    /** Label left edge minus ring right edge, in dp. */
    private fun labelGap(): Float {
        val ring = compose.onAllNodesWithTag("select_indicator_authored_ring", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        val label = compose.onNodeWithText("Alpha", useUnmergedTree = true).getUnclippedBoundsInRoot()
        return (label.left - ring.right).value
    }

    @Test fun anAuthoredGapSpacesTheLabelFromTheRing() {
        show(mapOf("option_indicator_gap" to 20))
        assertEquals(20f, labelGap(), 0.6f)
    }

    @Test fun theControlUnsetKeepsEight() {
        show(emptyMap())
        assertEquals(8f, labelGap(), 0.6f)
    }
}
