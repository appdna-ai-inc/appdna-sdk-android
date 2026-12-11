package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3226 (SPEC-569): a section whose `style.container` paints a background but authors no vertical padding draws that
 * background over its WHOLE console box, as the console preview draws it (box padding and `containerCSS` on one element):
 * - a `legal` (box 8 / 8, nothing at its own edges) paints 8 above and 8 below its text;
 * - a `features` list (box 16 / 16; its row's own 6 / 6 half gaps are part of it) paints 16 above and below its row
 *   (within 2 dp: the row's icon can be taller than its text);
 * - an authored `style.margin.top` stays OUTSIDE the background (the colour starts the margin below the section above).
 * RENDERED through the real `PaywallScreen` (mdpi: 1 px = 1 dp) and read back as pixels via Roborazzi.
 * THE CONTROL: an authored vertical container padding (12 / 12) was already inside the background before the fix and
 * stays the same, so the harness is seen to measure the painted card and not the page. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class ContainerBackgroundCoversBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val red = 0xE01010

    private fun render(sections: List<Map<String, Any>>) {
        val doc = mapOf<String, Any>("id" to "pw_bg", "name" to "bg", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16), "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_bg", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
    }

    /** First and last row (px) holding a pixel within a few levels of [red]: the painted background's vertical extent. */
    private fun redRows(): Pair<Int, Int> {
        val bmp = compose.onRoot().roboBitmap("container-bg-box")
        val r = (red shr 16) and 0xFF; val g = (red shr 8) and 0xFF; val b = red and 0xFF
        var y0 = -1; var y1 = -1
        for (y in 0 until bmp.height) {
            var hit = false
            for (x in 0 until bmp.width) {
                val p = bmp.getPixel(x, y)
                if (Math.abs(((p shr 16) and 0xFF) - r) <= 6 && Math.abs(((p shr 8) and 0xFF) - g) <= 6 && Math.abs((p and 0xFF) - b) <= 6) { hit = true; break }
            }
            if (hit) { if (y0 < 0) y0 = y; y1 = y }
        }
        check(y0 >= 0) { "no background painted" }
        return y0 to y1
    }

    /** (space above the text inside the background, space below it), in dp. */
    private fun insets(text: String): Pair<Float, Float> {
        val t = compose.onNodeWithText(text, useUnmergedTree = true).getBoundsInRoot()
        val (y0, y1) = redRows()
        val above = t.top.value - y0
        val below = (y1 + 1) - t.bottom.value
        println("[3226] '$text': background $y0..$y1, text ${t.top.value}..${t.bottom.value}, above $above below $below")
        return above to below
    }

    private fun legal(id: String, text: String, style: Map<String, Any>): Map<String, Any> =
        mapOf("id" to id, "type" to "legal", "data" to mapOf("text" to text, "alignment" to "left"), "style" to style)

    private fun bg(extra: Map<String, Any> = emptyMap()) = mapOf("container" to (mapOf<String, Any>("background" to mapOf("type" to "color", "color" to "#E01010")) + extra))

    @Test fun aLegalBackgroundCoversItsWholeBox() {
        render(listOf(legal("l", "Billed yearly", bg())))
        val (above, below) = insets("Billed yearly")
        assertEquals("legal box top inside the background", 8f, above, 1f)
        assertEquals("legal box bottom inside the background", 8f, below, 1f)
    }

    @Test fun aFeaturesBackgroundCoversItsWholeBox() {
        render(listOf(mapOf("id" to "f", "type" to "features", "data" to mapOf("features" to listOf("Unlimited saves")), "style" to bg())))
        val (above, below) = insets("Unlimited saves")
        // the console's 16 / 16; the row itself sits in its own 6 / 6 half gaps, which Android draws inside the section
        assertEquals("features box top inside the background", 16f, above, 2f)
        assertEquals("features box bottom inside the background", 16f, below, 2f)
    }

    @Test fun anAuthoredMarginStaysOutsideTheBackground() {
        render(listOf(legal("a", "First line above", emptyMap()), legal("b", "Second line below", bg() + mapOf("margin" to mapOf("top" to 20)))))
        val upper = compose.onNodeWithText("First line above", useUnmergedTree = true).getBoundsInRoot()
        val (y0, _) = redRows()
        // the upper legal's bottom 8, then the margin 20, then the background starts (its own 8 is inside it)
        assertEquals("margin outside, box inside", 28f, y0 - upper.bottom.value, 1f)
        val (above, _) = insets("Second line below")
        assertEquals(8f, above, 1f)
    }

    @Test fun controlAnAuthoredVerticalPaddingIsInsideTheBackground() {
        render(listOf(legal("l", "Billed yearly", bg(mapOf("padding" to mapOf("top" to 12, "bottom" to 12))))))
        val (above, below) = insets("Billed yearly")
        assertEquals(12f, above, 1f)
        assertEquals(12f, below, 1f)
    }
}
