package ai.appdna.sdk.paywalls

import ai.appdna.sdk.onboarding.OnboardingDarkVariant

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
 * and a `dark` map on any nested object: a text style (`title_style`, `style.elements.title.text_style`), an item, a
 * plan. The dark appearance is a second [PaywallConfig]: the same document with each of those `dark` maps merged over its
 * owner, parsed beside the light one ([PaywallConfig.darkVariant]). [PaywallScreen] draws whichever matches the device.
 *
 * Only an object is a `dark` map; a string or boolean of that name is left alone. A paywall with no `dark` map
 * has no variant and draws in dark appearance exactly as before. iOS does the same merge (`PaywallDarkVariant.swift`);
 * fixtures `dto_parsing/design_system_dark_surfaces` and `dto_parsing/design_system_dark_painted_pages`.
 */
internal object PaywallDarkVariant {
    /** Where a paywall authors what it draws. `dark` is merged anywhere inside these, and nowhere else. */
    private val DRAWN_KEYS = listOf("cta", "sections", "layout", "plans", "background", "dismiss")

    /** The document with every `dark` map inside its drawn parts merged over its owner, or null when it has none. */
    fun overlaid(doc: Map<String, Any>): Map<String, Any>? {
        val merged = OnboardingDarkVariant.Merge()
        // A paywall drawn on the system page first takes a dark entry beside each colour that fails on it (SystemPageDark).
        val base = ai.appdna.sdk.core.SystemPageDark.paywall(doc)
        val out = base.toMutableMap()
        for (key in DRAWN_KEYS) {
            val value = base[key] ?: continue
            merged.walk(value)?.let { out[key] = it }
        }
        return if (merged.changed) out else null
    }
}

/** The config to draw: the dark variant in dark appearance where the paywall has one, else itself. */
internal fun PaywallConfig.resolved(isDark: Boolean): PaywallConfig = if (isDark) darkVariant ?: this else this
