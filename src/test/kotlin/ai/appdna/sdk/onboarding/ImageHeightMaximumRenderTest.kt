package ai.appdna.sdk.onboarding

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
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
 * #3477 (owner, 17 Dec: an image block's `height` is a MAXIMUM that keeps the picture's proportions), drawn by the REAL
 * onboarding host in the default TOP zone and in a step whose blocks are all in the CENTER zone. Each picture is one
 * solid colour, so its drawn box is read off the pixels.
 *
 *  - an 8:1 banner (800 x 100) at `height` 100: the column's width and column / 8 tall (Android drew it 100 tall and
 *    cropped, iOS and the console column / 8);
 *  - the same banner drawn `fill` (stretched): the same box;
 *  - a 3:2 photo (600 x 400) at `height` 200: it would be column / 1.5 (> 200) tall, so it stops at 200 at the
 *    column's width (cover crops).
 *
 * NEGATIVE CONTROL: the banner with a px `element_width` and a `height` is a FIXED box (`ImageBlockBox`), `height` tall,
 * and the kept-ratio assertion must fail for it, or this harness could not tell a kept ratio from a filled height.
 * mdpi, so one dp is one pixel. All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class ImageHeightMaximumRenderTest {
    @get:Rule val compose = createComposeRule()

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

    private fun picture(w: Int, h: Int): String {
        val f = File.createTempFile("pic", ".png")
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        b.eraseColor(0xFFFF00FF.toInt())
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }

    private class Drawn(val w: Int, val h: Int, val column: Int)

    private fun magenta(p: Int): Boolean {
        val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
        return r > 235 && g < 20 && b > 235
    }

    private fun draw(name: String, pw: Int, ph: Int, zone: String?, fit: String = "cover", height: Int, elementWidth: String? = null): Drawn {
        val image = mutableMapOf<String, Any>("id" to "hero", "type" to "image", "image_url" to picture(pw, ph), "image_fit" to fit, "height" to height)
        if (elementWidth != null) image["element_width"] = elementWidth
        val text = mutableMapOf<String, Any>("id" to "t", "type" to "text", "text" to "Synthetic caption")
        if (zone != null) { image["zone"] = zone; text["zone"] = zone }
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "settings" to mapOf("show_progress" to false, "allow_back" to false),
                "steps" to listOf(
                    mapOf(
                        "id" to "s", "type" to "custom",
                        "layout" to mapOf(
                            "content_blocks" to listOf(image, text),
                            "background" to mapOf("type" to "color", "color" to "#FFFFFF"),
                        ),
                    ),
                ),
            ),
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(
                    flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                    onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            }
        }
        fun frame(): Bitmap {
            val path = "build/tmp/image-height-max/$name.png"
            File(path).parentFile?.mkdirs()
            compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        }
        var bmp: Bitmap? = null
        for (i in 0 until 120) {
            compose.mainClock.advanceTimeBy(64)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
            val b = frame()
            var any = 0
            for (y in 0 until b.height step 4) for (x in 0 until b.width step 4) if (magenta(b.getPixel(x, y))) any++
            if (any > 50) { repeat(20) { compose.mainClock.advanceTimeBy(64); org.robolectric.shadows.ShadowLooper.idleMainLooper() }; bmp = frame(); break }
        }
        val b = bmp ?: error("the picture never loaded")
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in 0 until b.height) for (x in 0 until b.width) if (magenta(b.getPixel(x, y))) {
            if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
        }
        // The step column: the side inset is the same on both sides (CenterZoneImageInsetRenderTest pins it).
        val column = b.width - 2 * minX
        val d = Drawn(maxX - minX + 1, maxY - minY + 1, column)
        println("[image-height-max] $name x=$minX..$maxX w=${d.w} h=${d.h} column=$column")
        return d
    }

    private fun assertBox(d: Drawn, width: Float, height: Float, label: String) {
        assertEquals("$label: width", width, d.w.toFloat(), 2f)
        assertEquals("$label: height", height, d.h.toFloat(), 2f)
    }

    @Test fun aWideBannerKeepsItsRatioInTheTopZone() {
        val d = draw("banner-top", 800, 100, null, height = 100)
        assertBox(d, d.column.toFloat(), d.column / 8f, "banner, top zone")
    }

    @Test fun aWideBannerKeepsItsRatioInTheCenterZone() {
        val d = draw("banner-center", 800, 100, "center", height = 100)
        assertBox(d, d.column.toFloat(), d.column / 8f, "banner, center zone")
    }

    @Test fun aStretchedBannerKeepsItsRatioToo() {
        val d = draw("banner-fill", 800, 100, null, fit = "fill", height = 100)
        assertBox(d, d.column.toFloat(), d.column / 8f, "fill banner")
    }

    @Test fun aPhotoStopsAtItsHeightAndFillsTheColumnInTheTopZone() {
        val top = draw("photo-top", 600, 400, null, height = 200)
        assertBox(top, top.column.toFloat(), 200f, "photo, top zone")
    }

    @Test fun aPhotoStopsAtItsHeightAndFillsTheColumnInTheCenterZone() {
        val center = draw("photo-center", 600, 400, "center", height = 200)
        assertBox(center, center.column.toFloat(), 200f, "photo, center zone")
    }

    @Test fun control_theRatioAssertionFailsForAFixedBox() {
        val d = draw("banner-fixed", 800, 100, "center", height = 100, elementWidth = "300px")
        assertEquals("CONTROL: a fixed box is its authored height", 100f, d.h.toFloat(), 2f)
        val failed = try { assertBox(d, 300f, 300f / 8f, "fixed box"); false } catch (e: AssertionError) { true }
        assertTrue("the kept-ratio assertion passed for a fixed box: this harness cannot see a filled height", failed)
    }
}
