package ai.appdna.sdk.core

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak

/**
 * The opt-in `text_wrap` key, one rule for every surface that reads it: the paywall header (`config.text_wrap`), the
 * onboarding `heading` block, a survey's question titles (`theme.text_wrap`) and an in-app message's title
 * (`content.text_wrap`). `balance` (trimmed, any case) wraps BALANCED (`LineBreak.Heading`): the lines come out close to
 * equal, so a two-line title does not leave one word alone on the second line. Anything else, or nothing, is the greedy
 * default. iOS `TextWrap` / `BalancedWrap` and the console `textWrap` (src/lib/ui/text-wrap.ts) answer the same.
 */
object TextWrap {
    val BALANCED = TextStyle(lineBreak = LineBreak.Heading)

    fun resolve(raw: String?): String = if (raw?.trim()?.lowercase() == "balance") "balance" else "greedy"

    fun isBalanced(raw: String?): Boolean = resolve(raw) == "balance"

    /** The style to merge: [BALANCED] when balanced, nothing otherwise. */
    fun style(raw: String?): TextStyle = if (isBalanced(raw)) BALANCED else TextStyle()
}
