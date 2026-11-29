package ai.appdna.sdk.feedback

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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

/**
 * RENDERED through the REAL [SurveyScreen]: a question's `subtitle` draws under the question text and
 * above its options, in the theme's `subtitle_font_size` / `subtitle_color`. Nodes are found by their
 * text, so this file runs against the previous renderer too, where every presence assertion fails.
 * Each test carries its control. Synthetic survey.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SurveyQuestionSubtitleRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(type: String, subtitle: String?, theme: Map<String, Any> = emptyMap()) {
        val q = mutableMapOf<String, Any>("id" to "q1", "type" to type, "text" to "A synthetic question", "required" to false)
        if (subtitle != null) q["subtitle"] = subtitle
        if (type == "single_choice" || type == "multi_choice") {
            q["options"] = listOf(mapOf("id" to "a", "text" to "Alpha option"), mapOf("id" to "b", "text" to "Beta option"))
        }
        val cfg = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(q),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to mapOf(
                    "presentation" to "fullscreen", "dismiss_allowed" to true,
                    "theme" to mapOf("background_color" to "#FFFFFF", "text_color" to "#111827", "accent_color" to "#6366F1") + theme,
                ),
            ),
        )!!
        compose.setContent { SurveyScreen(config = cfg, onComplete = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
    }

    private fun bounds(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun reds(r: Rect): Int {
        val path = "build/tmp/survey-subtitle/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var n = 0
        for (y in r.top.toInt() until minOf(bmp.height, r.bottom.toInt())) for (x in r.left.toInt() until minOf(bmp.width, r.right.toInt())) {
            val c = bmp.getPixel(x, y)
            if ((c shr 16 and 0xFF) > 170 && (c shr 8 and 0xFF) < 90 && (c and 0xFF) < 110) n++
        }
        return n
    }

    @Test fun theSubtitleDrawsUnderTheQuestionAndAboveTheOptions() {
        render("multi_choice", "Select all that apply")
        val sub = bounds("Select all that apply")
        val title = bounds("A synthetic question")
        val first = bounds("Alpha option")
        assertTrue("subtitle $sub under title $title", sub.top + 1 >= title.bottom)
        assertTrue("subtitle $sub above first option $first", sub.bottom <= first.top + 1)
        // Default colour is the derived secondary ink: no red in its box.
        assertEquals(0, reds(sub))
    }

    @Test fun noSubtitleDrawsNothing() {
        render("multi_choice", null)
        assertEquals(1, count("Alpha option"))
        assertEquals(0, count("Select all that apply"))
    }

    @Test fun aBlankSubtitleDrawsNothing() {
        render("multi_choice", "   ")
        assertEquals(1, count("Alpha option"))
        assertEquals(0, count("   "))
    }

    @Test fun anAuthoredColourAndSizeAreDrawn() {
        render("free_text", "Your answer is anonymous", mapOf("subtitle_color" to "#E11D48", "subtitle_font_size" to 22))
        val sub = bounds("Your answer is anonymous")
        assertTrue("an authored red subtitle_color is visible", reds(sub) > 10)
        // 22sp at xhdpi: one line is well over 22 * 2 = 44px tall; the 15sp default is ~40px.
        assertTrue("subtitle height ${sub.height}px for 22sp", sub.height >= 50f)
    }

    @Test fun theDefaultSizeIsSmallerThanAnAuthored22() {
        render("free_text", "Your answer is anonymous")
        val sub = bounds("Your answer is anonymous")
        assertTrue("subtitle height ${sub.height}px for the 15sp default", sub.height < 50f)
    }

    @Test fun npsDrawsTheSubtitle() { render("nps", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun ratingDrawsTheSubtitle() { render("rating", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun csatDrawsTheSubtitle() { render("csat", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun yesNoDrawsTheSubtitle() { render("yes_no", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun emojiDrawsTheSubtitle() { render("emoji_scale", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun likertDrawsTheSubtitle() { render("likert", "Helper line"); assertEquals(1, count("Helper line")) }
    @Test fun singleChoiceDrawsTheSubtitle() { render("single_choice", "Helper line"); assertEquals(1, count("Helper line")) }
}
