package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A paywall `image` section authored `image_fit: "contain"` draws the WHOLE picture inside its box, as the console
 * previews it. Before, the section always cropped (`ContentScale.Crop`), so a wide strip (a row of five rating stars,
 * 28 high) was blown up to the full width and each star drawn ~3x too large.
 *
 * Read off a real render of `PaywallSectionView` with a local 5:1 picture (a solid red bar, served to the SDK's own
 * image loader from a file): under `contain` the red is ~5x as wide as the box is tall and centred, under the
 * `cover` CONTROL it spans the whole width, so the measurement sees the difference.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class PaywallImageFitRenderTest {
    private val url = "https://img.test/strip-5x1.png"
    private lateinit var png: File

    @Before fun setUp() {
        System.setProperty("roborazzi.test.record", "true")
        png = File.createTempFile("strip", ".png")
        val bmp = android.graphics.Bitmap.createBitmap(500, 100, android.graphics.Bitmap.Config.ARGB_8888)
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

    /** (red ink width, red ink left, frame width) in px, for one image section 40 high in a 300 dp column. */
    private fun red(fit: String): Triple<Int, Int, Int> {
        val config = PaywallConfigParser.parseSinglePaywall("pw_fit", mapOf(
            "id" to "pw_fit", "name" to "fit", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "img", "type" to "image", "config" to mapOf("image_url" to url, "height" to 40, "image_fit" to fit, "corner_radius" to 0))),
        )) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "image" }
        val path = "build/tmp/paywall-image-fit/$fit-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
                Column(Modifier.width(300.dp).background(Color.White)) {
                    PaywallSectionView(section = section, config = config, selectedPlanId = null, isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                }
            }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var minX = Int.MAX_VALUE; var maxX = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if (((p shr 16) and 0xFF) > 200 && ((p shr 8) and 0xFF) < 60 && (p and 0xFF) < 60) { minX = minOf(minX, x); maxX = maxOf(maxX, x) }
        }
        return Triple(if (maxX < 0) 0 else maxX - minX + 1, minX, bmp.width)
    }

    /** Red ink height (px) of a 5:1 strip in a section authored 200 high: the box should hug the picture. */
    private fun redHeightIn200(fit: String): Int {
        val config = PaywallConfigParser.parseSinglePaywall("pw_fit2", mapOf(
            "id" to "pw_fit2", "name" to "fit", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(
                mapOf("id" to "img", "type" to "image", "config" to mapOf("image_url" to url, "height" to 200, "image_fit" to fit, "corner_radius" to 0)),
                mapOf("id" to "after", "type" to "header", "config" to mapOf("title" to "BELOW", "title_style" to mapOf("color" to "#0000FF", "font_size" to 30))),
            ),
        )) ?: error("paywall did not parse")
        val path = "build/tmp/paywall-image-fit/hug-$fit-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
                Column(Modifier.width(300.dp).background(Color.White)) {
                    for (section in config.sections) PaywallSectionView(section = section, config = config, selectedPlanId = null, isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                }
            }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        // the first blue (the header below) row: how far down the section after the picture starts
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if (((p shr 16) and 0xFF) < 60 && ((p shr 8) and 0xFF) < 60 && (p and 0xFF) > 200) return y
        }
        return -1
    }

    @Test fun aContainedPictureBoxHugsThePicture() {
        val y = redHeightIn200("contain")
        println("[g10a2] contain in a 200-high section: the next section starts at y=$y px")
        // 300 dp column (minus page padding) / 5 = ~52-60 dp = ~104-120 px, well under the authored 200 dp = 400 px
        assertTrue("the contained picture's box kept the authored 200 (next section at $y px)", y in 1..300)
    }

    @Test fun controlACoverPictureKeepsTheAuthoredHeight() {
        val y = redHeightIn200("cover")
        println("[g10a2] cover in a 200-high section: the next section starts at y=$y px")
        assertTrue("control: cover lost its authored height (next section at $y px)", y >= 390)
    }

    @Test fun containDrawsTheWholeStripCentred() {
        val (w, left, frame) = red("contain")
        println("[g10a2] contain: red ${w}px from x=$left in a ${frame}px frame")
        // 40 dp high at xhdpi = 80 px, so the whole 5:1 strip is ~400 px wide in a 600 px column
        assertTrue("contain cropped the strip to the full width ($w px of $frame)", w in 300..440)
        assertTrue("contain did not centre the strip (left $left)", left in 60..140)
    }

    @Test fun controlCoverFillsTheWidth() {
        val (w, _, frame) = red("cover")
        println("[g10a2] cover: red ${w}px in a ${frame}px frame")
        assertTrue("control: cover should fill the column width ($w px of $frame)", w >= 480)
    }
}
