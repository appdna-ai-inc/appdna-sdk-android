package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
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
 * A `text_link` dismiss ("No thanks") under a CTA section sits INSIDE the section's box, 8 under the button, as the
 * console draws it (`<p class="text-sm" style="margin-top: 8">`). Measured through the real `PaywallScreen` from the
 * CTA button's bottom to the dismiss line's top. RED before: the dismiss was a 48 dp row below the CTA section's 16 box,
 * so its line started ~30 dp or more under the button. OPERATED: a tap on it dismisses the paywall.
 * THE CONTROL: the button and the dismiss are both found and the dismiss is below the button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class TextLinkDismissInCtaBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theDismissSitsEightUnderTheButtonAndDismisses() {
        val reasons = mutableListOf<DismissReason>()
        val plans = listOf(mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Plus", "price_display" to "\$0.00",
            "use_store_price" to false, "is_default" to true))
        val doc = mapOf<String, Any>("id" to "pw_tl", "name" to "tl", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16, "footer_padding" to 20),
            "sections" to listOf(
                mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Synthetic offer")),
                mapOf("id" to "c", "type" to "cta", "zone" to "bottom", "data" to mapOf("cta_action" to "purchase", "cta_height" to 44,
                    "pinned_panel_color" to "#FFFFFF", "pinned_panel_radius" to 0))),
            "plans" to plans,
            "cta" to mapOf("text" to "TRY IT FREE"),
            "dismiss" to mapOf("allowed" to true, "style" to "text_link", "text" to "NO THANKS", "color" to "#3C4BFF", "font_weight" to "bold", "delay_seconds" to 0))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_tl", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = { reasons += it }) }
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        val button = compose.onNode(hasClickAction() and hasText("TRY IT FREE", substring = true)).getUnclippedBoundsInRoot()
        val dismiss = compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val gap = (dismiss.top - button.bottom).value
        println("[tl] button bottom ${button.bottom} dismiss top ${dismiss.top} gap $gap dismiss height ${(dismiss.bottom - dismiss.top).value}")
        assertTrue("control: the dismiss is below the button", gap >= 0f)
        assertEquals("8 under the button, inside the CTA box", 8f, gap, 1.5f)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("a tap on the dismiss leaves the paywall once, as a plain dismissal", listOf(DismissReason.DISMISSED), reasons)
    }
}
