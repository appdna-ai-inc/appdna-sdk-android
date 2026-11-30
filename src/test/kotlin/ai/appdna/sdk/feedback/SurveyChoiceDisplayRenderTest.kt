package ai.appdna.sdk.feedback

import ai.appdna.sdk.feedback.views.SurveyChoiceLayoutTags
import ai.appdna.sdk.feedback.views.SurveyChromeTags
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * #2434 — RENDERED through the REAL [SurveyScreen]: `choice_config.display_style` draws a choice question's options as
 * wrapping chips or a 2-column grid, and each one still selects (operated by tapping). Positions are read from the
 * options' TEXT, so this file runs against the previous renderer too, where every layout assertion fails (rows stack).
 * Each test carries its control. Synthetic survey; frames under build/tmp/survey-choice-display/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SurveyChoiceDisplayRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val chipLabels = listOf("Fast", "Friendly", "Good value", "Clean", "On time", "Easy")
    private val gridLabels = listOf("Sleep", "Focus", "Calm", "Energy")

    private fun render(type: String, style: String?, labels: List<String>, emoji: Boolean = false) {
        val options = labels.mapIndexed { i, l ->
            val o = mutableMapOf<String, Any>("id" to "o$i", "label" to l)
            if (emoji) o["emoji"] = listOf("😴", "🎯", "🌿", "⚡")[i % 4]
            o
        }
        val cc = mutableMapOf<String, Any>("options" to options)
        if (style != null) cc["display_style"] = style
        val cfg = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(mapOf("id" to "q1", "type" to type, "text" to "What went well?", "required" to false, "choice_config" to cc)),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to mapOf(
                    "presentation" to "fullscreen", "dismiss_allowed" to true,
                    "theme" to mapOf("background_color" to "#FFFFFF", "text_color" to "#111827", "accent_color" to "#6366F1"),
                ),
            ),
        )!!
        compose.setContent { SurveyScreen(config = cfg, onComplete = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        snap("$type-${style ?: "rows"}")
    }

    private fun snap(name: String) {
        val path = "build/tmp/survey-choice-display/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun bounds(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes()
    private fun selectedCount() = tagged(SurveyChromeTags.OPTION_SELECTED).size

    @Test fun chipsWrapSeveralToARowAndAreCapsules() {
        render("multi_choice", "chips", chipLabels)
        val first = bounds("Fast"); val second = bounds("Friendly"); val last = bounds("Easy")
        assertTrue("Fast $first and Friendly $second share a row", abs(first.center.y - second.center.y) < 2f)
        assertTrue("Friendly $second sits right of Fast $first", second.left > first.right)
        assertTrue("the chips wrap: Easy $last is on a later row than Fast $first", last.top > first.bottom)
        val chips = tagged(SurveyChoiceLayoutTags.CHIP)
        assertEquals("six unselected chips", 6, chips.size)
        // 40dp at xhdpi = 80px; a chip is narrower than half the 780px screen.
        chips.forEach { n ->
            val b = n.boundsInRoot
            assertTrue("chip height ${b.height}px ~ 80px", b.height in 76f..96f)
            assertTrue("chip width ${b.width}px < 390px", b.width < 390f)
        }
    }

    @Test fun multiChipsToggleIndependently() {
        render("multi_choice", "chips", chipLabels)
        assertEquals(0, selectedCount())
        compose.onNodeWithText("Fast").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Clean").performClick(); compose.waitForIdle()
        assertEquals("two chips selected", 2, selectedCount())
        snap("multi_choice-chips-selected")
        compose.onNodeWithText("Fast").performClick(); compose.waitForIdle()
        assertEquals("tapping again deselects", 1, selectedCount())
    }

    @Test fun singleChipsSelectOne() {
        render("single_choice", "chips", chipLabels)
        compose.onNodeWithText("Fast").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Easy").performClick(); compose.waitForIdle()
        assertEquals("one chip selected", 1, selectedCount())
    }

    @Test fun gridIsTwoEqualColumns() {
        render("single_choice", "grid", gridLabels, emoji = true)
        val a = bounds("Sleep"); val b = bounds("Focus"); val c = bounds("Calm"); val d = bounds("Energy")
        assertTrue("Sleep $a and Focus $b share a row", abs(a.center.y - b.center.y) < 2f)
        assertTrue("Calm $c is below Sleep $a", c.top > a.bottom)
        assertTrue("Calm $c is under Sleep $a (same column)", abs(a.center.x - c.center.x) < 2f)
        assertTrue("Energy $d is under Focus $b", abs(b.center.x - d.center.x) < 2f)
        val cells = tagged(SurveyChoiceLayoutTags.GRID_CELL)
        assertEquals(4, cells.size)
        val w = cells.map { it.boundsInRoot.width }
        assertTrue("equal widths $w", w.max() - w.min() < 2f)
        cells.forEach { assertTrue("cell height ${it.boundsInRoot.height}px >= 96dp", it.boundsInRoot.height >= 190f) }
        compose.onNodeWithText("Calm").performClick(); compose.waitForIdle()
        assertEquals(1, selectedCount())
        snap("single_choice-grid-selected")
    }

    @Test fun controlRowsStackFullWidth() {
        render("multi_choice", null, chipLabels)
        val first = bounds("Fast"); val second = bounds("Friendly")
        assertTrue("rows stack: Friendly $second below Fast $first", second.top > first.bottom)
        assertEquals("no chips", 0, tagged(SurveyChoiceLayoutTags.CHIP).size)
    }

    @Test fun controlAnUnknownStyleIsRows() {
        render("multi_choice", "carousel", chipLabels)
        val first = bounds("Fast"); val second = bounds("Friendly")
        assertTrue("rows stack", second.top > first.bottom)
        assertEquals(0, tagged(SurveyChoiceLayoutTags.CHIP).size)
    }
}
