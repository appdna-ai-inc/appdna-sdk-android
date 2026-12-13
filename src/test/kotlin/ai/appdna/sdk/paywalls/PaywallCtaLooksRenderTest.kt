package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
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
 * flows10 v12 — the paywall CTA looks, RENDERED through the real `PaywallScreen`, read back as pixels and bounds, and
 * OPERATED (the CTA still buys). iOS has the same checks (`PaywallCtaLooksRenderTests`); the decodes are pinned by the
 * shared fixture `paywall_purchase_elements`.
 *
 *   - `cta_subtitle_position: below`: the second line under the button, outside it.
 *   - `border_bottom_width` / `border_bottom_color`: the onboarding button's chunky bottom edge, on the CTA.
 *   - `dismiss.font_weight` on a `text_link` and `extra_buttons[].font_weight`: a bold "NO THANKS".
 *   - `cta_shape: pointed`: a hexagon button, its ends points 14dp deep.
 *
 * Every check carries its control. Synthetic products and copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallCtaLooksRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val bought = mutableListOf<String>()
    private var dismissed = 0
    private var current: androidx.compose.runtime.MutableState<PaywallConfig>? = null

    private fun render(ctaConfig: Map<String, Any>, dismiss: Map<String, Any>? = null, ctaStyle: Map<String, Any> = emptyMap()) {
        val doc = mutableMapOf<String, Any>(
            "id" to "pw_cta", "name" to "CTA looks",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true),
                ))),
                mapOf("id" to "c", "type" to "cta", "data" to ctaConfig),
            ),
            "cta" to mapOf("text" to "Continue", "style" to mapOf("bg_color" to "#000000", "text_color" to "#FFFFFF", "corner_radius" to 28) + ctaStyle),
        )
        dismiss?.let { doc["dismiss"] = it }
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_cta", doc) ?: error("paywall did not parse")
        // A test may render twice (two renders compared, one key changed): setContent runs once, later renders swap the
        // config, and `key` gives each its own fresh composition.
        val held = current
        if (held == null) {
            val state = androidx.compose.runtime.mutableStateOf(cfg)
            current = state
            compose.setContent {
                androidx.compose.runtime.key(state.value) {
                    PaywallScreen(config = state.value, onPlanSelected = { plan, _ -> bought += plan.id }, onRestore = {}, onDismiss = { dismissed++ })
                }
            }
        } else {
            held.value = cfg
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(500); compose.waitForIdle() }
    private fun snap(name: String) {
        val path = "build/tmp/cta-looks/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()
    private fun tapCta() { compose.onNodeWithText("Continue", useUnmergedTree = true).performClick(); settle() }

    /** The rows (first, last) holding at least `minRun` pixels near the colour, or null. */
    private fun rows(r0: Int, g0: Int, b0: Int, minRun: Int = 4): Pair<Int, Int>? {
        val img = compose.onRoot().roboBitmap("cta-looks")
        var first = -1; var last = -1
        for (y in 0 until img.height) {
            var n = 0
            for (x in 0 until img.width) {
                val px = img.getPixel(x, y)
                val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
                if (kotlin.math.abs(r - r0) < 14 && kotlin.math.abs(g - g0) < 14 && kotlin.math.abs(b - b0) < 14) n++
            }
            if (n >= minRun) { if (first < 0) first = y; last = y }
        }
        return if (first < 0) null else first to last
    }

    // ── the CTA's second line ─────────────────────────────────────────────────────────────────────────────────────

    @Test fun `a below second line is drawn under the button, outside it, and the CTA still buys`() {
        render(mapOf("cta_subtitle" to "BILLED YEARLY", "cta_subtitle_color" to "#FF00FF", "cta_subtitle_font_size" to 24, "cta_subtitle_position" to "below"))
        snap("subtitle-below")
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE_BELOW).size)
        assertEquals("nothing inside the button", 0, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE).size)
        val button = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        val line = rows(0xFF, 0x00, 0xFF) ?: error("no line drawn")
        assertTrue("the line starts below the button's last row (button $button, line $line)", line.first > button.second)
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL an unset position keeps the second line inside the button`() {
        render(mapOf("cta_subtitle" to "BILLED YEARLY", "cta_subtitle_color" to "#FF00FF", "cta_subtitle_font_size" to 24))
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE).size)
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE_BELOW).size)
        val button = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        val line = rows(0xFF, 0x00, 0xFF) ?: error("no line drawn")
        assertTrue("the line sits within the button (button $button, line $line)", line.first > button.first && line.second < button.second)
    }

    // ── the CTA's bottom edge ─────────────────────────────────────────────────────────────────────────────────────

    @Test fun `a chunky edge is drawn under the face, its width deep, and the CTA still buys`() {
        render(mapOf("border_bottom_width" to 6, "border_bottom_color" to "#FF00FF"), ctaStyle = mapOf("corner_radius" to 14))
        snap("chunky-edge")
        val face = rows(0, 0, 0, minRun = 300) ?: error("no face drawn")
        val edge = rows(0xFF, 0x00, 0xFF, minRun = 300) ?: error("no edge drawn")
        assertTrue("the edge reaches below the face (face $face, edge $edge)", edge.second > face.second)
        // xhdpi = 2 px per dp: ~12 px of edge rows below the face (rounded corners add a little).
        val below = edge.second - face.second
        assertTrue("about 6dp of edge below the face, saw $below px", below in 9..16)
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL no width draws no edge`() {
        render(mapOf("border_bottom_color" to "#FF00FF"))
        assertTrue("the harness sees the face", rows(0, 0, 0, minRun = 300) != null)
        assertEquals("no edge without a width", null, rows(0xFF, 0x00, 0xFF, minRun = 300))
    }

    @Test fun `a consent-disabled button's edge goes flat, in the fill`() {
        render(mapOf("border_bottom_width" to 6, "border_bottom_color" to "#FF00FF", "consent_text" to "I agree"))
        assertEquals("not in the edge colour while disabled", null, rows(0xFF, 0x00, 0xFF, minRun = 300))
        assertEquals(null, rows(0xFF, 0x80, 0xFF, minRun = 300))
    }

    // ── a text link's weight ──────────────────────────────────────────────────────────────────────────────────────

    private fun magentaInk(): Int {
        val img = compose.onRoot().roboBitmap("cta-looks")
        var n = 0
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (kotlin.math.abs(r - 0xFF) < 14 && g < 14 && kotlin.math.abs(b - 0xFF) < 14) n++
        }
        return n
    }
    private val link = mapOf<String, Any>("allowed" to true, "style" to "text_link", "text" to "NO THANKS", "color" to "#FF00FF")

    @Test fun `a bold text link draws heavier than the regular one, and it dismisses`() {
        render(mapOf("cta_action" to "purchase"), dismiss = link)
        val regular = magentaInk()
        render(mapOf("cta_action" to "purchase"), dismiss = link + ("font_weight" to "bold"))
        snap("text-link-bold")
        val bold = magentaInk()
        assertTrue("CONTROL the harness sees the regular link's ink ($regular)", regular > 50)
        assertTrue("bold ink $bold vs regular $regular", bold > regular * 1.15)
        compose.onNodeWithText("NO THANKS", useUnmergedTree = true).performClick(); settle()
        assertEquals(1, dismissed)
    }

    @Test fun `CONTROL normal is the regular link`() {
        render(mapOf("cta_action" to "purchase"), dismiss = link)
        val regular = magentaInk()
        render(mapOf("cta_action" to "purchase"), dismiss = link + ("font_weight" to "normal"))
        assertTrue("normal = unset", kotlin.math.abs(magentaInk() - regular) <= regular * 0.03)
    }

    @Test fun `an extra text button takes its weight`() {
        val xb = mapOf<String, Any>("text" to "NO THANKS", "action" to "dismiss", "style" to "text", "text_color" to "#FF00FF")
        render(mapOf("extra_buttons" to listOf(xb)))
        val medium = magentaInk()
        render(mapOf("extra_buttons" to listOf(xb + ("font_weight" to "bold"))))
        val bold = magentaInk()
        assertTrue("CONTROL the harness sees the label ($medium)", medium > 50)
        assertTrue("bold ink $bold vs medium $medium", bold > medium * 1.08)
    }

    // ── the CTA's shape ───────────────────────────────────────────────────────────────────────────────────────────

    /** Leftmost black x on the button's second row and on its middle row, in px. */
    private fun ends(): Pair<Int, Int> {
        val img = compose.onRoot().roboBitmap("cta-looks")
        val (top, bottom) = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        fun left(y: Int) = (0 until img.width).first { x ->
            val px = img.getPixel(x, y); ((px shr 16) and 0xFF) < 14 && ((px shr 8) and 0xFF) < 14 && (px and 0xFF) < 14
        }
        return left(top + 1) to left((top + bottom) / 2)
    }

    @Test fun `a pointed button's ends are points 14dp deep, and it still buys`() {
        render(mapOf("cta_shape" to "pointed"), ctaStyle = mapOf("corner_radius" to 0, "text_color" to "#000000"))
        snap("cta-pointed")
        val (top, mid) = ends()
        // xhdpi = 2 px per dp: 14dp = 28 px.
        assertTrue("the top edge starts ~28 px in from the point (top $top, mid $mid)", (top - mid) in 24..32)
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    /** The button's fill near its left point and its top-left shoulder, in px: what rounding the corners takes away. */
    private fun cornerInk(): Pair<Int, Int> {
        val img = compose.onRoot().roboBitmap("cta-looks")
        val (top, bottom) = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        fun black(x: Int, y: Int) = img.getPixel(x, y).let { ((it shr 16) and 0xFF) < 60 && ((it shr 8) and 0xFF) < 60 && (it and 0xFF) < 60 }
        val mid = (top + bottom) / 2
        val point = (0 until img.width).first { black(it, mid) }
        val shoulder = (0 until img.width).first { black(it, top + 1) }
        return point to shoulder
    }

    @Test fun `cta_point_corner_radius rounds a pointed button's corners, and its own corner radius does not`() {
        render(mapOf("cta_shape" to "pointed", "cta_point_corner_radius" to 16), ctaStyle = mapOf("corner_radius" to 12, "text_color" to "#000000"))
        snap("cta-pointed-rounded")
        val (point, shoulder) = cornerInk()
        println("[cta-point] rounded 16: point=$point shoulder=$shoulder")
        // 16dp rounds the point in by 16 x 0.118 = 1.9dp and starts the top edge 16 x 0.618 = 9.9dp later (2 px per dp).
        assertTrue("the top edge starts later than a sharp button's 28 px (${shoulder - point})", shoulder - point in 34..48)
    }

    @Test fun `CONTROL a pointed button's own corner radius leaves it sharp`() {
        render(mapOf("cta_shape" to "pointed"), ctaStyle = mapOf("corner_radius" to 12, "text_color" to "#000000"))
        val (point, shoulder) = cornerInk()
        println("[cta-point] sharp: point=$point shoulder=$shoulder")
        assertTrue("the sharp outline (${shoulder - point})", shoulder - point in 24..30)
    }

    @Test fun `CONTROL a rounded square button has straight ends`() {
        render(emptyMap(), ctaStyle = mapOf("corner_radius" to 0, "text_color" to "#000000"))
        val (top, mid) = ends()
        assertTrue("radius 0: the top row starts where the middle does (top $top, mid $mid)", kotlin.math.abs(top - mid) <= 1)
    }

    @Test fun `a pointed button's chunky edge follows the points`() {
        render(mapOf("cta_shape" to "pointed", "border_bottom_width" to 6, "border_bottom_color" to "#FF00FF"),
            ctaStyle = mapOf("corner_radius" to 0, "text_color" to "#000000"))
        snap("cta-pointed-edge")
        val face = rows(0, 0, 0, minRun = 300) ?: error("no face")
        val edge = rows(0xFF, 0x00, 0xFF, minRun = 100) ?: error("no edge")
        assertTrue("the edge shows below the face (face $face, edge $edge)", edge.second > face.second)
    }

    // ── the CTA's height ──────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `cta_height sizes the button face, clamped, and the short CTA still buys`() {
        // xhdpi: 1dp = 2px. The black face's rows, read off the pixels.
        render(mapOf("cta_height" to 44))
        snap("cta-height-44")
        val short = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        val shortRows = short.second - short.first + 1
        assertTrue("a 44dp face is ~88px tall (got $shortRows)", shortRows in 84..92)
        tapCta()
        assertEquals(listOf("y"), bought)

        render(mapOf("cta_height" to 200))
        val tall = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        assertTrue("200 clamps to 80dp, ~160px (got ${tall.second - tall.first + 1})", (tall.second - tall.first + 1) in 156..164)
    }

    @Test fun `CONTROL unset cta_height keeps today's 56dp face`() {
        render(emptyMap())
        val face = rows(0, 0, 0, minRun = 300) ?: error("no button drawn")
        assertTrue("unset = 56dp, ~112px (got ${face.second - face.first + 1})", (face.second - face.first + 1) in 108..116)
    }

    // ── the close glyph's background ──────────────────────────────────────────────────────────────────────────────

    /** Pixels inside the close glyph's backing box near the colour (xhdpi: 2px per dp). */
    private fun glyphBoxCount(r0: Int, g0: Int, b0: Int, tol: Int = 20): Int {
        val bx = compose.onNodeWithTag(PaywallPurchaseElements.TAG_DISMISS_GLYPH, useUnmergedTree = true).getBoundsInRoot()
        val img = compose.onRoot().roboBitmap("cta-looks")
        var n = 0
        for (y in (bx.top.value * 2).toInt() until (bx.bottom.value * 2).toInt().coerceAtMost(img.height))
            for (x in (bx.left.value * 2).toInt() until (bx.right.value * 2).toInt().coerceAtMost(img.width)) {
                val px = img.getPixel(x, y)
                if (kotlin.math.abs(((px shr 16) and 0xFF) - r0) < tol && kotlin.math.abs(((px shr 8) and 0xFF) - g0) < tol && kotlin.math.abs((px and 0xFF) - b0) < tol) n++
            }
        return n
    }
    private val close = mapOf("allowed" to true, "style" to "x_button", "color" to "#FF00FF", "size" to 16)

    @Test fun `CONTROL unset draws the translucent disc behind the X`() {
        render(emptyMap(), dismiss = close)
        // Black at 30% over white: ~(179,179,179). The harness can SEE the disc, so its absence below means something.
        assertTrue("the disc is drawn", glyphBoxCount(179, 179, 179) > 200)
    }

    @Test fun `glyph_background none draws the bare glyph and the close still dismisses`() {
        render(emptyMap(), dismiss = close + ("glyph_background" to "none"))
        snap("dismiss-none")
        assertEquals("no disc pixels", 0, glyphBoxCount(179, 179, 179, tol = 10))
        assertTrue("the magenta X is drawn", glyphBoxCount(0xFF, 0x00, 0xFF) > 10)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_DISMISS_GLYPH, useUnmergedTree = true).performClick(); settle()
        assertEquals(1, dismissed)
    }

    @Test fun `glyph_background ring draws an outline in the glyph colour, no fill`() {
        render(emptyMap(), dismiss = close + ("glyph_background" to "ring") + ("glyph" to "ellipsis"))
        snap("dismiss-ring-ellipsis")
        assertEquals("no disc pixels", 0, glyphBoxCount(179, 179, 179, tol = 10))
        assertTrue("the ring and dots are magenta", glyphBoxCount(0xFF, 0x00, 0xFF) > 60)
        assertEquals("the ellipsis glyph, not the X", 1, compose.onAllNodesWithText("\u22EF", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // ── consent_dims_cta ──────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `consent_dims_cta false draws the gated CTA solid, it stays gated, and a circular 32dp box ticks it`() {
        render(mapOf("consent_text" to "I agree", "consent_checkbox_shape" to "circle", "consent_checkbox_size" to 32, "consent_dims_cta" to false))
        snap("consent-solid-circle")
        assertTrue("the unticked-gated CTA is solid black", rows(0, 0, 0, minRun = 300) != null)
        val box = compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).getBoundsInRoot()
        assertEquals(32f, (box.right - box.left).value, 0.5f)
        tapCta()
        assertEquals("still gated: nothing bought", emptyList<String>(), bought)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).performClick(); settle()
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL unset fades the gated CTA and keeps the 22dp box`() {
        render(mapOf("consent_text" to "I agree"))
        assertEquals("no solid black face while gated", null, rows(0, 0, 0, minRun = 300))
        assertTrue("the faded face (~50% black)", rows(0x80, 0x80, 0x80, minRun = 300) != null)
        val box = compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).getBoundsInRoot()
        assertEquals(22f, (box.right - box.left).value, 0.5f)
    }

    // ── the consent box ring ──────────────────────────────────────────────────────────────────────────────────────

    /** The longest run of near-magenta pixels along the consent box's middle row, from its left edge (the ring's width in px). */
    private fun magentaRingRun(): Int {
        val box = compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val img = compose.onRoot().roboBitmap("cta-looks")
        val y = ((box.top + box.bottom) / 2).toInt()
        var best = 0; var run = 0
        for (x in box.left.toInt() until box.right.toInt().coerceAtMost(img.width)) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (r > 200 && g < 80 && b > 200) { run++; best = maxOf(best, run) } else run = 0
        }
        return best
    }

    @Test fun `an authored ring colour and width draw the unticked box, and ticking it still buys`() {
        render(mapOf("consent_text" to "I agree", "consent_checkbox_border_color" to "#FF00FF", "consent_checkbox_border_width" to 4))
        snap("consent-ring-magenta-4")
        // 4dp at the test density (2x) is ~8px; anti-aliasing may eat one edge pixel.
        val ring = magentaRingRun()
        assertTrue("a ~8px magenta ring, got $ring", ring in 6..9)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).performClick(); settle()
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL an unset ring draws no magenta, and a thin authored one is thinner`() {
        render(mapOf("consent_text" to "I agree"))
        assertEquals(0, magentaRingRun())
        render(mapOf("consent_text" to "I agree", "consent_checkbox_border_color" to "#FF00FF", "consent_checkbox_border_width" to 1))
        val thin = magentaRingRun()
        assertTrue("a ~2px magenta ring, got $thin", thin in 1..3)
    }

    // ── the pinned fade ───────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `pinned_fade_color paints the group and fades the body above it, and the CTA still buys`() {
        render(mapOf("pinned_fade_color" to "#0000FF", "pinned_fade_height" to 100))
        snap("pinned-fade")
        val zone = compose.onNodeWithTag(PaywallPurchaseElements.TAG_PINNED_FADE, useUnmergedTree = true).getBoundsInRoot()
        val img = compose.onRoot().roboBitmap("cta-looks")
        val x = img.width / 2
        fun blue(yDp: Float, at: Int = x) = img.getPixel(at, (yDp * 2).toInt()) and 0xFF
        fun red(yDp: Float, at: Int = x) = (img.getPixel(at, (yDp * 2).toInt()) shr 16) and 0xFF
        // Inside the group, BESIDE the CTA: the authored colour. Sampled in the 20dp side margin (x 10px), since
        // the group's top is the CTA's top and the centre column there is the button's own face.
        assertTrue("the group sits on blue (red ${red(zone.top.value + 4, 10)}, blue ${blue(zone.top.value + 4, 10)})",
            red(zone.top.value + 4, 10) < 30 && blue(zone.top.value + 4, 10) > 220)
        val mid = red(zone.top.value - 50)
        assertTrue("half-faded 50dp above (red $mid)", mid in 90..170)
        assertTrue("white well above the fade", red(zone.top.value - 110) > 240)
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL unset draws no fade`() {
        render(emptyMap())
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_PINNED_FADE).size)
    }

    // ── the disabled CTA colours ──────────────────────────────────────────────────────────────────────────────────

    @Test fun `authored disabled colours draw the consent-gated CTA grey with a grey label, unfaded, until ticked`() {
        render(mapOf("consent_text" to "I agree", "cta_disabled_bg_color" to "#9E9EA0", "cta_disabled_text_color" to "#FF00FF"))
        snap("cta-disabled-colours")
        assertTrue("the gated face is the authored grey at full strength", rows(0x9E, 0x9E, 0xA0, minRun = 300) != null)
        assertTrue("the gated label is the authored ink", rows(0xFF, 0x00, 0xFF, minRun = 2) != null)
        assertEquals("CONTROL in the same frame: no black face while gated", null, rows(0, 0, 0, minRun = 300))
        tapCta()
        assertEquals("still gated: nothing bought", emptyList<String>(), bought)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).performClick(); settle()
        assertTrue("ticked: the enabled black face is back", rows(0, 0, 0, minRun = 300) != null)
        assertEquals("ticked: the gated ink is gone", null, rows(0xFF, 0x00, 0xFF, minRun = 2))
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL unset the consent-gated CTA keeps its faded own colours`() {
        render(mapOf("consent_text" to "I agree"))
        assertEquals("no authored grey face", null, rows(0x9E, 0x9E, 0xA0, minRun = 300))
        assertTrue("the faded face (~50% black)", rows(0x80, 0x80, 0x80, minRun = 300) != null)
    }
}
