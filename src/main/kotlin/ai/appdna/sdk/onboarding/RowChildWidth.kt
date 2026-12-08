package ai.appdna.sdk.onboarding

/**
 * How a horizontal row lays out ONE child's width (#3147). The one decision `RowBlock` draws from, and what the
 * `row_child_width` shared fixture checks on both platforms.
 *
 * - `fixed:<n>`: a `px` width is that width. An `icon` block fills whatever it is given (IconBlock is
 *   `fillMaxWidth`), so a `px` icon given no width took the WHOLE row, and the text beside it got 0 width: the generated
 *   "icon + text" info rows and plan summaries drew as empty boxes (G11 run 4, 8 Dec 2026). iOS lays the same child
 *   out at its `px` width (`applyRelativeSizing` frames it).
 * - `wrap`: an `image` with a `px` width keeps wrapping its own content. ImageBlock draws a legible leading icon
 *   at 32 dp even when 15px is authored, and a 15 dp box would cut it.
 * - `fraction:<f>`: a `%` width is a fraction, sized by the row's percentage rule (#2750 `rowPercentContainer`).
 * - `yield`: a text / heading / rich text child with no width measures last, in what its siblings leave.
 * - `fill`: `row_child_fill` (the default) shares the row by weight.
 * - `wrap`: anything else hugs its content.
 */
internal object RowChildWidth {
    /**
     * #3150 (owner, 8 Dec 2026): the start inset a px-width child gets. 12 dp ONLY when the row has no left padding (the
     * case the original "inset from the left edge" request was about); a padded row already insets it, and the console
     * and iOS place the child at the padding, so Android does too.
     */
    fun startInset(rowPaddingLeft: Double?): Float = if ((rowPaddingLeft ?: 0.0) > 0.0) 0f else 12f

    fun resolve(type: String, elementWidth: String?, rowChildFill: Boolean, rowPaddingLeft: Double? = null): String {
        val w = elementWidth?.trim()?.lowercase()
        if (w != null && w.endsWith("px")) {
            val n = w.dropLast(2).trim().toFloatOrNull()
            if (n != null && n > 0f) {
                if (type == "image") return "wrap"
                val inset = startInset(rowPaddingLeft)
                return if (inset > 0f) "fixed:${fmt(n)}@inset:${fmt(inset)}" else "fixed:${fmt(n)}"
            }
        }
        if (w != null && w.endsWith("%")) {
            val f = w.dropLast(1).trim().toFloatOrNull()
            if (f != null) return "fraction:${fmt(f / 100f)}"
        }
        if (!rowChildFill && (w == null || w == "auto") && type in setOf("text", "heading", "rich_text")) return "yield"
        return if (rowChildFill) "fill" else "wrap"
    }

    private fun fmt(v: Float): String {
        val r = Math.round(v * 1000.0) / 1000.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }
}
