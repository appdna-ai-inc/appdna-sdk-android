package ai.appdna.sdk.paywalls

/**
 * a paywall's dark appearance.
 *
 * The design system writes each dark colour BESIDE the light object it pairs, with the same keys:
 *
 *     cta.style.dark                         { bg_color, text_color }
 *     <section>.config.dark                  { cta_bg_color, cta_text_color, selected_border_color, … }
 *     <section>.config.cta.style.dark        { bg_color, text_color }
 *     layout.dark                            { background }   (the dark page of a self-painted paywall)
 *
 * for every section under `sections` and `layout.sections`. Rather than teach each colour read about a second value,
 * the dark appearance is a second [PaywallConfig]: the same document with each of those `dark` maps merged over its
 * owner, parsed beside the light one ([PaywallConfig.darkVariant]). [PaywallScreen] draws whichever matches the device.
 *
 * Only those four places are merged; `dark` is not reserved anywhere else in a paywall. A paywall with no `dark` map
 * has no variant and draws in dark appearance exactly as before. iOS does the same merge (`PaywallDarkVariant.swift`);
 * fixtures `dto_parsing/design_system_dark_surfaces` and `dto_parsing/design_system_dark_painted_pages`.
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
        (out["layout"] as? Map<String, Any>)?.let { layout0 ->
            var layout = layout0
            var touched = false
            // `layout.dark` is the page's own dark half (`background`: the dark page colour).
            merge(layout)?.let { layout = it; touched = true }
            (layout["sections"] as? List<Any?>)?.let(::mergeSections)?.let { sections ->
                layout = layout + ("sections" to sections)
                touched = true
            }
            if (touched) {
                out["layout"] = layout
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
