package ai.appdna.sdk.onboarding

/**
 * #2433 — the surface a `comparison_table` content block reads its default ink against: the step's own colour (white
 * when none is authored, black in dark mode), white on a light gradient, black on an image or a dark gradient. iOS:
 * `ComparisonTableBlock.pageHex`.
 */
internal object ComparisonTableBlock {
    private const val LIGHT = "#FFFFFF"
    private const val DARK = "#000000"

    fun pageHex(backdrop: GoogleMapsAttribution.Backdrop, dark: Boolean): String = when (backdrop) {
        is GoogleMapsAttribution.Backdrop.Plain -> backdrop.hex ?: if (dark) DARK else LIGHT
        GoogleMapsAttribution.Backdrop.BusyLight -> LIGHT
        else -> DARK
    }
}
