package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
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
 * #2744 — `field_config.row_padding` sets a styled row's inner inset, by the REAL renderer: 0 lays a bordered card's
 * children flush with its edge. RED before: a bordered row always inset its children 12dp, so the band's text sat at the
 * same x either way. THE CONTROL: the same card unset is measured in the same test, 12dp further in.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RowPaddingRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun card(fc: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "card", "type" to "row", "row_direction" to "vertical", "spacing" to 0,
                        "field_config" to mapOf("bg_color" to "#FFFFFF", "border_width" to 1, "border_color" to "#E5E7EB", "corner_radius" to 12) + fc,
                        "children" to listOf(
                            mapOf(
                                "id" to "band", "type" to "row",
                                "block_style" to mapOf("background_color" to "#F5F5F4", "padding_top" to 10, "padding_bottom" to 10, "padding_left" to 14, "padding_right" to 14),
                                "children" to listOf(mapOf("id" to "t", "type" to "text", "text" to "Band", "style" to mapOf("alignment" to "left"))),
                            ),
                        ),
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")

    @Test fun rowPaddingZeroLaysTheChildrenFlushAndTheControlKeepsTwelve() {
        var blocks by mutableStateOf(card(mapOf("row_padding" to 0)))
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
        val flush = compose.onNodeWithText("Band", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
        blocks = card(emptyMap())
        compose.waitForIdle()
        val inset = compose.onNodeWithText("Band", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
        assertEquals("unset insets the children 12dp more than row_padding 0 (flush $flush, inset $inset)", 12f, inset - flush, 0.6f)
    }
}
