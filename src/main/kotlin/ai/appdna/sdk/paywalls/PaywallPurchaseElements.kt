package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.StyleEngine
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em

/**
 * Three paywall elements around the purchase: the consent checkbox that gates the CTA, the CTA's second line, and
 * the timeline's icon-disc look. The decisions live here so the renderer's arms and the shared fixture
 * `dto_parsing/paywall_purchase_elements` read one rule. Mirrors iOS `PaywallPurchaseElements.swift` and the console
 * preview. Absent keys draw exactly what was drawn before.
 */
internal object PaywallPurchaseElements {
    /**
     * The size of a Restore line drawn above or below the CTA when the
     * author sets none: 12, the console's `text-xs` (it was 13 here, 15 on iOS). The footer-row and top-corner Restore
     * keep their own sizes. Shared fixture `paywall_restore_font_size`.
     */
    fun restoreLineFontSize(authored: Float?): Float = authored?.takeIf { it.isFinite() && it > 0f } ?: 12f

    /** The space between an authored pinned panel's top edge and the first pinned row, when unset (iOS the same). */
    const val PINNED_PANEL_TOP_INSET = 20f

    /**
     * the space between an authored panel's top edge and the first pinned row: `pinned_panel_top_inset`
     * clamped 0-40, unset 20. No panel = 0. Console `pinnedPanelTopInset`, iOS `PaywallPurchaseElements.pinnedPanelTopInset`.
     */
    fun pinnedPanelTopInset(cfg: PaywallSectionData?): Float {
        if (pinnedPanel(cfg) == null) return 0f
        return (cfg?.purchase_chrome?.pinned_panel_top_inset ?: PINNED_PANEL_TOP_INSET).coerceIn(0f, 40f)
    }

    /**
     * An opaque panel behind the whole pinned group, rounded at the top: (`pinned_panel_color`, `pinned_panel_radius`
     * default 24). Null = the page shows through, today's look.
     */
    fun pinnedPanel(cfg: PaywallSectionData?): Pair<String, Float>? {
        val hex = cfg?.purchase_chrome?.pinned_panel_color?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return hex to maxOf(0f, cfg.purchase_chrome.pinned_panel_radius ?: 24f)
    }
    /**
     * a fade into the pinned group: `pinned_fade_color` (trimmed, non-blank) paints the group on that colour, and
     * a fade from transparent to it over `pinned_fade_height` (16-200 dp, default 64) is drawn ABOVE the group, over the
     * body's last rows. An authored panel wins (null). iOS `PaywallPurchaseElements.pinnedFade`, console `pinnedFade`.
     */
    fun pinnedFade(cfg: PaywallSectionData?, looks: PaywallSectionLooks?): Pair<String, Float>? {
        val hex = looks?.pinned_fade_color?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (pinnedPanel(cfg) != null) return null
        return hex to (looks.pinned_fade_height ?: 64f).coerceIn(16f, 200f)
    }
    /**
     * Whether the scrolling body continues UNDER the pinned group (`pinned_overlays_body: true` on the `cta` section),
     * seen through the group's backdrop ([pinnedOverlayBackdrop]): a translucent `pinned_fade_color` shows the body's
     * last rows faded. Anything else: the body stops at the group's top edge (the default on every surface).
     * iOS `PaywallPurchaseElements.pinnedOverlaysBody`, console `pinnedOverlaysBody`.
     */
    fun pinnedOverlaysBody(looks: PaywallSectionLooks?): Boolean = looks?.pinned_overlays_body == true
    /**
     * What the pinned group is drawn on when the body runs under it: an authored panel, else the fade colour, else the
     * page's solid colour, else nothing (null: an image, video or gradient page shows the body through). Null too when
     * the body does not run under the group.
     */
    fun pinnedOverlayBackdrop(cfg: PaywallSectionData?, looks: PaywallSectionLooks?, pageHex: String?): String? {
        if (!pinnedOverlaysBody(looks)) return null
        pinnedPanel(cfg)?.let { return it.first }
        pinnedFade(cfg, looks)?.let { return it.first }
        return pageHex?.trim()?.takeIf { it.isNotEmpty() }
    }
    const val DEFAULT_CONSENT_FONT_SIZE = 13f
    const val DEFAULT_SUBTITLE_FONT_SIZE = 12f
    const val DEFAULT_DISC_SIZE = 32f
    const val DEFAULT_CONNECTOR_WIDTH = 4f

    /** Test tags the render tests read. */
    const val TAG_CONSENT_BOX = "appdna_paywall_consent_box"
    /** a `vertical_stack` plan card's name. */
    const val TAG_PLAN_NAME = "appdna_paywall_plan_name"
    /** the pinned group when it carries an authored fade. */
    const val TAG_PINNED_FADE = "appdna_paywall_pinned_fade"
    /** The scrolling body when it runs on under the pinned group (`pinned_overlays_body`). */
    const val TAG_BODY_UNDER_PINNED = "appdna_paywall_body_under_pinned"
    /** The `guarantee_layout: inline` row. */
    const val TAG_GUARANTEE_INLINE = "appdna_paywall_guarantee_inline"
    /** the close / back glyph's backing box. */
    const val TAG_DISMISS_GLYPH = "appdna_paywall_dismiss_glyph"
    const val TAG_CONSENT_TEXT = "appdna_paywall_consent_text"
    const val TAG_CTA_SUBTITLE = "appdna_paywall_cta_subtitle"
    const val TAG_CTA_SUBTITLE_BELOW = "appdna_paywall_cta_subtitle_below"
    const val TAG_TIMELINE_DISC = "appdna_paywall_timeline_disc"
    /** the rail's fading tail below the last disc. */
    const val TAG_TIMELINE_TAIL = "appdna_paywall_timeline_tail"
    const val TAG_TIMELINE_INLINE = "appdna_paywall_timeline_inline"
    const val TAG_STRUCK_INLINE = "appdna_paywall_plan_struck_inline"
    const val TAG_PRICE_TRAILING = "appdna_paywall_plan_price_trailing"
    const val TAG_BADGE_BOTTOM_BANNER = "appdna_paywall_plan_badge_bottom_banner"
    const val TAG_FOOTER_NOTE = "appdna_paywall_footer_note"
    const val TAG_RESTORE_TOP = "appdna_paywall_restore_top"
    const val TAG_RESTORE_FOOTER = "appdna_paywall_restore_footer"
    const val TAG_TEXT_LINK_DISMISS = "appdna_paywall_text_link_dismiss"
    const val TAG_FEATURES_TITLE = "appdna_paywall_features_title"
    const val TAG_FEATURE_CHIP = "appdna_paywall_feature_chip"

