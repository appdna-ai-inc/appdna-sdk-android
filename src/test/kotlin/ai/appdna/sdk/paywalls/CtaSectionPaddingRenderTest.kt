package ai.appdna.sdk.paywalls

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A CTA section's `style.container` padding is room around the section, as the console draws it; the button keeps its
 * `cta_height`. Measured through the real `PaywallScreen`. RED before: the padding (and the section's own 16 on the side
 * left unset) was inside the button's fixed height, so a 48 button drew 19.5.
 * THE CONTROL: the same paywall with no container draws the button at 48, the section's own 16 above the foot.
 * OPERATED: a tap 2 dp inside its top and its bottom edge buys.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class CtaSectionPaddingRenderTest {
    @get:Rule val compose = createComposeRule()

    private var bought = 0

    private data class Box(val top: Float, val bottom: Float, val left: Float, val right: Float) { val height get() = bottom - top }

    private fun button(container: Map<String, Any>?): Box {
        val cta = mutableMapOf<String, Any>("id" to "c", "type" to "cta", "zone" to "bottom", "data" to mapOf("cta_action" to "purchase", "cta_height" to 48))
        if (container != null) cta["style"] = mapOf("container" to container)
        val doc = mapOf<String, Any>("id" to "pw_pad", "name" to "pad", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16, "padding" to 20),
            "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Synthetic offer")), cta),
            "plans" to listOf(mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Plus", "price_display" to "\$1.00", "use_store_price" to false, "is_default" to true)),
            "cta" to mapOf("text" to "START"), "dismiss" to mapOf("allowed" to false))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_pad", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> bought++ }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        val b = compose.onNode(hasClickAction() and hasText("START", substring = true)).getUnclippedBoundsInRoot()
        println("[cta-pad] $container -> $b")
        return Box(b.top.value, b.bottom.value, b.left.value, b.right.value)
    }

    @Test fun control_noContainerDrawsTheAuthoredHeight() {
        val b = button(null)
        assertEquals("the button's authored height", 48f, b.height, 0.6f)
        assertEquals("the section's own 16 under it", UNPADDED_FOOT, b.bottom, 0.6f)
    }

    @Test fun aBottomPaddingIsUnderTheButtonNotInsideIt() {
        val b = button(mapOf("padding" to mapOf("bottom" to 6)))
        assertEquals("the button keeps its height", 48f, b.height, 0.6f)
        assertEquals("6 replaces the section's own 16 below", UNPADDED_FOOT + 10f, b.bottom, 0.6f)
    }

    /** A tap on the SCREEN, 2 dp inside the authored button's edge (its foot is at 782 with 6 under it): the top one missed the squashed button. A tap starts the purchase, so one per paywall. */
    private fun tapBuys(atTop: Boolean) {
        button(mapOf("padding" to mapOf("bottom" to 6)))
        compose.onRoot().performTouchInput { click(Offset(196f, if (atTop) UNPADDED_FOOT + 10f - 48f + 2f else UNPADDED_FOOT + 10f - 2f)) }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("one tap, one purchase", 1, bought)
    }

    @Test fun aTapAtTheTopEdgeBuys() = tapBuys(atTop = true)

    @Test fun aTapAtTheBottomEdgeBuys() = tapBuys(atTop = false)

    @Test fun sidePaddingNarrowsTheButton() {
        val b = button(mapOf("padding" to mapOf("left" to 10, "right" to 10, "top" to 8, "bottom" to 12)))
        assertEquals("the button keeps its height", 48f, b.height, 0.6f)
        assertEquals("20 of page padding and 10 of the section's", 30f, b.left, 0.6f)
        assertEquals(393f - 30f, b.right, 0.6f)
    }

    @Test fun aPaintedSectionKeepsTheButtonsHeight() {
        val b = button(mapOf("background" to mapOf("type" to "color", "color" to "#EEEEEE"), "corner_radius" to 12, "padding" to mapOf("bottom" to 12.5)))
        assertEquals("a section with its own fill and padding: the button keeps its height", 48f, b.height, 0.6f)
    }

    private companion object {
        /** The button's foot with no container, pinned by the control: the section's own 16 is under it. */
        const val UNPADDED_FOOT = 772f
    }
}
