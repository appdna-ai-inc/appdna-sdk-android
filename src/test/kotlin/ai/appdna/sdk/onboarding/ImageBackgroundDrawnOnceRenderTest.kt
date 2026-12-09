package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

/**
 * #2942: a step whose background is an IMAGE is drawn ONCE, full-bleed under the status bar, as iOS and the console draw
 * it. The host used to paint it at the root AND again inside the safe-area content, so the content area carried a second,
 * differently sized copy: a hard seam below the chrome, the picture ~37dp low, and an authored overlay applied twice.
 *
 * The overlay is the instrument: black at 0.5 over the picture. One copy leaves the strip above the chrome (only the root
 * draws there) and the content area the SAME shade; a second copy inside the content darkens the content area to about
 * half of the strip. THE CONTROLS: the overlay is seen at all (the content is darker than the white theme), and a
 * COLOUR step with the same black-0.5 look-alike is uniform too, so the comparison is not passing because nothing at the
 * top is ever drawn. The status-bar shade (#2684) is switched off so it cannot be mistaken for either.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ImageBackgroundDrawnOnceRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun frame(name: String, background: Map<String, Any>): android.graphics.Bitmap {
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "settings" to mapOf("show_progress" to false, "allow_back" to false, "status_bar_scrim" to false),
                "steps" to listOf(
                    mapOf(
                        "id" to "s", "type" to "custom",
                        "layout" to mapOf(
                            "content_blocks" to listOf(mapOf("id" to "t", "type" to "text", "text" to "Body", "zone" to "bottom")),
                            "background" to background,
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
        compose.mainClock.advanceTimeBy(1_000)
        val path = "build/tmp/image-bg-once/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    /** Mean luminance (0-255) of a 20x20 patch at (fx, fy) of the frame. */
    private fun lum(bmp: android.graphics.Bitmap, fx: Float, fy: Float): Double {
        val cx = (bmp.width * fx).toInt(); val cy = (bmp.height * fy).toInt()
        var sum = 0.0; var n = 0
        for (y in cy - 10 until cy + 10) for (x in cx - 10 until cx + 10) {
            val p = bmp.getPixel(x.coerceIn(0, bmp.width - 1), y.coerceIn(0, bmp.height - 1))
            sum += 0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF); n++
        }
        return sum / n
    }

    private val imageBg = mapOf(
        // never loads under Robolectric: the picture is its placeholder, the same in both copies, which is all we need.
        "type" to "image", "image_url" to "https://example.invalid/bg.png", "image_fit" to "cover",
        "overlay" to "#000000", "overlay_opacity" to 0.5,
    )

    @Test fun imageBackgroundIsDrawnOnce_contentAreaMatchesTheStripAboveTheChrome() {
        val bmp = frame("image", imageBg)
        val strip = lum(bmp, 0.12f, 0.005f)   // under the status bar: only the root draws here
        val content = lum(bmp, 0.12f, 0.45f)  // inside the safe-area content
        // the CONTROL: the overlay is drawn at all (a blind or empty frame is white, 255)
        assertTrue("the overlay darkens the picture (strip $strip)", strip < 200.0)
        assertTrue("one copy: the content area is the strip's shade, not a second overlay (strip $strip, content $content)",
            kotlin.math.abs(strip - content) < 6.0)
    }

    // headspace-01: while the picture loads, the step is OPAQUE (the theme's background), so the host app never shows
    // through. Red before: the loading placeholder was a 20% grey veil over nothing, so the frame was see-through.
    @Test fun aLoadingImageBackgroundIsOpaqueThemeBackground() {
        val bmp = frame("loading", mapOf("type" to "image", "image_url" to "https://example.invalid/bg.png"))
        for ((fx, fy) in listOf(0.12f to 0.005f, 0.12f to 0.45f, 0.5f to 0.3f)) {
            val p = bmp.getPixel((bmp.width * fx).toInt(), (bmp.height * fy).toInt())
            assertTrue("opaque at ($fx, $fy): alpha ${(p ushr 24)}", (p ushr 24) == 255)
            assertTrue("the white theme background, no grey veil or spinner at ($fx, $fy): ${Integer.toHexString(p)}", lum(bmp, fx, fy) > 250.0)
        }
    }

    @Test fun control_colourBackgroundIsUniformTopToContent() {
        val bmp = frame("colour", mapOf("type" to "color", "color" to "#808080"))
        val strip = lum(bmp, 0.12f, 0.005f)
        val content = lum(bmp, 0.12f, 0.45f)
        assertTrue("the colour reaches the top edge (strip $strip)", strip < 200.0)
        assertTrue("strip $strip, content $content", kotlin.math.abs(strip - content) < 6.0)
    }
}
