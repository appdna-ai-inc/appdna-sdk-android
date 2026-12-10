package ai.appdna.sdk.paywalls

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

/**
 * Plan-card and pinned-group layouts found by rebuilding real paywalls, RENDERED through the real `PaywallScreen`:
 * the selection circle before the plan (`radio_position: leading`) or not at all (`none`) in its authored colours, a
 * badge at the name row's trailing edge inside the card (`badge_position: trailing`), a footer-row Restore that keeps
 * its one line beside a long note chip, a `text_link` dismiss inked for the pinned panel it sits on, and a minimal
 * testimonial's author as a pill. Pixels are read off the Roborazzi frame. Each test carries its control. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallLayoutCausesRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val plans = listOf(
        mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
            "use_store_price" to false, "is_default" to true, "badge" to "SAVE 40%"),
        mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99",
            "use_store_price" to false, "is_default" to false),
    )

    private fun render(sections: List<Map<String, Any>>, dismiss: Map<String, Any>? = null, page: String = "#FFFFFF", layoutExtra: Map<String, Any> = emptyMap()) {
        val doc = mutableMapOf<String, Any>(
            "id" to "pw_layout", "name" to "Layout causes",
            "background" to mapOf("type" to "color", "value" to page),
            "sections" to sections,
            "cta" to mapOf("text" to "Continue"),
        )
        if (dismiss != null) doc["dismiss"] = dismiss
        if (layoutExtra.isNotEmpty()) doc["layout"] = mapOf("type" to "stack", "sections" to sections,
            "background" to mapOf("type" to "color", "value" to page)) + layoutExtra
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_layout", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun plansSection(extra: Map<String, Any>) =
        mapOf("id" to "p", "type" to "plans", "data" to (mapOf<String, Any>("plans" to plans) + extra))

    private fun bounds(tag: String): List<Rect> =
        compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun textBounds(text: String): Rect =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot

    /** The Roborazzi frame of the whole screen, read back as pixels. */
    private fun frame(name: String): Bitmap {
        val path = "build/tmp/paywall-layout-causes/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    /** How many pixels inside [r] are within [tol] of [hex] on every channel. */
    private fun count(img: Bitmap, r: Rect, hex: String, tol: Int = 40): Int {
        val want = Integer.parseInt(hex.removePrefix("#"), 16)
        var n = 0
        for (y in r.top.toInt().coerceAtLeast(0) until r.bottom.toInt().coerceAtMost(img.height))
            for (x in r.left.toInt().coerceAtLeast(0) until r.right.toInt().coerceAtMost(img.width)) {
                val p = img.getPixel(x, y)
                if (Math.abs(((p shr 16) and 255) - ((want shr 16) and 255)) <= tol &&
                    Math.abs(((p shr 8) and 255) - ((want shr 8) and 255)) <= tol &&
                    Math.abs((p and 255) - (want and 255)) <= tol) n++
            }
        return n
    }

    // ── radio_position ─────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `radio_position leading draws each stacked card's circle before the plan name, in radio_color`() {
        render(listOf(plansSection(mapOf("radio_position" to "leading", "radio_color" to "#1E40FF", "radio_unselected_color" to "#FF2D55"))))
        val leading = bounds(PLAN_SELECTION_CIRCLE_LEADING_TAG)
        assertEquals("one leading circle per card", 2, leading.size)
        assertEquals("no trailing circle", 0, bounds(PLAN_SELECTION_CIRCLE_TAG).size)
        val name = textBounds("Annual")
        assertTrue("the circle sits left of the name (${leading[0]} vs $name)", leading[0].right <= name.left)
        val img = frame("radio-leading")
        assertTrue("the selected circle is drawn in radio_color", count(img, leading[0], "#1E40FF") > 20)
        assertTrue("the unselected ring is drawn in radio_unselected_color", count(img, leading[1], "#FF2D55") > 10)
    }

    @Test fun `CONTROL unset radio_position keeps the trailing circle right of the name`() {
        render(listOf(plansSection(emptyMap())))
        assertEquals(0, bounds(PLAN_SELECTION_CIRCLE_LEADING_TAG).size)
        val trailing = bounds(PLAN_SELECTION_CIRCLE_TAG)
        assertEquals(2, trailing.size)
        assertTrue(trailing[0].left >= textBounds("Annual").right)
    }

    @Test fun `radio_position none draws no circle`() {
        render(listOf(plansSection(mapOf("radio_position" to "none"))))
        assertEquals(0, bounds(PLAN_SELECTION_CIRCLE_LEADING_TAG).size)
        assertEquals(0, bounds(PLAN_SELECTION_CIRCLE_TAG).size)
        assertTrue("the plans still draw", bounds(PLAN_SELECTION_CIRCLE_TAG).isEmpty() && textBounds("Monthly").width > 0)
    }

    @Test fun `grouped_list with radio_position leading draws the row circle before the name`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "grouped_list", "radio_position" to "leading"))))
        val leading = bounds(GroupedPlanListTags.CIRCLE_LEADING)
        assertEquals(2, leading.size)
        assertEquals(0, bounds(GroupedPlanListTags.CIRCLE).size)
        assertTrue(leading[1].right <= textBounds("Monthly").left)
    }

    @Test fun `CONTROL grouped_list unset keeps the circle after the price`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "grouped_list"))))
        val trailing = bounds(GroupedPlanListTags.CIRCLE)
        assertEquals(2, trailing.size)
        assertTrue(trailing[1].left >= textBounds("\$9.99").right)
    }

    // ── badge_position: trailing ───────────────────────────────────────────────────────────────────────────────

    @Test fun `badge_position trailing draws the badge inside the card at the name row's trailing edge`() {
        render(listOf(plansSection(mapOf("radio_position" to "leading", "badge_position" to "trailing"))))
        val badge = bounds(PLAN_BADGE_TRAILING_TAG)
        assertEquals(1, badge.size)
        val name = textBounds("Annual")
        val circle = bounds(PLAN_SELECTION_CIRCLE_LEADING_TAG)[0]
        assertTrue("on the name's row", badge[0].top < name.bottom && badge[0].bottom > name.top)
        assertTrue("towards the trailing edge, well right of the name", badge[0].left > name.right + 80f)
        assertTrue("inside the card, not straddling its top edge (badge top ${badge[0].top}, circle top ${circle.top})",
            badge[0].top >= circle.top - 24f)
    }

    // ── footer row Restore ─────────────────────────────────────────────────────────────────────────────────────

    @Test fun `a footer-row Restore keeps its whole one line beside a long note chip`() {
        render(listOf(plansSection(emptyMap()), mapOf("id" to "c", "type" to "cta", "data" to mapOf(
            "footer_note_text" to "Use eligible pre-tax health savings funds", "footer_note_icon" to "check-circle",
            "show_restore" to true, "restore_text" to "Restore purchase", "restore_position" to "footer_row"))))
        frame("footer-row-long-note")
        val node = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_RESTORE_FOOTER, useUnmergedTree = true).fetchSemanticsNodes().single()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.single()
        // `hasVisualOverflow` is not the measure here: a `softWrap = false` Text lays its paragraph out at the
        // row's whole width (620px) and sizes itself to the line (203px), so `didOverflowWidth` reads true while every
        // glyph is drawn. Clipped means the line's right edge runs past the box the Text drew (the old "Restore purchas").
        val lineRight = layout.getLineRight(0)
        assertTrue("Restore is not clipped (line 0 ends at char ${layout.getLineEnd(0, visibleEnd = true)} of " +
            "${layout.layoutInput.text.length}, at ${lineRight}px in a ${layout.size.width}px box)",
            layout.getLineEnd(0, visibleEnd = true) == layout.layoutInput.text.length && lineRight <= layout.size.width + 0.5f)
        assertFalse("Restore is not ellipsized", layout.isLineEllipsized(0))
        assertEquals("one line", 1, layout.lineCount)
        val chip = bounds(PaywallPurchaseElements.TAG_FOOTER_NOTE).single()
        assertTrue("the chip gave way: it ends before Restore starts", chip.right <= node.boundsInRoot.left)
    }

    // ── text_link dismiss ink ──────────────────────────────────────────────────────────────────────────────────

    private fun panelPaywall(dismissColor: String?) = render(
        listOf(plansSection(emptyMap()), mapOf("id" to "c", "type" to "cta", "data" to mapOf("pinned_panel_color" to "#FFFFFF", "pinned_panel_radius" to 0))),
        dismiss = mapOf("allowed" to true, "type" to "text_link", "style" to "text_link") + (dismissColor?.let { mapOf("color" to it) } ?: emptyMap()),
        page = "#101830",
    )

    @Test fun `on a white pinned panel the text_link dismiss is inked dark, not the dark page's white`() {
        panelPaywall(null)
        val r = bounds(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS).single()
        val img = frame("dismiss-on-panel")
        // the ink is the readable dark at 60% over the white panel, about #70747D at its darkest, so the
        // tolerance is 145 (was 120, just under it). The defect this guards, ink read off the dark page, is white at 60%
        // over white: no pixel in the box is anywhere near this dark.
        assertTrue("dark glyph pixels on the white panel", count(img, r, "#000000", tol = 145) > 20)
    }

    @Test fun `an authored dismiss colour inks the text_link`() {
        panelPaywall("#1E40FF")
        val r = bounds(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS).single()
        val img = frame("dismiss-authored")
        assertTrue(count(img, r, "#1E40FF", tol = 60) > 20)
    }

    @Test fun `CONTROL without a panel the text_link is read off the dark page - light glyphs`() {
        render(listOf(plansSection(emptyMap()), mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())),
            dismiss = mapOf("allowed" to true, "type" to "text_link", "style" to "text_link"), page = "#101830")
        val r = bounds(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS).single()
        val img = frame("dismiss-page")
        assertTrue(count(img, r, "#FFFFFF", tol = 110) > 20)
    }

    // ── testimonial author pill ────────────────────────────────────────────────────────────────────────────────

    private fun testimonial(extra: Map<String, Any>) = render(listOf(mapOf("id" to "t", "type" to "testimonial", "data" to (mapOf<String, Any>(
        "layout" to "minimal", "quote" to "A synthetic quote about the product.", "author_name" to "reader_01") + extra)), plansSection(emptyMap())))

    @Test fun `author_bg_color draws the minimal author as a pill of that colour, without the dash`() {
        testimonial(mapOf("author_bg_color" to "#00C2A8"))
        val pill = bounds(TESTIMONIAL_AUTHOR_PILL_TAG).single()
        assertTrue("the name itself, no dash", compose.onAllNodesWithText("reader_01", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        val img = frame("author-pill")
        assertTrue("the capsule is filled", count(img, pill, "#00C2A8", tol = 20) > (pill.width * pill.height * 0.4f).toInt())
    }

    @Test fun `CONTROL without author_bg_color the author is the dash caption`() {
        testimonial(emptyMap())
        assertEquals(0, bounds(TESTIMONIAL_AUTHOR_PILL_TAG).size)
        assertEquals(1, bounds(TESTIMONIAL_MINIMAL_AUTHOR_TAG).size)
    }

    // ── carousel_cards name_row ────────────────────────────────────────────────────────────────────────────────

    @Test fun `carousel_card_layout name_row draws a left-aligned large name with no price`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "carousel_cards", "carousel_card_layout" to "name_row"))))
        val cards = bounds(TAG_CAROUSEL_NAME_ROW)
        assertTrue("a name_row card is drawn", cards.isNotEmpty())
        val name = textBounds("Annual")
        assertTrue("the name starts at the card's leading edge (name ${name.left}, card ${cards[0].left})", name.left - cards[0].left < 140f)
        assertTrue("a large name: ${name.height}px", name.height > 26f * 2)
        assertTrue("no price line in the card", compose.onAllNodesWithText("\$59.99", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun `CONTROL carousel_cards unset keeps the price card`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "carousel_cards"))))
        assertEquals(0, bounds(TAG_CAROUSEL_NAME_ROW).size)
        assertTrue(compose.onAllNodesWithText("\$59.99", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `a text_link draws its authored dismiss text`() {
        render(listOf(plansSection(emptyMap()), mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())),
            dismiss = mapOf("allowed" to true, "type" to "text_link", "style" to "text_link", "text" to "NO THANKS"))
        assertTrue(compose.onAllNodesWithText("NO THANKS", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("No thanks", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }

    // ── header top inset ───────────────────────────────────────────────────────────────────────────────────────

    private fun headerGap(headerFirst: Boolean): Float {
        val spacer = mapOf("id" to "s", "type" to "spacer", "data" to mapOf("spacer_height" to 100))
        val header = mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "A synthetic headline"))
        render(if (headerFirst) listOf(header, spacer, plansSection(emptyMap())) else listOf(spacer, header, plansSection(emptyMap())))
        return textBounds("A synthetic headline").top
    }

    @Test fun `a header below another section keeps its 40dp above the title`() {
        val below = headerGap(headerFirst = false)
        // measured from the close control's reserve (a spacer first does not own the top corner, so the body
        // starts below the close button) rather than from the screen top, which the old bound assumed. Below the reserve
        // come the 100dp spacer (no layout spacing around a spacer, as the console draws it: paywall_spacer_spacing), the
        // header's 40dp and its own few dp: about 48dp past the spacer.
        // xhdpi: 2 px per dp.
        // The reserve ends 8dp under the close control's bottom (`PaywallHeaderInset.closeControlBottom` + 8).
        val closeBottom = compose.onAllNodesWithContentDescription("Close", substring = true, ignoreCase = true, useUnmergedTree = true)
            .fetchSemanticsNodes().maxOfOrNull { it.boundsInRoot.bottom } ?: error("no close control")
        val reserveBottom = closeBottom + 8f * 2f
        val pastSpacer = below - reserveBottom - 100f * 2f
        assertTrue("title top ${below}px, ${pastSpacer / 2f}dp past the spacer (close bottom ${closeBottom}px, " +
            "reserve nodes ${bounds(PAYWALL_CLOSE_RESERVE_TAG)})", pastSpacer in (40f * 2f)..(64f * 2f))
    }

    // ── balanced header wrap ───────────────────────────────────────────────────────────────────────────────────

    @Test fun `a two-line header title wraps balanced, not with one word alone on the second line`() {
        render(listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Take control of every dollar", "text_wrap" to "balance")), plansSection(emptyMap())))
        val node = compose.onAllNodesWithText("Take control of every dollar", useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.first()
        assertEquals("two lines", 2, layout.lineCount)
        val first = layout.getLineRight(0) - layout.getLineLeft(0)
        val second = layout.getLineRight(1) - layout.getLineLeft(1)
        assertTrue("balanced: line 2 is ${second}px against line 1 ${first}px", second >= first * 0.5f)
    }

    // ── layout.scroll_cue ──────────────────────────────────────────────────────────────────────────────────────

    private fun longBody(layoutExtra: Map<String, Any>) {
        val items = (1..30).map { mapOf("icon" to "star", "title" to "Synthetic benefit $it") }
        render(listOf(mapOf("id" to "f", "type" to "features", "data" to mapOf("items" to items)), plansSection(emptyMap()),
            mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())), page = "#0B1026", layoutExtra = layoutExtra)
    }

    @Test fun `layout scroll_cue false draws no cue on an overflowing body`() {
        longBody(mapOf("scroll_cue" to false))
        assertEquals(0, bounds("paywall-scroll-cue").size)
    }

    @Test fun `CONTROL the same overflowing body with scroll_cue unset draws the cue`() {
        longBody(emptyMap())
        assertEquals(1, bounds("paywall-scroll-cue").size)
    }
}
