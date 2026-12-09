package ai.appdna.sdk.paywalls

/**
 * How a plan row splits its price: the same on iOS and in the console preview (shared fixture
 * `dto_parsing/plan_price_lines`). An author writes two prices in one `price_display` with " · " between them
 * ("$44.99/year · $3.75/mo"); the row draws the first large and bold and the rest small underneath.
 */
internal object PlanPriceLines {
    const val SEPARATOR = " · "

    data class Lines(val primary: String, val secondary: String?)

    fun split(priceDisplay: String?): Lines {
        val s = priceDisplay ?: ""
        val i = s.indexOf(SEPARATOR)
        if (i <= 0) return Lines(s.trim(), null)
        val secondary = s.substring(i + SEPARATOR.length).trim()
        return Lines(s.substring(0, i).trim(), secondary.ifEmpty { null })
    }
}

/**
 * The colours of a plan's trial line and savings line (shared fixture `dto_parsing/plan_offer_colours`): the plans
 * section's `trial_text_color` / `savings_text_color`, else the brand accent and green.
 */
internal object PlanOfferColours {
    const val DEFAULT_SAVINGS = "#22C55E"

    data class Colours(val trial: String, val savings: String)

    fun resolve(trialTextColor: String?, savingsTextColor: String?, accent: String): Colours {
        fun pick(v: String?) = v?.trim()?.takeIf { it.isNotEmpty() }
        return Colours(pick(trialTextColor) ?: accent, pick(savingsTextColor) ?: DEFAULT_SAVINGS)
    }
}

/**
 * The fills of a plan CARD (the vertical stack and every layout drawn with the shared card), the same on iOS
 * (`PlanCardTile`) and in the console preview (shared fixture `dto_parsing/plan_card_tile`).
 *
 * - selected: the authored `selected_bg_color`, else the brand accent at 10% over the page;
 * - unselected: the authored `unselected_bg_color`, else WHITE at 10% over the page, which on a white page is the
 *   page itself: the card shows by its 1pt grey border, as on iOS.
 *
 * Over a flat page each default is an opaque hex. With no flat page (a gradient, an image, a video) it is the
 * translucent wash itself, written `#RRGGBB@0.1`, drawn over whatever is beneath.
 */
internal object PlanCardTile {
    const val WASH = 0.1
    /** What an unselected card washes the page with: white, as iOS `PlanCard` does. A constant, not an authorable colour. */
    const val UNSELECTED_WASH_HEX = "#FFFFFF"
    /** iOS `Color.gray` (systemGray) at 30%: the unselected card's border when none is authored. */
    const val UNSELECTED_BORDER_HEX = "#8E8E93"
    const val UNSELECTED_BORDER_ALPHA = 0.3f

    data class Fills(val selected: String, val unselected: String)

    fun fills(selectedBg: String?, unselectedBg: String?, accent: String?, page: String?): Fills {
        fun pick(v: String?) = v?.trim()?.takeIf { it.isNotEmpty() }
        val p = pick(page)
        fun wash(fg: String) = p?.let { compositeRounded(fg, it, WASH) } ?: "${fg.uppercase()}@$WASH"
        return Fills(
            selected = pick(selectedBg) ?: wash(pick(accent) ?: "#6366F1"),
            unselected = pick(unselectedBg) ?: wash(UNSELECTED_WASH_HEX),
        )
    }

    /** The hex a fill is judged as (null for a wash over an unknown backdrop). */
    fun opaqueHex(fill: String): String? = if (fill.contains('@')) null else fill

    fun color(fill: String): androidx.compose.ui.graphics.Color {
        val at = fill.indexOf('@')
        if (at < 0) return ai.appdna.sdk.core.StyleEngine.parseColor(fill)
        return ai.appdna.sdk.core.StyleEngine.parseColor(fill.substring(0, at)).copy(alpha = fill.substring(at + 1).toFloatOrNull() ?: WASH.toFloat())
    }

    /** `fg` over `bg` at `alpha`, each channel ROUNDED as iOS and the console round it. */
    private fun compositeRounded(fg: String, bg: String, alpha: Double): String? {
        fun ch(h: String): IntArray? {
            var x = h.removePrefix("#")
            if (x.length == 3) x = x.map { "$it$it" }.joinToString("")
            if (x.length < 6) return null
            val v = x.substring(0, 6).toLongOrNull(16) ?: return null
            return intArrayOf(((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt(), (v and 0xFF).toInt())
        }
        val f = ch(fg) ?: return null
        val b = ch(bg) ?: return null
        return "#" + (0..2).joinToString("") { i -> "%02X".format(Math.round(f[i] * alpha + b[i] * (1 - alpha)).toInt()) }
    }
}
