package ai.appdna.sdk.paywalls

import ai.appdna.sdk.billing.BillingScenario
import ai.appdna.sdk.billing.FakeBillingClient
import android.app.Activity
import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A PENDING PURCHASE NEVER SHOWS THE FAILURE BANNER, AUTHORED OR NOT.
 *
 * The whole chain: the REAL [PaywallManager.handlePurchase] → `AppDNA.billing.purchase` → the REAL
 * NativeBillingManager over a FakeBillingClient whose launch sells a Play `PENDING` purchase (a slow
 * payment method). The paywall authors `post_purchase.on_failure` as `show_error`, the shape that used to
 * put "Payment failed" over a purchase that had not failed. Then the real `PaywallScreen` is rendered and
 * its text read, and the purchase is approved and delivered through `onPurchaseCompleted`.
 *
 * The control is the same paywall and the same authored `on_failure` on a REAL Play failure: the banner is
 * handed to the renderer and drawn. Without it, "no banner" could come from a harness that cannot show one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PendingPurchaseNoFailureBannerTest {

    @get:Rule
    val compose = createComposeRule()

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var sc: BillingScenario? = null
    private val authoredMessage = "Payment failed. Please try again."
    private val ctaText = "Start Free Trial"

    @After fun tearDown() {
        sc?.teardown()
        PaywallActivity.postPurchaseOverlay = null
    }

    private fun paywall(): PaywallConfig = PaywallConfigParser.parseSinglePaywall(
        "pw_pending",
        mapOf(
            "id" to "pw_pending",
            "name" to "Pending",
            "layout" to mapOf(
                "type" to "stack",
                "sections" to listOf(
                    mapOf(
                        "id" to "sec_plans",
                        "type" to "plans",
                        "config" to mapOf(
                            "plan_display_style" to "vertical_stack",
                            "plans" to listOf(
                                mapOf("id" to "plan_p", "product_id" to "p", "label" to "Lifetime", "price_display" to "$1.00", "is_default" to true),
                            ),
                        ),
                    ),
                ),
            ),
            "cta" to mapOf("text" to ctaText),
            "post_purchase" to mapOf("on_failure" to mapOf("action" to "show_error", "message" to authoredMessage)),
        ),
    ) ?: error("paywall did not parse")

    private class Spy : AppDNAPaywallDelegate {
        val failed = mutableListOf<String>()
        val completed = mutableListOf<String>()
        override fun onPaywallPurchaseFailed(paywallId: String, error: Throwable, errorType: String, productId: String?) { failed += errorType }
        override fun onPaywallPurchaseCompleted(paywallId: String, productId: String, transaction: ai.appdna.sdk.TransactionInfo) { completed += productId }
    }

    private fun tap(s: BillingScenario, spy: Spy) {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val manager = PaywallManager(
            remoteConfigManager = ai.appdna.sdk.config.RemoteConfigManager(null, ai.appdna.sdk.storage.LocalStorage(ctx), 3600L),
            eventTracker = ai.appdna.sdk.events.EventTracker(ai.appdna.sdk.IdentityManager(ai.appdna.sdk.storage.LocalStorage(ctx)), "1.0", "sandbox"),
        )
        val config = paywall()
        val plan = PaywallPlan(id = "plan_p", product_id = "p", name = "Lifetime", price = "$1.00")
        PaywallActivity.postPurchaseOverlay = null
        manager.handlePurchase(activity, "pw_pending", plan, config, emptyMap(), spy)
        s.idle(200)
    }

    private fun render() {
        compose.setContent {
            PaywallScreen(config = paywall(), onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    @Test
    fun `a Play purchase left pending with on_failure authored shows no banner, then completes when Play approves it`() {
        val s = BillingScenario(ctx, JSONObject("""{
          "product_details":{"p":{"price_micros":1000000,"currency":"USD","product_type":"inapp"}},
          "owned_purchases":[{"product_id":"p","token":"tok_pend","order_id":"GPA.pend","acknowledged":false,"product_type":"inapp","purchase_state":"PENDING"}],
          "listener_purchase_token":"tok_pend",
          "verify_replies":{"tok_pend":{"status":200,"consume":false,"expires_at":null,"is_trial":false}}
        }""")).also { sc = it }
        val spy = Spy()
        tap(s, spy)

        assertEquals("the host is still told the purchase is pending", listOf("pending"), spy.failed)
        assertNull("a pending purchase handed the renderer a failure banner", PaywallActivity.postPurchaseOverlay)
        render()
        compose.onNodeWithText(ctaText).assertExists() // the harness can read the paywall's text
        assertEquals("a pending purchase drew the failure banner", 0, compose.onAllNodesWithText(authoredMessage, substring = true).fetchSemanticsNodes().size)

        // Play approves the slow payment: the purchase completes later, through onPurchaseCompleted.
        s.fake.deliver(FakeBillingClient.purchase("p", "tok_pend", orderId = "GPA.pend"), "inapp")
        s.idle(200)
        s.setDelegate(); s.idle(200)
        assertEquals("the approved purchase was delivered once", 1, s.delegateLog.count { it.first == "onPurchaseCompleted" })
    }

    @Test
    fun `the control - a real Play failure with the same authored on_failure shows the banner`() {
        val s = BillingScenario(ctx, JSONObject("""{
          "product_details":{"p":{"price_micros":1000000,"currency":"USD","product_type":"inapp"}},
          "play_response_codes":["ERROR"]
        }""")).also { sc = it }
        val spy = Spy()
        tap(s, spy)

        assertEquals(1, spy.failed.size)
        assertNotNull("a real failure handed the renderer no banner", PaywallActivity.postPurchaseOverlay)
        assertEquals(authoredMessage, PaywallActivity.postPurchaseOverlay?.message)
        render()
        compose.onNodeWithText(authoredMessage, substring = true).assertExists()
    }
}
