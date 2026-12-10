package ai.appdna.sdk.messages

import ai.appdna.sdk.core.SurfaceChrome
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * What an in-app message draws in dark appearance for a colour it has no `dark` value for: a colour that already works
 * on a dark surface is kept, and one that does not gets the dark default, so a light message never shows as a white
 * card on a dark phone.
 *
 * - background: a light one (or none: a light message draws white) becomes [SURFACE] (#1C1C1E);
 * - text: kept where it reads 4.5:1 on that background, else the readable ink on it;
 * - button: kept unless it would vanish into the background (under 1.5:1), then #F5F5F7;
 * - button label: kept where it reads 3:1 on the button, else the readable ink on the button.
 *
 * A colour left unset that still reads stays unset (the views' own fallback draws it). Held identical to iOS
 * (`MessageDarkDefault.swift`) and the console preview by the shared fixture `dto_parsing/design_system_dark_pairs`.
 */
object MessageDarkDefault {
    const val SURFACE = "#1C1C1E"
    const val DARK_INK = "#F5F5F7"
    const val LIGHT_INK = "#111111"
    private const val FALLBACK_BACKGROUND = "#FFFFFF"
    private const val FALLBACK_TEXT = "#111827"
    private const val FALLBACK_BUTTON = "#6366F1"
    private const val FALLBACK_BUTTON_TEXT = "#FFFFFF"

    data class Colours(val background: String?, val text: String?, val button: String?, val buttonText: String?)

    /** [light] = the message's light colours; [dark] = its own dark values (each null when unset). */
    fun resolve(light: Colours, dark: Colours): Colours {
        val lightBg = valid(light.background) ?: FALLBACK_BACKGROUND
        val bg = valid(dark.background) ?: (if (readableInk(lightBg) == LIGHT_INK) SURFACE else light.background)
        val drawnBg = bg ?: FALLBACK_BACKGROUND
        val text = valid(dark.text)
            ?: (if (contrast(valid(light.text) ?: FALLBACK_TEXT, drawnBg) >= 4.5) light.text else readableInk(drawnBg))
        val button = valid(dark.button)
            ?: (if (contrast(valid(light.button) ?: FALLBACK_BUTTON, drawnBg) < 1.5) DARK_INK else light.button)
        val drawnButton = button ?: FALLBACK_BUTTON
        val label = valid(dark.buttonText)
            ?: (if (contrast(valid(light.buttonText) ?: FALLBACK_BUTTON_TEXT, drawnButton) >= 3.0) light.buttonText else readableInk(drawnButton))
        return Colours(bg, text, button, label)
    }

    /** The ink that reads best on [fill]: #111111 or #F5F5F7. */
    fun readableInk(fill: String): String = if (contrast(LIGHT_INK, fill) >= contrast(DARK_INK, fill)) LIGHT_INK else DARK_INK

    private fun valid(hex: String?): String? = hex?.takeIf { SurfaceChrome.parseHex(it) != null }

    /** WCAG 2 relative luminance (sRGB, 0.03928 knee), as the console's `color.ts`. */
    fun luminance(hex: String): Double {
        val c = SurfaceChrome.parseHex(hex) ?: return 1.0
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(c[0]) + 0.7152 * ch(c[1]) + 0.0722 * ch(c[2])
    }

    fun contrast(a: String, b: String): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }
}

/**
 * A message's content blocks in dark appearance, on the raw block maps (before decoding, so a block's `dark` map is
 * still there). Every `dark` map in the blocks is merged over its owner first (the author's own dark value, or the
 * design system's), then every other colour that would not work on the dark message gets a derived dark value:
 *
 * - text: kept where it reads 4.5:1 on the lighter of the message surface and [ELEVATED], else lifted toward white in
 *   5% steps until it does (the hue is kept where it can be); a label on its own fill in the same object is judged on
 *   that fill (3:1 on a button) and, failing, becomes the readable ink on it;
 * - fill: a light one becomes [ELEVATED] (#2C2C2E); a dark one is kept;
 * - stroke: kept unless it vanishes (under 1.5:1), then #48484A;
 * - button: kept unless it vanishes (under 1.5:1 on the surface), then #F5F5F7.
 *
 * The decoded result is [MessageContent.content_blocks_dark]; [MessageContent.resolved] draws it in dark appearance.
 * Held identical to iOS (`MessageDarkBlocks`) and the console preview by the shared fixture
 * `dto_parsing/design_system_dark_pairs`.
 */
object MessageDarkBlocks {
    const val ELEVATED = "#2C2C2E"
    const val STROKE = "#48484A"
    private val COLOUR_KEY = Regex("(?i)(colou?r$|^(bg|fill)$|_bg$)")
    private val HEX = Regex("^#?([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

    fun resolve(blocks: List<*>, surface: String): List<Any?> {
        val ref = if (MessageDarkDefault.luminance(surface) >= MessageDarkDefault.luminance(ELEVATED)) surface else ELEVATED
        fun walk(v: Any?): Any? {
            if (v is List<*>) return v.map { walk(it) }
            if (v !is Map<*, *>) return v
            val out = LinkedHashMap<String, Any?>()
            for ((k, x) in v) if (k is String && k != "dark") out[k] = x
            val settled = HashSet<String>()
            (v["dark"] as? Map<*, *>)?.forEach { (k, x) ->
                if (k is String && x != null && !(x is String && x.isEmpty())) { out[k] = x; settled += k }
            }
            val type = v["type"] as? String
            val keys = out.keys.filter { it !in settled && COLOUR_KEY.containsMatchIn(it) && isHex(out[it]) }.sorted()
            val (first, rest) = keys.partition { kind(it, type) == "fill" || kind(it, type) == "button" }
            for (k in first + rest) {
                val hex = out[k] as? String ?: continue
                when (kind(k, type)) {
                    "fill" -> if (MessageDarkDefault.readableInk(hex) == MessageDarkDefault.LIGHT_INK) out[k] = ELEVATED
                    "stroke" -> if (MessageDarkDefault.contrast(hex, surface) < 1.5) out[k] = STROKE
                    "button" -> if (MessageDarkDefault.contrast(hex, surface) < 1.5) out[k] = MessageDarkDefault.DARK_INK
                    else -> {
                        val fk = listOf("bg_color", "background_color").firstOrNull { it != k && isHex(out[it]) }
                        if (fk != null) {
                            val fill = out[fk] as String
                            val floor = if (kind(fk, type) == "button") 3.0 else 4.5
                            if (MessageDarkDefault.contrast(hex, fill) < floor) out[k] = MessageDarkDefault.readableInk(fill)
                        } else if (MessageDarkDefault.contrast(hex, ref) < 4.5) out[k] = darkText(hex, ref)
                    }
                }
            }
            for (k in out.keys.toList()) { val x = out[k]; if (x is Map<*, *> || x is List<*>) out[k] = walk(x) }
            return out
        }
        return blocks.map { walk(it) }
    }

    /**
     * The dark counterpart of a text colour that does not read: a near-neutral ink (chroma at most 30 of 255) becomes the
     * grey of mirrored lightness (`255 - mid`), lifted further if that still does not read; a coloured text keeps its hue
     * and is lifted toward white.
     */
    fun darkText(hex: String, ref: String): String {
        val c = SurfaceChrome.parseHex(hex) ?: return "#FFFFFF"
        val mx = maxOf(c[0], c[1], c[2]); val mn = minOf(c[0], c[1], c[2])
        if (mx - mn > 30) return lift(hex, ref)
        val g = 255 - (mx + mn + 1) / 2
        val grey = String.format(java.util.Locale.ROOT, "#%02X%02X%02X", g, g, g)
        return if (MessageDarkDefault.contrast(grey, ref) >= 4.5) grey else lift(grey, ref)
    }

    /** [hex] mixed toward white in 5% steps until it reads 4.5:1 on [ref] (white at worst). */
    fun lift(hex: String, ref: String): String {
        val c = SurfaceChrome.parseHex(hex) ?: return "#FFFFFF"
        for (i in 1..20) {
            val m = SurfaceChrome.mix(c, intArrayOf(255, 255, 255), i / 20.0)
            val h = String.format(java.util.Locale.ROOT, "#%02X%02X%02X", m[0], m[1], m[2])
            if (MessageDarkDefault.contrast(h, ref) >= 4.5) return h
        }
        return "#FFFFFF"
    }

    private fun isHex(v: Any?): Boolean = v is String && HEX.matches(v.trim())

    fun kind(key: String, ownerType: String?): String {
        val k = key.lowercase()
        if (Regex("^(cta|button)(_bg)?_colou?r$|^cta_bg_colou?r$").containsMatchIn(k) || (ownerType == "button" && (k == "bg_color" || k == "background_color"))) return "button"
        if (Regex("border|stroke|outline|divider|track|ring").containsMatchIn(k)) return "stroke"
        if (Regex("text|title|label|ink|subtitle|caption|icon|placeholder|heading|checkmark|thumb").containsMatchIn(k)) return "text"
        if (Regex("(^|_)(bg|background|fill|surface|overlay)(_|$)").containsMatchIn(k)) return "fill"
        return "text"
    }
}
