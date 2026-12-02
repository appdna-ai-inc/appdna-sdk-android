package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2780 — `field_config.button_underline` underlines a button's label, drawn by the REAL renderer
 * (`ContentBlockRendererView`) and read back from the frame: an underline is one long horizontal run of the label's
 * colour, as wide as the label. THE CONTROL, in the same test: the same button unset has no such run (a label of round
 * glyphs has no long horizontal stroke), so a harness that cannot see an underline fails rather than passes.
 *
 * #2786 parity — a TEXT-variant button draws its `button_icon` here (the console preview now does too).
 * Mirrors iOS `ButtonUnderlineRenderTests` and the console's `button-underline.test.tsx`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ButtonUnderlineRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private fun show(list: List<ContentBlock>) {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/button-underline/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun isRed(c: Int) =
        android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 110 && android.graphics.Color.blue(c) < 110

    /** The longest horizontal run of red pixels in any one row, and how many red pixels there are at all. */
    private fun longestRedRun(f: android.graphics.Bitmap): Pair<Int, Int> {
        var best = 0; var total = 0
        for (y in 0 until f.height) {
            var run = 0
            for (x in 0 until f.width) {
                if (isRed(f.getPixel(x, y))) { run++; total++; if (run > best) best = run } else run = 0
            }
        }
        return best to total
    }

    private fun link(variant: String, fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "b", "type" to "button", "variant" to variant, "text" to "oo oo oo oo", "action" to "next",
        "text_color" to "#FF0000", "bg_color" to "#FFFFFF", "font_size" to 22, "field_config" to fc,
    )

    @Test
    fun anUnderlinedTextButtonDrawsALineUnderItsLabel() {
        show(blocks(link("text", emptyMap())))
        val (control, controlTotal) = longestRedRun(frame())
        assertTrue("harness: the red label is visible", controlTotal > 100)

        show(blocks(link("text", mapOf("button_underline" to true))))
        val (underlined, _) = longestRedRun(frame())
        println("[button-underline] text: control=${control}px underlined=${underlined}px")
        assertTrue("CONTROL: a label of round glyphs has no long horizontal run ($control px)", control < 60)
        assertTrue("underlined: one run spans the label (> 3x the control; $underlined vs $control px)", underlined > control * 3)
    }

    @Test
    fun anUnderlinedFilledButtonUnderlinesItsLabelToo() {
        val filled = { fc: Map<String, Any> -> link("primary", fc) + mapOf("bg_color" to "#FFFFFF", "text_color" to "#FF0000") }
        show(blocks(filled(emptyMap())))
        val (control, _) = longestRedRun(frame())
        show(blocks(filled(mapOf("button_underline" to true))))
        val (underlined, _) = longestRedRun(frame())
        println("[button-underline] primary: control=${control}px underlined=${underlined}px")
        assertTrue("underlined: $underlined vs control $control", underlined > control * 3)
    }

    @Test
    fun aTextButtonDrawsItsLibraryIcon() {
        show(blocks(link("text", emptyMap())))
        assertEquals("CONTROL: no icon authored, none drawn", 0,
            compose.onAllNodesWithTag("appdna_button_icon_b", useUnmergedTree = true).fetchSemanticsNodes().size)
        show(blocks(link("text", mapOf("button_icon" to mapOf("library" to "lucide", "name" to "info", "size" to 16)))))
        assertEquals("a text button draws its button_icon (#2786 parity)", 1,
            compose.onAllNodesWithTag("appdna_button_icon_b", useUnmergedTree = true).fetchSemanticsNodes().size)
    }
}
