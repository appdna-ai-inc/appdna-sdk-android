package ai.appdna.sdk.feedback

/**
 * What a survey says once it is submitted, and how long it says it.
 *
 * 🔴 A submitted survey used to close with no acknowledgement at all unless a thank-you Lottie or
 * particle effect was authored: the text was drawn, and the sheet was dismissed in the same frame,
 * so nobody ever saw it (G6 device walk, 2026-12-01, both platforms). Every submit now holds a
 * thank-you screen before the survey closes.
 *
 * The text, in order:
 *  1. the respondent's own follow-up branch, when that branch is `show_message` with a message
 *     (`follow_up_actions.on_positive.message` is the console's "thank-you message" field);
 *  2. the theme's `thank_you_text`;
 *  3. "Thank you!".
 *
 * Mirrors iOS `SurveyThankYou.swift`; pinned on both by the shared fixture
 * `dto_parsing/survey_thank_you`.
 */
object SurveyThankYou {
    const val DEFAULT_TEXT = "Thank you!"

    /** Seconds the thank-you stays up: long enough to read, longer when an animation was authored. */
    const val PLAIN_HOLD_MS = 1600L
    const val ANIMATED_HOLD_MS = 2500L

    fun text(sentiment: SurveySentiment, actions: SurveyFollowUpActions?, themeText: String?): String {
        val branch = when (sentiment) {
            SurveySentiment.POSITIVE -> actions?.onPositive
            SurveySentiment.NEGATIVE -> actions?.onNegative
            SurveySentiment.NEUTRAL -> actions?.onNeutral
        }
        val branchMessage = branch?.takeIf { it.action == "show_message" }?.message?.trim()
        if (!branchMessage.isNullOrEmpty()) return branchMessage
        val theme = themeText?.trim()
        if (!theme.isNullOrEmpty()) return theme
        return DEFAULT_TEXT
    }

    fun holdMs(hasAnimation: Boolean): Long = if (hasAnimation) ANIMATED_HOLD_MS else PLAIN_HOLD_MS

    /** The text for a submitted [config] answered with [answers]: the sentiment is the follow-up rule's own. */
    fun text(config: SurveyConfig, answers: List<SurveyAnswer>, themeText: String?): String {
        val first = answers.firstOrNull()
        val sentiment = if (first == null) SurveySentiment.NEUTRAL else SurveySentimentRule.resolve(
            config.surveyType,
            first.answer,
            config.questions.firstOrNull { it.id == first.questionId }?.emojiConfig?.emojis,
        )
        return text(sentiment, config.followUpActions, themeText)
    }
}
