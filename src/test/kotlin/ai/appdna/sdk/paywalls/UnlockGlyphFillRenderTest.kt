package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.IconReference
import ai.appdna.sdk.core.MaterialIconMapping
import ai.appdna.sdk.core.iconVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A FILLED open lock (`unlock` / `lock-open`) draws a SOLID body, as iOS `lock.open.fill` and the console draw it.
 * Material's `Icons.Filled.LockOpen` cuts its body out, so it used to draw hollow on Android only. RENDERED through the
 * real `PaywallScreen` (xhdpi), an icon-disc timeline whose "Today" step is an unlock, read back as pixels. The CONTROL in
 * the same frame is the closed `lock`, whose Material filled body has always been solid. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UnlockGlyphFillRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(icons: List<String>) {
        val items = icons.mapIndexed { i, icon ->
            mapOf("title" to "Step $i", "subtitle" to "Step body", "icon" to icon, "icon_color" to "#111111", "icon_bg_color" to "#FFFFFF")
        }
        val timeline = mapOf("id" to "t", "type" to "timeline", "data" to mapOf<String, Any>(
            "marker_style" to "icon_disc", "disc_size" to 64, "items" to items))
        val doc = mapOf<String, Any>("id" to "pw_unlock", "name" to "Unlock",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(timeline),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_unlock", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private class Disc(val ink: Int, val bodyInteriorDark: Boolean)

    /**
     * Per disc: the dark pixels (the glyph: discs are white) and whether a point INSIDE the lock body is dark. The point
     * is read relative to the glyph's own ink box: x 28%, y 52% sits inside Material's body cut-out (6..18 x 10..20 of
     * 24) and clear of its keyhole, so a hollow body reads white there and a solid one reads dark.
     */
    private fun discs(name: String): List<Disc> {
        // Roborazzi, not `captureToImage()`: the latter waits on a redraw this tree never reports.
        val bmp = compose.onRoot().roboBitmap("unlock-glyph-fill/$name")
        fun dark(x: Int, y: Int): Boolean {
            val p = bmp.getPixel(x, y)
            return ((p shr 16) and 0xFF) < 80 && ((p shr 8) and 0xFF) < 80 && (p and 0xFF) < 80
        }
        return compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_DISC, useUnmergedTree = true).fetchSemanticsNodes().map { node ->
            val b = node.boundsInRoot
            val xs = b.left.toInt().coerceAtLeast(0) until b.right.toInt().coerceAtMost(bmp.width)
            val ys = b.top.toInt().coerceAtLeast(0) until b.bottom.toInt().coerceAtMost(bmp.height)
            var n = 0; var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
            for (y in ys) for (x in xs) if (dark(x, y)) { n++; x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
            if (n == 0) Disc(0, false) else {
                val px = x0 + ((x1 - x0) * 0.28f).toInt(); val py = y0 + ((y1 - y0) * 0.52f).toInt()
                // A 3x3 window, all dark: one stray anti-aliased pixel is not a body.
                Disc(n, (-1..1).all { dx -> (-1..1).all { dy -> dark(px + dx, py + dy) } })
            }
        }
    }

    @Test fun `a filled unlock draws a solid body, as the closed lock does`() {
        render(listOf("lock", "unlock", "lock-open"))
        val d = discs("lock-unlock")
        assertEquals("CONTROL: three discs", 3, d.size)
        assertTrue("CONTROL: the closed lock is drawn (${d[0].ink} px)", d[0].ink > 200)
        assertTrue("CONTROL: this harness sees a solid body (the closed lock)", d[0].bodyInteriorDark)
        listOf(1, 2).forEach { i ->
            assertTrue("disc $i: the open lock's body is solid", d[i].bodyInteriorDark)
            assertTrue("disc $i ink ${d[i].ink} vs the closed lock ${d[0].ink}", d[i].ink >= d[0].ink * 85 / 100)
        }
    }

    @Test fun `the filled open lock is the solid vector, never the hollow Material one`() {
        assertSame(MaterialIconMapping.SolidLockOpen, iconVector(IconReference("lucide", "unlock")))
        assertSame(MaterialIconMapping.SolidLockOpen, iconVector(IconReference("material", "lock_open")))
        assertSame(MaterialIconMapping.SolidLockOpen, iconVector(IconReference("sf-symbols", "lock.open.fill")))
        assertNotSame(Icons.Filled.LockOpen, MaterialIconMapping.SolidLockOpen)
        assertNotSame(Icons.Outlined.LockOpen, MaterialIconMapping.SolidLockOpen)
        assertSame("the outline style keeps the hollow open lock", Icons.Outlined.LockOpen,
            iconVector(IconReference("lucide", "unlock"), outline = true))
    }
}
