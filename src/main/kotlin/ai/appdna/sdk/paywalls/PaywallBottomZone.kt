package ai.appdna.sdk.paywalls

/**
 * How much of the screen the pinned group may take before it stops being a pinned group.
 *
 * Any section may carry `zone: "bottom"`, which pins it above the CTA. Pin the plans and the
 * CTA — the case it exists for — and the paywall reads better. Pin the header, the features, a
 * testimonial and a comparison table as well and the scrolling body becomes a sliver: the same
 * defect pinning was meant to fix, arriving from the other direction.
 *
 * Two guards existed and both were advice — the console's Zone control warns, and the generator's
 * prompt says "plans + cta and nothing more". Neither is enforcement and neither can see a phone's
 * screen height. Android's renderer even carried a comment describing a cap "PINNED_ZONE_MAX_FRACTION"
 * that existed in no file.
 *
 * 🔴 DEGRADE, NEVER CLIP. Past the fraction, every pinned section except the CTA returns to the
 * body in its authored position. The CTA stays pinned whatever happens: reaching it is the entire
 * point of the zone, and a clipped group that hides the button is the one outcome worse than a
 * scrolling one.
 *
 * The fraction is measured against the VIEWPORT, because the schema cannot know how tall a section
 * renders — a two-line testimonial and a comparison table are the same `zone: "bottom"`.
 */
object PaywallBottomZone {
    /**
     * The share of the viewport the pinned group may occupy.
     *
     * 0.55 leaves a body taller than the pinned group on every phone this renders on, and was
     * chosen by pinning four sections on a Pixel API 34 and looking at the result rather than by
     * arithmetic. Above it the body stops being somewhere you can read and becomes somewhere you
     * can glimpse.
     */
    const val MAX_FRACTION = 0.55

    /**
     * Whether the pinned group is too tall to stay pinned.
     *
     * An unknown viewport (0 or less) keeps everything pinned: a measurement that has not happened
     * yet is not evidence of overflow, and un-pinning on a guess would move the page under the
     * user for one frame.
     */
    fun overflows(pinnedPx: Double, viewportPx: Double): Boolean {
        if (viewportPx <= 0 || pinnedPx <= 0) return false
        return pinnedPx > viewportPx * MAX_FRACTION
    }

    /**
     * The degrade happens in STEPS, and each step is latched.
     *
     * - level 0: every `zone: "bottom"` section is pinned above the CTA, as authored.
     * - level 1: the sections authored ABOVE the CTA (the plans, a header…) go back to the body; the
     *   ones authored AFTER it (a "Cancel anytime" line) stay with the CTA. They are footer copy, the
     *   same as a `legal` section placed after the CTA, which is always pinned. Unpinning them too left a
     *   one-line trust pill as the last row of the scroll body, half-hidden behind the pinned CTA, which
     *   reads as a clipped layout rather than as more content.
     * - level 2: only the CTA (and the legal after it) stays pinned.
     *
     * A level only ever rises, because each step shrinks the group it was measured on. Mirrors iOS.
     */
    fun nextLevel(level: Int, pinnedPx: Double, viewportPx: Double): Int =
        if (level < 2 && overflows(pinnedPx, viewportPx)) level + 1 else level

    /**
     * The indexes of the sections drawn in the pinned group above the CTA, in authored order. The CTA,
     * a `sticky_footer` and a `legal` after the CTA are pinned by their own rules and never listed here.
     */
    fun pinnedIndices(types: List<String>, zones: List<String?>, level: Int): List<Int> {
        val ctaIndex = types.indexOf("cta").takeIf { it >= 0 }
        return types.indices.filter { i ->
            if (zones.getOrNull(i) != "bottom") return@filter false
            val type = types[i]
            if (type == "cta" || type == "sticky_footer") return@filter false
            if (ctaIndex != null && i > ctaIndex && type == "legal") return@filter false
            when (level) {
                0 -> true
                1 -> ctaIndex != null && i > ctaIndex
                else -> false
            }
        }
    }
}

/**
 * The paywall's overflow scroll cue: a short fade in the page colour plus a small down chevron, just above the pinned
 * zone, while the body continues below what is visible. A body that fits, or one scrolled to (within the threshold of)
 * its end, shows none. `layout.scroll_cue: false` turns it off; the same rule on iOS and in the console preview (shared fixture
 * `dto_parsing/paywall_scroll_cue`).
 */
object PaywallScrollCue {
    /** `layout.scroll_cue`: only an authored `false` turns the cue off (iOS / console same). */
    fun enabled(raw: Boolean?): Boolean = raw != false
    /** How much body (dp) must remain below the visible area for the cue to show. */
    const val THRESHOLD = 8.0
    /** The chevron's ink: the page's readable colour at this alpha. */
    const val INK_ALPHA = 0.6f
    /**
     * The cue's band above the pinned group: a fade into the page colour, then a SOLID strip the chevron sits in, so
     * the chevron is drawn on the page colour and never on the glyphs of a body line the pinned group cuts.
     */
    const val FADE_HEIGHT = 20f
    const val SOLID_HEIGHT = 14f
    const val BAND_HEIGHT = FADE_HEIGHT + SOLID_HEIGHT
    fun visible(remainingBelow: Double): Boolean = remainingBelow > THRESHOLD
}
