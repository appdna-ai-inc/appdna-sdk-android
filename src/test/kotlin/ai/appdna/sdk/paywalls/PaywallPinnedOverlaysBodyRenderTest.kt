package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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
 * The paywall body against the pinned group, RENDERED through the real `PaywallScreen` and read back as pixels.
 * A white page; a body of red header blocks (spacing 0, each authored `top_inset: 0`) far taller than the screen, so the
 * body is red with no white between its blocks; a pinned CTA on a translucent blue `pinned_fade_color`. (A header
 * keeps 40 above its title by default, outside its coloured container: that would put a 40dp band of white page
 * between every two blocks, and the sampled row could land on white whatever the body does.) Sampled across the
 * group's 40dp footer band (`layout.footer_padding`), under the button:
 *   - unset: the body stops at the group's top edge, so the band is blue over the white PAGE (no red);
 *   - `pinned_overlays_body: true`: the body runs on under the group, so the band is blue over the red BODY.
 * Both CTAs still buy. iOS draws the same (`PaywallRenderer` masks the body at the group's top unless the key is set);
 * the decode is pinned by the shared fixture `paywall_purchase_elements`. Synthetic products and copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallPinnedOverlaysBodyRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val bought = mutableListOf<String>()

    private fun render(ctaConfig: Map<String, Any>) {
        val blocks = (1..24).map { i ->
            mapOf("id" to "h$i", "type" to "header", "data" to mapOf("title" to "Row $i", "top_inset" to 0),
                "style" to mapOf("container" to mapOf("background" to mapOf("type" to "color", "color" to "#FF0000"))))
        }
        val doc = mapOf<String, Any>(
            "id" to "pw_under", "name" to "Under the pinned group",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 0, "footer_padding" to 40),
            "sections" to blocks + listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true),
                ))),
                mapOf("id" to "c", "type" to "cta", "data" to ctaConfig),
            ),
            "cta" to mapOf("text" to "Continue", "style" to mapOf("bg_color" to "#000000", "text_color" to "#FFFFFF", "corner_radius" to 28)),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_under", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { plan, _ -> bought += plan.id }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun snap(name: String) {
        val path = "build/tmp/pinned-under/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    /** (red-on-blue px, blue-on-white px) along one row of the group's footer band, under the CTA (xhdpi: 2px per dp). */
    private fun footerBand(): Pair<Int, Int> {
        val zone = compose.onNodeWithTag(PaywallPurchaseElements.TAG_PINNED_FADE, useUnmergedTree = true).getBoundsInRoot()
        val img = compose.onRoot().roboBitmap("pinned-under")
        // 10dp above the group's bottom, in its 40dp footer gap. Not measured from the "Continue" node: that is the LABEL,
        // and a row derived from it fell inside the button.
        val y = ((zone.bottom.value - 10f) * 2).toInt().coerceIn(0, img.height - 1)
        var redBlue = 0; var whiteBlue = 0
        for (x in 60 until img.width - 60) {
            val px = img.getPixel(x, y)
            val r = (px shr 16) and 0xFF; val g = (px shr 8) and 0xFF; val b = px and 0xFF
            if (r > 90 && g < 40 && b > 90) redBlue++           // half blue over red: ~(128, 0, 128)
            if (r in 90..170 && g in 90..170 && b > 200) whiteBlue++ // half blue over white: ~(128, 128, 255)
        }
        return redBlue to whiteBlue
    }

    @Test fun `pinned_overlays_body runs the body on under the group, seen through its translucent colour, and the CTA buys`() {
        render(mapOf("pinned_fade_color" to "#0000FF80", "pinned_fade_height" to 16, "pinned_overlays_body" to true))
        snap("overlays")
        assertEquals("the body is laid out under the group", 1, compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_BODY_UNDER_PINNED, useUnmergedTree = true).fetchSemanticsNodes().size)
        val (redBlue, whiteBlue) = footerBand()
        assertTrue("the red body shows through the blue band ($redBlue red-on-blue px, $whiteBlue on white)", redBlue > 200 && whiteBlue == 0)
        compose.onNodeWithText("Continue", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals(listOf("y"), bought)
    }

    @Test fun `CONTROL unset stops the body at the group's top, so the band is blue over the page, and the CTA buys`() {
        render(mapOf("pinned_fade_color" to "#0000FF80", "pinned_fade_height" to 16))
        snap("default")
        assertEquals(0, compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_BODY_UNDER_PINNED, useUnmergedTree = true).fetchSemanticsNodes().size)
        val (redBlue, whiteBlue) = footerBand()
        assertTrue("no body under the band ($redBlue red-on-blue px, $whiteBlue on white)", redBlue == 0 && whiteBlue > 200)
        compose.onNodeWithText("Continue", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        assertEquals(listOf("y"), bought)
    }
}
