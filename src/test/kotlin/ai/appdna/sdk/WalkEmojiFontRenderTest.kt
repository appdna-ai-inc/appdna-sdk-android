package ai.appdna.sdk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The render HOST's emoji font, not the SDK's. Robolectric ships NotoColorEmoji v2.018 (2019, Emoji 12), so a walk frame
 * drew a plant emoji (U+1FAB4, Emoji 13.0) as tofu and a ZWJ face (U+1F62E U+200D U+1F4A8, Emoji 13.1) as two glyphs.
 * Android 14 ships Emoji 15, so no device does that. `-PwalkEmojiFont=<ttf>` (build.gradle.kts) puts a current emoji
 * font in Robolectric's font set, and this test proves that the frames then draw what a device draws.
 *
 * It runs only with that property, because without it the host font is the 2019 one and these assertions fail. That
 * failure is the red control: `APPDNA_EMOJI_RED_CONTROL=1` runs it without the property, and it goes red.
 * THE CONTROL: a single Emoji 1.0 face draws in colour with either font, so this harness can see an emoji at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class WalkEmojiFontRenderTest {
    @get:Rule val compose = createComposeRule()

    private val single = "😮" // U+1F62E face with open mouth (Emoji 1.0)
    private val zwj = "😮‍💨" // U+1F62E ZWJ U+1F4A8: face exhaling (Emoji 13.1), one glyph
    private val plant = "🪴" // U+1FAB4 potted plant (Emoji 13.0)

    private fun runs() = assumeTrue(
        "needs -PwalkEmojiFont (or APPDNA_EMOJI_RED_CONTROL=1 to see the host font fail)",
        System.getProperty("appdna.walkEmojiFont") != null || System.getenv("APPDNA_EMOJI_RED_CONTROL") == "1",
    )

    private class Drawn(val bmp: android.graphics.Bitmap, val bounds: Map<String, android.graphics.Rect>)

    /** Draws each string on its own white row, then reads the frame Roborazzi captured and each row's bounds in px. */
    private fun draw(vararg rows: Pair<String, String>): Drawn {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Column(Modifier.background(Color.White).padding(16.dp)) {
                rows.forEach { (tag, s) -> Text(s, fontSize = 40.sp, modifier = Modifier.testTag(tag).padding(vertical = 8.dp)) }
            }
        }
        compose.mainClock.advanceTimeBy(100)
        val path = "build/tmp/walk-emoji/${rows.joinToString("_") { it.first }}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val bounds = rows.associate { (tag, _) ->
            val r = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            tag to android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
        }
        return Drawn(bmp, bounds)
    }

    /** Pixels in [r] that are clearly coloured (not white, grey or black): an emoji glyph, not tofu or text. */
    private fun colourPixels(bmp: android.graphics.Bitmap, r: android.graphics.Rect): Int {
        var n = 0
        for (y in r.top.coerceAtLeast(0) until r.bottom.coerceAtMost(bmp.height)) for (x in r.left.coerceAtLeast(0) until r.right.coerceAtMost(bmp.width)) {
            val p = bmp.getPixel(x, y)
            val rr = (p shr 16) and 0xFF; val gg = (p shr 8) and 0xFF; val bb = p and 0xFF
            if (maxOf(rr, gg, bb) - minOf(rr, gg, bb) > 60) n++
        }
        return n
    }

    /** Ink width in px: columns in [r] holding any non-white pixel. */
    private fun inkWidth(bmp: android.graphics.Bitmap, r: android.graphics.Rect): Int {
        val cols = (r.left.coerceAtLeast(0) until r.right.coerceAtMost(bmp.width)).filter { x ->
            (r.top.coerceAtLeast(0) until r.bottom.coerceAtMost(bmp.height)).any { y -> (bmp.getPixel(x, y) and 0xFFFFFF) != 0xFFFFFF }
        }
        return if (cols.isEmpty()) 0 else cols.last() - cols.first() + 1
    }

    @Test fun control_aSingleEmoji1FaceDrawsInColour() {
        runs()
        val d = draw("one" to single)
        val c = colourPixels(d.bmp, d.bounds.getValue("one"))
        assertTrue("an Emoji 1.0 face draws in colour, so this harness sees emoji ($c coloured px)", c > 500)
    }

    @Test fun aZwjSequenceDrawsAsOneGlyphNotItsParts() {
        runs()
        val d = draw("one" to single, "zwj" to zwj)
        val one = inkWidth(d.bmp, d.bounds.getValue("one"))
        val joined = inkWidth(d.bmp, d.bounds.getValue("zwj"))
        println("[walk-emoji] single ink ${one}px, zwj ink ${joined}px, font ${System.getProperty("appdna.walkEmojiFont")}")
        assertTrue("one emoji wide ($one px) is the control", one > 40)
        assertTrue("the ZWJ face is one glyph wide, not two ($joined px vs one emoji $one px)", joined < one * 1.4)
    }

    @Test fun anEmoji13PlantDrawsInColourNotAsTofu() {
        runs()
        val d = draw("plant" to plant)
        val c = colourPixels(d.bmp, d.bounds.getValue("plant"))
        println("[walk-emoji] plant coloured px $c")
        assertTrue("the potted plant draws as a colour glyph, not a tofu box ($c coloured px)", c > 500)
    }
}