    private fun nonBlank(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    /** The consent line, or null for no checkbox. */
    fun consentText(cfg: PaywallSectionData?): String? = nonBlank(cfg?.purchase_chrome?.consent_text)

    /** Whether the CTA can be tapped: nothing in flight, a plan to buy, and the consent ticked when there is one. */
    fun ctaEnabled(isPurchasing: Boolean, hasPlan: Boolean, consentRequired: Boolean, consentGiven: Boolean): Boolean =
        !isPurchasing && hasPlan && (!consentRequired || consentGiven)

    /** The CTA's second line, or null for a one-line button. */
    fun ctaSubtitle(cfg: PaywallSectionData?): String? = nonBlank(cfg?.cta_look?.cta_subtitle)

    fun ctaSubtitleFontSize(cfg: PaywallSectionData?): Float = (cfg?.cta_look?.cta_subtitle_font_size ?: DEFAULT_SUBTITLE_FONT_SIZE).coerceIn(8f, 24f)

    /**
     * where the CTA's second line draws: `inside` the button under its label (unset, today's look) or `below`
     * the button, outside it, centred. Trimmed, any case; anything else is `inside`. Below the button its default ink is
     * the surface's readable ink at 60% (the page for the `cta` section, as its Restore link; the footer's fill for
     * `sticky_footer`). iOS `PaywallPurchaseElements.ctaSubtitlePosition`, console `ctaSubtitlePosition`.
     */
    fun ctaSubtitlePosition(cfg: PaywallSectionData?): String =
        if (cfg?.cta_look?.cta_subtitle_position?.trim()?.lowercase() == "below") "below" else "inside"

    /** The space between the button and a `below` second line. */
    const val CTA_SUBTITLE_BELOW_GAP = 8f

    /**
     * a paywall text weight as a number: `normal` / `regular` 400, `medium` 500, `semibold` 600, `bold` 700 (any
     * case); anything else, or unset, is [fallback]. iOS `paywallFontWeightValue`, console `paywallFontWeightValue`. The
     * fallbacks keep today's look: the `text_link` dismiss 400, a `text` extra button 500, a `filled` one 600.
     */
    fun fontWeightValue(raw: String?, fallback: Int): Int = when (raw?.lowercase()) {
        "normal", "regular" -> 400
        "medium" -> 500
        "semibold" -> 600
        "bold" -> 700
        else -> fallback
    }
    const val TEXT_LINK_DISMISS_WEIGHT = 400
    /** The `text_link` dismiss inside the CTA section: 8 under the button, on a 20 line (the console's text-sm `<p>`, margin-top 8). */
    const val TEXT_LINK_DISMISS_GAP = 8f
    const val TEXT_LINK_DISMISS_LINE = 20f

    /**
     * the `cta` section button's outline: `pointed` (trimmed, any case) is a hexagon whose ends are points at half
     * its height, [ctaPointDepth] in from each side; anything else, or unset, is `rounded` (its corner radius, today's).
     * iOS `PaywallPurchaseElements.ctaShape`, console `ctaShape`.
     */
    fun ctaShape(cfg: PaywallSectionData?): String =
        if (cfg?.cta_look?.cta_shape?.trim()?.lowercase() == "pointed") "pointed" else "rounded"

    /**
     * How far a pointed button's six corners are rounded: `cta_point_corner_radius` (0-24), never more than the slanted edges
     * have room for; 0 = sharp (unset, or not a pointed button). [unit] is one dp in the caller's units. iOS / console same.
     */
    fun ctaPointCornerRadius(cfg: PaywallSectionData?, width: Float, height: Float, unit: Float = 1f): Float {
        val raw = cfg?.cta_look?.cta_point_corner_radius?.takeIf { it.isFinite() && it > 0f } ?: return 0f
        if (ctaShape(cfg) != "pointed") return 0f
        return roundableCorner(raw.coerceAtMost(CTA_POINT_CORNER_MAX) * unit, width, height, CTA_POINT_DEPTH * unit)
    }

    /** [radius], or the most a hexagon of this size can round its corners by. */
    fun roundableCorner(radius: Float, width: Float, height: Float, maxDepth: Float): Float {
        val d = ctaPointDepth(width, height, maxDepth)
        if (d <= 0f || radius <= 0f) return 0f
        val half = height / 2f
        val room = kotlin.math.hypot(d, half) / (d / half + kotlin.math.tan(kotlin.math.atan2(half, d) / 2f))
        return minOf(radius, room)
    }
    const val CTA_POINT_CORNER_MAX = 24f

    /** `circle` (trimmed, any case), else `square` (today's 5dp rounded box). iOS / console same name. */
    fun consentCheckboxShape(looks: PaywallSectionLooks?): String =
        if (looks?.consent_checkbox_shape?.trim()?.lowercase() == "circle") "circle" else "square"

    /** the box's size in dp, clamped 16-40, default 22. */
    fun consentCheckboxSize(looks: PaywallSectionLooks?): Float = (looks?.consent_checkbox_size ?: 22f).coerceIn(16f, 40f)

    /** false only when authored false: the gated CTA is then drawn at full strength (still gated). */
    fun consentDimsCta(looks: PaywallSectionLooks?): Boolean = looks?.consent_dims_cta != false

    /** the UNTICKED ring's colour: `consent_checkbox_border_color` trimmed when non-blank, else null (the text ink at 50%). */
    fun consentRingColor(looks: PaywallSectionLooks?): String? = looks?.consent_checkbox_border_color?.trim()?.takeIf { it.isNotEmpty() }

    /** the ring's width in dp on both states, clamped 1-4, default 1.5. */
    fun consentRingWidth(looks: PaywallSectionLooks?): Float = (looks?.consent_checkbox_border_width ?: 1.5f).coerceIn(1f, 4f)

    /**
     * The space between the consent row and the CTA under it: `consent_gap` clamped 0-40; null when unset (8 dp, as
     * always). iOS / console same; pinned by `paywall_purchase_elements` (`consent_gap`).
     */
    fun consentGap(looks: PaywallSectionLooks?): Float? = looks?.consent_gap?.takeIf { it.isFinite() }?.coerceIn(0f, 40f)

    /**
     * the colours the gated CTA draws in while the unticked consent gates it: `cta_disabled_bg_color` (face) and
     * `cta_disabled_text_color` (label), each non-blank (trimmed), either alone; with either set the button is drawn in
     * them unfaded. null when neither is set (today's fade). iOS / console `ctaDisabledLook`.
     */
    data class CtaDisabledLook(val bg: String?, val text: String?)
    fun ctaDisabledLook(looks: PaywallSectionLooks?): CtaDisabledLook? {
        val bg = looks?.cta_disabled_bg_color?.trim()?.takeIf { it.isNotEmpty() }
        val text = looks?.cta_disabled_text_color?.trim()?.takeIf { it.isNotEmpty() }
        return if (bg == null && text == null) null else CtaDisabledLook(bg, text)
    }

    /**
     * the close / back control's backing shape: `ring` or `none` (trimmed, any case), else `disc` (today's).
     * iOS `PaywallPurchaseElements.dismissGlyphBackground`, console `dismissGlyphBackground`.
     */
    fun dismissGlyphBackground(raw: String?): String =
        raw?.trim()?.lowercase()?.replace("-", "_").let { if (it == "ring" || it == "none" || it == "rounded_square") it else "disc" }

    /**
     * a `rounded_square` backing's corner radius: `glyph_corner_radius` clamped 0-24; unset 10.
     * iOS `PaywallPurchaseElements.dismissCornerRadius`, console `dismissCornerRadius`.
     */
    fun dismissCornerRadius(raw: Float?): Float = raw?.takeIf { it.isFinite() }?.coerceIn(0f, 24f) ?: 10f

    /** the disc / rounded square's fill: `glyph_bg_color` trimmed when non-blank, else null (black at 0.3). */
    fun dismissFill(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }

    /**
     * a soft shadow / glow under the `cta` section's button: the onboarding button's keys and rule (
     * [ai.appdna.sdk.onboarding.ButtonShadowLook.resolve]): `button_shadow_color` turns it on; blur 0-40 (unset 8);
     * x / y -20-20 (unset 0 / 2). Decoded into [PaywallSectionLooks]. iOS `ctaShadow`, console `ctaShadow`.
     */
    internal fun ctaShadow(looks: PaywallSectionLooks?): ai.appdna.sdk.onboarding.ButtonShadowLook? =
        ai.appdna.sdk.onboarding.ButtonShadowLook.resolve(buildMap {
            looks?.button_shadow_color?.let { put("button_shadow_color", it) }
            looks?.button_shadow_blur?.let { put("button_shadow_blur", it) }
            looks?.button_shadow_x?.let { put("button_shadow_x", it) }
            looks?.button_shadow_y?.let { put("button_shadow_y", it) }
        })

    /** the close glyph: `ellipsis` (trimmed, any case), else `x`. */
    fun dismissGlyph(raw: String?): String = if (raw?.trim()?.lowercase() == "ellipsis") "ellipsis" else "x"

    /** The ring's stroke width, in dp. */
    const val DISMISS_RING_WIDTH = 1.5f

    /**
     * the `cta` section button's face height, `cta_height` clamped to 36-80 dp (a chunky edge adds below it; a
     * second line inside makes it a minimum). Null when unset: the renderer keeps `cta.height`, else 56 dp, as before.
     * iOS `PaywallPurchaseElements.ctaHeight`, console `ctaHeight`.
     */
    fun ctaHeight(cfg: PaywallSectionData?): Float? =
        cfg?.cta_look?.cta_height?.takeIf { it.isFinite() }?.coerceIn(36f, 80f)

    /** How far in from each side a pointed end's point sits, in dp. */
    const val CTA_POINT_DEPTH = 14f

    /** A pointed end's depth for a button this size: [max] (14 dp), never more than half its height or a quarter of its width. */
    fun ctaPointDepth(width: Float, height: Float, max: Float = CTA_POINT_DEPTH): Float =
        minOf(max, height / 2f, width / 4f).coerceAtLeast(0f)

    /**
     * the `cta` section button's chunky "3D" bottom edge, by the onboarding button's own rule
     * (`ChunkyEdge.button`): `border_bottom_width` (> 0, clamped to 16) in `border_bottom_color`, else the fill darkened
     * 20%; disabled = flat, in the fill colour. Null = the flat button. iOS / console the same.
     */
    fun ctaChunkyEdge(cfg: PaywallSectionData?, fillHex: String, disabled: Boolean): ai.appdna.sdk.onboarding.ChunkyEdge.Resolved? =
        ai.appdna.sdk.onboarding.ChunkyEdge.button(
            mapOf("border_bottom_width" to cfg?.cta_look?.border_bottom_width, "border_bottom_color" to cfg?.cta_look?.border_bottom_color),
            fillHex, disabled,
        )

    fun consentFontSize(cfg: PaywallSectionData?): Float = (cfg?.purchase_chrome?.consent_font_size ?: DEFAULT_CONSENT_FONT_SIZE).coerceIn(9f, 20f)

    /**
     * Where the CTA section's Restore link goes: `above` / `below` the CTA (today), `top_right` (the top corner, beside
     * a top-right close) or `footer_row` (the right of the row under the CTA). Anything else is `below`.
     */
    fun restorePlacement(cfg: PaywallSectionData?): String =
        when (cfg?.restore_position?.trim()?.lowercase()?.replace("-", "_")) {
            "above" -> "above"
            "top_right", "top" -> "top_right"
            "footer_row", "footer" -> "footer_row"
            else -> "below"
        }

    /** The top-corner Restore's distance from the end edge: beside a top-right close (its side inset + its box + 8), else 16. */
    fun topRestoreTrailingInset(closeOnRight: Boolean, close: PaywallCloseGeometry): Float = if (closeOnRight) (close.side + close.box + 8).toFloat() else 16f

    /** The footer note chip's text, or null for none. */
    fun footerNoteText(cfg: PaywallSectionData?): String? = nonBlank(cfg?.purchase_chrome?.footer_note_text)

    /** Whether the row under the CTA draws: a note chip, or Restore placed there. */
    fun hasFooterRow(cfg: PaywallSectionData?): Boolean =
        footerNoteText(cfg) != null || (restorePlacement(cfg) == "footer_row" && cfg?.show_restore == true)

    /**
     * `segmented_toggle`'s width: `hug` sizes the control to its plan names and centres it, anything else (or nothing)
     * is `fill`, the full row it has always taken. Pinned by `dto_parsing/paywall_purchase_elements` (`segmented_width`).
     */
    fun segmentedWidth(cfg: PaywallSectionData?): String = if (cfg?.segmented?.segmented_width?.trim()?.lowercase() == "hug") "hug" else "fill"

    /**
     * the segmented capsule control's size: `segmented_height` 24-64 (the whole control; each segment fills it
     * inside the 3dp track inset) and `segmented_font_size` 10-24 (the plan names). Null each when unset. The Material
     * row is not resized. iOS / console same; pinned by `paywall_purchase_elements` (`segmented_size`).
     */
    fun segmentedSize(cfg: PaywallSectionData?): Pair<Float?, Float?> =
        cfg?.segmented?.segmented_height?.takeIf { it.isFinite() }?.coerceIn(24f, 64f) to cfg?.segmented?.segmented_font_size?.takeIf { it.isFinite() }?.coerceIn(10f, 24f)

    /** the plan name's colour (or null) and size (or null) for one selection state. */
    data class PlanNameState(val color: String?, val size: Float?)

    /**
     * the plan NAME's type for a selection state, from the plans section: `selected_name_color` /
     * `selected_name_font_size` on the selected plan, `unselected_name_color` / `unselected_name_font_size` on the others
     * (colour trimmed, non-blank; size clamped 8-48). Null each when unset (today's name). A plan's own `label_color` /
     * `label_font_size` still wins ([planLabelLook]). iOS / console same; pinned by `paywall_purchase_elements`
     * (`plan_name_state`).
     */
    fun planNameState(looks: PaywallSectionLooks?, selected: Boolean): PlanNameState {
        val color = (if (selected) looks?.selected_name_color else looks?.unselected_name_color)?.trim()?.takeIf { it.isNotEmpty() }
        val size = (if (selected) looks?.selected_name_font_size else looks?.unselected_name_font_size)?.takeIf { it.isFinite() }?.coerceIn(8f, 48f)
        return PlanNameState(color, size)
    }

    /** the review stars' size (or null) and whether earned stars are outlines. */
    data class ReviewStarLook(val size: Float?, val outline: Boolean)

    /**
     * the review stars' look on a `social_proof` (app rating) or `reviews_carousel` section: `star_size` clamped
     * 8-40 (null = each surface's own size) and `star_style` `outline` (trimmed, any case) drawing every earned star as an
     * outline in the star colour; anything else = today's filled stars. iOS / console same; pinned by
     * `paywall_purchase_elements` (`review_stars`).
     */
    fun reviewStarLook(looks: PaywallSectionLooks?): ReviewStarLook =
        ReviewStarLook(
            looks?.star_size?.takeIf { it.isFinite() }?.coerceIn(8f, 40f),
            looks?.star_style?.trim()?.lowercase() == "outline",
        )

    /** a review star (social proof / reviews carousel), for the render tests. */
    const val TAG_REVIEW_STAR = "appdna_paywall_review_star"

    /** a plan's own name type: colour (or null), size (or null), CSS weight (or null). */
    data class PlanLabelLook(val color: String?, val size: Float?, val weight: Int?)

    /**
     * a plan's own name type on its card: `label_color` (trimmed, non-blank), `label_font_size` (8-48) and
     * `label_font_weight` (`regular`/`normal` 400, `medium` 500, `semibold` 600, `bold` 700, any case; anything else is
     * ignored). Each wins over the section's `elements.label` style and the selected / unselected text colour. Null when
     * none resolves (today's name). iOS / console same; pinned by `paywall_purchase_elements` (`plan_label`).
     */
    fun planLabelLook(plan: PaywallPlan?, state: PlanNameState? = null): PlanLabelLook? {
        val color = plan?.label_color?.trim()?.takeIf { it.isNotEmpty() } ?: state?.color
        val size = plan?.label_font_size?.takeIf { it.isFinite() }?.coerceIn(8f, 48f) ?: state?.size
        val weight = fontWeightValue(plan?.label_font_weight, 0).takeIf { it > 0 }
        return if (color == null && size == null && weight == null) null else PlanLabelLook(color, size, weight)
    }

    /**
     * a plan's own PRICE weight on its card: `price_font_weight` (`regular`/`normal` 400, `medium` 500, `semibold` 600,
     * `bold` 700, any case). It wins over the section's `elements.price` weight, as `price_color` wins over its colour.
     * Null when unset or unknown (today's price). iOS / console same; pinned by `paywall_purchase_elements`
     * (`plan_price_weight`).
     */
    fun planPriceWeight(plan: PaywallPlan?): Int? = fontWeightValue(plan?.price_font_weight, 0).takeIf { it > 0 }

    /** The section's price style with [planPriceWeight] merged over it; the section style itself when unset. */
    fun planPriceStyle(base: androidx.compose.ui.text.TextStyle, plan: PaywallPlan?): androidx.compose.ui.text.TextStyle =
        planPriceWeight(plan)?.let { base.merge(androidx.compose.ui.text.TextStyle(fontWeight = androidx.compose.ui.text.font.FontWeight(it))) } ?: base

    /**
     * a `hug` capsule control's per-segment padding: `segmented_padding` (4-32 dp) on each side of a plan name, so
     * the control is as wide as the names plus twice it. Null when unset (18). A `fill` control shares the row and has
     * none. Decoded into [PaywallSectionLooks]. iOS / console same; pinned by `paywall_purchase_elements`
     * (`segmented_padding`).
     */
    fun segmentedPadding(looks: PaywallSectionLooks?): Float? = looks?.segmented_padding?.takeIf { it.isFinite() }?.coerceIn(4f, 32f)

    /**
     * `segmented_font_weight` (`regular`/`normal` 400, `medium` 500, `semibold` 600, `bold` 700, any case) draws
     * EVERY plan name on the capsule control at that weight; null when unset or unknown (selected semibold, others medium,
     * as before). Decoded into [PaywallSectionLooks]. iOS / console same; pinned by `paywall_purchase_elements`
     * (`segmented_weight`).
     */
    fun segmentedFontWeight(looks: PaywallSectionLooks?): Int? =
        fontWeightValue(looks?.segmented_font_weight, 0).takeIf { it != 0 }

    /**
     * A `guarantee` section's look. `guarantee_layout` (trimmed, any case): `stacked` (unset, today's look) is the 28dp
     * icon in the accent above a tinted capsule; `inline` is ONE centred row: the icon at `font_size + 4` in `icon_color`
     * (else the accent), then the text at `font_size` (8-40, default 13) in `text_color` (else the page ink), no
     * capsule. Accent `accent_color`, default #22C55E. iOS / console same; pinned by `paywall_purchase_elements`
     * (`guarantee_look`).
     */
    data class GuaranteeLook(val inline: Boolean, val symbol: String, val iconSize: Float, val iconHex: String, val fontSize: Float, val textHex: String?)

    fun guaranteeLook(cfg: PaywallSectionData?, looks: PaywallSectionLooks?): GuaranteeLook {
        val raw = looks?.guarantee_layout?.trim()?.lowercase().orEmpty()
        val accent = cfg?.accent_color?.trim()?.takeIf { it.isNotEmpty() } ?: "#22C55E"
        val symbol = GuaranteeIcon.symbol(cfg?.icon)
        if (raw != "inline") return GuaranteeLook(false, symbol, 28f, accent, 12f, null)
        val size = cfg?.font_size?.takeIf { it.isFinite() }?.coerceIn(8f, 40f) ?: 13f
        return GuaranteeLook(true, symbol, size + 4f, cfg?.icon_color?.trim()?.takeIf { it.isNotEmpty() } ?: accent, size,
            cfg?.text_color?.trim()?.takeIf { it.isNotEmpty() })
    }

    /** an icon-disc timeline step's body size: `item_subtitle_font_size` clamped 10-24; unset = 14, as before. */
    fun timelineSubtitleSize(cfg: PaywallSectionData?): Float =
        cfg?.item_subtitle_font_size?.takeIf { it.isFinite() }?.coerceIn(10f, 24f) ?: 14f

    /** `price_layout: trailing_stacked` (plans section): the price at the row's trailing edge, its period beneath. */
    fun isTrailingStackedPrice(layout: String?): Boolean = layout?.trim()?.lowercase()?.replace("-", "_") == "trailing_stacked"

    /**
     * How a plan card's row lines its columns up: `top` when the price is `trailing_stacked` (the price column tops out
     * with the plan's name, as the console's `items-start` row draws it), else `center`. Fixture
     * `dto_parsing/paywall_plan_price_alignment`.
     */
    /**
     * Whether a paywall draws the grab handle at its top centre: only for the `swipe_down` dismiss, and unless the author
     * turned it off (`dismiss.show_grab_handle: false`; unset = on, today's look). Console `showsGrabHandle`; fixture
     * `dto_parsing/paywall_grab_handle`.
     */
    fun showsGrabHandle(style: String?, showGrabHandle: Boolean?): Boolean =
        style?.trim()?.lowercase() == "swipe_down" && showGrabHandle != false

    const val TAG_GRAB_HANDLE = "paywall.grab_handle"

    fun planRowAlignment(priceLayout: String?): String = if (isTrailingStackedPrice(priceLayout)) "top" else "center"

    /**
     * A features section's rows for the selected plan. `plan_filter: included` keeps the rows whose text the plan's
     * `features` names (trimmed, any case); `excluded` keeps the others and marks them excluded. No filter, or a plan
     * with no `features` list, returns the rows as authored. Plain strings become excluded rich rows when excluded.
     */
    fun planFeatureRows(
        features: List<String>,
        items: List<PaywallGenericItem>?,
        filter: String?,
        planFeatures: List<String>?,
    ): Pair<List<String>, List<PaywallGenericItem>?> {
        val mode = filter?.trim()?.lowercase()
        if ((mode != "included" && mode != "excluded") || planFeatures.isNullOrEmpty()) return features to items
        fun key(s: String?) = (s ?: "").trim().lowercase()
        val set = planFeatures.map { key(it) }.toSet()
        val wantIn = mode == "included"
        val strings = features.filter { set.contains(key(it)) == wantIn }
        val kept = items.orEmpty().filter { set.contains(key(it.text ?: it.title ?: it.label)) == wantIn }
        if (!wantIn) {
            return emptyList<String>() to (strings.map { PaywallGenericItem(text = it, included = false) } + kept.map { it.copy(included = false) })
        }
        return strings to (if (items == null) null else kept)
    }

    /**
     * Whether [section] is a plan-bound `features` list the selected plan leaves empty: it draws nothing, its heading
     * included, so it takes no box either (the console renders no wrapper for it).
     */
    fun planBoundEmpty(section: PaywallSection, config: PaywallConfig, selectedPlanId: String?): Boolean {
        if (section.type != "features" || section.data?.plan_filter == null) return false
        val rows = planFeatureRows(section.data.features.orEmpty(), section.data.items, section.data.plan_filter, selectedPlanFeatures(config, selectedPlanId))
        return rows.first.isEmpty() && rows.second.isNullOrEmpty()
    }

    /** The selected plan's `features` (the plans section's list, else the root list), for a plan-bound features section. */
    fun selectedPlanFeatures(config: PaywallConfig, selectedPlanId: String?): List<String>? =
        (config.sections.firstOrNull { it.type == "plans" }?.data?.plans?.takeIf { it.isNotEmpty() } ?: config.plans.orEmpty())
            .firstOrNull { it.id == selectedPlanId }?.features

    /** "start" / "end" for a left / right text alignment (the text is a full-width block at that edge), else null. iOS `PaywallBlockAlignment`. */
    fun blockEdge(alignment: String?): String? = when (alignment?.trim()?.lowercase()) {
        "left", "leading", "start" -> "start"
        "right", "trailing", "end" -> "end"
        else -> null
    }

    /**
     * Whether the `text_link` dismiss ("No thanks") is drawn: the style is `text_link`, and no CTA section already offers
     * a dismiss of its own (an extra button with `action: dismiss`) — one paywall, one "No thanks". iOS / console same.
     */
    fun drawsTextLinkDismiss(style: String?, config: PaywallConfig): Boolean =
        style == "text_link" &&
            config.sections.filter { it.type == "cta" }.none { s -> s.data?.extra_buttons.orEmpty().any { it.action == "dismiss" } }

    /**
     * Plans `radio_position`: `leading` draws the selection circle before the plan's text, centred on the row, in the
     * layouts that draw it at a row end (`vertical_stack`, `grouped_list`); `none` draws none (the card shows the
     * selection); anything else trails, as before. iOS / console same.
     */
    fun radioPosition(cfg: PaywallSectionData?): String = when (cfg?.plan_indicator?.radio_position?.trim()?.lowercase()) {
        "leading" -> "leading"
        "none" -> "none"
        else -> "trailing"
    }

    /** The circle's authored colours: `radio_color` fills the selected one, `radio_unselected_color` rings the rest. */
    fun radioColors(cfg: PaywallSectionData?): Pair<String?, String?> = nonBlank(cfg?.plan_indicator?.radio_color) to nonBlank(cfg?.plan_indicator?.radio_unselected_color)

    /**
     * `carousel_cards` `carousel_card_layout: name_row`: the plan's image (else icon) beside a large name, its description
     * under them, left-aligned; no price and no selection circle. Anything else is the centred `stacked` card.
     */
    fun carouselCardLayout(cfg: PaywallSectionData?): String =
        if (cfg?.carousel_card_layout?.trim()?.lowercase()?.replace("-", "_") == "name_row") "name_row" else "stacked"

    /** The `text_link` dismiss's words: the authored `dismiss.text` (trimmed), else "No thanks". iOS / console same. */
    fun textLinkDismissText(text: String?): String = nonBlank(text) ?: "No thanks"

    /** A `minimal` testimonial's author pill colour (`author_bg_color`), or null for the "— name" caption. */
    fun testimonialAuthorPill(cfg: PaywallSectionData?): String? = nonBlank(cfg?.author_bg_color)

    /**
     * Where the `text_link` dismiss ink comes from: the authored `dismiss.color` ("authored" to it); else, with a pinned
     * panel on the cta section, read off that PANEL ("panel" to its colour); else off the page ("page" to null).
     */
    fun textLinkDismissInk(dismissColor: String?, cta: PaywallSectionData?): Pair<String, String?> {
        nonBlank(dismissColor)?.let { return "authored" to it }
        pinnedPanel(cta)?.let { return "panel" to it.first }
        return "page" to null
    }

    /** A features section's heading ("What's included"), or null for none. */
    fun featuresTitle(cfg: PaywallSectionData?): String? = nonBlank(cfg?.title)

    /**
     * a features list's layout: `feature_columns` (the rich items in a grid; below 2 is one column) and
     * `feature_gap` (between rows and columns, default 12), as iOS `PaywallFeatureLayout.resolve` reads them.
     */
    fun featureLayout(cfg: PaywallSectionData?): Pair<Int, Float> =
        (cfg?.feature_columns ?: 1).coerceAtLeast(1) to (cfg?.feature_gap ?: 12f)

    /** `layout_type: chips`: the rows as wrapping pills. */
    fun isChipsLayout(cfg: PaywallSectionData?): Boolean = featuresListLayout(cfg) == "chips"

    /** A features chip's box: one text line, its padding and the gap between chips. */
    data class FeatureChipBox(val line: Float, val height: Float, val padV: Float, val padH: Float, val gap: Float)

    /**
     * A features chip's box (`layout_type: chips`): ONE line of its text (1.2 x the item size, 14 unset) with 8 above and
     * below and 14 each side, the ring drawn on its edge, chips 8 apart both ways. iOS `PaywallFeatureChips` draws this;
     * console `featureChipBox`; pinned by `paywall_purchase_elements` (`feature_chip_box`).
     */
    fun featureChipBox(size: Float?): FeatureChipBox {
        val s = size?.takeIf { it.isFinite() && it > 0f } ?: 14f
        val line = Math.round(s * 1.2f * 100f) / 100f
        return FeatureChipBox(line, Math.round((line + 16f) * 100f) / 100f, 8f, 14f, 8f)
    }

    /**
     * a features section's `layout_type`, trimmed and case-folded: `chips`, `centered` (also `center` /
     * `centred`: every row centred in the section, its text centre-aligned), else `list`. iOS
     * `PaywallPurchaseElements.featuresListLayout`; shared fixture `dto_parsing/paywall_features_list_layout`.
     */
    fun featuresListLayout(cfg: PaywallSectionData?): String = when (cfg?.layout_type?.trim()?.lowercase()) {
        "chips" -> "chips"
        "centered", "center", "centred" -> "centered"
        else -> "list"
    }

    /**
     * the icon-disc glyphs' style: `icon_style: outline` (trimmed, any case) draws each item's outline icon
     * (`Icons.Outlined`); anything else or unset is `filled` (today's `Icons.Filled`). iOS / console same; pinned by
     * `paywall_purchase_elements` (`timeline_icon_style`).
     */
    fun timelineIconStyle(cfg: PaywallSectionData?): String = iconStyle(cfg?.timeline_look?.icon_style)

    /**
     * Which glyph an icon-disc timeline draws for an item: `lucide` (Lucide's own outline glyph) when the style is
     * `outline` and the name is a Lucide name, as the console draws it; `outline` (the Material outlined twin) for an
     * outline name Lucide does not have; else `filled`. Shared fixture `paywall_purchase_elements` (`timeline_icon_glyph`).
     */
    fun timelineIconGlyph(icon: String?, cfg: PaywallSectionData?): String = when {
        timelineIconStyle(cfg) != "outline" -> "filled"
        timelineLucideOutline(icon, cfg) != null -> "lucide"
        else -> "outline"
    }

    /** The Lucide outline glyph an icon-disc timeline item draws ([timelineIconGlyph] `lucide`), else null. */
    fun timelineLucideOutline(icon: String?, cfg: PaywallSectionData?): androidx.compose.ui.graphics.vector.ImageVector? =
        if (timelineIconStyle(cfg) != "outline") null
        else icon?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { ai.appdna.sdk.core.LucideIconMapping.lucideVector(it) }

    /** the cta footer note chip icon, the same choice (`footer_note_icon_style`); pinned by `footer_note_icon_style`. */
    fun footerNoteIconStyle(cfg: PaywallSectionData?): String = iconStyle(cfg?.purchase_chrome?.footer_note_icon_style)

    /** A help glyph after the footer note chip: (icon, colour hex or null, url or null); null without an icon. iOS / console same; pinned by `footer_note_help`. */
    data class FooterNoteHelp(val icon: String, val colorHex: String?, val url: String?)
    fun footerNoteHelp(cfg: PaywallSectionData?): FooterNoteHelp? {
        val icon = nonBlank(cfg?.purchase_chrome?.footer_note_help_icon) ?: return null
        return FooterNoteHelp(icon, nonBlank(cfg?.purchase_chrome?.footer_note_help_color), nonBlank(cfg?.purchase_chrome?.footer_note_help_url))
    }
    /**
     * The help glyph drawn as Lucide's own outline when the chip is outlined and the name is a Lucide glyph, as the
     * console draws it; null otherwise (the icon tables draw it). Material's outlined `help` is a FILLED disc with a
     * question mark, so an outlined `help-circle` drew solid.
     */
    fun footerHelpLucideOutline(help: FooterNoteHelp, cfg: PaywallSectionData?): androidx.compose.ui.graphics.vector.ImageVector? =
        if (footerNoteIconStyle(cfg) != "outline") null
        else ai.appdna.sdk.core.LucideIconMapping.lucideVector(help.icon.trim().lowercase())

    const val FOOTER_NOTE_HELP_SIZE = 16f
    const val FOOTER_NOTE_HELP_GAP = 10f
    const val TAG_FOOTER_HELP = "appdna_paywall_footer_help"
    const val TAG_TIMELINE_LUCIDE_GLYPH = "appdna_paywall_timeline_lucide_glyph"

    /** `outline` (trimmed, any case), else `filled`: the one rule both icon-style keys use. */
    fun iconStyle(raw: String?): String = if (raw?.trim()?.lowercase() == "outline") "outline" else "filled"

    fun isIconDisc(cfg: PaywallSectionData?): Boolean = cfg?.timeline_look?.marker_style?.trim()?.lowercase() == "icon_disc"

    fun discSize(cfg: PaywallSectionData?): Float = (cfg?.timeline_look?.disc_size ?: DEFAULT_DISC_SIZE).coerceIn(16f, 72f)

    fun connectorWidth(cfg: PaywallSectionData?): Float = (cfg?.timeline_look?.connector_width ?: DEFAULT_CONNECTOR_WIDTH).coerceIn(1f, 16f)

    /** The solid connector colour: `line_color`, else the console's `connector_color`; null = the page's ink. */
    fun connectorHex(cfg: PaywallSectionData?): String? = nonBlank(cfg?.line_color) ?: nonBlank(cfg?.timeline_look?.connector_color)

    /** The connector's gradient stops (colour, 0..1), top to bottom, when two or more are coloured; else null. */
    fun connectorStops(cfg: PaywallSectionData?): List<Pair<String, Double>>? {
        val stops = cfg?.timeline_look?.connector_gradient?.stops.orEmpty().mapNotNull { s ->
            val c = nonBlank(s.color) ?: return@mapNotNull null
            c to ((s.position ?: 0.0) / 100.0).coerceIn(0.0, 1.0)
        }
        return stops.takeIf { it.size >= 2 }
    }

    /** the rail's tail below the last disc: `connector_tail` clamped 0-120 (unset 0 = none); [PaywallSectionLooks]. */
    fun connectorTail(looks: PaywallSectionLooks?): Float = looks?.connector_tail?.takeIf { it.isFinite() }?.coerceIn(0f, 120f) ?: 0f

    /**
     * the tail's colour (it fades from this to transparent): the gradient's last stop, else the solid connector,
     * else null (the faint ink, as the rail). iOS / console same; pinned by `paywall_purchase_elements` (`timeline_tail`).
     */
    fun connectorTailHex(cfg: PaywallSectionData?): String? = connectorStops(cfg)?.lastOrNull()?.first ?: connectorHex(cfg)

    /** `title_inline: true` draws an icon-disc item's title and subtitle as one paragraph ([PaywallSectionLooks]). */
    fun timelineTitleInline(looks: PaywallSectionLooks?): Boolean = looks?.title_inline == true

    /**
     * where a stacked plan card draws its struck original price: `before_subtitle` (trimmed, any case, hyphens
     * normalised) when the section's `plan_display_style` is unset, `vertical_stack` or `stack`; else `with_price`.
     * iOS / console same; pinned by `paywall_purchase_elements` (`strike_position`).
     */
    fun strikethroughPosition(cfg: PaywallSectionData?, looks: PaywallSectionLooks?): String {
        val p = looks?.strikethrough_position?.trim()?.lowercase()?.replace('-', '_') ?: ""
        val style = cfg?.plan_display_style?.trim()?.lowercase() ?: ""
        return if (p == "before_subtitle" && (style.isEmpty() || style == "vertical_stack" || style == "stack")) "before_subtitle" else "with_price"
    }

    /** The status colour both timeline looks use. */
    fun statusHex(status: String?, cfg: PaywallSectionData?): String = when (status) {
        "completed" -> cfg?.completed_color ?: "#22C55E"
        "current" -> cfg?.current_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
        else -> cfg?.upcoming_color ?: "#666666"
    }

    /** A disc's fill: the item's `icon_bg_color`, else its `color`, else its status colour. */
    fun discFillHex(item: PaywallGenericItem, cfg: PaywallSectionData?): String =
        nonBlank(item.icon_bg_color) ?: nonBlank(item.color) ?: statusHex(item.status, cfg)

    /** The glyph's colour on the disc (default white). */
    fun discIconHex(item: PaywallGenericItem): String = nonBlank(item.icon_color) ?: "#FFFFFF"

    /**
     * An icon-disc timeline's step gap: `step_gap` clamped 0-48; unset = 18, or 10 with `compact: true`.
     * iOS / console same; pinned by `paywall_purchase_elements` (`timeline_step_gap`).
     */
    fun timelineStepGap(cfg: PaywallSectionData?): Float =
        cfg?.timeline_look?.step_gap?.takeIf { it.isFinite() }?.coerceIn(0f, 48f) ?: if (cfg?.compact == true) 10f else 18f

    /**
     * A disc's ring: the item's `icon_border_color` (trimmed, non-blank) drawn inside the disc's edge, the section's
     * `disc_border_width` wide (clamped 0.5-4, unset 1); null = no ring. iOS / console same; pinned by `timeline_disc_ring`.
     */
    fun discRing(item: PaywallGenericItem, cfg: PaywallSectionData?): Pair<String, Float>? {
        val hex = nonBlank(item.icon_border_color) ?: return null
        val w = cfg?.timeline_look?.disc_border_width?.takeIf { it.isFinite() } ?: 1f
        return hex to w.coerceIn(0.5f, 4f)
    }
}

/**
 * The checkbox row above the CTA. The box toggles; with no link in the text the whole row toggles, with a link the
 * link opens and only the box toggles (a tap on the words must not do two things). iOS: `PaywallConsentRow`.
 */
@Composable
internal fun PaywallConsentRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    cfg: PaywallSectionData?,
    accentHex: String,
    pageHex: String?,
    looks: PaywallSectionLooks? = null,
) {
    // the authored box: a circle or the 5dp rounded square, at its size (default 22).
    val boxSize = PaywallPurchaseElements.consentCheckboxSize(looks)
    val boxShape = if (PaywallPurchaseElements.consentCheckboxShape(looks) == "circle") CircleShape else RoundedCornerShape(5.dp)
    val ink = cfg?.purchase_chrome?.consent_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        ?: PaywallTextDefaults.readable(pageHex)
    val boxHex = cfg?.purchase_chrome?.consent_checkbox_color?.takeIf { it.isNotBlank() } ?: accentHex
    val box = StyleEngine.parseColor(boxHex)
    val linkColor = cfg?.purchase_chrome?.consent_link_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: box
    val hasLink = Regex("""\[[^]]+]\([^)]+\)""").containsMatchIn(text)
    val annotated = buildAnnotatedStringWithLinks(text, linkColor)
    val context = androidx.compose.ui.platform.LocalContext.current
    val plain = text.replace(Regex("""\[([^]]+)]\([^)]+\)"""), "$1")
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 4.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .testTag(PaywallPurchaseElements.TAG_CONSENT_BOX)
                .size(boxSize.dp)
                .clip(boxShape)
                .background(if (checked) box else Color.Transparent)
                // the authored ring: the unticked colour (else the ink at 50%) and the width on both states.
                .border(PaywallPurchaseElements.consentRingWidth(looks).dp,
                    if (checked) box else PaywallPurchaseElements.consentRingColor(looks)?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.5f),
                    boxShape)
                .clickable { onCheckedChange(!checked) }
                .semantics {
                    role = Role.Checkbox
                    selected = checked
                    contentDescription = plain
                },
        ) {
            if (checked) {
                Text(
                    text = "✓",
                    color = PaywallTextDefaults.readable(boxHex),
                    fontSize = (boxSize * 14f / 22f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        androidx.compose.foundation.text.ClickableText(
            text = annotated,
            style = PaywallTextPitch.pitched(TextStyle(color = ink, fontSize = PaywallPurchaseElements.consentFontSize(cfg).sp, textAlign = TextAlign.Start), "cta.consent"),
            modifier = Modifier.weight(1f).testTag(PaywallPurchaseElements.TAG_CONSENT_TEXT),
            onClick = { offset ->
                val link = annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                when {
                    link != null -> ai.appdna.sdk.core.URLSafety.open(context, link.item)
                    !hasLink -> onCheckedChange(!checked)
                }
            },
        )
    }
}

/** The CTA's second line, under its label. */
@Composable
internal fun PaywallCtaSubtitle(text: String, color: Color, fontSize: Float, below: Boolean = false) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize.sp,
        style = PaywallTextPitch.local("cta.subtitle"),
        textAlign = TextAlign.Center,
        modifier = if (below) {
            // a line of its own under the button: the row's width, centred, its own tag.
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(PaywallPurchaseElements.TAG_CTA_SUBTITLE_BELOW)
        } else {
            Modifier.testTag(PaywallPurchaseElements.TAG_CTA_SUBTITLE)
        },
    )
}

