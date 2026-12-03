package ai.appdna.sdk.feedback.views

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import ai.appdna.sdk.feedback.SurveyAnswer
import ai.appdna.sdk.feedback.SurveyQuestion
import androidx.compose.ui.text.TextStyle

@Composable
fun FreeTextView(
    question: SurveyQuestion,
    answer: SurveyAnswer?,
    onAnswer: (SurveyAnswer) -> Unit,
    // Gap #20 — question text style token
    questionTextStyle: TextStyle = TextStyle.Default
) {
    val maxLength = question.freeTextConfig?.maxLength ?: 500
    val placeholder = question.freeTextConfig?.placeholder ?: "Type your answer..."
    var text by remember { mutableStateOf((answer?.answer as? String) ?: "") }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SurveyQuestionTitle(question, questionTextStyle, bottomPadding = 16)

        // `surface` fill + 1dp quiet `stroke` (accent when focused), 16dp padding,
        // INK-2 15sp placeholder, ≥ 120dp tall, no resize handle. Was Material's default outlined field.
        // #2753 — each of those is the survey's `theme.input_*` when authored (the design system's input tokens).
        val chrome = LocalSurveyChrome.current
        val shape = androidx.compose.foundation.shape.RoundedCornerShape(chrome.tokens.inputRadius.dp)
        var focused by remember { mutableStateOf(false) }
        androidx.compose.foundation.text.BasicTextField(
            value = text,
            onValueChange = { newValue ->
                // Truncate paste-overflow instead of silently rejecting (iOS FreeTextView.swift:42-44).
                val truncated = if (newValue.length > maxLength) newValue.take(maxLength) else newValue
                text = truncated
                onAnswer(SurveyAnswer(question.id, truncated))
            },
            textStyle = androidx.compose.ui.text.TextStyle(color = chrome.inputInk, fontSize = 16.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(chrome.accent),
            // Text keyboard with `Done` IME action (iOS `submitLabel(.done)`).
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Text,
                imeAction = ImeAction.Done,
            ),
            maxLines = 6,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = ai.appdna.sdk.generated.RenderDefaults.surveyFreeTextMinHeight.dp)
                .onFocusChanged { focused = it.isFocused }
                .testTag(FREE_TEXT_TAG),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ai.appdna.sdk.generated.RenderDefaults.surveyFreeTextMinHeight.dp)
                        .clip(shape)
                        .background(chrome.inputFill)
                        .border(
                            (if (focused) chrome.inputFocusStrokeWidthDp else chrome.inputStrokeWidthDp).dp,
                            if (focused) chrome.inputFocusStroke else chrome.inputStroke,
                            shape,
                        )
                        .padding(ai.appdna.sdk.generated.RenderDefaults.surveyFreeTextPadding.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(placeholder, color = chrome.inputPlaceholder, fontSize = 15.sp)
                    }
                    inner()
                }
            },
        )

        Text(
            text = "${text.length}/$maxLength",
            fontSize = ai.appdna.sdk.generated.RenderDefaults.surveyCaptionFontSize.sp,
            // The counter is INK-2; at the limit it takes the ink itself (never a hard-coded red).
            color = if (text.length >= maxLength) chrome.ink else chrome.ink2,
            modifier = Modifier.align(Alignment.End).padding(top = 4.dp)
        )
    }
}

internal const val FREE_TEXT_TAG = "appdna_survey_free_text"
