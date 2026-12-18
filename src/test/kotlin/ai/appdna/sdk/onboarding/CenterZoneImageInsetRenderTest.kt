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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * #3474, the Android half: an `image` (cover, `corner_radius` 16, no bleed) on a step whose blocks are ALL in the
 * CENTER zone, drawn by the REAL onboarding host. The picture is a wide landscape (800 x 100 at a 100 dp height), so a
 * box that filled both dimensions would be 800 wide. Android draws it in the step column with rounded corners (the
 * reported device run showed this); iOS drew it edge to edge and square, and this pins the shape both now share.
 * A top-zone control draws the same. NEGATIVE CONTROL: authored `bleed_sides`, the image IS edge to edge, and the
 * inset assertions must fail for it, or this harness could not tell an inset image from a bled one.
 * mdpi, so one dp is one pixel. All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class CenterZoneImageInsetRenderTest {
    @get:Rule val compose = createComposeRule()

    // A synchronous loader, as ImageFixedWidthFitRenderTest: the real one decodes on a background dispatcher.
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

    private fun picture(): String {
        val f = File.createTempFile("pic", ".png")
        val b = Bitmap.createBitmap(800, 100, Bitmap.Config.ARGB_8888)
        b.eraseColor(0xFFFF00FF.toInt())
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }

    private class Drawn(val minX: Int, val maxX: Int, val minY: Int, val maxY: Int, val width: Int, val cornerIsPicture: Boolean, val leftMidIsPicture: Boolean) {
        val w get() = maxX - minX + 1
        val h get() = maxY - minY + 1
    }

    private fun magenta(p: Int): Boolean {
        val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
        return r > 235 && g < 20 && b > 235
    }

    private fun draw(name: String, zone: String?, bleedSides: Boolean = false): Drawn {
        val image = mutableMapOf<String, Any>("id" to "hero", "type" to "image", "image_url" to picture(), "image_fit" to "cover", "height" to 100, "corner_radius" to 16)
        val text = mutableMapOf<String, Any>("id" to "t", "type" to "text", "text" to "Synthetic caption")
        if (zone != null) { image["zone"] = zone; text["zone"] = zone }
        if (bleedSides) image["field_config"] = mapOf("bleed_sides" to true)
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
            val path = "build/tmp/center-zone-image/$name.png"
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
        val d = Drawn(minX, maxX, minY, maxY, b.width, magenta(b.getPixel(minX + 1, minY + 1)), magenta(b.getPixel(minX + 1, (minY + maxY) / 2)))
        println("[center-zone-image] $name x=${d.minX}..${d.maxX} w=${d.w} h=${d.h} screen=${d.width} corner-is-picture=${d.cornerIsPicture} left-mid-is-picture=${d.leftMidIsPicture}")
        return d
    }

    /** Un-bled cover: inside the step's side inset (a real inset, the same on both sides), column / 8 tall (#3477), corners rounded. */
    private fun assertInsetAndRounded(d: Drawn, label: String) {
        val right = d.width - 1 - d.maxX
        assertTrue("$label: the picture starts at x=${d.minX}, not inside a side inset", d.minX >= 12)
        assertEquals("$label: the side insets differ (left ${d.minX}, right $right)", d.minX.toFloat(), right.toFloat(), 2f)
        // #3477: `height` is a maximum over the picture's ratio, so this 8:1 picture is column / 8 tall, not 100.
        assertEquals("$label: height", d.w / 8f, d.h.toFloat(), 2f)
        assertTrue("$label CONTROL: the picture's own left edge reads as the picture", d.leftMidIsPicture)
        assertFalse("$label: the top-left corner is square (corner_radius 16 not applied)", d.cornerIsPicture)
    }

    @Test fun aCenterZoneCoverImageIsDrawnInTheColumnWithRoundedCorners() = assertInsetAndRounded(draw("center", "center"), "center zone")

    @Test fun control_theSameImageInTheTopZoneIsTheSame() = assertInsetAndRounded(draw("top", null), "top zone")

    @Test fun control_theInsetAssertionFailsForABledImage() {
        val d = draw("center-bleed", "center", bleedSides = true)
        assertEquals("CONTROL: a bled image starts at the screen edge", 0f, d.minX.toFloat(), 2f)
        assertEquals("CONTROL: a bled image spans the screen", d.width.toFloat(), d.w.toFloat(), 2f)
        val failed = try { assertInsetAndRounded(d, "bled"); false } catch (e: AssertionError) { true }
        assertTrue("the inset assertions passed for a bled image: this harness cannot see the defect", failed)
    }
}
