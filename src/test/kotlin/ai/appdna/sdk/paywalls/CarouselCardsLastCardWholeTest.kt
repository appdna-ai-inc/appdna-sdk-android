package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every plan in a `carousel_cards` row can be paged to and then rests WHOLE at its snap position, the last one too.
 *
 * A `name_row` card is 80% of the column and snaps to the leading edge. The pager had no room after the last card, so
 * the last page could never reach its snap position: on a phone a drag stopped with that card hanging off the trailing
 * edge, its price cut mid-word, while the previous card filled the leading part of the row. iOS rests the last card at
 * the leading edge like every other page, with the rest of the row empty. A stacked card snaps to the middle and is
 * checked the same way.
 *
 * Measured through the real `PaywallSectionView` in a 363 dp column (a 411 dp phone with 24 dp margins): the row is
 * dragged once per plan from 305 dp to 58 dp, as a finger drags it, at three speeds; then the LAST plan's card must lie
 * inside the column AND rest where the first page's card rested. (Robolectric's pager settles the old row on its end
 * bound, the last card whole at the trailing edge, where the phone stopped short of it; the snap-position assertion is
 * the one both show.) THE CONTROLS: the first card is at the leading edge before any swipe and back on it after paging
 * to the end and back, and the second card still peeks inside the column.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CarouselCardsLastCardWholeTest {
    @get:Rule val rule = createComposeRule()

    private val column = 363f
    private val names = listOf("Tier one", "Tier two", "Tier three", "Tier four")

    private fun show(planCount: Int, layout: String?, rtl: Boolean = false) {
        val plans = (0 until planCount).map { i ->
            mapOf("id" to "p$i", "product_id" to "p.$i", "name" to names[i], "price" to "$${i + 1}.99/month, billed annually",
                "is_default" to (i == 0))
        }
        val cfg = buildMap<String, Any> {
            put("plan_display_style", "carousel_cards"); put("card_gap", 12)
            if (layout != null) put("carousel_card_layout", layout)
        }
        val config = PaywallConfigParser.parseSinglePaywall("pw_last", mapOf(
            "id" to "pw_last", "name" to "last", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "plans" to plans,
            "sections" to listOf(mapOf("id" to "pl", "type" to "plans", "config" to cfg)),
        )) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "plans" }
        // one composition per test (the rule allows one setContent): a new row replaces the old under a new key, so
        // its pager starts afresh on the first plan.
        shown.value = Shown(shown.value?.nonce?.plus(1) ?: 0, section, config, rtl)
        if (contentSet) { rule.waitForIdle(); return }
        contentSet = true
        rule.setContent {
            val cur = shown.value ?: return@setContent
            androidx.compose.runtime.key(cur.nonce) {
            val config = cur.config; val section = cur.section; val rtl = cur.rtl
            CompositionLocalProvider(
                LocalPaywallPageHex provides config.pageBackgroundHex(),
                LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                Column(Modifier.width(column.dp)) {
                    PaywallSectionView(section = section, config = config, selectedPlanId = "p0", isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                }
            }
            }
        }
        rule.waitForIdle()
    }

    private class Shown(val nonce: Int, val section: PaywallSection, val config: PaywallConfig, val rtl: Boolean)
    private val shown = androidx.compose.runtime.mutableStateOf<Shown?>(null)
    private var contentSet = false

    private fun pager(): SemanticsNodeInteraction = rule.onNodeWithTag(PaywallCarouselLook.TAG, useUnmergedTree = true)

    /**
     * The card holding [name]: from the text node, climb to the `name_row` card (its tag) or, for a stacked card, to the
     * page directly under the pager, so the whole card is measured, not only its text.
     */
    private fun cardBounds(name: String, layout: String?): Rect {
        var cur = rule.onNodeWithText(name, substring = true, useUnmergedTree = true).fetchSemanticsNode()
        fun tag(n: androidx.compose.ui.semantics.SemanticsNode): String? =
            n.config.getOrElseNullable(SemanticsProperties.TestTag) { null }
        while (true) {
            val parent = cur.parent ?: break
            if (layout == "name_row" && tag(cur) == TAG_CAROUSEL_NAME_ROW) break
            if (layout != "name_row" && tag(parent) == PaywallCarouselLook.TAG) break
            cur = parent
        }
        val d = rule.density.density
        val b = cur.boundsInRoot
        return Rect(b.left / d, b.top / d, b.right / d, b.bottom / d)
    }

    /**
     * One page-wide drag across the plan row, as a finger (and the device walk) makes it: from 305 dp to 58 dp of the
     * column in [ms] milliseconds, then released. Compose's own `swipeLeft()` drags edge to edge and lands on the bound,
     * which hid the defect; a real drag released mid-row is what left the last card hanging on a phone.
     */
    private fun drag(forward: Boolean, rtl: Boolean, ms: Long) {
        val d = rule.density.density
        val (a, b) = 305f * d to 58f * d
        val toLeft = forward != rtl
        pager().performTouchInput {
            val y = centerY
            swipe(start = androidx.compose.ui.geometry.Offset(if (toLeft) a else b, y),
                end = androidx.compose.ui.geometry.Offset(if (toLeft) b else a, y), durationMillis = ms)
        }
        rule.waitForIdle()
    }

    private fun pageToTheEnd(planCount: Int, rtl: Boolean, ms: Long = 300) {
        repeat(planCount) { drag(forward = true, rtl = rtl, ms = ms) }
    }

    /** Every visible plan card's bounds, for the log when an assertion fails. */
    private fun visible(): String = names.mapNotNull { n ->
        if (rule.onAllNodesWithText(n, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) null
        else "$n@${cardBoundsOrNull(n)}"
    }.joinToString()

    private fun cardBoundsOrNull(name: String): String = runCatching { cardBounds(name, "name_row").let { "${it.left}..${it.right}" } }.getOrDefault("?")

    /** [name]'s card lies inside the column AND rests where the first page's card rested ([rest]): every page, the last one too. */
    private fun assertWhole(name: String, layout: String?, what: String, rest: Rect? = null) {
        val r = cardBounds(name, layout)
        println("[3566] $what: '$name' at ${r.left}..${r.right} in 0..$column" + (rest?.let { " (first page rested at ${it.left}..${it.right})" } ?: ""))
        assertTrue("$what: '$name' starts outside the column (${r.left})", r.left >= -1f)
        assertTrue("$what: '$name' runs past the column's end (${r.right} > $column)", r.right <= column + 1f)
        if (rest != null) assertTrue("$what: '$name' rests at ${r.left}..${r.right}, not at its snap position ${rest.left}..${rest.right} as every other page",
            kotlin.math.abs(r.left - rest.left) <= 1f && kotlin.math.abs(r.right - rest.right) <= 1f)
    }

    private fun lastCardWhole(planCount: Int, layout: String?, rtl: Boolean = false) {
        // three drag speeds: a quick flick, the walk's 300 ms drag, and a slow pan. Right to left, a slow pan does not page
        // the row at all (before this change too, on a device as well), so the RTL case drags at the two faster speeds.
        for (ms in if (rtl) listOf(120L, 300L) else listOf(120L, 300L, 700L)) {
            show(planCount, layout, rtl)
            val rest = cardBounds(names[0], layout)
            for (k in 1..planCount) {
                drag(forward = true, rtl = rtl, ms = ms)
                println("[3566] ${layout ?: "stacked"} $planCount${if (rtl) " rtl" else ""} ${ms}ms after drag $k: ${visible()}")
            }
            assertWhole(names[planCount - 1], layout, "$planCount plans, ${layout ?: "stacked"}${if (rtl) ", rtl" else ""}, ${ms} ms drags, paged to the end", rest)
        }
    }

    @Test fun nameRowThreePlansLastCardWhole() = lastCardWhole(3, "name_row")
    @Test fun nameRowTwoPlansLastCardWhole() = lastCardWhole(2, "name_row")
    @Test fun nameRowFourPlansLastCardWhole() = lastCardWhole(4, "name_row")
    @Test fun nameRowThreePlansRtlLastCardWhole() = lastCardWhole(3, "name_row", rtl = true)
    @Test fun stackedThreePlansLastCardWhole() = lastCardWhole(3, null)

    /** Every MIDDLE card of a four-plan row is drawn whole when it is the page, not only the last one. */
    @Test fun nameRowFourPlansEveryPageWhole() {
        show(4, "name_row")
        val rest = cardBounds(names[0], "name_row")
        assertWhole(names[0], "name_row", "page 0", rest)
        for (i in 1 until 4) {
            drag(forward = true, rtl = false, ms = 300)
            assertWhole(names[i], "name_row", "page $i", rest)
        }
    }

    @Test fun controlFirstCardAtLeadingEdgeAndNextPeeks() {
        show(3, "name_row")
        val first = cardBounds(names[0], "name_row"); val second = cardBounds(names[1], "name_row")
        println("[3566] control: first ${first.left}..${first.right}, second ${second.left}..${second.right}")
        assertTrue("control: the first card is not at the leading edge (${first.left})", first.left <= 8.5f)
        assertTrue("control: the first card is a full-width page (${first.width})", first.width <= column * 0.85f)
        assertTrue("control: the second card does not peek (${second.left})", second.left < column - 20f)
    }

    /** After paging to the end and back, the first card is at the leading edge again (the fix keeps the leading snap). */
    @Test fun controlBackToFirstCardAtLeadingEdge() {
        show(3, "name_row")
        pageToTheEnd(3, rtl = false)
        repeat(3) { drag(forward = false, rtl = false, ms = 300) }
        val first = cardBounds(names[0], "name_row")
        println("[3566] control back: first ${first.left}..${first.right}")
        assertTrue("control: back on the first page, its card is not at the leading edge (${first.left})", first.left in -1f..8.5f)
    }
}
