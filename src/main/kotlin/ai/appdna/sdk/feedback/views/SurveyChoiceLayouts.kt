package ai.appdna.sdk.feedback.views

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.feedback.QuestionOption
import ai.appdna.sdk.feedback.SurveyChoiceDisplayStyle
import ai.appdna.sdk.generated.RenderDefaults

/** Test tags the #2434 render tests read. */
object SurveyChoiceLayoutTags {
    const val CHIPS = "appdna_survey_chips"
    const val GRID = "appdna_survey_grid"
    const val CHIP = "appdna_survey_chip"
    const val GRID_CELL = "appdna_survey_grid_cell"
}

/**
 * #2434 — a choice question's options drawn as wrapping chips or a 2-column grid (`choice_config.display_style`).
 *
 * The survey's derived chrome, exactly as the rows (`SurveyOptionCard`): the surface fill and quiet stroke unselected,
 * the accent stroke and tinted fill selected. Each option is one selectable / toggleable target (one TalkBack stop), so
 * selection, `required` and `show_if` behave as they do for rows. iOS: `SurveyChoiceLayouts.swift`; console:
 * `SurveyPreview`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SurveyChoiceStyledOptions(
    options: List<QuestionOption>,
    style: SurveyChoiceDisplayStyle,
    multi: Boolean,
    isSelected: (String) -> Boolean,
    onTap: (String) -> Unit,
    centered: Boolean = false,
) {
    if (style == SurveyChoiceDisplayStyle.GRID) {
        Column(
            modifier = Modifier.fillMaxWidth().testTag(SurveyChoiceLayoutTags.GRID),
            verticalArrangement = Arrangement.spacedBy(RenderDefaults.surveyOptionGap.dp),
        ) {
            options.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(RenderDefaults.surveyOptionGap.dp),
                ) {
                    pair.forEach { option ->
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            GridCell(option, isSelected(option.id), multi) { onTap(option.id) }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    } else {
        FlowRow(
            modifier = Modifier.fillMaxWidth().testTag(SurveyChoiceLayoutTags.CHIPS),
            horizontalArrangement = Arrangement.spacedBy(
                RenderDefaults.surveyChipGap.dp,
                if (centered) Alignment.CenterHorizontally else Alignment.Start,
            ),
            verticalArrangement = Arrangement.spacedBy(RenderDefaults.surveyChipGap.dp),
        ) {
            options.forEach { option -> Chip(option, isSelected(option.id), multi) { onTap(option.id) } }
        }
    }
}

private fun Modifier.choiceTarget(selected: Boolean, multi: Boolean, onTap: () -> Unit): Modifier =
    if (multi) toggleable(value = selected, role = Role.Checkbox, onValueChange = { onTap() })
    else selectable(selected = selected, role = Role.RadioButton, onClick = onTap)

@Composable
private fun Chip(option: QuestionOption, selected: Boolean, multi: Boolean, onTap: () -> Unit) {
    val chrome = LocalSurveyChrome.current
    val t = chrome.tokens
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = Modifier
            .heightIn(min = RenderDefaults.surveyChipHeight.dp)
            .testTag(if (selected) SurveyChromeTags.OPTION_SELECTED else SurveyChoiceLayoutTags.CHIP)
            .choiceTarget(selected, multi, onTap),
        shape = shape,
        color = if (selected) chrome.selectedFill else chrome.surface,
        contentColor = chrome.ink,
        border = if (selected) BorderStroke(t.selectedStrokeWidth.dp, chrome.selectedStroke)
            else if (t.strokeWidth > 0) BorderStroke(t.strokeWidth.dp, chrome.stroke) else null,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = RenderDefaults.surveyChipHeight.dp)
                .padding(horizontal = RenderDefaults.surveyChipPaddingHorizontal.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected && multi) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = chrome.selectedStroke, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(6.dp))
            }
            option.resolvedIcon?.let {
                IconView(it, modifier = Modifier.padding(end = 6.dp), defaultSize = 16f)
            }
            Text(
                option.text,
                color = chrome.ink,
                fontSize = RenderDefaults.surveyChipFontSize.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GridCell(option: QuestionOption, selected: Boolean, multi: Boolean, onTap: () -> Unit) {
    val chrome = LocalSurveyChrome.current
    val t = chrome.tokens
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = RenderDefaults.surveyGridCellMinHeight.dp)
            .testTag(if (selected) SurveyChromeTags.OPTION_SELECTED else SurveyChoiceLayoutTags.GRID_CELL)
            .choiceTarget(selected, multi, onTap),
        shape = RoundedCornerShape(RenderDefaults.surveyOptionRadius.dp),
        color = if (selected) chrome.selectedFill else chrome.surface,
        contentColor = chrome.ink,
        border = if (selected) BorderStroke(t.selectedStrokeWidth.dp, chrome.selectedStroke)
            else if (t.strokeWidth > 0) BorderStroke(t.strokeWidth.dp, chrome.stroke) else null,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = RenderDefaults.surveyGridCellMinHeight.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            ) {
                option.resolvedIcon?.let { IconView(it, defaultSize = 28f) }
                Text(
                    option.text,
                    color = chrome.ink,
                    fontSize = RenderDefaults.surveyChipFontSize.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
            if (selected) {
                Icon(
                    Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = chrome.selectedStroke,
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp),
                )
            }
        }
    }
}
