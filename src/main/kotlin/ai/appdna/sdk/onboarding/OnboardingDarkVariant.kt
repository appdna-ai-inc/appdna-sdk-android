package ai.appdna.sdk.onboarding

/**
 * an onboarding flow's dark appearance.
 *
 * The design system writes each dark colour BESIDE the object it pairs, under a `dark` key with the same keys as the
 * light object: `settings.dark` (progress colours, `background`), a step's `layout.dark` (`background`), and a `dark`
 * map on any block object, nested object or array item (`style.dark`, `block_style.dark`, `field_style.dark`,
 * `field_options[i].dark`, …).
 *
 * In a flow, unlike a paywall, `dark` is reserved EVERYWHERE: in dark appearance every `dark` map in the document is
 * merged over the object that owns it (a null or empty value means "keep the light one"). The dark appearance is a
 * second [OnboardingFlowConfig] parsed beside the light one ([OnboardingFlowConfig.darkVariant]); the activity draws
 * [resolved] for the device appearance and re-resolves when it changes.
 *
 * A flow with no `dark` map anywhere has no variant and draws in dark appearance exactly as before. iOS does the same
 * merge (`OnboardingDarkVariant.swift`); the console preview's `darkOverlay` too. Shared fixture:
 * `dto_parsing/design_system_dark_painted_pages`.
 */
internal object OnboardingDarkVariant {
    /** The document with every `dark` map merged over its owner, or null when it has none. */
    @Suppress("UNCHECKED_CAST")
    fun overlaid(doc: Map<String, Any>): Map<String, Any>? {
        val merged = Merge()
        // A step drawn on the system page first takes a dark entry beside each colour that fails on it (SystemPageDark).
        val out = merged.walk(ai.appdna.sdk.core.SystemPageDark.flow(doc)) as Map<String, Any>
        return if (merged.changed) out else null
    }

    /** The merge itself, for a whole document or a part of one; [changed] = some `dark` map was merged. */
    class Merge {
        var changed = false
            private set

        @Suppress("UNCHECKED_CAST")
        fun walk(value: Any?): Any? {
            if (value is List<*>) return value.map { walk(it) }
            if (value !is Map<*, *>) return value
            val obj = LinkedHashMap<String, Any?>()
            for ((k, v) in value) obj[k as String] = v
            val dark = obj["dark"] as? Map<String, Any?>
            if (dark != null) {
                obj.remove("dark")
                changed = true
                for ((k, v) in dark) {
                    if (v == null || (v is String && v.isEmpty())) continue
                    obj[k] = v
                }
            }
            val out = LinkedHashMap<String, Any?>(obj.size)
            for ((k, v) in obj) out[k] = walk(v)
            return out
        }
    }
}

/** The flow to draw: the dark variant in dark appearance where the flow has one, else itself. */
internal fun OnboardingFlowConfig.resolved(isDark: Boolean): OnboardingFlowConfig = if (isDark) darkVariant ?: this else this
