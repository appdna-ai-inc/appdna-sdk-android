package ai.appdna.sdk.onboarding

/**
 * SPEC-571 (#2864) — the `sign_in` button action: hand a returning user to the app's own sign-in.
 *
 * A press asks the host ([AppDNAOnboardingDelegate.onSignInRequested], default `false`) and then, through [decide]:
 *   - [Outcome.Host]: the host took the user to its sign-in. The flow closes; `onOnboardingDismissed` is not called.
 *   - [Outcome.Step]: the host did not, and the button names another step of this flow (an in-flow sign-in step the
 *     author designed). That step opens.
 *   - [Outcome.Dismissed]: otherwise. The flow ends as a dismiss and `onOnboardingDismissed` fires.
 * With no delegate the host is not asked and an in-flow step is never opened: nothing could sign the user in there.
 *
 * No required-field gate and nothing collected: the user has not done anything on this step. iOS has the same enum
 * (`SignInRequest.swift`); fixture `action_dispatch/sign_in_action_decision`.
 */
object SignInRequest {
    const val ACTION_NAME = "sign_in"
    /** What the renderer hands the flow host for a press (it does not know the flow). */
    internal const val REQUEST_KEY = "__appdna_sign_in"
    internal const val TARGET_KEY = "__appdna_sign_in_target"
    internal const val BLOCK_KEY = "__appdna_sign_in_block"
    /** `onboarding_sign_in_requested` on every press; `onboarding_flow_dismissed` carries `reason` = [DISMISS_REASON]. */
    const val EVENT_NAME = "onboarding_sign_in_requested"
    const val DISMISS_REASON = "sign_in"

    sealed class Outcome(val name: String) {
        object Host : Outcome("host")
        data class Step(val index: Int) : Outcome("step")
        object Dismissed : Outcome("dismissed")
    }

    /** The map the renderer submits for a press. */
    internal fun submission(actionValue: String?, blockId: String?): Map<String, Any> = buildMap {
        put("action", ACTION_NAME)
        put(REQUEST_KEY, true)
        if (actionValue != null) put(TARGET_KEY, actionValue)
        if (!blockId.isNullOrEmpty()) put(BLOCK_KEY, blockId)
    }

    internal fun isRequest(data: Map<String, Any>?): Boolean = data?.get(REQUEST_KEY) == true

    /** The in-flow step the button names: trimmed, another step of this flow, not the current one. */
    internal fun targetIndex(actionValue: String?, flow: OnboardingFlowConfig, currentIndex: Int): Int? {
        val raw = actionValue?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val index = flow.steps.indexOfFirst { it.id == raw }
        return index.takeIf { it >= 0 && it != currentIndex }
    }

    internal fun decide(
        hostHandled: Boolean,
        hasDelegate: Boolean,
        actionValue: String?,
        flow: OnboardingFlowConfig,
        currentIndex: Int,
    ): Outcome {
        if (!hasDelegate) return Outcome.Dismissed
        if (hostHandled) return Outcome.Host
        targetIndex(actionValue, flow, currentIndex)?.let { return Outcome.Step(it) }
        return Outcome.Dismissed
    }

    /** A wrapper bridge's reply (Flutter / React Native): only a boolean `true` means the host took it. */
    @JvmStatic
    fun decodeBridgeReply(reply: Any?): Boolean = reply is Boolean && reply
}
