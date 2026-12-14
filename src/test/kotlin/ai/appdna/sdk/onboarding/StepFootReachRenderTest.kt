package ai.appdna.sdk.onboarding

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where a block step's scrolling content ends, through the REAL flow host with REAL system-bar insets: gesture navigation (24)
 * and three buttons (48). With no pinned button the rows are drawn to the screen's foot and the last one still scrolls clear of
 * the bar. RED before: they were cut off at the bar plus 20. THE CONTROLS: short content does not move, a centred group stays
 * centred, a step with a pinned button ends above it, and with the keyboard up nothing is drawn behind it. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class StepFootReachRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val d get() = compose.activity.resources.displayMetrics.density
    private val rootHeight get() = compose.activity.findViewById<ViewGroup>(android.R.id.content).height / d

    private fun settle() { compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }

    private fun host(rows: Int, bar: Int, button: Boolean = false, zone: String = "top", keyboard: Int = 0) {
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        val blocks = (0 until rows).map { mapOf("id" to "r$it", "type" to "text", "text" to "Row $it", "zone" to zone, "style" to mapOf("font_size" to 28)) } +
            (if (button) listOf(mapOf("id" to "go", "type" to "button", "text" to "Go", "action" to "next", "zone" to "bottom")) else emptyList())
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf("id" to "f", "name" to "f", "version" to 1,
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false),
            "steps" to listOf(mapOf("id" to "a", "type" to "custom", "layout" to mapOf("content_blocks" to blocks)))))
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(flow = flow, viewModel = null, delegate = null, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                    onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
            }
        }
        settle()
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, (bar * d).toInt())).setVisible(WindowInsetsCompat.Type.navigationBars(), true)
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (keyboard * d).toInt())).setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0)
                .build()
            ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets)
            val content = compose.activity.findViewById<ViewGroup>(android.R.id.content)
            if (content.childCount > 0) ViewCompat.dispatchApplyWindowInsets(content.getChildAt(0), insets)
        }
        settle()
    }

    /** The lowest point any row is DRAWN at (`boundsInRoot` is clipped by the scroll's own viewport), in dp from the top. */
    private fun lowestInk(): Float = compose.onAllNodes(SemanticsMatcher("a row") { n ->
        n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }?.any { it.text.startsWith("Row ") } == true
    }, useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom } / d

    private fun scrollToEnd() {
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        settle()
    }

    private fun longContent(bar: Int, zone: String) {
        host(rows = 40, bar = bar, zone = zone)
        println("[foot] bar=$bar $zone long: ink to ${lowestInk()} of $rootHeight")
        assertEquals("drawn to the screen's foot", rootHeight, lowestInk(), 0.6f)
        scrollToEnd()
        println("[foot] bar=$bar $zone scrolled: last row ends ${lowestInk()}")
        assertEquals("the last row clears the bar by the step's 20", rootHeight - bar - 20f, lowestInk(), 1f)
    }

    @Test fun `long content, gesture navigation`() = longContent(24, "top")
    @Test fun `long content, three buttons`() = longContent(48, "top")
    @Test fun `long centred content, gesture navigation`() = longContent(24, "center")
    @Test fun `long centred content, three buttons`() = longContent(48, "center")

    private fun rowTop(i: Int) = compose.onAllNodes(hasText("Row $i"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top / d

    @Test fun `CONTROL short content starts where it did`() {
        host(rows = 2, bar = 24)
        println("[foot] short: ${rowTop(0)}")
        assertEquals(36f, rowTop(0), 0.6f)
    }

    /** Centred between the step's 20 above and the bar plus 20 below, as before. */
    private fun centredMiddle(bar: Int) {
        host(rows = 1, bar = bar, zone = "center")
        val n = compose.onAllNodes(hasText("Row 0"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val middle = (n.top + n.bottom) / 2f / d
        println("[foot] bar=$bar centred middle $middle")
        assertEquals((20f + rootHeight - bar - 20f) / 2f, middle, 1f)
    }
    @Test fun `CONTROL a centred group stays centred, gesture navigation`() = centredMiddle(24)
    @Test fun `CONTROL a centred group stays centred, three buttons`() = centredMiddle(48)

    private fun pinned(bar: Int) {
        host(rows = 40, bar = bar, button = true)
        val go = compose.onNode(hasTestTag("appdna_block_go"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        println("[foot] bar=$bar button ${go.top / d}..${go.bottom / d}, ink to ${lowestInk()}")
        assertEquals("the button keeps its place", rootHeight - bar - 20f, go.bottom / d, 1f)
        assertTrue("and the rows end above it", lowestInk() <= go.top / d + 1f)
    }
    @Test fun `CONTROL a pinned button, gesture navigation`() = pinned(24)
    @Test fun `CONTROL a pinned button, three buttons`() = pinned(48)

    @Test fun `CONTROL with the keyboard up nothing is drawn behind it`() {
        host(rows = 40, bar = 24, keyboard = 300)
        println("[foot] keyboard: ink to ${lowestInk()}")
        assertTrue(lowestInk() <= rootHeight - 300f)
    }
}
