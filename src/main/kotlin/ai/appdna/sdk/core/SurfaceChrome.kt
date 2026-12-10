package ai.appdna.sdk.core

import ai.appdna.sdk.generated.RenderDefaults
import kotlin.math.floor

/**
 * the chrome tokens an in-app message and a survey draw, as `#RRGGBB` strings.
 * Field names match the console's `SurfaceChromeTokens` and iOS `SurfaceChromeTokens`.
 */
data class SurfaceChromeTokens(
    val surface: String,
    val stroke: String,
    val strokeWidth: Double,
    val selectedStroke: String,
    val selectedStrokeWidth: Double,
    val selectedFill: String,
    val ink2: String,
    val progressTrack: String,
    val progressFill: String,
    val ctaHeight: Double,
    val closeTarget: Double,
    val closeDisc: String,
    /** the free-text field (a survey's `theme.input_*`, each derived when unset). */
    val inputFill: String = surface,
    val inputStroke: String = stroke,
    val inputStrokeWidth: Double = 1.0,
    val inputFocusStroke: String = selectedStroke,
    val inputFocusStrokeWidth: Double = selectedStrokeWidth,
    /** Null = the surface's own text colour (what the field drew before). */
    val inputInk: String? = null,
    val inputPlaceholder: String = ink2,
    val inputRadius: Double = 12.0,
) {
    /** The fixture's key set, for the shared-fixture runner. */
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "surface" to surface,
        "stroke" to stroke,
        "strokeWidth" to strokeWidth,
        "selectedStroke" to selectedStroke,
        "selectedStrokeWidth" to selectedStrokeWidth,
        "selectedFill" to selectedFill,
        "ink2" to ink2,
        "progressTrack" to progressTrack,
        "progressFill" to progressFill,
        "ctaHeight" to ctaHeight,
        "closeTarget" to closeTarget,
        "closeDisc" to closeDisc,
        "inputFill" to inputFill,
        "inputStroke" to inputStroke,
        "inputStrokeWidth" to inputStrokeWidth,
        "inputFocusStroke" to inputFocusStroke,
        "inputFocusStrokeWidth" to inputFocusStrokeWidth,
        "inputInk" to inputInk,
        "inputPlaceholder" to inputPlaceholder,
        "inputRadius" to inputRadius,
    )
}

/**
 * every chrome colour a message or survey draws is DERIVED from the surface's own
 * background, ink and accent unless an override is authored. Nothing is a hard-coded grey, white or red.
 *
 * Port of `src/lib/ui/surface-chrome.ts` (`resolveSurfaceChrome`), held identical by
 * `packages/sdk-shared-fixtures/dto_parsing/surface_chrome_tokens.fixture.json`. Change the arithmetic
 * in all three, and the fixture, together.
 *
 * Hex is CSS order: `#RGB`, `#RRGGBB`, `#RRGGBBAA` (alpha ignored), `#` optional — the SDK's shared
 * convention, NOT Compose ARGB.
 */
object SurfaceChrome {
    private val FALLBACK_BG = intArrayOf(255, 255, 255)
    private val FALLBACK_INK = intArrayOf(17, 24, 39)
    private val FALLBACK_ACCENT = intArrayOf(99, 102, 241)

