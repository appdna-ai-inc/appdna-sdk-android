package ai.appdna.sdk.messages

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNAInAppMessageDelegate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * #2767 — a CTA tap on a journey-delivered (pending) message tells the host's `onMessageAction`, exactly as a message
 * shown by its trigger does (`MessageManager`): the action type and `{"url": ...}`. Synthetic values only.
 */
@RunWith(RobolectricTestRunner::class)
class PendingMessageCtaHostNotifyTest {
    private class Recorder : AppDNAInAppMessageDelegate {
        val calls = mutableListOf<Triple<String, String, Map<String, Any>?>>()
        override fun onMessageAction(messageId: String, action: String, data: Map<String, Any>?) {
            calls += Triple(messageId, action, data)
        }
    }

    private val inline: (() -> Unit) -> Unit = { it() }

    @After fun tearDown() { AppDNA.inAppMessages.setDelegate(null) }

    @Test fun `a deep-link CTA on a pending message reaches onMessageAction with its url`() {
        val host = Recorder(); AppDNA.inAppMessages.setDelegate(host)
        PendingMessageListener.notifyHostOfCTA("d1", CTAAction(type = "deep_link", url = "exampleapp://offer"), inline)
        assertEquals(listOf(Triple("d1", "deep_link", mapOf<String, Any>("url" to "exampleapp://offer"))), host.calls)
    }

    @Test fun `a CTA with no action is reported as dismiss with no data`() {
        val host = Recorder(); AppDNA.inAppMessages.setDelegate(host)
        PendingMessageListener.notifyHostOfCTA("d2", null, inline)
        assertEquals("dismiss", host.calls.single().second)
        assertNull(host.calls.single().third)
    }

    @Test fun `with no host delegate nothing is called and nothing throws`() {
        AppDNA.inAppMessages.setDelegate(null)
        PendingMessageListener.notifyHostOfCTA("d3", CTAAction(type = "open_url", url = "https://example.com"), inline)
    }
}
