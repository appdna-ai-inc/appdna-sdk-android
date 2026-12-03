package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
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
 * A row keeps its authored `spacing` whatever its `row_distribution`, by the REAL renderer, as iOS and the console do.
 * Two badges are the children; the row is 352 wide. Android dropped the spacing for every
 * distribution but `start`. Controls: `start`, an unset spacing, and a `space_between` row that does not fill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h800dp-mdpi")
class RowSpacingDistributionRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun child(id: String, w: String?) = mutableMapOf<String, Any>("id" to id, "type" to "badge", "badge_text" to id).also { m -> w?.let { m["element_width"] = it } }

    private fun draw(row: Map<String, Any>, width: String? = null): Pair<DpRect, DpRect> {
        val list = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
            mapOf("id" to "r", "type" to "row", "stack_children" to listOf(child("a", width), child("b", width))) + row,
        )))?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().padding(24.dp)) { ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf()) }
            }
        }
        compose.waitForIdle()
        fun at(id: String) = compose.onNodeWithTag("appdna_block_$id", useUnmergedTree = true).getUnclippedBoundsInRoot()
        return at("a") to at("b")
    }

    private fun hGap(p: Pair<DpRect, DpRect>) = (p.second.left - p.first.right).value
    private fun vGap(p: Pair<DpRect, DpRect>) = (p.second.top - p.first.bottom).value
    private val free = mapOf("row_child_fill" to false)

    @Test fun aCentredRowKeepsItsSpacing() {
        val p = draw(free + mapOf("row_distribution" to "center", "spacing" to 30))
        assertEquals(30f, hGap(p), 1f)
        assertEquals("the pair is centred", 200f, (p.first.left.value + p.second.right.value) / 2, 1f)
    }

    @Test fun anEndRowKeepsItsSpacing() {
        val p = draw(free + mapOf("row_distribution" to "end", "spacing" to 30))
        assertEquals(30f, hGap(p), 1f)
        assertEquals("the pair ends at the trailing edge", 376f, p.second.right.value, 1f)
    }

    @Test fun aRatioRowKeepsItsSpacingWhateverItsDistribution() {
        val p = draw(mapOf("row_distribution" to "space_between", "spacing" to 30, "column_ratios" to "1:1"))
        // columns are (352 - 30) / 2 = 161 wide: the second starts at 24 + 161 + 30
        assertEquals(215f, p.second.left.value, 1f)
    }

    @Test fun aFillingRowsColumnsKeepTheSpacing() {
        val p = draw(mapOf("row_distribution" to "space_between", "spacing" to 30, "row_child_fill" to true), width = "fill")
        assertEquals(215f, p.second.left.value, 1f)
    }

    @Test fun percentChildrenOfACentredRowStayInsideIt() {
        val p = draw(free + mapOf("row_distribution" to "center", "spacing" to 20), width = "50%")
        assertEquals("the second column starts 20 after the first", 24f + (352f - 20f) / 2 + 20f, p.second.left.value, 1f)
    }

    @Test fun aCentredVerticalRowKeepsItsSpacing() {
        assertEquals(30f, vGap(draw(mapOf("row_direction" to "vertical", "row_distribution" to "center", "spacing" to 30))), 1f)
    }

    @Test fun anEndVerticalRowKeepsItsSpacing() {
        assertEquals(30f, vGap(draw(free + mapOf("row_direction" to "vertical", "row_distribution" to "end", "spacing" to 30))), 1f)
    }

    @Test fun aFillingVerticalSpaceBetweenRowKeepsItsSpacing() {
        assertEquals(30f, vGap(draw(mapOf("row_direction" to "vertical", "row_distribution" to "space_between", "spacing" to 30, "row_child_fill" to true))), 1f)
    }

    @Test fun control_startKeepsItsSpacing() {
        val p = draw(free + mapOf("row_distribution" to "start", "spacing" to 30))
        assertEquals(30f, hGap(p), 1f); assertEquals(24f, p.first.left.value, 1f)
    }

    @Test fun control_aNonFillingSpaceBetweenRowStillDistributes() {
        val p = draw(free + mapOf("row_distribution" to "space_between", "spacing" to 30))
        assertEquals(24f, p.first.left.value, 1f); assertEquals(376f, p.second.right.value, 1f)
    }

    @Test fun control_anUnsetSpacingInACentredRowIsUnchanged() {
        assertEquals(0f, hGap(draw(free + mapOf("row_distribution" to "center"))), 1f)
    }

    @Test fun control_anUnsetSpacingInACentredVerticalRowIsUnchanged() {
        assertEquals(0f, vGap(draw(mapOf("row_direction" to "vertical", "row_distribution" to "center"))), 1f)
    }

    @Test fun control_anUnsetSpacingInARatioRowIsUnchanged() {
        assertEquals(200f, draw(mapOf("row_distribution" to "space_between", "column_ratios" to "1:1")).second.left.value, 1f)
    }

    @Test fun control_aNonFillingVerticalSpaceBetweenRowIsUnchanged() {
        assertTrue(vGap(draw(free + mapOf("row_direction" to "vertical", "row_distribution" to "space_between", "spacing" to 30))) < 1f)
    }
}
