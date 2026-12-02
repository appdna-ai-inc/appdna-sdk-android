package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2796 — a step's `content_on_nav_row` starts its content at the top of the chrome rows, by the REAL onboarding host:
 * with a nav row (the ✕), the step's heading sits on that row instead of below it. RED before: the host stacked the chrome
 * rows above the content whatever was authored, so the heading's top was the same with or without the key. THE CONTROL:
 * unset, the heading starts below the nav row (at least its 48dp), so the comparison is not between two equal layouts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ContentOnNavRowRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun headingTop(onNav: Boolean): Float {
        val layout = mutableMapOf<String, Any>(
            "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "A title", "style" to mapOf("font_size" to 30))),
        )
        if (onNav) layout["content_on_nav_row"] = true
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to true),
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to layout)),
        ))
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                Box(Modifier.fillMaxWidth().height(804.dp)) {
                    OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                        onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        return compose.onNodeWithText("A title", useUnmergedTree = true).getUnclippedBoundsInRoot().top.value
    }

    @Test fun theHeadingStartsOnTheNavRow() {
        val top = headingTop(true)
        println("[content-on-nav-row] on: heading top=$top")
        assertTrue("the heading starts within the nav row's 48dp ($top)", top < 40f)
    }

    @Test fun theControlUnsetKeepsItBelowTheNavRow() {
        val top = headingTop(false)
        println("[content-on-nav-row] off: heading top=$top")
        assertTrue("the heading starts below the nav row ($top)", top >= 48f)
    }
}
