package ai.appdna.sdk.paywalls

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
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
 * #2728 — the plan selection indicator's drawn look (`radio_style`, `radio_unselected_style`, `radio_size`), RENDERED
 * through the real `PaywallScreen` and read off the Roborazzi frame. Every check runs its CONTROL — the same paywall
 * without the new key (today's Material icon circle) — in the same test. iOS `PlanIndicatorRenderTests` is the same; the
 * rule is pinned by the shared fixture `paywall_purchase_elements` (`plans_indicator`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanIndicatorRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val plans = listOf(
        mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
            "use_store_price" to false, "is_default" to true, "badge" to "SAVE 40%"),
        mapOf("id" to "m", "product_id" to "app.synthetic.monthly", "label" to "Monthly", "price_display" to "\$9.99",
            "use_store_price" to false, "is_default" to false),
    )

    private var shown: androidx.compose.runtime.MutableState<PaywallConfig>? = null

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
        // One composition per test (a compose rule takes one setContent): later renders swap the config in, so a test
        // can draw its control beside the case.
        if (shown == null) {
            shown = androidx.compose.runtime.mutableStateOf(cfg)
            compose.setContent { androidx.compose.runtime.key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else {
            shown!!.value = cfg
        }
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
        val path = "build/tmp/plan-indicator/$name.png"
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

    private val colours = mapOf("radio_position" to "leading", "radio_color" to "#FF2D55", "radio_unselected_color" to "#1E40FF")

    /** Ink of [hex] inside the two leading circles of a plans section with [extra] (tag = stacked or grouped). */
    private fun circleInk(extra: Map<String, Any>, hex: String, name: String, tag: String = PLAN_SELECTION_CIRCLE_LEADING_TAG): Pair<Int, List<Rect>> {
        render(listOf(plansSection(colours + extra)))
        val circles = bounds(tag)
        val img = frame(name)
        return circles.sumOf { count(img, it, hex) } to circles
    }

    @Test fun `filled unselected discs carry far more unselected ink than today's ring`() {
        val (filled, circles) = circleInk(mapOf("radio_style" to "dot", "radio_unselected_style" to "filled", "radio_size" to 28), "#1E40FF", "dot-filled")
        assertEquals("one circle per card", 2, circles.size)
        assertEquals("the indicator is radio_size wide (28dp at xhdpi)", 56f, circles[0].width, 1f)
        val (ring, _) = circleInk(emptyMap(), "#1E40FF", "control-ring")
        assertTrue("CONTROL: the frame shows today's unselected ring", ring > 10)
        assertTrue("filled discs on both plans: $filled vs ring $ring", filled > ring * 3)
    }

    @Test fun `a dot is only a centre dot of the selected colour, not today's filled check disc`() {
        val (dot, _) = circleInk(mapOf("radio_style" to "dot", "radio_unselected_style" to "filled", "radio_size" to 24), "#FF2D55", "dot-only")
        val (disc, _) = circleInk(mapOf("radio_size" to 24), "#FF2D55", "control-check-24")
        assertTrue("the dot is drawn in radio_color", dot > 0)
        assertTrue("a dot of half the diameter: $dot vs a check disc $disc", dot < disc / 2)
    }

    @Test fun `radio_size grows the check disc`() {
        val (big, circles) = circleInk(mapOf("radio_size" to 40), "#FF2D55", "check-40")
        assertEquals(80f, circles[0].width, 1f)
        val (control, _) = circleInk(emptyMap(), "#FF2D55", "control-check")
        assertTrue("CONTROL: the frame shows today's selected circle", control > 20)
        assertTrue("a 40dp disc: $big vs $control", big > control * 2)
    }

    @Test fun `grouped_list draws the indicator too`() {
        val (filled, circles) = circleInk(mapOf("plan_display_style" to "grouped_list", "radio_unselected_style" to "filled", "radio_size" to 28),
            "#1E40FF", "grouped-filled", GroupedPlanListTags.CIRCLE_LEADING)
        assertEquals(2, circles.size)
        assertEquals(56f, circles[0].width, 1f)
        val (ring, _) = circleInk(mapOf("plan_display_style" to "grouped_list"), "#1E40FF", "grouped-control", GroupedPlanListTags.CIRCLE_LEADING)
        assertTrue("filled unselected disc: $filled vs ring $ring", filled > ring * 2)
    }
}
