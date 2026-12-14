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
 * `background.image_pin_top`: a step's background picture stays at the top, as wide as the screen and as high as its own shape makes
 * it, over the background's colour, through the REAL flow host. The red 400 x 300 picture ends at three quarters of the screen's
 * width on a short and on a tall phone. THE CONTROL: unset, it fills both. Mirrors iOS `PicturePinTopRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PicturePinTopRenderTest {
    @get:Rule val compose = createComposeRule()

    @org.junit.Before fun syncLoader() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val loader = coil.ImageLoader.Builder(context).dispatcher(kotlinx.coroutines.Dispatchers.Unconfined).allowHardware(false).crossfade(false).build()
        coil.Coil.setImageLoader(loader)
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(ai.appdna.sdk.core.AppDNAImageLoader, loader)
    }
    @org.junit.After fun resetLoader() {
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(ai.appdna.sdk.core.AppDNAImageLoader, null)
        coil.Coil.reset()
    }

    private fun picture(): String {
        val f = File.createTempFile("pic", ".png")
        val b = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFFF0000.toInt()) }
        f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }

    /** The last red row down the middle (1 px = 1 dp), the colour under it, and the screen's size. */
    private class Drawn(val end: Int, val under: Int?, val width: Int, val height: Int)

    private fun draw(name: String, extra: Map<String, Any>): Drawn {
        val bg = mapOf("type" to "image", "image_url" to picture(), "color" to "#0000FF") + extra
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf("settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false, "status_bar_scrim" to false),
            "steps" to listOf(mapOf("id" to "a", "type" to "custom", "layout" to mapOf("background" to bg, "content_blocks" to listOf(mapOf("id" to "t", "type" to "text", "text" to " ")))))))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(flow = flow, viewModel = null, delegate = null, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
            }
        }
        val path = "build/tmp/picture-pin-top/$name.png"
        File(path).parentFile?.mkdirs()
        for (i in 0 until 200) {
            compose.mainClock.advanceTimeBy(64); org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(20)
            compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
            val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
            val x = 5
            val red = (0 until b.height).filter { b.getPixel(x, it) and 0xFFFFFF == 0xFF0000 }
            if (red.size < 50) continue
            return Drawn(red.max() + 1, if (red.max() + 4 < b.height) b.getPixel(x, red.max() + 4) and 0xFFFFFF else null, b.width, b.height).also { println("[pin-top] $name ends ${it.end} of ${it.height}, width ${it.width}, first ${red.min()}") }
        }
        error("the picture never loaded")
    }

    private fun pinned(name: String) {
        val d = draw(name, mapOf("image_pin_top" to true))
        assertEquals("three quarters of the width", d.width * 0.75f, d.end.toFloat(), 1.5f)
        assertEquals("the background's colour under it", 0x0000FF, d.under)
    }
    @Config(qualifiers = "w360dp-h640dp-mdpi") @Test fun `pinned on a short phone`() = pinned("short")
    @Config(qualifiers = "w411dp-h914dp-mdpi") @Test fun `pinned on a tall phone`() = pinned("tall")

    private fun fills(name: String, extra: Map<String, Any>) { val d = draw(name, extra); assertTrue("fills the screen (${d.end} of ${d.height})", d.end >= d.height) }
    @Config(qualifiers = "w360dp-h640dp-mdpi") @Test fun `CONTROL unset fills a short phone`() = fills("unset-short", emptyMap())
    @Config(qualifiers = "w411dp-h914dp-mdpi") @Test fun `CONTROL unset fills a tall phone`() = fills("unset-tall", emptyMap())
    @Config(qualifiers = "w411dp-h914dp-mdpi") @Test fun `CONTROL false is unset`() = fills("false", mapOf("image_pin_top" to false))
}
