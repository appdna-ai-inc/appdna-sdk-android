package ai.appdna.sdk.onboarding

/**
 * A button INSIDE an `input_text` field at its trailing edge ("Submit" in a code field). `field_config.trailing_button`:
 * `{ text, action, bg_color, text_color }` — `action` "next" (default) advances the step, "submit" confirms the field
 * (closes the keyboard) and stays. Enabled only while the field holds non-blank text; disabled draws at 35% opacity.
 * iOS `InputTrailingButton` and console `src/lib/input-trailing-button.ts` are the same rules, pinned by
 * `dto_parsing/input_trailing_button`.
 */
object InputTrailingButton {
    const val DEFAULT_BG = "#111827"
    const val DEFAULT_TEXT = "#FFFFFF"
    const val DISABLED_OPACITY = 0.35f

    data class Config(val text: String, val action: String, val bgHex: String, val textHex: String)

    private fun string(v: Any?): String? = (v as? String)?.trim()?.takeIf { it.isNotEmpty() }

    fun resolve(fc: Map<String, Any?>?): Config? {
        val o = fc?.get("trailing_button") as? Map<*, *> ?: return null
        val text = string(o["text"]) ?: return null
        return Config(
            text = text,
            action = if (o["action"] == "submit") "submit" else "next",
            bgHex = string(o["bg_color"]) ?: DEFAULT_BG,
            textHex = string(o["text_color"]) ?: DEFAULT_TEXT,
        )
    }

    fun enabled(value: String): Boolean = value.isNotBlank()
}
