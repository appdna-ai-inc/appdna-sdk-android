package ai.appdna.sdk.paywalls

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Paywall variant looks: one resolver per look, the same rules as iOS `PaywallVariantLooks` and the console's
 * `paywall-variant-looks.ts`, pinned by the shared fixture `dto_parsing/paywall_variant_looks`. Absent or unknown
 * values keep today's look.
 */
object PaywallVariantLooks {
    data class NavTitle(val text: String, val colorHex: String?, val fontSize: Float, val fontWeight: Int)

    const val DEFAULT_STAR_HEX = "#FBBF24"
    /** The avatar's side in a leading-avatar testimonial, dp. */
    const val TESTIMONIAL_AVATAR_DP = 40
    const val NAV_TITLE_TAG = "appdna_paywall_nav_title"
    const val PRICE_FIRST_ROW_TAG = "appdna_paywall_grouped_row_price_first"
    const val CHECK_INDICATOR_TAG = "appdna_paywall_grouped_row_check"
    const val AVATAR_LEADING_TAG = "appdna_paywall_testimonial_avatar_leading"
    const val STARS_TAG = "appdna_paywall_rating_stars"

    private val HEX = Regex("^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
    private val WEIGHTS = mapOf("regular" to 400, "normal" to 400, "medium" to 500, "semibold" to 600, "bold" to 700, "heavy" to 800)

    private fun num(v: Any?): Double? = when (v) {
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    fun navTitle(raw: Map<String, Any?>?): NavTitle? {
        val text = (raw?.get("text") as? String)?.trim().orEmpty()
        if (text.isEmpty()) return null
        val c = (raw?.get("color") as? String)?.trim().orEmpty()
        val size = num(raw?.get("font_size"))?.let { min(34.0, max(10.0, it)) } ?: 17.0
        val rw = raw?.get("font_weight")
        val w = num(rw)?.let { min(900, max(100, (it / 100).roundToInt() * 100)) }
            ?: (rw as? String)?.trim()?.lowercase()?.let { WEIGHTS[it] }
            ?: 600
        return NavTitle(text, if (HEX.matches(c)) c.uppercase() else null, size.toFloat(), w)
    }

    /**
     * The room the body leaves at its top for a nav-row title: the close control's row ([PaywallCloseGeometry]: its
     * top inset plus its box), 8 under it, less the page padding the body already has. iOS / console the same.
     */
    fun navTitleReserve(dismiss: PaywallDismiss?, layoutPadding: Double): Double {
        val g = PaywallCloseGeometry.of(dismiss)
        return max(0.0, g.top + g.box + 8 - layoutPadding)
    }

    /** A `grouped_list` row: (price first, check) or today's (standard, radio). */
    fun planRow(rowStyle: String?, indicator: String?): Pair<Boolean, Boolean> =
        (rowStyle?.trim()?.lowercase() == "price_first") to (indicator?.trim()?.lowercase() == "check")

    /** The `app_rating` look: the stars' colour and whether the caption sits below them. */
    fun rating(starColor: String?, captionPosition: String?): Pair<String, Boolean> {
        val c = starColor?.trim().orEmpty()
        return (if (HEX.matches(c)) c.uppercase() else DEFAULT_STAR_HEX) to (captionPosition?.trim()?.lowercase() == "below")
    }

    /** A testimonial with the avatar left of a left-aligned quote. */
    fun testimonialAvatarLeading(layout: String?): Boolean = layout?.trim()?.lowercase() == "avatar_leading"
}
