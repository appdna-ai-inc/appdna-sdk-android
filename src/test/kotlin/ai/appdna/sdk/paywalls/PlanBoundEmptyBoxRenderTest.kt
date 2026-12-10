package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * SPEC-569: a plan-bound `features` list (`plan_filter`) that the selected plan leaves empty draws nothing, so it takes
 * no box either. The console renders no wrapper for it; Android padded an invisible section with its box (a titled list:
 * 16 above, 16 below), opening a gap the console does not have. RENDERED through the real `PaywallScreen`, measured
 * between the text above and below the hidden list.
 * THE CONTROL: the same paywall with the list NOT empty for the selected plan, so the harness is seen to measure a list
 * that is there. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PlanBoundEmptyBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun gap(filter: String): Float {
        val plans = mapOf("id" to "pl", "type" to "plans", "data" to mapOf("plans" to listOf(
            mapOf("id" to "yearly", "product_id" to "p.yearly", "name" to "Yearly", "price" to "$9.99", "is_default" to true,
                "features" to listOf("Offline lessons", "Progress sync")),
        )))
        val list = mapOf("id" to "f", "type" to "features", "data" to mapOf("title" to "Also in the plan",
            "plan_filter" to filter, "features" to listOf("Offline lessons", "Progress sync")))
        val doc = mapOf<String, Any>("id" to "pw_bound", "name" to "bound", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(
                mapOf("id" to "a", "type" to "legal", "data" to mapOf("text" to "Line above the list", "alignment" to "left")),
                list,
                mapOf("id" to "b", "type" to "legal", "data" to mapOf("text" to "Line below the list", "alignment" to "left")),
                plans,
            ),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_bound", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val a = compose.onNodeWithText("Line above the list", useUnmergedTree = true).getBoundsInRoot()
        val b = compose.onNodeWithText("Line below the list", useUnmergedTree = true).getBoundsInRoot()
        val g = (b.top - a.bottom).value
        println("[g10a2] plan_filter $filter: $g dp between the lines")
        return g
    }

    /** The yearly plan includes both rows, so `excluded` leaves nothing: the two legal lines are their two boxes apart (8 + 8). */
    @Test fun anEmptyPlanBoundListTakesNoBox() = assertEquals(16f, gap("excluded"), 1f)

    @Test fun controlAListWithRowsIsBetweenTheLines() {
        val g = gap("included")
        assert(g > 16f + 40f) { "the included list (title + two rows + its box) is drawn between the lines: $g" }
    }
}
