package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A flow that does not author `settings.block_spacing` keeps the rule iOS and the console draw: 12 between two blocks and
 * NO gap above a spacer or a divider, whose own height / margin is the space. Rendered through the real onboarding host
 * with the activity's own spacing locals ([FlowDesignSpacing.locals]).
 * RED before: the activity provided the RESOLVED gap (12 when unset), which StepBlockGap reads as authored, so every
 * spacer and divider gained 12 above it (a 14 spacer between two texts drew 38 apart instead of 26).
 * THE CONTROL: an authored block_spacing 20 is every gap, the spacer's included (20 + 14 + 20).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class UnsetBlockSpacingSpacerGapTest {
    @get:Rule val compose = createComposeRule()

    private fun text(id: String, t: String) = mapOf("id" to id, "type" to "text", "text" to t, "style" to mapOf("font_size" to 16))

    /** dp from the bottom of "Above" to the top of "Below", with [between] in the middle. */
    private fun gap(between: List<Map<String, Any>>, blockSpacing: Int?): Float {
        val settings = mutableMapOf<String, Any>("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false)
        if (blockSpacing != null) settings["block_spacing"] = blockSpacing
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to settings,
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to mapOf(
                "content_blocks" to listOf(text("a", "Above")) + between + listOf(text("b", "Below"))))),
        ))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                CompositionLocalProvider(*FlowDesignSpacing.locals(flow.settings)) {
                    Box(Modifier.fillMaxWidth().height(804.dp)) {
                        OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                            onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        val a = compose.onNodeWithText("Above").getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText("Below").getUnclippedBoundsInRoot()
        return (b.top - a.bottom).value
    }

    private val spacer = mapOf<String, Any>("id" to "sp", "type" to "spacer", "spacer_height" to 14)
    private val divider = mapOf<String, Any>("id" to "d", "type" to "divider", "divider_thickness" to 1, "divider_margin_y" to 12)

    @Test fun unsetSpacerTakesNoGapAboveIt() {
        assertEquals("unset: 0 above the spacer + 14 + 12 above the next block", 26f, gap(listOf(spacer), null), 0.6f)
    }

    @Test fun unsetDividerTakesNoGapAboveIt() {
        // the divider's own box is 12 + 1 + 12; then 12 above the next block
        assertEquals("unset: 0 above the divider + 25 + 12", 37f, gap(listOf(divider), null), 0.6f)
    }

    @Test fun authoredBlockSpacingIsEveryGap_control() {
        assertEquals("authored 20: 20 + 14 + 20", 54f, gap(listOf(spacer), 20), 0.6f)
    }
}
