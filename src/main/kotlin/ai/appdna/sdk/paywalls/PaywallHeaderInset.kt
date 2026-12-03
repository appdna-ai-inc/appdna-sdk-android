package ai.appdna.sdk.paywalls

/**
 * The dismiss control's footprint, as a value both platforms can be held to.
 *
 * This used to be computed inline on each platform and pinned it with a SOURCE gate. A gate that reads
 * the arithmetic cannot tell you the two renderers agree, only that they contain similar text —
 * and they did not agree: iOS reserved space for a `swipe` dismiss and this side did not, so one
 * authored paywall wrapped its title differently on each platform and nothing said so.
 *
 * One function, driven by the `paywall_header_close_inset` fixture on both platforms.
 *
 * `swipe` and `swipe_down` are the same control under two spellings (the legacy `type` used
 * `swipe`), and it is a capsule at the top CENTRE; `text_link` sits at the bottom. Neither steals
 * width from a centred title, so neither reserves. A delayed reveal reserves from the START, or
 * the title reflows the moment the button appears.
 */
object PaywallHeaderInset {
    /**
     * With `text_wrap: balance`, a header title / subtitle wraps BALANCED (`LineBreak.Heading`): its lines come out close to equal, so a two-line
     * title does not leave one word alone on the second line. iOS (`BalancedWrap`) and the console (`text-wrap: balance`) same.
     */
    val BALANCED_WRAP = androidx.compose.ui.text.TextStyle(lineBreak = androidx.compose.ui.text.style.LineBreak.Heading)

    /** Header `text_wrap`: `balance` (trimmed, any case) wraps balanced; anything else is the greedy default. */
    fun textWrap(raw: String?): String = if (raw?.trim()?.lowercase() == "balance") "balance" else "greedy"

    /** The style to merge for [textWrap]: [BALANCED_WRAP] when balanced, nothing otherwise. */
    fun wrapStyle(raw: String?): androidx.compose.ui.text.TextStyle =
        if (textWrap(raw) == "balance") BALANCED_WRAP else androidx.compose.ui.text.TextStyle()

    /**
     * The space above a header's title, in dp: 40 when the header is the FIRST body section (it clears the close control
     * and the top of the page), 0 below another section (a hero, a chart, a spacer), where the section spacing alone
     * separates them. It was 40 everywhere, so a headline under its hero sat ~56dp below it. iOS / console same.
     * #2833 — a header's authored `top_inset` (clamped 0-120) replaces that figure wherever it sits: a small inset puts a
     * nav title on the close control's row.
     */
    fun topInset(isFirstSection: Boolean, authored: Double? = null): Double =
        authored?.takeIf { it.isFinite() }?.coerceIn(0.0, 120.0) ?: if (isFirstSection) 40.0 else 0.0

    /** The horizontal padding a centred header title needs on BOTH sides, in dp. */
    /**
     * [isFirstSection] false: the header sits below another section (a hero image, a chart), so the close control
     * floats over THAT section, not beside the title, and the title keeps the whole width (iOS the same).
     */
    fun resolve(dismiss: PaywallDismiss?, isFirstSection: Boolean = true): Double {
        if (!isFirstSection) return 0.0
        val style = dismiss?.style ?: dismiss?.type ?: "x_button"
        val neverDismissable = dismiss?.allowed == false && (dismiss.delay_seconds ?: 0) <= 0
        val reservesTopCorner = !neverDismissable
            && style != "text_link" && style != "swipe" && style != "swipe_down"
        if (!reservesTopCorner) return 0.0
        val glyphSize = (dismiss?.size ?: 16f).toDouble()
        // Mirrors the control itself: `.padding(16.dp)` + `.size((glyphSize * 2).dp)`.
        return 16 + glyphSize * 2
    }

    /**
     * How far below the top of the safe area the close control ENDS, in dp, or 0 when it does not
     * sit in a top corner. A split paywall's trailing pane starts below this, so the first plan is
     * never under the ✕.
     *
     * Not [resolve]'s figure. The control is laid out as a `2 × glyph` box 16dp in from the corner,
     * and its circle is drawn at that size, but it is a Material `IconButton`, which grows its touch
     * target to 48dp CENTRED on that box. The pane starts below the touch target, not only the circle,
     * so a tap on the first plan's corner selects the plan instead of closing the paywall: for the
     * default 16dp glyph 16 + 16 + 24 = 56.
     */
    fun closeControlBottom(dismiss: PaywallDismiss?): Double {
        if (resolve(dismiss) == 0.0) return 0.0
        val box = (dismiss?.size ?: 16f).toDouble() * 2
        return 16 + box / 2 + maxOf(MIN_TOUCH_TARGET_DP, box) / 2
    }

    /**
     * whether the body reserves room at its top for the close control, because its FIRST section does not
     * own the top of the page. A `header` reserves its own inset beside the title, and a hero `image` / video /
     * animation is meant to sit under a floating ✕; anything else (a plan card first, on a sheet) would have the ✕
     * drawn over its corner, covering a badge and stealing taps. Pinned by `dto_parsing/paywall_close_first_section`
     * on both platforms; the height reserved is each platform's own control bottom ([closeControlBottom] here).
     */
    fun reservesTopForFirstSection(dismiss: PaywallDismiss?, firstSectionType: String?): Boolean =
        resolve(dismiss) > 0 && firstSectionType != null && firstSectionType !in TOP_OWNING_SECTIONS

    /** The sections that own the top of the page: the ✕ floats over them by design. */
    val TOP_OWNING_SECTIONS = setOf("header", "image", "video_background", "lottie", "rive")

    /** Material's minimum interactive size, which `IconButton` applies to the close control. */
    private const val MIN_TOUCH_TARGET_DP = 48.0
}

/**
 * The page's own background hex, when it is a flat colour.
 *
 * A gradient or an image yields null and the defaults fall back to light-on-dark, which is what
 * this surface has always assumed for those.
 */
internal fun PaywallConfig.pageBackgroundHex(): String? {
    val bg = layout.background ?: return null
    if (bg.type != "color") return null
    // `{"type":"color"}` with no value paints white, so the ink reads white too.
    return bg.value?.takeIf { it.isNotBlank() } ?: bg.color?.takeIf { it.isNotBlank() } ?: "#FFFFFF"
}

/**
 * The config with the page's real colour filled in when the author set no background at all.
 *
 * With no type the page paints the theme's background ([PaywallBackground]'s `else`), so [pageBackgroundHex]
 * had nothing to read and every default answered white: a white header on a white page in Light. The default
 * surface is the system's, as on iOS and in the console preview, so its ink comes from the same place. Only
 * `layout.background` changes, which only [pageBackgroundHex] reads, so the paint is untouched.
 */
internal fun PaywallConfig.withSystemPage(systemHex: String): PaywallConfig {
    if (background != null || layout.background != null) return this
    return copy(layout = layout.copy(background = PaywallBackground(type = "color", value = systemHex)))
}
