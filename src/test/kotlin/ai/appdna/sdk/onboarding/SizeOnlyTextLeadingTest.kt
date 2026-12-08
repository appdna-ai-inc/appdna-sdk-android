package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #3112 (clue-09): a two-line grid tile title (15 x 0.85 = 12.75sp) is spaced at the font's own line height, as iOS
 * draws it (~1.2x), not Material's fixed 24sp body line height (~1.9x here), which made every wrapped small label loose.
 * CONTROL: the one-line title in the same grid is about half the two-line one, so the height read follows the lines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class SizeOnlyTextLeadingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTwoLineGridTitleIsSpacedAtTheFontsLineHeight() {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "g", "type" to "input_select", "field_id" to "g",
                    "field_options" to listOf(mapOf("id" to "a", "label" to "First line\nSecond line"), mapOf("id" to "b", "label" to "Single")),
                    "field_config" to mapOf("display_style" to "grid", "grid_columns" to 2, "title_font_size" to 15, "option_height" to 150)),
            ))),
        )!!
        // inside a MaterialTheme, as a host app draws it: Material's body style (24sp line) is what a size-only Text inherited
        compose.setContent { androidx.compose.material3.MaterialTheme { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) } }
        compose.waitForIdle()
        val two = compose.onNodeWithText("First line\nSecond line", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val one = compose.onNodeWithText("Single", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val h2 = (two.bottom - two.top).value; val h1 = (one.bottom - one.top).value
        assertTrue("two lines at ~1.2 x 12.75sp, not 2 x 24 (was ${h2}dp)", h2 < 36f)
        assertTrue("control: one line is about half of two (one ${h1}dp, two ${h2}dp)", h1 > h2 * 0.35f && h1 < h2 * 0.65f)
    }
}
