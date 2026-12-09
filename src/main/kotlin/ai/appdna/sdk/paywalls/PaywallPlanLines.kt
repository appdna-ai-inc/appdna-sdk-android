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
