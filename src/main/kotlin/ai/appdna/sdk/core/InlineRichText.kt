package ai.appdna.sdk.core

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

/**
 * Inline rich text in a paywall, message or survey string: the same markup the `rich_text` block draws
 * (`MarkdownInline`) — `**bold**`, `*italic*`, `++underline++`, `~~strike~~`, `[word](color:HEX)` for a run
 * in its own colour and `[label](https://…)` for a tappable link. Mirror of iOS `InlineRichText`, pinned by
 * the shared `inline_rich_text` fixture.
 *
 * Only a string that CONTAINS such markup goes through the parser, so every existing title, body or question
 * — whatever stray `*`, `_` or brackets it holds — draws exactly as before.
 */
object InlineRichText {
    private val TRIGGERS = listOf(
        Regex("""\[[^\]\n]+\]\(color:(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})\)""", RegexOption.IGNORE_CASE),
        Regex("""\[[^\]\n]+\]\((?:https?://|mailto:|tel:)[^)\s]+\)""", RegexOption.IGNORE_CASE),
        Regex("""\*\*[^\s*](?:[^*\n]*[^\s*])?\*\*"""),
        Regex("""(?<![*\w])\*[^\s*](?:[^*\n]*[^\s*])?\*(?![*\w])"""),
        Regex("""\+\+[^\s+](?:[^+\n]*[^\s+])?\+\+"""),
        Regex("""~~[^\s~](?:[^~\n]*[^\s~])?~~"""),
    )

    /** Whether the string carries inline markup the renderer draws (and so goes through the parser). */
    fun has(text: String): Boolean = TRIGGERS.any { it.containsMatchIn(text) }

    /** The brand accent, else indigo — the same default a heading's links take. */
    val defaultLinkColor: Color
        get() = StyleEngine.parseColor(ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")

    /** The string as drawn: parsed when it carries markup, verbatim otherwise. */
    fun annotated(text: String, linkColor: Color = defaultLinkColor, linkUnderline: Boolean = true): AnnotatedString =
        if (has(text)) ai.appdna.sdk.onboarding.parseMarkdownToAnnotatedString(text, TextStyle.Default, linkColor, linkUnderline = linkUnderline)
        else AnnotatedString(text)

    /** The plain characters a reader sees (markers removed). */
    fun plain(text: String): String = annotated(text).text
}

/**
 * Material `Text` for a string that may carry inline rich text. With no markup it is exactly `Text(text)`;
 * with markup its runs draw their own weight / colour / underline, and a link run opens through the URL
 * allowlist when tapped.
 */
@Composable
fun RichText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
    linkColor: Color = InlineRichText.defaultLinkColor,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    if (!InlineRichText.has(text)) {
        Text(text = text, modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
            fontWeight = fontWeight, fontFamily = fontFamily, lineHeight = lineHeight, textAlign = textAlign,
            overflow = overflow, maxLines = maxLines, style = style, onTextLayout = onTextLayout)
        return
    }
    val annotated = remember(text, linkColor) { InlineRichText.annotated(text, linkColor) }
    val hasLinks = annotated.getStringAnnotations(tag = "URL", start = 0, end = annotated.length).isNotEmpty()
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val context = LocalContext.current
    val tap = if (!hasLinks) Modifier else Modifier.pointerInput(annotated) {
        detectTapGestures { pos ->
            val offset = layout?.getOffsetForPosition(pos) ?: return@detectTapGestures
            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                ?.let { URLSafety.open(context, it.item) }
        }
    }
    Text(text = annotated, modifier = modifier.then(tap), color = color, fontSize = fontSize, fontStyle = fontStyle,
        fontWeight = fontWeight, fontFamily = fontFamily, lineHeight = lineHeight, textAlign = textAlign,
        overflow = overflow, maxLines = maxLines, style = style, onTextLayout = { layout = it; onTextLayout(it) })
}
