package ai.appdna.sdk.paywalls

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * #2431 — a paywall plan that is a PACK (a consumable or add-on: "15 boosts"), not a subscription.
 *
 * Mirrors iOS `PlanPack.swift` and the console's `plan-pack.ts`; pinned on all three by the shared fixture
 * `billing/plan_pack_per_unit`.
 *
 * 1. `quantity` (a whole number >= 1) turns on the quantity-led look in the plan card.
 * 2. The PER-UNIT price is derived from the price the paywall DRAWS, in that price's own currency and spelling: the
 *    store's numeric amount (or the drawn string's own number) over `quantity`, written back into the drawn string
 *    with its decimal mark, grouping and fraction digits ("4,49 €" / 3 → "1,50 €"). An authored
 *    `per_unit_price_display` is used ONLY when the drawn price is itself authored: a store price beside an authored
 *    per-unit figure would mix two currencies. Nothing for quantity 1.
 * 3. A CTA text may carry `{price}` (single braces; `{{price}}` is a different, older variable and is left alone),
 *    filled with the selected plan's drawn price.
 */
object PlanPack {
    const val DEFAULT_PER_UNIT_FORMAT = "{price} each"
    private val TOKEN = Regex("""(?<!\{)\{price\}(?!\})""")
    private val NUMBER = Regex("\\d(?:[\\d.,'   ]*\\d)?")
    private val SPACE_CHARS = setOf('\'', ' ', ' ', ' ')

    fun quantity(raw: Double?): Int? {
        if (raw == null || raw.isNaN() || raw.isInfinite() || raw < 1 || floor(raw) != raw || raw > 1_000_000) return null
        return raw.toInt()
    }

    fun hasToken(text: String?): Boolean = text != null && TOKEN.containsMatchIn(text)

    data class NumberShape(val range: IntRange, val decimal: Char?, val group: Char?, val fraction: Int, val value: Double)

    /** Where the number sits in a price string and how it is written (the same reading as `PlanSavings.parseAmount`). */
    fun shape(text: String): NumberShape? {
        val m = NUMBER.find(text) ?: return null
        val raw = m.value
        val t = raw.filterNot { it in SPACE_CHARS }
        val lastDot = t.lastIndexOf('.')
        val lastComma = t.lastIndexOf(',')
        var decimal: Char? = null
        var group: Char? = null
        if (lastDot >= 0 && lastComma >= 0) {
            decimal = if (lastDot > lastComma) '.' else ','
            group = if (decimal == '.') ',' else '.'
        } else if (lastDot >= 0 || lastComma >= 0) {
            val idx = maxOf(lastDot, lastComma)
            val sep = t[idx]
            val count = t.count { it == sep }
            val after = t.length - idx - 1
            if (count == 1 && after != 3) decimal = sep else group = sep
        }
        if (group == null) raw.firstOrNull { it in SPACE_CHARS }?.let { group = it }
        var numeric = t
        var fraction = 0
        if (decimal != null) {
            val di = numeric.lastIndexOf(decimal)
            fraction = numeric.length - di - 1
            numeric = numeric.substring(0, di).filterNot { it == '.' || it == ',' } + "." + numeric.substring(di + 1)
        } else {
            numeric = numeric.filterNot { it == '.' || it == ',' }
        }
        val value = numeric.toDoubleOrNull() ?: return null
        return NumberShape(m.range, decimal, group, fraction, value)
    }

    private fun writeLike(s: NumberShape, value: Double): String {
        val factor = 10.0.pow(s.fraction)
        val units = (value * factor + 1e-9).roundToLong()
        val intPart = (units / factor.toLong()).toString()
        val frac = if (s.fraction > 0) (units % factor.toLong()).toString().padStart(s.fraction, '0') else null
        val grouped = s.group?.let { g ->
            if (intPart.length <= 3) intPart
            else intPart.reversed().chunked(3).joinToString(g.toString()).reversed()
        } ?: intPart
        return if (frac != null) grouped + (s.decimal ?: '.') + frac else grouped
    }

    /** The drawn price over [quantity], in the drawn price's own currency and spelling. Null when unreadable. */
    fun deriveUnitPrice(priceShown: String, amount: Double?, quantity: Int): String? {
        if (quantity <= 0) return null
        val s = shape(priceShown) ?: return null
        val total = if (amount != null && !amount.isNaN() && !amount.isInfinite() && amount > 0) amount else s.value
        if (total <= 0) return null
        return priceShown.replaceRange(s.range, writeLike(s, total / quantity))
    }

    /** The per-unit price to draw, or null to draw nothing. */
    fun perUnitPrice(priceShown: String, priceSource: String, storeAmount: Double?, quantity: Int?, authored: String?): String? {
        val a = authored?.trim()?.takeIf { it.isNotEmpty() }
        if (priceSource == "store") {
            if (quantity == null || quantity < 2) return null
            return deriveUnitPrice(priceShown, storeAmount, quantity)
        }
        if (a != null) return a
        if (quantity == null || quantity < 2) return null
        return deriveUnitPrice(priceShown, null, quantity)
    }

    /** [format] with `{price}` filled (default "{price} each"); a format without the token follows the price. */
    fun perUnitLine(perUnit: String?, format: String?): String? {
        perUnit ?: return null
        val f = format?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_PER_UNIT_FORMAT
        return if (hasToken(f)) TOKEN.replace(f) { perUnit } else "$perUnit $f"
    }

    /** A CTA text with `{price}` filled by the selected plan's drawn price; with no price the token and its spacing go. */
    fun fillCtaPrice(text: String, price: String?): String {
        if (!hasToken(text)) return text
        val p = price?.trim()?.takeIf { it.isNotEmpty() }
        if (p != null) return TOKEN.replace(text) { p }
        return TOKEN.replace(text, "")
            .replace(Regex("\\s{2,}"), " ")
            .replace(Regex("\\s+([,.!?])"), "$1")
            .replace(Regex("(?i)\\s*(for|—|-|·)\\s*$"), "")
            .trim()
    }
}
