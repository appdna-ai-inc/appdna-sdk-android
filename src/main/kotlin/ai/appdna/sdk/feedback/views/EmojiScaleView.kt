package ai.appdna.sdk.feedback.views

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.feedback.SurveyAnswer
import ai.appdna.sdk.feedback.SurveyQuestion
import androidx.compose.ui.text.TextStyle

@Composable
fun EmojiScaleView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default
) {
    val emojis = question.emojiConfig?.emojis
        ?: listOf("\uD83D\uDE21", "\uD83D\uDE15", "\uD83D\uDE10", "\uD83D\uDE0A", "\uD83D\uDE0D")
    val selectedEmoji = answer?.answer as? String

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 16)

        // each face is a 56dp target; unselected faces keep full colour at 45% opacity
        // (they were near-invisible on a dark background), the selected one is opaque and scaled.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            emojis.forEach { emoji ->
                // `Spring.StiffnessHigh` (~10000)
                // approximates iOS `.spring(response: 0.3)` (≈ stiffness 438
                // critical, but the iOS critically-damped feel reads as
                // "snappy" matching `StiffnessHigh`). Compose default
                // `spring()` uses `StiffnessMedium` (~1500) with `dampingRatio`
                // `NoBouncy` (1.0) which feels visibly slower than the iOS
                // emoji bounce on `EmojiScaleView.swift:29`.
                val scale by animateFloatAsState(
                    targetValue = if (selectedEmoji == emoji) 1.3f else 1.0f,
                    animationSpec = spring(stiffness = Spring.StiffnessHigh),
                    label = "emojiScale"
                )

                val isSelected = selectedEmoji == emoji
                Box(
                    modifier = Modifier
                        .size(ai.appdna.sdk.generated.RenderDefaults.surveyEmojiTarget.dp)
                        .alpha(emojiAlpha(selectedEmoji, emoji))
                        .selectable(selected = isSelected, role = Role.RadioButton) {
                            onAnswer(SurveyAnswer(question.id, emoji))
                        }
                        .testTag(if (isSelected) EMOJI_SELECTED_TAG else EMOJI_TAG),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = emoji, fontSize = 34.sp, modifier = Modifier.scale(scale))
                }
            }
        }

        // The scale's end captions, in the survey's INK-2, only when the author set one.
        val low = question.emojiConfig?.lowLabel
        val high = question.emojiConfig?.highLabel
        if (low != null || high != null) {
            val chrome = LocalSurveyChrome.current
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(low ?: "", fontSize = ai.appdna.sdk.generated.RenderDefaults.surveyCaptionFontSize.sp, color = chrome.ink2, modifier = Modifier.testTag(EMOJI_LOW_LABEL_TAG))
                Text(high ?: "", fontSize = ai.appdna.sdk.generated.RenderDefaults.surveyCaptionFontSize.sp, color = chrome.ink2, modifier = Modifier.testTag(EMOJI_HIGH_LABEL_TAG))
            }
        }
    }
}

internal const val EMOJI_LOW_LABEL_TAG = "appdna_survey_emoji_low_label"
internal const val EMOJI_HIGH_LABEL_TAG = "appdna_survey_emoji_high_label"

internal const val EMOJI_TAG = "appdna_survey_emoji"
internal const val EMOJI_SELECTED_TAG = "appdna_survey_emoji_selected"

/**
 * Before any face is chosen every face is opaque (as on iOS); once one is chosen, the others draw at
 * `surveyEmojiUnselectedOpacityPct` (45%), full colour.
 */
internal fun emojiAlpha(selected: String?, emoji: String): Float =
    if (selected == null || selected == emoji) 1f
    else ai.appdna.sdk.generated.RenderDefaults.surveyEmojiUnselectedOpacityPct / 100f
