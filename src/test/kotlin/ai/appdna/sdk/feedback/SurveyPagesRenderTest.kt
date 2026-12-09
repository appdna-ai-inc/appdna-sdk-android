package ai.appdna.sdk.feedback

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * OPERATED through the REAL [SurveyScreen]: consecutive questions with the same `page` share one screen. All of them
 * are drawn, the one Next waits until every required question on the screen is answered, a typed answer on it is
 * reported when the screen is left, Next goes to the next screen and Back returns to the whole first screen. The
 * control: the same survey with no pages shows one question per screen. Against the previous renderer only the first
 * question is drawn, so the "all three" assertions fail. Synthetic survey.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveyPagesRenderTest {
    @get:Rule val compose = createComposeRule()
    private val answered = mutableListOf<Pair<String, Any>>()
    private var completed: List<SurveyAnswer>? = null

    private fun question(id: String, type: String, text: String, required: Boolean, page: Int?): Map<String, Any> {
        val q = mutableMapOf<String, Any>("id" to id, "type" to type, "text" to text, "required" to required)
        if (page != null) q["page"] = page
        return q
    }

    private fun render(paged: Boolean) {
        val p = if (paged) 1 else null
        val config = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(
                    question("q1", "yes_no", "Was it easy?", true, p),
                    question("q2", "yes_no", "Would you return?", true, p),
                    question("q3", "free_text", "Anything else?", false, p),
                    question("q4", "yes_no", "Last question here", false, null),
                ),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to mapOf("presentation" to "fullscreen", "dismiss_allowed" to true, "show_progress" to true),
            ),
        )!!
        compose.setContent {
            SurveyScreen(config = config, onComplete = { completed = it }, onDismiss = {}, onQuestionAnswered = { id, _, a -> answered.add(id to a) }, isDark = false)
        }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
    }

    private fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test fun aScreenOfThreeQuestionsIsAnsweredWithOneNext() {
        render(paged = true)
        assertTrue("question 1 is on the first screen", shown("Was it easy?"))
        assertTrue("question 2 is on the first screen", shown("Would you return?"))
        assertTrue("question 3 is on the first screen", shown("Anything else?"))
        assertTrue("the CTA is Next, with a screen still to come", shown("Next"))

        // Next waits for BOTH required answers.
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        assertTrue("an unanswered required question holds the screen", shown("Was it easy?"))
        compose.onAllNodesWithText("Yes")[0].performClick(); compose.waitForIdle()
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        assertTrue("one required answer of two still holds the screen", shown("Would you return?"))
        compose.onAllNodesWithText("No")[1].performClick(); compose.waitForIdle()
        compose.onNode(hasSetTextAction()).performTextInput("typed note"); compose.waitForIdle()

        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        assertTrue("Next goes to the next screen", shown("Last question here"))
        assertTrue("the first screen is gone", !shown("Was it easy?"))
        assertTrue("the typed answer was reported when its screen was left", answered.contains("q3" to "typed note"))
        assertTrue("the last screen's CTA is Submit", shown("Submit"))

        // Back returns to the WHOLE first screen, its answers kept.
        compose.onNodeWithText("Back").performClick(); compose.waitForIdle()
        assertTrue(shown("Was it easy?") && shown("Would you return?") && shown("Anything else?"))
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        compose.onNodeWithText("Submit").assertIsDisplayed()
        compose.onNodeWithTag(SURVEY_CTA_TAG).performClick(); compose.waitForIdle()
        // Submit holds the thank-you screen before it completes; let it run out.
        compose.mainClock.advanceTimeBy(SurveyThankYou.ANIMATED_HOLD_MS + 200); compose.waitForIdle()
        assertEquals("all three first-screen answers are submitted", setOf("q1", "q2", "q3"), completed?.map { it.questionId }?.toSet())
    }

    @Test fun controlWithNoPagesEachQuestionHasItsOwnScreen() {
        render(paged = false)
        assertTrue(shown("Was it easy?"))
        assertTrue("question 2 waits for its own screen", !shown("Would you return?"))
        assertTrue(!shown("Anything else?"))
    }
}
