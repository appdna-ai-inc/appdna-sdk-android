package ai.appdna.sdk.paywalls

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.em

/**
 * SPEC-569: the line height of paywall text the author sets no line height for, as the console draws it (CSS),
 * not the font's natural line (about 1.17-1.2 x the size). A role is `<element>` or `<element>@<variant>`; an
 * unknown variant falls back to the element. Line height = the role's ratio x the authored size (else its
 * default). The table is the console's (`src/lib/paywall/text-pitch.ts`); shared fixture `paywall_text_pitch`.
 */
object PaywallTextPitch {
    private const val XS = 16.0 / 12.0
    private const val SM = 20.0 / 14.0
    private const val BASE = 1.5
    private const val LG = 28.0 / 18.0
    private const val XL2 = 32.0 / 24.0
    private const val XL3 = 36.0 / 30.0
    private const val INHERIT = 1.5

    /** role -> (default font size, ratio) */
    val TABLE: Map<String, Pair<Double, Double>> = mapOf(
        "header.title" to (28.0 to 1.2),
        "header.subtitle" to (17.0 to 1.3),
        "header.badge" to (12.0 to 1.2),
        "features.title" to (15.0 to INHERIT),
        "features.item" to (14.0 to SM),
        "features.subtitle" to (12.0 to INHERIT),
        "plan.name" to (14.0 to SM),
        "plan.name@grid" to (12.0 to XS),
        "plan.name@pill_selector" to (12.0 to XS),
        "plan.name@tab_groups" to (12.0 to XS),
        "plan.name@single_hero" to (12.0 to XS),
        "plan.name@radio_list" to (16.0 to INHERIT),
        "plan.name@segmented_toggle" to (15.0 to INHERIT),
        "plan.price" to (18.0 to LG),
        "plan.price@radio_list" to (17.0 to INHERIT),
        "plan.price@segmented_toggle" to (20.0 to INHERIT),
        "plan.price@tab_groups" to (24.0 to XL2),
        "plan.price@carousel_cards" to (24.0 to XL2),
        "plan.price@single_hero" to (30.0 to XL3),
        "plan.price@grid" to (14.0 to SM),
        "plan.price@timeline_reveal" to (14.0 to SM),
        "plan.price@accordion" to (14.0 to SM),
        "plan.price@grouped_list" to (14.0 to SM),
        "plan.price@product_as_cta" to (16.0 to BASE),
        "plan.period" to (12.0 to XS),
        "plan.period@segmented_toggle" to (15.0 to INHERIT),
        "plan.period@radio_list" to (13.0 to INHERIT),
        "plan.strikethrough" to (11.0 to INHERIT),
        "plan.trial" to (12.0 to XS),
        "plan.trial@horizontal_scroll" to (10.0 to INHERIT),
        "plan.trial@radio_list" to (13.0 to INHERIT),
        "plan.subtitle" to (10.0 to INHERIT),
        "plan.savings" to (10.0 to INHERIT),
        "plan.feature" to (10.0 to INHERIT),
        "cta.label" to (16.0 to BASE),
        "cta.subtitle" to (12.0 to INHERIT),
        "cta.restore" to (12.0 to XS),
        "cta.consent" to (13.0 to 1.2),
        "cta.extra_button" to (16.0 to INHERIT),
        "cta.footer_note" to (14.0 to INHERIT),
        "legal.text" to (11.0 to 1.25),
        "legal.links" to (10.0 to INHERIT),
        "testimonial.quote" to (14.0 to SM),
        "testimonial.quote@quote" to (16.0 to 1.625),
        "testimonial.quote@minimal" to (12.0 to INHERIT),
        "testimonial.author" to (12.0 to INHERIT),
        "testimonial.role" to (10.0 to INHERIT),
        "guarantee.title" to (15.0 to INHERIT),
        "guarantee.text" to (12.0 to INHERIT),
        "guarantee.text@inline" to (13.0 to INHERIT),
        "countdown.label" to (14.0 to INHERIT),
        "countdown.digits" to (22.0 to INHERIT),
        "timeline.title" to (12.0 to XS),
        "timeline.title@horizontal" to (10.0 to INHERIT),
        "timeline.title@icon_disc" to (16.0 to 1.25),
        "timeline.subtitle@icon_disc" to (14.0 to INHERIT),
        "card.title" to (14.0 to SM),
        "card.body" to (12.0 to XS),
        "faq.title" to (20.0 to INHERIT),
        "faq.question" to (16.0 to INHERIT),
        "faq.answer" to (15.0 to INHERIT),
        "toggle.label" to (14.0 to SM),
        "review.text" to (11.0 to 1.375),
    )

