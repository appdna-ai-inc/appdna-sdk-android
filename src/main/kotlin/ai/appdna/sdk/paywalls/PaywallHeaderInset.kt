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
    /** Header `text_wrap`, through the shared rule ([ai.appdna.sdk.core.TextWrap]). */
    val BALANCED_WRAP = ai.appdna.sdk.core.TextWrap.BALANCED

    fun textWrap(raw: String?): String = ai.appdna.sdk.core.TextWrap.resolve(raw)

    fun wrapStyle(raw: String?): androidx.compose.ui.text.TextStyle = ai.appdna.sdk.core.TextWrap.style(raw)

    /**
     * The space above a header's title, in dp: 40 on EVERY header, first or below another section, as published paywalls
     * were authored against it (a later header's negative top margin cancels it). iOS / console same.
     * a header's authored `top_inset` (clamped 0-120) replaces that figure wherever it sits: 0 closes the band under a
     * hero, a small inset puts a nav title on the close control's row.
     */
    fun topInset(authored: Double? = null): Double = authored?.takeIf { it.isFinite() }?.coerceIn(0.0, 120.0) ?: 40.0

    /**
     * The extra room a header needs above it so its title never draws on the header right above it. Everything between
     * the two boxes is composed: the previous header's bottom margin, any gap the stack adds (here `layout.spacing`), this
     * header's top margin and its top inset. Below 0, the shortfall; otherwise 0, so a shape that composes to 0 or more draws
     * exactly as before. iOS / console same.
     */
    fun stackedHeaderLift(previousBottom: Double, gapBetween: Double, top: Double, inset: Double): Double =
        maxOf(0.0, -(previousBottom + gapBetween + top + inset))

    /**
     * The sections a negative margin may pull content over (or pull over others): images and other media, and the text-free
     * spacer / divider. Every other section carries text. iOS / console same.
     */
    val MEDIA_SECTIONS = setOf("image", "video", "video_background", "lottie", "rive", "spacer", "divider")

    /** Whether a section of this type carries text, so nothing may be pulled onto it and it may not be pulled onto text. */
    fun isTextBearing(type: String?): Boolean = type !in MEDIA_SECTIONS

    /**
     * [stackedHeaderLift] between two text-bearing sections; 0 when either is media, so a title over a hero image keeps its
     * overlap. [inset] is the space above a header's title (its top inset), 0 for any other section. iOS / console same.
     */
    fun stackLift(previousType: String?, type: String?, previousBottom: Double, gapBetween: Double, top: Double, inset: Double): Double =
        if (isTextBearing(previousType) && isTextBearing(type)) stackedHeaderLift(previousBottom, gapBetween, top, inset) else 0.0

    /**
     * The lift [section] needs under [above] in a stack. [spacing] is the `Spacer` the stack draws between them, which Compose
     * never draws below 0. This side draws no `style.margin` yet, so [aboveBottom] and [top] are 0 here and the lift is 0;
     * whatever draws the margins passes them too.
     */
    fun stackLiftFor(section: PaywallSection, above: PaywallSection?, spacing: Double, aboveBottom: Double = 0.0, top: Double = 0.0): Double {
        if (above == null) return 0.0
        val inset = if (section.type == "header") topInset(PaywallSectionLooks.of(section)?.top_inset) else 0.0
        return stackLift(above.type, section.type, aboveBottom, maxOf(0.0, spacing), top, inset)
    }

    /** The space above a header's title in a stack: [topInset], plus [stackLiftFor] (a header carries its lift inside). */
    fun stackedTopInset(section: PaywallSection, above: PaywallSection?, spacing: Double, aboveBottom: Double = 0.0, top: Double = 0.0): Double =
        topInset(PaywallSectionLooks.of(section)?.top_inset) + stackLiftFor(section, above, spacing, aboveBottom, top)

    /** The lift drawn ABOVE a non-header section (a header draws its own, in [stackedTopInset]). */
    fun outerLift(section: PaywallSection, above: PaywallSection?, spacing: Double, aboveBottom: Double = 0.0, top: Double = 0.0): Double =
        if (section.type == "header") 0.0 else stackLiftFor(section, above, spacing, aboveBottom, top)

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
        // Mirrors the control itself: its side inset + its box.
        val g = PaywallCloseGeometry.of(dismiss)
        return g.side + g.box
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
        val g = PaywallCloseGeometry.of(dismiss)
        return g.top + g.box / 2 + maxOf(MIN_TOUCH_TARGET_DP, g.box) / 2
    }

    /**
     * whether the body reserves room at its top for the close control, because its FIRST section does not
     * own the top of the page. A `header` reserves its own inset beside the title, and a hero `image` / video /
     * animation is meant to sit under a floating ✕; anything else (a plan card first, on a sheet) would have the ✕
     * drawn over its corner, covering a badge and stealing taps. Pinned by `dto_parsing/paywall_close_first_section`
     * on both platforms; the height reserved is each platform's own control bottom ([closeControlBottom] here).
     */
    /**
     * The room the body reserves at its top under the close control (when [reservesTopForFirstSection]): down to the
     * control's bottom plus 8, less the page's top padding. The control sits below the status bar, so the status bar
     * counts ONCE: not again when the body column already starts below it (full screen). It was added twice there, so a
     * spacer-first paywall drew everything one status bar (~49 dp) lower than the console.
     */
    fun bodyCloseReserve(statusInset: Double, bodyBelowStatusBar: Boolean, dismiss: PaywallDismiss?, layoutPadding: Double): Double =
        maxOf(0.0, (if (bodyBelowStatusBar) 0.0 else statusInset) + closeControlBottom(dismiss) + 8 - layoutPadding)

    fun reservesTopForFirstSection(dismiss: PaywallDismiss?, firstSectionType: String?): Boolean =
        resolve(dismiss) > 0 && firstSectionType != null && firstSectionType !in TOP_OWNING_SECTIONS

    /** The sections that own the top of the page: the ✕ floats over them by design. */
    val TOP_OWNING_SECTIONS = setOf("header", "image", "video_background", "lottie", "rive")

    /** Material's minimum interactive size, which `IconButton` applies to the close control. */
    internal const val MIN_TOUCH_TARGET_DP = 48.0
}

