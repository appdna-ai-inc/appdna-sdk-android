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

    fun resolve(trialTextColor: String?, savingsTextColor: String?, accent: String, tile: String? = null): Colours {
        fun pick(v: String?) = v?.trim()?.takeIf { it.isNotEmpty() }
        return Colours(pick(trialTextColor) ?: accent, pick(savingsTextColor) ?: defaultSavings(accent, tile))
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
