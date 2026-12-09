package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A stacked select option authored `text_alignment: center` whose title wraps centres EVERY line, as the console draws
 * it. Before, the column centred the title's box, but a wrapped title fills the column, so its lines kept the Text's
 * start alignment: the shorter last line began at the left edge of the card.
 *
 * Read off a real render of `ContentBlockRendererView` (black text on a white card): the ink rows of the title, line by
 * line. Centred: the shorter last line starts well to the right of the first line. THE CONTROL: the same option
 * start-aligned keeps both lines starting at the same x, so the reader can tell the two apart.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class WrappedOptionLabelAlignTest {
    @get:Rule val rule = createComposeRule()
    private var shot = 0
    @Before fun record() { System.setProperty("roborazzi.test.record", "true") }
    @After fun clear() { System.clearProperty("roborazzi.test.record") }

    private val label = "Yes, I would like to try a much longer answer that wraps to a short last line."

    /** (left ink x of the first line, left ink x of the last line, line count), in px. */
    private fun lines(alignment: String): Triple<Int, Int, Int> {
        val block = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "question", "content_blocks" to listOf(buildMap<String, Any> {
            put("id", "sel"); put("type", "input_select"); put("field_id", "pick")
            put("field_config", mapOf("display_style" to "stacked", "text_alignment" to alignment, "title_font_size" to 16,
                "bg_color" to "#FFFFFF", "text_color" to "#000000", "border_color" to "#FFFFFF", "option_height" to 80))
            put("field_options", listOf(mapOf("id" to "a", "label" to label)))
        })))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
        rule.setContent { Box(Modifier.width(300.dp).background(Color.White)) { ContentBlockRendererView(blocks = listOf(block), onAction = {}, toggleValues = mutableMapOf()) } }
        rule.waitForIdle()
        val path = "build/tmp/wrapped-option/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        rule.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        fun ink(x: Int, y: Int): Boolean { val p = bmp.getPixel(x, y); return ((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF) < 200 }
        // ink bands (text lines): rows with dark pixels, away from the card's radio on the right
        val xMax = (bmp.width * 0.8).toInt()
        val bands = mutableListOf<IntRange>(); var start = -1
        for (y in 0 until bmp.height) {
            val has = (0 until xMax).any { ink(it, y) }
            if (has && start < 0) start = y
            if (!has && start >= 0) { if (y - start >= 8) bands.add(start until y); start = -1 }
        }
        val lefts = bands.map { b -> b.minOf { y -> (0 until xMax).firstOrNull { ink(it, y) } ?: Int.MAX_VALUE } }
        return Triple(lefts.firstOrNull() ?: -1, lefts.lastOrNull() ?: -1, bands.size)
    }

    @Test fun aCentredOptionCentresEveryLine() {
        val (first, last, n) = lines("center")
        println("[g10a2] center: lines=$n first-left=$first last-left=$last")
        assertTrue("the title did not wrap ($n lines)", n >= 2)
        assertTrue("the last line is not centred (starts at $last, first line at $first)", last > first + 40)
    }

    @Test fun controlAStartOptionKeepsItsLinesAtTheStart() {
        val (first, last, n) = lines("left")
        println("[g10a2] left: lines=$n first-left=$first last-left=$last")
        assertTrue("control: the title did not wrap ($n lines)", n >= 2)
        assertTrue("control: start-aligned lines do not share a start ($first vs $last)", kotlin.math.abs(last - first) <= 6)
    }
}
