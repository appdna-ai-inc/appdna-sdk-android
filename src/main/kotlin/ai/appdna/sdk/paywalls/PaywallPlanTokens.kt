package ai.appdna.sdk.paywalls

/**
 * Plan-bound paywall text: `{{plan.*}}` tokens filled from the SELECTED plan.
 *
 * A header subtitle, CTA, CTA subline, consent line or legal text can name the plan about to be bought
 * ("First 14 days free, then {{plan.price}} ({{plan.price_per_month}}/month)") and changes with the selection.
 * The paywall's `loc` fills these BEFORE the template engine runs, because the engine would read an unknown
 * `plan` namespace as remote config and print nothing.
 *
 * Tokens: `name`, `price`, `period`, `price_per_month`, `price_per_week`, `trial_days`.
 * 1. Text without a plan token is returned untouched.
 * 2. The months a price covers are read as [PlanSavings] reads them; the per-period figure is written in the drawn
 *    price's own spelling, keeping only the currency beside the number.
 * 3. A value that cannot be known fills empty; a bracket group holding it goes whole; doubled spacing collapses.
 * 4. Unknown `{{plan.x}}` names are left as written.
 *
 * Mirrors iOS `PaywallPlanTokens.swift` and the console's `plan-tokens.ts`; pinned on all three by the shared
 * fixture `dto_parsing/paywall_plan_text_tokens`.
 */
internal object PaywallPlanTokens {
    private val TOKEN = Regex("""\{\{\s*plan\.(name|price|period|price_per_month|price_per_week|trial_days)\s*\}\}""")
    private val CURRENCY_AFTER = Regex("""^\s?(?:\p{Sc}|[A-Z]{2,3}\b|kr\.?|zł|Kč|Ft)""")
    private const val MISSING = ""

    fun hasToken(text: String?): Boolean = text != null && text.contains("{{") && TOKEN.containsMatchIn(text)

    /** The months the plan's drawn price covers, or null. */
    fun months(p: PaywallPlan): Double? {
        val store = p.priceSource == "store"
        val authored = p.price_display.ifBlank { p.price }
        val words = PlanSavings.monthsFromWords(p.period, p.label.ifBlank { p.name }, authored, p.product_id)
        return if (store) (PlanSavings.monthsFromIso(p.resolvedStorePeriod) ?: words)
        else (PlanSavings.monthsFromPriceUnit(authored) ?: words ?: PlanSavings.monthsFromIso(p.resolvedStorePeriod))
    }

    /** The drawn price over [divisor], in its own spelling with only the currency kept. Null when unreadable. */
    fun divide(priceShown: String, amount: Double?, divisor: Double): String? {
        if (divisor <= 0) return null
        val s = PlanPack.shape(priceShown) ?: return null
        val total = if (amount != null && amount.isFinite() && amount > 0) amount else s.value
        if (total <= 0) return null
        val rest = priceShown.substring(s.range.last + 1)
        val keep = CURRENCY_AFTER.find(rest)?.value ?: ""
        return (priceShown.substring(0, s.range.first) + PlanPack.writeLike(s, total / divisor) + keep).trim()
    }

    /** Days in an ISO trial (`P7D`, `P1W`); null for months or years, which are not a fixed number of days. */
    fun trialDays(iso: String?): Int? {
        val m = Regex("""^P(\d+)([DW])$""").find(iso?.trim()?.uppercase() ?: return null) ?: return null
        val n = m.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
        return if (m.groupValues[2] == "W") n * 7 else n
    }

    /** The value one token fills with, or null when it cannot be known. */
    fun value(token: String, plan: PaywallPlan?): String? {
        val p = plan ?: return null
        fun nonBlank(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() }
        return when (token) {
            "name" -> nonBlank(p.displayName)
            "price" -> nonBlank(p.displayPrice)
            "period" -> nonBlank(p.displayPeriod)
            "price_per_month", "price_per_week" -> {
                val m = months(p)?.takeIf { it > 0 } ?: return null
                val amount = if (p.priceSource == "store") p.resolvedStoreAmount
                else PlanSavings.parseAmount(p.price_display.ifBlank { p.price })
                divide(p.displayPrice, amount, if (token == "price_per_month") m else m * (52.0 / 12.0))
            }
            "trial_days" -> p.trial?.duration_days?.takeIf { it > 0 }?.toString()
                ?: trialDays(p.resolvedStoreTrial)?.toString()
            else -> null
        }
    }

    /** [text] with every plan token filled from [plan]; untouched when it carries none. */
    fun fill(text: String, plan: PaywallPlan?): String {
        if (!hasToken(text)) return text
        var anyMissing = false
        var out = TOKEN.replace(text) { m ->
            value(m.groupValues[1], plan) ?: run { anyMissing = true; MISSING }
        }
        if (!anyMissing) return out
        out = out.replace(Regex("""\s*\([^()$MISSING]*$MISSING[^()]*\)"""), "")
            .replace(MISSING, "")
            .replace(Regex("""[ \t]{2,}"""), " ")
            .replace(Regex("""\s+([,.!?;:])"""), "$1")
        return out.trim()
    }
}
