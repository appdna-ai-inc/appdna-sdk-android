package ai.appdna.sdk.onboarding

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.core.IconReference
import ai.appdna.sdk.core.isEmojiGlyph
import kotlin.math.floor

/**
 * The `input_slider` "headline" style: the value drawn large above the track ("1.0 kg") and up to three stop icons
 * over the track, the one nearest the value highlighted. Keys under `field_config`: `slider_style: "headline"`,
 * `value_font_size` (24–72, default 36), `value_color`, `stop_icons` (emoji / symbol strings or IconRefs, ≤ 3),
 * `stop_icon_active_color` (default: the fill colour; the others draw at 35% opacity). iOS `SliderHeadline` and
 * console `src/lib/slider-headline.ts` are the same rules, pinned by `dto_parsing/slider_headline`.
 * a stop may be an image, `{ "image_url": "…" }` (non-blank, trimmed; an [IconReference] of library `image` whose
 * name is the URL), drawn at the stop size as authored, never tinted; `stop_icon_inactive_opacity` (0–1, unset 0.35) is
 * the other stops' opacity.
 */
object SliderHeadline {
    const val DEFAULT_SIZE = 36.0
    const val STOP_ICON_SIZE = 32f
    const val INACTIVE_OPACITY = 0.35f
    /** the layout height of a headline slider's track, as the console lays it out: the track itself. The thumb overhangs it. */
    const val TRACK_HEIGHT = 4f
    /** the space between the row above the track and the track (`space-y-3` in the console). */
    const val TRACK_GAP = 12f
    /** the touch area's least height, centred on the track and taking no layout. */
    const val TOUCH_HEIGHT = 48f
    /** Material's own thumb, drawn when no thumb look is authored. */
    private const val MATERIAL_THUMB = 20f

    /**
     * Draws the slider as the console does: the track takes [TRACK_HEIGHT] of layout and runs the row's full width, the thumb
     * overhangs it at both ends and above and below, and the touch area stays [TOUCH_HEIGHT] (or the thumb) tall around it.
     * Material insets its track by half the thumb and its round caps reach 2dp back out, so the slider is measured the
     * difference wider on each side.
     */
    fun Modifier.headlineTrack(thumbSize: Float?): Modifier = layout { measurable, constraints ->
        val touch = maxOf(TOUCH_HEIGHT, thumbSize ?: 0f).dp.roundToPx()
        val overhang = ((thumbSize ?: MATERIAL_THUMB) / 2f - TRACK_HEIGHT / 2f).dp.roundToPx()
        val width = constraints.maxWidth
        val placeable = measurable.measure(Constraints.fixed(width + overhang * 2, touch))
        val track = TRACK_HEIGHT.dp.roundToPx()
        layout(width, track) { placeable.place(-overhang, (track - touch) / 2) }
    }

    fun isHeadline(fc: Map<String, Any?>?): Boolean = fc?.get("slider_style") == "headline"

    /** The value's line height: the font size itself (the console's `leading-none`), so the big value adds no leading. Fixture `slider_headline_value_line`. */
    fun valueLineHeight(fc: Map<String, Any?>?): Double = valueFontSize(fc)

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

    /** the inactive stops' opacity: `stop_icon_inactive_opacity` (a number) clamped 0–1; unset 0.35. */
    fun inactiveOpacity(fc: Map<String, Any?>?): Float {
        val v = fc?.get("stop_icon_inactive_opacity")
        if (v is Boolean) return INACTIVE_OPACITY
        return (v as? Number)?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: INACTIVE_OPACITY
    }

    /** the stop glyph box: `stop_icon_size` (dp, a number or numeric string) clamped 16–72; else 32. */
    fun stopSize(fc: Map<String, Any?>?): Float =
        geoNum(fc?.get("stop_icon_size"))?.takeIf { it > 0 }?.coerceIn(16.0, 72.0)?.toFloat() ?: STOP_ICON_SIZE

    /** `slider_track_inset`: the track (and its thumb) inset from each side, dp, clamped 0–80; else 0. */
    fun trackInset(fc: Map<String, Any?>?): Float =
        geoNum(fc?.get("slider_track_inset"))?.takeIf { it > 0 }?.coerceAtMost(80.0)?.toFloat() ?: 0f

    /** `slider_thumb_size`: the thumb's diameter, dp (a number or numeric string), clamped 12–48; else null (the Material thumb). */
    fun thumbSize(fc: Map<String, Any?>?): Float? =
        geoNum(fc?.get("slider_thumb_size"))?.takeIf { it > 0 }?.coerceIn(12.0, 48.0)?.toFloat()

    /**
     * The thumb's drop shadow, the shape of a button's ([ButtonShadowLook]): `slider_thumb_shadow_color` turns it on;
     * `slider_thumb_shadow_blur` (a CSS blur, 0–40, unset 8; drawn as a radius of `blur / 2`), `slider_thumb_shadow_x` /
     * `slider_thumb_shadow_y` (-20–20, unset 0 / 2). No colour: null. Console `sliderThumbShadow`, iOS
     * `SliderHeadline.thumbShadow`; shared fixture `dto_parsing/slider_headline_thumb`.
     */
    internal fun thumbShadow(fc: Map<String, Any?>?): ButtonShadowLook? {
        val color = (fc?.get("slider_thumb_shadow_color") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        fun n(k: String, d: Double, lo: Double, hi: Double): Double = (geoNum(fc?.get(k)) ?: d).coerceIn(lo, hi)
        return ButtonShadowLook(color, n("slider_thumb_shadow_blur", 8.0, 0.0, 40.0), n("slider_thumb_shadow_x", 0.0, -20.0, 20.0),
            n("slider_thumb_shadow_y", 2.0, -20.0, 20.0))
    }

    /** A sized thumb with no authored shadow keeps the faint one iOS draws (black 15%, radius 2, down 1). */
    internal val DEFAULT_THUMB_SHADOW = ButtonShadowLook("#00000026", 4.0, 0.0, 1.0)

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
