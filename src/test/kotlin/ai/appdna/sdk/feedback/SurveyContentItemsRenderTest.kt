package ai.appdna.sdk.feedback

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * OPERATED through the REAL [SurveyScreen]:
 *  - an `info` item shares a screen with a question, is drawn (heading + paragraph), takes no answer and does not
 *    hold Next even when it is authored `required: true`; it is never submitted;
 *  - a multi_choice with `max_selections: 2` shows "Choose up to 2  0/2" beside the CTA, counts up, and a third tap is
 *    ignored (the answer stays two);
 *  - the header bar draws its title and a close that dismisses; "Not now" is gone under it.
 * Controls: without a limit a third tap is taken and no counter is drawn; without a header title there is no header
 * and "Not now" is back. Synthetic survey.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveyContentItemsRenderTest {
    @get:Rule val compose = createComposeRule()
    private var completed: List<SurveyAnswer>? = null
    private var dismissed = -1

    private fun render(limit: Int?, header: String?) {
        val choice = mutableMapOf<String, Any>(
            "options" to listOf(mapOf("id" to "a", "label" to "Speed"), mapOf("id" to "b", "label" to "Comfort"), mapOf("id" to "c", "label" to "Price")),
        )
        if (limit != null) { choice["max_selections"] = limit; choice["selection_caption"] = "Choose up to $limit" }
        val appearance = mutableMapOf<String, Any>("presentation" to "fullscreen", "dismiss_allowed" to true, "show_progress" to false)
        if (header != null) appearance["header_title"] = header
        val config = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(
                    mapOf("id" to "q1", "type" to "multi_choice", "text" to "What stood out?", "required" to true, "page" to 1, "choice_config" to choice),
                    mapOf("id" to "i1", "type" to "info", "text" to "Does anything need fixing?", "subtitle" to "A synthetic paragraph.", "required" to true, "page" to 1),
                ),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to appearance,
            ),
        )!!
        compose.setContent { SurveyScreen(config = config, onComplete = { completed = it }, onDismiss = { dismissed = it }, onQuestionAnswered = { _, _, _ -> }, isDark = false) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
    }

    private fun shown(text: String, substring: Boolean = false) = compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    @Test fun anInfoItemAndALimitedChoiceShareAScreenAndTheThirdPickIsIgnored() {
        render(limit = 2, header = null)
        assertTrue("the info heading is drawn", shown("Does anything need fixing?"))
        assertTrue("the info paragraph is drawn", shown("A synthetic paragraph."))
        assertTrue("the counter caption is drawn", shown("Choose up to 2"))
        assertTrue("the counter starts at 0/2", shown("0/2"))
        tap("Speed"); tap("Comfort")
        assertTrue("two picks: 2/2", shown("2/2"))
        tap("Price")
        assertTrue("a third pick is ignored", shown("2/2"))
        // The info item is authored required and still does not hold Submit: only the question's answer is needed.
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        // Submit holds the thank-you screen before it completes; let it run out.
        compose.mainClock.advanceTimeBy(SurveyThankYou.ANIMATED_HOLD_MS + 200); compose.waitForIdle()
        assertEquals("only the question is submitted, with two picks", listOf("q1"), completed?.map { it.questionId })
        @Suppress("UNCHECKED_CAST")
        assertEquals(listOf("a", "b"), completed?.first()?.answer as? List<String>)
    }

    @Test fun controlWithoutALimitEveryPickIsTakenAndNoCounterIsDrawn() {
        render(limit = null, header = null)
        assertTrue(!shown("/2", substring = true) && compose.onAllNodesWithTag("appdna_survey_selection_counter").fetchSemanticsNodes().isEmpty())
        tap("Speed"); tap("Comfort"); tap("Price")
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        // Submit holds the thank-you screen before it completes; let it run out.
        compose.mainClock.advanceTimeBy(SurveyThankYou.ANIMATED_HOLD_MS + 200); compose.waitForIdle()
        @Suppress("UNCHECKED_CAST")
        assertEquals(listOf("a", "b", "c"), completed?.first()?.answer as? List<String>)
    }

    @Test fun theHeaderBarDrawsItsTitleAndItsCloseDismisses() {
        render(limit = null, header = "  Ride highlights ")
        assertTrue("the header title is drawn, trimmed", shown("Ride highlights"))
        assertTrue("\"Not now\" is replaced by the header's close", !shown("Not now"))
        compose.onNodeWithTag("appdna_survey_header_close").performClick(); compose.waitForIdle()
        assertEquals("close dismisses", 0, dismissed)
    }

    @Test fun controlWithoutAHeaderTitleThereIsNoHeaderAndNotNowIsBack() {
        render(limit = null, header = null)
        assertTrue(compose.onAllNodesWithTag("appdna_survey_header").fetchSemanticsNodes().isEmpty())
        assertTrue(shown("Not now"))
    }
}
