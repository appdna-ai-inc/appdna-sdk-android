package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A `carousel_cards` plan carousel shows the next card peeking at the trailing edge, as the console previews it: each
 * card is 80% of the column. Before, every card was a full-width page, so nothing of the next plan showed. Measured
 * through the real `PaywallSectionView` in a 345 dp column: the first `name_row` card's width, and the second card's
 * leading edge inside the column. THE CONTROL: the first card still starts at the leading edge, so a narrower card is not
 * a shifted page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class PaywallCarouselPeekTest {
    @get:Rule val rule = createComposeRule()

    private fun show() {
        val config = PaywallConfigParser.parseSinglePaywall("pw_car", mapOf(
            "id" to "pw_car", "name" to "car", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "plans" to listOf(
                mapOf("id" to "a", "product_id" to "p.a", "name" to "Tier one", "price" to "$1", "is_default" to true),
                mapOf("id" to "b", "product_id" to "p.b", "name" to "Tier two", "price" to "$2"),
                mapOf("id" to "c", "product_id" to "p.c", "name" to "Tier three", "price" to "$3"),
            ),
            "sections" to listOf(mapOf("id" to "pl", "type" to "plans", "config" to mapOf(
                "plan_display_style" to "carousel_cards", "carousel_card_layout" to "name_row", "card_gap" to 12))),
        )) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "plans" }
        rule.setContent {
            CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
                Column(Modifier.width(345.dp)) {
                    PaywallSectionView(section = section, config = config, selectedPlanId = "a", isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                }
            }
        }
        rule.waitForIdle()
    }

    @Test fun theNextCardPeeksAtTheEdge() {
        show()
        val cards = rule.onAllNodesWithTag(TAG_CAROUSEL_NAME_ROW, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        println("[g10a2] carousel cards: " + cards.joinToString { "${it.left}..${it.right}" })
        assertTrue("fewer than two cards laid out: $cards", cards.size >= 2)
        val first = cards.minByOrNull { it.left }!!; val second = cards.filter { it.left > first.left }.minByOrNull { it.left }!!
        assertTrue("the first card is a full-width page (${first.width} of 345)", first.width <= 345f * 0.85f)
        assertTrue("the second card does not peek inside the column (starts at ${second.left})", second.left < 345f - 20f)
    }

    @Test fun controlTheFirstCardStartsAtTheLeadingEdge() {
        show()
        val cards = rule.onAllNodesWithTag(TAG_CAROUSEL_NAME_ROW, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val first = cards.minByOrNull { it.left }!!
        println("[g10a2] carousel first card ${first.left}..${first.right}")
        assertTrue("control: the first name_row card is not at the leading edge (${first.left})", first.left < 30f)
    }
}
