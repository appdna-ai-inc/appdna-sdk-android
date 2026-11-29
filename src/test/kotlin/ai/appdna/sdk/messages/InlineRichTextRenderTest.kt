package ai.appdna.sdk.messages

import ai.appdna.sdk.feedback.SurveyConfig
import ai.appdna.sdk.feedback.SurveyScreen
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
 * RENDERED through the REAL [InAppMessageView] and [SurveyScreen]: inline rich text in a message title / body and a
 * survey question draws its spans — the markers are gone from the text a reader hears, and a colour run draws in its
 * colour. Against the previous renderers the nodes read "Meet [Pro](color:E11D48) today" verbatim, so every lookup
 * by the plain words fails. Controls in each test. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class InlineRichTextRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun message(title: String, body: String): MessageConfig = MessageConfigParser.parseSingleMessage(
        mapOf(
            "name" to "synthetic", "message_type" to "modal",
            "content" to mapOf("title" to title, "body" to body, "cta_text" to "Continue",
                "background_color" to "#FFFFFF", "text_color" to "#111827"),
            "trigger_rules" to mapOf("event" to "e"),
        ),
    ) ?: error("message did not parse")

    private fun bounds(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    private fun reds(r: Rect): Int {
        val path = "build/tmp/inline-rich-text/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var n = 0
        for (y in maxOf(0, r.top.toInt()) until minOf(bmp.height, r.bottom.toInt())) for (x in maxOf(0, r.left.toInt()) until minOf(bmp.width, r.right.toInt())) {
            val c = bmp.getPixel(x, y)
            if ((c shr 16 and 0xFF) > 170 && (c shr 8 and 0xFF) < 90 && (c and 0xFF) < 110) n++
        }
        return n
    }

    @Test fun aMessageTitleAndBodyDrawTheirSpans() {
        val cfg = message("Meet [Pro](color:E11D48) today", "Get **more** done")
        compose.setContent { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        assertEquals("the title reads without markers", 1, count("Meet Pro today"))
        assertEquals("the body reads without markers", 1, count("Get more done"))
        assertTrue("the colour run draws red", reds(bounds("Meet Pro today")) > 10)
    }

    @Test fun aPlainMessageIsDrawnVerbatim() {
        val cfg = message("Meet Pro today", "5 * 3 is fifteen")
        compose.setContent { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        assertEquals(1, count("5 * 3 is fifteen"))
        assertEquals("control: no red without a colour run", 0, reds(bounds("Meet Pro today")))
    }

    @Test fun aSurveyQuestionAndSubtitleDrawTheirSpans() {
        val cfg = SurveyConfig.fromMap(
            mapOf(
                "name" to "Probe", "survey_type" to "custom",
                "questions" to listOf(mapOf("id" to "q1", "type" to "free_text", "required" to false,
                    "text" to "How was **Pro** [today](color:E11D48)?", "subtitle" to "Your answer is *anonymous*")),
                "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
                "appearance" to mapOf("presentation" to "fullscreen", "dismiss_allowed" to true,
                    "theme" to mapOf("background_color" to "#FFFFFF", "text_color" to "#111827", "accent_color" to "#6366F1")),
            ),
        )!!
        compose.setContent { SurveyScreen(config = cfg, onComplete = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(3000); compose.waitForIdle()
        assertEquals(1, count("How was Pro today?"))
        assertEquals(1, count("Your answer is anonymous"))
        assertTrue("the colour run in the question draws red", reds(bounds("How was Pro today?")) > 10)
    }
}