/**
 * The timeline's `icon_disc` look: each item an icon in a filled disc, joined by a solid or gradient connector, with
 * its title and subtitle beside it. Vertical only. iOS: `PaywallIconDiscTimeline`.
 */
@Composable
internal fun PaywallIconDiscTimeline(
    items: List<PaywallGenericItem>,
    cfg: PaywallSectionData?,
    pageHex: String?,
    loc: (String, String) -> String,
    modifier: Modifier = Modifier,
    /** `connector_tail` lives here. */
    looks: PaywallSectionLooks? = null,
) {
    val tail = PaywallPurchaseElements.connectorTail(looks)
    val tailColor = PaywallPurchaseElements.connectorTailHex(cfg)?.let { StyleEngine.parseColor(it) }
    val disc = PaywallPurchaseElements.discSize(cfg)
    val width = PaywallPurchaseElements.connectorWidth(cfg)
    val showLine = cfg?.show_line ?: true
    val gap = PaywallPurchaseElements.timelineStepGap(cfg).dp
    val ink = PaywallTextDefaults.readable(pageHex)
    val titleColor = cfg?.timeline_look?.title_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink
    val subtitleColor = cfg?.timeline_look?.subtitle_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        ?: ink.copy(alpha = 0.7f)
    val titleSize = cfg?.timeline_look?.title_font_size ?: 16f
    val segments = (items.size - 1).coerceAtLeast(1)
    val stops = PaywallPurchaseElements.connectorStops(cfg)
    val solid = PaywallPurchaseElements.connectorHex(cfg)?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.25f)
    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val isLast = index == items.size - 1
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(disc.dp).fillMaxHeight(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .testTag(PaywallPurchaseElements.TAG_TIMELINE_DISC)
                            .size(disc.dp)
                            .clip(CircleShape)
                            .background(StyleEngine.parseColor(PaywallPurchaseElements.discFillHex(item, cfg)))
                            // The item's ring, inside the disc's edge (iOS / console same).
                            .then(PaywallPurchaseElements.discRing(item, cfg)?.let { (hex, w) ->
                                Modifier.border(w.dp, StyleEngine.parseColor(hex), CircleShape)
                            } ?: Modifier),
                    ) {
                        val lucide = PaywallPurchaseElements.timelineLucideOutline(item.icon, cfg)
                        if (lucide != null) {
                            // `icon_style: outline` on a Lucide name: Lucide's own outline glyph, as the console draws it.
                            androidx.compose.material3.Icon(imageVector = lucide, contentDescription = null,
                                modifier = Modifier.size((disc * 0.5f).dp).testTag(PaywallPurchaseElements.TAG_TIMELINE_LUCIDE_GLYPH),
                                tint = StyleEngine.parseColor(PaywallPurchaseElements.discIconHex(item)))
                        } else ai.appdna.sdk.core.NamedIcon.reference(item.icon, PaywallPurchaseElements.discIconHex(item), disc * 0.5f)?.let { ref ->
                            ai.appdna.sdk.core.IconView(ref = ref, defaultSize = disc * 0.5f,
                                outline = PaywallPurchaseElements.timelineIconStyle(cfg) == "outline")
                        }
                    }
                    if (showLine && !isLast) {
                        Box(
                            modifier = Modifier
                                .width(width.dp)
                                .weight(1f)
                                .drawBehind {
                                    if (stops != null) {
                                        // Segment `index` shows only its own slice of the whole rail's gradient.
                                        drawRect(
                                            Brush.verticalGradient(
                                                colorStops = stops.map { it.second.toFloat() to StyleEngine.parseColor(it.first) }.toTypedArray(),
                                                startY = -index * size.height,
                                                endY = (segments - index) * size.height,
                                            ),
                                        )
                                    } else {
                                        drawRect(solid)
                                    }
                                },
                        )
                    }
                    // the rail continues below the last disc, fading out (iOS / console same).
                    if (showLine && isLast && tail > 0f) {
                        val from = tailColor ?: solid
                        Box(
                            modifier = Modifier
                                .testTag(PaywallPurchaseElements.TAG_TIMELINE_TAIL)
                                .width(width.dp)
                                .height(tail.dp)
                                .background(Brush.verticalGradient(listOf(from, from.copy(alpha = 0f)))),
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = ((disc - titleSize * 1.25f) / 2f).coerceAtLeast(0f).dp)
                        .padding(bottom = if (isLast) 0.dp else gap),
                ) {
                    val title = item.title?.takeIf { it.isNotEmpty() }
                    val subtitle = item.subtitle?.takeIf { it.isNotEmpty() }
                    if (PaywallPurchaseElements.timelineTitleInline(looks)) {
                        // one paragraph: the title in its type, then the subtitle after it (iOS / console same).
                        if (title != null || subtitle != null) {
                            val para = androidx.compose.ui.text.buildAnnotatedString {
                                title?.let {
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = titleColor, fontSize = titleSize.sp,
                                        fontWeight = resolveWeight(cfg?.timeline_look?.title_font_weight, FontWeight.SemiBold)))
                                    append(loc("timeline.$index.title", it)); pop()
                                    if (subtitle != null) append(" ")
                                }
                                subtitle?.let {
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = subtitleColor, fontSize = PaywallPurchaseElements.timelineSubtitleSize(cfg).sp))
                                    append(loc("timeline.$index.subtitle", it)); pop()
                                }
                            }
                            Text(text = para, modifier = Modifier.testTag(PaywallPurchaseElements.TAG_TIMELINE_INLINE))
                        }
                    } else {
                        title?.let {
                            Text(
                                text = loc("timeline.$index.title", it),
                                color = titleColor,
                                fontSize = titleSize.sp,
                                style = PaywallTextPitch.local("timeline.title@icon_disc"),
                                fontWeight = resolveWeight(cfg?.timeline_look?.title_font_weight, FontWeight.SemiBold),
                            )
                        }
                        subtitle?.let {
                            Text(text = loc("timeline.$index.subtitle", it), color = subtitleColor, fontSize = PaywallPurchaseElements.timelineSubtitleSize(cfg).sp, style = PaywallTextPitch.local("timeline.subtitle@icon_disc"))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The consent checkbox's state, provided once by `PaywallScreen` so every CTA site and the purchase guard read the
 * same tick. Null when a section is drawn on its own (a snapshot test, the screens surface): the CTA arm then keeps
 * its own state.
 */
internal val LocalPaywallConsent = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableState<Boolean>?> { null }

/** The trailing price: the price, its period on its own line beneath, end-aligned. iOS `PlanCard.trailingStackedPriceView`. */
@Composable
internal fun PaywallTrailingStackedPrice(
    price: String,
    period: String?,
    struck: String?,
    struckColor: Color,
    priceStyle: TextStyle,
    priceColor: Color,
    periodColor: Color,
) {
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp).testTag(PaywallPurchaseElements.TAG_PRICE_TRAILING)) {
        struck?.let {
            Text(text = it, fontSize = 12.sp, color = struckColor, style = PaywallTextPitch.local("plan.strikethrough"),
                textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)
        }
        Text(text = price, style = priceStyle, color = priceColor, maxLines = 1, softWrap = false)
        period?.let { Text(text = it, fontSize = 12.sp, color = periodColor, textAlign = TextAlign.End, style = PaywallTextPitch.local("plan.period")) }
    }
}

