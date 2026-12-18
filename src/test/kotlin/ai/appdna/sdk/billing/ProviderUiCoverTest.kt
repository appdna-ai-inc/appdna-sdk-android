package ai.appdna.sdk.billing

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.paywalls.PaywallActivity
import ai.appdna.sdk.paywalls.PaywallContext
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Looper
import android.view.WindowManager
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/**
 * PROVIDER UI DRAWN ON THE HOST'S ACTIVITY IS VISIBLE DURING A PAYWALL PURCHASE.
 *
 * A cross-platform host's purchase controller (React Native, Flutter) cannot pass the paywall's Activity to its
 * provider plugin: react-native-purchases / purchases_flutter take no Activity and use their framework's own, which
 * sits UNDER the translucent PaywallActivity. RevenueCat's Test Store dialog was drawn there, hidden, and the CTA stayed
 * on "Processing..." until a Back closed the paywall.
 *
 * Each test presents through the REAL [PaywallManager] from a host Activity (paused, as when it starts the paywall),
 * builds the REAL [PaywallActivity], taps the real CTA, and reads the windows WHILE the controller's purchase is open:
 * the paywall must be invisible and pass touches through, and a cover showing the paywall's picture must be on the HOST
 * (so a dialog the provider adds to the host afterwards stacks above it). When the purchase ends, everything is back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ProviderUiCoverTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private var scenario: BillingScenario? = null
    private val realCapture = ProviderUiCover.capture

    private fun idle(times: Int = 20) = repeat(times) { shadowOf(Looper.getMainLooper()).idle() }
    private fun idleFor(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Before
    fun setUp() {
        // The emulator-free stand-in for PixelCopy: a picture of the paywall.
        ProviderUiCover.capture = { _, done -> done(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)) }
        ProviderUiCover.install(ctx as Application)
    }

    @After
    fun tearDown() {
        ProviderUiCover.capture = realCapture
        AppDNA.billing.setPurchaseController(null)
        AppDNA.installEventTrackerForTest(null)
        scenario?.teardown()
        PaywallActivity.clearActiveLaunches()
    }

    private val paywall = mapOf(
        "id" to "pw_cover",
        "name" to "Cover",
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

    /** What the windows looked like while the purchase was open. */
    private data class Seen(val contentVisibility: Int, val windowAlpha: Float, val paywallNotTouchable: Boolean, val cover: Dialog?, val paywallA11y: Int)

    /** Holds the purchase open until the test releases it, and records the windows at that moment. */
    private class HoldingController : AppDNAPurchaseController {
        var seen: Seen? = null
        val release = CompletableDeferred<AppDNAPurchaseOutcome>()
        override suspend fun purchase(activity: Activity, productId: String, context: AppDNAPurchaseContext): AppDNAPurchaseOutcome {
            val attrs = activity.window.attributes
            seen = Seen(
                contentVisibility = activity.window.decorView.findViewById<android.view.View>(android.R.id.content).visibility,
                windowAlpha = attrs.alpha,
                paywallNotTouchable = attrs.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0,
                cover = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing },
                paywallA11y = activity.window.decorView.importantForAccessibility,
            )
            return release.await()
        }
        override suspend fun restorePurchases(): AppDNARestoreOutcome = AppDNARestoreOutcome.Restored(emptyList())
    }

    private var paywallController: org.robolectric.android.controller.ActivityController<PaywallActivity>? = null

    private var launched: Intent? = null

    private fun presentAndTap(host: Activity): PaywallActivity {
        val rcm = RemoteConfigManager(firestorePath = null, storage = LocalStorage(ctx), configTTL = 3600L)
            .also { it.loadBundledConfig(mapOf("paywalls" to mapOf("pw_cover" to paywall))) }
        val tracker = ai.appdna.sdk.events.EventTracker(ai.appdna.sdk.IdentityManager(LocalStorage(ctx)), "1.0", "sandbox")
        AppDNA.installEventTrackerForTest(tracker)
        val pm = PaywallManager(rcm, tracker)
        pm.present(host, "pw_cover", PaywallContext(placement = "test"), null)
        idle()
        val intent: Intent = generateSequence { shadowOf(host).nextStartedActivity }
            .firstOrNull { it.component?.className == PaywallActivity::class.java.name }
            ?: error("present() launched no PaywallActivity")
        launched = intent
        val built = Robolectric.buildActivity(PaywallActivity::class.java, intent).setup()
        paywallController = built
        val paywallActivity = built.get()
        idle()
        compose.onNodeWithText("Buy now").performClick()
        idle(20)
        idleFor(400)
        idle(20)
        return paywallActivity
    }

    @Test
    fun `while a controller purchase is open the paywall steps aside over a cover on the host`() {
        scenario = BillingScenario(ctx, JSONObject(), ownsTransactions = false)
        val controller = HoldingController()
        AppDNA.billing.setPurchaseController(controller)
        // The host starts the paywall and is paused under it, as on a device.
        val host = Robolectric.buildActivity(Activity::class.java).setup().pause().get()

        val paywallActivity = presentAndTap(host)

        assertEquals(
            "a paywall presented from an Activity must open in that Activity's task: in a task of its own, Android keeps " +
                "touches from reaching the provider's dialog on the host (a host Activity with its own taskAffinity, Flutter's template)",
            0, launched!!.flags and Intent.FLAG_ACTIVITY_NEW_TASK,
        )
        val seen = controller.seen
        assertNotNull("the CTA tap never reached the purchase controller", seen)
        assertEquals("the paywall stayed drawn over the host's provider UI", android.view.View.INVISIBLE, seen!!.contentVisibility)
        assertEquals("the WINDOW must stay at full alpha: at 0 it cannot hold key focus (ANR on the next key)", 1f, seen.windowAlpha)
        assertTrue("the hidden paywall must pass touches to the provider's dialog", seen.paywallNotTouchable)
        assertEquals("TalkBack must not read the invisible paywall", android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, seen.paywallA11y)
        assertNotNull("no cover: the host would flash through while the paywall steps aside", seen.cover)
        assertSame("the cover must be a window of the HOST, so the provider's later dialog stacks above it", host, seen.cover!!.ownerActivity)

        controller.release.complete(AppDNAPurchaseOutcome.Cancelled)
        idle(20)
        idleFor(400)
        idle(20)

        val attrs = paywallActivity.window.attributes
        assertEquals("the paywall must be visible again once the purchase ends", android.view.View.VISIBLE,
            paywallActivity.window.decorView.findViewById<android.view.View>(android.R.id.content).visibility)
        assertFalse("the paywall must take touches again", attrs.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE != 0)
        assertFalse("the cover must be gone once the purchase ends", seen.cover.isShowing)
        assertTrue("the paywall must be read out again", paywallActivity.window.decorView.importantForAccessibility != android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
    }

    @Test
    fun `a paywall closed mid-purchase takes its cover with it`() {
        scenario = BillingScenario(ctx, JSONObject(), ownsTransactions = false)
        val controller = HoldingController()
        AppDNA.billing.setPurchaseController(controller)
        val host = Robolectric.buildActivity(Activity::class.java).setup().pause().get()

        val paywallActivity = presentAndTap(host)
        val cover = controller.seen?.cover
        assertNotNull(cover)

        // Back on the (invisible, still focused) paywall closes it, as before.
        @Suppress("DEPRECATION")
        paywallActivity.onBackPressed()
        // finish() -> the lifecycle a device runs (Robolectric does not run it on its own).
        paywallController!!.pause().stop().destroy()
        idle(20)
        assertFalse("a closed paywall left its picture on the host", cover!!.isShowing)

        controller.release.complete(AppDNAPurchaseOutcome.Cancelled)
        idle(20)
    }

    @Test
    fun `a purchase from the host's own Activity is not covered`() {
        scenario = BillingScenario(ctx, JSONObject(), ownsTransactions = false)
        val controller = HoldingController()
        AppDNA.billing.setPurchaseController(controller)
        val host = Robolectric.buildActivity(Activity::class.java).setup().get()
        val before = ShadowDialog.getLatestDialog()

        val mgr = AppDNA.billing.manager ?: error("no billing manager")
        @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
        val job = GlobalScope.launch(Dispatchers.Main) {
            mgr.purchaseThroughController(controller, host, "premium_monthly")
        }
        idle(20)

        assertNotNull("the direct purchase never reached the controller", controller.seen)
        assertEquals(android.view.View.VISIBLE, controller.seen!!.contentVisibility)
        assertFalse(controller.seen!!.paywallNotTouchable)
        assertSame("a direct purchase must not put a cover on the host", before, ShadowDialog.getLatestDialog())
        controller.release.complete(AppDNAPurchaseOutcome.Cancelled)
        idle(20)
        assertTrue(job.isCompleted)
    }
}
