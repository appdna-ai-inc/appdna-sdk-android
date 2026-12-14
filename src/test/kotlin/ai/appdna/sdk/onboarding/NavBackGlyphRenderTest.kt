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
 * arrow-left geometry the console and iOS draw), not as the font's arrow, whose width is the font's own.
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
     * window redraw that never comes under Robolectric NATIVE graphics (`ComposeTimeoutException`).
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

    private data class Ink(val width: Float, val height: Float, val shaft: Float, val arm: Float)

    /** The red ink's box, its thickness up and down near its right end (an arrow's shaft), and its run across at a quarter of its height (a 45 degree arm: thickness x 1.41). */
    private fun ink(): Ink {
        val path = "build/tmp/nav-back-glyph/${shot++}-ink.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val img = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        fun cover(x: Int, y: Int): Float = 1f - ((img.getPixel(x, y) shr 8) and 0xFF) / 255f   // red on white: how much of the pixel is ink
        var l = Int.MAX_VALUE; var r = -1; var t = Int.MAX_VALUE; var b = -1
        for (y in 0 until img.height) for (x in 0 until img.width) if (cover(x, y) > 0.5f) { l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y) }
        val d = 4f
        val shaftX = r - (r - l) / 6
        val quarterY = t + (b - t) / 4
        return Ink((r - l + 1) / d, (b - t + 1) / d, (0 until img.height).map { cover(shaftX, it) }.sum() / d, (0 until img.width).map { cover(it, quarterY) }.sum() / d)
    }

    @Config(sdk = [34], qualifiers = "w390dp-h844dp-xxxhdpi")
    @Test fun `a line thickness is drawn on the arrow and the chevron, and unset keeps both`() {
        val shown = mutableStateOf<Pair<String, Double?>>("\u2190" to null)
        compose.setContent { Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) { NavGlyph(shown.value.first, Color.Red, 24.sp, shown.value.second) } }
        fun at(glyph: String, stroke: Double?): Ink { shown.value = glyph to stroke; compose.waitForIdle(); return ink().also { println("[nav-back-stroke] $glyph $stroke -> $it") } }
        assertEquals("CONTROL: unset, the arrow's shaft is 2 at 24", 2f, at("\u2190", null).shaft, 0.15f)
        val thin = at("\u2190", 1.2)
        assertEquals("the shaft is 1.2 thick", 1.2f, thin.shaft, 0.15f)
        val chevron = at("\u2039", 1.4)
        assertEquals("the chevron is icon_size high", 24f, chevron.height, 0.6f)
        assertEquals("two 45 degree arms: (24 - 1.4) / 2 + 1.4 wide", 12.7f, chevron.width, 0.6f)
        assertEquals("and 1.4 thick", 1.4f * 1.414f, chevron.arm, 0.25f)
        assertEquals("a thicker one", 3f * 1.414f, at("\u2039", 3.0).arm, 0.3f)
        val text = at("\u2039", null)
        assertTrue("CONTROL: unset, the chevron is the font's character, not the drawn one (${text.height})", text.height < 20f)
        assertEquals("the same as a thickness out of range", text, at("\u2039", 9.0))
    }

    /** `icon_width`: the arrow's shaft grows and its head does not; the chevron gets wider arms; neither changes its height. */
    @Config(sdk = [34], qualifiers = "w390dp-h844dp-xxxhdpi")
    @Test fun `a width is drawn apart from the height, and unset is square`() {
        val shown = mutableStateOf(Triple<String, Double?, Double?>("\u2190", null, null))
        compose.setContent { Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) { NavGlyph(shown.value.first, Color.Red, 24.sp, shown.value.second, shown.value.third) } }
        fun at(glyph: String, stroke: Double?, width: Double?): Ink { shown.value = Triple(glyph, stroke, width); compose.waitForIdle(); return ink().also { println("[nav-back-width] $glyph stroke=$stroke width=$width -> $it") } }
        val square = at("\u2190", null, null)
        val same = at("\u2190", null, 24.0)
        assertEquals("CONTROL: a width equal to the size draws the square arrow", square, same)
        val wide = at("\u2190", null, 36.0)
        assertEquals("the ink is 14/24 of the width and the line", 14f / 24f * 36f + 2f, wide.width, 0.5f)
        assertEquals("the height stays", square.height, wide.height, 0.3f)
        assertEquals("the line stays", square.shaft, wide.shaft, 0.1f)
        assertEquals("the head keeps its 45 degrees", square.arm, wide.arm, 0.2f)
        val chevron = at("\u2039", 2.0, null)
        val wider = at("\u2039", 2.0, 34.0)
        assertEquals("(34 - 2) / 2 + 2 wide", 18f, wider.width, 0.6f)
        assertEquals("and as high", chevron.height, wider.height, 0.3f)
        val only = at("\u2039", null, 12.0)
        assertEquals("a width alone draws the chevron icon_size high", 24f, only.height, 0.6f)
        assertEquals("out of range is unset", at("\u2039", null, null), at("\u2039", null, 60.0))
    }
}
