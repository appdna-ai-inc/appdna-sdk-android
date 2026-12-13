package ai.appdna.sdk.paywalls

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * EVERY paywall section type: an authored `style.container` padding is room the section takes on top of its content, never
 * taken out of it. Rendered through the real `PaywallScreen` between two text lines, without a padding, with one side (the
 * other keeps the section's own room) and with both. The distance must grow by exactly what [PaywallSectionBox], the shared
 * box the console draws with, says. A type whose content has its own size and has the padding inside it comes out short.
 * RED before: `image` (plain, ratio and phone frame) and `spacer`. The pinned types have their own tests (`cta`:
 * [CtaSectionPaddingRenderTest]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h3000dp-mdpi")
class SectionPaddingIsAroundTheContentTest {
    @get:Rule val compose = createComposeRule()

    private val plan = listOf(
        mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Yearly", "price_display" to "\$30.00", "use_store_price" to false, "is_default" to true),
        mapOf("id" to "b", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$5.00", "use_store_price" to false),
    )
    private val items = listOf(mapOf("text" to "One thing", "title" to "One thing", "label" to "One thing", "icon" to "check"), mapOf("text" to "Another", "title" to "Another", "label" to "Another", "icon" to "star"))
    private val img = "https://example.com/p.png"

    /** name -> (type, data). Synthetic. */
    private val cases: List<Triple<String, String, Map<String, Any>>> = listOf(
        Triple("header", "header", mapOf("title" to "A title here")),
        Triple("features", "features", mapOf("items" to items)),
        Triple("features, titled", "features", mapOf("items" to items, "title" to "Included")),
        Triple("features, chips", "features", mapOf("items" to items, "layout_type" to "chips")),
        Triple("plans, stack", "plans", mapOf("plans" to plan)),
        Triple("plans, carousel", "plans", mapOf("plans" to plan, "layout_type" to "horizontal_scroll")),
        Triple("plans, radio_list", "plans", mapOf("plans" to plan, "layout_type" to "radio_list")),
        Triple("plans, grid", "plans", mapOf("plans" to plan, "layout_type" to "grid")),
        Triple("plans, segmented", "plans", mapOf("plans" to plan, "layout_type" to "segmented_toggle")),
        Triple("image", "image", mapOf("image_url" to img, "height" to 120)),
        Triple("image, ratio", "image", mapOf("image_url" to img, "height" to 120, "aspect_ratio" to "1:1")),
        Triple("image, phone frame", "image", mapOf("image_url" to img, "height" to 200, "image_frame" to "phone")),
        Triple("image, bleed", "image", mapOf("image_url" to img, "height" to 120, "bleed" to true)),
        Triple("spacer", "spacer", mapOf("height" to 40)),
        Triple("social_proof", "social_proof", mapOf("sub_type" to "app_rating", "rating" to 4.8, "review_count" to 100)),
        Triple("guarantee", "guarantee", mapOf("guarantee_text" to "Cancel any time", "text" to "Cancel any time")),
        Triple("testimonial", "testimonial", mapOf("quote" to "A quote", "author_name" to "Sample")),
        Triple("countdown", "countdown", mapOf("duration_seconds" to 3600)),
        Triple("countdown, banner", "countdown", mapOf("duration_seconds" to 3600, "layout" to "banner")),
        Triple("countdown, boxed", "countdown", mapOf("duration_seconds" to 3600, "layout" to "boxed")),
        Triple("legal", "legal", mapOf("text" to "Some terms")),
        Triple("divider", "divider", mapOf("thickness" to 1)),
        Triple("card", "card", mapOf("title" to "A card", "subtitle" to "Its text")),
        Triple("carousel", "carousel", mapOf("pages" to listOf(mapOf("id" to "p1", "title" to "Page one", "children" to emptyList<Any>())))),
        Triple("timeline", "timeline", mapOf("items" to items)),
        Triple("timeline, icon discs", "timeline", mapOf("items" to items, "marker_style" to "icon_disc")),
        Triple("icon_grid", "icon_grid", mapOf("items" to items)),
        Triple("comparison_table", "comparison_table", mapOf("columns" to listOf(mapOf("label" to "Free"), mapOf("label" to "Plus")), "rows" to listOf(mapOf("feature" to "Export", "values" to listOf("no", "yes"))))),
        Triple("promo_input", "promo_input", mapOf("placeholder" to "Code", "button_text" to "Apply")),
        Triple("toggle", "toggle", mapOf("label" to "Remind me")),
        Triple("faq", "faq", mapOf("faq_items" to listOf(mapOf("question" to "Why?", "answer" to "Because")), "items" to listOf(mapOf("question" to "Why?", "answer" to "Because")))),
        Triple("chart", "chart", mapOf("chart_type" to "bar", "points" to listOf(mapOf("label" to "M", "value" to 1), mapOf("label" to "T", "value" to 2)), "height" to 120)),
        Triple("reviews_carousel", "reviews_carousel", mapOf("reviews" to listOf(mapOf("text" to "Fine", "author" to "Sample", "rating" to 5)))),
    )

    private val shown = mutableStateOf<PaywallConfig?>(null)

    private fun legal(id: String, text: String) = mapOf("id" to id, "type" to "legal", "data" to mapOf("text" to text, "alignment" to "left"))

    private fun distance(type: String, data: Map<String, Any>, padding: Map<String, Any>?): Pair<Float, PaywallSection> {
        val s = mutableMapOf<String, Any>("id" to "s", "type" to type, "data" to data)
        if (padding != null) s["style"] = mapOf("container" to mapOf("padding" to padding))
        val doc = mapOf<String, Any>("id" to "pw_sweep", "name" to "sweep", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16, "scroll_cue" to false),
            "sections" to listOf(legal("a", "First line above"), s, legal("b", "Second line below")), "dismiss" to mapOf("allowed" to false))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_sweep", doc) ?: error("no parse")
        compose.runOnUiThread { shown.value = cfg; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val a = compose.onNodeWithText("First line above", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText("Second line below", useUnmergedTree = true).getUnclippedBoundsInRoot()
        return (b.top - a.bottom).value to cfg.sections.first { it.id == "s" }
    }

    private fun box(s: PaywallSection): Double = PaywallSectionBox.box(PaywallSectionBox.inputOf(s), 16.0)?.let { it.top + it.bottom } ?: 0.0

    @Test fun everySectionTypeAddsItsPaddingAroundItsContent() {
        compose.mainClock.autoAdvance = false
        compose.setContent { shown.value?.let { key(it) { PaywallScreen(config = it, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } } }
        val wrong = mutableListOf<String>()
        var drawn = 0
        for ((name, type, data) in cases) {
            val (plain, s0) = distance(type, data, null)
            if (plain - 16f - box(s0) > 3f || type == "spacer" || type == "divider") drawn++ else println("[sweep] $name draws nothing here ($plain)")
            // A header never sits closer to the top than its own inset (40), so it is asked for more than that.
            val top = if (type == "header") 50 else 30
            for (p in listOf(mapOf("top" to top), mapOf("top" to top, "bottom" to 25))) {
                val (d, s) = distance(type, data, p)
                val want = (box(s) - box(s0)).toFloat()
                println("[sweep] $name $p: grows ${d - plain}, the box says $want")
                if (kotlin.math.abs(d - plain - want) > 1f) wrong += "$name $p grows ${d - plain}, the box says $want"
            }
        }
        assertTrue("the harness draws the sections it measures: $drawn of ${cases.size}", drawn >= cases.size - 2)
        assertEquals("section padding taken out of the content, or not drawn", emptyList<String>(), wrong)
    }
}
