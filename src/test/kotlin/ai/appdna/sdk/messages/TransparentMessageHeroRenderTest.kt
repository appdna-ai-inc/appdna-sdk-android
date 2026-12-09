package ai.appdna.sdk.messages

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A message hero with REAL transparency (a cut-out illustration) is drawn on the message's own background: the
 * modal card's `background_color`, the full-screen page's, and the dark appearance's `dark.background_color` when
 * the phone is dark. The image gate judges a transparent hero on exactly that colour, so the colour a phone draws
 * behind the cut-out must be it, never a placeholder grey or white.
 *
 * The picture is loaded through the real Coil path (a file URL). Its left half is fully transparent and its right
 * half is a solid colour nothing else on the surface uses, so the test can find the picture (proof it loaded) and
 * read the pixels the transparent half covers.
 *
 * NEGATIVE CONTROL: the same surface with an OPAQUE picture whose left half is white (what a hero flattened onto
 * white looks like). The same pixel must then read white, not the card colour: a harness that could not see the
 * picture's left half would pass the positive case for nothing.
 *
 * All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-mdpi")
class TransparentMessageHeroRenderTest {
    @get:Rule val compose = createComposeRule()

    private val marker = 0xFFFF00FF.toInt()
    private val card = "#123456"
    private val darkCard = "#3A0A2A"

    /** 200x100: left half [leftArgb] (transparent by default), right half the marker colour. */
    private fun picture(leftArgb: Int = 0x00000000): String {
        val png = File.createTempFile("hero", ".png")
        val bmp = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        for (y in 0 until 100) for (x in 0 until 200) bmp.setPixel(x, y, if (x < 100) leftArgb else marker)
        bmp.compress(Bitmap.CompressFormat.PNG, 100, png.outputStream())
        return png.toURI().toString()
    }

    private fun message(type: String, imageUrl: String, dark: Boolean = false) = MessageConfigParser.parseSingleMessage(
        mapOf(
            "name" to "synthetic",
            "message_type" to type,
            "content" to buildMap<String, Any> {
                put("title", "A synthetic message title")
                put("body", "Body copy")
                put("cta_text", "Primary action")
                put("image_url", imageUrl)
                put("background_color", card)
                put("text_color", "#FFFFFF")
                if (dark) put("dark", mapOf("background_color" to darkCard))
            },
            "trigger_rules" to mapOf("event" to "e"),
        ),
    ) ?: error("message did not parse")

    private data class Read(val markerLeft: Int, val markerTop: Int, val markerBottom: Int, val beside: Int)

    /** Renders, waits for the picture to load, and reads the pixel 30 px left of the marker half, mid-height. */
    private fun render(type: String, imageUrl: String, isDark: Boolean = false, dark: Boolean = false): Read {
        val config = message(type, imageUrl, dark)
        warm(imageUrl)
        return renderContent { InAppMessageView(config = config, onCTATap = {}, onDismiss = {}, isDark = isDark) }
    }

