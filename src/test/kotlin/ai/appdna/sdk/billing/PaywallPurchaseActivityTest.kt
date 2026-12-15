package ai.appdna.sdk.billing

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.onboarding.OnboardingPaywallBridge
import ai.appdna.sdk.paywalls.AppDNAPaywallDelegate
import ai.appdna.sdk.paywalls.PaywallActivity
import ai.appdna.sdk.paywalls.PaywallContext
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * A PAYWALL PURCHASE STARTS FROM THE PAYWALL'S OWN ACTIVITY (#3431).
 *
 * The docs promise the purchase controller is called "with the paywall's Activity". It was called with the Activity
 * that PRESENTED the paywall, which sits underneath the PaywallActivity. A provider that attaches its UI to the Activity
 * it is given — RevenueCat's Test Store purchase dialog — drew it under the paywall, so the CTA stayed on
 * "Processing..." (walked on an emulator with RevenueCat 9.29.1 and the release-2 SDK). Play's own flow is a
 * separate activity and still came to the front, so the SDK's own billing never showed it.
 *
 * Each test presents through the REAL [PaywallManager], builds the REAL [PaywallActivity] from the intent it launched,
 * taps the real CTA, and reads the Activity the purchase reached: the host controller's (RevenueCat), the same
 * through an onboarding flow's paywall (its offer), and Play's `launchBillingFlow` (the SDK's own billing).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class PaywallPurchaseActivityTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var scenario: BillingScenario? = null

    private fun idle(times: Int = 20) = repeat(times) { shadowOf(Looper.getMainLooper()).idle() }

    @After
    fun tearDown() {
        AppDNA.billing.setPurchaseController(null)
        AppDNA.installEventTrackerForTest(null)
        scenario?.teardown()
        PaywallActivity.clearActiveLaunches()
    }

    private val paywall = mapOf(
        "id" to "pw_activity",
        "name" to "Activity",
        "layout" to mapOf(
            "type" to "stack",
            "sections" to listOf(
                mapOf(
                    "id" to "sec_plans",
                    "type" to "plans",
                    "config" to mapOf(
                        "plan_display_style" to "vertical_stack",
                        "plans" to listOf(
                            mapOf("id" to "plan_monthly", "product_id" to "premium_monthly", "label" to "Monthly", "price_display" to "$4.99", "is_default" to true),
                        ),
                    ),
                ),
            ),
        ),
        "cta" to mapOf("text" to "Buy now"),
    )

    /** Records the Activity each purchase reached, and hangs no purchase. */
    private class RecordingController : AppDNAPurchaseController {
        val activities = mutableListOf<Activity>()
        override suspend fun purchase(activity: Activity, productId: String, context: AppDNAPurchaseContext): AppDNAPurchaseOutcome {
            activities += activity
            return AppDNAPurchaseOutcome.Cancelled
        }
        override suspend fun restorePurchases(): AppDNARestoreOutcome = AppDNARestoreOutcome.Restored(emptyList())
    }

    /** Present through the real manager from [host], build the launched PaywallActivity, tap the CTA. */
    private fun presentAndTap(host: Activity, listener: AppDNAPaywallDelegate?): Activity {
        val rcm = RemoteConfigManager(firestorePath = null, storage = LocalStorage(ctx), configTTL = 3600L)
            .also { it.loadBundledConfig(mapOf("paywalls" to mapOf("pw_activity" to paywall))) }
        val tracker = ai.appdna.sdk.events.EventTracker(ai.appdna.sdk.IdentityManager(LocalStorage(ctx)), "1.0", "sandbox")
        AppDNA.installEventTrackerForTest(tracker)
        val pm = PaywallManager(rcm, tracker)
        pm.present(host, "pw_activity", PaywallContext(placement = "test"), listener)
        idle()
        val intent: Intent = generateSequence { shadowOf(host).nextStartedActivity }
            .firstOrNull { it.component?.className == PaywallActivity::class.java.name }
            ?: error("present() launched no PaywallActivity")
        val paywallActivity = Robolectric.buildActivity(PaywallActivity::class.java, intent).setup().get()
        idle()
        compose.onNodeWithText("Buy now").performClick()
        idle(40)
        return paywallActivity
    }

    @Test
    fun `a purchase controller is called with the paywall's own Activity`() {
        scenario = BillingScenario(ctx, JSONObject(), ownsTransactions = false)
        val controller = RecordingController()
        AppDNA.billing.setPurchaseController(controller)
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()

        val paywallActivity = presentAndTap(host, listener = null)

        val reached = controller.activities.singleOrNull()
        assertNotNull("the CTA tap never reached the purchase controller", reached)
        assertNotSame("the controller got the PRESENTING Activity, which sits under the paywall", host, reached)
        assertSame("the controller must get the paywall's own Activity", paywallActivity, reached)
    }

    @Test
    fun `an onboarding paywall's offer reaches the controller with the paywall's own Activity`() {
        scenario = BillingScenario(ctx, JSONObject(), ownsTransactions = false)
        val controller = RecordingController()
        AppDNA.billing.setPurchaseController(controller)
        // Stands in for OnboardingActivity: the flow presents its paywall from itself, with its bridge as listener.
        val onboardingHost = Robolectric.buildActivity(Activity::class.java).setup().get()
        val bridge = OnboardingPaywallBridge(onPurchased = {}, onFailed = {}, onDismissedWithoutPurchase = {}, onBack = {})

        val paywallActivity = presentAndTap(onboardingHost, listener = bridge)

        val reached = controller.activities.singleOrNull()
        assertNotNull("the offer tap never reached the purchase controller", reached)
        assertNotSame("the controller got the onboarding Activity under the paywall", onboardingHost, reached)
        assertSame(paywallActivity, reached)
    }

    @Test
    fun `AppDNA's own Play billing starts its flow from the paywall's Activity`() {
        val s = BillingScenario(
            ctx,
            JSONObject().put("product_details", JSONObject().put("premium_monthly", JSONObject().put("product_type", "inapp").put("price_micros", 4_990_000L).put("currency", "USD"))),
            ownsTransactions = true,
        ).also { scenario = it }
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()

        val paywallActivity = presentAndTap(host, listener = null)

        val flowFrom = s.fake.lastFlowActivity
        assertNotNull("the paywall tap never started Play's billing flow", flowFrom)
        assertSame("Play's flow must start from the foreground paywall", paywallActivity, flowFrom)
    }
}
