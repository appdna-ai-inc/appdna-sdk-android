package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * flows10 v10 — an authored back glyph `←` at 26 sp is drawn as a vector arrow 26 dp wide (`NavBackArrow`, the lucide
 * arrow-left geometry the console and iOS draw), not as the font's arrow, which is about half that wide.
 * THE CONTROL, in the same test: the same character drawn as plain text, the way `NavGlyph` drew it before, measures
 * narrow — so the harness can tell the two apart. Mirrors iOS `NavBackGlyphRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class NavBackGlyphRenderTest {
    @get:Rule val compose = createComposeRule()

    private val plainText = mutableStateOf(false)

    private var shot = 0

    /**
     * The width (dp) of the red pixels drawn. xhdpi: 2 px per dp. Read from a Roborazzi frame: `captureToImage` waits on a
     * window redraw that never comes under Robolectric NATIVE graphics (`ComposeTimeoutException`, as in #2846).
     */
    private fun redWidthDp(): Float {
        val path = "build/tmp/nav-back-glyph/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val img = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var minX = Int.MAX_VALUE; var maxX = -1
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val p = img.getPixel(x, y)
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            if (r > 180 && g < 110 && b < 110) { if (x < minX) minX = x; if (x > maxX) maxX = x }
        }
        assertTrue("red pixels were drawn", maxX >= 0)
        return (maxX - minX + 1) / 2f
    }

    @Test fun `an authored left arrow draws a vector arrow icon_size wide, where the text arrow was narrow`() {
        compose.setContent {
            Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                Column {
                    if (plainText.value) Text("←", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = Color.Red)
                    else NavGlyph("←", Color.Red, 26.sp)
                }
            }
        }
        compose.waitForIdle()
        assertEquals("the arrow is the vector one", 1, compose.onAllNodesWithTag("onboarding.nav.back_arrow").fetchSemanticsNodes().size)
        val vector = redWidthDp()
        plainText.value = true
        compose.waitForIdle()
        val text = redWidthDp()
        println("[nav-back-glyph] vector=${vector}dp text=${text}dp")
        assertTrue("the vector arrow spans most of its 26 dp box (shaft 5..19 on 24 + caps): $vector", vector >= 15f)
        assertTrue("CONTROL: the text arrow is narrower than the vector one ($text vs $vector)", text < vector)
        assertTrue("any other glyph stays text", NavBackGlyph.resolve("Back") == "text")
    }
}
