package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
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
 * The shared contract `render-contract/paywall_image_box.contract.json`: a paywall `image` section with an aspect ratio
 * draws a box of the ratio with the section height as a MAXIMUM (240 when unset), centred in the column. EVERY contract
 * case is drawn through the real `PaywallSectionView` (xhdpi) with a local 3:2 photo, in a column made exactly the case's
 * width (the section's side inset is measured first, from the control), and the red ink box is read back as pixels.
 * THE CONTROL: the same photo with NO ratio fills the column at the authored height (the old band), so the harness can
 * see a box that is not a ratio box. A `bleed` section with a ratio keeps its band too.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w600dp-h900dp-xhdpi")
class PaywallImageBoxContractRenderTest {
    private val url = "https://img.test/photo-3x2.png"
    private lateinit var png: File

    @Before fun setUp() {
        System.setProperty("roborazzi.test.record", "true")
        png = File.createTempFile("photo", ".png")
        val bmp = android.graphics.Bitmap.createBitmap(600, 400, android.graphics.Bitmap.Config.ARGB_8888)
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

    private fun contract(): org.json.JSONObject {
        var here: File? = File(System.getProperty("user.dir")).absoluteFile
        while (here != null) {
            val f = File(here, "packages/sdk-shared-fixtures/render-contract/paywall_image_box.contract.json")
            if (f.exists()) return org.json.JSONObject(f.readText())
            here = here.parentFile
        }
        error("paywall_image_box.contract.json not found")
    }

    private var lastSectionHeight = -1f

    /** The red ink box in dp relative to the frame: (left, width, height); and the frame width in dp. */
    private fun draw(outerWidth: Float, cfg: Map<String, Any>): Pair<FloatArray, Float> {
        val config = PaywallConfigParser.parseSinglePaywall("pw_box", mapOf(
            "id" to "pw_box", "name" to "box", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "img", "type" to "image", "config" to (mapOf<String, Any>("image_url" to url, "corner_radius" to 0) + cfg))),
        )) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "image" }
        val path = "build/tmp/paywall-image-box/${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
                Column(Modifier.width(outerWidth.dp).background(Color.White)) {
                    PaywallSectionView(section = section, config = config, selectedPlanId = null, isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                    // a blue marker under the section: its top is how tall the section is
                    androidx.compose.foundation.layout.Box(Modifier.width(10.dp).height(10.dp).background(Color.Blue))
                }
            }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1; var blue = Int.MAX_VALUE
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            if (r > 200 && g < 60 && b < 60) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
            if (r < 60 && g < 60 && b > 200) blue = minOf(blue, y)
        }
        lastSectionHeight = blue / 2f
        if (x1 < 0) return floatArrayOf(0f, 0f, 0f) to bmp.width / 2f
        return floatArrayOf(x0 / 2f, (x1 - x0 + 1) / 2f, (y1 - y0 + 1) / 2f) to bmp.width / 2f
    }

    /** The section's side inset (dp each side) in a 400 frame, read off the no-ratio control. */
    private fun inset(): Float {
        val (ink, frame) = draw(400f, mapOf("height" to 100))
        return (frame - ink[1]) / 2f
    }

    @Test fun everyContractCaseDrawsItsBox() {
        val side = inset()
        val cases = contract().getJSONArray("cases")
        val bad = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val e = c.getJSONObject("expect")
            val col = c.getDouble("column_width").toFloat()
            val cfg = mutableMapOf<String, Any>()
            if (c.has("aspect_ratio")) cfg["aspect_ratio"] = c.getString("aspect_ratio")
            if (c.has("height")) cfg["height"] = c.getDouble("height")
            if (c.has("image_url")) cfg["image_url"] = c.getString("image_url")
            val (ink, _) = draw(col + 2 * side, cfg)
            val empty = c.has("image_url") && c.getString("image_url").isBlank()
            val x = if (empty) 0f else ink[0] - side; val w = ink[1]; val h = if (empty) lastSectionHeight else ink[2]
            println("[g10a3-3264] ${c.getString("id")}: drawn x $x w $w h $h / contract x ${e.getDouble("x")} w ${e.getDouble("width")} h ${e.getDouble("height")} (inset $side)")
            if (Math.abs(w - e.getDouble("width")) > 1.5 || Math.abs(h - e.getDouble("height")) > 1.5 || Math.abs(x - e.getDouble("x")) > 1.5)
                bad += "${c.getString("id")}: drawn x $x w $w h $h, contract x ${e.getDouble("x")} w ${e.getDouble("width")} h ${e.getDouble("height")}"
        }
        assertTrue("cases off the contract:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("the contract has its 8 cases", cases.length() >= 8)
    }

    @Test fun controlNoRatioKeepsTheBand() {
        val side = inset()
        val (ink, frame) = draw(345f + 2 * side, mapOf("height" to 120))
        println("[g10a3-3264] control no ratio: w ${ink[1]} h ${ink[2]} in a ${frame - 2 * side} column")
        assertTrue("control: no ratio drew ${ink[1]} x ${ink[2]} (expected the 345 column x 120)", Math.abs(ink[1] - 345f) <= 1.5f && Math.abs(ink[2] - 120f) <= 1.5f)
    }

    @Test fun aBledSectionKeepsItsBand() {
        val (ink, frame) = draw(400f, mapOf("height" to 120, "aspect_ratio" to "1:1", "bleed" to true))
        println("[g10a3-3264] bleed 1:1 h120: w ${ink[1]} h ${ink[2]} in a $frame frame")
        assertTrue("a bled section took the ratio box (${ink[1]} x ${ink[2]})", ink[1] >= frame - 1.5f && Math.abs(ink[2] - 120f) <= 1.5f)
    }

    @Test fun theResolverMatchesEveryContractCase() {
        val cases = contract().getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val e = c.getJSONObject("expect")
            // the empty-url cases are drawn (nothing at all) by everyContractCaseDrawsItsBox; the resolver sizes a picture
            if (!c.has("aspect_ratio") || (c.has("image_url") && c.getString("image_url").isBlank())) continue
            val (w, h, x) = PaywallImageRatioBox.resolve(c.getDouble("column_width").toFloat(), if (c.has("height")) c.getDouble("height").toFloat() else null, c.getString("aspect_ratio"))
                ?: error("${c.getString("id")}: not a ratio box")
            assertTrue("${c.getString("id")}: resolver $w x $h at $x", Math.abs(w - e.getDouble("width")) < 0.01 && Math.abs(h - e.getDouble("height")) < 0.01 && Math.abs(x - e.getDouble("x")) < 0.01)
        }
        assertTrue(PaywallImageRatioBox.resolve(345f, 200f, "auto") == null)
    }
}
