package ai.appdna.sdk

import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PromoFieldStyle
import ai.appdna.sdk.paywalls.resolved
import org.json.JSONArray
import org.json.JSONObject

/**
 * `resolve_promo_field` (fixture `dto_parsing/paywall_promo_field_style`) — the paywall promo-code field's look:
 * `PaywallConfigParser.parseSinglePaywall` → `resolved(isDark)` (what `PaywallScreen` draws) → the `promo_input`
 * section → `PromoFieldStyle.resolve` (what `PaywallPromoInputSection` draws).
 */
internal object PromoFieldFixtureDriver {
    fun run(action: JSONObject): List<Any?> {
        val cases = action.optJSONArray("cases") ?: throw AssertionError("resolve_promo_field needs action.cases")
        return (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val doc = c.optJSONObject("config")?.asMap() ?: throw AssertionError("case $name without config")
            val config = PaywallConfigParser.parseSinglePaywall("fixture", doc)
                ?: throw AssertionError("[resolve_promo_field] case $name: the paywall did not parse")
            fun style(isDark: Boolean): Map<String, Any?> {
                val section = config.resolved(isDark).sections.firstOrNull { it.type == "promo_input" }
                    ?: throw AssertionError("[resolve_promo_field] case $name: no promo_input section")
                val s = PromoFieldStyle.resolve(section.data, brandAccent = null)
                return mapOf(
                    "fill" to s.fill, "ink" to s.ink, "placeholder" to s.placeholder, "border" to s.border,
                    "border_width" to s.borderWidth.toDouble(), "radius" to s.radius.toDouble(),
                    "button_fill" to s.buttonFill, "button_ink" to s.buttonInk,
                    "input_font_size" to s.inputFontSize?.toDouble(), "button_font_size" to s.buttonFontSize?.toDouble(),
                    "button_font_weight" to s.buttonFontWeight,
                )
            }
            mapOf("light" to style(false), "dark" to style(true))
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun JSONObject.asMap(): Map<String, Any> = keys().asSequence().mapNotNull { k ->
        when (val v = get(k)) {
            JSONObject.NULL -> null
            is JSONObject -> k to v.asMap()
            is JSONArray -> k to v.asList()
            else -> k to v
        }
    }.toMap()

    private fun JSONArray.asList(): List<Any> = (0 until length()).mapNotNull {
        when (val v = get(it)) {
            JSONObject.NULL -> null
            is JSONObject -> v.asMap()
            is JSONArray -> v.asList()
            else -> v
        }
    }
}
