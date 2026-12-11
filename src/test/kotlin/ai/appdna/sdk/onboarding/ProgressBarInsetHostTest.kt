package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2963 — the flow's continuous progress bar, drawn by the REAL flow host on a step with a header band, is inset 16
 * from each side of a 393-wide screen (iOS `.padding(.horizontal)`, the console's `px-4`). It ran edge to edge.
 * The shared fixture `progress_bar_inset` pins the rule; this pins that the host draws it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ProgressBarInsetHostTest {
    @get:Rule val compose = createComposeRule()

    private fun flow(style: String?): OnboardingFlowConfig {
        val settings = mutableMapOf<String, Any>("show_progress" to true, "allow_back" to false, "dismiss_allowed" to false, "progress_height" to 4)
        if (style != null) settings["progress_style"] = style
        val step = mapOf("id" to "s1", "type" to "content", "header_band" to mapOf("color" to "#EDEDED", "bottom_padding" to 68),
            "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "A question")))
        return OnboardingConfigParser.parseFlowForTest("f", mapOf("id" to "f", "name" to "f", "version" to 1, "settings" to settings,
            "steps" to listOf(step, step + ("id" to "s2"))))
    }

    private fun track(style: String?): Pair<Float, Float> {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(flow = flow(style), viewModel = null, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
            }
        }
        compose.waitForIdle()
        val b = compose.onNodeWithTag("onboarding.progress_track", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[g10a2] progress track ${style ?: "unset"}: ${b.left.value}..${b.right.value}")
        return b.left.value to b.right.value
    }

    @Test fun anAuthoredContinuousBarIsInsetSixteenEachSide() {
        val (l, r) = track("continuous_bar")
        assertEquals("left inset", 16f, l, 0.5f)
        assertEquals("right inset", 393f - 16f, r, 0.5f)
    }

    @Test fun anUnsetStyleDrawsTheContinuousBarInsetToo() {
        val (l, r) = track(null)
        assertEquals("left inset", 16f, l, 0.5f)
        assertEquals("right inset", 393f - 16f, r, 0.5f)
    }
}
