package ai.appdna.sdk.paywalls

import androidx.compose.ui.Modifier

/**
 * Paywall sections stack edge to edge, and each draws the console's own box around its content.
 *
 * There is no gap between two sections ([GAP]): the room between them is each section's own box, the space above
 * its first content and below its last. `layout.spacing` is not a gap between sections any more; it is only the
 * space a header keeps below its text (none when the header authors a margin, which is drawn outside, as every
 * section's margin is). The numbers are the console preview's, from the same table it draws with
 * (`src/lib/paywall/section-box.ts`); shared fixture `paywall_section_box`.
 *
 * An authored `style.container.padding` top / bottom replaces the outer side; for features chips, countdown
 * banner / boxed, spacer, divider and guarantee it adds; a faq ignores it.
 */
object PaywallSectionBox {
    const val GAP = 0.0

    data class Box(val top: Double, val bottom: Double)

    /** The box's two parts: [outer] (the wrapper, after the container) and [inner] (room a layout keeps inside it). */
    data class Parts(val outer: Box, val inner: Box) {
        val total: Box get() = Box(outer.top + inner.top, outer.bottom + inner.bottom)
    }

    /** What the box depends on, read off a section (see [inputOf]). */
    data class Input(
        val type: String?,
        /** plans / features `layout_type` */
        val layoutType: String? = null,
        /** testimonial / countdown `layout` */
        val layout: String? = null,
        val title: String? = null,
        val bleed: Boolean = false,
        val bleedTop: Boolean = false,
        val spacerHeight: Double? = null,
        val orientation: String? = null,
        val markerStyle: String? = null,
        val dividerMarginTop: Double? = null,
        val dividerMarginBottom: Double? = null,
        val topInset: Double? = null,
        val hasExplicitMargin: Boolean = false,
        val containerTop: Double? = null,
        val containerBottom: Double? = null,
    )

    private val ADDS_CONTAINER = setOf("features:chips", "countdown:banner", "countdown:boxed", "spacer", "divider", "guarantee")
    private val ZERO = Box(0.0, 0.0)

    private fun plansExtra(layout: String?): Box = when (layout) {
        "horizontal_scroll", "carousel" -> Box(12.0, 4.0)
        "carousel_cards" -> Box(12.0, 8.0)
        "grouped_list", "grid" -> Box(10.0, 0.0)
        else -> ZERO
    }

    private data class Base(val box: Box, val kind: String, val inner: Box = ZERO)

    private fun base(i: Input, layoutSpacing: Double?, heroTop: Boolean): Base? = when (i.type) {
        "header" -> Base(Box(PaywallHeaderInset.topInset(i.topInset), if (i.hasExplicitMargin) 0.0 else maxOf(0.0, layoutSpacing ?: 16.0)), "header")
        "features" -> when {
            i.layoutType == "chips" -> Base(Box(if (!i.title.isNullOrBlank()) 16.0 else 12.0, 12.0), "features:chips")
            !i.title.isNullOrBlank() -> Base(Box(0.0, 16.0), "features:titled", Box(16.0, 0.0))
            else -> Base(Box(16.0, 16.0), "features")
        }
        "plans" -> Base(Box(16.0, 16.0), "plans", plansExtra(i.layoutType ?: "vertical_stack"))
        "image" -> when {
            i.bleed -> Base(ZERO, "image")
            else -> Base(Box(if (heroTop && i.bleedTop) 0.0 else 16.0, 16.0), "image")
        }
        "spacer" -> Base(Box(i.spacerHeight ?: 24.0, 0.0), "spacer")
        "testimonial" -> Base(if (i.layout == "minimal") ZERO else Box(16.0, 16.0), "testimonial")
        "countdown" -> when (i.layout) {
            "banner" -> Base(Box(12.0, 12.0), "countdown:banner")
            "boxed" -> Base(Box(28.0, 28.0), "countdown:boxed")
            else -> Base(Box(8.0, 8.0), "countdown")
        }
        "timeline" -> if (i.markerStyle != "icon_disc" && i.orientation != "horizontal") Base(Box(16.0, 16.0), "timeline", Box(0.0, 16.0))
            else Base(Box(16.0, 16.0), "timeline")
        "divider" -> Base(Box(i.dividerMarginTop ?: 8.0, i.dividerMarginBottom ?: 8.0), "divider")
        "sticky_footer" -> Base(Box(12.0, 12.0), "sticky_footer", Box(1.0, 0.0))
        "legal", "chart" -> Base(Box(8.0, 8.0), i.type)
        "promo_input", "toggle" -> Base(Box(12.0, 12.0), i.type)
        "guarantee", "faq" -> Base(ZERO, i.type)
        "cta", "social_proof", "lottie", "video", "video_background", "rive", "card", "carousel", "icon_grid",
        "comparison_table", "reviews_carousel" -> Base(Box(16.0, 16.0), i.type)
        else -> null
    }

