package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * flows10 — the onboarding top chrome through the REAL parser and the REAL flow host: the accessory draws its
 * resolved text, a tap on it does what its action says, the per-step override replaces / hides it, the back label
 * is a working back control, and a flow that authors none of it draws none of it. The shared fixture
 * `onboarding_nav_chrome` pins the resolution; this pins that the host draws and operates it.
 *
 * With `APPDNA_CHROME_SHOTS` set, each test also writes a PNG of the host there, for looking at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class NavChromeHostTest {

    @get:Rule
    val compose = createComposeRule()

    private fun heading(id: String, text: String) = mapOf<String, Any>("id" to id, "type" to "heading", "text" to text)

    private fun step(id: String, title: String, extra: Map<String, Any> = emptyMap()): Map<String, Any> =
        mapOf("id" to id, "type" to "content", "content_blocks" to listOf(heading("h_$id", title))) + extra

    private fun flowOf(settings: Map<String, Any>, vararg steps: Map<String, Any>): OnboardingFlowConfig =
        OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf("id" to "f", "name" to "f", "version" to 1, "settings" to settings, "steps" to steps.toList()),
        )

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun host(flow: OnboardingFlowConfig) {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(
                    flow = flow, viewModel = null, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun shot(name: String) {
        val dir = System.getenv("APPDNA_CHROME_SHOTS")?.let { File(it) } ?: return
        dir.mkdirs()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage(File(dir, "$name.png").path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test
    fun `a flow that authors no chrome keys draws no accessory, label or logo`() {
        val flow = flowOf(mapOf("show_progress" to true, "progress_style" to "continuous_bar"), step("a", "First screen"), step("b", "Second screen"))
        assertEquals("top|4|-/-|-|-|-|ink:-,-", NavChrome.resolve(flow.settings, flow.steps[0], 0, 2).summary)
        host(flow)
        assertTrue(exists("First screen"))
        assertFalse(exists("Step 1 of 2"))
        assertFalse(exists("Back"))
        shot("chrome-00-default")
    }

    @Test
    fun `a step counter reads the step on screen and a step can hide it`() {
        val flow = flowOf(
            mapOf(
                "show_progress" to true, "progress_style" to "continuous_bar", "progress_placement" to "below_nav",
                "nav_accessory" to mapOf("type" to "step_counter"),
            ),
            step("a", "First screen", mapOf("layout" to mapOf("nav_accessory" to mapOf("type" to "skip", "text" to "Next one", "action" to "next")))),
            step("b", "Second screen"),
            step("c", "Third screen", mapOf("layout" to mapOf("nav_accessory" to mapOf("type" to "none")))),
        )
        host(flow)
        assertTrue("step 1 carries its own accessory", exists("Next one"))
        assertFalse(exists("Step 1 of 3"))
        compose.onNode(hasText("Next one")).performClick()
        settle()
        assertTrue("next advanced", exists("Second screen"))
        assertTrue("the flow's counter on step 2", exists("Step 2 of 3"))
        shot("chrome-01-step-counter-below")
    }

    @Test
    fun `a link with an emphasised run jumps to its step, and the Back label goes back`() {
        val flow = flowOf(
            mapOf(
                "show_progress" to true, "progress_style" to "continuous_bar", "progress_placement" to "nav_row",
                "progress_height" to 16, "allow_back" to true,
                "back_button_style" to mapOf("label" to "Back", "background_color" to "#EEEEEE"),
                "nav_accessory" to mapOf(
                    "type" to "link", "text" to "Have an account?", "emphasis_text" to "Sign in",
                    "action" to "go_to_step", "action_value" to "c",
                ),
            ),
            step("a", "First screen"),
            step("b", "Second screen"),
            step("c", "Sign in screen", mapOf("nav_accessory" to mapOf("type" to "pill", "text" to "EN"))),
        )
        host(flow)
        shot("chrome-02-link-inline-bar")
        compose.onNode(hasText("Have an account? Sign in")).performClick()
        settle()
        assertTrue("go_to_step landed on its target", exists("Sign in screen"))
        assertTrue("the target step's own pill", exists("EN"))
        assertTrue("a back label once there is history", exists("Back"))
        shot("chrome-03-back-label-disc-pill")
        compose.onNode(hasText("Back")).performClick()
        settle()
        assertTrue("Back returned to the step it came from", exists("First screen"))
    }

    @Test
    fun `a centred logo draws in the nav row`() {
        val flow = flowOf(
            mapOf("show_progress" to false, "dismiss_allowed" to false, "nav_logo_url" to "https://example.invalid/logo.png", "nav_logo_height" to 30),
            step("a", "First screen"),
        )
        assertEquals("top|4|-/-|-|https://example.invalid/logo.png@30|-|ink:-,-", NavChrome.resolve(flow.settings, flow.steps[0], 0, 1).summary)
        host(flow)
        assertTrue(exists("First screen"))
        shot("chrome-04-logo")
    }

    @Test
    fun `#2604 a swipe pages a swipe step forward and back, and a vertical drag does not`() {
        val flow = flowOf(
            mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to true),
            step("a", "Page one", mapOf("layout" to mapOf("swipe_advances" to true))),
            step("b", "Page two", mapOf("swipe_advances" to true)),
            step("c", "After the pager"),
        )
        host(flow)
        compose.onRoot().performTouchInput { swipeUp() }
        settle()
        assertTrue("a vertical drag is a scroll, not a page", exists("Page one"))
        compose.onRoot().performTouchInput { swipeLeft() }
        settle()
        assertTrue("a leftward swipe advanced", exists("Page two"))
        compose.onRoot().performTouchInput { swipeRight() }
        settle()
        assertTrue("a rightward swipe went back", exists("Page one"))
        compose.onRoot().performTouchInput { swipeLeft() }
        settle()
        compose.onRoot().performTouchInput { swipeLeft() }
        settle()
        assertTrue("the last page swiped on to the next step", exists("After the pager"))
        compose.onRoot().performTouchInput { swipeLeft() }
        settle()
        assertTrue("a step without swipe_advances ignores a swipe", exists("After the pager"))
    }

    @Test
    fun `#2586 #2584 #2585 a centred title, an icon button, a header band and a page sheet draw`() {
        val flow = flowOf(
            mapOf(
                "show_progress" to true, "progress_style" to "continuous_bar", "dismiss_allowed" to false,
                "nav_title" to mapOf("text" to "A plan", "font_weight" to "bold", "color" to "#111111"),
                "nav_accessory" to mapOf("type" to "icon", "border_color" to "#111111"),
                "header_band" to mapOf("color" to "#E5E5E5", "bottom_padding" to 16),
            ),
            step("a", "Banded screen"),
            step("b", "Sheet screen", mapOf("layout" to mapOf(
                "header_band" to mapOf("hidden" to true), "nav_title" to mapOf("text" to ""),
                "page_sheet" to mapOf("backdrop_color" to "#F5A623", "top_inset" to 20, "corner_radius" to 16),
            ))),
        )
        assertEquals("top|4|-/-|icon:\u22EF@18#ring=#111111>none|-|A plan@17/bold/c=#111111|ink:-,-", NavChrome.resolve(flow.settings, flow.steps[0], 0, 2).summary)
        assertEquals("swipe:0|sheet:#F5A623@20/r16/peek:default|band:-", StepPresentation.resolve(flow.settings, flow.steps[1]).summary)
        host(flow)
        assertTrue(exists("A plan"))
        assertTrue(exists("\u22EF"))
        shot("chrome-05-title-icon-band")
        compose.onRoot().performTouchInput { swipeLeft() }
        settle()
        assertTrue("not a swipe step: no page change", exists("Banded screen"))
    }

    @Test
    fun `#2585 a page sheet step renders on its card`() {
        val flow = flowOf(
            mapOf("show_progress" to false, "dismiss_allowed" to false, "back_button_style" to mapOf("label" to "Back")),
            step("b", "Sheet screen", mapOf("layout" to mapOf(
                "page_sheet" to mapOf("backdrop_color" to "#F5A623", "top_inset" to 20, "corner_radius" to 16, "peek_color" to "#FFD27A"),
                "background" to mapOf("type" to "color", "color" to "#FFFFFF"),
            ))),
        )
        host(flow)
        assertTrue(exists("Sheet screen"))
        shot("chrome-06-page-sheet")
    }
}
