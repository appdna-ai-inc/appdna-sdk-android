package ai.appdna.sdk.paywalls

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
 * A `legal` section's restore link restores purchases wherever the section sits: in the scrolling body, and pinned to the
 * bottom zone, where the tap was dropped. Rendered through the real `PaywallScreen`. Synthetic products and copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallPinnedRestoreTest {
    @get:Rule val compose = createComposeRule()
    private var restores = 0

    private fun tapRestore(zone: String?) {
        val legal = mapOf("id" to "l", "type" to "legal", "data" to mapOf("links" to listOf(mapOf("label" to "Restore Purchases", "action" to "restore"))))
        val doc = mapOf<String, Any>(
            "id" to "pw_restore", "name" to "Pinned restore", "layout" to mapOf("type" to "stack"),
            "sections" to listOf(
                mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                    mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$59.99", "use_store_price" to false, "is_default" to true),
                ))),
                mapOf("id" to "c", "type" to "cta", "data" to mapOf<String, Any>()),
                if (zone == null) legal else legal + ("zone" to zone),
            ),
            "cta" to mapOf("text" to "Continue"),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_restore", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = { restores++ }, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.onNodeWithText("Restore Purchases", useUnmergedTree = true).performClick()
        compose.waitForIdle()
    }

    @Test fun `a restore link pinned to the bottom zone restores`() { tapRestore("bottom"); assertEquals(1, restores) }

    @Test fun `control - the same link in the body restores`() { tapRestore(null); assertEquals(1, restores) }
}
