package ai.appdna.sdk.paywalls

/**
 * The colour a bottom-sheet or card paywall's sheet is filled with: the band above the content (where the grab handle
 * sits) and anything the content does not cover. It matches the console preview's sheet fill.
 *
 * In order:
 * 1. `color`, when set (the legacy key; a paywall that carries it draws exactly as it always did);
 * 2. `value`, when the background is a colour (`type` unset or `color`) and `value` is a `#RRGGBB` / `#RRGGBBAA` hex,
 *    the shape the console editor and the generator write (`{ "type": "color", "value": "#0B1026" }`);
 * 3. for a gradient, its first stop's colour (`gradient.stops`, else the legacy `colors` list);
 * 4. white, as before.
 *
 * Was: `color` only, so a dark paywall styled through `value` drew a white band with the grab handle above its content.
 * iOS `PaywallSheetFill`; fixture `dto_parsing/paywall_sheet_fill`.
 */
object PaywallSheetFill {
    const val DEFAULT_HEX = "#FFFFFF"

    fun hex(bg: PaywallBackground?): String {
        if (bg == null) return DEFAULT_HEX
        nonBlank(bg.color)?.let { return it }
        // The parser defaults an unset type to "color".
        val type = bg.type.trim().lowercase()
        if (type == "color" || type.isEmpty()) {
            nonBlank(bg.value)?.takeIf { isHex(it) }?.let { return it }
        }
        if (type == "gradient") {
            bg.gradient?.stops?.firstNotNullOfOrNull { nonBlank(it.color) }?.let { return it }
            bg.colors?.firstNotNullOfOrNull { nonBlank(it) }?.let { return it }
        }
        return DEFAULT_HEX
    }

    /** The sheet fill for a paywall: its page background (the parser folds `background` into `layout.background`). */
    fun hex(config: PaywallConfig): String = hex(config.layout.background)

    private fun nonBlank(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    /** `#` and 6 or 8 hex digits: the lengths both SDKs' colour parsers draw (anything else draws transparent). */
    fun isHex(s: String): Boolean {
        if (!s.startsWith("#")) return false
        val d = s.substring(1)
        return (d.length == 6 || d.length == 8) && d.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    }
}
