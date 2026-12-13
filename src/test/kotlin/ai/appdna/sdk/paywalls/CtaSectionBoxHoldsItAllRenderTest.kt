package ai.appdna.sdk.paywalls

import android.graphics.Bitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A CTA section is ONE box around everything it holds, as the console draws it. Through the real `PaywallScreen`:
 *   - the `text_link` dismiss is inside the section's fill and padding, 8 under the button and above the footer row
 *     (RED before: it was drawn after the section, below its fill, with the section's bottom padding between it and the button);
 *   - the button's glow is not cut at the section's edge, with a fill or a `transparent` one (RED before: the container clipped it).
 * THE CONTROLS: the same paywall with no container keeps the link 8 under the button and the glow it had.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CtaSectionBoxHoldsItAllRenderTest {
    @get:Rule val compose = createComposeRule()
    private var dismissed = 0

    private fun render(container: Map<String, Any>?, data: Map<String, Any> = emptyMap(), link: Boolean = false) {
        val cta = mutableMapOf<String, Any>("id" to "c", "type" to "cta", "zone" to "bottom", "data" to (mapOf<String, Any>("cta_action" to "purchase", "cta_height" to 48) + data))
        if (container != null) cta["style"] = mapOf("container" to container)
        val doc = mapOf<String, Any>("id" to "pw_all", "name" to "all", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16, "padding" to 40),
            "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Synthetic offer")), cta),
            "plans" to listOf(mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Plus", "price_display" to "\$1.00", "use_store_price" to false, "is_default" to true)),
            "cta" to mapOf("text" to "START", "style" to mapOf("bg_color" to "#000000", "text_color" to "#FFFFFF", "corner_radius" to 0)),
            "dismiss" to if (link) mapOf("allowed" to true, "style" to "text_link", "text" to "NO THANKS", "color" to "#3C4BFF", "delay_seconds" to 0) else mapOf("allowed" to false))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_all", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = { dismissed++ }) }
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
    }

    private fun button() = compose.onNode(hasClickAction() and hasText("START", substring = true)).getUnclippedBoundsInRoot()
    private fun link() = compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).getUnclippedBoundsInRoot()
    private fun gap() = (link().top - button().bottom).value
    private fun Bitmap.at(x: Float, y: Float) = getPixel((x * 2).toInt(), (y * 2).toInt()) and 0xFFFFFF

    private val fill = mapOf<String, Any>("background" to mapOf("type" to "color", "color" to "#AACCEE"))
    private val glow = mapOf<String, Any>("button_shadow_color" to "#FF0000", "button_shadow_blur" to 24, "button_shadow_x" to 0, "button_shadow_y" to 0)

    @Test fun control_noContainerKeepsTheLinkEightUnderTheButton() {
        render(null, link = true)
        assertEquals(8f, gap(), 1f)
    }

    @Test fun aPaintedSectionHoldsTheLink() {
        render(fill, link = true)
        val l = link()
        assertEquals("8 under the button", 8f, gap(), 1f)
        val shot = compose.onRoot().roboBitmap("cta-box")
        assertEquals("the section's fill is behind the link", 0xAACCEE, shot.at(l.left.value + 4f, (l.top.value + l.bottom.value) / 2))
        assertEquals("and 12 under it, inside the section's own 16", 0xAACCEE, shot.at(l.left.value + 4f, l.bottom.value + 12f))
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("a tap on the link leaves the paywall, once", 1, dismissed)
    }

    @Test fun theSectionsBottomPaddingIsUnderTheLink() {
        render(fill + mapOf("padding" to mapOf("bottom" to 40)), link = true)
        val l = link()
        assertEquals("8 under the button, the padding is not between them", 8f, gap(), 1f)
        assertEquals("the 40 is under the link", 0xAACCEE, compose.onRoot().roboBitmap("cta-box").at(l.left.value + 4f, l.bottom.value + 36f))
    }

    @Test fun aPaddingAloneIsUnderTheLinkToo() {
        render(mapOf("padding" to mapOf("bottom" to 40)), link = true)
        assertEquals("8 under the button", 8f, gap(), 1f)
    }

    @Test fun theLinkIsAboveTheFooterRow() {
        render(null, data = mapOf("footer_note_text" to "A note"), link = true)
        val note = compose.onNodeWithText("A note", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the link ${link().bottom} is above the footer note ${note.top}", link().bottom <= note.top)
        assertEquals(8f, gap(), 1f)
    }

    /** Red pixels in the 6 dp just left of the button: outside the section's box, which is as wide as the button. */
    private fun glowLeftOfTheBox(): Int {
        val b = button()
        val shot = compose.onRoot().roboBitmap("cta-box")
        var n = 0
        for (y in (b.top.value * 2).toInt() until (b.bottom.value * 2).toInt()) for (x in ((b.left.value - 6) * 2).toInt() until (b.left.value * 2).toInt()) {
            val p = shot.getPixel(x, y)
            if (((p shr 16) and 0xFF) - ((p shr 8) and 0xFF) > 20) n++
        }
        println("[cta-box] glow pixels left of the box: $n")
        return n
    }

    @Test fun control_theGlowSpreadsWithNoContainer() { render(null, glow); assertTrue(glowLeftOfTheBox() > 200) }
    @Test fun control_noGlowNoRed() { render(fill); assertEquals(0, glowLeftOfTheBox()) }
    @Test fun aPaintedSectionDoesNotCutTheGlow() { render(fill, glow); assertTrue(glowLeftOfTheBox() > 200) }
    @Test fun aTransparentSectionDoesNotCutTheGlow() { render(mapOf("background" to mapOf("type" to "transparent")), glow); assertTrue(glowLeftOfTheBox() > 200) }
}
