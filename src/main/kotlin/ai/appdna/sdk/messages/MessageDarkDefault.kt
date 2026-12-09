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
