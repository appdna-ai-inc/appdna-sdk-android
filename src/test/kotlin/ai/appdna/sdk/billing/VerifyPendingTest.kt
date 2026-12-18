package ai.appdna.sdk.billing

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.PurchasePendingException
import ai.appdna.sdk.TransactionInfo
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.paywalls.AppDNAPaywallDelegate
import ai.appdna.sdk.paywalls.PaywallActivity
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.paywalls.PaywallPlan
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * Google Play approved the purchase and only AppDNA's own `/billing/verify` did not answer (a timeout).
 *
 * Before: the caller resolved `Failed(networkError)`, ONE `purchase_failed` went out, the paywall showed the
 * failure and dropped back to its CTA, and the purchase completed only at the next app start, with an empty
 * `paywall_id`. Now: `Pending` (`purchase_pending` with `reason: "verification_pending"`, no `purchase_failed`),
 * the verify retries in the background, and the purchase completes with the paywall and experiment it was
 * bought from. A server REFUSAL (a terminal 4xx) is still a failure.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VerifyPendingTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var sc: BillingScenario? = null
    private lateinit var pipe: BillingTestPipeline

    @After fun tearDown() {
        sc?.teardown(); pipe.close(); AppDNA.paywall.setDelegate(null)
    }

    private fun scenario(verifyReply: String): BillingScenario {
        pipe = BillingTestPipeline(ctx, "verify_pending")
        return BillingScenario(ctx, JSONObject("""{
          "product_details":{"pro_monthly":{"price_micros":4990000,"currency":"USD","product_type":"subs"}},
          "owned_purchases":[{"product_id":"pro_monthly","token":"tok_v","order_id":"GPA.v","acknowledged":false,"product_type":"subs","purchase_state":"PURCHASED"}],
          "listener_purchase_token":"tok_v",
          "verify_replies":{"tok_v":$verifyReply}
        }""")).also { sc = it }
    }

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun advance(seconds: Long, s: BillingScenario) {
        shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)
        s.idle(200)
    }

    private val ok = """{"status":200,"consume":false,"expires_at":"2099-01-01T00:00:00Z","is_trial":false}"""

    @Test fun `a verify timeout on the purchase path resolves Pending, never Failed, and keeps the paywall`() {
        val s = scenario(ok)
        s.verifyGate = { awaitCancellation() } // the verify never answers
        s.mgr.currentPaywallId = "pw_t"
        s.mgr.currentExperimentId = "exp_t"
        var result: PurchaseResult? = null
        s.mgr.scope.launch { result = s.mgr.purchase(activity(), "pro_monthly") }
        s.idle()
        advance(31, s) // the 30 s bound fires

        assertEquals(PurchaseResult.Pending, result)
        assertEquals(0, pipe.count("purchase_failed"))
        assertEquals(1, pipe.count("purchase_pending"))
        val pending = pipe.props("purchase_pending")
        assertEquals("verification_pending", pending.getString("reason"))
        assertEquals("pw_t", pending.getString("paywall_id"))
        assertEquals(emptyList<String>(), s.fake.acknowledgeCalls) // not acknowledged until verified
        val a = s.ledger.attributions()["tok_v"]!!
        assertEquals("pw_t", a.paywallId)
        assertEquals("exp_t", a.experimentId)
        assertTrue(s.mgr.verificationPendingProducts.contains("pro_monthly"))
    }

    @Test fun `the background retry completes it with the paywall and experiment, acknowledges, and delivers once`() {
        val s = scenario(ok)
        s.setDelegate()
        s.verifyGate = { awaitCancellation() }
        s.mgr.currentPaywallId = "pw_t"
        s.mgr.currentExperimentId = "exp_t"
        var result: PurchaseResult? = null
        s.mgr.scope.launch { result = s.mgr.purchase(activity(), "pro_monthly") }
        s.idle()
        advance(31, s)
        assertEquals(PurchaseResult.Pending, result)
        // A NEW purchase on another paywall must not lend its attribution to the old one.
        s.mgr.currentPaywallId = "pw_other"
        s.mgr.currentExperimentId = null

        // The network is back; the first background retry (5 s) verifies it — no relaunch.
        s.verifyGate = null
        var waited: TransactionInfo? = null
        s.mgr.scope.launch { waited = s.mgr.awaitVerificationPending("pro_monthly", 60_000) }
        s.idle()
        advance(6, s)

        assertEquals(1, pipe.count("purchase_completed"))
        val done = pipe.props("purchase_completed")
        assertEquals("pw_t", done.getString("paywall_id"))
        assertEquals("exp_t", done.optString("experiment_id"))
        assertEquals(0, pipe.count("purchase_failed"))
        val retryBody = s.verifyBodies.last()
        assertEquals("pw_t", retryBody.getString("paywall_id"))
        assertEquals("exp_t", retryBody.getString("experiment_id"))
        assertEquals(listOf("tok_v"), s.fake.acknowledgeCalls)
        assertEquals(1, s.deliveredTransactions.size)
        assertEquals("GPA.v", s.deliveredTransactions.single().transactionId)
        assertEquals("a paywall waiting on it is released with the transaction", "GPA.v", waited?.transactionId)
        assertTrue(s.ledger.attributions().isEmpty())
        assertTrue(s.mgr.verificationPendingProducts.isEmpty())

        // Nothing is left to retry: later backoff steps send no further verify.
        val calls = s.verifyCalls.size
        advance(300, s)
        assertEquals(calls, s.verifyCalls.size)
        assertEquals(1, pipe.count("purchase_completed"))
    }

    @Test fun `a 5xx is retryable too - Pending, no purchase_failed`() {
        val s = scenario("""{"status":503,"error_code":"store_unavailable"}""")
        var result: PurchaseResult? = null
        s.mgr.scope.launch { result = s.mgr.purchase(activity(), "pro_monthly") }
        s.idle(200)
        assertEquals(PurchaseResult.Pending, result)
        assertEquals(0, pipe.count("purchase_failed"))
        assertEquals("verification_pending", pipe.props("purchase_pending").getString("reason"))
    }

    @Test fun `a server refusal (terminal 4xx) is still Failed with one purchase_failed and nothing pending`() {
        val s = scenario("""{"status":422,"error_code":"store_credentials_missing"}""")
        var result: PurchaseResult? = null
        s.mgr.scope.launch { result = s.mgr.purchase(activity(), "pro_monthly") }
        s.idle(200)
        val failed = result as PurchaseResult.Failed
        assertEquals("verificationFailed", failed.errorType)
        assertEquals(1, pipe.count("purchase_failed"))
        assertEquals("store_credentials_missing", pipe.props("purchase_failed").getString("reason"))
        assertEquals(0, pipe.count("purchase_pending"))
        assertTrue(s.ledger.attributions().isEmpty())
    }

    @Test fun `the public purchase API throws PurchasePendingException with reason verification_pending`() {
        val s = scenario(ok)
        s.verifyGate = { awaitCancellation() }
        var thrown: Throwable? = null
        s.mgr.scope.launch { thrown = runCatching { AppDNA.billing.purchase(activity(), "pro_monthly") }.exceptionOrNull() }
        s.idle()
        advance(31, s)
        val e = thrown as PurchasePendingException
        assertEquals("verification_pending", e.reason)
        assertEquals("pending", billingErrorType(e))
        assertEquals(0, pipe.count("purchase_failed"))
    }

    // -- the paywall --------------------------------------------------------------------------------

    private val paywallCalls = mutableListOf<String>()

    private fun paywallTap(s: BillingScenario, waitMs: Long): PaywallManager {
        val paywall = PaywallConfigParser.parsePaywalls(mapOf("pw_t" to mapOf(
            "id" to "pw_t", "name" to "t", "layout" to mapOf("type" to "stack"), "sections" to emptyList<Any>(),
            // An authored failure banner: a pending verify must never show it.
            "post_purchase" to mapOf("on_failure" to mapOf("action" to "show_error", "message" to "Payment failed")),
        )))["pw_t"]!!
        val delegate = object : AppDNAPaywallDelegate {
            override fun onPaywallPurchaseCompleted(paywallId: String, productId: String, transaction: TransactionInfo) {
                paywallCalls += "completed:$paywallId:${transaction.transactionId}"
            }
            override fun onPaywallPurchaseFailed(paywallId: String, error: Throwable, errorType: String, productId: String?) {
                paywallCalls += "failed:$errorType:${(error as? PurchasePendingException)?.reason}"
            }
        }
        val pm = PaywallManager(RemoteConfigManager(null, LocalStorage(ctx), 3600L), pipe.tracker)
        pm.verificationPendingWaitMs = waitMs
        PaywallActivity.postPurchaseOverlay = null
        pm.handlePurchase(activity(), "pw_t", PaywallPlan(id = "m", product_id = "pro_monthly", name = "M", price = ""), paywall, emptyMap(), delegate)
        s.idle()
        return pm
    }

    @Test fun `paywall - the CTA keeps confirming and the purchase finishes as a success when the retry answers`() {
        val s = scenario(ok)
        s.verifyGate = { awaitCancellation() }
        val ended = PaywallActivity.purchaseEndedSignal.get()
        val pm = paywallTap(s, waitMs = 90_000)
        try {
            advance(31, s) // verify times out -> Pending
            assertEquals("no failure reaches the paywall delegate", emptyList<String>(), paywallCalls)
            assertNull("no failure banner", PaywallActivity.postPurchaseOverlay)
            assertEquals(0, pipe.count("purchase_failed"))
            s.verifyGate = null
            advance(6, s) // the first background retry verifies it
            assertEquals(listOf("completed:pw_t:GPA.v"), paywallCalls)
            assertEquals("pw_t", pipe.props("purchase_completed").getString("paywall_id"))
            assertEquals(0, pipe.count("purchase_failed"))
            assertTrue("the success path ended the in-progress state", PaywallActivity.purchaseEndedSignal.get() > ended)
        } finally {
            pm.shutdown()
        }
    }

    @Test fun `paywall - still unconfirmed after the wait - CTA back, delegate told pending, no failure banner`() {
        val s = scenario(ok)
        s.verifyGate = { awaitCancellation() }
        s.mgr.verifyRetryDelaysMs = listOf(600_000L) // no retry inside the wait
        val ended = PaywallActivity.purchaseEndedSignal.get()
        val pm = paywallTap(s, waitMs = 10_000)
        try {
            advance(31, s)
            advance(11, s)
            assertEquals(listOf("failed:pending:verification_pending"), paywallCalls)
            assertNull("no failure banner", PaywallActivity.postPurchaseOverlay)
            assertTrue("the CTA is re-enabled", PaywallActivity.purchaseEndedSignal.get() > ended)
            assertEquals(0, pipe.count("purchase_failed"))
        } finally {
            pm.shutdown()
        }
    }
}
