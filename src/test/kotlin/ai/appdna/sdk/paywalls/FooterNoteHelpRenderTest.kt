package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Through the real `PaywallScreen` (xhdpi): a cta section's `footer_note_help_icon` draws a glyph just after the footer
 * note chip, and with `footer_note_help_url` a tap on it opens that link (an ACTION_VIEW intent, the `link` action every
 * authored link uses). Without an icon there is no glyph (the CONTROL). iOS `FooterNoteHelpTests` pins the resolver;
 * the rule is pinned by `paywall_purchase_elements` (`footer_note_help`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class FooterNoteHelpRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(extra: Map<String, Any>) {
        val cta = mapOf("id" to "c", "type" to "cta", "data" to (mapOf<String, Any>(
            "footer_note_text" to "Pay with a card", "footer_note_icon" to "check-circle") + extra))
        val doc = mapOf<String, Any>("id" to "pw_help", "name" to "Help",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true)))), cta),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_help", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun `the help glyph sits after the chip and a tap opens its link`() {
        render(emptyMap())
        assertEquals("CONTROL: no icon, no glyph", 0,
            compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_FOOTER_HELP, useUnmergedTree = true).fetchSemanticsNodes().size)
        render(mapOf("footer_note_help_icon" to "help-circle", "footer_note_help_color" to "#9E9690",
            "footer_note_help_url" to "https://example.com/help"))
        val chip = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_FOOTER_NOTE, useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val help = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_FOOTER_HELP, useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        // xhdpi: 10 dp after the chip = 20 px; a 16 dp glyph = 32 px, vertically centred on the chip.
        assertEquals("10 dp after the chip", 20f, help.left - chip.right, 2f)
        assertEquals("16 dp glyph", 32f, help.width, 2f)
        assertTrue("centred on the chip", kotlin.math.abs(help.center.y - chip.center.y) < 3f)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_FOOTER_HELP, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val started = shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity
        assertEquals(android.content.Intent.ACTION_VIEW, started?.action)
        assertEquals("https://example.com/help", started?.data?.toString())
    }

    @Test fun `without a URL the glyph is drawn but opens nothing`() {
        render(mapOf("footer_note_help_icon" to "help-circle"))
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_FOOTER_HELP, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertNull(shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity)
    }
}
