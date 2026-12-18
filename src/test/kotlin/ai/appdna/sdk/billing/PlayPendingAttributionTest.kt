package ai.appdna.sdk.billing

import ai.appdna.sdk.AppDNA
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
import com.android.billingclient.api.BillingClient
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
 * #3455 — Google Play left a paywall purchase PENDING (a slow payment method) and approved it minutes later.
 *
 * Before: the approval arrived through the purchases-updated listener with no `purchase()` caller live and the
 * paywall scope already cleared, so `purchase_completed` and the `/billing/verify` body carried `paywall_id: ""`
 * and no experiment — 3 of 3 real slow-card purchases on the Play emulator. Now the PENDING update keeps the
 * paywall, experiment and content stamp by purchase token (as #3435 does for a pending verify), and the
 * completion reports them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlayPendingAttributionTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var sc: BillingScenario? = null
    private lateinit var pipe: BillingTestPipeline

    @After fun tearDown() {
        sc?.teardown(); pipe.close(); AppDNA.paywall.setDelegate(null)
    }

    private val ok = """{"status":200,"consume":false,"is_trial":false}"""

    /** A one-time product whose purchase Play answers PENDING ("tok_p"). */
    private fun scenario(): BillingScenario {
        pipe = BillingTestPipeline(ctx, "play_pending_attr")
        return BillingScenario(ctx, JSONObject("""{
          "product_details":{"slow_1":{"price_micros":990000,"currency":"USD","product_type":"inapp"}},
          "owned_purchases":[{"product_id":"slow_1","token":"tok_p","order_id":"GPA.p","acknowledged":false,"product_type":"inapp","purchase_state":"PENDING"}],
          "listener_purchase_token":"tok_p",
          "verify_replies":{"tok_p":$ok}
        }""")).also { sc = it }
    }

    private fun activity(): Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private fun advance(seconds: Long, s: BillingScenario) {
        shadowOf(Looper.getMainLooper()).idleFor(seconds, TimeUnit.SECONDS)
        s.idle(200)
    }

    /** Play approves the pending purchase: the same token, now PURCHASED, through the listener. */
    private fun approve(s: BillingScenario) {
        s.fake.deliver(FakeBillingClient.purchase(productId = "slow_1", token = "tok_p", orderId = "GPA.p"), BillingClient.ProductType.INAPP)
        s.idle(200)
    }

    private fun buyPending(s: BillingScenario, paywallId: String?, experimentId: String?): PurchaseResult? {
        s.mgr.currentPaywallId = paywallId
        s.mgr.currentExperimentId = experimentId
        var result: PurchaseResult? = null
        s.mgr.scope.launch { result = s.mgr.purchase(activity(), "slow_1") }
        s.idle(200)
        return result
    }

    @Test fun `the approval of a PENDING purchase completes with the paywall and experiment it was bought from`() {
        val s = scenario()
        s.setDelegate()
        assertEquals(PurchaseResult.Pending, buyPending(s, "pw_p", "exp_p"))
        assertEquals("pw_p", pipe.props("purchase_pending").getString("paywall_id"))
        val kept = s.ledger.attributions()["tok_p"]!!
        assertEquals("pw_p", kept.paywallId)
        assertEquals("exp_p", kept.experimentId)
        assertEquals(PurchaseAttribution.KIND_PLAY_PENDING, kept.kind)
        assertNull("the purchase scope was cleared when the caller resolved", s.mgr.currentPaywallId)

        // The user moved on: a different paywall is now in flight. It must not lend its attribution.
        s.mgr.currentPaywallId = "pw_other"
        s.mgr.currentExperimentId = "exp_other"
        approve(s)

        assertEquals(1, pipe.count("purchase_completed"))
        val done = pipe.props("purchase_completed")
        assertEquals("pw_p", done.getString("paywall_id"))
        assertEquals("exp_p", done.optString("experiment_id"))
        val body = s.verifyBodies.last()
        assertEquals("pw_p", body.getString("paywall_id"))
        assertEquals("exp_p", body.getString("experiment_id"))
        assertTrue("the attribution is spent", s.ledger.attributions().isEmpty())
        assertEquals(1, s.deliveredTransactions.size)
        assertEquals(0, pipe.count("purchase_failed"))
    }

    @Test fun `a Play-pending attribution does not keep the verify retry loop alive`() {
        val s = scenario()
        buyPending(s, "pw_p", null)
        assertEquals(1, s.ledger.attributions().size)
        assertEquals("only our own pending verifies count", 0, s.mgr.completion.pendingAttributionCount())
    }

    @Test fun `the attribution survives a slow verify after Play approves - completion still carries the paywall`() {
        val s = scenario()
        buyPending(s, "pw_p", "exp_p")
        s.mgr.currentPaywallId = null
        s.mgr.currentExperimentId = null
        s.verifyGate = { awaitCancellation() } // our verify does not answer when Play approves
        approve(s)
        advance(31, s)
        assertEquals(0, pipe.count("purchase_completed"))
        val held = s.ledger.attributions()["tok_p"]!!
        assertEquals("pw_p", held.paywallId)
        assertEquals("exp_p", held.experimentId)
        assertEquals(PurchaseAttribution.KIND_VERIFY_PENDING, held.kind)

        s.verifyGate = null
        advance(6, s) // the first background retry verifies it
        assertEquals(1, pipe.count("purchase_completed"))
        assertEquals("pw_p", pipe.props("purchase_completed").getString("paywall_id"))
        assertEquals("exp_p", pipe.props("purchase_completed").optString("experiment_id"))
    }

    @Test fun `control - a PENDING update with no live purchase keeps nothing and completes unattributed`() {
        val s = scenario()
        // No purchase() call: Play reports a pending purchase it holds from elsewhere (another device, a past session).
        s.fake.deliver(FakeBillingClient.purchase(productId = "slow_1", token = "tok_p", orderId = "GPA.p", pending = true), BillingClient.ProductType.INAPP)
        s.idle(200)
        assertTrue(s.ledger.attributions().isEmpty())
        approve(s)
        assertEquals(1, pipe.count("purchase_completed"))
        assertEquals("", pipe.props("purchase_completed").getString("paywall_id"))
    }

    @Test fun `the Play-pending attribution persists across a restart (ledger round trip)`() {
        val s = scenario()
        buyPending(s, "pw_p", "exp_p")
        val reread = PurchaseLedger(LocalStorage(ctx)).attributions()["tok_p"]!!
        assertEquals(PurchaseAttribution.KIND_PLAY_PENDING, reread.kind)
        assertEquals("pw_p", reread.paywallId)
    }

    // -- the paywall --------------------------------------------------------------------------------

    @Test fun `paywall - a purchase Play leaves pending completes later with the paywall's id`() {
        val s = scenario()
        val calls = mutableListOf<String>()
        val paywall = PaywallConfigParser.parsePaywalls(mapOf("pw_d" to mapOf(
            "id" to "pw_d", "name" to "d", "layout" to mapOf("type" to "stack"), "sections" to emptyList<Any>(),
        )))["pw_d"]!!
        val delegate = object : AppDNAPaywallDelegate {
            override fun onPaywallPurchaseCompleted(paywallId: String, productId: String, transaction: TransactionInfo) { calls += "completed:$paywallId" }
            override fun onPaywallPurchaseFailed(paywallId: String, error: Throwable, errorType: String, productId: String?) { calls += "failed:$errorType" }
        }
        val pm = PaywallManager(RemoteConfigManager(null, LocalStorage(ctx), 3600L), pipe.tracker)
        PaywallActivity.postPurchaseOverlay = null
        try {
            pm.handlePurchase(activity(), "pw_d", PaywallPlan(id = "m", product_id = "slow_1", name = "Slow", price = ""), paywall, emptyMap(), delegate)
            s.idle(200)
            assertEquals(listOf("failed:pending"), calls)
            assertEquals("pw_d", pipe.props("purchase_pending").getString("paywall_id"))
            approve(s)
            assertEquals(1, pipe.count("purchase_completed"))
            assertEquals("pw_d", pipe.props("purchase_completed").getString("paywall_id"))
            assertEquals("pw_d", s.verifyBodies.last().getString("paywall_id"))
        } finally {
            pm.shutdown()
        }
    }
}
