package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A Restore Purchases link in a `legal` section pinned to the bottom zone (`zone: "bottom"`) and placed ABOVE the CTA
 * section restores. The bottom-zone loop draws that shape; a legal row AFTER the CTA is drawn by the pinned-legal loop,
 * which always restored (control), as did the scrolling body (control). Real `PaywallScreen`, synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PaywallPinnedRestoreTest {
    @get:Rule val compose = createComposeRule()
    private var restores = 0

    private fun tapRestore(aboveCta: Boolean, zone: String? = "bottom"): Int {
        val legal = mapOf("id" to "l", "type" to "legal", "config" to mapOf("text" to "Renews until you cancel.",
            "links" to listOf(mapOf("label" to "Restore Purchases", "action" to "restore")))) + (zone?.let { mapOf("zone" to it) } ?: emptyMap())
        val plans = mapOf("id" to "p", "type" to "plans", "zone" to "bottom", "config" to mapOf("plan_display_style" to "radio_list", "plans" to listOf(
            mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "use_store_price" to false, "is_default" to true))))
        val cta = mapOf("id" to "c", "type" to "cta", "zone" to "bottom", "config" to mapOf<String, Any>())
        val header = mapOf("id" to "h", "type" to "header", "config" to mapOf("title" to "Pitch"))
        val doc = mapOf<String, Any>("id" to "pw_restore", "name" to "Pinned restore", "layout" to mapOf("type" to "stack"),
            "sections" to if (aboveCta) listOf(header, plans, legal, cta) else listOf(header, plans, cta, legal), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_restore", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = { restores++ }, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("Restore Purchases", useUnmergedTree = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        return restores
    }

    @Test fun `pinned above the CTA restores`() = assertEquals(1, tapRestore(aboveCta = true))

    @Test fun `control - pinned below the CTA restores`() = assertEquals(1, tapRestore(aboveCta = false))

    @Test fun `control - in the body above the CTA restores`() = assertEquals(1, tapRestore(aboveCta = true, zone = null))
}