/**
 * Where the close (or the separate Back) control's box sits and how big it is, in dp: [top] below the status bar's foot,
 * [side] in from the screen's edge, [box] square. Unset keys keep the shipped 16 / 16 / twice the glyph; authored ones are
 * clamped (`inset_top` 0-120, `inset_side` 0-60, `tile_size` 16-96). [authored] = any of the three is set: the backing is
 * then drawn at exactly [box], with the touch area grown around it. iOS / console same; fixture
 * `dto_parsing/paywall_close_geometry`.
 */
data class PaywallCloseGeometry(val top: Double, val side: Double, val box: Double, val authored: Boolean) {
    /** The touch area's side: at least Material's 48dp. */
    val touch: Double get() = maxOf(PaywallHeaderInset.MIN_TOUCH_TARGET_DP, box)

    companion object {
        fun of(d: PaywallDismiss?): PaywallCloseGeometry = resolve(d?.size, d?.inset_top, d?.inset_side, d?.tile_size)

        fun of(b: PaywallBackButton): PaywallCloseGeometry = resolve(b.size, b.inset_top, b.inset_side, b.tile_size)

        private fun resolve(size: Float?, insetTop: Float?, insetSide: Float?, tile: Float?): PaywallCloseGeometry {
            fun set(v: Float?): Double? = v?.takeIf { it.isFinite() }?.toDouble()
            return PaywallCloseGeometry(
                top = set(insetTop)?.coerceIn(0.0, 120.0) ?: 16.0,
                side = set(insetSide)?.coerceIn(0.0, 60.0) ?: 16.0,
                box = set(tile)?.coerceIn(16.0, 96.0) ?: ((size ?: 16f).toDouble() * 2),
                authored = set(insetTop) != null || set(insetSide) != null || set(tile) != null,
            )
        }
    }
}

/**
 * The page's own background hex, when it is a flat colour.
 *
 * A gradient or an image yields null and the defaults fall back to light-on-dark, which is what
 * this surface has always assumed for those.
 */
internal fun PaywallConfig.pageBackgroundHex(): String? {
    val bg = layout.background ?: return null
    // A gradient whose every stop is light is read as its darkest stop, so unauthored text is dark (#3501).
    if (bg.type == "gradient") return PaywallPageInk.paleGradientHex(bg)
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

/**
 * The `layout.spacing` a paywall stack draws below a section, before the next one: none below a `spacer` (it IS the
 * gap), and none below the section right above a spacer unless that is a `header` (the console pads a header's own
 * spacing below it). Otherwise `layout.spacing`. The console draws a spacer alone; Android drew 16 + its height.
 * Shared fixture `dto_parsing/paywall_spacer_spacing` (iOS `PaywallSectionSpacing.defaultBottom`).
 */
object PaywallSectionSpacing {
    /** No gap between paywall sections at all (each draws its own box, [PaywallSectionBox]). */
    @Suppress("UNUSED_PARAMETER")
    fun below(type: String?, nextType: String?, spacing: Double): Double = PaywallSectionBox.GAP
}

/**
 * The paywall page's own padding in dp, around the body on every side and beside the pinned group, when `layout.padding` is
 * unset. iOS `PaywallPage.defaultPadding`, console `PAYWALL_LAYOUT_PADDING`: one figure on the three surfaces.
 */
internal const val PAYWALL_PAGE_PADDING = 24f

/**
 * The flat colour a GRADIENT page is read as, for every default derived from the page (#3501). A painted page was read
 * as unknown, and unknown takes light ink, so on a pale gradient every unauthored price, title and label was white on
 * near-white. Onboarding settled the same case in #1402 (`unstyled_ink_on_gradient`): every stop light means dark ink,
 * any dark stop keeps light ink. A stop is light when [PaywallTextDefaults.readableHex] alone would pick dark ink on it,
 * and the page is read as the darkest such stop. Any other gradient, an image and a video stay unknown, as before.
 * The stops are the ones the page is painted with: `gradient.stops` (two or more), else `colors`.
 * Shared fixture `dto_parsing/paywall_page_ink_on_gradient`; iOS twin `PaywallPageInk`, console `paywallPageHex`.
 */
internal object PaywallPageInk {
    fun paleGradientHex(bg: PaywallBackground?): String? {
        if (bg?.type != "gradient") return null
        val stops = bg.gradient?.stops
        val painted = if (stops != null && stops.size >= 2) stops.mapNotNull { it.color } else bg.colors ?: emptyList()
        if (painted.size < 2) return null
        var darkest: Pair<String, Double>? = null
        for (hex in painted) {
            val l = PaywallTextDefaults.luminanceOf(hex) ?: return null
            if (PaywallTextDefaults.readableHex(hex) != PaywallTextDefaults.DARK) return null
            if (darkest == null || l < darkest.second) darkest = hex to l
        }
        return darkest?.first
    }
}
