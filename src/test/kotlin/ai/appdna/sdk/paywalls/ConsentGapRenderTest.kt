package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Laid out through the real `PaywallScreen` (xhdpi, 1 dp = 2 px): a cta section's `consent_gap` is the space between the
 * consent row and the button, so the consent box sits that much further above the footer note under the button than the
 * unset 8 dp does (the CONTROL, in the same test). iOS `ConsentGapTests` pins the resolver; the rule is pinned by
 * `paywall_purchase_elements` (`consent_gap`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ConsentGapRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(extra: Map<String, Any>) {
        val cta = mapOf("id" to "c", "type" to "cta", "data" to (mapOf<String, Any>(
            "consent_text" to "I agree to the terms", "footer_note_text" to "A note") + extra))
        val doc = mapOf<String, Any>("id" to "pw_consent", "name" to "Consent",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99",
                        "period" to "year", "use_store_price" to false, "is_default" to true)))), cta),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_consent", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    /** Footer note top minus consent box top, in px. */
    private fun span(): Float {
        val box = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val note = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_FOOTER_NOTE, useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        return note.top - box.top
    }

    @Test fun `consent_gap widens the space above the button`() {
        render(emptyMap())
        val base = span()
        render(mapOf("consent_gap" to 20))
        assertEquals("20 dp vs the unset 8 dp", 24f, span() - base, 2f)
        render(mapOf("consent_gap" to 90))
        assertEquals("clamped to 40 dp", 64f, span() - base, 2f)
        render(mapOf("consent_gap" to 8))
        assertEquals("CONTROL: 8 dp authored is the unset look", 0f, span() - base, 1f)
    }

    /** CONTROL on its own: an authored 8 dp is exactly the unset look. */
    @Test fun `CONTROL an authored 8 dp gap is the unset look`() {
        render(emptyMap())
        val base = span()
        render(mapOf("consent_gap" to 8))
        assertEquals("8 dp authored is the unset look", 0f, span() - base, 1f)
    }
}
