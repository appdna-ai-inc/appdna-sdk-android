package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A paywall whose page background is an IMAGE is never see-through. The paywall's window is translucent, so whatever
 * the page does not paint is the screen that opened it, drawn under the paywall's own text. While the picture was still
 * loading (or after its fetch failed) the page painted only a 20% grey veil and a spinner, and the previous screen
 * showed through.
 *
 * Read off a real render of [PaywallScreen], with the SDK's own image loader answered by a local interceptor:
 *  - PENDING: the fetch never completes;
 *  - FAILED: the fetch throws;
 *  - LOADED (the CONTROL): a solid green picture, so the harness is shown to see the picture, and the opaque base is
 *    shown not to cover it.
 * The same for a video page whose poster is still loading (iOS draws black under its video too).
 *
 * NEGATIVE CONTROL: without the opaque base in `PaywallBackground`, the pending, failed and poster cases come out with
 * alpha ~51 (the grey veil over nothing) and fail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class PaywallImagePageOpaqueBaseRenderTest {
    @get:Rule val compose = createComposeRule()

    private val pendingUrl = "https://img.test/never-arrives.png"
    private val failingUrl = "https://img.test/fails.png"
    private val loadedUrl = "https://img.test/green.png"
    private lateinit var png: File

    @Before fun setUp() {
        png = File.createTempFile("green", ".png")
        val bmp = android.graphics.Bitmap.createBitmap(100, 200, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.GREEN)
        png.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val local = object : coil.intercept.Interceptor {
            override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
                when (chain.request.data) {
                    pendingUrl -> kotlinx.coroutines.awaitCancellation()
                    failingUrl -> throw java.io.IOException("synthetic fetch failure")
                    loadedUrl -> chain.proceed(chain.request.newBuilder().data(png).crossfade(false).allowHardware(false).build())
                    else -> chain.proceed(chain.request)
                }
        }
        val loader = coil.ImageLoader.Builder(context).components { add(local) }.dispatcher(kotlinx.coroutines.Dispatchers.Unconfined).build()
        coil.Coil.setImageLoader(loader)
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, loader)
    }

    @After fun tearDown() {
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, null)
        coil.Coil.reset()
    }

    private fun paywall(background: Map<String, Any>): PaywallConfig = PaywallConfigParser.parseSinglePaywall(
        "pw_img_base",
        mapOf(
            "id" to "pw_img_base", "name" to "Synthetic image page",
            "layout" to mapOf("type" to "stack", "background" to background),
            "sections" to emptyList<Any>(),
            "plans" to emptyList<Any>(),
        ),
    ) ?: error("paywall did not parse")

    /** The drawn page's ARGB at points given as fractions of the frame (away from the close button). */
    private fun frame(name: String, background: Map<String, Any>): List<Int> {
        compose.setContent { PaywallScreen(config = paywall(background), onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/paywall-image-page-base/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        return listOf(0.5 to 0.5, 0.1 to 0.3, 0.9 to 0.7, 0.5 to 0.95).map { (fx, fy) ->
            bmp.getPixel((fx * (bmp.width - 1)).toInt(), (fy * (bmp.height - 1)).toInt())
        }
    }

    private fun hex(p: Int) = String.format("#%08X", p)

    private fun assertOpaqueBlack(case: String, pixels: List<Int>) {
        println("[paywall-image-base] $case ${pixels.map(::hex)}")
        for (p in pixels) {
            assertTrue("$case: opaque, nothing behind shows through: ${hex(p)}", (p ushr 24) == 255)
            assertTrue("$case: the black base (iOS's placeholder), no grey veil or spinner: ${hex(p)}", (p and 0xFFFFFF) == 0)
        }
    }

    @Test fun `an image page is opaque while its picture is still loading`() =
        assertOpaqueBlack("pending", frame("pending", mapOf("type" to "image", "image_url" to pendingUrl)))

    @Test fun `an image page is opaque when its picture fails to load`() =
        assertOpaqueBlack("failed", frame("failed", mapOf("type" to "image", "image_url" to failingUrl, "image_fit" to "contain")))

    /** The poster keeps its own loading look (a faint veil) over the black base: opaque and dark, not see-through. */
    @Test fun `a video page whose poster is still loading is opaque`() {
        val pixels = frame("video-poster", mapOf("type" to "video", "video_poster_url" to pendingUrl))
        println("[paywall-image-base] video-poster ${pixels.map(::hex)}")
        for (p in pixels) {
            assertTrue("video-poster: opaque, nothing behind shows through: ${hex(p)}", (p ushr 24) == 255)
            assertTrue("video-poster: dark, the black base under the poster's veil: ${hex(p)}",
                android.graphics.Color.red(p) < 48 && android.graphics.Color.green(p) < 48 && android.graphics.Color.blue(p) < 48)
        }
    }

    /** CONTROL: the harness sees a picture that did arrive, and the base does not cover it. */
    @Test fun `a loaded picture is drawn over the base`() {
        val pixels = frame("loaded", mapOf("type" to "image", "image_url" to loadedUrl))
        println("[paywall-image-base] loaded ${pixels.map(::hex)}")
        for (p in pixels) {
            assertTrue("the picture is drawn: ${hex(p)}", (p ushr 24) == 255 &&
                android.graphics.Color.green(p) > 200 && android.graphics.Color.red(p) < 40 && android.graphics.Color.blue(p) < 40)
        }
    }
}
