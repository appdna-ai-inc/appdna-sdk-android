package ai.appdna.sdk.feedback.views

import ai.appdna.sdk.core.SurfaceChrome
import ai.appdna.sdk.core.SurfaceChromeTokens
import ai.appdna.sdk.feedback.SurveyQuestion
import ai.appdna.sdk.generated.RenderDefaults
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * the survey's resolved chrome, provided once by `SurveyScreen` and read by every
 * question view. Colours come from [SurfaceChrome.resolve] (derived from the survey's own background,
 * ink and accent); nothing here is a hard-coded grey, white or red.
 */
@Immutable
data class SurveyChrome(
    val tokens: SurfaceChromeTokens,
    /** The resolved ink (`text_color`, or the surface-ink fallback). */
    val ink: Color,
    val accent: Color,
    /** "none" | "label" | "dot". */
    val requiredMarker: String = "none",
    /** The question subtitle: 15sp regular in the derived INK-2 unless authored. */
    val subtitleFontSize: Double = 15.0,
    val subtitleColor: Color? = null,
    val subtitleFontFamily: androidx.compose.ui.text.font.FontFamily? = null,
    /**
     * whether the survey authored `input_border_width`. Android's free-text field has drawn 1dp in BOTH states
     * (iOS draws the selected width when focused), so an unauthored field keeps 1dp focused and nothing moves; an
     * authored width draws the shared tokens (`inputStrokeWidth`, `inputFocusStrokeWidth`), as iOS does.
     */
    val inputWidthAuthored: Boolean = false,
) {
    val surface: Color get() = SurfaceChrome.color(tokens.surface)
    val stroke: Color get() = SurfaceChrome.color(tokens.stroke)
    val selectedStroke: Color get() = SurfaceChrome.color(tokens.selectedStroke)
    val selectedFill: Color get() = SurfaceChrome.color(tokens.selectedFill)
    val ink2: Color get() = SurfaceChrome.color(tokens.ink2)
    val progressTrack: Color get() = SurfaceChrome.color(tokens.progressTrack)
    val progressFill: Color get() = SurfaceChrome.color(tokens.progressFill)
    /** the free-text field. [inputInk] null = the survey's ink. */
    val inputFill: Color get() = SurfaceChrome.color(tokens.inputFill)
    val inputStroke: Color get() = SurfaceChrome.color(tokens.inputStroke)
    val inputFocusStroke: Color get() = SurfaceChrome.color(tokens.inputFocusStroke)
    val inputInk: Color get() = tokens.inputInk?.let { SurfaceChrome.color(it) } ?: ink
    val inputPlaceholder: Color get() = SurfaceChrome.color(tokens.inputPlaceholder)
    val inputStrokeWidthDp: Double get() = if (inputWidthAuthored) tokens.inputStrokeWidth else 1.0
    val inputFocusStrokeWidthDp: Double get() = if (inputWidthAuthored) tokens.inputFocusStrokeWidth else 1.0

    companion object {
        /** A light survey with nothing authored — the default for callers outside `SurveyScreen`. */
        val Default: SurveyChrome = run {
            val t = SurfaceChrome.resolve()
            SurveyChrome(t, ink = Color(0xFF111827), accent = Color(0xFF6366F1))
        }
    }
}

val LocalSurveyChrome = staticCompositionLocalOf { SurveyChrome.Default }

/** Test tags the render tests read. */
object SurveyChromeTags {
    const val OPTION = "appdna_survey_option"
    const val OPTION_SELECTED = "appdna_survey_option_selected"
    const val CELL = "appdna_survey_cell"
    const val REQUIRED_LABEL = "appdna_survey_required_label"
    const val REQUIRED_DOT = "appdna_survey_required_dot"
    const val QUESTION = "appdna_survey_question"
    const val QUESTION_SUBTITLE = "appdna_survey_question_subtitle"
    const val THUMBNAIL = "appdna_survey_question_thumbnail"
}

/**
 * The question heading. Its style (size / weight / alignment) is resolved by `SurveyScreen` — the default
 * is 22sp semibold start-aligned and an authored `question_font_size` / `font_weight` / `text_align` wins.
 * Draws the required marker : `none` nothing, `label` a 13sp INK-2 "Required" caption,
 * `dot` a 6dp accent dot. Never red.
 */
