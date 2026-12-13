package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A left-aligned sign-in block draws every label on one line: its glyphs sit centred in one column as wide as the widest
 * (here the Google mark on its 24dp disc). RED before: each label started after its own glyph. THE CONTROL: centred buttons
 * draw no column. The Apple mark follows its provider's `icon_size`. Apple is drawn only when the host opts in, so it is not
 * part of the first case. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class SocialIconColumnRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun show(align: String) {
        val step = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
            mapOf("id" to "sl", "type" to "social_login", "button_text_align" to align, "field_config" to mapOf("button_text_align" to align),
                "providers" to listOf("google", "facebook", "email").map { mapOf("type" to it, "enabled" to true, "label" to "With $it") }),
        ))))!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
    }

    private fun labels(): List<Float> = listOf("google", "facebook", "email")
        .map { compose.onNodeWithText("With $it", useUnmergedTree = true).getUnclippedBoundsInRoot().left.value }

    @Test fun leftAlignedLabelsStartOnOneLine() {
        show("leading")
        compose.onAllNodesWithTag("social_login_icon_slot", useUnmergedTree = true).assertCountEquals(3)
        val x = labels()
        println("[social-column] labels start at $x")
        assertEquals(x[0], x[1], 0.5f)
        assertEquals(x[0], x[2], 0.5f)
        val slot = compose.onAllNodesWithTag("social_login_icon_slot", useUnmergedTree = true)[0].getUnclippedBoundsInRoot()
        assertEquals("the column is the Google disc's 24dp", 24f, (slot.right - slot.left).value, 0.5f)
        assertEquals("10dp to the label, the Facebook mark's clear space", 10f, x[0] - slot.right.value, 0.5f)
        val mark = compose.onNodeWithTag("social_login_facebook_mark_secondary", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val fb = compose.onAllNodesWithTag("social_login_icon_slot", useUnmergedTree = true)[1].getUnclippedBoundsInRoot()
        assertEquals("the mark is centred in the column", ((fb.left + fb.right) / 2).value, ((mark.left + mark.right) / 2).value, 0.6f)
    }

    @Test fun controlCentredLabelsHaveNoColumn() {
        show("center")
        compose.onAllNodesWithTag("social_login_icon_slot", useUnmergedTree = true).assertCountEquals(0)
        val x = labels()
        println("[social-column] centred labels start at $x")
        assertTrue("centred labels of different lengths start apart", x.distinct().size > 1)
    }
}
