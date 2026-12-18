package ai.appdna.sdk.paywalls

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
 * #2795 (owner, 17 Dec: "draw the check ourselves"): a paywall features item whose icon is `check` is drawn at the
 * section's `icon_weight` (thin / regular / bold) as a stroked path, so its ink grows with the weight; Material icons
 * have no weight, so before this every weight drew the same filled glyph. Through the real PaywallScreen on a white page,
 * the check painted green by `icon_color`, the green pixels counted. NEGATIVE CONTROL: unset draws today's glyph (no
 * check-glyph node) and two unset renders paint the same ink. Also: an award's `laurel_size` draws the laurels that
 * tall. xhdpi (two pixels a dp), so a thin stroke still covers whole pixels. All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class PaywallCheckWeightRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(name: String, vararg sections: Map<String, Any?>): Bitmap {
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF")),
            "sections" to sections.toList(), "cta" to mapOf("text" to "Continue"))) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val path = "build/tmp/check-weight/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun near(p: Int, rgb: Triple<Int, Int, Int>, tol: Int): Boolean {
        val r = (p shr 16) and 255; val g = (p shr 8) and 255; val b = p and 255
        return kotlin.math.abs(r - rgb.first) <= tol && kotlin.math.abs(g - rgb.second) <= tol && kotlin.math.abs(b - rgb.third) <= tol
    }

    private fun ink(b: Bitmap, rgb: Triple<Int, Int, Int>, tol: Int = 60): Pair<Int, Int> {
        var n = 0; var y0 = Int.MAX_VALUE; var y1 = -1
        for (y in 0 until b.height) for (x in 0 until b.width) if (near(b.getPixel(x, y), rgb, tol)) { n++; if (y < y0) y0 = y; if (y > y1) y1 = y }
        return n to (if (y1 >= 0) y1 - y0 + 1 else 0)
    }

    private fun feature(id: String, color: String, weight: String?) = mapOf("id" to id, "type" to "features", "config" to
        (mapOf("items" to listOf(mapOf("title" to "Synthetic row", "icon" to "check")), "icon_color" to color, "item_text_color" to "#111111") +
            (if (weight != null) mapOf("icon_weight" to weight) else emptyMap())))

    private val cta = mapOf("id" to "c", "type" to "cta", "config" to mapOf("cta_action" to "purchase"))

    /**
     * The check's INK as coverage: a colour C drawn over the white page is white x (1 - a) + C x a, so on a channel C
     * leaves at 0 the coverage is 1 - value / 255. Summed over the pixels tinted towards C (anti-aliased edges included,
     * the row's grey #111111 text and the indigo CTA excluded), it is the stroke's area, which a pure-colour pixel count misses for a thin
     * stroke whose pixels are mostly partly covered.
     */
    private fun coverage(b: Bitmap, tint: (Int, Int, Int) -> Boolean, zero: (Int, Int, Int) -> Int): Int {
        // Only above the CTA: the button (drawn faded blue here, no plan selected) is the first row that is mostly not
        // white, and its tint and anti-aliased edge read as a light blue.
        val ctaTop = (0 until b.height).firstOrNull { y ->
            (0 until b.width).count { x -> val p = b.getPixel(x, y); ((p shr 16) and 255) + ((p shr 8) and 255) + (p and 255) < 740 } > b.width * 3 / 10
        } ?: b.height
        var a = 0.0
        for (y in 0 until ctaTop) for (x in 0 until b.width) {
            val p = b.getPixel(x, y); val r = (p shr 16) and 255; val g = (p shr 8) and 255; val bl = p and 255
            if (tint(r, g, bl)) a += 1.0 - zero(r, g, bl) / 255.0
        }
        return kotlin.math.round(a).toInt()
    }

    /** One paywall: green thin, blue regular, red bold, orange unset (today's glyph). */
    @Test fun theCheckIsDrawnAtTheAuthoredWeight() {
        val b = render("weights", feature("f1", "#00C000", "thin"), feature("f2", "#0000FF", "regular"), feature("f3", "#FF0000", "bold"), feature("f4", "#FF8C00", null), cta)
        val thin = coverage(b, { r, g, _ -> g > r + 20 }) { r, _, _ -> r }
        val regular = coverage(b, { r, g, bl -> bl >= 250 && bl > r + 20 && kotlin.math.abs(r - g) < 12 }) { r, _, _ -> r }
        val bold = coverage(b, { r, g, bl -> r > g + 20 && kotlin.math.abs(g - bl) < 12 }) { _, g, _ -> g }
        val unset = coverage(b, { r, g, bl -> r > g && g > bl + 12 }) { _, _, bl -> bl }
        val glyphs = compose.onAllNodesWithTag("paywall.features.check_glyph", useUnmergedTree = true).fetchSemanticsNodes().size
        println("[check-glyph] coverage thin=$thin regular=$regular bold=$bold unset=$unset glyphs=$glyphs")
        assertTrue("CONTROL: the harness sees the checks' ink (thin $thin, unset $unset)", thin > 10 && unset > 10)
        assertEquals("three weighted checks are our path; the unset one is today's glyph", 3, glyphs)
        assertTrue("regular is heavier than thin ($regular vs $thin)", regular > thin * 1.25)
        assertTrue("bold is heavier than regular ($bold vs $regular)", bold > regular * 1.25)
    }

    /** NEGATIVE CONTROL: two unset checks paint the same ink, so the weights' difference is not the harness. */
    @Test fun control_twoUnsetChecksPaintTheSameInk() {
        val b = render("unset", feature("f1", "#00C000", null), feature("f2", "#0000FF", null), cta)
        val a = coverage(b, { r, g, _ -> g > r + 20 }) { r, _, _ -> r }; val c = coverage(b, { r, g, bl -> bl >= 250 && bl > r + 20 && kotlin.math.abs(r - g) < 12 }) { r, _, _ -> r }
        println("[check-glyph] unsetGreen=$a unsetBlue=$c")
        assertTrue("CONTROL: seen ($a, $c)", a > 10 && c > 10)
        assertEquals("CONTROL: the same glyph paints the same ink", a.toFloat(), c.toFloat(), a * 0.1f)
    }

    private fun award(id: String, color: String, size: Int?) = mapOf("id" to id, "type" to "social_proof", "config" to
        (mapOf("sub_type" to "award", "proof_items" to listOf(mapOf("title" to "Synthetic award", "subtitle" to "Line")), "accent_color" to color, "text_color" to "#111111") +
            (if (size != null) mapOf("laurel_size" to size) else emptyMap())))

    @Test fun anAwardsLaurelsAreDrawnAtLaurelSize() {
        val b = render("laurels", award("a1", "#8000FF", 80), award("a2", "#00A0A0", null), cta)
        // xhdpi: two pixels a dp.
        val big = ink(b, Triple(128, 0, 255), 50).second / 2; val unset = ink(b, Triple(0, 160, 160), 50).second / 2
        println("[check-glyph] laurel unset=$unset size80=$big")
        assertTrue("CONTROL: unset is the 44 laurel box ($unset)", unset in 31..46)
        assertEquals("laurel_size 80 draws the laurel 80/44 as tall ($big vs $unset)", 80f / 44f, big.toFloat() / unset, 0.12f)
    }
}
