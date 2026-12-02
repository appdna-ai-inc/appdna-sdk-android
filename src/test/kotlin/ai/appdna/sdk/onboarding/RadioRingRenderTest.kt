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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2738 — `field_config.radio_size` / `radio_stroke_width` draw a select option's round radio as an authored ring, by
 * the REAL renderer. RED before: every stacked option drew Material's RadioButton (tag `select_indicator_ring`) whatever
 * was authored, so no `select_indicator_authored_ring` existed. THE CONTROL: unset, and `radio_border_color` alone,
 * still draw the Material radio.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RadioRingRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fc: Map<String, Any>) {
        val list = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "sel", "type" to "input_select", "field_id" to "goal",
                        "field_config" to mapOf("display_style" to "stacked", "selection_indicator" to "radio", "radio_position" to "left") + fc,
                        "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a"), mapOf("id" to "b", "label" to "Beta", "value" to "b")),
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

    private fun count(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun anAuthoredRingIsDrawnAtItsSizeAndFillsWhenPicked() {
        show(mapOf("radio_size" to 24, "radio_stroke_width" to 1.5, "radio_border_color" to "#111111"))
        assertEquals(2, count("select_indicator_authored_ring"))
        assertEquals(0, count("select_indicator_ring"))
        val ring = compose.onAllNodesWithTag("select_indicator_authored_ring", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        assertEquals(24f, (ring.right - ring.left).value, 0.6f)
        compose.onNodeWithText("Beta", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(1, count("select_indicator_authored_ring_selected"))
        assertEquals(1, count("select_indicator_authored_ring"))
    }

    @Test fun theControlUnsetAndAColourAloneKeepTheMaterialRadio() {
        show(mapOf("radio_border_color" to "#111111"))
        assertEquals(0, count("select_indicator_authored_ring"))
        assertEquals(2, count("select_indicator_ring"))
    }
}
