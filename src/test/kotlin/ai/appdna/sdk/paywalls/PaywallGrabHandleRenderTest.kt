package ai.appdna.sdk.paywalls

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
 * RENDERED through the real `PaywallScreen`: a `swipe_down` paywall draws its grab handle unless `dismiss.show_grab_handle`
 * is `false`; an `x_button` paywall draws none. The rule is pinned by `dto_parsing/paywall_grab_handle`. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallGrabHandleRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun handles(dismiss: Map<String, Any>): Int {
        val doc = mapOf<String, Any>("id" to "pw_grab", "name" to "grab", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Your plan"))),
            "cta" to mapOf("text" to "Continue"), "dismiss" to dismiss)
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_grab", doc) ?: error("paywall did not parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        return compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_GRAB_HANDLE, useUnmergedTree = true).fetchSemanticsNodes().size
    }

    @Test fun swipeDownDrawsItsHandleByDefault() = assertEquals(1, handles(mapOf("allowed" to true, "style" to "swipe_down")))

    @Test fun anAuthoredFalseTurnsTheHandleOff() =
        assertEquals(0, handles(mapOf("allowed" to true, "style" to "swipe_down", "show_grab_handle" to false)))

    @Test fun controlAnXButtonDrawsNoHandle() =
        assertEquals(0, handles(mapOf("allowed" to true, "style" to "x_button", "show_grab_handle" to true)))
}