/** The bottom badge strip: a hairline, then the icon and text, centred across the card. iOS `PlanCard.bottomBanner`. */
@Composable
internal fun PaywallBottomBadgeBanner(
    text: String,
    icon: String?,
    fontSize: Float,
    textColor: Color,
    fill: PaywallBadgeFill.Resolved?,
    hairline: Color,
) {
    Column(modifier = Modifier.fillMaxWidth().testTag(PaywallPurchaseElements.TAG_BADGE_BOTTOM_BANNER)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(hairline))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (fill != null) PaywallBadgeFill.modifier(fill, androidx.compose.ui.graphics.RectangleShape) else Modifier)
                .padding(vertical = 12.dp),
        ) {
            ai.appdna.sdk.core.NamedIcon.reference(icon, hexOf(textColor), fontSize + 4f)?.let {
                ai.appdna.sdk.core.IconView(ref = it, defaultSize = fontSize + 4f)
            }
            Text(text = text, color = textColor, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** The note chip on the left of the footer row. iOS `PaywallFooterNoteChip`. */
@Composable
internal fun PaywallFooterNoteChip(text: String, cfg: PaywallSectionData?, pageHex: String?, modifier: Modifier = Modifier) {
    val ink = PaywallTextDefaults.readable(pageHex)
    val textColor = cfg?.purchase_chrome?.footer_note_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.85f)
    val bg = cfg?.purchase_chrome?.footer_note_bg_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.06f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .testTag(PaywallPurchaseElements.TAG_FOOTER_NOTE)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        ai.appdna.sdk.core.NamedIcon.reference(cfg?.purchase_chrome?.footer_note_icon, hexOf(textColor), 16f)?.let {
            ai.appdna.sdk.core.IconView(ref = it, defaultSize = 16f,
                outline = PaywallPurchaseElements.footerNoteIconStyle(cfg) == "outline")
        }
        // One line that hugs its text; beside a footer Restore it gives way first, ending in an ellipsis.
        Text(text = text, color = textColor, fontSize = 14.sp, maxLines = 1, style = PaywallTextPitch.local("cta.footer_note"),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** The help glyph after the footer note chip; with a URL a tap opens it (`onOpen`). iOS `footerHelpGlyph`. */
@Composable
internal fun PaywallFooterHelpGlyph(help: PaywallPurchaseElements.FooterNoteHelp, cfg: PaywallSectionData?, pageHex: String?, onOpen: (String) -> Unit) {
    val ink = PaywallTextDefaults.readable(pageHex)
    val chipInk = cfg?.purchase_chrome?.footer_note_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.85f)
    val color = help.colorHex?.let { StyleEngine.parseColor(it) } ?: chipInk
    val size = PaywallPurchaseElements.FOOTER_NOTE_HELP_SIZE
    val label = androidx.compose.ui.platform.LocalContext.current.getString(ai.appdna.sdk.R.string.appdna_a11y_paywall_more_info)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .testTag(PaywallPurchaseElements.TAG_FOOTER_HELP)
            .then(if (help.url != null) Modifier.clickable { onOpen(help.url) }.semantics { contentDescription = label } else Modifier),
    ) {
        val lucide = PaywallPurchaseElements.footerHelpLucideOutline(help, cfg)
        if (lucide != null) {
            androidx.compose.material3.Icon(imageVector = lucide, contentDescription = null, tint = color, modifier = Modifier.size(size.dp))
        } else ai.appdna.sdk.core.NamedIcon.reference(help.icon, hexOf(color), size)?.let {
            ai.appdna.sdk.core.IconView(ref = it, defaultSize = size, outline = PaywallPurchaseElements.footerNoteIconStyle(cfg) == "outline")
        }
    }
}

/** The smallest a footer note shrinks to before it ellipsizes: iOS `minimumScaleFactor(0.8)`. */
private const val FOOTER_NOTE_MIN_SCALE = 0.8f

/** `#RRGGBB` for a resolved colour (an icon reference carries its colour as hex); null for `Unspecified`. */
private fun hexOf(c: Color): String? =
    if (c == Color.Unspecified) null else String.format("#%06X", 0xFFFFFF and c.toArgb())

/** A features section's heading: 15 semibold in the page's ink at 70%, unless `title_style` says otherwise. iOS `PaywallFeaturesTitle`. */
@Composable
internal fun PaywallFeaturesTitle(text: String, style: ai.appdna.sdk.core.TextStyleConfig?, pageHex: String?) {
    val ink = PaywallTextDefaults.readable(pageHex)
    Text(
        text = text,
        style = PaywallTextPitch.pitched(StyleEngine.applyTextStyle(TextStyle(color = ink.copy(alpha = 0.7f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold), style), "features.title"),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp).testTag(PaywallPurchaseElements.TAG_FEATURES_TITLE),
    )
}

/** `layout_type: chips`: every row as a pill that hugs its text, wrapping onto new lines. iOS `PaywallFeatureChips`. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PaywallFeatureChips(chips: List<String>, cfg: PaywallSectionData?, pageHex: String?) {
    val ink = PaywallTextDefaults.readable(pageHex)
    val textColor = cfg?.item_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink
    // One text line per chip with the padding inside its ring, as iOS draws it: the inherited body line (24sp) drew
    // each chip ~7dp taller than an iPhone's.
    val box = PaywallPurchaseElements.featureChipBox(cfg?.item_font_size)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(box.gap.dp),
        verticalArrangement = Arrangement.spacedBy(box.gap.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        chips.forEach { chip ->
            Text(
                text = chip,
                color = textColor,
                fontSize = (cfg?.item_font_size ?: 14f).sp,
                lineHeight = box.line.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .testTag(PaywallPurchaseElements.TAG_FEATURE_CHIP)
                    .clip(RoundedCornerShape(50))
                    .background(ink.copy(alpha = 0.06f))
                    .border(1.dp, ink.copy(alpha = 0.25f), RoundedCornerShape(50))
                    .padding(horizontal = box.padH.dp, vertical = box.padV.dp),
            )
        }
    }
}

/**
 * The `segmented_toggle` plan control's colours, as the segmented row below resolves them: the active segment is
 * `selected_bg_color` (else the accent at 20%), its edge `selected_border_color` (else the accent), the inactive
 * `unselected_bg_color` (else clear), and the active label `selected_text_color` (else read off the active tile).
 * `custom` says whether any of the four is authored: iOS keeps its native picker when none is. Pinned by the shared
 * fixture `dto_parsing/paywall_purchase_elements` (`segmented_look` cases) beside iOS `PaywallSegmentedLook`.
 */
internal object PaywallSegmentedLook {
    data class Resolved(
        val custom: Boolean,
        val trackHex: String?,
        val pillHex: String,
        val pillAlpha: Double,
        val selectedTextHex: String?,
        val borderHex: String,
    )

    private fun nonBlank(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() }

    fun resolve(cfg: PaywallSectionData?, accent: String): Resolved {
        val bg = nonBlank(cfg?.selected_bg_color)
        val text = nonBlank(cfg?.selected_text_color)
        val border = nonBlank(cfg?.selected_border_color)
        val track = nonBlank(cfg?.unselected_bg_color)
        return Resolved(
            custom = bg != null || text != null || border != null || track != null,
            trackHex = track,
            pillHex = bg ?: accent,
            pillAlpha = if (bg != null) 1.0 else 0.2,
            selectedTextHex = text,
            borderHex = border ?: accent,
        )
    }
}

/** Test tag on each segment of the custom segmented control, and on the control itself. */
internal const val SEGMENTED_SEGMENT_TAG = "paywall.plans.segment"
internal const val SEGMENTED_CUSTOM_TAG = "paywall.plans.segmented_custom"

/**
 * The custom segmented control the section's colour keys ask for, drawn as iOS `PaywallSegmentedControl` draws it: plan
 * names on a capsule track (`unselected_bg_color`, else clear with a faint edge), the selected one on a capsule pill
 * (`selected_bg_color`, else the accent at 20%) with a 1dp `selected_border_color` edge (else the accent), 3dp inside the
 * track, 9dp above and below each name. No check mark: neither iOS nor the console draws one. With `hug` each name is
 * padded 18dp either side and the control is as wide as the names; otherwise the segments share the row equally.
 */
@Composable
internal fun PaywallSegmentedCapsule(
    names: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    look: PaywallSegmentedLook.Resolved,
    pageBackgroundHex: String?,
    hug: Boolean,
    modifier: Modifier = Modifier,
    /** `segmented_height` / `segmented_font_size`; null = 9dp above and below a 15sp name. */
    height: Float? = null,
    fontSize: Float? = null,
    /** `segmented_padding`: the space on each side of a name in a `hug` control; null = 18dp. */
    segmentPadding: Float? = null,
    /** `segmented_font_weight` (100-900); null = selected semibold, others medium. */
    nameWeight: Int? = null,
) {
    val trackHex = look.trackHex?.takeUnless { it.equals("transparent", ignoreCase = true) }
    val under = trackHex ?: pageBackgroundHex
    val pillSurface = if (look.pillAlpha < 1.0) PaywallTextDefaults.composite(look.pillHex, under, look.pillAlpha) ?: look.pillHex else look.pillHex
    val selectedInk = look.selectedTextHex?.let { StyleEngine.parseColor(it) } ?: PaywallTextDefaults.readable(pillSurface)
    val ink = PaywallTextDefaults.readable(under)
    val pillColor = StyleEngine.parseColor(look.pillHex).let { it.copy(alpha = it.alpha * look.pillAlpha.toFloat()) }
    Row(
        modifier = modifier
            .then(if (hug) Modifier else Modifier.fillMaxWidth())
            .testTag(SEGMENTED_CUSTOM_TAG)
            .clip(CircleShape)
            .background(trackHex?.let { StyleEngine.parseColor(it) } ?: Color.Transparent, CircleShape)
            .then(if (trackHex == null) Modifier.border(1.dp, ink.copy(alpha = 0.15f), CircleShape) else Modifier)
            .padding(3.dp),
    ) {
        names.forEachIndexed { idx, name ->
            val selected = idx == selectedIndex
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .then(if (hug) Modifier else Modifier.weight(1f))
                    .clip(CircleShape)
                    .then(
                        if (selected) Modifier.background(pillColor, CircleShape).border(1.dp, StyleEngine.parseColor(look.borderHex), CircleShape)
                        else Modifier,
                    )
                    .semantics { this.selected = selected; role = Role.Tab }
                    .clickable { onSelect(idx) }
                    .testTag(SEGMENTED_SEGMENT_TAG)
                    .then(if (height != null) Modifier.height((height - 6f).coerceAtLeast(0f).dp) else Modifier)
                    .padding(horizontal = if (hug) (segmentPadding ?: 18f).dp else 0.dp, vertical = if (height != null) 0.dp else 9.dp),
            ) {
                Text(
                    text = name,
                    color = if (selected) selectedInk else ink.copy(alpha = 0.8f),
                    fontSize = (fontSize ?: 15f).sp,
                    style = PaywallTextPitch.local("plan.name@segmented_toggle"),
                    fontWeight = nameWeight?.let { FontWeight(it) } ?: if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}


/** The name_row card name's line, as a multiple of its size: the console's `lineHeight: 1.15` on that span. */
internal const val NAME_ROW_NAME_LINE = 1.15f

/**
 * The page's inherited line (CSS `line-height: 1.5`), which the name takes on the console once the section styles its
 * `label`: the console spreads the label's text style over the span's own 1.15, and an unauthored `line_height` arrives
 * as undefined, so the span inherits the page's 1.5 (26 -> 39). An authored `line_height` wins. iOS
 * `PaywallNameRowPlanCard.nameLineMultiple`.
 */
internal const val NAME_ROW_INHERITED_LINE = 1.5f

/** The selected card's border width, kept OUTSIDE the card's padding on every card (the console's border-box card). */
internal const val NAME_ROW_BORDER_BOX = 2f

/** The band every `name_row` card keeps for its border: the selected card's width, or the wider authored one. */
internal fun nameRowBorderBox(cfg: PaywallSectionData?): Float = maxOf(PlanBorderWidth.authored(cfg, true) ?: NAME_ROW_BORDER_BOX, PlanBorderWidth.authored(cfg, false) ?: 0f)

/** The name's line multiple: 1.15 with no `label` text style, the authored `line_height` when it sets one, else 1.5. */
internal fun nameRowNameLine(labelStyled: Boolean, labelLineHeight: Double?): Float = when {
    !labelStyled -> NAME_ROW_NAME_LINE
    labelLineHeight != null && labelLineHeight > 0 -> labelLineHeight.toFloat()
    else -> NAME_ROW_INHERITED_LINE
}

/** Test tag on each `name_row` carousel card. */
internal const val TAG_CAROUSEL_NAME_ROW = "appdna_paywall_carousel_name_row"

/**
 * A `carousel_cards` card with `carousel_card_layout: name_row`: the plan's image (else its icon) beside a large name,
 * the description under them, left-aligned, in the card's selected / unselected fill and border. iOS / console same.
 */
@Composable
internal fun PaywallNameRowPlanCard(
    name: String, description: String?, imageUrl: String?, icon: String?, selected: Boolean,
    cfg: PaywallSectionData?, pageHex: String?, nameSize: Float?, onClick: () -> Unit,
    nameLine: Float = NAME_ROW_NAME_LINE,
) {
    val pageInk = PaywallTextDefaults.readable(pageHex)
    val ink = if (selected) cfg?.selected_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: pageInk else pageInk
    val fill = (if (selected) cfg?.selected_bg_color else cfg?.unselected_bg_color)?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: Color.Transparent
    val border = (if (selected) cfg?.selected_border_color else cfg?.unselected_border_color)?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        ?: if (selected) ai.appdna.sdk.AppDNA.brandAccentColor() else Color.Black.copy(alpha = 0.13f)
    val shape = RoundedCornerShape((cfg?.card_corner_radius ?: 16f).dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .testTag(TAG_CAROUSEL_NAME_ROW)
            .clip(shape)
            .background(fill, shape)
            .then(PlanBorderWidth.border(PlanBorderWidth.width(cfg, selected), border, shape))
            .clickable(onClick = onClick)
            // the border sits OUTSIDE the padding (2 + padding + content + padding + 2), as the console's border-box card;
            // the selected card's 2 on every card, so a 1 dp unselected border keeps the same box.
            .padding(nameRowBorderBox(cfg).dp)
            .padding((cfg?.card_padding ?: 16f).dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!imageUrl.isNullOrBlank()) {
                ai.appdna.sdk.core.NetworkImage(url = imageUrl, modifier = Modifier.size(32.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            } else if (!icon.isNullOrBlank()) {
                ai.appdna.sdk.core.IconView(ref = ai.appdna.sdk.core.IconReference(library = "material", name = icon, size = 28f))
            }
            // the console's own line for the name (`lineHeight: 1.15`), centred as CSS centres it, not the font's natural
            // line (~1.19); the description on the page's inherited 1.5 (13 -> 19.5), not Material's 24sp body line.
            Text(text = name, color = ink, fontSize = (nameSize ?: 26f).sp, fontWeight = FontWeight.Bold, maxLines = 1,
                style = TextStyle(lineHeight = nameLine.em,
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                        androidx.compose.ui.text.style.LineHeightStyle.Trim.None)))
        }
        if (!description.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(text = description, color = ink.copy(alpha = 0.7f), fontSize = 13.sp, style = PaywallTextPitch.local("plan.subtitle", 13.0))
        }
    }
}

/**
 * the pointed CTA outline: a hexagon whose left and right ends are points at half the height,
 * [PaywallPurchaseElements.ctaPointDepth] in from each side. The fill, a gradient and a chunky edge all draw it.
 * iOS `PaywallCTAShape`.
 */
internal data class PointedCtaShape(val cornerRadiusDp: Float = 0f) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val maxDepth = with(density) { PaywallPurchaseElements.CTA_POINT_DEPTH.dp.toPx() }
        val d = PaywallPurchaseElements.ctaPointDepth(size.width, size.height, maxDepth)
        val r = PaywallPurchaseElements.roundableCorner(with(density) { cornerRadiusDp.dp.toPx() }, size.width, size.height, maxDepth)
        val corners = listOf(
            d to 0f, size.width - d to 0f, size.width to size.height / 2f,
            size.width - d to size.height, d to size.height, 0f to size.height / 2f,
        )
        val p = androidx.compose.ui.graphics.Path()
        val points = if (r <= 0f) corners else corners.indices.flatMap { arc(corners[(it + 5) % 6], corners[it], corners[(it + 1) % 6], r) }
        points.forEachIndexed { i, (x, y) -> if (i == 0) p.moveTo(x, y) else p.lineTo(x, y) }
        p.close()
        return androidx.compose.ui.graphics.Outline.Generic(p)
    }

    /** The corner at [at] between [from] and [to], rounded by [r]: its arc sampled every few degrees. */
    private fun arc(from: Pair<Float, Float>, at: Pair<Float, Float>, to: Pair<Float, Float>, r: Float): List<Pair<Float, Float>> {
        fun unit(p: Pair<Float, Float>): Pair<Float, Float> {
            val x = p.first - at.first
            val y = p.second - at.second
            val l = kotlin.math.hypot(x, y)
            return x / l to y / l
        }
        val a = unit(from)
        val b = unit(to)
        val half = kotlin.math.acos((a.first * b.first + a.second * b.second).coerceIn(-1f, 1f)) / 2f
        val bisector = kotlin.math.hypot(a.first + b.first, a.second + b.second)
        val reach = r / kotlin.math.sin(half) / bisector
        val cx = at.first + (a.first + b.first) * reach
        val cy = at.second + (a.second + b.second) * reach
        val t = r / kotlin.math.tan(half)
        val start = kotlin.math.atan2(at.second + a.second * t - cy, at.first + a.first * t - cx)
        var sweep = kotlin.math.atan2(at.second + b.second * t - cy, at.first + b.first * t - cx) - start
        val pi = Math.PI.toFloat()
        if (sweep > pi) sweep -= 2 * pi else if (sweep < -pi) sweep += 2 * pi
        return (0..12).map { k ->
            val angle = start + sweep * k / 12f
            cx + r * kotlin.math.cos(angle) to cy + r * kotlin.math.sin(angle)
        }
    }
}


/**
 * the plan selection indicator's drawn look on `vertical_stack` and `grouped_list`: `radio_style` `check` (a
 * filled disc with a check, today's look) or `dot` (a ring with a centre dot); `radio_unselected_style` `ring` (today)
 * or `filled` (a filled disc in the unselected colour, which a selected `dot` sits on); `radio_size` 12-48 (default 22).
 * Null when none of the three is authored, and each layout draws its Material icon circle as before. iOS
 * `PaywallPlanIndicator` and the console `planIndicator` resolve the same; pinned by
 * `dto_parsing/paywall_purchase_elements` (`plans_indicator`).
 */
internal data class PaywallPlanIndicator(
    val style: String,       // "check" | "dot"
    val unselected: String,  // "ring" | "filled"
    val size: Float,
    /** The ring's stroke: max(1.5, round(size / 5) / 2). */
    val ring: Float,
    /** The centre dot's diameter: size / 2. */
    val dot: Float,
) {
    /** What one plan's indicator draws: a filled `disc`, a stroked `ring`, the centre `dot`, and the `check`'s ink. */
    data class Parts<T>(val disc: T?, val ring: T?, val dot: T?, val check: T?)

    fun <T> parts(selected: Boolean, sel: T, unsel: T, checkInk: T): Parts<T> {
        val filled = unselected == "filled"
        if (!selected) return if (filled) Parts(unsel, null, null, null) else Parts(null, unsel, null, null)
        if (style == "check") return Parts(sel, null, null, checkInk)
        return if (filled) Parts(unsel, null, sel, null) else Parts(null, sel, sel, null)
    }

    companion object {
        /** The check's polyline in a 100 x 100 box over the disc (stroke size x 0.1, round caps). iOS / console same. */
        val CHECK_POINTS = listOf(28f to 52f, 44f to 67f, 73f to 36f)

        fun resolve(cfg: PaywallSectionData?): PaywallPlanIndicator? {
            val st = cfg?.plan_indicator?.radio_style?.trim()?.lowercase()
            val un = cfg?.plan_indicator?.radio_unselected_style?.trim()?.lowercase()
            val style = when (st) { "dot" -> "dot"; "check" -> "check"; else -> null }
            val unselected = when (un) { "filled" -> "filled"; "ring" -> "ring"; else -> null }
            val raw = cfg?.plan_indicator?.radio_size?.takeIf { it.isFinite() }
            if (style == null && unselected == null && raw == null) return null
            val size = (raw ?: 22f).coerceIn(12f, 48f)
            return PaywallPlanIndicator(style ?: "check", unselected ?: "ring", size,
                maxOf(1.5f, Math.round(size / 5f) / 2f), size / 2f)
        }
    }
}

/** The indicator [PaywallPlanIndicator] describes, drawn at its size. */
@Composable
internal fun PlanIndicator(look: PaywallPlanIndicator, selected: Boolean, sel: Color, unsel: Color, checkInk: Color, modifier: Modifier = Modifier) {
    val p = look.parts(selected, sel, unsel, checkInk)
    androidx.compose.foundation.Canvas(modifier = modifier.size(look.size.dp)) {
        val s = size.minDimension
        val unit = s / look.size
        val r = s / 2f
        p.disc?.let { drawCircle(it, radius = r) }
        p.ring?.let { val w = look.ring * unit; drawCircle(it, radius = r - w / 2f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = w)) }
        p.dot?.let { drawCircle(it, radius = look.dot * unit / 2f) }
        p.check?.let { ink ->
            val path = androidx.compose.ui.graphics.Path()
            PaywallPlanIndicator.CHECK_POINTS.forEachIndexed { i, (x, y) ->
                if (i == 0) path.moveTo(x * s / 100f, y * s / 100f) else path.lineTo(x * s / 100f, y * s / 100f)
            }
            drawPath(path, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = s * 0.1f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

/**
 * `segmented_toggle`: what each segment holds. `segment_contents: "full"` (an opt-in) draws a card per segment: the plan's
 * name, its struck original price, its price, its trial, its savings (with `show_savings`) and its subtitle (with
 * `show_plan_subtitles`), and no price line under the control. Anything else, or unset, keeps the plan names with the
 * selected price under the control. iOS and the console preview same; shared fixture
 * `dto_parsing/paywall_segment_contents`.
 */
internal object PaywallSegmentContents {
    data class Part(val kind: String, val text: String)

    fun isFull(cfg: PaywallSectionData?): Boolean = cfg?.segmented?.segment_contents?.trim()?.lowercase() == "full"

    /**
     * the trial and savings colours of an UNSELECTED segment: the authored ones, else read off the track the
     * segment sits on (`unselected_bg_color`, else the page's readable ink at 8% over the page), as a plan card's are
     * (`PlanOfferColours`). Console `segmentOfferColours`, iOS `PaywallSegmentContents.offer`.
     */
    fun offer(cfg: PaywallSectionData?, accentHex: String, pageBackgroundHex: String?): PlanOfferColours.Colours {
        val track = cfg?.unselected_bg_color?.trim()?.takeIf { it.isNotEmpty() }
            ?: PaywallTextDefaults.composite(PaywallTextDefaults.readableHex(pageBackgroundHex), pageBackgroundHex, 0.08)
        return PlanOfferColours.resolve(cfg?.trial_text_color, cfg?.savings_text_color, accentHex, track, pageBackgroundHex)
    }

    fun parts(cfg: PaywallSectionData?, plan: PaywallPlan, index: Int, loc: (String, String) -> String = { _, v -> v }): List<Part> {
        fun has(s: String?) = s?.takeIf { it.isNotBlank() }
        val out = mutableListOf(Part("name", loc("plan.$index.name", plan.displayName)))
        if (!isFull(cfg)) return out
        has(plan.original_price_display)?.let { out += Part("original", it) }
        out += Part("price", loc("plan.$index.price", plan.displayPrice))
        has(plan.trialLabel)?.let { out += Part("trial", loc("plan.$index.trial", it)) }
        if (cfg?.show_savings == true) has(plan.savings_text)?.let { out += Part("savings", loc("plan.$index.savings", it)) }
        if (cfg?.show_plan_subtitles == true) has(plan.description)?.let { out += Part("subtitle", loc("plan.$index.description", it)) }
        return out
    }
}

/** Test tags on the `segment_contents: full` control and each of its segments. */
internal const val SEGMENTED_FULL_TAG = "appdna_paywall_segmented_full"
/** Test tag on the names-only control's selected-price line under it. */
internal const val SEGMENTED_PRICE_LINE_TAG = "appdna_paywall_segmented_price_line"
internal const val SEGMENTED_FULL_SEGMENT_TAG = "appdna_paywall_segmented_full_segment"

/**
 * The `segment_contents: full` control: a rounded track of equal-width segment cards, the selected one filled with
 * `selected_bg_color` (else the brand accent) and its text in `selected_text_color` (else the ink readable on the fill).
 * iOS `PaywallSegmentedFullRow`, the console preview's `plans-segmented-full`.
 */
@Composable
internal fun PaywallSegmentedFullRow(
    plans: List<PaywallPlan>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    cfg: PaywallSectionData?,
    loc: (String, String) -> String,
    pageBackgroundHex: String?,
    accentHex: String,
) {
    fun nb(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() }
    val inkHex = PaywallTextDefaults.readableHex(pageBackgroundHex)
    val ink = StyleEngine.parseColor(inkHex)
    val fillHex = nb(cfg?.selected_bg_color) ?: accentHex
    val onFill = nb(cfg?.selected_text_color)?.let { StyleEngine.parseColor(it) } ?: PaywallTextDefaults.readable(fillHex)
    // an unselected segment's trial / savings lines are read off the track they sit on (`PaywallSegmentContents.offer`).
    val offer = PaywallSegmentContents.offer(cfg, accentHex, pageBackgroundHex)
    val trial = StyleEngine.parseColor(offer.trial)
    val savings = StyleEngine.parseColor(offer.savings)
    val strike = StyleEngine.parseColor(nb(cfg?.strikethrough_color) ?: "#9CA3AF")
    val track = RoundedCornerShape(12.dp)
    val seg = RoundedCornerShape(9.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .testTag(SEGMENTED_FULL_TAG)
            .clip(track)
            .background(nb(cfg?.unselected_bg_color)?.let { StyleEngine.parseColor(it) } ?: ink.copy(alpha = 0.08f), track)
            .border(1.dp, ink.copy(alpha = 0.12f), track)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        plans.forEachIndexed { idx, plan ->
            val selected = idx == selectedIndex
            val text = if (selected) onFill else ink
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(seg)
                    .then(if (selected) Modifier.background(StyleEngine.parseColor(fillHex), seg) else Modifier)
                    .semantics { this.selected = selected; role = Role.Tab }
                    .clickable { onSelect(idx) }
                    .testTag(SEGMENTED_FULL_SEGMENT_TAG)
                    .padding(vertical = 10.dp, horizontal = 6.dp),
            ) {
                PaywallSegmentContents.parts(cfg, plan, idx, loc).forEach { part ->
                    val (size, weight, colour) = when (part.kind) {
                        "name" -> Triple(13f, FontWeight.SemiBold, text)
                        "original" -> Triple(11f, FontWeight.Normal, if (selected) text.copy(alpha = 0.7f) else strike)
                        "price" -> Triple(15f, FontWeight.Bold, text)
                        "trial" -> Triple(10f, FontWeight.Normal, if (selected) text.copy(alpha = 0.85f) else trial)
                        "savings" -> Triple(10f, FontWeight.SemiBold, if (selected) text.copy(alpha = 0.85f) else savings)
                        else -> Triple(10f, FontWeight.Normal, text.copy(alpha = 0.7f))
                    }
                    Text(
                        text = part.text, color = colour, fontSize = size.sp, fontWeight = weight,
                        textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (part.kind == "original") androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    )
                }
            }
        }
    }
}
