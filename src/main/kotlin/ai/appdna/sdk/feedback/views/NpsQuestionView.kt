package ai.appdna.sdk.feedback.views

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.R
import ai.appdna.sdk.feedback.SurveyAnswer
import ai.appdna.sdk.feedback.SurveyQuestion
import androidx.compose.ui.text.TextStyle

@Composable
fun NpsQuestionView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default,
    // Honor the survey theme's resolved colors (was hardcoded brandAccentColor() fill +
    // Color.White label). Defaults preserve prior behavior for callers that do not pass them.
    accentColor: Color = ai.appdna.sdk.AppDNA.brandAccentColor(),
    buttonTextColor: Color = Color.White,
    textColor: Color = Color.Unspecified
) {
    val selectedScore = answer?.answer as? Int

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 16)

        // SPEC-551 (#2415): the 11 cells share the row (min 44dp tall) in the survey's derived chrome:
        // `surface` + `stroke`, selected `selectedFill` + `selectedStroke`. Was Color.Gray@10% with no stroke.
        val chrome = LocalSurveyChrome.current
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (score in 0..10) {
                val isSelected = selectedScore == score
                // NPS score 0..10 announced as
                // "NPS score N" by TalkBack.
                val scoreCd = stringResource(R.string.appdna_a11y_nps_score, score)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .surveyCell(chrome, isSelected, radius = 10)
                        .clickable { onAnswer(SurveyAnswer(question.id, score)) }
                        .semantics { contentDescription = scoreCd },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$score",
                        color = if (textColor == Color.Unspecified) chrome.ink else textColor,
                        fontSize = 15.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(question.npsConfig?.lowLabel ?: "Not likely", fontSize = ai.appdna.sdk.generated.RenderDefaults.surveyCaptionFontSize.sp, color = chrome.ink2)
            Text(question.npsConfig?.highLabel ?: "Extremely likely", fontSize = ai.appdna.sdk.generated.RenderDefaults.surveyCaptionFontSize.sp, color = chrome.ink2)
        }
    }
}
