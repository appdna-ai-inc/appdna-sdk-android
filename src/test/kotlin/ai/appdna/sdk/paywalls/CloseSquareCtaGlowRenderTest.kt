package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2833 — RENDERED through the real `PaywallScreen` (xhdpi, 2 px per dp), read back as pixels and bounds, and OPERATED
 * (the close still dismisses, the CTA still buys). Each check carries its CONTROL. iOS `CloseSquareCtaGlowRenderTests` is
 * the same; the decodes are pinned by `paywall_purchase_elements` (`dismiss_look`, `dismiss_square`, `cta_shadow`,
 * `header_top`). Synthetic copy.
 *   - `dismiss.glyph_background: rounded_square` (+ `glyph_corner_radius`, `glyph_bg_color`): the close on a rounded square.
 *   - `cta` section `button_shadow_*` (the onboarding button's keys): a shadow / glow under the button.
 *   - header `top_inset`: the space above the title, so a nav title can sit on the close control's row.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CloseSquareCtaGlowRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null
    private val bought = mutableListOf<String>()
    private var dismissed = 0

    private fun render(sections: List<Map<String, Any>>, dismiss: Map<String, Any>? = null) {
        val doc = mutableMapOf<String, Any>("id" to "pw_2833", "name" to "Looks",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to sections,
            "cta" to mapOf("text" to "Continue", "style" to mapOf("bg_color" to "#000000", "text_color" to "#FFFFFF", "corner_radius" to 28)))
        dismiss?.let { doc["dismiss"] = it }
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2833", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            // A paywall screen keeps an animation running, so the compose clock never idles on its own (the shared
            // PaywallCtaLooksRenderTest times out on it): the clock is driven by hand, as PaywallCloseCircleSizeTest does.
            compose.mainClock.autoAdvance = false
            compose.setContent {
                key(shown!!.value) {
                    PaywallScreen(config = shown!!.value, onPlanSelected = { p, _ -> bought += p.id }, onRestore = {}, onDismiss = { dismissed++ })
                }
            }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
    }
    private fun settle() { compose.mainClock.advanceTimeBy(500) }

    private val plans = mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
        mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
            "period" to "year", "use_store_price" to false, "is_default" to true))))
    private fun cta(extra: Map<String, Any> = emptyMap()) = mapOf("id" to "c", "type" to "cta", "data" to extra)
    private fun header(extra: Map<String, Any> = emptyMap()) =
        mapOf("id" to "h", "type" to "header", "data" to (mapOf<String, Any>("title" to "Your plan") + extra))

    private fun near(px: Int, r0: Int, g0: Int, b0: Int, tol: Int) =
        kotlin.math.abs(((px shr 16) and 0xFF) - r0) < tol && kotlin.math.abs(((px shr 8) and 0xFF) - g0) < tol && kotlin.math.abs((px and 0xFF) - b0) < tol

    /** Pixels near the colour inside the close glyph's box, or only its four corner squares (`corner` dp wide). */
    private fun glyphCount(r0: Int, g0: Int, b0: Int, corner: Int? = null, tol: Int = 20): Int {
        val bx = compose.onNodeWithTag(PaywallPurchaseElements.TAG_DISMISS_GLYPH, useUnmergedTree = true).getBoundsInRoot()
        val img = compose.onRoot().captureToImage().asAndroidBitmap()
        val l = (bx.left.value * 2).toInt(); val t = (bx.top.value * 2).toInt()
        val r = (bx.right.value * 2).toInt().coerceAtMost(img.width); val b = (bx.bottom.value * 2).toInt().coerceAtMost(img.height)
        var n = 0
        for (y in t until b) for (x in l until r) {
            if (corner != null) {
                val c = corner * 2
                val inX = x < l + c || x >= r - c; val inY = y < t + c || y >= b - c
                if (!(inX && inY)) continue
            }
            if (near(img.getPixel(x, y), r0, g0, b0, tol)) n++
        }
        return n
    }

    private fun rows(r0: Int, g0: Int, b0: Int, minRun: Int): Pair<Int, Int>? {
        val img = compose.onRoot().captureToImage().asAndroidBitmap()
        var first = -1; var last = -1
        for (y in 0 until img.height) {
            var n = 0
            for (x in 0 until img.width) if (near(img.getPixel(x, y), r0, g0, b0, 14)) n++
            if (n >= minRun) { if (first < 0) first = y; last = y }
        }
        return if (first < 0) null else first to last
    }

    private val close = mapOf("allowed" to true, "style" to "x_button", "color" to "#FF00FF", "size" to 16, "glyph_bg_color" to "#00C000")

    @Test fun `rounded_square fills the box's corners in the authored fill, and the close still dismisses`() {
        render(listOf(header(), plans, cta()), dismiss = close)
        val discCorners = glyphCount(0x00, 0xC0, 0x00, corner = 4)
        assertTrue("CONTROL: the authored fill colours the default disc", glyphCount(0x00, 0xC0, 0x00) > 1_000)
        render(listOf(header(), plans, cta()), dismiss = close + ("glyph_background" to "rounded_square") + ("glyph_corner_radius" to 2))
        val squareCorners = glyphCount(0x00, 0xC0, 0x00, corner = 4)
        assertTrue("the square fills its corners: $squareCorners vs the disc's $discCorners", squareCorners > discCorners + 80)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_DISMISS_GLYPH, useUnmergedTree = true).performClick(); settle()
        assertEquals(1, dismissed)
    }

    @Test fun `CONTROL unset fill keeps black at 30 percent`() {
        render(listOf(header(), plans, cta()), dismiss = mapOf("allowed" to true, "style" to "x_button", "glyph_background" to "rounded_square"))
        assertEquals(0, glyphCount(0x00, 0xC0, 0x00))
        assertTrue("black at 0.3 over white", glyphCount(179, 179, 179) > 1_000)
    }

    @Test fun `a cta shadow draws below the face in its colour, and the CTA still buys`() {
        render(listOf(plans, cta(mapOf("button_shadow_color" to "#FF0000", "button_shadow_blur" to 0, "button_shadow_y" to 8))))
        val face = rows(0, 0, 0, minRun = 300)
        val red = rows(0xFF, 0, 0, minRun = 300)
        assertNotNull("the face is drawn", face); assertNotNull("the red shadow is drawn", red)
        assertTrue("it shows below the face: $red vs $face", red!!.second > face!!.second + 8)
        compose.onNodeWithText("Continue", useUnmergedTree = true).performClick(); settle()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL no colour draws no shadow`() {
        render(listOf(plans, cta(mapOf("button_shadow_blur" to 10))))
        assertNotNull(rows(0, 0, 0, minRun = 300))
        assertNull(rows(0xFF, 0, 0, minRun = 4))
    }

    @Test fun `top_inset lifts the first header's title from 40 to the authored inset`() {
        render(listOf(header(), plans, cta()), dismiss = mapOf("allowed" to true, "style" to "x_button"))
        val control = compose.onNodeWithText("Your plan", useUnmergedTree = true).getBoundsInRoot().top.value
        render(listOf(header(mapOf("top_inset" to 4)), plans, cta()), dismiss = mapOf("allowed" to true, "style" to "x_button"))
        val moved = compose.onNodeWithText("Your plan", useUnmergedTree = true).getBoundsInRoot().top.value
        assertEquals("40 -> 4 lifts the title 36dp", 36f, control - moved, 1.5f)
    }

    @Test fun `the resolvers clamp and default`() {
        assertEquals(40.0, PaywallHeaderInset.topInset(true), 0.0)
        assertEquals(120.0, PaywallHeaderInset.topInset(false, 300.0), 0.0)
        assertEquals(10f, PaywallPurchaseElements.dismissCornerRadius(null))
        assertEquals("rounded_square", PaywallPurchaseElements.dismissGlyphBackground(" Rounded-Square "))
        assertNull(PaywallPurchaseElements.ctaShadow(PaywallSectionLooks(button_shadow_blur = 10.0)))
    }
}
