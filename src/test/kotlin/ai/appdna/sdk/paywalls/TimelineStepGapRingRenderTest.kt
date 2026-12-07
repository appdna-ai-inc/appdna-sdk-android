package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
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
 * RENDERED through the real `PaywallScreen` (xhdpi): an icon-disc timeline's `step_gap` moves each disc down by the
 * authored space under the step above it (unset 18 dp, the CONTROL), and an item's `icon_border_color` draws a ring
 * inside that disc's edge, `disc_border_width` wide, while the other discs stay plain (the CONTROL, in the same test).
 * iOS `TimelineStepGapRingRenderTests` is the same; the rules are pinned by `paywall_purchase_elements`
 * (`timeline_step_gap`, `timeline_disc_ring`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TimelineStepGapRingRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null
    private var frame = 0

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(extra: Map<String, Any>, ring: String? = null) {
        val items = listOf("Today", "Later", "Last").mapIndexed { i, title ->
            mapOf("title" to title, "subtitle" to "Step body", "icon_bg_color" to "#FFFFFF") +
                (if (i == 1 && ring != null) mapOf("icon_border_color" to ring) else emptyMap())
        }
        val timeline = mapOf("id" to "t", "type" to "timeline", "data" to (mapOf<String, Any>(
            "marker_style" to "icon_disc", "disc_size" to 40, "title_font_size" to 12, "item_subtitle_font_size" to 10,
            "items" to items) + extra))
        val doc = mapOf<String, Any>("id" to "pw_gap", "name" to "Steps",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true)))),
                timeline), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_gap", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun discTops(): List<Float> = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_DISC, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot.top }

    /** Red pixels inside every disc (the discs are white and carry no glyph, so only a red ring is red). */
    private fun redInk(): List<Int> {
        val path = "build/tmp/timeline-step-gap-ring/frame-${frame++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val root = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        return compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_DISC, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
            val b = node.boundsInRoot
            var n = 0
            for (y in b.top.toInt().coerceAtLeast(0) until b.bottom.toInt().coerceAtMost(root.height))
                for (x in b.left.toInt().coerceAtLeast(0) until b.right.toInt().coerceAtMost(root.width)) {
                    val px = root.getPixel(x, y)
                    if (((px shr 16) and 0xFF) > 200 && ((px shr 8) and 0xFF) < 60 && (px and 0xFF) < 60) n++
                }
            n
        }
    }

    @Test fun `step_gap moves each next disc down by the authored space`() {
        render(emptyMap())
        val base = discTops()
        assertEquals("CONTROL: three discs", 3, base.size)
        render(mapOf("step_gap" to 40))
        val wide = discTops()
        // xhdpi: 1 dp = 2 px. Each step adds (40 - 18) dp under the step above it.
        assertEquals("disc 1 moved by 22 dp", 44f, (wide[1] - wide[0]) - (base[1] - base[0]), 2f)
        assertEquals("disc 2 moved by 22 dp", 44f, (wide[2] - wide[1]) - (base[2] - base[1]), 2f)
        render(mapOf("compact" to true))
        val compact = discTops()
        assertEquals("CONTROL: compact keeps 10 dp", -16f, (compact[1] - compact[0]) - (base[1] - base[0]), 2f)
    }

    @Test fun `icon_border_color rings only its own disc, disc_border_width wide`() {
        render(emptyMap())
        val plain = redInk()
        assertEquals("CONTROL: no ring, no red", listOf(0, 0, 0), plain)
        render(emptyMap(), ring = "#FF0000")
        val thin = redInk()
        assertTrue("disc 1 ringed: $thin", thin[1] > 100)
        assertEquals("CONTROL: the other discs stay plain: $thin", 0, thin[0] + thin[2])
        render(mapOf("disc_border_width" to 4), ring = "#FF0000")
        val thick = redInk()
        assertTrue("a 4 dp ring lays down more red than 1 dp: $thick vs $thin", thick[1] > thin[1] * 2)
    }

    @Test fun `the resolvers clamp and fall back`() {
        val e = PaywallPurchaseElements
        assertEquals(18f, e.timelineStepGap(null), 0f)
        assertEquals(48f, e.timelineStepGap(PaywallSectionData(timeline_look = PaywallTimelineLook(step_gap = 80f))), 0f)
        assertEquals(null, e.discRing(PaywallGenericItem(icon_border_color = "  "), null))
        assertEquals("#D4D4D8" to 1f, e.discRing(PaywallGenericItem(icon_border_color = " #D4D4D8 "), null))
    }
}
