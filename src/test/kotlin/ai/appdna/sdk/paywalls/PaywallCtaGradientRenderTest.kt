package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2665: a paywall CTA section's `cta_gradient` (2+ stops) fills the button, as iOS (`CTAButton`) and the console
 * (`gradientToCSS`) draw it, and its stop positions are 0-100 (the console's GradientEditor / `GradientDefSchema`).
 * Android let any authored solid `bg_color` win over the gradient (the console's CTA editor always writes one), and
 * read the positions as 0-1, so `[0, 100]` collapsed to the first colour.
 * RENDERED through the real `PaywallScreen` (mdpi) and read back as pixels: the button's left end is the first stop and
 * its right end the last, with an authored `bg_color` present.
 * THE CONTROL: the same CTA with no gradient fills with its `bg_color`. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallCtaGradientRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    /** (left end, right end) pixel colours of the CTA face, at the label's height. */
    private fun ends(gradient: Boolean): Pair<Int, Int> {
        val data = buildMap<String, Any> {
            put("cta", mapOf("text" to "Start now", "style" to mapOf("bg_color" to "#C8C8F0")))
            if (gradient) put("cta_gradient", mapOf("type" to "linear", "angle" to 90,
                "stops" to listOf(mapOf("color" to "#0000FF", "position" to 0), mapOf("color" to "#FF0000", "position" to 100))))
        }
        val plans = mapOf("id" to "pl", "type" to "plans", "data" to mapOf("plans" to listOf(
            mapOf("id" to "yearly", "product_id" to "p.yearly", "name" to "Yearly", "price" to "$9.99", "is_default" to true))))
        val doc = mapOf<String, Any>("id" to "pw_grad", "name" to "grad", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(plans, mapOf("id" to "c", "type" to "cta", "data" to data)),
            "cta" to mapOf("text" to "Start now", "style" to mapOf("bg_color" to "#C8C8F0")))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_grad", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val label = compose.onNodeWithText("Start now", useUnmergedTree = true).getBoundsInRoot()
        val bmp = compose.onRoot().roboBitmap("cta-gradient")
        val y = ((label.top + label.bottom) / 2).value.toInt()
        // the face spans the page width less its padding (20): sample 8 dp inside each end
        val left = bmp.getPixel(28, y)
        val right = bmp.getPixel(bmp.width - 29, y)
        println("[2665] gradient=$gradient left #%06X right #%06X".format(left and 0xFFFFFF, right and 0xFFFFFF))
        return left to right
    }

    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test fun aGradientWinsOverTheSolidColourAndSpansItsStops() {
        val (left, right) = ends(gradient = true)
        assertTrue("left end is the first stop (blue): #%06X".format(left and 0xFFFFFF), b(left) > 180 && r(left) < 60)
        assertTrue("right end is the last stop (red): #%06X".format(right and 0xFFFFFF), r(right) > 180 && b(right) < 60)
    }

    @Test fun controlNoGradientFillsWithTheBgColour() {
        val (left, right) = ends(gradient = false)
        for (c in listOf(left, right)) assertTrue("solid #C8C8F0: #%06X".format(c and 0xFFFFFF),
            Math.abs(r(c) - 0xC8) <= 6 && Math.abs(g(c) - 0xC8) <= 6 && Math.abs(b(c) - 0xF0) <= 6)
    }
}
