package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #3112 (calai-10): a headline slider (`slider_style: headline`) is iOS's 31pt tall, so the block under it sits as close
 * to its stop icons as on iOS and in the console. Material's 48dp touch minimum put the stop icons ~60dp above the
 * track and the labels under it ~40dp below. Measured as the distance from the stop row's foot to the next block's top:
 * 4 + 6 + 31 + the 12dp block gap = 53 (it was 4 + 6 + 48 + 12 = 70). CONTROL: a 44dp `slider_thumb_size` grows the
 * slider to 44, and the same distance follows it (~66), so the measurement reads the slider's height.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class HeadlineSliderHeightTest {
    @get:Rule val compose = createComposeRule()

    private fun show(fc: Map<String, Any>) {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "sl", "type" to "input_slider", "field_id" to "sl",
                    "field_config" to mapOf("min_value" to 0, "max_value" to 10, "step" to 1, "default_value" to 5) + fc),
                mapOf("id" to "t", "type" to "text", "text" to "Below"),
            ))),
        )!!
        compose.setContent { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        compose.waitForIdle()
    }

    @Test fun headlineSliderSitsAsCloseAsIos() {
        show(mapOf("slider_style" to "headline", "stop_icons" to listOf("star", "heart")))
        val stop = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val below = compose.onNodeWithText("Below").getUnclippedBoundsInRoot()
        val d = (below.top - stop.bottom).value
        assertTrue("stop row foot to the next block: ~53dp with a 31dp slider, 70 with Material's 48 (was $d)", d in 45f..60f)
    }

    @Test fun control_aBigThumbGrowsTheSlider() {
        show(mapOf("slider_style" to "headline", "stop_icons" to listOf("star", "heart"), "slider_thumb_size" to 44))
        val stop = compose.onNodeWithTag("slider.stop_active", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val below = compose.onNodeWithText("Below").getUnclippedBoundsInRoot()
        val d = (below.top - stop.bottom).value
        assertTrue("a 44dp thumb makes the slider 44 tall: ~66dp (was $d)", d in 60f..72f)
    }
}
