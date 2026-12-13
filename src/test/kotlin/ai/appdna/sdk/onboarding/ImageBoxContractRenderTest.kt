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
 * The shared contract `render-contract/image_box.contract.json`: a plain image block with an aspect ratio and a height
 * draws a box of the ratio with the height as a MAXIMUM (200 when unset), centred in the column. EVERY contract case is
 * drawn through the real `ContentBlockRendererView` (xhdpi) in a column of the case's width, with a local 3:2 photo,
 * and its red ink box is read back as pixels: width, height and x, within the contract's tolerance (1) plus a pixel.
 * The resolver is checked against the same cases. THE CONTROL: the same photo with NO ratio fills the column at most
 * the height high, so the harness can see a box that is not a ratio box.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ImageBoxContractRenderTest {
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
            val f = File(here, "packages/sdk-shared-fixtures/render-contract/image_box.contract.json")
            if (f.exists()) return org.json.JSONObject(f.readText())
            here = here.parentFile
        }
        error("image_box.contract.json not found")
    }

    private fun block(c: org.json.JSONObject?): ContentBlock {
        val b = mutableMapOf<String, Any>("id" to "img", "type" to "image", "image_url" to url)
        if (c == null) { b["height"] = 120; b["corner_radius"] = 16 } else {
            if (c.has("height")) b["height"] = c.getDouble("height")
            if (c.has("corner_radius")) b["corner_radius"] = c.getInt("corner_radius")
            if (c.has("element_width")) b["element_width"] = c.get("element_width").toString()
            b["field_config"] = mapOf("aspect_ratio" to c.getString("aspect_ratio"))
        }
        return OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(b)))
            ?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
    }

    /** The red ink box in dp, relative to the column: (x, width, height). */
    private fun draw(columnWidth: Float, c: org.json.JSONObject?): FloatArray {
        val path = "build/tmp/image-box/${c?.getString("id") ?: "control"}-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        // one standalone capture per draw (a compose rule allows one setContent per test, and every case is a draw)
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Box(Modifier.width(390.dp).background(Color.White)) { Box(Modifier.width(columnWidth.dp)) {
                ContentBlockRendererView(blocks = listOf(block(c)), onAction = {}, toggleValues = mutableMapOf()) } }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val bl = p and 0xFF
            if (r > 200 && g < 60 && bl < 60) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
        }
        return floatArrayOf(x0 / 2f, (x1 - x0 + 1) / 2f, (y1 - y0 + 1) / 2f)
    }

    @Test fun everyContractCaseDrawsItsBox() {
        val cases = contract().getJSONArray("cases")
        val bad = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val e = c.getJSONObject("expect")
            val col = c.getDouble("column_width").toFloat()
            val (x, w, h) = draw(col, c).toList()
            // A circle's ink spans its diameter on both axes, so the box reads the same with radius 9999.
            println("[g10a3-3253] ${c.getString("id")}: drawn x ${x} w ${w} h ${h} / contract x ${e.getDouble("x")} w ${e.getDouble("width")} h ${e.getDouble("height")}")
            val tol = 1.5
            if (Math.abs(w - e.getDouble("width")) > tol || Math.abs(h - e.getDouble("height")) > tol || Math.abs(x - e.getDouble("x")) > tol)
                bad += "${c.getString("id")}: drawn x $x w $w h $h, contract x ${e.getDouble("x")} w ${e.getDouble("width")} h ${e.getDouble("height")}"
        }
        assertTrue("cases off the contract:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("the contract has its 10 cases", cases.length() >= 10)
    }

    @Test fun theResolverMatchesEveryContractCase() {
        val cases = contract().getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val e = c.getJSONObject("expect")
            val box = ImageRatioBox.resolve(c.getDouble("column_width").toFloat(), (if (c.has("element_width")) c.get("element_width").toString() else null), if (c.has("height")) c.getDouble("height") else null, c.getString("aspect_ratio"))
                ?: error("${c.getString("id")}: not a ratio box")
            val (w, h, x) = box
            assertTrue("${c.getString("id")}: resolver $w x $h at $x", Math.abs(w - e.getDouble("width")) < 0.01 && Math.abs(h - e.getDouble("height")) < 0.01 && Math.abs(x - e.getDouble("x")) < 0.01)
        }
    }

    @Test fun aPercentWidthResolvesAgainstTheColumn() {
        assertTrue(ImageRatioBox.maxWidth(345f, "50%") == 172.5f)
        assertTrue(ImageRatioBox.maxWidth(345f, "500") == 345f)
        assertTrue(ImageRatioBox.resolve(345f, null, 200.0, "free") == null)
        assertTrue(!ImageRatioBox.applies("24px") && ImageRatioBox.applies("120") && ImageRatioBox.applies(null))
    }

    @Test fun controlNoRatioFillsTheColumn() {
        val (_, w, h) = draw(345f, null).toList()
        assertTrue("control: no ratio drew $w x $h (expected the 345 column, at most 120 high)", w > 340 && h in 1f..121f)
    }
}
