package ai.appdna.sdk.paywalls

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2813 — the icon-disc timeline's rail continues below the last disc (`connector_tail`), RENDERED through the real
 * `PaywallScreen`: the tail's laid-out size (xhdpi, 2 px per dp). Each check runs its CONTROL — the same paywall without
 * the key — in the same test. iOS `TimelineTailRenderTests` is the same; the rule is pinned by the shared fixture
 * `paywall_purchase_elements` (`timeline_tail`). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TimelineTailRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shown: MutableState<PaywallConfig>? = null

    private fun render(extra: Map<String, Any>) {
        val items = listOf(
            mapOf("title" to "Today", "subtitle" to "Everything opens.", "icon" to "lock"),
            mapOf("title" to "Day 5", "subtitle" to "A reminder.", "icon" to "bell"),
            mapOf("title" to "Day 7", "subtitle" to "The first charge.", "icon" to "star"),
        )
        val data = mapOf<String, Any>("marker_style" to "icon_disc", "connector_width" to 6, "items" to items,
            "connector_gradient" to mapOf("type" to "linear", "angle" to 180, "stops" to listOf(
                mapOf("color" to "#FFD9C2", "position" to 0), mapOf("color" to "#D8EEE3", "position" to 100)))) + extra
        val doc = mapOf<String, Any>("id" to "pw_tl_tail", "name" to "Timeline tail",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "t", "type" to "timeline", "data" to data)), "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_tl_tail", doc) ?: error("paywall did not parse")
        if (shown == null) {
            shown = mutableStateOf(cfg)
            compose.setContent { key(shown!!.value) { PaywallScreen(config = shown!!.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } }
        } else shown!!.value = cfg
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun tails() = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_TAIL, useUnmergedTree = true).fetchSemanticsNodes()

    @Test fun `connector_tail draws a rail that long below the last disc`() {
        render(emptyMap())
        assertEquals("CONTROL: no tail without the key", 0, tails().size)
        assertEquals("CONTROL: three discs", 3, compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_DISC, useUnmergedTree = true).fetchSemanticsNodes().size)
        render(mapOf("connector_tail" to 48))
        val t = tails()
        assertEquals(1, t.size)
        assertEquals("48dp tall: ${t[0].boundsInRoot}", 96f, t[0].boundsInRoot.height, 1f)
        assertEquals("the rail's width: ${t[0].boundsInRoot}", 12f, t[0].boundsInRoot.width, 1f)
        val lastDisc = compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TIMELINE_DISC, useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot
        assertEquals("it starts at the last disc's foot", lastDisc.bottom, t[0].boundsInRoot.top, 1f)
    }

    @Test fun `connectorTail clamps and its colour is the rail's last colour`() {
        assertEquals(0f, PaywallPurchaseElements.connectorTail(null))
        assertEquals(120f, PaywallPurchaseElements.connectorTail(PaywallSectionLooks(connector_tail = 500f)))
        assertEquals(0f, PaywallPurchaseElements.connectorTail(PaywallSectionLooks(connector_tail = -5f)))
        assertEquals("#AAAAAA", PaywallPurchaseElements.connectorTailHex(PaywallSectionData(line_color = "#AAAAAA")))
        assertNull(PaywallPurchaseElements.connectorTailHex(PaywallSectionData()))
    }
}
