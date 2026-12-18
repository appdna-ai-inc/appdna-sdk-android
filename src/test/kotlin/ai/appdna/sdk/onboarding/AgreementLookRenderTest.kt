package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * an agreement's `checkbox_corner_radius` and `agreement_font_size`, by the REAL renderer. The box is outlined
 * magenta (`checkbox_border_color`) on white, so a square corner puts magenta in the box's very corner and a rounded one
 * leaves it white. RED before: every box was clipped to a 6dp corner and every consent drawn at 13sp whatever was
 * authored, so the square-corner case read white and the 20sp copy was as tall as the 13sp copy. THE CONTROL (same
 * file): unset keeps the rounded corner, which is also what proves the reader can see a corner that is NOT square.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class AgreementLookRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private var frame = 0

    /** The authored keys on screen; a test that reads two looks swaps them here (a compose rule takes one setContent). */
    private val shown = androidx.compose.runtime.mutableStateOf<Map<String, Any>?>(null)

    private fun blocks(fc: Map<String, Any>) = OnboardingConfigParser.parseStepForTest(
        mapOf(
            "id" to "s", "type" to "custom",
            "content_blocks" to listOf(
                mapOf(
                    "id" to "ag", "type" to "agreement", "field_id" to "consent",
                    "field_config" to mapOf(
                        "consents" to listOf(mapOf("id" to "news", "text" to "Send me news", "required" to false)),
                        "checkbox_border_color" to "#FF00FF", "text_color" to "#000000",
                    ) + fc,
                ),
            ),
        ),
    )?.config?.content_blocks ?: error("blocks did not parse")

    private fun show(fc: Map<String, Any>) {
        val first = shown.value == null
        shown.value = fc
        if (first) compose.setContent {
            val current = shown.value ?: emptyMap()
            androidx.compose.runtime.key(current) {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        ContentBlockRendererView(blocks = blocks(current), onAction = {}, toggleValues = mutableMapOf())
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Whether the pixel one in from the box's top-left corner is the magenta outline. */
    private fun cornerIsOutlined(): Boolean {
        val box = compose.onNodeWithTag("agreement.consent.news", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val path = "build/tmp/agreement-look/frame-${frame++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        val c = bmp.getPixel(box.left.toInt() + 1, box.top.toInt() + 1)
        return android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) > 180
    }

    private fun copyHeight(): Float =
        compose.onNodeWithText("Send me news", useUnmergedTree = true).getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }

    /** The checkbox's side in dp: the tagged box's bounds. */
    private fun boxSide(): Float =
        compose.onNodeWithTag("agreement.consent.news", useUnmergedTree = true).getUnclippedBoundsInRoot().let { (it.right - it.left).value }

    @Test fun anAuthoredCheckboxSizeDrawsTheBoxAtThatSide() {
        show(emptyMap())
        val unset = boxSide()
        show(mapOf("checkbox_size" to 32))
        val big = boxSide()
        println("[agreement] box side unset $unset dp, authored 32 -> $big dp")
        assertEquals("control: the 22dp box", 22f, unset, 0.5f)
        assertEquals("an authored 32dp box", 32f, big, 0.5f)
    }

    @Test fun aSquareCornerIsDrawnSquare() {
        show(mapOf("checkbox_corner_radius" to 0))
        assertTrue("the box's corner pixel is the outline", cornerIsOutlined())
    }

    @Test fun theControlUnsetKeepsTheRoundedCorner() {
        show(emptyMap())
        assertTrue("the box's corner pixel is cut away by the 6dp corner", !cornerIsOutlined())
    }

    @Test fun anAuthoredTextSizeDrawsTheCopyAtThatSize() {
        show(emptyMap())
        val unset = copyHeight()
        show(mapOf("agreement_font_size" to 20))
        val big = copyHeight()
        // One line of copy: its height scales with the font size (20 / 13 ≈ 1.54).
        assertEquals(20f / 13f, big / unset, 0.12f)
    }
}
