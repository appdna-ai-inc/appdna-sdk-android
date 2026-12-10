package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A divider that is a child of a stacked row keeps no margin ABOVE it, as the console draws a row's children (`spacing`
 * apart and nothing more); the margin below it stays. Before, a grouped list of "divider, row, divider, row" put the
 * default 16 dp above AND below every divider, so its rows sat ~16 dp further apart on the phone.
 *
 * Measured through the real `ContentBlockRendererView`: the gap from the first label's bottom to the second label's top
 * in a spacing-0 stacked row. THE CONTROL: the same two labels with the divider at step level (not in a row), where the
 * margin above stays, so the gap is 16 dp wider; the harness tells the two apart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class RowDividerMarginTest {
    @get:Rule val rule = createComposeRule()

    private val first = mapOf("id" to "a", "type" to "text", "text" to "First label", "style" to mapOf("font_size" to 16))
    private val divider = mapOf("id" to "dv", "type" to "divider", "divider_thickness" to 1)
    private val second = mapOf("id" to "b", "type" to "text", "text" to "Second label", "style" to mapOf("font_size" to 16))

    private fun gap(inRow: Boolean): Float {
        val blocks: List<Map<String, Any>> = if (inRow) listOf(mapOf("id" to "r", "type" to "row", "row_direction" to "vertical", "spacing" to 0,
            "children" to listOf(first, divider, second))) else listOf(first, divider, second)
        val parsed = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to blocks))?.config?.content_blocks
            ?: error("blocks did not parse")
        rule.setContent { ContentBlockRendererView(blocks = parsed, onAction = {}, toggleValues = mutableMapOf()) }
        val a = rule.onNodeWithText("First label", useUnmergedTree = true).getBoundsInRoot()
        val b = rule.onNodeWithText("Second label", useUnmergedTree = true).getBoundsInRoot()
        return (b.top - a.bottom).value
    }

    @Test fun aDividerInAStackedRowHasOnlyItsMarginBelow() {
        val g = gap(inRow = true)
        println("[g10a2] in-row label gap $g dp")
        assertEquals("a divider in a row: 1 dp line + 16 dp below, no 16 dp above (gap $g)", 17f, g, 1.5f)
    }

    @Test fun controlAStepLevelDividerKeepsBothMargins() {
        val g = gap(inRow = false)
        println("[g10a2] step-level label gap $g dp (includes the step's block gaps)")
        assertEquals("control: the step-level divider still has its 16 dp above", true, g >= 33f)
    }
}
