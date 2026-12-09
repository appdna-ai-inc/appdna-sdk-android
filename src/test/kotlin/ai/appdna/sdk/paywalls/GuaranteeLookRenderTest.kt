package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.getBoundsInRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `guarantee_layout: inline` — RENDERED through the real `PaywallScreen` (xhdpi): the guarantee is ONE row, the text
 * beside the icon at `font_size`, no capsule; the CONTROL (unset) keeps today's stacked look, the icon above a 12sp
 * capsule. iOS / console same; the rule is pinned by `paywall_purchase_elements` (`guarantee_look`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class GuaranteeLookRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(extra: Map<String, Any>) {
        val doc = mapOf<String, Any>("id" to "pw_g", "name" to "Guarantee",
            "background" to mapOf("type" to "color", "value" to "#101014"),
            "sections" to listOf(mapOf("id" to "g", "type" to "guarantee", "data" to (mapOf<String, Any>(
                "text" to "No commitment, cancel any time", "accent_color" to "#3CC46B", "icon" to "shield-check") + extra))),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_g", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun `inline draws one row with the text at font_size`() {
        render(mapOf("guarantee_layout" to "inline", "font_size" to 18, "text_color" to "#FFFFFF", "icon_color" to "#3CC46B"))
        compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_GUARANTEE_INLINE, useUnmergedTree = true).fetchSemanticsNodes().let {
            assertEquals("one inline row", 1, it.size)
        }
        val text = compose.onNodeWithText("No commitment, cancel any time", useUnmergedTree = true).getBoundsInRoot()
        val h = (text.bottom - text.top).value
        assertTrue("an 18sp line is taller than the 12sp capsule text: $h", h > 20f)
    }

    @Test fun `CONTROL unset keeps the stacked capsule`() {
        render(emptyMap())
        assertEquals("no inline row", 0,
            compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_GUARANTEE_INLINE, useUnmergedTree = true).fetchSemanticsNodes().size)
        val text = compose.onNodeWithText("No commitment, cancel any time", useUnmergedTree = true).getBoundsInRoot()
        val h = (text.bottom - text.top).value
        assertTrue("the 12sp capsule text: $h", h < 20f)
    }

    @Test fun `the resolver`() {
        val d = PaywallConfigParser.parseSinglePaywall("p", mapOf("id" to "p", "name" to "p", "sections" to listOf(
            mapOf("id" to "g", "type" to "guarantee", "data" to mapOf("text" to "x", "guarantee_layout" to " INLINE ", "font_size" to 14))),
        ))!!.sections.first()
        val g = PaywallPurchaseElements.guaranteeLook(d.data, d.looks)
        assertTrue(g.inline)
        assertEquals("checkmark.shield.fill", g.symbol)
        assertEquals(18f, g.iconSize)
        assertEquals(false, PaywallPurchaseElements.guaranteeLook(null, null).inline)
    }
}
