package ai.appdna.sdk.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The Apple logo a "Continue with Apple" Social Login button draws on Android.
 *
 * Android has no system Apple glyph: iOS draws `Image(systemName: "applelogo")`, and the private-use
 * character the console preview uses (U+F8FF) is a missing-glyph box on Android. The button used a red
 * apple emoji, which Apple's Sign in with Apple guidelines do not allow (the logo, in the colour of the
 * title). That emoji was never seen, because Android never drew the Apple button at all; it draws it now
 * when the host sets `AppDNAOptions.appleSignInOnAndroid`, so it needs the real mark.
 *
 * The path is the Simple Icons "apple" icon (CC0-1.0, 24×24 viewport), filled black and tinted by the
 * caller to the button's title colour, as the guidelines ask. The logo is Apple's trademark; it is drawn
 * only inside a Sign in with Apple button.
 */
object AppleMark {
    /** Drawn size in dp, the size of the other provider glyphs. */
    const val SIZE_DP: Float = 18f

    private const val PATH =
        "M12.152 6.896c-.948 0-2.415-1.078-3.96-1.04-2.04.027-3.91 1.183-4.961 3.014-2.117 3.675-.546 " +
            "9.103 1.519 12.09 1.013 1.454 2.208 3.09 3.792 3.039 1.52-.065 2.09-.987 3.935-.987 1.831 0 " +
            "2.35.987 3.96.948 1.637-.026 2.676-1.48 3.676-2.948 1.156-1.688 1.636-3.325 1.662-3.415-.039-" +
            ".013-3.182-1.221-3.22-4.857-.026-3.04 2.48-4.494 2.597-4.559-1.429-2.09-3.623-2.324-4.39-2.376" +
            "-2-.156-3.675 1.09-4.61 1.09zM15.53 3.83c.843-1.012 1.4-2.427 1.245-3.83-1.207.052-2.662.805-" +
            "3.532 1.818-.78.896-1.454 2.338-1.273 3.714 1.338.104 2.715-.688 3.559-1.701"

    val vector: ImageVector by lazy {
        ImageVector.Builder(
            name = "AppDNAAppleMark",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(pathData = addPathNodes(PATH), fill = SolidColor(Color.Black)).build()
    }
}
