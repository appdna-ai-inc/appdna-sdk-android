package ai.appdna.sdk.feedback.views

import ai.appdna.sdk.feedback.SurveySelectionLimit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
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
fun MultiChoiceView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default,
    // Gap #21 — option card container style token
    optionStyle: ElementStyleConfig? = null
) {
    @Suppress("UNCHECKED_CAST")
    val selectedIds = (answer?.answer as? List<String>) ?: emptyList()

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 16)

        // #2434 — chips / a 2-column grid when `choice_config.display_style` asks for one; rows otherwise.
        if (question.choiceDisplayStyle != ai.appdna.sdk.feedback.SurveyChoiceDisplayStyle.ROWS) {
            SurveyChoiceStyledOptions(
                options = question.options ?: emptyList(),
                style = question.choiceDisplayStyle,
                multi = true,
                isSelected = { it in selectedIds },
                onTap = { id -> onAnswer(SurveyAnswer(question.id, SurveySelectionLimit.toggle(selectedIds, id, question.maxSelections))) },
                centered = questionTextStyle.textAlign == TextAlign.Center,
            )
        } else {
        // (no early return out of the Column lambda: that corrupts the composition's group structure)
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = SurveyOptionSpacing) {
        question.options?.forEach { option ->
            val isSelected = option.id in selectedIds
            // Single click target via
            // `Modifier.toggleable(role = Role.Checkbox)` mirrors iOS
            // `Button { … }` wrapping the row. Inner Checkbox has
            // `onCheckedChange = null` so the entire row is the single tap
            // target with one TalkBack focus stop reading
            // "Checkbox, checked/unchecked, <option text>".
            if (optionStyle != null) {
                // Gap #21 — apply full style engine token to option card
                Surface(
                    modifier = with(StyleEngine) {
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .applyContainerStyle(optionStyle)
                            .toggleable(
                                value = isSelected,
                                role = Role.Checkbox,
                                onValueChange = { checked ->
                                    // #2557 — past max_selections a tap is ignored.
                                    val updated = SurveySelectionLimit.toggle(selectedIds, option.id, question.maxSelections)
                                    onAnswer(SurveyAnswer(question.id, updated))
                                },
                            )
                    },
                    color = Color.Transparent
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = null,
                        )
                        option.resolvedIcon?.let { IconView(it, modifier = Modifier.padding(end = 8.dp), defaultSize = 20f) }
                        Text(option.text)
                    }
                }
            } else {
                // the survey's derived chrome (see SurveyOptionCard).
                val chrome = LocalSurveyChrome.current
                SurveyOptionCard(
                    selected = isSelected,
                    modifier = Modifier.toggleable(
                        value = isSelected,
                        role = Role.Checkbox,
                        onValueChange = { checked ->
                            // #2557 — past max_selections a tap is ignored.
                                    val updated = SurveySelectionLimit.toggle(selectedIds, option.id, question.maxSelections)
                            onAnswer(SurveyAnswer(question.id, updated))
                        },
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
