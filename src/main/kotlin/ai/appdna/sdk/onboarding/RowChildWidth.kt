package ai.appdna.sdk.onboarding

/**
 * How a horizontal row lays out ONE child's width, as a string the `row_child_width` shared fixture checks on both
 * platforms. It is the SAME decision `RowBlock` draws from, not a copy: the mode is [RowChildSizing.mode] and
 * [RowChildSizing.yieldsWidth] (the `block_look_row_child_sizing` fixture), and the fixed child's start inset is
 * [startInset]; RowBlock calls those three. What RowBlock adds that this summary does not: an unsized or `auto`
 * child beside a `fill` sibling takes at most an equal share (`weight(1f, fill = false)`), so the fill child keeps
 * a width.
 *
 * - `fixed:<n>` (`@inset:<i>` in a row with no left padding): a px width (`"48px"` or a bare `"48"`) is that width. An
 *   `icon` block fills whatever it is given, so a px icon given no width took the WHOLE row and the text beside it got 0
 *   width: an "icon + text" info row drew as an empty box. iOS lays the same child out at its px width.
 * - `wrap`: an `image` with a px width keeps wrapping its own content (ImageBlock draws a legible leading icon at
 *   32 dp even when 15px is authored, and a 15 dp box would cut it); and any child that hugs its content.
 * - `fraction:<f>`: a `%` width is a fraction, sized by the row's percentage rule (`rowPercentContainer`).
 * - `yield`: a text / heading / rich text child with no width or `auto` measures last, in what its siblings leave.
 * - `fill`: `"fill"`, or unsized (or `auto`, for a block that does not hug) under `row_child_fill`: shares the row
 *   by weight.
 */
internal object RowChildWidth {
    /**
     * The start inset a px-width child gets. 12 dp ONLY when the row has no left padding (the
     * case the original "inset from the left edge" request was about); a padded row already insets it, and the console
     * and iOS place the child at the padding, so Android does too.
     */
    fun startInset(rowPaddingLeft: Double?): Float = if ((rowPaddingLeft ?: 0.0) > 0.0) 0f else 12f

    /** The blocks an `auto` width hugs in RowBlock (`IntrinsicSize.Max`); other `auto` blocks size themselves. */
    private val HUGS = setOf("icon", "text", "heading", "rich_text")

    fun resolve(type: String, elementWidth: String?, rowChildFill: Boolean, rowPaddingLeft: Double? = null): String {
        val mode = RowChildSizing.mode(elementWidth, rowChildFill)
        if (RowChildSizing.yieldsWidth(type, mode)) return "yield"
        return when (mode) {
            "fixed" -> {
                if (type == "image") return "wrap"
                val n = (parseSizeValue(elementWidth) as SizeValue.Px).value
                val inset = startInset(rowPaddingLeft)
                if (inset > 0f) "fixed:${fmt(n)}@inset:${fmt(inset)}" else "fixed:${fmt(n)}"
            }
            "percent" -> "fraction:${fmt((parseSizeValue(elementWidth) as SizeValue.Percent).fraction)}"
            "fill" -> "fill"
            "hug" -> if (rowChildFill && type !in HUGS) "fill" else "wrap"
            else -> "wrap"
        }
    }

    private fun fmt(v: Float): String {
        val r = Math.round(v * 1000.0) / 1000.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }
}
