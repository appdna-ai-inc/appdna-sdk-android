package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Under placement rules 2 (every current flow), a block authored `horizontal_align: "leading"` sits at the start of its
 * cell, as iOS and the console place it. The block-level alignment read only `left` / `right`, so `leading` fell through
 * to centre: a review card's star row, in the first cell of a 3:2 row, sat ~40 dp in from the card's text.
 *
 * Measured through the real `ContentBlockRendererView` in a 300 dp box with rules 2: star 1's left edge. THE CONTROL: the
 * same rating authored `left` (which was always read) is at the start, so the reader sees the start edge.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class LeadingAlignInRowTest {
    @get:Rule val rule = createComposeRule()

    private fun starLeft(align: String): Float {
        val block = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "r", "type" to "row", "column_ratios" to "3:2", "children" to listOf(
                mapOf("id" to "stars", "type" to "rating", "default_rating" to 5, "max_stars" to 5, "star_size" to 16, "horizontal_align" to align),
                mapOf("id" to "who", "type" to "text", "text" to "someone", "style" to mapOf("font_size" to 12, "alignment" to "right")),
            ),
        ))))?.config?.content_blocks ?: error("did not parse")
        rule.setContent {
            CompositionLocalProvider(LocalPlacementRules provides PlacementRules.CENTRED) {
                Box(Modifier.width(300.dp)) { ContentBlockRendererView(blocks = block, onAction = {}, toggleValues = mutableMapOf()) }
            }
        }
        return rule.onNodeWithContentDescription("Star 1", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
    }

    @Test fun aLeadingRatingSitsAtTheStartOfItsCell() {
        val x = starLeft("leading")
        println("[g10a2] rules 2 leading star 1 left $x dp")
        assertTrue("a leading rating is not at its cell's start (star 1 at $x dp)", x < 6f)
    }

    @Test fun controlALeftRatingSitsAtTheStart() {
        val x = starLeft("left")
        println("[g10a2] rules 2 left star 1 left $x dp")
        assertTrue("control: a left rating is not at the start ($x dp)", x < 6f)
    }
}