    /**
     * Loads [url] through the SDK's own image loader first (as the prefetch does on a device), so the hero is in its
     * memory cache and draws on the first frame. Runs the request off the main thread and pumps the paused main looper
     * Coil posts back through (MessageHeroRedirectTest's pattern). Fails if the picture cannot be loaded at all.
     */
    private fun warm(url: String) {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val loader = ai.appdna.sdk.core.AppDNAImageLoader.singleton(ctx)
        val request = coil.request.ImageRequest.Builder(ctx).data(url).allowHardware(false).build()
        val done = java.util.concurrent.CompletableFuture<coil.request.ImageResult>()
        kotlin.concurrent.thread { done.complete(kotlinx.coroutines.runBlocking { loader.execute(request) }) }
        val deadline = System.currentTimeMillis() + 20_000
        while (!done.isDone && System.currentTimeMillis() < deadline) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); Thread.sleep(10) }
        val r = done.get(1, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue("CONTROL: the SDK image loader loads the synthetic picture ($r)", r is coil.request.SuccessResult)
    }

    private var lastLook = "no capture"

    private fun renderContent(content: @androidx.compose.runtime.Composable () -> Unit): Read {
        // The clock advances on its own (a capture waits for idle, which a paused clock never reaches); the image
        // loader's IO is let finish between looks.
        compose.setContent { Box(Modifier.size(412.dp, 915.dp)) { content() } }
        for (i in 0 until 25) {
            compose.mainClock.advanceTimeBy(200)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(100)
            // While the picture loads, a spinner animates and a capture can time out waiting for idle: look again.
            val px = try { compose.onRoot().captureToImage().asAndroidBitmapCompat() } catch (e: androidx.compose.ui.test.ComposeTimeoutException) { lastLook = "capture timed out"; continue }
            lastLook = "captured ${px.width}x${px.height}, centre ${show(px.getPixel(px.width / 2, px.height / 2))}, top ${show(px.getPixel(px.width / 2, px.height / 3))}"
            var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxY = -1
            for (y in 0 until px.height step 2) for (x in 0 until px.width step 2) {
                if (close(px.getPixel(x, y), marker)) { if (x < minX) minX = x; if (y < minY) minY = y; if (y > maxY) maxY = y }
            }
            if (maxY >= 0) {
                // Let the crossfade finish before reading.
                compose.mainClock.advanceTimeBy(1_000)
                val settled = compose.onRoot().captureToImage().asAndroidBitmapCompat()
                val y = (minY + maxY) / 2
                return Read(minX, minY, maxY, settled.getPixel(minX - 30, y))
            }
        }
        fail("the picture never drew: the marker colour was not found (last look: $lastLook)")
        error("unreachable")
    }

    private fun androidx.compose.ui.graphics.ImageBitmap.asAndroidBitmapCompat(): Bitmap {
        val map = toPixelMap()
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) for (x in 0 until width) bmp.setPixel(x, y, map[x, y].toArgb())
        return bmp
    }

    private fun close(a: Int, b: Int, tol: Int = 10): Boolean =
        Math.abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)) <= tol &&
            Math.abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)) <= tol &&
            Math.abs((a and 0xFF) - (b and 0xFF)) <= tol

    private fun hex(c: String) = android.graphics.Color.parseColor(c)
    private fun show(c: Int) = String.format("#%06X", c and 0xFFFFFF)

    @Test
    fun `a transparent hero shows the modal card colour behind it`() {
        val r = render("modal", picture())
        assertTrue("modal: behind the transparent half is ${show(r.beside)}, not the card ${card}", close(r.beside, hex(card)))
    }

    @Test
    fun `a transparent hero shows the full-screen page colour behind it`() {
        val r = render("fullscreen", picture())
        assertTrue("fullscreen: behind the transparent half is ${show(r.beside)}, not the page ${card}", close(r.beside, hex(card)))
    }

    @Test
    fun `in the dark appearance a transparent hero shows the dark card colour`() {
        val r = render("modal", picture(), isDark = true, dark = true)
        assertTrue("dark modal: behind the transparent half is ${show(r.beside)}, not the dark card ${darkCard}", close(r.beside, hex(darkCard)))
    }

    /** An onboarding slot image (an `image` block) on a step that inherits the flow's background. */
    @Test
    fun `a transparent onboarding image shows the step background behind it`() {
        val url = picture()
        warm(url)
        val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "id" to "f", "name" to "f", "version" to 1,
                "settings" to mapOf("background" to mapOf("type" to "color", "color" to "#101820")),
                "steps" to listOf(
                    mapOf(
                        "id" to "s0", "type" to "content",
                        "content_blocks" to listOf(
                            mapOf("id" to "hero", "type" to "image", "image_url" to url, "height" to 200),
                            mapOf("id" to "h", "type" to "heading", "text" to "A synthetic heading", "style" to mapOf("color" to "#FFFFFF")),
                            mapOf("id" to "cta", "type" to "button", "text" to "Continue", "action" to "next", "zone" to "bottom"),
                        ),
                    ),
                    mapOf("id" to "s1", "type" to "content", "content_blocks" to listOf(mapOf("id" to "h1", "type" to "heading", "text" to "End"))),
                ),
            ),
        )
        val r = renderContent {
            ai.appdna.sdk.onboarding.OnboardingFlowHost(
                flow = flow, viewModel = null, delegate = null,
                onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
            )
        }
        assertTrue("onboarding: behind the transparent half is ${show(r.beside)}, not the step background #101820", close(r.beside, hex("#101820")))
    }

    @Test
    fun `negative control - an opaque white-left picture reads white at the same pixel`() {
        val r = render("modal", picture(leftArgb = 0xFFFFFFFF.toInt()))
        assertTrue("control: the harness reads the picture's left half (${show(r.beside)} should be white)", close(r.beside, 0xFFFFFFFF.toInt()))
        assertTrue("control: white is not the card colour", !close(r.beside, hex(card)))
    }
}
