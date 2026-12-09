package ai.appdna.sdk.onboarding

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.billing.BillingTestPipeline
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * `onOnboardingCompleted` is called once the flow's screen is gone, by the REAL onboarding activity (Robolectric): the
 * last step's Continue is tapped as a finger does, the activity finishes, and the host is told only when it STOPS (the
 * screen under it showing). From the callback the host starts a screen of its own, from its own activity.
 *
 * RED before: the callback ran inside the tap, while the flow's activity was still RESUMED on top, so a host that
 * started a screen from it started it over a screen that was closing. CONTROL (same test): before the stop, nothing has
 * been called, and the activity IS finishing, so the wait is for the screen and not for something that never comes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingCompletedAfterCloseTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var events: BillingTestPipeline
    private val controllers = mutableListOf<ActivityController<*>>()

    @Before
    fun setUp() {
        events = BillingTestPipeline(ctx, "onboarding_completed_after_close")
        OnboardingSurfaceClosed.resetForTest()
        LocalStorage(ctx).setString("cache_onboarding", JSONObject(mapOf("active_flow_id" to FLOW, "flows" to mapOf(FLOW to mapOf(
            "id" to FLOW, "name" to "Completion order", "version" to 1, "settings" to mapOf("dismiss_allowed" to false),
            "steps" to listOf(mapOf("id" to "s_only", "type" to "custom", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "b_t", "type" to "text", "text" to "Last step"),
                mapOf("id" to "b_go", "type" to "button", "text" to "Finish", "action" to "next", "zone" to "bottom"),
            )))),
        )))).toString())
    }

    @After
    fun tearDown() {
        for (c in controllers.asReversed()) if (!c.get().isDestroyed) runCatching { c.pause().stop().destroy() }
        controllers.clear(); idle()
        AppDNA.installOnboardingForTest(null, ready = false)
        OnboardingActivity.clearActiveLaunches()
        OnboardingSurfaceClosed.resetForTest()
        LocalStorage(ctx).setString("cache_onboarding", "{}")
        events.close()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @Test
    fun `onOnboardingCompleted waits for the flow's activity to stop, and a host can start its own screen from it`() {
        AppDNA.installOnboardingForTest(OnboardingFlowManager(RemoteConfigManager(null, LocalStorage(ctx), 3600L), events.tracker), ready = true)
        val host = Robolectric.buildActivity(Activity::class.java).setup().also { controllers += it }.get()
        var flowState: Lifecycle.State? = null
        var calls = 0
        lateinit var flow: ActivityController<OnboardingActivity>
        val listener = object : AppDNAOnboardingDelegate {
            override fun onOnboardingCompleted(flowId: String, responses: Map<String, Any>) {
                calls += 1
                flowState = flow.get().lifecycle.currentState
                host.startActivity(Intent(host, HostScreen::class.java))
            }
        }
        assertTrue(AppDNA.presentOnboarding(host, FLOW, listener))
        flow = Robolectric.buildActivity(OnboardingActivity::class.java).setup().also { controllers += it }
        idle(); compose.waitForIdle()

        compose.onNode(hasText("Finish")).performClick()
        idle(); compose.waitForIdle()
        assertTrue("control: the flow finished", flow.get().isFinishing)
        assertEquals("not told while the flow's screen is still up", 0, calls)

        flow.pause().stop(); idle()
        assertEquals("told once the flow's activity stopped", 1, calls)
        assertTrue("the flow's activity was stopped when the host was told ($flowState)", flowState?.isAtLeast(Lifecycle.State.STARTED) == false)
        val started = shadowOf(host).nextStartedActivity
        assertEquals("the host's own screen was started from the callback", HostScreen::class.java.name, started?.component?.className)

        flow.destroy(); idle()
        assertEquals("told once, not again at destroy", 1, calls)
    }

    @Test
    fun `a flow finished in the background tells the host at destroy`() {
        var calls = 0
        OnboardingSurfaceClosed.afterClose { calls += 1 }
        OnboardingSurfaceClosed.closed(); OnboardingSurfaceClosed.closed()
        assertEquals("each waiting block runs once", 1, calls)
        assertEquals(0, OnboardingSurfaceClosed.pendingForTest())
    }

    class HostScreen : Activity()

    private companion object { const val FLOW = "flow_completed_after_close" }
}
