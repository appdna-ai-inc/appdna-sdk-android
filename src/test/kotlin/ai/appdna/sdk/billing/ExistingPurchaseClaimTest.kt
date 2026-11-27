package ai.appdna.sdk.billing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * a subscription bought before the app shipped AppDNA (already acknowledged by the earlier provider, so no
 * completion precedence ever verifies it) reaches the server at LAUNCH, once per identity per session, through the
 * silent `/billing/restore` that `identify` already ran. Driven through the real [PurchaseCompletion] over the fake
 * Play client (`BillingScenario`).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExistingPurchaseClaimTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var sc: BillingScenario? = null
    private var pipe: BillingTestPipeline? = null

    @After fun tearDown() { sc?.teardown(); pipe?.close() }

    private fun scenario(json: String): BillingScenario {
        pipe = BillingTestPipeline(ctx, "existing_purchase_claim")
        return BillingScenario(ctx, JSONObject(json)).also { sc = it }
    }

    /** An acknowledged subscription the SDK never reported — what a migrated subscriber's device holds. */
    private val preExisting = """
      "owned_purchases":[{"product_id":"monthly","token":"tok_old","order_id":"GPA.old","acknowledged":true,"product_type":"subs","purchase_state":"PURCHASED"}],
      "restore_reply":[{"token":"tok_old","product_id":"monthly","product_type":"subs","expires_at":"2099-01-01T00:00:00Z","is_trial":false,"consume":false}]"""

    @Test fun `launch claims a pre-existing subscription once, a foreground does not repeat it`() {
        val s = scenario("{$preExisting}")
        s.drive { s.mgr.reconcileSubscriptionState() }          // launch ON_START
        assertEquals(listOf(listOf("tok_old")), s.restoreCalls)
        assertEquals(listOf("monthly"), s.entitlementIds())
        s.drive { s.mgr.reconcileSubscriptionState() }          // foreground ON_START, same identity
        assertEquals("rate-limited to once per identity per session", 1, s.restoreCalls.size)
        assertEquals("no /verify: the claim is the silent restore", emptyList<String>(), s.verifyCalls)
    }

    @Test fun `identify of a new user claims for that user, and the next ON_START of the same user does not`() {
        // user_a is the device's first identifier, so the untagged pre-existing purchase is theirs (EntitlementOwnerFilter).
        val s = scenario("{$preExisting, \"first_identified_user_id\": \"user_a\"}")
        s.drive { s.mgr.reconcileSubscriptionState() }
        s.currentUser = "user_a"
        s.drive { s.mgr.refreshEntitlementCache() }             // identify(user_a)
        assertEquals(listOf(listOf("tok_old"), listOf("tok_old")), s.restoreCalls)
        s.drive { s.mgr.reconcileSubscriptionState() }
        assertEquals("the same user is not claimed again at the next ON_START", 2, s.restoreCalls.size)
        assertEquals(setOf("", "user_a"), s.mgr.completion.claimGate.claimed())
    }

    @Test fun `a launch whose restore fails gives the identity back, and the next ON_START claims`() {
        val s = scenario("{$preExisting, \"restore_status\": 503}")
        s.drive { s.mgr.reconcileSubscriptionState() }
        assertEquals(1, s.restoreCalls.size)
        assertTrue("the failed pass is not counted", s.mgr.completion.claimGate.claimed().isEmpty())
        s.drive { s.mgr.reconcileSubscriptionState() }
        assertEquals("retried at the next ON_START", 2, s.restoreCalls.size)
    }
}
