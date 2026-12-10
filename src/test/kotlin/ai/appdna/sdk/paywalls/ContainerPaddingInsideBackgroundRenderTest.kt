package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.ElementStyleConfig
import ai.appdna.sdk.core.BackgroundStyleConfig
import ai.appdna.sdk.core.SpacingConfig
import ai.appdna.sdk.core.StyleEngine
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * A section `style.container` with a background AND a padding draws the background AROUND the padding, as iOS
 * `applyContainerStyle` does (`.padding(...).background(...)`) and the console preview draws it: the coloured card spans
 * the same box it spans with no padding (an authored vertical padding replaces the SPEC-569 box's side, #3226), and the
 * content sits the padding inside it. RENDERED
 * through the real `PaywallScreen` (xhdpi, 2 px per dp) and read back as pixels; the CONTROL is the same card with no
 * padding, in the same test. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ContainerPaddingInsideBackgroundRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private data class Box4(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left + 1
        val height get() = bottom - top + 1
    }

    // Roborazzi, not `captureToImage()`: the latter waits on a redraw this tree never reports.
    private fun capture(): android.graphics.Bitmap = compose.onRoot().roboBitmap("container-padding")

    /** The box of every pixel within a few levels of [rgb]: the card's background. */
    private fun extent(bmp: android.graphics.Bitmap, rgb: Int): Box4? {
        var x0 = Int.MAX_VALUE; var x1 = -1; var y0 = Int.MAX_VALUE; var y1 = -1
        val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if (Math.abs(((p shr 16) and 0xFF) - r) <= 4 && Math.abs(((p shr 8) and 0xFF) - g) <= 4 && Math.abs((p and 0xFF) - b) <= 4) {
                x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
            }
        }
        return if (x1 < 0) null else Box4(x0, y0, x1, y1)
    }

    private fun renderPaywall(padding: Int?) {
        val container = buildMap<String, Any> {
            put("background", mapOf("type" to "color", "color" to "#3A3740"))
            if (padding != null) put("padding", mapOf("top" to padding, "right" to padding, "bottom" to padding, "left" to padding))
        }
        val features = mapOf("id" to "f", "type" to "features",
            "data" to mapOf("features" to listOf("First included thing", "Second included thing")),
            "style" to mapOf("container" to container))
        val doc = mapOf<String, Any>("id" to "pw_container_pad", "name" to "Container padding",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(features),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_container_pad", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun `a padded section card spans the unpadded card's box, its vertical padding replacing the box's`() {
        renderPaywall(null)
        val bare = extent(capture(), 0x3A3740) ?: error("CONTROL: the unpadded card is drawn")
        assertTrue("CONTROL: the card spans most of the page width: $bare", bare.width > 400)
        renderPaywall(16)
        val padded = extent(capture(), 0x3A3740) ?: error("the padded card is drawn")
        // 16dp = 32px a side at xhdpi. Padding OUTSIDE the background (the old order) moved every edge 32px inward.
        assertEquals("left edge: padded $padded vs bare $bare", bare.left.toFloat(), padded.left.toFloat(), 2f)
        assertEquals("right edge: padded $padded vs bare $bare", bare.right.toFloat(), padded.right.toFloat(), 2f)
        // SPEC-569 / #3226: the card is the section's console box. The bare card already spans the box (16 above and
        // below, its rows' own 6 inside it); an authored vertical padding REPLACES that side of the box, as the console
        // draws it, so 16 / 16 leaves the card the same height. (Before SPEC-569 it grew by 2 x 16.)
        assertEquals("an authored 16 replaces the box's 16, top and bottom: padded $padded vs bare $bare",
            bare.height.toFloat(), padded.height.toFloat(), 4f)
    }

    @Test fun `the helper draws the background around the padding and the content the padding inside it`() {
        val style = ElementStyleConfig(
            background = BackgroundStyleConfig(type = "color", color = "#3A3740"),
            padding = SpacingConfig(top = 10.0, right = 20.0, bottom = 30.0, left = 40.0),
        )
        compose.setContent {
            Box(Modifier.background(Color.White)) {
                Box(Modifier.testTag("card").run { with(StyleEngine) { applyContainerStyle(style) } }) {
                    Box(Modifier.testTag("content").size(50.dp))
                }
            }
        }
        compose.waitForIdle()
        val card = compose.onNodeWithTag("card").fetchSemanticsNode().boundsInRoot
        val content = compose.onNodeWithTag("content").fetchSemanticsNode().boundsInRoot
        assertEquals("content 40dp from the card's left", 80f, content.left - card.left, 1f)
        assertEquals("content 10dp from the card's top", 20f, content.top - card.top, 1f)
        val bg = extent(capture(), 0x3A3740) ?: error("the background is drawn")
        // The background fills the WHOLE card box (50 + 40 + 20 wide, 50 + 10 + 30 tall), not only the content's.
        assertEquals("background width $bg", 220, bg.width)
        assertEquals("background height $bg", 180, bg.height)
        assertEquals("background starts at the card's left", card.left, bg.left.toFloat(), 1f)
    }
}
