package ai.appdna.sdk.feedback

import ai.appdna.sdk.feedback.views.SurveyChromeTags
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where a survey question sits, and a question image beside the title, through the REAL [SurveyScreen]. The rules are
 * pinned by the shared fixtures `survey_question_alignment` and `survey_question_image_position`; this is the render
 * half (iOS `SurveyQuestionLayoutRenderTests` is the same check).
 *
 * A one-question fullscreen survey that fits: with no header and no progress bar the question is centred in the room
 * above the buttons; under a header bar or the progress bar it starts at the top. `image_position: trailing` draws the
 * image as a 56dp thumbnail to the right of the title; the default draws it above. Each test carries its control.
 * Synthetic survey.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class SurveyQuestionLayoutRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(header: String? = null, progress: Boolean = false, image: String? = null) {
        val q = mutableMapOf<String, Any>("id" to "q1", "type" to "yes_no", "text" to "Was the visit easy?", "required" to true)
        if (image != null) { q["image_url"] = "https://cdn.example.com/synthetic/a.png"; q["image_position"] = image }
        val appearance = mutableMapOf<String, Any>("presentation" to "fullscreen", "dismiss_allowed" to true, "show_progress" to progress)
        if (header != null) appearance["header_title"] = header
        val config = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(q),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to appearance,
            ),
        )!!
        compose.setContent { SurveyScreen(config = config, onComplete = {}, onDismiss = {}, onQuestionAnswered = { _, _, _ -> }, isDark = false) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
    }

    private fun title(): Rect = compose.onAllNodesWithTag(SurveyChromeTags.QUESTION, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private val density get() = compose.density.density

    @Test fun withNoBarTheQuestionIsCentred() {
        render()
        assertEquals(1, tagged("appdna_survey_question_column_center").size)
        val t = title()
        assertTrue("centred: the title starts well down the screen (${t.top / density}dp)", t.top / density > 250f)
    }

    @Test fun underAHeaderBarTheQuestionStartsAtTheTop() {
        render(header = "Highlights")
        assertEquals(1, tagged("appdna_survey_question_column_top").size)
        val t = title()
        val header = compose.onAllNodesWithText("Highlights", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("under the header the question starts at the top (${t.top / density}dp)", t.top / density < 200f)
        assertTrue("below the header bar", t.top >= header.bottom - 1)
    }

    @Test fun underTheProgressBarTheQuestionStartsAtTheTop() {
        render(progress = true)
        assertEquals(1, tagged("appdna_survey_question_column_top").size)
        assertTrue("top (${title().top / density}dp)", title().top / density < 200f)
    }

    @Test fun aTrailingImageIsAThumbnailBesideTheTitle() {
        render(header = "Highlights", image = "trailing")
        val thumbs = tagged(SurveyChromeTags.THUMBNAIL)
        assertEquals("one thumbnail", 1, thumbs.size)
        val th = thumbs.first().boundsInRoot
        val t = title()
        assertEquals("56dp wide", 56f, th.width / density, 1f)
        assertEquals("56dp tall", 56f, th.height / density, 1f)
        assertTrue("on the right of the title ($th vs $t)", th.left >= t.right - 1)
        assertTrue("beside the title, top-aligned with it ($th vs $t)", th.top <= t.bottom && th.bottom >= t.top)
    }

    @Test fun controlTheDefaultImageDrawsNoThumbnail() {
        render(header = "Highlights", image = "top")
        assertEquals(0, tagged(SurveyChromeTags.THUMBNAIL).size)
    }
}
