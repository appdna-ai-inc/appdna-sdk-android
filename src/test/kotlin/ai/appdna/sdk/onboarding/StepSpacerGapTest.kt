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
 * A step's spacer, or a step-level divider, takes no block gap ABOVE itself: its own `spacer_height` or
 * `divider_margin_y` is the space, as the console draws it (owner decision). Before, the step column put 12 dp between
 * every pair of blocks, so each authored spacer drew 12 dp taller than authored (a consent list's rows ~14 dp further
 * apart than in the console and the source).
 *
 * Measured through the real `ContentBlockRendererView`: the gap from the first label's bottom to the second label's top.
 * THE CONTROL: two labels with nothing between them are still 12 dp apart, so the block gap itself is unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class StepSpacerGapTest {
    @get:Rule val rule = createComposeRule()

    private val a = mapOf("id" to "a", "type" to "text", "text" to "Upper label", "style" to mapOf("font_size" to 16))
    private val b = mapOf("id" to "b", "type" to "text", "text" to "Lower label", "style" to mapOf("font_size" to 16))

    private fun gap(vararg between: Map<String, Any>): Float {
        val parsed = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom",
            "content_blocks" to listOf(a) + between.toList() + listOf(b)))?.config?.content_blocks ?: error("did not parse")
        rule.setContent { ContentBlockRendererView(blocks = parsed, onAction = {}, toggleValues = mutableMapOf()) }
        val top = rule.onNodeWithText("Upper label", useUnmergedTree = true).getBoundsInRoot()
        val bottom = rule.onNodeWithText("Lower label", useUnmergedTree = true).getBoundsInRoot()
        return (bottom.top - top.bottom).value
    }

    @Test fun aSpacerTakesNoGapAboveItself() {
        val g = gap(mapOf("id" to "sp", "type" to "spacer", "spacer_height" to 20))
        println("[g10a2] label | spacer 20 | label: $g dp")
        assertEquals("spacer 20 + the 12 below it, nothing above it", 32f, g, 1f)
    }

    @Test fun aStepLevelDividerTakesNoGapAboveItself() {
        val g = gap(mapOf("id" to "dv", "type" to "divider", "divider_margin_y" to 10, "divider_thickness" to 1))
        println("[g10a2] label | divider 10/1/10 | label: $g dp")
        assertEquals("10 + 1 + 10 + the 12 below it, nothing above it", 33f, g, 1f)
    }

    @Test fun controlTwoBlocksAreStillTwelveApart() {
        val g = gap()
        println("[g10a2] label | label: $g dp")
        assertEquals(12f, g, 1f)
    }
}
