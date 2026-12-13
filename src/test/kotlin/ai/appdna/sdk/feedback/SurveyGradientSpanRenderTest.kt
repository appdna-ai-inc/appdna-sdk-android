package ai.appdna.sdk.feedback

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.WindowCompat
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A survey's background and button gradients span the box they are drawn in, as iOS and the console draw them. Both ran
 * over a fixed 1000 px: the sheet below is taller, so it reached its last colour early, and the button is far shorter, so
 * it showed only the first slice. Pixels of the real sheet, red at the top and blue at the bottom; control: a flat button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveyGradientSpanRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val redToBlue = mapOf("type" to "linear", "angle" to 180, "stops" to listOf(
        mapOf("color" to "#FF0000", "position" to 0), mapOf("color" to "#0000FF", "position" to 100)))

    private fun draw(name: String, theme: Map<String, Any>): Bitmap {
        val config = SurveyConfig.fromMap(mapOf(
            "name" to "Probe", "survey_type" to "custom",
            "questions" to listOf(mapOf("id" to "q1", "type" to "single_choice", "text" to "Which one do you use most?", "required" to false,
                "choice_config" to mapOf("options" to (1..7).map { mapOf("id" to "o$it", "label" to "Option number $it") }))),
            "trigger_rules" to mapOf("event" to "app_open", "frequency" to "once"),
            "appearance" to mapOf("presentation" to "bottom_sheet", "dismiss_allowed" to true, "theme" to theme)))!!
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        compose.setContent { BottomSheetSurveyWrapper(config = config, onComplete = {}, onDismiss = {}, isDark = false, onThankYouDone = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/survey-gradient-span/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onNode(isRoot()).captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    /** The painted sheet: the tagged content column plus the padding the gradient is drawn under (12 above, 24 elsewhere). */
    private fun sheet(): Rect {
        val c = compose.onNodeWithTag("appdna_survey_column", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val d = compose.density.density
        return Rect(c.left - 24 * d, c.top - 12 * d, c.right + 24 * d, c.bottom + 24 * d)
    }
    private fun button(): Rect = compose.onNode(hasClickAction() and hasText("Submit")).fetchSemanticsNode().boundsInRoot

    /** The blue share (0..1) of the gradient at [x], [part] of the way down [box]. */
    private fun blue(b: Bitmap, x: Float, box: Rect, part: Float): Float {
        val p = b.getPixel(x.toInt(), (box.top + box.height * part).toInt())
        val red = (p shr 16) and 255; val blue = p and 255
        assertTrue("a gradient pixel (#%06X)".format(p and 0xFFFFFF), ((p shr 8) and 255) < 40 && red + blue > 200)
        return blue / (red + blue).toFloat()
    }

    private fun assertNear(label: String, expected: Float, actual: Float) =
        assertTrue("$label: expected about $expected of the last colour, was $actual", kotlin.math.abs(expected - actual) < 0.12f)

    @Test fun `the background spans the sheet`() {
        val b = draw("background", mapOf("gradient" to redToBlue))
        val s = sheet()
        assertTrue("control: the sheet is taller than the old fixed span (${s.height})", s.height > 1300f)
        val x = s.left + 12 * compose.density.density // the side margin, clear of the options
        assertNear("a quarter down", 0.25f, blue(b, x, s, 0.25f))
        assertNear("three quarters down", 0.75f, blue(b, x, s, 0.75f))
    }

    @Test fun `the button spans its own height`() {
        val b = draw("button", mapOf("button_gradient" to redToBlue))
        val r = button()
        assertTrue("control: the button is far shorter than the old fixed span (${r.height})", r.height in 60f..300f)
        val x = r.left + r.width * 0.2f
        assertNear("near the top", 0.15f, blue(b, x, r, 0.15f))
        assertNear("near the bottom", 0.85f, blue(b, x, r, 0.85f))
    }

    @Test fun `control - a flat button is one colour`() {
        val b = draw("flat", mapOf("button_color" to "#FF0000"))
        val r = button(); val x = r.left + r.width * 0.2f
        assertNear("top", 0f, blue(b, x, r, 0.15f)); assertNear("bottom", 0f, blue(b, x, r, 0.85f))
    }
}
