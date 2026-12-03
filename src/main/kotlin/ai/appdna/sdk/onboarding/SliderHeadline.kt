package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.IconReference
import ai.appdna.sdk.core.isEmojiGlyph
import kotlin.math.floor

/**
 * The `input_slider` "headline" style: the value drawn large above the track ("1.0 kg") and up to three stop icons
 * over the track, the one nearest the value highlighted. Keys under `field_config`: `slider_style: "headline"`,
 * `value_font_size` (24–72, default 36), `value_color`, `stop_icons` (emoji / symbol strings or IconRefs, ≤ 3),
 * `stop_icon_active_color` (default: the fill colour; the others draw at 35% opacity). iOS `SliderHeadline` and
 * console `src/lib/slider-headline.ts` are the same rules, pinned by `dto_parsing/slider_headline`.
 * #2835: a stop may be an image, `{ "image_url": "…" }` (non-blank, trimmed; an [IconReference] of library `image` whose
 * name is the URL), drawn at the stop size as authored, never tinted; `stop_icon_inactive_opacity` (0–1, unset 0.35) is
 * the other stops' opacity.
 */
object SliderHeadline {
    const val DEFAULT_SIZE = 36.0
    const val STOP_ICON_SIZE = 32f
    const val INACTIVE_OPACITY = 0.35f

    fun isHeadline(fc: Map<String, Any?>?): Boolean = fc?.get("slider_style") == "headline"

    fun valueFontSize(fc: Map<String, Any?>?): Double =
        (fc?.get("value_font_size") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.coerceIn(24.0, 72.0) ?: DEFAULT_SIZE

    /** The kept stops: a non-blank string, or an object with a string `library` and a non-blank `name`; the first 3. */
    fun stopIcons(fc: Map<String, Any?>?): List<IconReference> {
        val out = mutableListOf<IconReference>()
        for (e in (fc?.get("stop_icons") as? List<*>) ?: emptyList<Any?>()) {
            if (e is String) {
                val s = e.trim()
                if (s.isNotEmpty()) out.add(IconReference(library = if (isEmojiGlyph(s)) "emoji" else "sf-symbols", name = s))
            } else if (e is Map<*, *> && !(e["image_url"] as? String)?.trim().isNullOrEmpty()) {
                out.add(IconReference(library = "image", name = (e["image_url"] as String).trim()))
            } else if (e is Map<*, *>) {
                val lib = e["library"] as? String
                val name = (e["name"] as? String)?.trim()
                if (lib != null && !name.isNullOrEmpty()) out.add(IconReference(library = lib, name = name))
            }
            if (out.size >= 3) break
        }
        return out
    }

    /** #2835 — the inactive stops' opacity: `stop_icon_inactive_opacity` (a number) clamped 0–1; unset 0.35. */
    fun inactiveOpacity(fc: Map<String, Any?>?): Float {
        val v = fc?.get("stop_icon_inactive_opacity")
        if (v is Boolean) return INACTIVE_OPACITY
        return (v as? Number)?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: INACTIVE_OPACITY
    }

    /** #2872 — the stop glyph box: `stop_icon_size` (dp, a number or numeric string) clamped 16–72; else 32. */
    fun stopSize(fc: Map<String, Any?>?): Float =
        geoNum(fc?.get("stop_icon_size"))?.takeIf { it > 0 }?.coerceIn(16.0, 72.0)?.toFloat() ?: STOP_ICON_SIZE

    /** #2872 — `slider_track_inset`: the track (and its thumb) inset from each side, dp, clamped 0–80; else 0. */
    fun trackInset(fc: Map<String, Any?>?): Float =
        geoNum(fc?.get("slider_track_inset"))?.takeIf { it > 0 }?.coerceAtMost(80.0)?.toFloat() ?: 0f

    private fun geoNum(v: Any?): Double? = when (v) {
        is Boolean -> null
        is Number -> v.toDouble().takeIf { it.isFinite() }
        is String -> v.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    /** Which of [count] stops is nearest [value]: floor(frac × (count − 1) + 0.5), frac clamped 0..1. */
    fun activeStop(value: Double, min: Double, max: Double, count: Int): Int {
        if (count <= 1) return 0
        val frac = if (max > min) ((value - min) / (max - min)).coerceIn(0.0, 1.0) else 0.0
        return floor(frac * (count - 1) + 0.5).toInt()
    }

    /** One decimal for a fractional step, else floor(value + 0.5); then the unit as authored. */
    fun valueText(value: Double, step: Double, unit: String?): String {
        val fractional = step > 0 && step % 1.0 != 0.0
        val n = if (fractional) "%.1f".format(java.util.Locale.US, value) else floor(value + 0.5).toInt().toString()
        return n + (unit ?: "")
    }
}
