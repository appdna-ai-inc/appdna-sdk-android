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
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2797 — a stacked select's unselected disc (`radio_unselected_fill_color`) takes the authored `radio_size`, by the REAL
 * renderer. RED before: the disc branch ran before the ring look and was a fixed 22dp, so the 32 case measured 22.
 * THE CONTROL: without radio_size it stays 22.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RadioDiscSizeRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun discWidth(fc: Map<String, Any>): Float {
        val list = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "sel", "type" to "input_select", "field_id" to "goal",
                        "field_config" to mapOf("display_style" to "stacked", "selection_indicator" to "radio",
                            "radio_unselected_fill_color" to "#333333") + fc,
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
        val b = compose.onAllNodesWithTag("select_indicator_disc", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        return (b.right - b.left).value
    }

    @Test fun anAuthoredRadioSizeSizesTheDisc() { assertEquals(32f, discWidth(mapOf("radio_size" to 32)), 0.6f) }

    @Test fun theControlUnsetKeeps22() { assertEquals(22f, discWidth(emptyMap()), 0.6f) }
}
