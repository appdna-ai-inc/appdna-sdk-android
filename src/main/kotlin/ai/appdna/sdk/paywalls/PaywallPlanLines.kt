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
 * section's `trial_text_color` / `savings_text_color`, else the brand accent for the trial and, for the savings, a
 * green that reads at WCAG AA on [resolve]'s `tile`, the card the line sits on (#2913).
 *
 * The savings ladder: [DEFAULT_SAVINGS] when it reads (every dark tile, so nothing that read before moves); else the
 * accent when it reads; else [DARK_SAVINGS]; when none reads, the one that contrasts most. An unknown tile (a gradient
 * or image page) keeps [DEFAULT_SAVINGS], as the unselected ink assumes a dark page there. iOS and the console same.
 */
internal object PlanOfferColours {
    const val DEFAULT_SAVINGS = "#22C55E"
    const val DARK_SAVINGS = "#166534"

    data class Colours(val trial: String, val savings: String)

    fun resolve(trialTextColor: String?, savingsTextColor: String?, accent: String, tile: String? = null, page: String? = null): Colours {
        fun pick(v: String?) = v?.trim()?.takeIf { it.isNotEmpty() }
        val t = opaqueTile(tile, page)
        return Colours(pick(trialTextColor) ?: defaultTrial(accent, t), pick(savingsTextColor) ?: defaultSavings(accent, t))
    }

    /** A tile as it is seen: `#RRGGBBAA` composited over [page], or null (unknown) when the page has no flat colour. */
    fun opaqueTile(tile: String?, page: String?): String? {
        val hex = tile?.trim()?.removePrefix("#") ?: return null
        if (hex.length != 8) return tile
        val v = hex.toLongOrNull(16) ?: return null
        val a = (v and 0xFF).toInt()
        if (a == 255) return "#" + hex.substring(0, 6)
        val p = page?.trim()?.removePrefix("#")?.takeIf { it.length >= 6 }?.substring(0, 6)?.toLongOrNull(16) ?: return null
        fun mix(shift: Int): Int = ((((v shr (shift + 8)) and 0xFF).toInt() * a + ((p shr shift) and 0xFF).toInt() * (255 - a) + 127) / 255)
        return String.format("#%02X%02X%02X", mix(16), mix(8), mix(0))
    }

    /**
     * #2914: the trial line's colour when nobody authored one: the accent when it reads at AA on [tile]; on a light tile
     * (one #111827 reads on) an accent that does not is darkened, every channel scaled by the largest whole percentage
     * that reaches 4.5:1. A dark or unknown tile, or an accent that is not a colour, keeps the accent.
     */
    fun defaultTrial(accent: String, tile: String?): String {
        val t = tile?.trim() ?: return accent
        val r = PaywallTextDefaults.contrastRatio(accent, t) ?: return accent
        if (r >= 4.5 || (PaywallTextDefaults.contrastRatio(PaywallTextDefaults.DARK, t) ?: 0.0) < 4.5) return accent
        var h = accent.trim().removePrefix("#")
        if (h.length == 3) h = h.map { "$it$it" }.joinToString("")
        val v = h.substring(0, 6).toInt(16)
        for (k in 99 downTo 0) {
            fun ch(shift: Int) = (((v shr shift) and 0xFF) * k + 50) / 100
            val hex = String.format("#%02X%02X%02X", ch(16), ch(8), ch(0))
            if ((PaywallTextDefaults.contrastRatio(hex, t) ?: 0.0) >= 4.5) return hex
        }
        return accent
    }

    /** The savings line's colour when nobody authored one, read off [tile]. */
    fun defaultSavings(accent: String, tile: String?): String {
        val t = tile?.trim()?.takeIf { it.isNotEmpty() } ?: return DEFAULT_SAVINGS
        if (PaywallTextDefaults.contrastRatio(DEFAULT_SAVINGS, t) == null) return DEFAULT_SAVINGS
        var best = DEFAULT_SAVINGS
        var bestRatio = -1.0
        for (c in listOf(DEFAULT_SAVINGS, accent, DARK_SAVINGS)) {
            val r = PaywallTextDefaults.contrastRatio(c, t) ?: continue
            if (r >= 4.5) return c
            if (r > bestRatio) { best = c; bestRatio = r }
        }
        return best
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
