package ai.appdna.sdk.feedback

import androidx.compose.ui.test.assertIsDisplayed
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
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
 * The shipping bottom-sheet survey (`BottomSheetSurveyWrapper` → `SurveyScreen`), synthetic content.
 *
 * 1. The sheet takes the question's height: every option of a five-option question is on screen without a scroll
 *    (the fixed 60% sheet cut the last ones), and a short question's sheet is shorter than the old 60%.
 * 2. Submit completes at once and shows a thank-you, which closes the survey once read (it used to close in the same
 *    frame, before the text was drawn), with the respondent's `show_message` text when authored.
 *
 * Red control: with the wrapper back on `fillMaxHeight(0.6f)` the last option is not displayed, and with
 * `onThankYouDone` called at Submit the survey closes before the thank-you.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveySheetFitAndThankYouRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var completed = 0
    private var closed = 0

    private fun survey(options: Int, followUps: Map<String, Any>? = null, type: String = "custom") = SurveyConfig.fromMap(
        buildMap {
            put("name", "Probe"); put("survey_type", type)
            put("questions", listOf(mapOf(
                "id" to "q1", "type" to "single_choice", "text" to "Which one do you use most?",
                "subtitle" to "Pick the one you would use most", "required" to true,
                "choice_config" to mapOf("options" to (1..options).map { mapOf("id" to "o$it", "label" to "Option number $it") }),
            )))
            put("trigger_rules", mapOf("event" to "app_open", "frequency" to "once"))
            put("appearance", mapOf("presentation" to "bottom_sheet", "dismiss_allowed" to true, "show_progress" to true))
            if (followUps != null) put("follow_up_actions", followUps)
        },
    )!!

    private fun render(config: SurveyConfig) {
        // Edge to edge, as the survey Activity runs, so the window's insets (no keyboard here) reach Compose.
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        compose.setContent {
            BottomSheetSurveyWrapper(config = config, onComplete = { completed++ }, onDismiss = {}, isDark = true, onThankYouDone = { closed++ })
        }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    @Test fun aFiveOptionQuestionIsWhollyOnTheOpeningSheet() {
        render(survey(5))
        for (i in 1..5) compose.onNodeWithText("Option number $i").assertIsDisplayed()
        compose.onNodeWithText("Submit").assertIsDisplayed()
    }

    @Test fun aShortQuestionTakesLessThanTheOldSixtyPercent() {
        render(survey(2))
        val column = compose.onNodeWithTag("appdna_survey_column", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("the sheet hugs a two-option question: ${column.height} of ${window.height}", column.height < window.height * 0.6f)
    }

    @Test fun submitShowsTheDefaultThankYouBeforeClosing() {
        render(survey(2))
        compose.onNodeWithText("Option number 2").performClick()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Submit").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.onNodeWithText(SurveyThankYou.DEFAULT_TEXT).assertIsDisplayed()
        assertEquals("completed at Submit", 1, completed)
        assertEquals("not closed while the thank-you is up", 0, closed)
        compose.mainClock.advanceTimeBy(SurveyThankYou.PLAIN_HOLD_MS)
        assertEquals("closed once the thank-you has been read", 1, closed)
        assertEquals("completed once", 1, completed)
    }

    @Test fun aPositiveRespondentSeesTheirShowMessageText() {
        val config = survey(5, mapOf("on_positive" to mapOf("action" to "show_message", "message" to "Thanks, that helps a lot.")), type = "csat")
        assertEquals("Thanks, that helps a lot.", SurveyThankYou.text(config, listOf(SurveyAnswer("q1", 5)), null))
        assertEquals("control: a neutral answer takes the default", SurveyThankYou.DEFAULT_TEXT, SurveyThankYou.text(config, listOf(SurveyAnswer("q1", 3)), null))
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onRoot() = this.onNode(androidx.compose.ui.test.isRoot())

    /**
     * In a sheet the progress bar sits just under the grab handle (no status-bar-tall band), and the last
     * option keeps a 16 dp gap above the Back / Next row. Red control: with `safeDrawingPadding()` and no row padding
     * the band is ~48 dp and the gap is 0.
     */
    @Test fun theSheetKeepsItsRhythmAboveAndBelowTheQuestion() {
        render(survey(4))
        val density = compose.activity.resources.displayMetrics.density
        val column = compose.onNodeWithTag("appdna_survey_column", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val progress = compose.onNodeWithTag(SURVEY_PROGRESS_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val last = compose.onNodeWithText("Option number 4", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val cta = compose.onNodeWithTag(SURVEY_CTA_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bandDp = (progress.top - column.top) / density
        assertTrue("progress ${bandDp}dp below the sheet's top edge (no status-bar band)", bandDp <= 16f)
        val gapDp = (cta.top - last.bottom) / density
        assertTrue("the last option ends ${gapDp}dp above the CTA row", gapDp >= 28f)
    }
}
