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
