package ai.appdna.sdk.paywalls

/**
 * the promo-code section's look (`promo_input`): its text field and its Apply button.
 *
 * The field painted a fixed `#F9FAFB` and took its text colour from the theme (`onSurface`, light under the activity's
 * dark colour scheme), so in dark appearance it drew light text on a near-white box; the button's label took the
 * theme's `onPrimary` over the accent. Each ink is now read off its OWN fill.
 *
 * The colours, radius, border and font sizes come from the keys the console's Input / Button Styling already wrote and
 * no SDK read (`input_bg_color`, `input_text_color`, `border_radius`, `button_bg`, `button_text_color`,
 * `input_font_size`, `button_font_size`, `button_font_weight`), plus the design system's `input_border_color`,
 * `input_placeholder_color` and `input_border_width`. Dark through `config.dark` (merged by [PaywallDarkVariant]). Unset
 * = a `#F9FAFB` field, the accent button, radius 8, no border.
 *
 * iOS: `PromoFieldStyle.swift`. Console preview: `promoFieldStyle`. Shared fixture `dto_parsing/paywall_promo_field_style`.
 */
internal data class PromoFieldStyle(
    val fill: String,
    val ink: String,
    /** null = the field ink at 50% (drawn by the renderer). */
    val placeholder: String?,
    /** null = no border. */
    val border: String?,
    val borderWidth: Float,
    val radius: Float,
    val buttonFill: String,
    val buttonInk: String,
    /** null = the platform default size (14sp). */
    val inputFontSize: Float?,
    val buttonFontSize: Float?,
    /** normal | medium | semibold | bold; null = semibold. */
    val buttonFontWeight: String?,
) {
    companion object {
        const val DEFAULT_FILL = "#F9FAFB"
        const val DEFAULT_RADIUS = 8f

        fun resolve(cfg: PaywallSectionData?, brandAccent: String? = ai.appdna.sdk.AppDNA.brandAccentHex): PromoFieldStyle {
            fun set(s: String?) = s?.takeIf { it.isNotEmpty() }
            val fill = set(cfg?.promo_look?.input_bg_color) ?: DEFAULT_FILL
            val border = set(cfg?.promo_look?.input_border_color)
            val buttonFill = set(cfg?.promo_look?.button_bg) ?: set(cfg?.accent_color) ?: brandAccent ?: "#6366F1"
            return PromoFieldStyle(
                fill = fill,
                ink = set(cfg?.promo_look?.input_text_color) ?: PaywallTextDefaults.readableHex(fill),
                placeholder = set(cfg?.promo_look?.input_placeholder_color),
                border = border,
                borderWidth = if (border == null) 0f else maxOf(0f, cfg?.promo_look?.input_border_width ?: 1f),
                radius = maxOf(0f, cfg?.border_radius ?: DEFAULT_RADIUS),
                buttonFill = buttonFill,
                buttonInk = set(cfg?.promo_look?.button_text_color) ?: PaywallTextDefaults.readableHex(buttonFill),
                inputFontSize = cfg?.promo_look?.input_font_size?.takeIf { it > 0f },
                buttonFontSize = cfg?.promo_look?.button_font_size?.takeIf { it > 0f },
                buttonFontWeight = set(cfg?.promo_look?.button_font_weight),
            )
        }
    }
}
