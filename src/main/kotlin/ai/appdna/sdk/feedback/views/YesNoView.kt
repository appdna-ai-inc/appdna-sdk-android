package ai.appdna.sdk.feedback.views

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import ai.appdna.sdk.feedback.SurveyAnswer
import ai.appdna.sdk.feedback.SurveyQuestion
import androidx.compose.ui.text.TextStyle

@Composable
fun YesNoView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default,
    // Honor the survey theme's resolved colors (was hardcoded brandAccentColor() fill +
    // Color.White label, which ignored SurveyTheme.accent_color/button_text_color). Defaults
    // preserve prior behavior for callers (e.g. SurveyPreview) that do not pass them.
    accentColor: Color = ai.appdna.sdk.AppDNA.brandAccentColor(),
    buttonTextColor: Color = Color.White,
    textColor: Color = Color.Unspecified
) {
    val selected = answer?.answer as? String

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 24)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ai.appdna.sdk.generated.RenderDefaults.surveyOptionGap.dp)
        ) {
            // SPEC-551 (#2415): two option cards in the survey's derived chrome (was Color.Gray@10% buttons).
            for ((value, label) in listOf("yes" to "Yes", "no" to "No")) {
                val isSelected = selected == value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = ai.appdna.sdk.generated.RenderDefaults.surveyOptionMinHeight.dp)
                        .surveyCell(LocalSurveyChrome.current, isSelected, radius = ai.appdna.sdk.generated.RenderDefaults.surveyOptionRadius)
                        .selectable(selected = isSelected, role = Role.RadioButton) { onAnswer(SurveyAnswer(question.id, value)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        color = if (textColor == Color.Unspecified) LocalSurveyChrome.current.ink else textColor,
                        fontSize = 17.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}
