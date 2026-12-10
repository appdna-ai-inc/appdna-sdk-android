package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.IconReference
import ai.appdna.sdk.core.MaterialIconMapping
import ai.appdna.sdk.core.iconVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the real `PaywallScreen` (xhdpi) and read back as pixels: an icon-disc timeline's
 * `icon_style: outline` draws each disc glyph as LUCIDE's own outline glyph for a Lucide name (the console's glyph; the
 * Material outlined twin drew a closed padlock for `unlock`), which lays down less ink inside the disc than the filled
 * icon drawn when the key is unset (the CONTROL, in the same test). iOS `TimelineIconStyleRenderTests`
 * is the same; the rule is pinned by `paywall_purchase_elements` (`timeline_icon_style`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TimelineIconStyleRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null
    private var frame = 0

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(extra: Map<String, Any>) {
        val items = listOf("unlock" to "Today", "bell" to "Later", "thumbs-up" to "Last").map { (icon, title) ->
            mapOf("title" to title, "subtitle" to "Step body", "icon" to icon, "icon_color" to "#111111", "icon_bg_color" to "#FFFFFF")
        }
        val timeline = mapOf("id" to "t", "type" to "timeline", "data" to (mapOf<String, Any>(
            "marker_style" to "icon_disc", "disc_size" to 48, "items" to items) + extra))
        val doc = mapOf<String, Any>("id" to "pw_2848", "name" to "Icons",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true)))),
                timeline), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2848", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun renderChip(extra: Map<String, Any>) {
        val cta = mapOf("id" to "c", "type" to "cta", "data" to (mapOf<String, Any>(
            "footer_note_text" to "Pay with a card", "footer_note_icon" to "heart", "footer_note_text_color" to "#111111",
            "footer_note_bg_color" to "#FFFFFF") + extra))
        val doc = mapOf<String, Any>("id" to "pw_2848c", "name" to "Chip",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true)))), cta),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_2848c", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    /** Dark pixels inside every disc (the glyphs only: the discs are white). */
    private fun glyphInk(tag: String = PaywallPurchaseElements.TAG_TIMELINE_DISC): List<Int> {
        // Roborazzi, not `captureToImage()`: the latter waits on a redraw this tree never reports (MessageFillColourTest).
        val path = "build/tmp/timeline-icon-style/frame-${frame++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val root = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        return compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
            val b = node.boundsInRoot
            var n = 0
            for (y in b.top.toInt().coerceAtLeast(0) until b.bottom.toInt().coerceAtMost(root.height))
                for (x in b.left.toInt().coerceAtLeast(0) until b.right.toInt().coerceAtMost(root.width)) {
                val px = root.getPixel(x, y)
                if (((px shr 16) and 0xFF) < 80 && ((px shr 8) and 0xFF) < 80 && (px and 0xFF) < 80) n++
            }
            n
        }
    }

    @Test fun `outline glyphs lay down less ink than the filled default`() {
        render(emptyMap())
        val filled = glyphInk()
        assertEquals("CONTROL: three discs", 3, filled.size)
        filled.forEach { assertTrue("CONTROL: every filled glyph is drawn: $filled", it > 40) }
        render(mapOf("icon_style" to "outline"))
        val outline = glyphInk()
        outline.forEach { assertTrue("CONTROL: every outline glyph is drawn, not dropped: $outline", it > 15) }
        // Every disc: the outlined glyph is a hollow stroke, far less ink than the filled one (the filled unlock is the
        // solid-bodied open lock, not Material's cut-out one).
        listOf(0, 1, 2).forEach { i ->
            assertTrue("disc $i outline ${outline[i]} vs filled ${filled[i]}", outline[i] < filled[i] - filled[i] / 5)
        }
        render(mapOf("icon_style" to "hollow"))
        assertEquals("CONTROL: an unknown word keeps filled", filled, glyphInk())
    }

    @Test fun `outline discs draw Lucide's own glyph, as the console does`() {
        render(mapOf("icon_style" to "outline"))
        assertEquals("every outline disc draws its Lucide glyph", 3,
            compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_LUCIDE_GLYPH, useUnmergedTree = true).fetchSemanticsNodes().size)
        listOf("unlock", "bell", "thumbs-up").forEach { n ->
            assertEquals("Lucide.$n", PaywallPurchaseElements.timelineLucideOutline(n, PaywallSectionData(timeline_look = PaywallTimelineLook(icon_style = "outline")))?.name)
        }
        render(emptyMap())
        assertEquals("CONTROL: the filled default draws no Lucide glyph", 0,
            compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_LUCIDE_GLYPH, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun `footer_note_icon_style outline draws the chip icon hollow`() {
        renderChip(emptyMap())
        val filled = glyphInk(PaywallPurchaseElements.TAG_FOOTER_NOTE)
        assertEquals("CONTROL: one chip", 1, filled.size)
        renderChip(mapOf("footer_note_icon_style" to "outline"))
        val outline = glyphInk(PaywallPurchaseElements.TAG_FOOTER_NOTE)
        // Same words in both; only the heart differs (Icons.Filled.Favorite vs Icons.Outlined.Favorite).
        assertTrue("chip ink outline ${outline[0]} vs filled ${filled[0]}", outline[0] < filled[0] - 20)
        assertEquals("filled", PaywallPurchaseElements.footerNoteIconStyle(null))
    }

    @Test fun `the outlined twin is the Icons Outlined vector, the filled stays the default`() {
        assertSame(Icons.Outlined.LockOpen, iconVector(IconReference("lucide", "unlock"), outline = true))
        assertSame(Icons.Outlined.Notifications, iconVector(IconReference("lucide", "bell"), outline = true))
        assertSame(Icons.Outlined.ThumbUp, iconVector(IconReference("lucide", "thumbs-up"), outline = true))
        assertSame(MaterialIconMapping.SolidLockOpen, iconVector(IconReference("lucide", "unlock")))
        assertSame(Icons.Filled.Notifications, iconVector(IconReference("lucide", "bell")))
    }

    @Test fun `the resolver trims and folds case`() {
        assertEquals("filled", PaywallPurchaseElements.timelineIconStyle(null))
        assertEquals("outline", PaywallPurchaseElements.timelineIconStyle(PaywallSectionData(timeline_look = PaywallTimelineLook(icon_style = " Outline "))))
        assertEquals("filled", PaywallPurchaseElements.timelineIconStyle(PaywallSectionData(timeline_look = PaywallTimelineLook(icon_style = "hollow"))))
    }
}