    fun parts(i: Input, layoutSpacing: Double? = null, heroTop: Boolean = false): Parts? {
        val b = base(i, layoutSpacing, heroTop) ?: return null
        if (b.kind == "faq") return Parts(b.box, b.inner)
        var outer = if (b.kind in ADDS_CONTAINER) Box(b.box.top + (i.containerTop ?: 0.0), b.box.bottom + (i.containerBottom ?: 0.0))
            else Box(i.containerTop ?: b.box.top, i.containerBottom ?: b.box.bottom)
        if (b.kind == "features:titled") outer = outer.copy(top = 0.0)
        // a bleed_top hero runs to the top edge whatever its container says
        if (i.type == "image" && heroTop && i.bleedTop && !i.bleed) outer = outer.copy(top = 0.0)
        return Parts(outer, b.inner)
    }

    fun box(i: Input, layoutSpacing: Double? = null, heroTop: Boolean = false): Box? = parts(i, layoutSpacing, heroTop)?.total

    /** The [Input] of a parsed section. */
    fun inputOf(section: PaywallSection): Input {
        val d = section.data
        val margin = section.style?.margin
        val pad = section.style?.container?.padding
        return Input(
            type = section.type,
            // plans: `plan_display_style` wins over `layout_type`, as the renderer picks its layout
            layoutType = if (section.type == "plans") d?.plan_display_style ?: d?.layout_type else d?.layout_type, layout = d?.layout, title = d?.title,
            bleed = d?.image_look?.bleed == true, bleedTop = d?.image_look?.bleed_top == true,
            spacerHeight = (d?.spacer_height ?: d?.height)?.toDouble(),
            orientation = null, markerStyle = d?.timeline_look?.marker_style,
            dividerMarginTop = d?.margin_top?.toDouble(), dividerMarginBottom = d?.margin_bottom?.toDouble(),
            topInset = PaywallSectionLooks.of(section)?.top_inset,
            hasExplicitMargin = margin != null && listOf(margin.top, margin.bottom, margin.left, margin.right).any { it != null && it != 0.0 },
            containerTop = pad?.top, containerBottom = pad?.bottom,
        )
    }

    /** Types this SDK draws without applying `style.container` (so a container adds nothing on Android). */
    private val NO_CONTAINER = setOf("divider", "faq", "chart", "lottie", "rive", "video", "video_background")

    /**
     * What this SDK's section composables ALREADY draw at the section's top / bottom edge, of the room the console's
     * box counts: the header's top inset, the rows' half gaps, a stack's trailing card gap, the divider's margins, the
     * chart's 8, the sticky footer's 16, a countdown panel's 12, a spacer's own height. The wrapper adds the rest.
     */
    fun androidEdge(i: Input): Box = when (i.type) {
        "header" -> Box(PaywallHeaderInset.topInset(i.topInset), 0.0)
        // a features list's gap is only BETWEEN its rows (the list gives back the half gap above the first row and
        // below the last), so it draws nothing at its edges and the wrapper is the console's whole box. It counted a fixed
        // 6 / 6 here, which under-counted any gap but the default 12.
        "features" -> ZERO
        "plans" -> when (i.layoutType ?: "vertical_stack") {
            "vertical_stack", "stack" -> Box(0.0, 12.0)
            "radio_list", "accordion", "grid", "mini_cards", "single_hero", "product_as_cta", "comparison_table", "timeline_reveal" -> Box(6.0, 6.0)
            else -> ZERO
        }
        "divider" -> Box(i.dividerMarginTop ?: 8.0, i.dividerMarginBottom ?: 8.0)
        // the spacer composable IS its height
        "spacer" -> Box(i.spacerHeight ?: 24.0, 0.0)
        "chart" -> Box(8.0, 8.0)
        "sticky_footer" -> Box(16.0, 16.0)
        "countdown" -> if (i.layout == "banner" || i.layout == "boxed") Box(12.0, 12.0) else ZERO
        else -> ZERO
    }