@Composable
fun SurveyQuestionTitle(question: SurveyQuestion, style: TextStyle, bottomPadding: Int = 16) {
    val chrome = LocalSurveyChrome.current
    val resolved = if (style == TextStyle.Default) MaterialTheme.typography.titleMedium.copy(
        fontSize = RenderDefaults.surveyQuestionFontSize.sp,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        textAlign = TextAlign.Start,
    ) else style
    val align = resolved.textAlign
    val horizontal = when (align) {
        TextAlign.Center -> Alignment.CenterHorizontally
        TextAlign.End, TextAlign.Right -> Alignment.End
        else -> Alignment.Start
    }
    val thumbnail = question.imageUrl?.trim()?.takeIf {
        it.isNotEmpty() && question.imagePosition == ai.appdna.sdk.feedback.SurveyQuestionImagePosition.TRAILING
    }
    if (thumbnail != null) {
        // `image_position: trailing`: the question's image as a small rounded thumbnail beside the title, top-aligned.
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { SurveyQuestionTitleColumn(question, resolved, horizontal, chrome, bottomPadding) }
            Spacer(Modifier.width(12.dp))
            ai.appdna.sdk.core.NetworkImage(
                url = thumbnail,
                contentDescription = null,
                modifier = Modifier
                    .size(ai.appdna.sdk.feedback.SurveyQuestionImagePosition.THUMBNAIL_DP.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .testTag(SurveyChromeTags.THUMBNAIL),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
        }
    } else {
        SurveyQuestionTitleColumn(question, resolved, horizontal, chrome, bottomPadding)
    }
}

@Composable
private fun SurveyQuestionTitleColumn(
    question: SurveyQuestion,
    resolved: TextStyle,
    horizontal: Alignment.Horizontal,
    chrome: SurveyChrome,
    bottomPadding: Int,
) {
    val align = resolved.textAlign
    Column(
        modifier = Modifier.fillMaxWidth().padding(bottom = bottomPadding.dp),
        horizontalAlignment = horizontal,
    ) {
        val dot = question.required && chrome.requiredMarker == "dot"
        Row(verticalAlignment = Alignment.CenterVertically) {
            ai.appdna.sdk.core.RichText(
                text = question.text,
                linkColor = chrome.accent,
                style = resolved,
                // The survey's ink unless the question style authored a colour. Material's default content
                // colour is black, which drew every question black on a dark survey.
                color = if (resolved.color == Color.Unspecified) chrome.ink else resolved.color,
                modifier = Modifier.weight(1f, fill = false).testTag(SurveyChromeTags.QUESTION),
            )
            if (dot) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .size(RenderDefaults.surveyRequiredDot.dp)
                        .clip(CircleShape)
                        .background(chrome.tokens.selectedStroke.let(SurfaceChrome::color))
                        .testTag(SurveyChromeTags.REQUIRED_DOT),
                )
            }
        }
        val subtitle = question.displaySubtitle
        if (subtitle != null) {
            ai.appdna.sdk.core.RichText(
                text = subtitle,
                linkColor = chrome.accent,
                fontSize = chrome.subtitleFontSize.sp,
                fontFamily = chrome.subtitleFontFamily,
                color = chrome.subtitleColor ?: chrome.ink2,
                textAlign = align,
                modifier = Modifier.padding(top = 4.dp).testTag(SurveyChromeTags.QUESTION_SUBTITLE),
            )
        }
        if (question.required && chrome.requiredMarker == "label") {
            Text(
                text = "Required",
                fontSize = RenderDefaults.surveyCaptionFontSize.sp,
                color = chrome.ink2,
                modifier = Modifier.padding(top = 4.dp).testTag(SurveyChromeTags.REQUIRED_LABEL),
            )
        }
    }
}

/**
 * One choice card: `surface` fill + `stroke`; selected = `selectedStroke` at `selectedStrokeWidth` +
 * `selectedFill` + a trailing check. ≥ 56dp tall, 16dp radius. The caller supplies the click semantics
 * (selectable / toggleable) on [modifier] so each card stays one TalkBack focus stop.
 */
@Composable
fun SurveyOptionCard(
    selected: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val chrome = LocalSurveyChrome.current
    val t = chrome.tokens
    val shape = RoundedCornerShape(RenderDefaults.surveyOptionRadius.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RenderDefaults.surveyOptionMinHeight.dp)
            .testTag(if (selected) SurveyChromeTags.OPTION_SELECTED else SurveyChromeTags.OPTION),
        shape = shape,
        color = if (selected) chrome.selectedFill else chrome.surface,
        contentColor = chrome.ink,
        border = if (selected) BorderStroke(t.selectedStrokeWidth.dp, chrome.selectedStroke)
            else if (t.strokeWidth > 0) BorderStroke(t.strokeWidth.dp, chrome.stroke) else null,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
            Spacer(Modifier.weight(1f))
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = chrome.selectedStroke,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** The gap between choice cards. */
val SurveyOptionSpacing: Arrangement.Vertical
    get() = Arrangement.spacedBy(RenderDefaults.surveyOptionGap.dp)

/** A scale cell (NPS / likert / yes-no): `surface` + `stroke`; selected `selectedFill` + `selectedStroke`. */
fun Modifier.surveyCell(chrome: SurveyChrome, selected: Boolean, radius: Int = 12): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    val t = chrome.tokens
    return this
        .clip(shape)
        .background(if (selected) chrome.selectedFill else chrome.surface)
        .border(
            if (selected) t.selectedStrokeWidth.dp else t.strokeWidth.dp,
            if (selected) chrome.selectedStroke else chrome.stroke,
            shape,
        )
        .testTag(if (selected) SurveyChromeTags.OPTION_SELECTED else SurveyChromeTags.CELL)
}
