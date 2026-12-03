package ai.appdna.sdk.paywalls

/**
 * a paywall's dark appearance.
 *
 * The design system writes each dark colour BESIDE the light object it pairs, with the same keys:
 *
 *     cta.style.dark                         { bg_color, text_color }
 *     <section>.config.dark                  { cta_bg_color, cta_text_color, selected_border_color, … }
 *     <section>.config.cta.style.dark        { bg_color, text_color }
 *
 * for every section under `sections` and `layout.sections`. Rather than teach each colour read about a second value,
 * the dark appearance is a second [PaywallConfig]: the same document with each of those `dark` maps merged over its
 * owner, parsed beside the light one ([PaywallConfig.darkVariant]). [PaywallScreen] draws whichever matches the device.
 *
 * Only those three places are merged; `dark` is not reserved anywhere else in a paywall. A paywall with no `dark` map
 * has no variant and draws in dark appearance exactly as before. iOS does the same merge (`PaywallDarkVariant.swift`);
 * fixture `dto_parsing/paywall_dark_variant`.
 */
internal object PaywallDarkVariant {
    /** The document with every `dark` map merged over its owner, or null when it has none. */
    @Suppress("UNCHECKED_CAST")
    fun overlaid(doc: Map<String, Any>): Map<String, Any>? {
        var changed = false
        val out = doc.toMutableMap()
        (out["cta"] as? Map<String, Any>)?.let { cta ->
            (cta["style"] as? Map<String, Any>)?.let(::merge)?.let { style ->
                out["cta"] = cta + ("style" to style)
                changed = true
            }
        }
        (out["sections"] as? List<Any?>)?.let(::mergeSections)?.let { out["sections"] = it; changed = true }
        (out["layout"] as? Map<String, Any>)?.let { layout ->
            (layout["sections"] as? List<Any?>)?.let(::mergeSections)?.let { sections ->
                out["layout"] = layout + ("sections" to sections)
                changed = true
            }
        }
        return if (changed) out else null
    }

    @Suppress("UNCHECKED_CAST")
    private fun mergeSections(sections: List<Any?>): List<Any?>? {
        var changed = false
        val out = sections.map { item ->
            val section = item as? Map<String, Any> ?: return@map item
            var config = section["config"] as? Map<String, Any> ?: return@map item
            var touched = false
            merge(config)?.let { config = it; touched = true }
            (config["cta"] as? Map<String, Any>)?.let { cta ->
                (cta["style"] as? Map<String, Any>)?.let(::merge)?.let { style ->
                    config = config + ("cta" to (cta + ("style" to style)))
                    touched = true
                }
            }
            if (!touched) return@map item
            changed = true
            section + ("config" to config)
        }
        return if (changed) out else null
    }

    /** [obj] with its `dark` map's set keys written over it (null or "" means "use the light one"); null without one. */
    @Suppress("UNCHECKED_CAST")
    private fun merge(obj: Map<String, Any>): Map<String, Any>? {
        val dark = obj["dark"] as? Map<String, Any?> ?: return null
        val out = obj.toMutableMap()
        out.remove("dark")
        for ((k, v) in dark) {
            if (v == null || (v is String && v.isEmpty())) continue
            out[k] = v
        }
        return out
    }
}

/** The config to draw: the dark variant in dark appearance where the paywall has one, else itself. */
internal fun PaywallConfig.resolved(isDark: Boolean): PaywallConfig = if (isDark) darkVariant ?: this else this
