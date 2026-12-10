package ai.appdna.sdk.feedback

/**
 * One survey on screen, and what is reported for it. The same three calls in any order report the same things on both
 * platforms (iOS `SurveyLifecycle`; shared fixture `event_emission/survey_completes_at_submit`):
 *
 *  - [submit]: `Completed`, at once and once. The thank-you that follows is only a view.
 *  - [dismiss]: before a submit, `Dismissed` once. After one, the user closed the thank-you early: that is [close],
 *    never a dismissal.
 *  - [close]: the survey has left the screen after a submit (the hold ran out, Back, a tap outside, the activity
 *    finished). Reported once, after `Completed`.
 *
 * It outlives the activity that draws it, so a recreation in the middle of the thank-you neither loses nor repeats
 * anything. Main thread.
 */
internal class SurveyLifecycle(
    private val onResult: (SurveyResult) -> Unit,
    private val onClosed: () -> Unit,
) {
    private enum class State { OPEN, SUBMITTED, ENDED }
    private var state = State.OPEN

    /** Submitted: whatever happens next, this survey was completed. */
    val submitted: Boolean get() = state != State.OPEN && !dismissed
    private var dismissed = false

    fun submit(answers: List<SurveyAnswer>) {
        if (state != State.OPEN) return
        state = State.SUBMITTED
        onResult(SurveyResult.Completed(answers))
    }

    fun dismiss(answeredCount: Int) {
        when (state) {
            State.OPEN -> {
                state = State.ENDED
                dismissed = true
                onResult(SurveyResult.Dismissed(answeredCount))
            }
            State.SUBMITTED -> close()
            State.ENDED -> Unit
        }
    }

    fun close() {
        if (state != State.SUBMITTED) return
        state = State.ENDED
        onClosed()
    }

    /** `AppDNA.shutdown()`: nothing more is reported for this survey. */
    fun abandon() { if (state == State.OPEN) dismissed = true; state = State.ENDED }

    companion object {
        /**
         * When the host's `onSurveyCompleted` is called: at Submit (true), or once the thank-you has closed (false).
         * The answers are sent, and `survey_completed` tracked, at Submit either way. The same value on iOS.
         */
        const val COMPLETED_CALLBACK_AT_SUBMIT = true
    }
}
