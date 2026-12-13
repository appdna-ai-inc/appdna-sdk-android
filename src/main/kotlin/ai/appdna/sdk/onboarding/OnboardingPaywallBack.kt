package ai.appdna.sdk.onboarding

/**
 * What the paywall's Back button (`dismiss.back`) does to an onboarding flow's history.
 *
 * A paywall is reached from a step: the step's advance routes to a `paywall_trigger` node and the
 * paywall opens OVER the step, which stays on screen underneath. Advancing pushed that step onto the
 * history as the step being left (`OnboardingAdvance.advance`). Back returns the user to the step, so
 * the step was not left after all: its history entry comes back off. Without this the step's own back
 * arrow would show on a first step and "go back" to the step itself.
 *
 * iOS needs no counterpart: it pushes history only when it navigates to a step, never when it presents
 * a paywall.
 */
internal object OnboardingPaywallBack {
    fun restoreHistory(history: MutableList<String>, currentStepId: String?) {
        if (currentStepId != null && history.lastOrNull() == currentStepId) {
            history.removeAt(history.size - 1)
        }
    }
}
