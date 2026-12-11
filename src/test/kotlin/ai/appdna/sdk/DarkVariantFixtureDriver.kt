package ai.appdna.sdk

import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.paywalls.PaywallConfig
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.resolved
import org.json.JSONArray
import org.json.JSONObject

/**
 * `resolve_dark_variant` (fixture `dto_parsing/design_system_dark_surfaces`) — the dark appearance of a
 * paywall and of an onboarding flow, through the REAL parsers and the REAL appearance resolution:
 *
 *   paywall:         `PaywallConfigParser.parseSinglePaywall` → `resolved(isDark)` (what `PaywallScreen` draws) → the
 *                    button and plan-card colours, each CTA's style object read before its flat field.
 *   onboarding_flow: `OnboardingConfigParser.parseSingleFlow` → `settings.progressColors(isDark)` (the progress bar).
 */
internal object DarkVariantFixtureDriver {
    fun run(action: JSONObject): List<Any?> {
        val cases = action.optJSONArray("cases") ?: throw AssertionError("resolve_dark_variant needs action.cases")
        return (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            when (c.optString("surface")) {
                "paywall" -> {
                    val doc = c.optJSONObject("config")?.asMap() ?: throw AssertionError("case $name without config")
                    val config = PaywallConfigParser.parseSinglePaywall("fixture", doc)
                        ?: throw AssertionError("[resolve_dark_variant] case $name: the paywall did not parse")
                    mapOf("light" to paywallColours(config.resolved(isDark = false)), "dark" to paywallColours(config.resolved(isDark = true)))
                }
                "onboarding_flow" -> {
                    val settings = c.optJSONObject("settings")?.asMap() ?: throw AssertionError("case $name without settings")
                    val flow = OnboardingConfigParser.parseSingleFlow(
                        "fixture",
                        mapOf("id" to "fixture", "steps" to listOf(mapOf("id" to "s1", "type" to "info", "config" to emptyMap<String, Any>())), "settings" to settings),
                    ) ?: throw AssertionError("[resolve_dark_variant] case $name: the flow did not parse")
                    fun colours(isDark: Boolean): Map<String, Any?> {
                        val (fill, track) = flow.settings.progressColors(isDark)
                        return mapOf("progress_color" to fill, "progress_track_color" to track)
                    }
                    mapOf("light" to colours(false), "dark" to colours(true))
                }
                else -> throw AssertionError("[resolve_dark_variant] case $name: unknown surface")
            }
        }
    }

    private fun paywallColours(p: PaywallConfig): Map<String, Any> {
        val out = linkedMapOf<String, Any>()
        fun put(key: String, value: String?) { if (!value.isNullOrEmpty()) out[key] = value }
        fun styled(style: Any?, key: String) = ((style as? Map<*, *>)?.get(key) as? String)?.takeIf { it.isNotEmpty() }
        put("root.bg_color", styled(p.cta?.style, "bg_color") ?: p.cta?.bg_color)
        put("root.text_color", styled(p.cta?.style, "text_color") ?: p.cta?.text_color)
        for (s in p.sections) {
            val id = s.id ?: s.type
            val d = s.data
            put("$id.cta_bg_color", d?.cta_bg_color)
            put("$id.cta_text_color", d?.cta_text_color)
            put("$id.cta.bg_color", styled(d?.cta?.style, "bg_color") ?: d?.cta?.bg_color)
            put("$id.cta.text_color", styled(d?.cta?.style, "text_color") ?: d?.cta?.text_color)
            put("$id.selected_border_color", d?.selected_border_color)
            put("$id.unselected_border_color", d?.unselected_border_color)
        }
        return out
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