    /**
     * The padding the paywall stacks draw around a section on this SDK so its box is the console's: the console's
     * box, less what the section already draws at its edges and the container padding it adds inside, plus the
     * authored `style.margin` (outside, as the console and iOS draw it; a negative margin is the stack lift's).
     */
    fun androidWrapper(section: PaywallSection, layoutSpacing: Double?, heroTop: Boolean): Box {
        val i = inputOf(section)
        val want = box(i, layoutSpacing, heroTop) ?: return ZERO
        val edge = androidEdge(i)
        val addsContainer = i.type !in NO_CONTAINER
        val cTop = if (addsContainer) i.containerTop ?: 0.0 else 0.0
        val cBottom = if (addsContainer) i.containerBottom ?: 0.0 else 0.0
        val m = section.style?.margin
        return Box(
            maxOf(0.0, want.top - edge.top - cTop) + maxOf(0.0, m?.top ?: 0.0),
            maxOf(0.0, want.bottom - edge.bottom - cBottom) + maxOf(0.0, m?.bottom ?: 0.0),
        )
    }

    /** What the paywall stacks draw for a section: the wrapper padding around it, and the section as it is drawn. */
    data class Placed(val wrapper: Box, val section: PaywallSection)

    /** Whether a container paints something its box should be inside of: a background, a visible border or a shadow. */
    private fun paints(c: ai.appdna.sdk.core.ElementStyleConfig): Boolean =
        c.background != null || (c.border?.width ?: 0.0) > 0.0 || c.shadow != null

    /**
     * A section's container around a content of a FIXED size (a CTA's button, an image): it goes on the box outside that
     * size, never after it, where its padding is taken out of the content. [clips] cuts the content to the container's
     * corners (a rounded image); a CTA section never does, so its button's glow keeps its spread, as on the console.
     */
    fun around(modifier: Modifier, c: ai.appdna.sdk.core.ElementStyleConfig?, clips: Boolean = true): Modifier =
        with(ai.appdna.sdk.core.StyleEngine) { modifier.applyContainerStyle(c, clips) }

    /**
     * The section's box drawn INSIDE its container, as the console draws the box padding and the container's
     * background / border / shadow on one element. [androidWrapper] pads OUTSIDE the section composable, where
     * `applyContainerStyle` paints, so the colour hugged the content; and it could only ADD room, so an authored vertical
     * `container.padding` (which REPLACES the box's side on the console) was drawn on top of the room the section already
     * draws at its edges (a features list: 16 + its rows' 6 = 22 where the console draws 16).
     *
     * So when the section's container paints something or authors a vertical padding, its vertical padding becomes the
     * console's box less what the section draws at that edge itself, and the wrapper keeps only the authored margin
     * (outside, as on the console). A section whose container does neither, or a type that draws no container, is
     * [androidWrapper] unchanged. Horizontal padding is untouched. [drawsNothing]: no box at all.
     */
    fun androidPlaced(section: PaywallSection, layoutSpacing: Double?, heroTop: Boolean, drawsNothing: Boolean = false): Placed {
        // a section that draws nothing (a plan-bound features list the selected plan empties) has no box, as on the console
        if (drawsNothing) return Placed(ZERO, section)
        val wrapper = androidWrapper(section, layoutSpacing, heroTop)
        val style = section.style ?: return Placed(wrapper, section)
        val c = style.container ?: return Placed(wrapper, section)
        val authoredY = c.padding?.top != null || c.padding?.bottom != null
        if (section.type in NO_CONTAINER || !(paints(c) || authoredY)) return Placed(wrapper, section)
        val i = inputOf(section)
        val want = box(i, layoutSpacing, heroTop) ?: return Placed(wrapper, section)
        val edge = androidEdge(i)
        val pad = c.padding ?: ai.appdna.sdk.core.SpacingConfig()
        val drawn = section.copy(style = style.copy(container = c.copy(padding = pad.copy(
            top = maxOf(0.0, want.top - edge.top),
            bottom = maxOf(0.0, want.bottom - edge.bottom),
        ))))
        return Placed(Box(maxOf(0.0, style.margin?.top ?: 0.0), maxOf(0.0, style.margin?.bottom ?: 0.0)), drawn)
    }
}
