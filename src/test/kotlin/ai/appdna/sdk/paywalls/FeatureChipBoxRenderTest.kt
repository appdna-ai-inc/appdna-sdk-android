package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A features section drawn as chips (`layout_type: chips`), RENDERED through the real `PaywallScreen`: each chip is one
 * line of its text (1.2 x the item size) with 8 above and below, rows 8 apart — the box iOS draws
 * (`PaywallPurchaseElements.featureChipBox`, pinned by `paywall_purchase_elements` `feature_chip_box`). The chip used
 * to inherit the body line height (24sp) and drew ~40dp tall on a ~48dp pitch. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class FeatureChipBoxRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(size: Int?) {
        val items = listOf("One item", "Two item", "Three item", "Four item", "Five item", "Six item").map { mapOf("text" to it) }
        val data = mutableMapOf<String, Any>("layout_type" to "chips", "items" to items)
        if (size != null) data["item_font_size"] = size
        val doc = mapOf<String, Any>("id" to "pw_chips", "name" to "Chips",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "f", "type" to "features", "data" to data)), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_chips", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            // in the app's MaterialTheme, as PaywallActivity draws it: its body line (24sp) is what a chip inherited.
            compose.setContent { androidx.compose.material3.MaterialTheme(colorScheme = androidx.compose.material3.lightColorScheme()) { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun chips() = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_FEATURE_CHIP, useUnmergedTree = true)
        .fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun `a 14sp chip is one line tall, rows on a 41dp pitch`() {
        render(null)
        val c = chips()
        assertEquals("six chips", 6, c.size)
        val h = c[0].height / 2f   // xhdpi: 2 px per dp
        assertEquals("one 16.8 line + 16 = 32.8dp: $h", 32.8f, h, 1.2f)
        val tops = c.map { it.top }.distinct().sorted()
        assertTrue("more than one row: $tops", tops.size >= 2)
        val pitch = (tops[1] - tops[0]) / 2f
        assertEquals("rows 32.8 + 8 apart: $pitch", 40.8f, pitch, 1.5f)
    }

    @Test fun `an authored item_font_size scales the line`() {
        render(18)
        assertEquals("one 21.6 line + 16: ${chips()[0].height / 2f}", 37.6f, chips()[0].height / 2f, 1.2f)
    }
}
