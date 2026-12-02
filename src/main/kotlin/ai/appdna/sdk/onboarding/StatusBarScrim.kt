package ai.appdna.sdk.onboarding

import androidx.compose.ui.graphics.Color

/**
 * Whether the onboarding host shades the top of a step behind the status bar: a black-to-transparent band over the
 * top 140dp, drawn over the step background and under its content.
 *
 * Android has always drawn it on a photo, a gradient with a dark stop, or a dark colour. iOS has never drawn one, so on
 * a light photo the band was an Android-only dark stripe across the top of the screen. `settings.status_bar_scrim`
 * makes it the author's call: null or true keeps the shade as it shipped, false draws the background to the top edge
 * as iOS does. Shared fixture: `dto_parsing/status_bar_scrim`.
 */
internal object StatusBarScrim {
    /**
     * [authored] is `settings.status_bar_scrim`. [background] is the step's background (the flow's, when the step sets
     * none). [chatBackground] is an interactive chat step's own background colour, and [themeBackground] the colour the
     * host paints when a step has no colour of its own.
     */
    fun shows(
        authored: Boolean?,
        background: ai.appdna.sdk.core.BackgroundStyleConfig?,
        isChat: Boolean,
        chatBackground: String?,
        themeBackground: Color,
    ): Boolean {
        if (authored == false) return false
        return when (background?.type) {
            // A gradient whose every stop is light takes no shade, as it takes dark ink (shared fixture
            // unstyled_ink_on_gradient decides "light" the same way).
            "gradient" -> !GoogleMapsAttribution.gradientIsLight(background.gradient)
            "image" -> true
            "color" -> background.color?.let { isDark(ai.appdna.sdk.core.StyleEngine.parseColor(it)) } ?: false
            null -> isDark(
                chatBackground?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                    ?: if (isChat) Color(0xFF0F172A) else themeBackground,
            )
            else -> isDark(themeBackground) // lottie / rive: the neutral theme base
        }
    }

    private fun isDark(c: Color) = 0.2126 * c.red + 0.7152 * c.green + 0.0722 * c.blue < 0.5
}
