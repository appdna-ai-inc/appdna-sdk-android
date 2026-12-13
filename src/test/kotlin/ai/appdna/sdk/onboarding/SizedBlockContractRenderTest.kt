package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The shared contract `render-contract/sized_block.contract.json`: a sized block whose block_style paints a box draws
 * that box over the WHOLE sized box (border-box), its margins outside. Each case is drawn through the real
 * ContentBlockRendererView (xhdpi) under a painted black bar; the painted box is read back as pixels: width, height and
 * the gap from the bar's bottom to the box's top. THE CONTROL: the same text with no size hugs its text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SizedBlockContractRenderTest {
    private fun contract(): JSONObject {
        var here: File? = File(System.getProperty("user.dir")).absoluteFile
        while (here != null) {
            val f = File(here, "packages/sdk-shared-fixtures/render-contract/sized_block.contract.json")
            if (f.exists()) return JSONObject(f.readText())
            here = here.parentFile
        }
        error("sized_block.contract.json not found")
    }

    private fun toMap(o: JSONObject): Map<String, Any> = o.keys().asSequence().associateWith { k ->
        when (val v = o.get(k)) { is JSONObject -> toMap(v); else -> v }
    }

    /** (width, height, gap above) in dp of the painted box under the bar. */
    private fun draw(block: Map<String, Any>, tag: String): FloatArray {
        val bar = mapOf("id" to "bar", "type" to "text", "text" to " ", "element_height" to "20", "block_style" to mapOf("background_color" to "#000000"))
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(bar, block)))
            ?.config?.content_blocks ?: error("no blocks")
        val path = "build/tmp/sized-block/$tag-${System.nanoTime()}.png"; File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Box(Modifier.width(390.dp).background(Color.White)) { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf()) }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var barBottom = -1
        // the bar is the only full-width black: read its bottom at the right edge, where no block's text reaches
        val xe = bmp.width - 2
        for (y in 0 until bmp.height) { val p = bmp.getPixel(xe, y)
            if (((p shr 16) and 0xFF) < 30 && ((p shr 8) and 0xFF) < 30 && (p and 0xFF) < 30) barBottom = maxOf(barBottom, y) else if (barBottom >= 0) break }
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in barBottom + 1 until bmp.height) for (x in 0 until bmp.width) { val p = bmp.getPixel(x, y)
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            if (r < 251 || g < 251 || b < 251) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) } }
        val out = floatArrayOf((x1 - x0 + 1) / 2f, (y1 - y0 + 1) / 2f, (y0 - barBottom - 1) / 2f, x0 / 2f)
        println("[g10a3-3267] $tag: box ${out[0]} x ${out[1]}, gap above ${out[2]}")
        return out
    }

    @Test fun everyContractCaseFillsItsSize() {
        val cases = contract().getJSONArray("cases"); val bad = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val e = c.getJSONObject("expect")
            val block = toMap(c.getJSONObject("block"))
            val (w, h, gap, x) = draw(block, c.getString("id")).toList()
            if (e.has("x_in")) {
                // the frame's left edge: the same block with no side margin paints from it
                @Suppress("UNCHECKED_CAST") val bs = (block["block_style"] as Map<String, Any>) - "margin_left" - "margin_right"
                val ref = draw(block + ("block_style" to bs), c.getString("id") + "-frame")[3]
                println("[g10a3-3267] ${c.getString("id")}: x_in ${x - ref} (contract ${e.getDouble("x_in")})")
                if (Math.abs((x - ref) - e.getDouble("x_in")) > 1.5) bad += "${c.getString("id")}: x_in ${x - ref}, contract ${e.getDouble("x_in")}"
            }
            if (Math.abs(w - e.getDouble("width")) > 1.5 || Math.abs(h - e.getDouble("height")) > 1.5 || Math.abs(gap - e.getDouble("gap_above")) > 1.5)
                bad += "${c.getString("id")}: drawn $w x $h gap $gap, contract ${e.getDouble("width")} x ${e.getDouble("height")} gap ${e.getDouble("gap_above")}"
        }
        assertTrue("cases off the contract:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("the contract has its cases", cases.length() >= 4)
    }

    @Test fun controlAnUnsizedTextHugsItsText() {
        val (_, h, _) = draw(mapOf("id" to "t", "type" to "text", "text" to "T", "block_style" to mapOf("background_color" to "#00FFFF", "padding_top" to 8, "padding_bottom" to 8)), "control").toList()
        assertTrue("control: the unsized text's fill is $h high (expected its text + 16, well under 160)", h in 20f..70f)
    }
}
