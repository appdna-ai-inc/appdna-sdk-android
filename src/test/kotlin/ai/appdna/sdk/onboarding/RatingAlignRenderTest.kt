package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2785 — a rating's stars sit where its `horizontal_align` says, by the REAL renderer, under both placement rules.
 * The content area starts 24dp in and is 342dp wide (390 - 2 × 24); five 20dp stars 4dp apart are 116dp wide.
 * The block carries a label wider than its stars. RED before: the rating column centred its stars whatever was
 * authored — across the full width under rules 1, under the wider label under rules 2 — so the left case put the first
 * star well right of 24dp. THE CONTROL (same file): unset keeps them centred.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RatingAlignRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun firstStarLeft(rules: Int, extra: Map<String, Any>): Float {
        val list = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf("id" to "rt", "type" to "rating", "max_stars" to 5, "default_rating" to 5, "star_size" to 20,
                        "rating_label" to "How would you rate this app today") + extra,
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                CompositionLocalProvider(LocalPlacementRules provides rules) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf())
                    }
                }
            }
        }
        compose.waitForIdle()
        return compose.onNodeWithContentDescription("Star 1", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value
    }

    @Test fun leftPutsTheStarsAtTheLeadingEdgeUnderRules1() {
        assertEquals(24f, firstStarLeft(PlacementRules.LEGACY, mapOf("horizontal_align" to "left")), 1f)
    }

    @Test fun leftPutsTheStarsAtTheLeadingEdgeUnderRules2() {
        assertEquals(24f, firstStarLeft(2, mapOf("horizontal_align" to "left")), 1f)
    }

    @Test fun rightPutsThemAtTheTrailingEdge() {
        assertEquals(390f - 24f - 116f, firstStarLeft(PlacementRules.LEGACY, mapOf("horizontal_align" to "right")), 1f)
    }

    @Test fun theControlUnsetKeepsThemCentred() {
        assertEquals(24f + (342f - 116f) / 2f, firstStarLeft(PlacementRules.LEGACY, emptyMap()), 1f)
    }
}
