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
    /** One submission. [pressAction] is the press it belongs to: the email pair's legacy half joins its `email_login` call. */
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

    /** Is this ticket's answer still awaited? Not once the press stopped waiting on it (a refusal shown, or decided). */
    fun isAwaited(ticket: Ticket): Boolean = inFlight.any { it === ticket }

    /** May this ticket still act on the flow, which is now at [currentIndex]? */
    fun isLive(ticket: Ticket, currentIndex: Int): Boolean =
        !finished && !ticket.press.decided && ticket.serial == serial && ticket.stepIndex == currentIndex

    /** Folds an answer in. Null: nothing to apply, because the flow left the step or the press decided otherwise. */
    fun answered(ticket: Ticket, result: StepAdvanceResult, currentIndex: Int): StepAdvanceResult? {
        inFlight.remove(ticket)
        if (!isLive(ticket, currentIndex)) return null
        val press = ticket.press
        press.answers += ticket.action to result
        return when (val d = EmailPairRule.decide(press)) {
            is EmailPairRule.Decision.Wait -> null
            is EmailPairRule.Decision.Interim -> {
                // A refusal is shown now and the press stays open for the other call. Nothing waits on that call
                // (no spinner, and a retry is sent), but if it later moves the flow on, that still counts.
                press.shown = d.result
                inFlight.removeAll { it.press === press }
                d.result
            }
            is EmailPairRule.Decision.Final -> {
                // Decided: nothing waits on the press's other call, and its late answer is ignored.
                press.decided = true
                inFlight.removeAll { it.press === press }
                d.result.takeUnless { it === press.shown }
            }
        }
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
    /** A refusal already applied while the press stayed open. */
    var shown: StepAdvanceResult? = null
}

/**
 * Which answer of a press is applied. Any press but the email pair has one answer, its own.
 *
 * The email pair (#2927): the LEGACY `social_login` answer drives, as it always has, so a host that handles only the
 * legacy action behaves exactly as before and no host is required to handle `email_login`. `email_login` is additive:
 * its answer is used only when the legacy answer does not move the flow on (a block, a stay, or a wrapper's
 * unhandled reply), so a host that handles only `email_login` still signs its users in. Either way the press moves
 * the flow at most once. Both refuse: the legacy refusal is shown, unless the legacy call was unhandled and
 * `email_login` said something.
 *
 * Reads the host's RAW answers: an unhandled one must not have been turned into a block yet.
 */
internal object EmailPairRule {
    sealed class Decision {
        /** Nothing to apply yet: the legacy answer, which drives, is still awaited. */
        object Wait : Decision()
        /** Apply this refusal now; the press stays open, and its other answer may still move the flow. */
        class Interim(val result: StepAdvanceResult) : Decision()
        /** The press is decided. */
        class Final(val result: StepAdvanceResult) : Decision()
    }

    fun isUnhandled(result: StepAdvanceResult): Boolean =
        (result as? StepAdvanceResult.ProceedWithData)?.data?.get("__appdna_unhandled") == true

    /** Does this answer move the flow on (proceed, skip)? A block, a stay and an unhandled reply do not. */
    fun moves(result: StepAdvanceResult): Boolean =
        result !is StepAdvanceResult.Block && result !is StepAdvanceResult.Stay && !isUnhandled(result)

    fun decide(press: EmailPairPress): Decision {
        if ("email_login" !in press.asked || "social_login" !in press.asked) return Decision.Final(press.answers.last().second)
        val email = press.answers.firstOrNull { it.first == "email_login" }?.second
        val legacy = press.answers.firstOrNull { it.first == "social_login" }?.second ?: return Decision.Wait
        if (moves(legacy)) return Decision.Final(legacy)
        if (email == null) return Decision.Interim(legacy)
        if (moves(email)) return Decision.Final(email)
        return Decision.Final(if (isUnhandled(legacy) && !isUnhandled(email)) email else press.shown ?: legacy)
    }
}
