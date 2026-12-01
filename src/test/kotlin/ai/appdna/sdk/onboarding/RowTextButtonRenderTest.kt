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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
 * #2655 — a centred, non-filling row of [text, auto-width 24pt text button], drawn by the REAL renderer. The text laid
 * itself out full width first and left the button 0 wide (not drawn, no accessibility node), and Material's vertical
 * content padding clipped a 24pt label. The button must be drawn, tall enough for its label, and tappable.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RowTextButtonRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun anAutoTextButtonBesideTextInANonFillingRowIsDrawnAndTappable() {
        val actions = mutableListOf<String>()
        val list = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "row", "type" to "row", "row_direction" to "horizontal", "spacing" to 6,
                        "row_distribution" to "center", "align_items" to "center", "row_child_fill" to false,
                        "children" to listOf(
                            mapOf("id" to "t", "type" to "text", "text" to "Prefer to sign in later?", "style" to mapOf("font_size" to 14, "alignment" to "right")),
                            mapOf(
                                "id" to "skip", "type" to "button", "text" to "Skip", "action" to "next", "variant" to "text",
                                "button_height" to 24, "element_width" to "auto", "style" to mapOf("font_size" to 14, "font_weight" to 700),
                            ),
                        ),
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                    ContentBlockRendererView(blocks = list, onAction = { actions.add(it) }, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
        val skip = compose.onNodeWithText("Skip", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the Skip label has width (w=${skip.right - skip.left})", (skip.right - skip.left).value > 10f)
        assertTrue("the Skip label has height (h=${skip.bottom - skip.top})", (skip.bottom - skip.top).value >= 14f)
        compose.onNodeWithText("Skip", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("tapping Skip runs its action", listOf("next"), actions)
        val prompt = compose.onNodeWithText("Prefer to sign in later?", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the prompt sits before the button", prompt.right <= skip.left + 1f)
    }
}
