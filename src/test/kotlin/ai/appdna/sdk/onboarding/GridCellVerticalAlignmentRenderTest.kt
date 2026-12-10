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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `field_config.grid_cell_vertical_alignment` places a grid Select tile's content up and down a tile taller than
 * it, through the REAL `ContentBlockRendererView`: the label's centre is read as a fraction of its tile's height. Unset
 * is centre (iOS's look); before this change Android pinned it to the top, so the unset case is the red control, and
 * `top` vs unset in the same test proves the read can tell the two apart. Mirrors iOS
 * `GridCellVerticalAlignmentRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class GridCellVerticalAlignmentRenderTest {
    @get:Rule val compose = createComposeRule()

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false

    private fun grid(fc: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "g", "type" to "input_select", "field_id" to "g",
                        "field_options" to listOf(mapOf("id" to "a", "label" to "Tile A"), mapOf("id" to "b", "label" to "Tile B")),
                        "field_config" to mapOf("display_style" to "grid", "grid_columns" to 2, "option_height" to 160) + fc,
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")

    /** The label's vertical centre as a fraction of its tile (0 = top edge, 1 = bottom edge). */
    private fun labelCentre(fc: Map<String, Any>): Float {
        current.value = grid(fc)
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val tile = compose.onAllNodesWithTag("select-grid-cell", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        val label = compose.onNodeWithText("Tile A", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the tile takes option_height (${tile.bottom - tile.top})", (tile.bottom - tile.top).value > 150f)
        return (((label.top + label.bottom) / 2f) - tile.top) / (tile.bottom - tile.top)
    }

    @Test fun gridTileContentFollowsItsVerticalAlignment() {
        val centre = labelCentre(emptyMap())
        val top = labelCentre(mapOf("grid_cell_vertical_alignment" to "top"))
        val bottom = labelCentre(mapOf("grid_cell_vertical_alignment" to "bottom"))
        assertEquals("unset centres the label in its tile", 0.5f, centre, 0.08f)
        assertTrue("top puts it near the tile's top ($top)", top < 0.3f)
        assertTrue("bottom puts it near the tile's bottom ($bottom)", bottom > 0.7f)
        assertEquals("center", GridCellVerticalAlignment.resolve(null))
    }

    /** CONTROL, standalone: unset, and an unknown value, centre the label in its tile, so the pixel read is sound. */
    @Test fun controlUnsetAndUnknownAlignmentCentreTheLabel() {
        assertEquals("unset centres the label in its tile", 0.5f, labelCentre(emptyMap()), 0.08f)
        assertEquals("an unknown value centres it", 0.5f, labelCentre(mapOf("grid_cell_vertical_alignment" to "sideways")), 0.08f)
    }
}
