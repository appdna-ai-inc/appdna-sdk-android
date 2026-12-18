package ai.appdna.sdk.feedback

/**
 * Whether the OS may take a survey off the screen: Back on its first screen here, a sheet swipe on iOS.
 * `dismiss_allowed: false` refuses it until Submit; after Submit the thank-you closes as before. Absent means allowed.
 * iOS: `SurveyDismissLock` in `SurveyRenderer.swift`, the same rule. Shared fixture `survey_dismiss_lock`.
 */
internal object SurveyDismissLock {
    fun locked(dismissAllowed: Boolean?, submitted: Boolean): Boolean = dismissAllowed == false && !submitted
}
