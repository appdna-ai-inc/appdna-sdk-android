package ai.appdna.sdk.paywalls

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.getOrNull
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
 * RENDERED through the real `PaywallScreen` and OPERATED: a consent checkbox gates the CTA (a tap before ticking
 * buys nothing, after ticking buys the selected plan), header text names the selected plan's price and per-month
 * figure and follows a plan tap, the CTA draws a second line, and a timeline draws icon discs. Each test carries its
 * control. Synthetic products and copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallPurchaseElementsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val plans = listOf(
        mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "period" to "year",
            "use_store_price" to false, "is_default" to true, "trial" to mapOf("duration_days" to 14, "label" to "14 days free")),
        mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99", "period" to "month",
            "use_store_price" to false, "is_default" to false),
    )

    private val bought = mutableListOf<String>()

    private fun render(ctaConfig: Map<String, Any>, extra: List<Map<String, Any>> = emptyList()) {
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_purchase",
            mapOf(
                "id" to "pw_purchase", "name" to "Purchase elements",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(
                    mapOf("id" to "h", "type" to "header", "data" to mapOf(
                        "title" to "Try it free",
                        "subtitle" to "First {{plan.trial_days}} days free, then {{plan.price}} ({{plan.price_per_month}}/month)",
                    )),
                    mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans)),
                ) + extra + listOf(mapOf("id" to "c", "type" to "cta", "data" to ctaConfig)),
                "cta" to mapOf("text" to "Start trial"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent {
            PaywallScreen(config = cfg, onPlanSelected = { plan, _ -> bought += plan.id }, onRestore = {}, onDismiss = {})
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(500); compose.waitForIdle() }
    private fun snap(name: String) {
        val path = "build/tmp/purchase-elements/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun has(text: String, substring: Boolean = false) =
        compose.onAllNodesWithText(text, substring = substring, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tapCta() { compose.onNodeWithText("Start trial", substring = true, useUnmergedTree = true).performClick(); settle() }

    @Test fun `the consent checkbox gates the CTA until it is ticked`() {
        render(mapOf("consent_text" to "I agree to the terms of renewal", "cta_subtitle" to "Cancel anytime"))
        snap("consent-unticked")
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_CONSENT_BOX).size)
        tapCta()
        assertEquals("a tap before ticking buys nothing", emptyList<String>(), bought)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).performClick(); settle()
        snap("consent-ticked")
        tapCta()
        assertEquals("after ticking, the CTA buys the selected plan", listOf("y"), bought)
    }

    @Test fun `tapping the consent words ticks the box when they hold no link`() {
        render(mapOf("consent_text" to "I agree to the terms of renewal"))
        compose.onNodeWithText("I agree to the terms of renewal", useUnmergedTree = true).performClick(); settle()
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL without consent_text the CTA buys at once and no box is drawn`() {
        render(emptyMap())
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_CONSENT_BOX).size)
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE).size)
        tapCta()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `plan tokens name the selected plan and follow a plan tap`() {
        render(mapOf("cta_subtitle" to "then {{plan.price}} per {{plan.period}}"))
        assertTrue("annual header", has("First 14 days free, then \$59.99 (\$5.00/month)"))
        assertTrue("annual subline", has("then \$59.99 per year"))
        assertTrue("the literal token is never drawn", !has("{{plan.", substring = true))
        compose.onNodeWithText("Monthly", useUnmergedTree = true).performClick(); settle()
        snap("tokens-monthly")
        assertTrue("monthly header: no trial, so the days go", has("First days free, then \$9.99 (\$9.99/month)"))
        assertTrue("monthly subline", has("then \$9.99 per month"))
    }

    @Test fun `the CTA draws its second line`() {
        render(mapOf("cta_subtitle" to "Cancel anytime", "cta_subtitle_color" to "#FFEEAA"))
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_CTA_SUBTITLE).size)
        assertTrue(has("Cancel anytime"))
    }

    @Test fun `an icon_disc timeline draws one disc per item, the dot timeline none`() {
        val items = listOf(
            mapOf("title" to "Today", "subtitle" to "Full access", "icon" to "lock", "icon_bg_color" to "#F97316"),
            mapOf("title" to "Day 12", "subtitle" to "A reminder", "icon" to "bell", "icon_bg_color" to "#FB923C"),
            mapOf("title" to "Day 14", "subtitle" to "You are charged", "icon" to "star", "icon_bg_color" to "#8B5CF6"),
        )
        render(emptyMap(), listOf(mapOf("id" to "t", "type" to "timeline", "data" to mapOf(
            "marker_style" to "icon_disc",
            "connector_gradient" to mapOf("stops" to listOf(mapOf("color" to "#F97316", "position" to 0), mapOf("color" to "#8B5CF6", "position" to 100))),
            "items" to items,
        ))))
        snap("timeline-icon-disc")
        assertEquals(3, tagged(PaywallPurchaseElements.TAG_TIMELINE_DISC).size)
        assertTrue(has("You are charged"))
    }

    @Test fun `CONTROL a timeline without marker_style draws no disc`() {
        render(emptyMap(), listOf(mapOf("id" to "t", "type" to "timeline", "data" to mapOf(
            "items" to listOf(mapOf("title" to "Today", "icon" to "lock")),
        ))))
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_TIMELINE_DISC).size)
        assertTrue(has("Today"))
    }

    @Test fun `legal text draws its bold as bold, not as asterisks, and keeps its link`() {
        render(emptyMap(), listOf(mapOf("id" to "l", "type" to "legal", "data" to mapOf(
            "text" to "**Auto-renews.** See the [Terms](https://example.com/terms)",
        ))))
        snap("legal-bold")
        assertTrue("the words are drawn", has("Auto-renews. See the Terms"))
        assertTrue("no literal markers", !has("**", substring = true))
        val annotated = buildAnnotatedStringWithLinks("**Auto-renews.** See the [Terms](https://example.com/terms)", null)
        assertTrue("the bold run", annotated.spanStyles.any { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold })
        assertEquals("the link", "https://example.com/terms", annotated.getStringAnnotations("URL", 0, annotated.length).single().item)
    }

    @Test fun `CONTROL legal text with a link alone is drawn by the legal parser as before`() {
        val annotated = buildAnnotatedStringWithLinks("See the [Terms](terms) and 5 * 3", null)
        assertEquals("See the Terms and 5 * 3", annotated.text)
        assertEquals("terms", annotated.getStringAnnotations("URL", 0, annotated.length).single().item)
    }

    // ── : restore placement, footer row, trailing price, bottom badge strip, plan-bound features ──

    private var restored = 0

    private fun render2(plansData: Map<String, Any>, ctaConfig: Map<String, Any>, extra: List<Map<String, Any>> = emptyList(), dismiss: Map<String, Any>? = null) {
        val doc = mutableMapOf<String, Any>(
            "id" to "pw_r2", "name" to "Round two",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to plansData)) + extra +
                listOf(mapOf("id" to "c", "type" to "cta", "data" to ctaConfig)),
            "cta" to mapOf("text" to "Start trial"),
        )
        dismiss?.let { doc["dismiss"] = it }
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_r2", doc) ?: error("paywall did not parse")
        compose.setContent {
            PaywallScreen(config = cfg, onPlanSelected = { plan, _ -> bought += plan.id }, onRestore = { restored++ }, onDismiss = {})
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun weekPlans(extra: Map<String, Any> = emptyMap()) = mapOf<String, Any>("plans" to listOf(
        mapOf("id" to "w", "product_id" to "app.synthetic.week", "label" to "Weekly", "price_display" to "\$6.98", "period" to "per week",
            "use_store_price" to false, "is_default" to false, "description" to "\$6.98 per week",
            "features" to listOf("Offline mode")),
        mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Annually", "price_display" to "\$0.60", "period" to "per week",
            "use_store_price" to false, "is_default" to true, "description" to "\$28.98 per year", "badge" to "SPECIAL OFFER",
            "features" to listOf("Offline mode", "Extra themes")),
    )) + extra

    @Test fun `restore at the top right draws one Restore, in the corner, and it restores`() {
        render2(weekPlans(), mapOf("show_restore" to true, "restore_text" to "Restore", "restore_position" to "top_right"),
            dismiss = mapOf("allowed" to true, "position" to "top_right"))
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        snap("restore-top-right")
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_RESTORE_TOP).size)
        assertEquals("Restore is drawn once, not also under the CTA", 1,
            compose.onAllNodesWithText("Restore", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_RESTORE_TOP, useUnmergedTree = true).performClick(); settle()
        assertEquals(1, restored)
    }

    @Test fun `CONTROL restore below keeps today's place and no corner link`() {
        render2(weekPlans(), mapOf("show_restore" to true, "restore_text" to "Restore"))
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_RESTORE_TOP).size)
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_FOOTER_NOTE).size)
        assertTrue(has("Restore"))
    }

    @Test fun `the footer row holds the note chip and Restore side by side`() {
        render2(weekPlans(), mapOf("show_restore" to true, "restore_text" to "Restore purchase", "restore_position" to "footer_row",
            "footer_note_text" to "Pay with a benefits card", "footer_note_icon" to "check-circle"))
        snap("footer-row")
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_FOOTER_NOTE).size)
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_RESTORE_FOOTER).size)
        val note = compose.onNodeWithTag(PaywallPurchaseElements.TAG_FOOTER_NOTE, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val restore = compose.onNodeWithTag(PaywallPurchaseElements.TAG_RESTORE_FOOTER, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("side by side: the same row", kotlin.math.abs(note.center.y - restore.center.y) < 12f)
        assertTrue("the note on the left", note.right <= restore.left)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_RESTORE_FOOTER, useUnmergedTree = true).performClick(); settle()
        assertEquals(1, restored)
    }

    @Test fun `a trailing stacked price draws the price over its period at the row's end`() {
        render2(weekPlans(mapOf("price_layout" to "trailing_stacked")), emptyMap())
        snap("price-trailing-stack")
        assertEquals(2, tagged(PaywallPurchaseElements.TAG_PRICE_TRAILING).size)
        val price = compose.onNodeWithText("\$0.60", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val period = compose.onAllNodesWithText("per week", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top > price.top }.minBy { it.top }
        assertTrue("end-aligned with the price", kotlin.math.abs(period.right - price.right) < 2f)
        assertTrue("the period sits under the price", period.top >= price.bottom - 1f)
    }

    // One setContent per test (Compose's rule), so the grouped list is its own test.
    @Test fun `a trailing stacked price in the grouped list draws the period under the price`() {
        render2(weekPlans(mapOf("price_layout" to "trailing_stacked", "plan_display_style" to "grouped_list")), emptyMap())
        snap("price-trailing-grouped")
        val price = compose.onNodeWithText("\$0.60", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val period = compose.onAllNodesWithText("per week", useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top > price.top }.minBy { it.top }
        assertTrue("the period sits under the price", period.top >= price.bottom - 1f)
    }

    @Test fun `CONTROL the inline price has no trailing column`() {
        render2(weekPlans(), emptyMap())
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_PRICE_TRAILING).size)
    }

    @Test fun `a bottom banner badge is a strip under the card, not a corner pill`() {
        render2(weekPlans(mapOf("badge_position" to "bottom-banner", "badge_icon" to "fire")), emptyMap())
        snap("badge-bottom-banner")
        assertEquals(1, tagged(PaywallPurchaseElements.TAG_BADGE_BOTTOM_BANNER).size)
        assertEquals("no corner pill", 0, tagged(PaywallPlanBadge.TEST_TAG).size)
        assertTrue(has("SPECIAL OFFER"))
    }

    @Test fun `a plan-bound feature list follows the selected plan`() {
        val items = listOf(mapOf("title" to "Offline mode"), mapOf("title" to "Extra themes"), mapOf("title" to "Cloud sync"))
        render2(weekPlans(), emptyMap(), listOf(
            mapOf("id" to "fx", "type" to "features", "data" to mapOf("plan_filter" to "excluded", "items" to items)),
            mapOf("id" to "fi", "type" to "features", "data" to mapOf("plan_filter" to "included", "items" to items)),
        ))
        snap("features-annual")
        assertTrue("annual includes extra themes", has("Extra themes"))
        assertEquals("cloud sync once: in the not-included list", 1,
            compose.onAllNodesWithText("Cloud sync", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick(); settle()
        snap("features-weekly")
        assertEquals("extra themes moves to the not-included list, once", 1,
            compose.onAllNodesWithText("Extra themes", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("offline mode stays included, once", 1,
            compose.onAllNodesWithText("Offline mode", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    // ── re-judge fixes: features heading + chips, the segmented price line, the card's console keys, one-line note ──

    @Test fun `a features heading draws above pill chips`() {
        render2(weekPlans(), emptyMap(), listOf(mapOf("id" to "f", "type" to "features", "data" to mapOf(
            "title" to "What's included", "layout_type" to "chips", "item_text_color" to "#111111",
            "items" to listOf(mapOf("text" to "First item"), mapOf("text" to "Second item"), mapOf("text" to "Third item")),
        ))))
        snap("features-chips")
        val title = compose.onNodeWithTag(PaywallPurchaseElements.TAG_FEATURES_TITLE, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val chips = tagged(PaywallPurchaseElements.TAG_FEATURE_CHIP)
        assertEquals(3, chips.size)
        assertTrue("the heading is above the chips", chips.all { it.boundsInRoot.top >= title.bottom })
        assertTrue("two chips share a row (pills, not a list)", kotlin.math.abs(chips[0].boundsInRoot.top - chips[1].boundsInRoot.top) < 2f)
    }

    @Test fun `CONTROL a features section without a heading or chips draws the list as before`() {
        render2(weekPlans(), emptyMap(), listOf(mapOf("id" to "f", "type" to "features", "data" to mapOf(
            "items" to listOf(mapOf("text" to "First item"), mapOf("text" to "Second item")),
        ))))
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_FEATURES_TITLE).size)
        assertEquals(0, tagged(PaywallPurchaseElements.TAG_FEATURE_CHIP).size)
        assertTrue(has("First item"))
    }

    @Test fun `show_selected_price false hides the segmented toggle's price line`() {
        render2(weekPlans(mapOf("plan_display_style" to "segmented_toggle", "show_selected_price" to false)), emptyMap())
        snap("segmented-no-price")
        assertTrue("no price line under the toggle", !has("\$0.60 / per week"))
    }

    @Test fun `CONTROL the segmented toggle draws its price line by default`() {
        render2(weekPlans(mapOf("plan_display_style" to "segmented_toggle")), emptyMap())
        assertTrue(has("\$0.60 / per week"))
    }

    // ── segmented toggle: the coloured capsule control iOS draws, its width, and no check mark ──

    private val colouredToggle = mapOf("plan_display_style" to "segmented_toggle", "selected_bg_color" to "#3C3A3B",
        "selected_text_color" to "#FFFFFF", "unselected_bg_color" to "#F5F0EC", "show_selected_price" to false)

    private fun labelCentreX(text: String) =
        compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.center.x

    @Test fun `a coloured segmented toggle is the capsule control, one segment per plan, and a tap selects`() {
        render2(weekPlans(colouredToggle), emptyMap())
        snap("segmented-capsule")
        assertEquals("the custom control draws", 1, tagged(SEGMENTED_CUSTOM_TAG).size)
        assertEquals(2, tagged(SEGMENTED_SEGMENT_TAG).size)
        val before = labelCentreX("Weekly")
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick(); settle()
        val selected = tagged(SEGMENTED_SEGMENT_TAG).filter { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Selected) == true }
        assertEquals(1, selected.size)
        assertTrue("the tapped segment is the selected one", selected.single().boundsInRoot.contains(
            androidx.compose.ui.geometry.Offset(before, selected.single().boundsInRoot.center.y)))
        assertEquals("no check mark pushes the newly selected name aside", before, labelCentreX("Weekly"), 0.5f)
    }

    /** One render per test (a compose rule takes one `setContent`), so each width is measured against the window. */
    private fun capsuleShare(extra: Map<String, Any>): Pair<Float, Float> {
        render2(weekPlans(colouredToggle + extra), emptyMap())
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val c = tagged(SEGMENTED_CUSTOM_TAG).single().boundsInRoot
        return Pair(c.width / root.width, c.center.x - root.center.x)
    }

    @Test fun `segmented_width hug sizes the capsule to its names and centres it`() {
        val (share, offCentre) = capsuleShare(mapOf("segmented_width" to "hug"))
        snap("segmented-capsule-hug")
        assertTrue("the hugging capsule takes $share of the window", share < 0.6f)
        assertEquals("centred", 0f, offCentre, 2f)
    }

    @Test fun `CONTROL without segmented_width the capsule spans the row`() {
        val (share, _) = capsuleShare(emptyMap())
        assertTrue("the filling capsule takes $share of the window", share > 0.8f)
    }

    @Test fun `CONTROL an uncoloured segmented toggle keeps the Material row and draws no capsule`() {
        render2(weekPlans(mapOf("plan_display_style" to "segmented_toggle", "show_selected_price" to false)), emptyMap())
        assertEquals(0, tagged(SEGMENTED_CUSTOM_TAG).size)
        assertTrue(has("Weekly") && has("Annually"))
    }

    /** The Material row's selected segment drew a check mark before its name, which iOS's native picker never draws. */
    @Test fun `an uncoloured segmented toggle draws no check mark - selecting a name does not move it`() {
        render2(weekPlans(mapOf("plan_display_style" to "segmented_toggle", "show_selected_price" to false)), emptyMap())
        val before = labelCentreX("Weekly")
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick(); settle()
        assertEquals(before, labelCentreX("Weekly"), 0.5f)
    }

    @Test fun `a card section draws its console fill, text colour and body`() {
        render2(weekPlans(), emptyMap(), listOf(mapOf("id" to "k", "type" to "card", "data" to mapOf(
            "title" to "80%", "body" to "say it helped.", "card_bg_color" to "#2C3AA8", "card_text_color" to "#FFFFFF",
        ))))
        snap("card-console-keys")
        assertTrue("the body draws", has("say it helped."))
        val img = compose.onRoot().roboBitmap("purchase-elements")
        val title = compose.onNodeWithText("80%", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val px = img.getPixel((title.left - 8f).toInt().coerceAtLeast(0), title.center.y.toInt())
        val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
        assertTrue("the authored card fill behind the title: #%06X".format(px and 0xFFFFFF),
            kotlin.math.abs(r - 0x2C) < 6 && kotlin.math.abs(g - 0x3A) < 6 && kotlin.math.abs(b - 0xA8) < 6)
    }

    /**
     * #2846 — the note's line as drawn: the whole text on line 0 (`getLineEnd(0, visibleEnd = true)`), ending inside the
     * box the Text drew. `hasVisualOverflow` / `didOverflowWidth` cannot say this: an Ellipsis Text lays its paragraph
     * out at the whole width it was OFFERED and then hugs a shorter line, so both read "overflow" for a note that fits.
     */
    private fun noteLine(text: String): androidx.compose.ui.text.TextLayoutResult {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }
    private fun androidx.compose.ui.text.TextLayoutResult.wholeLineFits(): Boolean =
        getLineEnd(0, visibleEnd = true) == layoutInput.text.length && getLineRight(0) <= size.width + 0.5f

    @Test fun `the footer note chip hugs its text on one line`() {
        render2(weekPlans(), mapOf("show_restore" to true, "restore_text" to "Restore purchase", "restore_position" to "footer_row",
            "footer_note_text" to "Use an eligible benefits card"))
        snap("footer-note-one-line")
        assertTrue("the whole note is drawn", has("Use an eligible benefits card"))
        val layout = noteLine("Use an eligible benefits card")
        assertEquals("one line", 1, layout.lineCount)
        assertTrue("not cut: line 0 ends at char ${layout.getLineEnd(0, visibleEnd = true)} of ${layout.layoutInput.text.length}, " +
            "at ${layout.getLineRight(0)}px in a ${layout.size.width}px box", !layout.isLineEllipsized(0) && layout.wholeLineFits())
    }

    @Test fun `a footer note too long for the row shrinks to at most 0_8 then ellipsizes, never clips`() {
        // #2846 — a note that cannot fit beside Restore on a 390dp screen (it used to be the short note above, so this
        // test could not fail for the reason it names).
        val long = "Use eligible pre-tax health savings funds or a benefits card at checkout"
        render2(weekPlans(), mapOf("show_restore" to true, "restore_text" to "Restore purchase", "restore_position" to "footer_row",
            "footer_note_text" to long))
        settle()
        snap("footer-note-long")
        val layout = noteLine(long)
        val size = layout.layoutInput.style.fontSize.value
        assertTrue("never below 0.8 of 14sp: ${size}sp", size >= 14f * 0.8f - 0.01f)
        assertEquals("one line", 1, layout.lineCount)
        assertTrue("too long to fit, so it ends in an ellipsis (never cut mid-word): line 0 ends at char " +
            "${layout.getLineEnd(0, visibleEnd = true)} of ${long.length}", layout.isLineEllipsized(0))
        assertTrue("the ellipsized line ends inside its box: ${layout.getLineRight(0)}px in ${layout.size.width}px",
            layout.getLineRight(0) <= layout.size.width + 0.5f)
        assertTrue("Restore stays on its one line beside it", has("Restore purchase"))
    }

    private fun panelPixels(): Int {
        val img = compose.onRoot().roboBitmap("purchase-elements")
        var n = 0
        for (y in 0 until img.height step 2) for (x in 0 until img.width step 2) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (kotlin.math.abs(r - 0xE8) < 6 && kotlin.math.abs(g - 0xD9) < 6 && kotlin.math.abs(b - 0xB5) < 6) n++
        }
        return n
    }

    @Test fun `an authored pinned panel is drawn behind the pinned group`() {
        render(mapOf("pinned_panel_color" to "#E8D9B5", "pinned_panel_radius" to 24))
        snap("pinned-panel")
        assertTrue("the panel fills behind the CTA (sampled every 2 px)", panelPixels() > 5_000)
    }

    @Test fun `CONTROL without pinned_panel_color the pinned group sits on the page`() {
        render(mapOf("cta_action" to "purchase"))
        assertTrue("no panel colour without the key", panelPixels() < 20)
    }

    /**
     * The first row (dp) that is the panel colour #E8D9B5, down a column 6dp in from the left edge: outside the CTA
     * (inset 16dp), so a first row at the panel's very top does not hide the edge. The rounded corner lowers it the
     * same few dp at every inset.
     */
    private fun panelTopDp(): Float {
        val img = capturedBitmap()
        val x = 12
        for (y in 0 until img.height) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (kotlin.math.abs(r - 0xE8) < 6 && kotlin.math.abs(g - 0xD9) < 6 && kotlin.math.abs(b - 0xB5) < 6) return y / 2f
        }
        error("no panel")
    }

    /**
     * #2866 — `pinned_panel_top_inset`: the space between the panel's top edge and the first pinned row. The same
     * paywall drawn with the key unset (20, the CONTROL) and at 0: the CTA sits 20dp nearer the panel's top, and the
     * panel itself is 20dp shorter (its top 20dp lower) because the group above the CTA is the same.
     */
    @Test fun `pinned_panel_top_inset moves the first pinned row to the panel top`() {
        val base = mapOf<String, Any>("pinned_panel_color" to "#E8D9B5", "cta_action" to "purchase")
        val doc = { cta: Map<String, Any> -> PaywallConfigParser.parseSinglePaywall("pw_inset", mapOf(
            "id" to "pw_inset", "name" to "Inset", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans)), mapOf("id" to "c", "type" to "cta", "data" to cta)),
            "cta" to mapOf("text" to "Start trial"),
        )) ?: error("paywall did not parse") }
        var cfg by androidx.compose.runtime.mutableStateOf(doc(base))
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        settle()
        fun gap(): Pair<Float, Float> {
            val ctaTop = compose.onNodeWithText("Start trial", substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top / 2f
            val panelTop = panelTopDp()
            return panelTop to ctaTop - panelTop
        }
        val (topUnset, gapUnset) = gap()
        cfg = doc(base + mapOf("pinned_panel_top_inset" to 0))
        settle()
        val (topZero, gapZero) = gap()
        assertTrue("CONTROL: unset leaves room above the first row ($gapUnset dp)", gapUnset >= 20f)
        assertEquals("inset 0: the first row is 20dp nearer the panel top ($gapUnset -> $gapZero)", 20f, gapUnset - gapZero, 1.5f)
        assertEquals("inset 0: the panel's top edge is 20dp lower ($topUnset -> $topZero)", 20f, topZero - topUnset, 1.5f)
    }

    /**
     * The root as a bitmap, through Roborazzi (as `snap` writes it) and read back. `captureToImage` waits on a window
     * draw that never comes in this Robolectric setup and times out; the Roborazzi capture is the one this class uses.
     */
    private fun capturedBitmap(): android.graphics.Bitmap {
        val path = "build/tmp/purchase-elements/_pixels-${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no capture at $path")
    }

    private fun colourPixels(r0: Int, g0: Int, b0: Int): Int {
        val img = capturedBitmap()
        var n = 0
        for (y in 0 until img.height step 2) for (x in 0 until img.width step 2) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (kotlin.math.abs(r - r0) < 8 && kotlin.math.abs(g - g0) < 8 && kotlin.math.abs(b - b0) < 8) n++
        }
        return n
    }

    @Test fun `a grouped list whose border is the card fill still shows the selected check`() {
        render2(weekPlans(mapOf("plan_display_style" to "grouped_list", "selected_border_color" to "#3A3740",
            "unselected_bg_color" to "#3A3740", "selected_text_color" to "#00C853")), mapOf("cta_action" to "purchase"))
        snap("grouped-check-on-fill")
        assertTrue("the selected check is drawn, in selected_text_color (sampled every 2 px)", colourPixels(0x00, 0xC8, 0x53) > 30)
    }

    @Test fun `CONTROL a grouped list with a distinct border draws the check in it`() {
        render2(weekPlans(mapOf("plan_display_style" to "grouped_list", "selected_border_color" to "#FF00FF",
            "unselected_bg_color" to "#3A3740", "selected_text_color" to "#00C853")), mapOf("cta_action" to "purchase"))
        assertTrue("the authored border is the check colour", colourPixels(0xFF, 0x00, 0xFF) > 30)
    }
}
