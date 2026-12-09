package ai.appdna.sdk.feedback

/**
 * Several survey questions on one screen.
 *
 * Consecutive VISIBLE questions with the same `page` number share a screen; a question with no page has a screen of
 * its own, and two runs of the same number split by another page are two screens. Grouping is over the visible
 * questions, so a follow-up revealed by an answer on the same screen joins that screen. The shared fixture
 * `dto_parsing/survey_question_pages` pins this on every platform (iOS `SurveyPages`, the console's `survey-pages.ts`).
 */
internal object SurveyPages {
    /** The end (exclusive) of the screen that starts at [start]. */
    fun end(questions: List<SurveyQuestion>, start: Int): Int {
        if (start < 0 || start >= questions.size) return maxOf(0, start)
        val p = questions[start].page ?: return start + 1
        var e = start + 1
        while (e < questions.size && questions[e].page == p) e++
        return e
    }

    /** The index each screen starts at, in order. */
    fun starts(questions: List<SurveyQuestion>): List<Int> {
        val out = mutableListOf<Int>()
        var i = 0
        while (i < questions.size) {
            out.add(i)
            i = end(questions, i)
        }
        return out
    }

    /** The start of the screen holding question [index] (0 when there are no questions). */
    fun start(questions: List<SurveyQuestion>, index: Int): Int = starts(questions).lastOrNull { it <= index } ?: 0

    /** The screen holding question [index], as a range of question indexes. */
    fun range(questions: List<SurveyQuestion>, index: Int): IntRange {
        val s = start(questions, index)
        return s until maxOf(s, end(questions, s))
    }
}
