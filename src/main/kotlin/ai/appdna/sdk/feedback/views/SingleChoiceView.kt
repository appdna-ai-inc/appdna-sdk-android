package ai.appdna.sdk.feedback.views

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.feedback.SurveyAnswer
import ai.appdna.sdk.feedback.SurveyQuestion
import ai.appdna.sdk.core.ElementStyleConfig
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.IconView

@Composable
fun SingleChoiceView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default,
    // Gap #21 — option card container style token
    optionStyle: ElementStyleConfig? = null
) {
    val selectedId = answer?.answer as? String

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 16)

        // #2434 — chips / a 2-column grid when `choice_config.display_style` asks for one; rows otherwise.
        if (question.choiceDisplayStyle != ai.appdna.sdk.feedback.SurveyChoiceDisplayStyle.ROWS) {
            SurveyChoiceStyledOptions(
                options = question.options ?: emptyList(),
                style = question.choiceDisplayStyle,
                multi = false,
                isSelected = { it == selectedId },
                onTap = { id -> onAnswer(SurveyAnswer(question.id, id)) },
                centered = questionTextStyle.textAlign == TextAlign.Center,
            )
        } else {
        // (no early return out of the Column lambda: that corrupts the composition's group structure)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = SurveyOptionSpacing) {
        question.options?.forEach { option ->
            val isSelected = selectedId == option.id
            // Single click target via
            // `Modifier.selectable(role = Role.RadioButton)` mirrors iOS
            // `Button { … }` wrapping the row: TalkBack reads each row as one
            // RadioButton (selected/not), not as Surface+RadioButton (two
            // focus stops). Inner RadioButton has `onClick = null` so the
            // entire row is the single tap target.
            if (optionStyle != null) {
                // Gap #21 — apply full style engine token to option card
                Surface(
                    modifier = with(StyleEngine) {
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .applyContainerStyle(optionStyle)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = { onAnswer(SurveyAnswer(question.id, option.id)) },
                            )
                    },
                    color = Color.Transparent
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null,
                        )
                        option.resolvedIcon?.let { IconView(it, modifier = Modifier.padding(end = 8.dp), defaultSize = 20f) }
                        Text(option.text)
                    }
                }
            } else {
                // the survey's derived chrome — `surface` fill + `stroke`; selected =
                // `selectedStroke` + `selectedFill` + a check. Was a 1dp Color.Gray@30% stroke on any background.
                val chrome = LocalSurveyChrome.current
                SurveyOptionCard(
                    selected = isSelected,
                    modifier = Modifier.selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onAnswer(SurveyAnswer(question.id, option.id)) },
                    ),
                ) {
                    option.resolvedIcon?.let { IconView(it, modifier = Modifier.padding(end = 12.dp), defaultSize = 20f) }
                    Text(option.text, color = chrome.ink, fontSize = 16.sp)
                }
            }
        }
        }
        }
    }
}
