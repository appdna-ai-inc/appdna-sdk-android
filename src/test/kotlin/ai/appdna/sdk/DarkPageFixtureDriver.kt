package ai.appdna.sdk

import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.OnboardingFlowConfig
import ai.appdna.sdk.onboarding.resolved
import ai.appdna.sdk.paywalls.PaywallConfig
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.resolved
import org.json.JSONArray
import org.json.JSONObject

/**
 * `resolve_dark_page` (fixture `dto_parsing/design_system_dark_painted_pages`) — a self-painted page in dark
 * appearance, through the REAL parsers and the REAL appearance resolution:
 *
 *   paywall:         `PaywallConfigParser.parseSinglePaywall` (now merging `layout.dark` over `layout`) →
 *                    `resolved(isDark)` (what `PaywallScreen` draws) → the page background it paints
 *                    (`background ?: layout.background`), the CTA style and each section's parsed colour fields.
 *   onboarding_flow: `OnboardingConfigParser.parseSingleFlow` (the flow and its dark variant) → `resolved(isDark)`
 *                    (what `OnboardingActivity` hands `OnboardingFlowHost`) → the first step's parsed background (its
 *                    own, else the flow's), the progress colours and the parsed block colour fields.
 */
internal object DarkPageFixtureDriver {
    fun run(action: JSONObject): List<Any?> {
        val cases = action.optJSONArray("cases") ?: throw AssertionError("resolve_dark_page needs action.cases")
        return (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val reads = c.optJSONArray("read")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            val doc = c.optJSONObject("config")?.asMap() ?: throw AssertionError("case $name without config")
            when (c.optString("surface")) {
                "paywall" -> {
                    val config = PaywallConfigParser.parseSinglePaywall("fixture", doc)
                        ?: throw AssertionError("[resolve_dark_page] case $name: the paywall did not parse")
                    fun all(isDark: Boolean): Map<String, Any?> {
                        val p = config.resolved(isDark)
                        return reads.associateWith { paywallRead(p, name, it) }
                    }
                    mapOf("light" to all(false), "dark" to all(true))
                }
                "onboarding_flow" -> {
                    val flow = OnboardingConfigParser.parseSingleFlow("fixture", doc)
                        ?: throw AssertionError("[resolve_dark_page] case $name: the flow did not parse")
                    fun all(isDark: Boolean): Map<String, Any?> {
                        val p = flow.resolved(isDark)
                        return reads.associateWith { flowRead(p, isDark, name, it) }
                    }
                    mapOf("light" to all(false), "dark" to all(true))
                }
                else -> throw AssertionError("[resolve_dark_page] case $name: unknown surface")
            }
        }
    }

    private fun paywallRead(p: PaywallConfig, name: String, key: String): Any? {
        if (key == "page_background") {
            val bg = p.background ?: p.layout?.background
            return bg?.color?.takeIf { it.isNotEmpty() } ?: bg?.value
        }
        val (owner, k) = key.split(".", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        fun styled(style: Any?, key: String) = ((style as? Map<*, *>)?.get(key) as? String)?.takeIf { it.isNotEmpty() }
        // System page in dark: the first root plan's own colour.
        if (owner == "plan0") return when (k) {
            "price_color" -> p.plans?.firstOrNull()?.price_color
            else -> throw AssertionError("[resolve_dark_page] case $name: the driver cannot read $key")
        }
        if (owner == "root") return when (k) {
            "bg_color" -> styled(p.cta?.style, "bg_color") ?: p.cta?.bg_color
            "text_color" -> styled(p.cta?.style, "text_color") ?: p.cta?.text_color
            else -> throw AssertionError("[resolve_dark_page] case $name: the driver cannot read $key")
        }
        val section = p.sections.firstOrNull { (it.id ?: it.type) == owner } ?: return null
        val d = section.data ?: return null
        return when (k) {
            "title_style.color" -> d.title_style?.color
            "subtitle_style.color" -> d.subtitle_style?.color
            "style.title.color" -> section.style?.elements?.get("title")?.text_style?.color
            "cta_bg_color" -> d.cta_bg_color
            "cta_text_color" -> d.cta_text_color
            "item_subtitle_color" -> d.item_subtitle_color
            "icon_color" -> d.icon_color
            "selected_text_color" -> d.selected_text_color
            else -> throw AssertionError("[resolve_dark_page] case $name: the driver cannot read $key")
        }
    }

    private fun flowRead(p: OnboardingFlowConfig, isDark: Boolean, name: String, key: String): Any? {
        when (key) {
            "step_background" -> return p.steps.firstOrNull()?.config?.background?.color
            "progress_color" -> return p.settings.progressColors(isDark).first
            "progress_track_color" -> return p.settings.progressColors(isDark).second
        }
        val parts = key.split(".")
        val block = p.steps.firstOrNull()?.config?.content_blocks?.firstOrNull { it.id == parts[0] } ?: return null
        return when (val path = parts.drop(1).joinToString(".")) {
            "style.color" -> block.style?.color
            "block_style.background_color" -> block.block_style?.background_color
            // a button block's own fill, label and radius (the design system's button targets)
            "bg_color" -> block.bg_color
            "text_color" -> block.text_color
            "button_corner_radius" -> block.button_corner_radius?.toInt()
            else -> if (parts.size == 4 && parts[1] == "field_options" && parts[3] == "bg_color") {
                block.field_options?.getOrNull(parts[2].toInt())?.bg_color
            } else if (parts.size == 4 && parts[1] == "children" && parts[3] in setOf("bg_color", "text_color")) {
                // a multi-buttons child button's own fill and label
                val child = (block.children ?: block.stack_children)?.getOrNull(parts[2].toInt())
                if (parts[3] == "bg_color") child?.bg_color else child?.text_color
            } else {
                throw AssertionError("[resolve_dark_page] case $name: the driver cannot read $path")
            }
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
