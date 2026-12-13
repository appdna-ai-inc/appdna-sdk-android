package ai.appdna.sdk.messages

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNADeepLinkDelegate
import ai.appdna.sdk.AppDNAInAppMessageDelegate
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A journey-delivered message, presented by the REAL listener over a foreground activity, and its CTA CLICKED: the
 * host's `onMessageAction` fires, the host's deep-link delegate gets the link, and the message closes. Only the
 * Firestore subscription is replaced. `PendingMessageCtaHostNotifyTest` calls the notifier directly, so on its own it
 * stays green with its call removed from the tap.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PendingMessageTappedTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val actions = mutableListOf<Triple<String, String, Map<String, Any>?>>()
    private var hostScreen: android.app.Dialog? = null
    private val links = mutableListOf<Pair<String, String?>>()

    @After
    fun clear() {
        AppDNA.inAppMessages.setDelegate(null)
        AppDNA.deepLinks.setDelegate(null)
    }

    @Test
    fun `tapping a delivered message's CTA reaches the host`() {
        AppDNA.inAppMessages.setDelegate(object : AppDNAInAppMessageDelegate {
            override fun onMessageAction(messageId: String, action: String, data: Map<String, Any>?) {
                actions += Triple(messageId, action, data)
            }
        })
        AppDNA.deepLinks.setDelegate(object : AppDNADeepLinkDelegate {
            override fun onDeepLinkReceived(url: String, params: Map<String, String>) {
                links += url to params["appdna_source"]
                // As a host that answers the link with its own window over whatever is on screen.
                hostScreen = android.app.Dialog(compose.activity).apply { setTitle("host screen"); show() }
            }
        })
        var consumed = 0
        val listener = PendingMessageListener(
            eventTracker = null, appContext = null,
            subscribe = { _, _, _, onAdded ->
                onAdded(PendingMessageListener.Delivery("d3", mapOf(
                    "message_type" to "modal", "trigger" to "journey", "consumed" to false,
                    "content" to mapOf(
                        "title" to "A synthetic title", "cta_text" to "Open the offer",
                        "cta_action" to mapOf("type" to "deep_link", "url" to "exampleapp://offer"),
                    ),
                )) { consumed++ });
                { }
            },
        )
        compose.runOnUiThread { listener.follow("org", "app", "anon", null) }
        compose.waitForIdle()
        compose.onAllNodesWithText("Open the offer").assertCountEquals(1) // control: the message is on screen
        assertEquals("shown once", 1, consumed)
        assertTrue("nothing before the tap", actions.isEmpty() && links.isEmpty())

        compose.onNodeWithText("Open the offer").performClick()
        compose.waitForIdle()
        assertEquals(listOf(Triple("d3", "deep_link", mapOf<String, Any>("url" to "exampleapp://offer"))), actions)
        assertEquals(listOf("exampleapp://offer" to "in_app_message"), links)
        compose.onAllNodesWithText("Open the offer").assertCountEquals(0)
        // The order: our message leaving must not take the host's screen with it.
        assertTrue("the host's screen is up after the message closed", hostScreen?.isShowing == true)
    }
}
