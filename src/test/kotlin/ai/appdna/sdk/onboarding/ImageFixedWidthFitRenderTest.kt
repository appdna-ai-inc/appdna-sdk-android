package ai.appdna.sdk.onboarding

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import java.io.File

/**
 * An onboarding `image` at a fixed width draws its authored `image_fit` and `height`, by the REAL renderer and the real
 * image loader, as iOS and the console do. The picture is 200 x 100: a green left quarter, a magenta middle half, a
 * blue right quarter. Contained in a square it is half as tall; covering, its sides are cut off (all magenta);
 * stretched, it keeps all three. Android contained every fixed-width image and capped a 32-40 wide one at a square.
 * Controls: an unset fit, `contain`, and the 32 dp floor under which a small icon is never drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h400dp-mdpi")
class ImageFixedWidthFitRenderTest {
    @get:Rule val compose = createComposeRule()

    // A synchronous loader (as ImageTileSizeRenderTest): the real one decodes on a background dispatcher, which on a
    // loaded machine missed the draw loop's ~4 s budget ("the picture never loaded").
    @org.junit.Before fun syncLoader() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val loader = coil.ImageLoader.Builder(context).dispatcher(kotlinx.coroutines.Dispatchers.Unconfined).allowHardware(false).crossfade(false).build()
        coil.Coil.setImageLoader(loader)
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, loader)
    }

    @org.junit.After fun resetLoader() {
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, null)
        coil.Coil.reset()
    }

    private fun picture(w: Int = 200, h: Int = 100): String {
        val f = File.createTempFile("pic", ".png")
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) b.setPixel(x, y, if (x < w / 4) 0xFF00FF00.toInt() else if (x < w * 3 / 4) 0xFFFF00FF.toInt() else 0xFF0000FF.toInt())
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }

    private class Drawn(val w: Int, val h: Int, val first: Int, val last: Int)

    /** The scaled picture is filtered at its edges, so an edge pixel is its colour within a few levels per channel. */
    private fun assertColour(expected: Int, actual: Int) {
        val near = listOf(16, 8, 0).all { sh -> kotlin.math.abs(((expected shr sh) and 255) - ((actual shr sh) and 255)) <= 24 }
        assertTrue("expected #%06X, was #%06X".format(expected and 0xFFFFFF, actual and 0xFFFFFF), near)
    }

    /** The coloured box on white: its size, and the colours at its left and right edges. */
    private fun draw(name: String, extra: Map<String, Any>, inRow: Boolean = false, url: String = picture()): Drawn {
        val img = mapOf("id" to "i", "type" to "image", "image_url" to url) + extra
        val blocks = if (!inRow) listOf(img) else listOf(mapOf("id" to "r", "type" to "row", "row_child_fill" to false, "align_items" to "top",
            "stack_children" to listOf(img, mapOf("id" to "t", "type" to "text", "text" to " "))))
        val list = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to blocks))?.config?.content_blocks ?: error("no blocks")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme { Box(Modifier.fillMaxSize().background(Color.White)) { ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf()) } }
        }
        fun frame(): Bitmap {
            val path = "build/tmp/image-fixed-fit/$name.png"
            File(path).parentFile?.mkdirs()
            compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        }
        fun strong(p: Int): Boolean { val c = intArrayOf((p shr 16) and 255, (p shr 8) and 255, p and 255); return c.max() > 235 && c.min() < 20 }
        var bmp: Bitmap? = null
        for (i in 0 until 200) {
            compose.mainClock.advanceTimeBy(64)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
            val b = frame()
            var any = 0
            for (y in 0 until 120) for (x in 0 until b.width) if (strong(b.getPixel(x, y))) any++
            if (any > 50) { repeat(15) { compose.mainClock.advanceTimeBy(64); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; bmp = frame(); break }
        }
        val b = bmp ?: error("the picture never loaded")
        val xs = mutableListOf<Int>(); val ys = mutableListOf<Int>()
        for (y in 0 until b.height) for (x in 0 until b.width) if (strong(b.getPixel(x, y))) { xs += x; ys += y }
        val midY = (ys.min() + ys.max()) / 2
        println("[image-fixed-fit] $name ${xs.max() - xs.min() + 1}x${ys.max() - ys.min() + 1}")
        return Drawn(xs.max() - xs.min() + 1, ys.max() - ys.min() + 1, b.getPixel(xs.min() + 2, midY), b.getPixel(xs.max() - 2, midY))
    }

    private val green = 0xFF00FF00.toInt(); private val magenta = 0xFFFF00FF.toInt(); private val blue = 0xFF0000FF.toInt()
    private val box = mapOf("element_width" to "100px", "height" to 100)
    private fun size(d: Drawn, w: Int, h: Int) { assertEquals("width", w.toFloat(), d.w.toFloat(), 1f); assertEquals("height", h.toFloat(), d.h.toFloat(), 1f) }

    @Test fun coverFillsTheBoxAndCutsTheSides() { val d = draw("cover", box + mapOf("image_fit" to "cover")); size(d, 100, 100); assertColour(magenta, d.first); assertColour(magenta, d.last) }
    @Test fun fillStretchesToTheBox() { val d = draw("fill", box + mapOf("image_fit" to "fill")); size(d, 100, 100); assertColour(green, d.first); assertColour(blue, d.last) }
    @Test fun aBareNumberWidthIsTheSame() = size(draw("bare", mapOf("element_width" to "100", "height" to 100, "image_fit" to "cover")), 100, 100)
    @Test fun coverInARow() { val d = draw("row", box + mapOf("image_fit" to "cover"), inRow = true); size(d, 100, 100); assertColour(magenta, d.first) }
    @Test fun coverUnderAScrim() = size(draw("scrim", box + mapOf("image_fit" to "cover", "field_config" to mapOf("overlay_gradient" to mapOf("type" to "linear", "angle" to 180,
        "stops" to listOf(mapOf("color" to "#00000000", "position" to 0), mapOf("color" to "#00000000", "position" to 100)))))), 100, 100)
    @Test fun aSmallConnectorKeepsItsAuthoredHeight() = size(draw("connector", mapOf("element_width" to "40", "height" to 23, "image_fit" to "fill")), 40, 23)
    @Test fun aSmallConnectorInARowKeepsItsAuthoredHeight() = size(draw("connector-row", mapOf("element_width" to "40", "height" to 23, "image_fit" to "fill"), inRow = true), 40, 23)

    @Test fun control_containIsHalfAsTall() { val d = draw("contain", box + mapOf("image_fit" to "contain")); size(d, 100, 50); assertColour(green, d.first) }
    // A fixed width WITH a height is a fixed box drawn `image_fit ?? cover`, as iOS and the console draw it; unset covers.
    @Test fun control_anUnsetFitInAFixedBoxCovers() { val d = draw("unset", box); size(d, 100, 100); assertColour(magenta, d.first) }
    @Test fun control_anUnsetFitInAFixedBoxInARowCovers() = size(draw("unset-row", box, inRow = true), 100, 100)
    @Test fun control_aSmallIconKeepsThe32Floor() = size(draw("floor", mapOf("element_width" to "15px", "height" to 15), inRow = true, url = picture(100, 100)), 32, 32)
    @Test fun control_aSmallContainedIconKeepsThe32Floor() = size(draw("floor-contain", mapOf("element_width" to "24", "height" to 24, "image_fit" to "contain"), inRow = true, url = picture(100, 100)), 32, 32)
    @Test fun control_aSquare40IconIsUnchanged() = size(draw("forty", mapOf("element_width" to "40", "height" to 40), inRow = true, url = picture(100, 100)), 40, 40)
    @Test fun control_a36IconWithNoHeightIsUnchanged() = size(draw("thirty-six", mapOf("element_width" to "36"), inRow = true, url = picture(100, 100)), 36, 36)
    @Test fun control_fullWidthIsUnchanged() { val d = draw("full", mapOf("height" to 100, "image_fit" to "contain")); assertTrue("${d.w}x${d.h}", d.h in 99..101) }
}
