package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A `carousel_cards` pager can be paged by an accessibility service (TalkBack) whether or not page dots are drawn: the
 * pager itself carries the horizontal scroll range, the ScrollBy / ScrollToIndex actions (which Compose exposes to
 * TalkBack as scroll forward / backward) and a 1 x n collection ("n of m"), so the dots were never the accessible
 * control on Android (the dots row carries no semantics but its test tag). With `show_page_dots` off, the third plan is
 * reached by the accessibility scroll action alone (no touch). THE CONTROL: before the action the third plan is not on screen, so
 * the harness can see a page that has not been reached.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CarouselCardsAccessibilityPagingTest {
    @get:Rule val compose = createComposeRule()

    private fun render(dots: Boolean?) {
        val cfg = mutableMapOf<String, Any>("plan_display_style" to "carousel_cards", "plans" to listOf(
            mapOf("id" to "p1", "product_id" to "app.synthetic.one", "label" to "First plan", "price_display" to "\$1", "is_default" to true, "sort_order" to 0),
            mapOf("id" to "p2", "product_id" to "app.synthetic.two", "label" to "Second plan", "price_display" to "\$2", "sort_order" to 1),
            mapOf("id" to "p3", "product_id" to "app.synthetic.three", "label" to "Third plan", "price_display" to "\$3", "sort_order" to 2),
        ))
        if (dots != null) cfg["show_page_dots"] = dots
        val config = PaywallConfigParser.parseSinglePaywall("pw_a11y", mapOf("id" to "pw_a11y", "name" to "A11y",
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "pl", "type" to "plans", "config" to cfg))))) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "plans" }
        compose.setContent {
            Column { PaywallSectionView(section = section, config = config, selectedPlanId = "p1", isPurchasing = false,
                onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback }) }
        }
        compose.waitForIdle()
    }

    private fun pagerSemantics(): String {
        val n = compose.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true).fetchSemanticsNode()
        val c = n.config
        return "range=${c.getOrNull(SemanticsProperties.HorizontalScrollAxisRange)?.let { "${it.value()}/${it.maxValue()}" }} " +
            "pageRight=${c.getOrNull(SemanticsActions.PageRight) != null} pageLeft=${c.getOrNull(SemanticsActions.PageLeft) != null} " +
            "scrollBy=${c.getOrNull(SemanticsActions.ScrollBy) != null} scrollToIndex=${c.getOrNull(SemanticsActions.ScrollToIndex) != null} " +
            "collection=${c.getOrNull(SemanticsProperties.CollectionInfo)?.let { "${it.rowCount}x${it.columnCount}" }}"
    }

    @Test fun withoutDotsThePagerIsPagedByAccessibilityActions() {
        render(dots = null)
        println("[g10a3-2739] no dots: ${pagerSemantics()}")
        compose.onNodeWithTag(PaywallCarouselLook.DOTS_TAG, useUnmergedTree = true).assertDoesNotExist()
        val node = compose.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true).fetchSemanticsNode()
        assertNotNull("the pager announces a horizontal scroll range", node.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange))
        assertNotNull("the pager offers ScrollBy (TalkBack scroll forward / backward)", node.config.getOrNull(SemanticsActions.ScrollBy))
        assertNotNull("the pager offers ScrollToIndex", node.config.getOrNull(SemanticsActions.ScrollToIndex))
        assertTrue("the pager announces its 3 pages as a collection", node.config.getOrNull(SemanticsProperties.CollectionInfo)?.let { it.rowCount * it.columnCount == 3 } == true)
        // control: before any action the pager is at its start, so reaching the end below is the actions' doing
        val start = node.config[SemanticsProperties.HorizontalScrollAxisRange]
        assertTrue("control: the pager starts at 0 (${start.value()}/${start.maxValue()}) with room to page", start.value() == 0f && start.maxValue() > 0f)
        // what TalkBack's scroll forward does: ScrollBy one viewport, twice
        val w = node.size.width.toFloat()
        repeat(2) {
            compose.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.ScrollBy) { it(w, 0f) }
            compose.waitForIdle()
        }
        println("[g10a3-2739] after 2x ScrollBy(viewport): ${pagerSemantics()}")
        compose.onNodeWithText("Third plan", useUnmergedTree = true).assertIsDisplayed()
        val range = compose.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.HorizontalScrollAxisRange]
        assertTrue("two scroll actions reached the end of the pager (${range.value()}/${range.maxValue()})", range.value() >= range.maxValue() - 1f)
    }

    @Test fun withDotsTheDotsAreNotTheAccessibleControl() {
        render(dots = true)
        println("[g10a3-2739] dots: ${pagerSemantics()}")
        val dots = compose.onNodeWithTag(PaywallCarouselLook.DOTS_TAG, useUnmergedTree = true).fetchSemanticsNode()
        println("[g10a3-2739] dots row actions: ${dots.config.map { it.key.name }}")
        assertTrue("the dots row carries no accessibility action", dots.config.none { it.key.name != "TestTag" })
        assertNotNull(compose.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true).fetchSemanticsNode().config.getOrNull(SemanticsActions.ScrollBy))
    }
}
