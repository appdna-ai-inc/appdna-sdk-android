package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Where the nav row's contents start and end, through the REAL parser and flow host, read off pixels (mdpi: a dp is a pixel,
 * 393 wide). The figures are the console's: 8 of row inset, a 44 slot at the start, 8 beside the bar, 8 after an accessory,
 * and nothing standing in for a close button that is not there. They apply to a flow published under rules 3
 * (`settings.placement_rules`). THE CONTROLS: a flow with no stamp, 1 or 2 keeps the row this SDK always drew, the track 84 from
 * each edge and an accessory 64 from the right. iOS `NavRowEdgesRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class NavRowEdgesRenderTest {
    @get:Rule val compose = createComposeRule()

    /** The first and last x of the red track, and of the blue pill, as distances from the left and the right edge. */
    private data class Edges(val track: Pair<Int, Int>?, val pill: Pair<Int, Int>?)

    private fun edges(settings: Map<String, Any>, second: Boolean = false, name: String, rules: Int? = 3): Edges {
        val blocks = listOf(mapOf("id" to "h", "type" to "heading", "text" to "Screen"), mapOf("id" to "go", "type" to "button", "text" to "Go", "action" to "next", "bg_color" to "#888888"))
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to true, "progress_style" to "continuous_bar", "progress_height" to 8, "progress_placement" to "nav_row",
                "progress_color" to "#FF0000", "progress_track_color" to "#FF0000", "dismiss_allowed" to false, "allow_back" to true) + (rules?.let { mapOf("placement_rules" to it) } ?: emptyMap()) + settings,
            "steps" to listOf("a", "b", "c").map { mapOf("id" to it, "type" to "content", "content_blocks" to blocks) },
        ))
        compose.setContent {
            // the stamp reaches the host as `OnboardingActivity` gives it
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) { CompositionLocalProvider(LocalPlacementRules provides PlacementRules.of(flow.settings.placement_rules)) {
                OnboardingFlowHost(flow = flow, viewModel = null, delegate = null, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                    onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
            } }
        }
        compose.waitForIdle()
        if (second) { compose.onNodeWithText("Go").performClick(); compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
        val path = "build/tmp/nav-row-edges/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        fun span(rgb: Int): Pair<Int, Int>? {
            var l = Int.MAX_VALUE; var r = -1
            for (y in 0 until 60) for (x in 0 until b.width) if (b.getPixel(x, y) and 0xFFFFFF == rgb) { l = minOf(l, x); r = maxOf(r, x) }
            return if (r < 0) null else l to b.width - 1 - r
        }
        return Edges(span(0xFF0000), span(0x0000FF)).also { println("[nav-row] $name $it") }
    }

    private val pill = mapOf("nav_accessory" to mapOf("type" to "pill", "text" to "EN", "background_color" to "#0000FF", "text_color" to "#FFFFFF"))

    private fun check(name: String, expectedLeft: Int, expectedRight: Int, got: Pair<Int, Int>?) {
        assertNotNull("$name: drawn", got)
        assertEquals("$name: left", expectedLeft.toFloat(), got!!.first.toFloat(), 1.5f)
        assertEquals("$name: right", expectedRight.toFloat(), got.second.toFloat(), 1.5f)
    }

    @Test fun barOnly() = check("bar only", 60, 16, edges(emptyMap(), name = "bar").track)

    @Test fun backAndBar() = check("back and bar", 60, 16, edges(emptyMap(), second = true, name = "back-bar").track)

    @Test fun theRowsInsetMovesBothEnds() = check("inset 0", 52, 8, edges(mapOf("dismiss_button_style" to mapOf("inset" to 0)), second = true, name = "inset-0").track)

    @Test fun barAndPill() {
        val e = edges(pill, name = "bar-pill")
        assertEquals("the pill ends 16 from the edge", 16f, e.pill!!.second.toFloat(), 1.5f)
        assertEquals("the track starts at 60", 60f, e.track!!.first.toFloat(), 1.5f)
        val pillStart = 393 - e.pill.first
        assertEquals("and ends 8 before the pill", (pillStart + 8).toFloat(), e.track.second.toFloat(), 1.5f)
    }

    /** Back, the bar and a Skip link on the second step: the link ends 16 from the edge and the track 8 before it. */
    @Test fun backBarAndSkip() {
        val e = edges(mapOf("nav_accessory" to mapOf("type" to "skip", "text" to "Skip", "text_color" to "#0000FF")), second = true, name = "back-bar-skip")
        val skip = compose.onNodeWithText("Skip", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[nav-row] skip box ${skip.left}..${skip.right}")
        // the touch box carries the slot's own 8; the word inside it ends 16 from the edge (its ink up to 2 before that)
        assertEquals("the touch box ends 8 from the edge", 8f, 393f - skip.right.value, 0.6f)
        assertEquals("the word ends 16 from the edge", 17f, e.pill!!.second.toFloat(), 1.5f)
        assertEquals("the track starts at 60", 60f, e.track!!.first.toFloat(), 1.5f)
        assertEquals("and ends 8 before the link", 393f - skip.left.value + 8f, e.track.second.toFloat(), 1.5f)
    }

    /** CONTROL: a close button keeps its slot: 8 of inset, its 44, and 8 beside the bar. */
    @Test fun barAndClose() = check("bar and close", 60, 60, edges(mapOf("dismiss_allowed" to true), name = "bar-close").track)

    @Test fun thePillWithoutABarEndsAtTheSamePlace() {
        val e = edges(pill + mapOf("progress_placement" to "top"), name = "pill-top")
        assertEquals(16f, e.pill!!.second.toFloat(), 1.5f)
        assertEquals("CONTROL: a bar above the row keeps its own 16", 16f, e.track!!.second.toFloat(), 1.5f)
    }

    // ── A flow published before rules 3: the row exactly as it was. ──
    private fun old(rules: Int?, settings: Map<String, Any> = emptyMap(), second: Boolean = false, name: String) = edges(settings, second, "old-$rules-$name", rules)
    @Test fun `CONTROL no stamp, back and bar`() = check("no stamp", 84, 84, old(null, second = true, name = "back-bar").track)
    @Test fun `CONTROL rules 1, back and bar`() = check("rules 1", 84, 84, old(1, second = true, name = "back-bar").track)
    @Test fun `CONTROL rules 2, back and bar`() = check("rules 2", 84, 84, old(2, second = true, name = "back-bar").track)
    @Test fun `CONTROL rules 2, bar only`() = check("rules 2", 84, 84, old(2, name = "bar").track)
    @Test fun `CONTROL rules 2, inset 0`() = check("rules 2, inset 0", 76, 76, old(2, mapOf("dismiss_button_style" to mapOf("inset" to 0)), true, "inset-0").track)
    @Test fun `CONTROL rules 2, bar and close`() = check("rules 2, close", 84, 84, old(2, mapOf("dismiss_allowed" to true), name = "close").track)
    @Test fun `CONTROL rules 2, a pill ends 64 from the edge`() = assertEquals(64f, old(2, pill, name = "pill").pill!!.second.toFloat(), 1.5f)

    // ── Authored ends (`progress_inset_left` / `_right`): from the screen's edges, whatever the rules, the row or its inset. ──
    private val ends = mapOf("progress_inset_left" to 82, "progress_inset_right" to 60)
    @Test fun theAuthoredEndsHoldInTheRowUnderRules3() = check("82 / 60", 82, 60, edges(ends, second = true, name = "ends-3").track)
    @Test fun theAuthoredEndsHoldInTheRowUnderRules2() = check("82 / 60", 82, 60, edges(ends, second = true, name = "ends-2", rules = 2).track)
    @Test fun theRowsInsetDoesNotMoveThem() = check("82 / 60", 82, 60, edges(ends + mapOf("dismiss_button_style" to mapOf("inset" to 0), "dismiss_allowed" to true), second = true, name = "ends-inset").track)
    @Test fun oneAloneCentresTheBar() = check("82 / 82", 82, 82, edges(mapOf("progress_inset_left" to 82), name = "ends-one").track)
    @Test fun theAuthoredEndsHoldAboveTheRow() = check("82 / 60", 82, 60, edges(ends + mapOf("progress_placement" to "top"), name = "ends-top").track)
    @Test fun aPillBesideABarWithAuthoredEndsKeepsItsPlace() = assertEquals(16f, edges(pill + mapOf("progress_inset_left" to 90), name = "ends-pill").pill!!.second.toFloat(), 1.5f)
    @Test fun controlOutOfRangeIsUnset() = check("unset", 60, 16, edges(mapOf("progress_inset_left" to 200), name = "ends-out").track)
}
