package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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

/**
 * RENDERED through the real `PaywallScreen` (xhdpi, 2 px per dp), each check beside its CONTROL in the same test:
 *  - the plan name per selection state (`selected_name_*` / `unselected_name_*`): the selected name is taller and in its
 *    colour, the other in its own; TAPPING the other plan moves the look with the selection;
 *  - the review stars' `star_size` / `star_style: outline` on a `social_proof` app rating and a `reviews_carousel`, and
 *    the social proof's `star_color`, which this renderer drew as a fixed amber.
 * The rules are pinned by `paywall_purchase_elements` (`plan_name_state`, `review_stars`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanNameStateReviewStarRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null
    private var frame = 0

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun show(sections: List<Map<String, Any>>) {
        val doc = mapOf<String, Any>("id" to "pw_2792", "name" to "Synthetic",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2792", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun plans(extra: Map<String, Any>): List<Map<String, Any>> = listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf<String, Any>(
        "plan_display_style" to "vertical_stack",
        "plans" to listOf(
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Yearly", "price_display" to "\$4.00", "use_store_price" to false, "is_default" to true),
            mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.00", "use_store_price" to false, "is_default" to false),
        )) + extra))

    private fun nameBounds(): List<Rect> =
        compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_PLAN_NAME, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
    private fun starBounds(): List<Rect> =
        compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_REVIEW_STAR, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }

    /** The frame, through Roborazzi (captureToImage never settles under Robolectric). */
    private fun capture(): android.graphics.Bitmap {
        val path = "build/tmp/plan-name-state/frame-${frame++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    /** Pixels within `tol` of `rgb` inside `r`. */
    private fun count(bmp: android.graphics.Bitmap, r: Rect, rgb: Int, tol: Int = 40): Int {
        var n = 0
        for (x in r.left.toInt().coerceAtLeast(0) until r.right.toInt().coerceAtMost(bmp.width))
            for (y in r.top.toInt().coerceAtLeast(0) until r.bottom.toInt().coerceAtMost(bmp.height)) {
                val p = bmp.getPixel(x, y)
                if (Math.abs(((p shr 16) and 0xFF) - ((rgb shr 16) and 0xFF)) <= tol && Math.abs(((p shr 8) and 0xFF) - ((rgb shr 8) and 0xFF)) <= tol &&
                    Math.abs((p and 0xFF) - (rgb and 0xFF)) <= tol) n++
            }
        return n
    }
    private fun union(rs: List<Rect>) = rs.reduce { a, b -> Rect(minOf(a.left, b.left), minOf(a.top, b.top), maxOf(a.right, b.right), maxOf(a.bottom, b.bottom)) }

    @Test fun `the plan name takes the selected and unselected look, and the look follows a tap`() {
        show(plans(emptyMap()))
        val control = nameBounds()
        assertEquals("CONTROL: two plan names", 2, control.size)
        assertEquals("CONTROL: both names one height: $control", control[0].height, control[1].height, 1f)
        val cBmp = capture()
        assertEquals("CONTROL: no purple in the selected name", 0, count(cBmp, control[0], 0xC0157A, 30))

        show(plans(mapOf("selected_name_color" to "#C0157A", "selected_name_font_size" to 30, "unselected_name_color" to "#1E88E5", "unselected_name_font_size" to 12)))
        val sized = nameBounds()
        assertTrue("the selected (30) name is taller than the unselected (12) one: $sized", sized[0].height > sized[1].height * 1.8f)
        val bmp = capture()
        assertTrue("the selected name is drawn in #C0157A", count(bmp, sized[0], 0xC0157A, 30) > 20)
        assertTrue("the unselected name is drawn in #1E88E5", count(bmp, sized[1], 0x1E88E5, 30) > 10)
        assertEquals("…and not in the selected colour", 0, count(bmp, sized[1], 0xC0157A, 30))

        // Operate it: tap Monthly. The look moves with the selection.
        compose.onNodeWithText("Monthly", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val after = nameBounds()
        assertTrue("after the tap Monthly is the large one: $after", after[1].height > after[0].height * 1.8f)
        val tapped = capture()
        assertTrue("…in the selected colour", count(tapped, after[1], 0xC0157A, 30) > 20)
        assertTrue("…and Yearly takes the unselected colour", count(tapped, after[0], 0x1E88E5, 30) > 10)
    }

    @Test fun `social proof stars take star_color, star_size and the outline style`() {
        val sp = { extra: Map<String, Any> -> listOf(mapOf("id" to "s", "type" to "social_proof", "data" to mapOf<String, Any>("sub_type" to "app_rating", "rating" to 5, "star_color" to "#E53935") + extra)) }
        show(sp(emptyMap()))
        val c = starBounds()
        assertEquals("CONTROL: five stars", 5, c.size)
        assertEquals("CONTROL: today's 20dp star (40px)", 40f, c[0].height, 1f)
        val filled = count(capture(), union(c), 0xE53935)
        assertTrue("star_color draws the stars red (it was a fixed amber): $filled", filled > 400)

        show(sp(mapOf("star_size" to 12)))
        assertEquals("star_size 12 draws a 24px star", 24f, starBounds()[0].height, 1f)

        show(sp(mapOf("star_style" to "outline")))
        val o = starBounds()
        val outline = count(capture(), union(o), 0xE53935)
        assertTrue("an outline star has far fewer coloured pixels than a filled one: $outline vs $filled", outline in 1 until (filled * 6 / 10))
    }

    @Test fun `reviews carousel stars take star_size and the outline style`() {
        val rc = { extra: Map<String, Any> -> listOf(mapOf("id" to "r", "type" to "reviews_carousel", "data" to mapOf<String, Any>(
            "reviews" to listOf(mapOf("text" to "A synthetic review", "author" to "A. Tester", "rating" to 5)), "star_color" to "#E53935", "auto_scroll" to false) + extra)) }
        show(rc(emptyMap()))
        val c = starBounds()
        assertEquals("CONTROL: five stars", 5, c.size)
        val filled = count(capture(), union(c), 0xE53935)
        assertTrue("CONTROL: filled red stars: $filled", filled > 100)

        show(rc(mapOf("star_size" to 32)))
        assertTrue("star_size 32 draws taller stars: ${starBounds()[0].height} vs ${c[0].height}", starBounds()[0].height > c[0].height * 1.6f)

        show(rc(mapOf("star_style" to "outline")))
        val outline = count(capture(), union(starBounds()), 0xE53935)
        assertTrue("an outline star has fewer coloured pixels than a filled one: $outline vs $filled", outline in 1 until (filled * 7 / 10))
    }
}
