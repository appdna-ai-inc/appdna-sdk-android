package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * An image block authored as a round TILE: `element_width` 120px, `height` 120, a 48 top margin, block_style padding 16,
 * a 60 radius and a fill, a LANDSCAPE photo (2:1) and no `image_fit`. The console draws the picture as a fixed 120-high
 * box, cover-cropped, so the tile is 120 + 2 x 16 tall. Rendered through the real `ContentBlockRendererView` (xhdpi) with
 * a local picture served to the SDK's image loader, read back as pixels: the photo's red ink height and the tile's fill.
 * THE CONTROL: the same photo with no width keeps the height as a MAXIMUM (a full-width landscape photo is shorter).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ImageTileSizeRenderTest {
    @get:Rule val compose = createComposeRule()
    private val url = "https://img.test/landscape-2x1.png"
    private lateinit var png: File

    @Before fun setUp() {
        System.setProperty("roborazzi.test.record", "true")
        png = File.createTempFile("landscape", ".png")
        val bmp = android.graphics.Bitmap.createBitmap(400, 200, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.RED)
        png.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val local = object : coil.intercept.Interceptor {
            override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult =
                if (chain.request.data == url) chain.proceed(chain.request.newBuilder().data(png).crossfade(false).allowHardware(false).build())
                else chain.proceed(chain.request)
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
        System.clearProperty("roborazzi.test.record")
    }

    private fun block(tile: Boolean): ContentBlock {
        val b = mutableMapOf<String, Any>("id" to "img", "type" to "image", "image_url" to url, "height" to 120)
        if (tile) {
            b["element_width"] = "120px"; b["horizontal_align"] = "center"; b["corner_radius"] = 60
            b["block_style"] = mapOf("margin_top" to 48, "padding_top" to 16, "padding_bottom" to 16, "padding_left" to 16, "padding_right" to 16,
                "border_radius" to 60, "background_color" to "#DDE9E4")
        }
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(b)))
            ?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    /** (photo ink height, tile fill height, tile top) in dp. */
    private fun measure(tile: Boolean): Triple<Int, Int, Int> {
        compose.setContent { Box(Modifier.width(390.dp).background(Color.White)) { ContentBlockRendererView(blocks = listOf(block(tile)), onAction = {}, toggleValues = mutableMapOf()) } }
        compose.waitForIdle()
        val path = "build/tmp/image-tile/${if (tile) "tile" else "bare"}-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var ry0 = Int.MAX_VALUE; var ry1 = -1; var fy0 = Int.MAX_VALUE; var fy1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val bl = p and 0xFF
            if (r > 200 && g < 60 && bl < 60) { ry0 = minOf(ry0, y); ry1 = maxOf(ry1, y) }
            if (kotlin.math.abs(r - 0xDD) < 6 && kotlin.math.abs(g - 0xE9) < 6 && kotlin.math.abs(bl - 0xE4) < 6) { fy0 = minOf(fy0, y); fy1 = maxOf(fy1, y) }
        }
        val out = Triple((ry1 - ry0 + 1) / 2, if (fy1 < 0) 0 else (fy1 - fy0 + 1) / 2, if (fy1 < 0) -1 else fy0 / 2)
        println("[g10a2] image ${if (tile) "tile" else "bare"}: photo ${out.first} dp high, tile ${out.second} dp high at y=${out.third}")
        return out
    }

    @Test fun aFixedWidthPictureWithAHeightIsAFixedBox() {
        val (photo, tileH, top) = measure(tile = true)
        assertTrue("the photo shrank to ${photo} dp (authored height 120)", photo in 116..124)
        assertTrue("the tile is ${tileH} dp high (120 + 2 x 16 = 152)", tileH in 148..156)
        assertTrue("the 48 top margin is not above the tile (top $top)", top in 45..51)
    }

    @Test fun controlAFullWidthPictureKeepsTheHeightAsAMaximum() {
        val (photo, _, _) = measure(tile = false)
        assertTrue("control: the full-width photo is ${photo} dp high, expected its own height under the 120 maximum", photo in 1..124)
    }
}
