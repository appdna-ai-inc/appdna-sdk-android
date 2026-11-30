package ai.appdna.sdk.onboarding

/**
 * Whether an advance requested by the step composed at [stepIndex] may move the flow, given the flow is now at
 * [currentIndex]. A step that is animating out (still composed by `AnimatedContent`) is not current, so a late timer
 * in it — an `animated_loading` block's `auto_advance` finishing after the step's own `auto_advance_seconds` — cannot
 * skip the step that replaced it.
 */
internal object StepAdvanceGate {
    fun isCurrent(stepIndex: Int, currentIndex: Int): Boolean = stepIndex == currentIndex
}
