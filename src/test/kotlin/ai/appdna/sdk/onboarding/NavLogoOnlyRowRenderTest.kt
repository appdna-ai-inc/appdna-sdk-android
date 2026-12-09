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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A nav row that shows ONLY a logo (no back, no close, no progress) is as tall as a row with a control, by the REAL
 * onboarding host, so the step's content starts below it. Android already drew it so (48dp Spacers either side); this
 * pins it, and prints the heading's top for the three rows so the iOS twin (`NavLogoOnlyRowRenderTests`) can be compared
 * with it. THE CONTROL: with no row at all the heading starts a row higher, so the harness can see a row's height.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class NavLogoOnlyRowRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun headingTop(settings: Map<String, Any>): Float {
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to settings,
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to mapOf(
                "hide_back" to true,
                "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "A title", "style" to mapOf("font_size" to 30))),
            ))),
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

    private val base = mapOf<String, Any>("show_progress" to false, "allow_back" to false)

    @Test fun logoOnly() {
        val top = headingTop(base + mapOf("dismiss_allowed" to false, "nav_logo_url" to "https://example.invalid/logo.png", "nav_logo_height" to 24))
        println("[nav-logo-row] logo-only heading top=$top")
        assertTrue("a logo-only row pushes the content below a 48dp row ($top)", top >= 48f)
    }

    @Test fun closeRow() {
        val top = headingTop(base + mapOf("dismiss_allowed" to true))
        println("[nav-logo-row] close-row heading top=$top")
        assertTrue("a close row pushes the content below a 48dp row ($top)", top >= 48f)
    }

    @Test fun theControlNoRowStartsARowHigher() {
        val top = headingTop(base + mapOf("dismiss_allowed" to false))
        println("[nav-logo-row] no-row heading top=$top")
        assertTrue("with no nav row the heading starts above 48dp ($top)", top < 48f)
    }
}
