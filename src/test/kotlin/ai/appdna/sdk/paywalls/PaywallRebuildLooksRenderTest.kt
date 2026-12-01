package ai.appdna.sdk.paywalls

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
 * RENDERED through the real `PaywallScreen` and OPERATED: the plan badge as a full-width strip across
 * the card (`badge_position: top-banner`), the `grouped_list` layout (one card, rows, a check on the selected row that
 * follows a tap), an image that bleeds edge to edge with a fade, and the close control never over a first plan card.
 * Each test carries its control. Synthetic products. Frames under build/tmp/rebuild-looks/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallRebuildLooksRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun plan(id: String, label: String, price: String, default: Boolean, badge: String? = null) = buildMap<String, Any> {
        put("id", id); put("product_id", "app.synthetic.$id"); put("label", label); put("price_display", price)
        put("use_store_price", false); put("is_default", default); if (badge != null) put("badge", badge)
    }

    private val plans = listOf(
        plan("week", "Weekly", "\$4.99", false),
        plan("year", "Yearly", "\$29.99", true, "3 DAYS FREE"),
    )

    private fun render(sections: List<Map<String, Any>>, name: String) {
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_rb",
            mapOf(
                "id" to "pw_rb", "name" to "Rebuild",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to sections,
                "cta" to mapOf("text" to "Continue"),
                "dismiss" to mapOf("allowed" to true, "style" to "x_button"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/rebuild-looks/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun plansSection(extra: Map<String, Any>) = mapOf("id" to "p", "type" to "plans", "data" to (mapOf("plans" to plans) + extra))
    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun bounds(text: String): Rect = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot

    @Test fun `top banner is a strip the card's width across its top`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "vertical_stack", "badge_position" to "top-banner"))), "banner")
        val banners = tagged(PaywallPlanBadge.BANNER_TAG)
        assertEquals("one banner, on the badged plan", 1, banners.size)
        val strip = banners.first().boundsInRoot
        val yearly = bounds("Yearly")
        assertTrue("the strip $strip is above the plan name $yearly", strip.bottom <= yearly.top + 1)
        // Full card width: the 390dp screen less the 20dp page padding each side = 350dp = 700px, within the 2dp border.
        assertTrue("strip width ${strip.width}px spans the card", strip.width >= 680f)
        assertEquals("no straddling pill", 0, tagged(PaywallPlanBadge.TEST_TAG).size)
    }

    @Test fun `CONTROL top right keeps the straddling pill`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "vertical_stack", "badge_position" to "top-right"))), "pill")
        assertEquals(0, tagged(PaywallPlanBadge.BANNER_TAG).size)
        assertEquals(1, tagged(PaywallPlanBadge.TEST_TAG).size)
    }

    @Test fun `grouped list is one card of rows and the check follows a tap`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "grouped_list"))), "grouped")
        assertEquals("one card", 1, tagged(GroupedPlanListTags.LIST).size)
        assertEquals("one hairline between two rows", 1, tagged(GroupedPlanListTags.DIVIDER).size)
        assertEquals(1, tagged(GroupedPlanListTags.ROW_SELECTED).size)
        val week = bounds("Weekly"); val weekPrice = bounds("\$4.99")
        assertTrue("label left, price right", weekPrice.left > week.right)
        compose.onNodeWithText("Weekly", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300); compose.waitForIdle()
        val selected = tagged(GroupedPlanListTags.ROW_SELECTED)
        assertEquals(1, selected.size)
        assertTrue("the selected row is now Weekly's", selected.first().boundsInRoot.contains(week.center))
    }

    @Test fun `a bleeding image runs edge to edge and fades`() {
        render(listOf(
            mapOf("id" to "i", "type" to "image", "data" to mapOf("image_url" to "https://example.com/a.jpg", "bleed" to true, "fade_bottom" to true, "height" to 200)),
            plansSection(emptyMap()),
        ), "bleed")
        val fade = tagged(PaywallImageBleed.FADE_TAG)
        assertEquals(1, fade.size)
        // positionInRoot + size, not boundsInRoot: the latter is clipped to the list item, which is inset by the page
        // padding — the very inset the image bleeds past (the frame shows it drawn 0..780).
        val n = fade.first()
        val left = n.positionInRoot.x
        val right = left + n.size.width
        assertTrue("edge to edge: $left..$right of 780px", left <= 1f && right >= 779f)
        // And drawn there: the image (not the white page) at x = 10px, where the inset control shows the page.
        val frame = android.graphics.BitmapFactory.decodeFile("build/tmp/rebuild-looks/bleed.png") ?: error("no frame")
        assertTrue("the image reaches the screen edge", frame.getPixel(10, 200) != android.graphics.Color.WHITE)
    }

    @Test fun `CONTROL an inset image keeps its margin and has no fade`() {
        render(listOf(
            mapOf("id" to "i", "type" to "image", "data" to mapOf("image_url" to "https://example.com/a.jpg", "fade_bottom" to true, "height" to 200)),
            plansSection(emptyMap()),
        ), "inset")
        assertEquals(0, tagged(PaywallImageBleed.FADE_TAG).size)
        // The inset image's left edge, sampled: the page colour shows at x = 10px beside it (no bleed).
        val frame = android.graphics.BitmapFactory.decodeFile("build/tmp/rebuild-looks/inset.png") ?: error("no frame")
        assertEquals("the inset image leaves the page white at its side", android.graphics.Color.WHITE, frame.getPixel(10, 200))
    }

    private fun closeBottom(): Float =
        compose.onAllNodesWithContentDescription("Close", substring = true, ignoreCase = true, useUnmergedTree = true)
            .fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }

    @Test fun `the close control is not over a first plan card`() {
        render(listOf(plansSection(mapOf("plan_display_style" to "vertical_stack"))), "close-plans-first")
        val firstCardTop = tagged(PLAN_SELECTION_CIRCLE_TAG).minOf { it.boundsInRoot.top }
        val weekly = bounds("Weekly")
        assertTrue("first plan ($weekly) starts below the close control (bottom ${closeBottom()})", weekly.top >= closeBottom())
        assertTrue(firstCardTop >= 0f)
        assertEquals(1, tagged(PAYWALL_CLOSE_RESERVE_TAG).size)
    }

    @Test fun `CONTROL a header first reserves nothing`() {
        render(listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Go further")), plansSection(emptyMap())), "close-header-first")
        assertEquals(0, tagged(PAYWALL_CLOSE_RESERVE_TAG).size)
    }
}
