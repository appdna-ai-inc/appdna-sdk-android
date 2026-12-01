package ai.appdna.sdk.feedback.views

import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.feedback.SurveyQuestion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * #2557 — a survey `info` item: static content between questions, drawn as an optional icon or image, a heading
 * (`text`) and a paragraph (`subtitle`) in the survey's chrome. No answer, never required (iOS `SurveyInfoItemView`).
 */
@Composable
fun SurveyInfoItemView(question: SurveyQuestion) {
    val chrome = LocalSurveyChrome.current
    Column(
        modifier = Modifier.fillMaxWidth().testTag("appdna_survey_info_${question.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val icon = question.icon
        val image = question.imageUrl?.takeIf { it.isNotBlank() }
        if (icon != null) {
            IconView(icon, defaultSize = 28f)
        } else if (image != null) {
            AsyncImage(
                model = image, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
        question.text.trim().takeIf { it.isNotEmpty() }?.let {
            Text(it, color = chrome.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        }
        question.displaySubtitle?.let { Text(it, color = chrome.ink2, fontSize = 15.sp) }
    }
}
