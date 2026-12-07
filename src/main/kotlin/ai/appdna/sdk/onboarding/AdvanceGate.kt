package ai.appdna.sdk.onboarding

/**
 * One press leaves a step at most once.
 *
 * Every submission that asks the host (or a webhook) takes a [Ticket]. When the flow leaves the step, completes or is
 * dismissed, every ticket of that arrival is dead: its answer is recorded in analytics, and moves nothing. The index
 * alone cannot say this: completing the flow and a self-route leave it unchanged. An identical submission made while
 * the first is still in flight (a double tap) is not sent at all.
 *
 * Main thread only. iOS `AdvanceGate`.
 */
internal class AdvanceGate {
    /** One submission. [pressAction] is the press it belongs to: the email pair's legacy half belongs to `email_login`. */
    class Ticket internal constructor(
        val serial: Int,
        val stepIndex: Int,
        val stepId: String,
        val action: String?,
        val pressAction: String?,
        internal val data: Map<String, Any>?,
        internal val press: EmailPairPress,
    )

    private var serial = 0
    private var finished = false
    private val inFlight = mutableListOf<Ticket>()

    /** Is an answer for the step on screen still awaited? */
    val isWaiting: Boolean get() = inFlight.isNotEmpty()

    /** The ticket for a submission, or null when it must not be sent (an identical one is in flight, or the flow ended). */
    fun begin(stepId: String, stepIndex: Int, data: Map<String, Any>?): Ticket? {
        if (finished) return null
        // A payload that differs is a different submission; [isLive] still lets only one of them move the flow.
        if (inFlight.any { it.stepId == stepId && it.stepIndex == stepIndex && it.data == data }) return null
        val action = data?.get("action") as? String
        val legacyHalf = action == "social_login" && data?.get("provider") == "email"
        val canonical = if (legacyHalf) inFlight.lastOrNull { it.action == "email_login" } else null
        return Ticket(serial, stepIndex, stepId, action, canonical?.action ?: action, data, canonical?.press ?: EmailPairPress())
            .also { it.press.asked += action; inFlight += it }
    }

    /** May this ticket still act on the flow, which is now at [currentIndex]? */
    fun isLive(ticket: Ticket, currentIndex: Int): Boolean =
        !finished && !ticket.press.decided && ticket.serial == serial && ticket.stepIndex == currentIndex

    /** Folds an answer in. Null: nothing to apply, because the flow left the step or the press decided otherwise. */
    fun answered(ticket: Ticket, result: StepAdvanceResult, currentIndex: Int): StepAdvanceResult? {
        inFlight.remove(ticket)
        if (!isLive(ticket, currentIndex)) return null
        ticket.press.answers += ticket.action to result
        val applied = EmailPairRule.decide(ticket.press) ?: return null
        // Decided: nothing waits on the press's other call, and its late answer is ignored.
        ticket.press.decided = true
        inFlight.removeAll { it.press === ticket.press }
        return applied
    }

    /** The flow left the step (forward, back, skipped, jumped or handed over to a paywall). */
    fun left() {
        serial++
        inFlight.clear()
    }

    /** The flow completed or was dismissed. */
    fun finish() {
        finished = true
        left()
    }
}

/** One press and the host calls it made: one, or the email provider's `email_login` + legacy `social_login` pair. */
internal class EmailPairPress {
    val asked = mutableListOf<String?>()
    val answers = mutableListOf<Pair<String?, StepAdvanceResult>>()
    var decided = false
}

/**
 * Which answer of a press is applied. The email pair: `email_login` decides. The legacy `social_login` answer counts only
 * when the host did not handle `email_login` at all; a block or a stay from `email_login` is never overruled by it, and
 * a refusal of it never holds back an `email_login` that proceeds. Any other press has one answer, its own.
 *
 * Reads the host's RAW answers: an unhandled one must not have been turned into a block yet.
 */
internal object EmailPairRule {
    fun isUnhandled(result: StepAdvanceResult): Boolean =
        (result as? StepAdvanceResult.ProceedWithData)?.data?.get("__appdna_unhandled") == true

    /** The answer to apply now, or null while the one that decides is still awaited. */
    fun decide(press: EmailPairPress): StepAdvanceResult? {
        if ("email_login" !in press.asked) return press.answers.last().second
        val email = press.answers.firstOrNull { it.first == "email_login" }?.second ?: return null
        if (!isUnhandled(email) || "social_login" !in press.asked) return email
        return press.answers.firstOrNull { it.first == "social_login" }?.second
    }
}
