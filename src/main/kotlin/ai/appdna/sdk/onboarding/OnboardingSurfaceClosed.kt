package ai.appdna.sdk.onboarding

/**
 * What waits for the onboarding flow's screen to be gone. [OnboardingCompletion] hands its delegate call here; the
 * finishing [OnboardingActivity] runs it from `onStop` (or `onDestroy`, for a flow finished in the background).
 * Each block runs once. Main thread only.
 */
internal object OnboardingSurfaceClosed {
    private val waiting = mutableListOf<() -> Unit>()

    fun afterClose(block: () -> Unit) { waiting += block }

    fun closed() {
        if (waiting.isEmpty()) return
        val run = waiting.toList()
        waiting.clear()
        run.forEach { it() }
    }

    internal fun pendingForTest(): Int = waiting.size
    internal fun resetForTest() = waiting.clear()
}
