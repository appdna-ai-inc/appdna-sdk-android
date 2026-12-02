package ai.appdna.sdk

import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.onboarding.OnboardingAdvance
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.OnboardingPaywallBack
import ai.appdna.sdk.onboarding.OnboardingPaywallBridge
import ai.appdna.sdk.paywalls.AppDNAPaywallDelegate
import ai.appdna.sdk.paywalls.DismissReason
import ai.appdna.sdk.paywalls.PaywallActivity
import ai.appdna.sdk.paywalls.PaywallContext
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.content.Context
import android.os.Looper
import org.json.JSONObject
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * Drives `tap_paywall_back` (`delegate_contracts/*paywall_back*`): the paywall's separate Back button.
 *
 *  - `presented_by: host` — `setup.config.paywall` parsed by the platform's own config parser, presented by the
 *    REAL [PaywallManager.present] with a recording host listener, and Back tapped through the launched
 *    activity's own dismiss slot with [DismissReason.BACK]: the reason the Back control's onClick passes
 *    (the control itself, its reason and its TalkBack label, is `PaywallBackControlTest`).
 *  - `presented_by: onboarding` — `setup.config.flow` parsed by the REAL flow parser and advanced from
 *    `action.from_step_id` by the REAL [OnboardingAdvance.advance], which must hand back the paywall_trigger node
 *    and pushes the step it leaves onto the history, as the activity applies it. The paywall is presented with the
 *    SDK's own [OnboardingPaywallBridge] as its listener; its routing closures record the outcome it chose, and
 *    its Back closure is the activity's: [OnboardingPaywallBack.restoreHistory].
 *
 * Returns the paywall_* events the SDK emitted and the state the fixture reads; delegate calls go to [record].
 */
internal class PaywallBackFixtureDriver(
    private val ctx: Context,
    private val tracker: EventTracker,
    private val unsupported: (String) -> Nothing,
) {
    private val host: Activity by lazy { Robolectric.buildActivity(Activity::class.java).setup().get() }

    private fun idle(times: Int = 20) = repeat(times) { shadowOf(Looper.getMainLooper()).idle() }

    private class Recorder(private val record: (String, Map<String, Any?>) -> Unit) : AppDNAPaywallDelegate {
        override fun onPaywallBack(paywallId: String) = record("onPaywallBack", mapOf("paywallId" to paywallId))
        override fun onPaywallDismissed(paywallId: String) = record("onPaywallDismissed", mapOf("paywallId" to paywallId))
    }

    fun drive(
        action: JSONObject,
        config: Map<String, Any>,
        record: (String, Map<String, Any?>) -> Unit,
    ): Map<String, Any?> {
        val id = action.optString("paywall_id").ifBlank { unsupported("tap_paywall_back needs action.paywall_id") }
        @Suppress("UNCHECKED_CAST")
        val paywall = config["paywall"] as? Map<String, Any> ?: unsupported("tap_paywall_back needs setup.config.paywall")
        val rcm = RemoteConfigManager(firestorePath = null, storage = LocalStorage(ctx), configTTL = 3600L)
            .also { it.loadBundledConfig(mapOf("paywalls" to mapOf(id to paywall))) }
        val pm = PaywallManager(rcm, tracker)
        val recorder = Recorder(record)
        val state = mutableMapOf<String, Any?>()
        var route: String? = null
        var history: MutableList<String>? = null

        val listener: AppDNAPaywallDelegate = when (action.optString("presented_by", "host")) {
            "onboarding" -> {
                @Suppress("UNCHECKED_CAST")
                val flowMap = config["flow"] as? Map<String, Any> ?: unsupported("onboarding: setup.config.flow")
                val flow = OnboardingConfigParser.parseFlowForTest(flowMap["id"] as? String ?: "flow", flowMap)
                val from = action.optString("from_step_id")
                val index = flow.steps.indexOfFirst { it.id == from }
                if (index < 0) unsupported("onboarding: the flow has no step $from")
                val before = action.optJSONArray("history_before")
                    ?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
                // The REAL advance, applied as the activity applies it (`navigationHistory.addAll(historyPush)`).
                val outcome = OnboardingAdvance.advance(flow, index, emptyMap(), before)
                val nav = outcome.navigation as? OnboardingAdvance.Navigation.PresentPaywallTrigger
                    ?: unsupported("onboarding: advancing $from did not present a paywall_trigger: ${outcome.navigation}")
                state["advance_presented_paywall_trigger"] = nav.nodeId
                history = (before + outcome.historyPush).toMutableList()
                @Suppress("UNCHECKED_CAST")
                val trigger = (flow.graph_nodes?.get(nav.nodeId) as? Map<String, Any?>)?.get("data") as? Map<String, Any?>
                AppDNA.paywall.setDelegate(recorder)
                state["current_step_id"] = from
                OnboardingPaywallBridge(
                    onPurchased = { route = trigger?.get("on_success_target") as? String },
                    onFailed = { route = trigger?.get("on_fail_target") as? String ?: "stay" },
                    onDismissedWithoutPurchase = { route = trigger?.get("on_dismiss_target") as? String },
                    // The activity's Back closure, verbatim in effect: restore the history, navigate nowhere.
                    onBack = {
                        OnboardingPaywallBack.restoreHistory(history!!, from)
                        route = "returned_to_step"
                    },
                )
            }
            else -> recorder
        }

        pm.present(host, id, PaywallContext(placement = "fixture"), listener)
        idle()
        val token = generateSequence { shadowOf(host).nextStartedActivity }
            .firstOrNull { it.component?.className == PaywallActivity::class.java.name }
            ?.getStringExtra("paywall_launch_token")
            ?: unsupported("tap_paywall_back: present() launched no PaywallActivity")
        val slots = PaywallActivity.slotsForToken(token) ?: unsupported("tap_paywall_back: no launch slots for $token")
        @Suppress("UNCHECKED_CAST")
        val back = (paywall["dismiss"] as? Map<String, Any?>)?.get("back") as? Map<String, Any?>
        if (back?.get("enabled") != true) unsupported("tap_paywall_back: setup.config.paywall has no enabled dismiss.back")
        slots.onDismiss!!(DismissReason.BACK)
        idle()

        if (action.optString("presented_by") == "onboarding") {
            state["onboarding_route"] = route
            state["back_arrow_target"] = history?.lastOrNull()
            AppDNA.paywall.setDelegate(null)
        }
        PaywallActivity.clearActiveLaunches()
        idle()
        return state
    }
}