    /** The line height (dp) of an unauthored text in [role] at [fontSize] (null = the role's default); null for no such role. */
    fun lineHeight(role: String, fontSize: Double? = null): Double? {
        val sized = fontSize?.takeIf { it.isFinite() && it > 0 }
        val entry = TABLE[role] ?: TABLE[role.substringBefore('@')] ?: return null
        val ratio = if (role.startsWith("cta.restore") && sized != null) INHERIT else entry.second
        return Math.round((sized ?: entry.first) * ratio * 100.0) / 100.0
    }

    /** The line box is centred on the glyphs, as CSS half-leading centres them. */
    private val CENTRED = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

    /**
     * Only the console's line for [role] at [fontSize] (null = the role's default size), in `em` so it follows the size
     * the text finally draws: merge it UNDER a style whose own line height, if any, should win. An unknown role is an
     * empty style.
     */
    fun style(role: String, fontSize: Double? = null): TextStyle {
        val r = ratio(role, fontSize) ?: return TextStyle()
        return TextStyle(lineHeight = r.em, lineHeightStyle = CENTRED)
    }

    /**
     * [lineHeight] over the size it was taken at: the line as a multiple of the size, so a call site that later draws
     * the same style at another size (`style.copy(fontSize = ...)`, `Text(fontSize = ...)`) keeps the role's ratio.
     */
    fun ratio(role: String, fontSize: Double? = null): Double? {
        val lh = lineHeight(role, fontSize) ?: return null
        val sized = fontSize?.takeIf { it.isFinite() && it > 0 }
        val size = sized ?: (TABLE[role] ?: TABLE[role.substringBefore('@')])?.first ?: return null
        return lh / size
    }

    /**
     * [base] drawn on the console's line for [role] at the size it draws, unless it already carries a line height
     * (an authored `line_height`, which `StyleEngine.applyTextStyle` has set by now, wins). [fontSize] is the AUTHORED
     * size where the role cares whether there is one (`cta.restore`).
     */
    fun pitched(
        base: TextStyle,
        role: String,
        fontSize: Double? = base.fontSize.takeIf { it.isSpecified && it.isSp }?.value?.toDouble(),
    ): TextStyle {
        // An authored line height wins; it is centred in its line as CSS half-leading centres it, so a line tighter
        // than the font's natural one keeps exactly lines x line height (the glyphs may reach past it, as on the console)
        // instead of the font's full ascent above the first line and descent below the last.
        if (base.lineHeight.isSpecified) return if (base.lineHeightStyle == null) base.copy(lineHeightStyle = CENTRED) else base
        return base.merge(this.style(role, fontSize))
    }

    /**
     * For a bare `Text(fontSize = ...)` (which inherits Material's 24sp body line): the local style on the console's
     * line for [role] at [fontSize], the size that Text draws.
     */
    @Composable
    fun local(role: String, fontSize: Double? = null): TextStyle = LocalTextStyle.current.merge(style(role, fontSize))

    /** Holds the text's last layout for [cssLineBox]; a plain holder, so reading it in layout triggers nothing. */
    class LineBoxHolder { var layout: androidx.compose.ui.text.TextLayoutResult? = null }

    /**
     * The CSS line box of a text whose line height is TIGHTER than its font: exactly lines x line height, the glyphs
     * free to reach past it, as the console draws it. Compose keeps the line boxes tight (the line height is centred,
     * `Trim.None`) but then pads the layout above the first line and below the last so the glyphs are not clipped,
     * which drew a two-line 30 sp title at 1.03 4.5 dp taller than the console's 61.8. This reports the line boxes'
     * height and places the text so its first line box starts at the top; with a line at least the font's natural
     * height there is no padding and it changes nothing. One line is left as Compose lays it out (no second line to
     * read the line box from). Pass the holder's setter as the text's `onTextLayout`.
     */
    fun Modifier.cssLineBox(holder: LineBoxHolder): Modifier = this.layout { measurable, constraints ->
        val p = measurable.measure(constraints)
        val l = holder.layout
        if (l == null || l.lineCount < 2) return@layout layout(p.width, p.height) { p.place(0, 0) }
        val last = l.lineCount - 1
        val pitch = (l.lastBaseline - l.firstBaseline) / last
        // a line's baseline below its own (tight) line top, read off the last line, which no top padding reaches
        val ascent = l.lastBaseline - l.getLineTop(last)
        val top = (l.firstBaseline - ascent).coerceAtLeast(0f)
        val h = (pitch * l.lineCount).roundToInt()
        if (top <= 0.5f && kotlin.math.abs(h - p.height) <= 1) return@layout layout(p.width, p.height) { p.place(0, 0) }
        layout(p.width, h) { p.place(0, -top.roundToInt()) }
    }
}