    /** Parse to [r, g, b], or null when it is not a valid hex colour. */
    fun parseHex(raw: String?): IntArray? {
        if (raw == null) return null
        var h = raw.trim().removePrefix("#")
        if (h.isEmpty() || !h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        h = when (h.length) {
            3 -> h.map { "$it$it" }.joinToString("")
            6 -> h
            8 -> h.substring(0, 6)
            else -> return null
        }
        return intArrayOf(
            h.substring(0, 2).toInt(16),
            h.substring(2, 4).toInt(16),
            h.substring(4, 6).toInt(16),
        )
    }

    /** Per sRGB channel `floor(a + (b - a) * t + 0.5)`, clamped; `t` is the share of `b`. */
    fun mix(a: IntArray, b: IntArray, t: Double): IntArray = IntArray(3) { i ->
        val v = floor(a[i].toDouble() + (b[i] - a[i]).toDouble() * t + 0.5).toInt()
        v.coerceIn(0, 255)
    }

    fun toHex(c: IntArray): String = "#" + c.joinToString("") { "%02X".format(it) }

    /** WCAG relative luminance and contrast, for the secondary ink below. */
    fun luminance(c: IntArray): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(c[0]) + 0.7152 * ch(c[1]) + 0.0722 * ch(c[2])
    }
    fun contrast(a: IntArray, b: IntArray): Double {
        val x = luminance(a); val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    /**
     * The secondary ink (captions, scale end labels, "Not now"): the text mixed 40% toward the background, unless that
     * falls below WCAG AA (4.5:1) on it; then the mix steps back toward the text in 5% steps until it clears, down to
     * the text itself. A near-black brand ink measured 4.39:1 at 40%. Same arithmetic in the console and on iOS
     * (`secondaryInk`), held by the shared fixture `dto_parsing/surface_chrome_tokens`.
     */
    const val SECONDARY_INK_MIX = 0.4
    const val SECONDARY_INK_MIN_CONTRAST = 4.5
    fun secondaryInk(t: IntArray, b: IntArray): IntArray {
        var step = Math.round(SECONDARY_INK_MIX * 20).toInt()
        while (step >= 0) {
            val c = mix(t, b, step / 20.0)
            if (contrast(c, b) >= SECONDARY_INK_MIN_CONTRAST) return c
            step--
        }
        return t
    }

    /** `#RRGGBB` → a Compose colour (opaque). */
    fun color(hex: String): androidx.compose.ui.graphics.Color {
        val c = parseHex(hex) ?: FALLBACK_BG
        return androidx.compose.ui.graphics.Color(c[0], c[1], c[2])
    }

    fun resolve(
        background: String? = null,
        text: String? = null,
        accent: String? = null,
        optionStrokeColor: String? = null,
        optionStrokeWidth: Double? = null,
        optionSelectedColor: String? = null,
        progressTrackColor: String? = null,
        progressFillColor: String? = null,
        ctaHeight: Double? = null,
        inputBackgroundColor: String? = null,
        inputBorderColor: String? = null,
        inputBorderWidth: Double? = null,
        inputFocusColor: String? = null,
        inputTextColor: String? = null,
        inputPlaceholderColor: String? = null,
        inputCornerRadius: Double? = null,
    ): SurfaceChromeTokens {
        val b = parseHex(background) ?: FALLBACK_BG
        val t = parseHex(text) ?: FALLBACK_INK
        val a = parseHex(accent) ?: FALLBACK_ACCENT
        val stroke = parseHex(optionStrokeColor) ?: mix(t, b, 0.85)
        val rawWidth = optionStrokeWidth?.takeIf { it.isFinite() } ?: 1.0
        val strokeWidth = rawWidth.coerceIn(0.0, 4.0)
        val selected = parseHex(optionSelectedColor) ?: a
        val rawCta = ctaHeight?.takeIf { it.isFinite() } ?: RenderDefaults.surfaceCtaHeight.toDouble()
        return SurfaceChromeTokens(
            surface = toHex(mix(b, t, 0.06)),
            stroke = toHex(stroke),
            strokeWidth = strokeWidth,
            selectedStroke = toHex(selected),
            selectedStrokeWidth = maxOf(2.0, strokeWidth),
            selectedFill = toHex(mix(selected, b, 0.85)),
            ink2 = toHex(secondaryInk(t, b)),
            progressTrack = toHex(parseHex(progressTrackColor) ?: mix(t, b, 0.88)),
            progressFill = toHex(parseHex(progressFillColor) ?: a),
            ctaHeight = rawCta.coerceIn(
                RenderDefaults.surfaceCtaMinHeight.toDouble(),
                RenderDefaults.surfaceCtaMaxHeight.toDouble(),
            ),
            closeTarget = RenderDefaults.surfaceCloseTarget.toDouble(),
            closeDisc = toHex(mix(b, t, 0.08)),
            // the free-text field. Width clamps 0..4 (unfocused); the focused width is never under 2.
            inputFill = toHex(parseHex(inputBackgroundColor) ?: mix(b, t, 0.06)),
            inputStroke = toHex(parseHex(inputBorderColor) ?: stroke),
            inputStrokeWidth = inputBorderWidth?.takeIf { it.isFinite() }?.coerceIn(0.0, 4.0) ?: 1.0,
            inputFocusStroke = toHex(parseHex(inputFocusColor) ?: selected),
            inputFocusStrokeWidth = maxOf(2.0, inputBorderWidth?.takeIf { it.isFinite() }?.coerceIn(0.0, 4.0) ?: strokeWidth),
            inputInk = parseHex(inputTextColor)?.let { toHex(it) },
            inputPlaceholder = toHex(parseHex(inputPlaceholderColor) ?: mix(t, b, 0.4)),
            inputRadius = inputCornerRadius?.takeIf { it.isFinite() }?.coerceIn(0.0, 32.0) ?: 12.0,
        )
    }
}
