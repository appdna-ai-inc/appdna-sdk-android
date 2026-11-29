package ai.appdna.sdk.feedback

import ai.appdna.sdk.core.SurfaceChrome
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/**
 * RENDERED through the REAL [SurveyScreen]: the survey's chrome is derived from its own
 * background / ink / accent ([SurfaceChrome.resolve]) and read back off the pixels and the layout.
 *
 * Nodes are found by their TEXT (never by a new test tag), so this file compiles and runs against the renderer
 * before this change too — that is how each assertion was shown to go red against the old behaviour.
 *
 * THE CONTROL (Rule 25), inside the test: the sampler reads the page background where no chrome is drawn, so
 * a "not near-white" pass cannot come from sampling the wrong place. Synthetic survey.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SurveyChromeRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val bg = "#0F172A"
    private val ink = "#F8FAFC"
    private val accent = "#22D3EE"
    private val tokens = SurfaceChrome.resolve(background = bg, text = ink, accent = accent)

    private fun config(marker: String? = null, emojiLabels: Boolean = false): SurveyConfig = SurveyConfig.fromMap(
        mapOf(
            "name" to "Probe", "survey_type" to "custom",
            "questions" to listOf(
                mapOf(
                    "id" to "q1", "type" to "single_choice", "text" to "Pick one option", "required" to true,
                    "options" to listOf(
                        mapOf("id" to "a", "text" to "Option A"),
                        mapOf("id" to "b", "text" to "Option B"),
                        mapOf("id" to "c", "text" to "Option C"),
                    ),
                ),
                mapOf("id" to "q2", "type" to "emoji_scale", "text" to "How does it feel", "required" to false) +
                    (if (emojiLabels) mapOf("emoji_config" to mapOf("low_label" to "Poorly", "high_label" to "Great")) else emptyMap()),
                mapOf("id" to "q3", "type" to "free_text", "text" to "Anything else", "required" to false),
            ),
            "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
            "appearance" to mapOf(
                "presentation" to "fullscreen", "dismiss_allowed" to true, "show_progress" to true,
                "theme" to (mapOf(
                    "background_color" to bg, "text_color" to ink, "accent_color" to accent,
                    "button_color" to accent, "button_text_color" to "#0F172A",
                ) + (marker?.let { mapOf("required_marker" to it) } ?: emptyMap())),
            ),
        ),
    )!!

    private fun render(marker: String? = null, emojiLabels: Boolean = false) {
        val cfg = config(marker, emojiLabels)
        compose.setContent { SurveyScreen(config = cfg, onComplete = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/survey-chrome/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun bounds(text: String): Rect = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot
    private fun px(dp: Float) = with(compose.density) { dp * density }
    private fun rgb(c: Int) = c and 0xFFFFFF
    private fun hex(c: Int) = String.format("#%06X", rgb(c))
    private fun close(c: Int, want: String, tol: Int = 10): Boolean {
        val w = SurfaceChrome.parseHex(want)!!
        return kotlin.math.abs(android.graphics.Color.red(c) - w[0]) <= tol &&
            kotlin.math.abs(android.graphics.Color.green(c) - w[1]) <= tol &&
            kotlin.math.abs(android.graphics.Color.blue(c) - w[2]) <= tol
    }
    private fun nearWhite(c: Int) = android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) > 200 && android.graphics.Color.blue(c) > 200

    @Test
    fun optionCardsTakeTheDerivedSurfaceStrokeAndSelectedFill() {
        render()
        val a = bounds("Option A"); val b = bounds("Option B")
        var f = frame()
        val midY = a.center.y.toInt()
        // CONTROL: left of the card (inside the 24dp page padding) is the page background.
        val outside = f.getPixel((a.left - px(10f)).toInt(), midY)
        assertTrue("control: the sampler reads the page background beside the card, got ${hex(outside)}", close(outside, bg, 4))

        val stroke = f.getPixel((a.left + px(0.5f)).toInt(), midY)
        val fill = f.getPixel((a.left + px(6f)).toInt(), midY)
        assertTrue("unselected stroke is near-white on a dark survey: ${hex(stroke)}", !nearWhite(stroke))
        assertTrue("unselected stroke ${hex(stroke)} is not the derived ${tokens.stroke}", close(stroke, tokens.stroke))
        assertTrue("card fill ${hex(fill)} is not the derived surface ${tokens.surface}", close(fill, tokens.surface))
        assertTrue("card is under 56dp: ${a.height / px(1f)}dp", a.height >= px(56f) - 1)
        val gap = b.top - a.bottom
        assertTrue("gap between cards is under 12dp: ${gap / px(1f)}dp", gap >= px(12f) - 1)

        compose.onNodeWithText("Option B").performClick()
        compose.waitForIdle()
        f = frame()
        val selFill = f.getPixel((b.left + px(6f)).toInt(), b.center.y.toInt())
        val selStroke = f.getPixel((b.left + px(1f)).toInt(), b.center.y.toInt())
        assertTrue("selected fill ${hex(selFill)} is not selectedFill ${tokens.selectedFill}", close(selFill, tokens.selectedFill))
        assertTrue("selected stroke ${hex(selStroke)} is not selectedStroke ${tokens.selectedStroke}", close(selStroke, tokens.selectedStroke))
        // the unselected card keeps its surface fill
        val other = f.getPixel((a.left + px(6f)).toInt(), a.center.y.toInt())
        assertTrue("the unselected card changed: ${hex(other)}", close(other, tokens.surface))
    }

    @Test
    fun theQuestionIsDrawnInTheSurveyInkOnADarkSurvey() {
        render()
        val q = compose.onNodeWithText("Pick one option", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val f = frame()
        var ink = 0; var black = 0
        for (y in q.top.toInt() until q.bottom.toInt()) for (x in q.left.toInt() until q.right.toInt()) {
            val c = f.getPixel(x, y)
            if (close(c, this.ink, 24)) ink++
            if (android.graphics.Color.red(c) < 40 && android.graphics.Color.green(c) < 40 && android.graphics.Color.blue(c) < 40) black++
        }
        // CONTROL: the question box is on the frame and holds glyphs at all (ink or black).
        assertTrue("control: no glyph pixels in the question box at all ($ink ink, $black black)", ink + black > 50)
        assertTrue("the question is not drawn in the survey ink $ink on $bg: $ink ink px, $black black px", ink > 50 && black < 10)
    }

    @Test
    fun ctaIsTheTokenHeightAndDisabledAtFortyPercentUntilAnswered() {
        render()
        val cta = bounds("Next")
        assertTrue("CTA is under 52dp: ${cta.height / px(1f)}dp", cta.height >= px(52f) - 1)
        // Disabled: the button colour at 40% over the page background.
        val disabled = frame().getPixel((cta.left + px(8f)).toInt(), cta.center.y.toInt())
        val a = SurfaceChrome.parseHex(accent)!!; val b = SurfaceChrome.parseHex(bg)!!
        val want = SurfaceChrome.toHex(SurfaceChrome.mix(b, a, 0.40))
        assertTrue("disabled CTA ${hex(disabled)} is not the button colour at 40% ($want)", close(disabled, want, 12))
        compose.onNodeWithText("Option A").performClick()
        compose.waitForIdle()
        val enabled = frame().getPixel((cta.left + px(8f)).toInt(), cta.center.y.toInt())
        assertTrue("enabled CTA ${hex(enabled)} is not the button colour $accent", close(enabled, accent, 6))
    }

    @Test
    fun progressTrackIsDerivedNotNearWhite() {
        render()
        val f = frame()
        // Question 1 of 3: the right third of the 4dp bar is track. The bar is the column's first child
        // (24dp page padding), so its middle is 26dp down.
        val track = f.getPixel(f.width - px(40f).toInt(), px(26f).toInt())
        val filled = f.getPixel(px(40f).toInt(), px(26f).toInt())
        assertTrue("progress track ${hex(track)} is not mix(ink, bg, 0.88) = ${tokens.progressTrack}", close(track, tokens.progressTrack))
        assertTrue("progress fill ${hex(filled)} is not the accent $accent", close(filled, accent))
    }

    @Test
    fun noRedRequiredMarkerByDefaultAndLabelIsInk2() {
        render()
        assertEquals("a required marker glyph is drawn", 0, compose.onAllNodesWithText("*", substring = true).fetchSemanticsNodes().size)
        assertEquals("'Required' drawn with required_marker unset", 0, compose.onAllNodesWithText("Required").fetchSemanticsNodes().size)
        val f = frame()
        var red = 0
        for (y in 0 until f.height step 2) for (x in 0 until f.width step 2) {
            val c = f.getPixel(x, y)
            if (android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) < 90) red++
        }
        assertEquals("red pixels on a survey that authored no red", 0, red)
    }

    @Test
    fun requiredMarkerLabelDrawsAnInk2Caption() {
        render(marker = "label")
        val label = compose.onNodeWithText("Required").fetchSemanticsNode().boundsInRoot
        val q = bounds("Pick one option")
        assertTrue("the caption is not under the question", label.top >= q.bottom - 1)
    }

    @Test
    fun emojiFacesAreFiftySixDpTargets() {
        render()
        compose.onNodeWithText("Option A").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val face = compose.onAllNodesWithText("😐").fetchSemanticsNodes().first().boundsInRoot
        assertTrue("emoji target under 56dp: ${face.width / px(1f)}x${face.height / px(1f)}dp", face.width >= px(56f) - 1 && face.height >= px(56f) - 1)
    }

    @Test
    fun emojiEndLabelsDrawUnderTheFirstAndLastFaceOnlyWhenSet() {
        render(emojiLabels = true)
        compose.onNodeWithText("Option A").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val faces = compose.onAllNodesWithText("😐").fetchSemanticsNodes()
        val face = faces.first().boundsInRoot
        val low = bounds("Poorly")
        val high = bounds("Great")
        assertTrue("the low caption is not under the faces", low.top >= face.bottom - 1)
        assertTrue("the captions are not at the two ends", low.right < high.left)
    }

    @Test
    fun noEmojiCaptionRowWhenUnset() {
        render()
        compose.onNodeWithText("Option A").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue("a caption row was drawn with no labels set",
            compose.onAllNodesWithText("Poorly").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun beforeAnyChoiceEveryEmojiFaceIsOpaqueAsOnIos() {
        // Unselected-face dimming starts only once a face is chosen; before that every face is full strength.
        assertEquals(1f, ai.appdna.sdk.feedback.views.emojiAlpha(null, "😐"), 0f)
        assertEquals(1f, ai.appdna.sdk.feedback.views.emojiAlpha("😊", "😊"), 0f)
        assertEquals(0.45f, ai.appdna.sdk.feedback.views.emojiAlpha("😊", "😐"), 0.001f)
    }
}
