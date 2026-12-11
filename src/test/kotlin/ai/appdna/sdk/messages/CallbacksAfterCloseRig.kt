package ai.appdna.sdk.messages

import ai.appdna.sdk.AppDNAInAppMessageDelegate
import ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate
import ai.appdna.sdk.onboarding.OnboardingCompletion
import android.app.Activity
import android.content.Context
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/**
 * The shared fixture `delegate_contracts/host_callbacks_after_surface_closed`: `onMessageAction` and
 * `onOnboardingCompleted` reach the host only once the SDK's own screen is gone. Driven through the REAL
 * [MessageManager] (a config message parsed by the REAL [MessageConfigParser], its CTA tapped through the surface's own
 * `onCTATap`) and the REAL [OnboardingCompletion]. Only the screen's close is replaced: the rig holds it open, logs
 * when it is asked for, then lets it finish.
 */
internal object CallbacksAfterCloseRig {
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private class Recorder(val log: MutableList<String>) : AppDNAInAppMessageDelegate, AppDNAOnboardingDelegate {
        override fun onMessageAction(messageId: String, action: String, data: Map<String, Any>?) { log += "onMessageAction:$messageId:$action" }
        override fun onMessageDismissed(messageId: String) { log += "onMessageDismissed:$messageId" }
        override fun onOnboardingCompleted(flowId: String, responses: Map<String, Any>) {
            log += "onOnboardingCompleted:$flowId:${responses.keys.sorted().joinToString(",")}"
        }
    }

    fun run(context: Context, action: JSONObject): List<List<String>>? {
        val cases = action.optJSONArray("cases") ?: return null
        return (0 until cases.length()).map { i -> runCase(context, cases.getJSONObject(i).optString("name"), action) ?: return null }
    }

    private fun runCase(context: Context, name: String, action: JSONObject): List<String>? {
        val log = mutableListOf<String>()
        val rec = Recorder(log)
        when (name) {
            "message_cta" -> {
                val messages = action.optJSONObject("messages") ?: return null
                val event = action.optString("trigger_event").ifEmpty { return null }
                context.getSharedPreferences("ai.appdna.sdk.msg_freq", Context.MODE_PRIVATE).edit().clear().commit()
                val parsed = MessageConfigParser.parseMessages(toMap(messages))
                val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
                var cta: ((Activity) -> Unit)? = null
                var closed: (() -> Unit)? = null
                val manager = MessageManager(
                    context = context,
                    configProvider = { parsed },
                    surface = object : MessageSurface {
                        override fun host(): Activity = activity
                        override fun show(
                            messageId: String, activity: Activity, config: MessageConfig,
                            onCTATap: (Activity) -> Unit, onDismiss: () -> Unit, onClosed: () -> Unit,
                        ) { cta = onCTATap; closed = onClosed }
                        override fun observeActivation(block: () -> Unit): () -> Unit = {}
                    },
                )
                manager.delegate = rec
                manager.onEvent(event, emptyMap()); idle()
                val tap = cta ?: return log + "not_shown"
                // The dialog's CTA: the action runs, then the dialog is asked to close (InAppMessageDialog).
                tap(activity); log += "close_requested"; idle()
                log += "surface_closed"; closed?.invoke(); idle()
                return log
            }
            "onboarding_complete" -> {
                val flowId = action.optString("flow_id").ifEmpty { return null }
                val responses = toMap(action.optJSONObject("responses") ?: return null)
                var finish: (() -> Unit)? = null
                OnboardingCompletion.complete(
                    flowId = flowId, totalSteps = 1, durationMs = 0, responses = responses,
                    track = { n, _ -> log += "event:$n" }, delegate = rec,
                    afterClose = { block -> log += "close_requested"; finish = block },
                )
                idle()
                val f = finish ?: return log + "no_close_requested"
                log += "surface_closed"; f(); idle()
                return log
            }
            else -> return null
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun toMap(o: JSONObject): Map<String, Any> = o.keys().asSequence().associateWith { k -> unwrap(o.get(k)) } as Map<String, Any>
    private fun unwrap(v: Any?): Any? = when (v) {
        is JSONObject -> toMap(v)
        is JSONArray -> (0 until v.length()).map { unwrap(v.get(it)) }
        JSONObject.NULL -> null
        else -> v
    }
}
