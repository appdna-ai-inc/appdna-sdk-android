package ai.appdna.sdk.paywalls

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The paywall's separate Back button (`dismiss.back`) is not its close.
 *
 * It used to run the close's own `triggerDismiss()` (so the host got `DismissReason.DISMISSED`, the close's reason)
 * and carried the close's TalkBack label, `appdna_a11y_paywall_close` ("Close paywall"). This drives the REAL
 * [PaywallScreen]: the Back control is found by what TalkBack announces, tapped, and the reason it reports read
 * back; the close control is tapped too, so the test also proves the two are told apart (a harness that cannot
 * see the close would prove nothing about Back).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaywallBackControlTest {
    @get:Rule val compose = createComposeRule()

    private fun paywall(style: String, text: String? = null): PaywallConfig = PaywallConfigParser.parseSinglePaywall(
        "pw_back_control",
        mapOf(
            "id" to "pw_back_control", "name" to "Back control",
            "layout" to mapOf("type" to "stack"),
            "dismiss" to mapOf(
                "allowed" to true, "type" to "x_button",
                "back" to mapOf("enabled" to true, "style" to style, "position" to "top_left") +
                    (text?.let { mapOf("text" to it) } ?: emptyMap()),
            ),
            "sections" to emptyList<Any>(),
        ),
    ) ?: error("paywall did not parse")

    private fun render(style: String, text: String? = null): MutableList<DismissReason> {
        val reasons = mutableListOf<DismissReason>()
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                PaywallScreen(config = paywall(style, text), onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = { reasons += it })
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        return reasons
    }

    @Test
    fun `the Back chevron is announced as Back and reports BACK`() {
        val reasons = render("chevron")
        // Announced as "Back", and no longer as the close.
        compose.onAllNodesWithContentDescription("Back", useUnmergedTree = true).assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Close paywall", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithContentDescription("Back", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(listOf(DismissReason.BACK), reasons)
    }

    @Test
    fun `the Back text link is announced by its default text Back and reports BACK`() {
        val reasons = render("text_link")
        compose.onAllNodesWithText("Back", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithText("Back", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(listOf(DismissReason.BACK), reasons)
    }

    @Test
    fun `a Back text link with custom text is announced by that text, not Back`() {
        val reasons = render("text_link", text = "Not now")
        compose.onAllNodesWithText("Not now", useUnmergedTree = true).assertCountEquals(1)
        // No node overrides the visible text with "Back".
        compose.onAllNodesWithContentDescription("Back", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Not now", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(listOf(DismissReason.BACK), reasons)
    }

    @Test
    fun `control - the close is still the close`() {
        val reasons = render("chevron")
        compose.onNodeWithContentDescription("Close paywall", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(listOf(DismissReason.DISMISSED), reasons)
    }
}
