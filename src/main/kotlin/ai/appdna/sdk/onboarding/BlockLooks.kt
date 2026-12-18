package ai.appdna.sdk.onboarding

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.nativeCanvas

/**
 * Small, pure decisions behind four block looks, in ONE place each platform can be held to.
 *
 * Each look reads the block's `field_config` (the block is at the JVM 255-argument ceiling, so new
 * settings ride there) and returns a plain value the renderer draws. iOS mirrors them in
 * `BlockLooks.swift` and the console in `src/lib/onboarding/block-looks.ts`; the shared fixtures
 * `dto_parsing/block_look_*` drive all three through the real block parse, so they cannot drift.
 *
 * Every look returns "nothing authored" for a block that sets none of its keys, and the renderers draw
 * exactly what they drew before in that case.
 */
internal object BlockLooks {
    /** A number as the console or an import may write it: any Number or a numeric string. */
    fun number(raw: Any?): Double? = when (raw) {
        is Number -> raw.toDouble().takeIf { it.isFinite() }
        is String -> raw.trim().takeIf { it.isNotEmpty() }?.toDoubleOrNull()?.takeIf { it.isFinite() }
        else -> null
    }

    /** A non-blank string, else null (the console writes "" when a picker is cleared). */
    fun string(raw: Any?): String? = (raw as? String)?.takeIf { it.isNotBlank() }

    fun clamp(v: Double, lo: Double, hi: Double): Double = v.coerceIn(lo, hi)
}

/**
 * A button's icon from an icon library (`field_config.button_icon`, the `IconReference` shape the
 * Icon block uses: `{ library, name, color?, size? }`), drawn before the label or after it
 * (`button_icon_position`: `leading` | `trailing`, default `leading`).
 *
 * Absent, or with a library the SDK does not know, or with no name: null, and the button draws exactly
 * as before. Size defaults to 20 and is clamped to 8..64; colour null means "the label's colour".
 * Mirrors iOS `ButtonIconLook`.
 */
internal object ButtonIconLook {
    data class Resolved(
        val library: String,
        val name: String,
        val color: String?,
        val size: Double,
        val trailing: Boolean,
    )

    val LIBRARIES = setOf("lucide", "sf-symbols", "material", "emoji")

    fun resolve(fc: Map<String, Any?>?): Resolved? {
        val ref = fc?.get("button_icon") as? Map<*, *> ?: return null
        val library = BlockLooks.string(ref["library"])?.takeIf { it in LIBRARIES } ?: return null
        val name = BlockLooks.string(ref["name"]) ?: return null
        val size = BlockLooks.number(ref["size"])?.let { BlockLooks.clamp(it, 8.0, 64.0) } ?: 20.0
        val trailing = fc["button_icon_position"] == "trailing"
        return Resolved(library, name, BlockLooks.string(ref["color"]), size, trailing)
    }

    /** The reference `IconView` draws, tinted with the label colour when the icon sets none. */
    fun reference(r: Resolved, labelHex: String): ai.appdna.sdk.core.IconReference =
        ai.appdna.sdk.core.IconReference(r.library, r.name, r.color ?: labelHex, r.size.toFloat())
}

/**
 * A chunky "3D" bottom edge: the face of a button or a stacked select option sits on a copy of its own shape, shifted
 * down by `border_bottom_width` and drawn in `border_bottom_color`, so a thicker, darker band shows under it. The edge
 * takes layout space (the block grows by the width) so nothing it is drawn over can clip it.
 *
 * Button: `border_bottom_color`, else the fill darkened by 20%. Stacked option: `border_bottom_color` (unselected) /
 * `selected_border_bottom_color` (selected), else the colour the option's own border is drawn in (`color == null`).
 * Width absent, zero, negative or unreadable: null, and the look is exactly what it was. Clamped to 16. Mirrors iOS
 * `ChunkyEdge`.
 */
internal object ChunkyEdge {
    data class Resolved(val width: Double, val color: String?)

    fun width(fc: Map<String, Any?>?): Double? =
        BlockLooks.number(fc?.get("border_bottom_width"))?.takeIf { it > 0 }?.coerceAtMost(16.0)

    /** `disabled` (the inactive look): the edge goes flat, in the fill's own colour. iOS parity. */
    fun button(fc: Map<String, Any?>?, fillHex: String, disabled: Boolean = false): Resolved? {
        val w = width(fc) ?: return null
        if (disabled) return Resolved(w, fillHex)
        return Resolved(w, BlockLooks.string(fc?.get("border_bottom_color")) ?: darken(fillHex))
    }

    fun option(fc: Map<String, Any?>?, selected: Boolean): Resolved? {
        val w = width(fc) ?: return null
        return Resolved(w, BlockLooks.string(fc?.get(if (selected) "selected_border_bottom_color" else "border_bottom_color")))
    }

    /** `#RGB` / `#RRGGBB` / `#RRGGBBAA` darkened by 20% as `#RRGGBB` (alpha dropped); anything else → `#374151`. */
    fun darken(hex: String): String {
        var h = hex.trim().removePrefix("#")
        if (h.length == 3) h = h.map { "$it$it" }.joinToString("")
        if (h.length == 8) h = h.take(6)
        val v = if (h.length == 6) h.toLongOrNull(16) else null
        v ?: return "#374151"
        val c = listOf((v shr 16) and 0xFF, (v shr 8) and 0xFF, v and 0xFF).map { Math.round(it * 0.8).toInt() }
        return String.format(java.util.Locale.ROOT, "#%02X%02X%02X", c[0], c[1], c[2])
    }
}

/**
 * Draws [ChunkyEdge]: the face's own [shape], [edge] lower, behind it, plus that much room below. The edge is drawn
 * by this node, outside the face's own clip.
 */
internal fun androidx.compose.ui.Modifier.chunkyBottomEdge(
    edge: androidx.compose.ui.unit.Dp,
    color: androidx.compose.ui.graphics.Color,
    shape: androidx.compose.ui.graphics.Shape,
): androidx.compose.ui.Modifier = this
    .drawBehind {
        val e = edge.roundToPx().toFloat()
        val face = androidx.compose.ui.geometry.Size(size.width, (size.height - e).coerceAtLeast(0f))
        val outline = shape.createOutline(face, layoutDirection, this)
        // Only the part of the lowered copy that is NOT under the face (a CSS hard shadow, as the console draws it), so
        // a transparent face does not show the edge through itself. iOS parity.
        val facePath = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }
        clipPath(facePath, androidx.compose.ui.graphics.ClipOp.Difference) {
            translate(top = e) { drawOutline(outline, color) }
        }
    }
    .layout { measurable, constraints ->
        val e = edge.roundToPx()
        val inner = constraints.copy(
            minHeight = (constraints.minHeight - e).coerceAtLeast(0),
            maxHeight = if (constraints.hasBoundedHeight) (constraints.maxHeight - e).coerceAtLeast(0) else constraints.maxHeight,
        )
        val p = measurable.measure(inner)
        layout(p.width, p.height + e) { p.place(0, 0) }
    }

/**
 * A speech bubble's look (`speech_bubble`). `bubble_tail`: `left` / `center` / `right` put the tail under the bubble as
 * before; `leading` puts it on the bubble's leading side, vertically centred, pointing at a mascot drawn to its left.
 * `bubble_border_width` (0–8) and `bubble_border_color` (default `#E5E5E5`) outline the bubble and its tail;
 * `bubble_font_size` (8–48, default 15) and `bubble_font_weight` (100–900, default 500) set the copy;
 * `bubble_corner_radius` (0–40, default 16) rounds the bubble. Mirrors iOS `SpeechBubbleLook`.
 */
internal object SpeechBubbleLook {
    data class Resolved(
        val tail: String,
        val tailWidth: Double,
        val tailLength: Double,
        val borderWidth: Double,
        val borderColor: String,
        val fontSize: Double,
        val fontWeight: Int,
        val cornerRadius: Double,
        /** The copy's line height as a multiple of its size (`bubble_line_height`, 1-3); null = the lines it always had. */
        val lineHeight: Double?,
        /** `bubble_padding_vertical` (0-48, default 12) and `bubble_padding_horizontal` (0-48, default 16). */
        val paddingVertical: Double,
        val paddingHorizontal: Double,
    ) {
        /** How far from the side a tail under the bubble starts: 24, or past a larger corner, so it hangs from the straight edge. */
        val tailInset: Double get() = maxOf(24.0, cornerRadius)
    }

    fun resolve(fc: Map<String, Any?>?): Resolved {
        val rawTail = fc?.get("bubble_tail") as? String
        val tail = if (rawTail in setOf("left", "center", "right", "leading")) rawTail!! else "left"
        val weight = BlockLooks.number(fc?.get("bubble_font_weight"))
            ?.let { Math.round(BlockLooks.clamp(it, 100.0, 900.0) / 100.0).toInt() * 100 } ?: 500
        return Resolved(
            tail = tail,
            tailWidth = BlockLooks.number(fc?.get("tail_width"))?.coerceAtLeast(0.0) ?: 18.0,
            tailLength = BlockLooks.number(fc?.get("tail_length"))?.coerceAtLeast(0.0) ?: 9.0,
            borderWidth = BlockLooks.number(fc?.get("bubble_border_width"))?.let { BlockLooks.clamp(it, 0.0, 8.0) } ?: 0.0,
            borderColor = BlockLooks.string(fc?.get("bubble_border_color")) ?: "#E5E5E5",
            fontSize = BlockLooks.number(fc?.get("bubble_font_size"))?.let { BlockLooks.clamp(it, 8.0, 48.0) } ?: 15.0,
            fontWeight = weight,
            cornerRadius = BlockLooks.number(fc?.get("bubble_corner_radius"))?.let { BlockLooks.clamp(it, 0.0, 40.0) } ?: 16.0,
            lineHeight = BlockLooks.number(fc?.get("bubble_line_height"))?.let { BlockLooks.clamp(it, 1.0, 3.0) },
            paddingVertical = BlockLooks.number(fc?.get("bubble_padding_vertical"))?.let { BlockLooks.clamp(it, 0.0, 48.0) } ?: 12.0,
            paddingHorizontal = BlockLooks.number(fc?.get("bubble_padding_horizontal"))?.let { BlockLooks.clamp(it, 0.0, 48.0) } ?: 16.0,
        )
    }
}

/**
 * The dash of a `block_style` border drawn `dashed`: `border_dash_length` on and `border_dash_gap` off, 1 to 40 each; unset is the
 * 8 and 4 it always was. Mirrors iOS `BlockBorderDash`, console `resolveBorderDash`; fixture `block_look_border_dash`.
 */
internal object BlockBorderDash {
    fun dash(style: BlockStyle?): Double = style?.border_dash_length?.takeIf { it.isFinite() }?.coerceIn(1.0, 40.0) ?: 8.0
    fun gap(style: BlockStyle?): Double = style?.border_dash_gap?.takeIf { it.isFinite() }?.coerceIn(1.0, 40.0) ?: 4.0
}

/**
 * An `image` that reaches both side edges of the screen (`field_config.bleed_sides: true`): the block background bleed
 * applied to the image itself. The side "edge" cancels the step inset ([BlockFullBleed]), the image fills the wider
 * box, its corner radius goes to 0, and the blocks around it do not move. Absent or false: the image as it was.
 * Mirrors iOS `ImageBleed`.
 */
internal object ImageBleed {
    fun sides(fc: Map<String, Any?>?): Boolean = BlockFullBleed.isOn(fc?.get("bleed_sides"))

    /** The field_config [BlockFullBleed.resolve] reads for this block: an image's `bleed_sides` is its two-sided bleed. */
    fun blockBleedConfig(type: String, fc: Map<String, Any?>?): Map<String, Any?>? {
        if (type != "image" || !sides(fc)) return fc
        return (fc ?: emptyMap()) + mapOf("background_bleed_left" to "edge", "background_bleed_right" to "edge")
    }
}

/**
 * Two looks for a stacked select option row: `option_image_position: "trailing_flush"` (the option's image on the
 * trailing side, flush with the card's edges, the row's full height, `option_image_size` wide, default 88, cropped,
 * clipped by the card) and `option_accessory: "chevron"` (a trailing chevron in the title colour). Mirrors iOS
 * `OptionRowLook`.
 */
internal object OptionRowLook {
    data class Resolved(val trailingFlushImage: Boolean, val flushImageWidth: Double, val chevron: Boolean)

    fun resolve(fc: Map<String, Any?>?): Resolved = Resolved(
        trailingFlushImage = fc?.get("option_image_position") == "trailing_flush",
        flushImageWidth = BlockLooks.number(fc?.get("option_image_size"))?.let { BlockLooks.clamp(it, 24.0, 200.0) } ?: 88.0,
        chevron = fc?.get("option_accessory") == "chevron",
    )
}

// ─── More looks ─────────────────────────────────────────────────────

/**
 * How a stacked select option shows that it is selected: `selection_indicator` adds `check` (a trailing
 * ✓ on the selected row only); `radio_shape` `square` / `rounded` draws a checkbox box (outlined in `radio_border_color`,
 * default `#374151`; filled in the check-mark colour with a white ✓ when selected). Mirrors iOS `OptionIndicatorLook`.
 */
internal object OptionIndicatorLook {
    data class Resolved(
        val indicator: String,
        val box: Boolean,
        val boxRadius: Double,
        val boxBorder: String,
        /** `radio_unselected_fill_color`: an unselected round indicator is a solid 22dp disc; a box fills inside its outline. */
        val unselectedFill: String? = null,
    )

    fun resolve(fc: Map<String, Any?>?): Resolved {
        val raw = fc?.get("selection_indicator") as? String ?: "radio"
        val indicator = if (raw in setOf("radio", "border", "both", "none", "check")) raw else "radio"
        val shape = fc?.get("radio_shape") as? String
        return Resolved(
            indicator = indicator,
            box = shape == "square" || shape == "rounded",
            boxRadius = if (shape == "rounded") 6.0 else 0.0,
            boxBorder = BlockLooks.string(fc?.get("radio_border_color")) ?: "#374151",
            unselectedFill = BlockLooks.string(fc?.get("radio_unselected_fill_color")),
        )
    }
}

/**
 * An option's icon-library glyph (`option.icon_ref`), `option_icon_size` (default 20, 12–48), optionally in a tinted
 * disc (`option_icon_disc_color`, diameter size + 16). Mirrors iOS `OptionIconLook`.
 */
internal object OptionIconLook {
    /** `outline`: `option_icon_style: "outline"`, every Lucide glyph drawn as Lucide's own stroke (one weight). */
    data class Resolved(val library: String, val name: String, val color: String?, val size: Double, val disc: String?, val outline: Boolean = false)

    fun resolve(ref: ai.appdna.sdk.core.IconReference?, fc: Map<String, Any?>?): Resolved? {
        ref ?: return null
        if (ref.library !in ButtonIconLook.LIBRARIES || ref.name.isBlank()) return null
        val size = BlockLooks.number(fc?.get("option_icon_size"))?.let { BlockLooks.clamp(it, 12.0, 48.0) } ?: 20.0
        return Resolved(ref.library, ref.name, BlockLooks.string(ref.color), size, BlockLooks.string(fc?.get("option_icon_disc_color")),
            outline = BlockLooks.string(fc?.get("option_icon_style")) == "outline")
    }
}

/** A colour run or a `**bold**` run in a speech bubble's copy. Mirrors iOS `BubbleRuns`. */
internal object BubbleRuns {
    private val BOLD = Regex("""\*\*[^*\n]+\*\*""")
    fun has(text: String): Boolean = ai.appdna.sdk.core.HeadingColorRuns.has(text) || BOLD.containsMatchIn(text)
}

/** A button that stores an answer (`answer_field` + `answer_value`) before its action. Mirrors iOS `ButtonAnswer`. */
internal object ButtonAnswer {
    fun resolve(fc: Map<String, Any?>?): Pair<String, String>? {
        val field = BlockLooks.string(fc?.get("answer_field"))?.trim() ?: return null
        val value = BlockLooks.string(fc?.get("answer_value")) ?: return null
        return field to value
    }
}

/**
 * A `button` drawn inactive (its `cta_dependencies` unmet, or a consent CTA in its `cta_disabled_bg_color`):
 * `field_config.cta_disabled_text_color` is the ink of its label and its button icon until it turns active. Trimmed,
 * non-blank; anything else keeps the label's own colour. Mirrors iOS `CtaDisabledInk` and the console's
 * `resolveCtaDisabledText`.
 */
internal object CtaDisabledInk {
    fun resolve(fc: Map<String, Any?>?): String? = (fc?.get("cta_disabled_text_color") as? String)?.trim()?.takeIf { it.isNotEmpty() }

    /** The button icon drawn inactive takes the disabled ink over its own colour; otherwise [ButtonIconLook.reference]. */
    fun icon(r: ButtonIconLook.Resolved, labelHex: String, disabledInk: String?): ai.appdna.sdk.core.IconReference =
        if (disabledInk == null) ButtonIconLook.reference(r, labelHex)
        else ai.appdna.sdk.core.IconReference(r.library, r.name, disabledInk, r.size.toFloat())
}

/**
 * A `button` with `cta_dependencies`: `field_config.cta_unmet_display` says how it looks while they do not hold.
 * `disabled` (default, anything else too): drawn inactive, as before. `hidden`: not drawn at all (its space is kept, so
 * nothing moves when it appears) and not read by TalkBack, until the dependencies hold. Mirrors iOS `CtaUnmetDisplay`
 * and the console's `resolveCtaUnmetDisplay`.
 */
/**
 * flows10 v10 — an `input_password` block's show / hide toggle. `field_config.show_reveal_toggle: false` draws none;
 * unset or anything else keeps it. iOS `PasswordRevealToggle`, console `resolvePasswordRevealToggle`; shared fixture
 * `dto_parsing/block_look_password_reveal_toggle`.
 */
internal object PasswordRevealToggle {
    fun resolve(fc: Map<String, Any?>?): Boolean {
        val v = fc?.get("show_reveal_toggle")
        return !(v == false || v == "false")
    }
}

/**
 * the password field's show / hide eye (Material Visibility / VisibilityOff). `field_config.reveal_icon_color`
 * (hex) tints it; `reveal_icon_size` is the icon's box in dp, clamped 12–40. Unset: null, the eye drawn as before (a
 * 24dp icon in the unstyled icon ink). iOS `PasswordRevealIconLook`, console `resolvePasswordRevealIcon`; shared fixture
 * `dto_parsing/block_look_password_reveal_icon`.
 */
internal data class PasswordRevealIconLook(val color: String?, val size: Double?) {
    companion object {
        fun resolve(fc: Map<String, Any?>?): PasswordRevealIconLook = PasswordRevealIconLook(
            color = BlockLooks.string(fc?.get("reveal_icon_color")),
            size = BlockLooks.number(fc?.get("reveal_icon_size"))?.let { BlockLooks.clamp(it, 12.0, 40.0) },
        )
    }
}

/**
 * a button's label drawn underlined (a link-style "log in"). `field_config.button_underline` true (or the string
 * "true") underlines the label on every variant; unset or anything else draws it as before. The icon is never
 * underlined. iOS `ButtonUnderline`, console `resolveButtonUnderline`; shared fixture `dto_parsing/block_look_button_underline`.
 */
/**
 * a soft drop shadow on a button's own shape (a shadowed pill CTA), active and inactive alike.
 * `field_config.button_shadow_color` (hex, `#RRGGBBAA` for a translucent shadow) turns it on; `button_shadow_blur` in
 * points as a CSS box-shadow blur, clamped 0–40 (unset 8), drawn as a blur of radius `blur / 2`; `button_shadow_x` /
 * `button_shadow_y` clamped -20–20 (unset 0 / 2). No colour: null, no shadow. Not drawn on a `text` button. iOS
 * `ButtonShadowLook`, console `resolveButtonShadow`; shared fixture `dto_parsing/block_look_button_shadow`.
 */
internal data class ButtonShadowLook(val color: String, val blur: Double, val x: Double, val y: Double) {
    companion object {
        fun resolve(fc: Map<String, Any?>?): ButtonShadowLook? {
            val color = BlockLooks.string(fc?.get("button_shadow_color")) ?: return null
            return ButtonShadowLook(
                color = color,
                blur = BlockLooks.clamp(BlockLooks.number(fc?.get("button_shadow_blur")) ?: 8.0, 0.0, 40.0),
                x = BlockLooks.clamp(BlockLooks.number(fc?.get("button_shadow_x")) ?: 0.0, -20.0, 20.0),
                y = BlockLooks.clamp(BlockLooks.number(fc?.get("button_shadow_y")) ?: 2.0, -20.0, 20.0),
            )
        }
    }
}

/**
 * Draws [ButtonShadowLook] behind the node: the face's [shape] moved by (x, y) and blurred by `blur / 2`, only where
 * it is NOT under the face (a CSS box-shadow), so a translucent face does not show it through itself. null: untouched.
 */
internal fun androidx.compose.ui.Modifier.buttonDropShadow(
    look: ButtonShadowLook?,
    shape: androidx.compose.ui.graphics.Shape,
): androidx.compose.ui.Modifier = if (look == null) this else this.drawBehind {
    val outline = shape.createOutline(size, layoutDirection, this)
    val facePath = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }
    val blurPx = (look.blur / 2.0).toFloat() * density
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = ai.appdna.sdk.core.StyleEngine.parseColor(look.color).let { c ->
            android.graphics.Color.argb((c.alpha * 255).toInt(), (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        }
        if (blurPx > 0f) maskFilter = android.graphics.BlurMaskFilter(blurPx, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    clipPath(facePath, androidx.compose.ui.graphics.ClipOp.Difference) {
        translate(left = look.x.toFloat() * density, top = look.y.toFloat() * density) {
            drawContext.canvas.nativeCanvas.drawPath(facePath.asAndroidPath(), paint)
        }
    }
}

internal object ButtonUnderline {
    fun resolve(fc: Map<String, Any?>?): Boolean {
        val v = fc?.get("button_underline")
        return v == true || v == "true"
    }
}

internal object CtaUnmetDisplay {
    fun resolve(fc: Map<String, Any?>?): String = if (fc?.get("cta_unmet_display") == "hidden") "hidden" else "disabled"
}

/**
 * A `social_login` block's `field_config.provider_layout`: `icon_row` draws every provider as a round, icon-only button
 * (its label is the accessibility name) in one centred row, `icon_button_size` across (default 44, clamped 32–72),
 * spaced by the block's `spacing`. `stack` or anything else: one full-width labelled button per provider. Mirrors iOS
 * `SocialLayoutLook` and the console's `resolveSocialLayout`.
 */
internal object SocialLayoutLook {
    data class Resolved(val iconRow: Boolean, val size: Double)

    fun resolve(fc: Map<String, Any?>?): Resolved = Resolved(
        iconRow = fc?.get("provider_layout") == "icon_row",
        size = BlockLooks.number(fc?.get("icon_button_size"))?.let { BlockLooks.clamp(it, 32.0, 72.0) } ?: 44.0,
    )
}

/**
 * A `social_login` provider's glyph, from its `type` and its own `show_icon`: false draws no glyph at all (a custom
 * `icon_url` included); true on the `email` provider draws an envelope, which email otherwise omits; anything else
 * keeps the provider's default (its brand mark, or its `icon_url`). Mirrors iOS `SocialProviderGlyph` and the console's
 * `socialProviderGlyph`.
 */
internal object SocialProviderGlyph {
    fun resolve(type: String, showIcon: Boolean?): String = when {
        showIcon == false -> "none"
        type == "email" -> if (showIcon == true) "envelope" else "none"
        else -> "default"
    }
}

/**
 * A `social_login` provider's own `icon_spacing`: the space between its glyph and its label in dp (a number or numeric
 * string), clamped 0–40. Unset, negative or unreadable is null: the button keeps the space it drew before the key existed
 * (8, the Facebook mark's 10). iOS `SocialIconSpacingLook`, console `resolveSocialIconSpacing`; shared fixture
 * `dto_parsing/block_look_social_icon_spacing`.
 */
internal object SocialIconSpacingLook {
    fun resolve(raw: Any?): Double? {
        val n = BlockLooks.number(raw) ?: return null
        return if (n >= 0) BlockLooks.clamp(n, 0.0, 40.0) else null
    }
}

/**
 * a `social_login` provider's own `icon_size`: the glyph's size in dp (a number or numeric string), clamped 10–48.
 * Unset or unreadable is null: the glyph keeps the size it drew before the key existed. iOS `SocialIconSizeLook`, console
 * `resolveSocialIconSize`; shared fixture `dto_parsing/block_look_social_icon_size`.
 */
internal object SocialIconSizeLook {
    fun resolve(raw: Any?): Double? {
        val n = BlockLooks.number(raw) ?: return null
        return if (n > 0) BlockLooks.clamp(n, 10.0, 48.0) else null
    }
}

/**
 * a `social_login` provider's own `font_weight`: a CSS-style weight (a number or numeric string, rounded to the
 * nearest 100, clamped 100–900). Unset or unreadable is 600, the semibold every surface drew before the key existed.
 * iOS `SocialLabelWeightLook`, console `resolveSocialLabelWeight`; shared fixture `dto_parsing/block_look_social_label_weight`.
 */
internal object SocialLabelWeightLook {
    const val DEFAULT_WEIGHT = 600

    fun resolve(raw: Any?): Int {
        val w = BlockLooks.number(raw) ?: return DEFAULT_WEIGHT
        return BlockLooks.clamp(Math.round(w / 100.0) * 100.0, 100.0, 900.0).toInt()
    }
}

/**
 * An `orbiting_icons` loader: `orbit_duration_ms` 0 (or below) keeps the icons still at their authored
 * `icon_orbit_angle`s (any positive value is the period of one turn, default 6000), and `show_progress_line: true`
 * draws a thin progress line above the orbit — a 2dp track in `ring_color` (default #D1D5DB), filled in the loader's
 * `progress_color` as it runs. Mirrors iOS `OrbitLook` and the console's `resolveOrbitLook`.
 */
internal object OrbitLook {
    data class Resolved(val still: Boolean, val progressLine: Boolean)

    fun resolve(fc: Map<String, Any?>?): Resolved {
        val duration = BlockLooks.number(fc?.get("orbit_duration_ms"))
        return Resolved(still = duration != null && duration <= 0.0, progressLine = fc?.get("show_progress_line") == true)
    }
}

/**
 * `field_config.input_text_align` on a text-like input (text, email, phone, URL, password, location): `left`, `center`
 * or `right` aligns the placeholder and the typed text. Anything else: null, the field's own default (the reading
 * direction's start). Mirrors iOS `InputTextAlign` and the console's `resolveInputTextAlign`.
 */
internal object InputTextAlign {
    fun resolve(fc: Map<String, Any?>?): String? =
        (fc?.get("input_text_align") as? String)?.takeIf { it == "left" || it == "center" || it == "right" }

    /** The Compose alignment for a block's `field_config`; `TextAlign.Unspecified` keeps the field's default. */
    fun textAlign(fc: Map<String, Any?>?): androidx.compose.ui.text.style.TextAlign = when (resolve(fc)) {
        "left" -> androidx.compose.ui.text.style.TextAlign.Left
        "center" -> androidx.compose.ui.text.style.TextAlign.Center
        "right" -> androidx.compose.ui.text.style.TextAlign.Right
        else -> androidx.compose.ui.text.style.TextAlign.Unspecified
    }
}

/** `field_config.text_transform` on a text input (`uppercase` / `lowercase`). Mirrors iOS `InputTextTransform`. */
internal object InputTextTransform {
    fun apply(text: String, mode: Any?): String = when (mode) {
        "uppercase" -> text.uppercase()
        "lowercase" -> text.lowercase()
        else -> text
    }
}

/** How a child of a horizontal `row` takes its width (`fixed` / `percent` / `hug` / `fill` / `content`). iOS parity. */
internal object RowChildSizing {
    fun mode(elementWidth: String?, childFill: Boolean): String = when (parseSizeValue(elementWidth)) {
        is SizeValue.Px -> "fixed"
        is SizeValue.Percent -> "percent"
        SizeValue.Auto -> "hug"
        SizeValue.Fill -> "fill"
        null -> if (childFill) "fill" else "content"
    }

    /**
     * Whether a child takes only the width its siblings leave: text-like blocks (`text`, `heading`, `rich_text`) that
     * are content-sized (`content` / `hug`). They lay themselves out full width, so measured first they starved every
     * sibling after them. iOS's HStack already gives text what is left (`RowChildSizing.yieldsWidth`, same rule).
     */
    fun yieldsWidth(type: String, mode: String): Boolean =
        type in setOf("text", "heading", "rich_text") && (mode == "content" || mode == "hug")
}

/**
 * the `row_child_fill` a row draws with. Authored true / false keep their meaning. UNSET, a horizontal row (no
 * `column_ratios`) whose children are only a small mark (an `icon`, or an `image` / `lottie` at most 64 dp wide or,
 * unsized, at most 64 dp tall) and text (`text` / `heading` / `rich_text`), with at least one of each, is content-sized
 * (false): an equal share drew a 24 dp icon in the left half and its label in the right half, ~140 dp apart. Every
 * other unset row keeps the old default, true. iOS `RowChildFill`, console `resolveRowChildFill`; shared fixture
 * `dto_parsing/row_child_fill_default`.
 */
internal object RowChildFill {
    const val SMALL_MARK_MAX = 64.0

    fun isSmallMark(c: ContentBlock): Boolean {
        if (c.type == "icon") return true
        if (c.type != "image" && c.type != "lottie") return false
        when (val w = parseSizeValue(c.element_width)) {
            is SizeValue.Px -> return w.value.toDouble() <= SMALL_MARK_MAX
            is SizeValue.Percent, SizeValue.Fill -> return false
            SizeValue.Auto, null -> Unit
        }
        val own = if (c.type == "lottie") (c.lottie_width ?: c.lottie_height ?: c.height) else c.height
        return own != null && own <= SMALL_MARK_MAX
    }

    fun resolve(block: ContentBlock): Boolean {
        block.row_child_fill?.let { return it }
        if ((block.row_direction ?: "horizontal") == "vertical") return true
        val ratios = (block.field_config?.get("column_ratios") as? String) ?: block.column_ratios ?: ""
        if (ratios.isNotBlank()) return true
        val kids = block.children?.takeIf { it.isNotEmpty() } ?: block.stack_children ?: emptyList()
        if (kids.size < 2) return true
        val isText = { k: ContentBlock -> k.type in setOf("text", "heading", "rich_text") }
        val onlyMarkAndText = kids.all { isSmallMark(it) || isText(it) }
        return !(onlyMarkAndText && kids.any(::isSmallMark) && kids.any(isText))
    }
}

// ─── flows10 v12 — cards ────────────────────────────────────────────

/**
 * a `carousel` block's page geometry. `field_config.peek` (0–120, default 0) narrows every page so that much
 * of the next one shows at the trailing edge; `field_config.spacing` (0–48, default 0) is the gap between pages;
 * `field_config.show_indicators: false` draws no dots. Unset keeps one full-width page and the dots. A page is
 * `width - peek - spacing` wide. iOS `CarouselLook`, console `resolveCarouselLook`; shared fixture
 * `dto_parsing/block_look_carousel`.
 */
internal object CarouselLook {
    data class Resolved(val peek: Double, val spacing: Double, val indicators: Boolean)

    fun resolve(fc: Map<String, Any?>?): Resolved {
        val ind = fc?.get("show_indicators")
        return Resolved(
            peek = BlockLooks.number(fc?.get("peek"))?.let { BlockLooks.clamp(it, 0.0, 120.0) } ?: 0.0,
            spacing = BlockLooks.number(fc?.get("spacing"))?.let { BlockLooks.clamp(it, 0.0, 48.0) } ?: 0.0,
            indicators = !(ind == false || ind == "false"),
        )
    }
}

/**
 * a `timeline` block as a list of cards joined by a connector. `field_config.item_card_color` draws every item
 * on a card of that colour (`item_card_radius`, default 8, 0–40), the current item's card outlined 2dp in
 * `current_card_border_color`, a not-completed item's `icon` in its disc, and the connector between two cards in the
 * completed colour below a completed item. `field_config.line_width` (1–12, default 2) is the connector's thickness on
 * either layout. Unset keeps today's dots-and-line timeline. iOS `TimelineLook`, console `resolveTimelineLook`; shared
 * fixture `dto_parsing/block_look_timeline`.
 */
internal object TimelineLook {
    data class Resolved(
        val cardColor: String?,
        val cardRadius: Double,
        val currentBorderColor: String?,
        val lineWidth: Double,
    ) {
        val cards: Boolean get() = cardColor != null
    }

    fun resolve(fc: Map<String, Any?>?): Resolved = Resolved(
        cardColor = BlockLooks.string(fc?.get("item_card_color")),
        cardRadius = BlockLooks.number(fc?.get("item_card_radius"))?.let { BlockLooks.clamp(it, 0.0, 40.0) } ?: 8.0,
        currentBorderColor = BlockLooks.string(fc?.get("current_card_border_color")),
        lineWidth = BlockLooks.number(fc?.get("line_width"))?.let { BlockLooks.clamp(it, 1.0, 12.0) } ?: 2.0,
    )
}

/**
 * what a card-layout timeline item draws in its disc, in order: a completed item's check; else its `image_url` (any
 * non-blank value, trimmed) filling the disc, clipped to the circle; else its `icon` text; else the current item's
 * white dot; else nothing. iOS `TimelineItemMarker`, console `resolveTimelineItemMarker`; shared fixture
 * `dto_parsing/block_look_timeline_marker`.
 */
internal sealed class TimelineItemMarker {
    object Check : TimelineItemMarker()
    data class Image(val url: String) : TimelineItemMarker()
    data class Icon(val text: String) : TimelineItemMarker()
    object Dot : TimelineItemMarker()
    object None : TimelineItemMarker()

    /** The fixture's spelling: `check`, `image:<url>`, `icon:<text>`, `dot`, `none`. */
    val summary: String get() = when (this) {
        Check -> "check"
        is Image -> "image:$url"
        is Icon -> "icon:$text"
        Dot -> "dot"
        None -> "none"
    }

    companion object {
        fun resolve(status: String?, imageUrl: String?, icon: String?): TimelineItemMarker {
            if (status == "completed") return Check
            imageUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { return Image(it) }
            if (icon != null && icon.isNotBlank()) return Icon(icon)
            if (status == "current") return Dot
            return None
        }
    }
}

/**
 * where one child of a `stack` sits: `field_config.stack_align` on the CHILD, one of nine places in the
 * spellings the stack's own `alignment` takes. It wins over the stack's alignment for that child only (a badge
 * top-left, a caption bottom-left and a lock glyph in the centre of one card). Unset or unknown: null, and the child
 * sits where the stack puts it, as before. iOS `StackPlace`, console `resolveStackPlace`; shared fixture
 * `dto_parsing/block_look_stack_place`.
 */
internal object StackPlace {
    fun resolve(fc: Map<String, Any?>?): String? {
        val raw = BlockLooks.string(fc?.get("stack_align")) ?: return null
        return when (raw.trim().replace('-', '_')) {
            "top_left", "topLeading", "top_leading" -> "top_left"
            "top", "top_center", "topCenter" -> "top"
            "top_right", "topTrailing", "top_trailing" -> "top_right"
            "left", "leading", "center_left" -> "left"
            "center", "centre" -> "center"
            "right", "trailing", "center_right" -> "right"
            "bottom_left", "bottomLeading", "bottom_leading" -> "bottom_left"
            "bottom", "bottom_center", "bottomCenter" -> "bottom"
            "bottom_right", "bottomTrailing", "bottom_trailing" -> "bottom_right"
            else -> null
        }
    }

    fun alignment(place: String): androidx.compose.ui.Alignment = when (place) {
        "top_left" -> androidx.compose.ui.Alignment.TopStart
        "top" -> androidx.compose.ui.Alignment.TopCenter
        "top_right" -> androidx.compose.ui.Alignment.TopEnd
        "left" -> androidx.compose.ui.Alignment.CenterStart
        "right" -> androidx.compose.ui.Alignment.CenterEnd
        "bottom_left" -> androidx.compose.ui.Alignment.BottomStart
        "bottom" -> androidx.compose.ui.Alignment.BottomCenter
        "bottom_right" -> androidx.compose.ui.Alignment.BottomEnd
        else -> androidx.compose.ui.Alignment.Center
    }
}

/**
 * a tilted card and a layer that pops out of its corner. `field_config.rotation` (−45…45 degrees, default 0)
 * turns any block about its centre without moving its neighbours; `field_config.stack_offset_x` / `stack_offset_y`
 * (−200…200, default 0) nudge a STACK CHILD from its place, past the stack's edge if need be (a stack does not clip).
 * Unset keeps today's look. iOS `BlockTransform`, console `resolveBlockTransform`; shared fixture
 * `dto_parsing/block_look_transform`.
 */
internal object BlockTransform {
    data class Resolved(val rotation: Double, val offsetX: Double, val offsetY: Double)

    fun resolve(fc: Map<String, Any?>?): Resolved = Resolved(
        rotation = BlockLooks.number(fc?.get("rotation"))?.let { BlockLooks.clamp(it, -45.0, 45.0) } ?: 0.0,
        offsetX = BlockLooks.number(fc?.get("stack_offset_x"))?.let { BlockLooks.clamp(it, -200.0, 200.0) } ?: 0.0,
        offsetY = BlockLooks.number(fc?.get("stack_offset_y"))?.let { BlockLooks.clamp(it, -200.0, 200.0) } ?: 0.0,
    )
}
/**
 * a date wheel's columns. `field_config.wheel_column_order` `dmy` / `mdy` / `ymd` fixes the order of the day,
 * month and year columns; unset (or anything else) keeps the locale's order (`DateWheelModel.dateColumns`).
 * `field_config.wheel_month_format: "full"` names the months in full; unset keeps the short names. iOS
 * `DateWheelColumnsLook`, console `resolveDateWheelColumns`; shared fixture `dto_parsing/block_look_date_wheel_columns`.
 */
internal object DateWheelColumnsLook {
    data class Resolved(val order: List<String>?, val fullMonthNames: Boolean)

    fun resolve(fc: Map<String, Any?>?): Resolved {
        val order = when (BlockLooks.string(fc?.get("wheel_column_order"))?.trim()?.lowercase()) {
            "dmy" -> listOf("day", "month", "year")
            "mdy" -> listOf("month", "day", "year")
            "ymd" -> listOf("year", "month", "day")
            else -> null
        }
        val month = BlockLooks.string(fc?.get("wheel_month_format"))?.trim()?.lowercase()
        return Resolved(order, month == "full")
    }
}

/**
 * a select option's round radio drawn as an authored ring. `field_config.radio_size` (diameter, default 22,
 * clamped 12–40) and `field_config.radio_stroke_width` (default 2, clamped 0.5–6); once either is set the unselected
 * ring takes `radio_border_color` (default `#9CA3AF`) and a selected one is drawn in the option's fill colour. Neither
 * set: null, the radio as before. iOS `RadioRingLook`, console `resolveRadioRing`; shared fixture
 * `dto_parsing/block_look_radio_ring`.
 */
internal object RadioRingLook {
    data class Resolved(val size: Double, val stroke: Double, val color: String)

    fun resolve(fc: Map<String, Any?>?): Resolved? {
        val size = BlockLooks.number(fc?.get("radio_size"))
        val stroke = BlockLooks.number(fc?.get("radio_stroke_width"))
        if (size == null && stroke == null) return null
        return Resolved(
            size = size?.let { BlockLooks.clamp(it, 12.0, 40.0) } ?: 22.0,
            stroke = stroke?.let { BlockLooks.clamp(it, 0.5, 6.0) } ?: 2.0,
            color = BlockLooks.string(fc?.get("radio_border_color")) ?: "#9CA3AF",
        )
    }
}

/**
 * the inset between a styled row container's edge and its children. `field_config.row_padding` (0–48) sets it,
 * and an authored one also clips the children to the row's corner shape (the border is drawn over them), so a child
 * with its own fill runs flush to the card's edge. Unset: 12 inside a bordered row, else 0, unclipped (as before).
 * iOS `RowPaddingLook`, console `resolveRowPadding`; shared fixture `dto_parsing/block_look_row_padding`.
 */
internal object RowPaddingLook {
    data class Resolved(val padding: Double, val clip: Boolean)

    fun resolve(fc: Map<String, Any?>?): Resolved {
        BlockLooks.number(fc?.get("row_padding"))?.let { return Resolved(BlockLooks.clamp(it, 0.0, 48.0), true) }
        return Resolved(if ((BlockLooks.number(fc?.get("border_width")) ?: 0.0) > 0.0) 12.0 else 0.0, false)
    }
}

/**
 * whether a markdown link is underlined: in an onboarding text block (`rich_text`, a `heading` with a link, an
 * `agreement`'s copy, read from `field_config.link_underline`) and a paywall `legal` section (`config.link_underline`).
 * `false` (or the string "false") draws the link in its colour with no underline; unset or anything else keeps today's
 * underlined link. `++text++` still underlines. iOS `LinkUnderline`, console `resolveLinkUnderline`; shared fixture
 * `dto_parsing/link_underline`.
 */
internal object LinkUnderline {
    fun resolveValue(v: Any?): Boolean = !(v == false || v == "false")
    fun resolve(fc: Map<String, Any?>?): Boolean = resolveValue(fc?.get("link_underline"))
}

/**
 * the space between a stacked select option's radio / checkbox and the next thing in its row, on the side the
 * indicator sits. `field_config.option_indicator_gap` in points, clamped 0–40. Unset: null, the row's own spacing as
 * before. iOS `OptionIndicatorGapLook`, console `resolveOptionIndicatorGap`; shared fixture
 * `dto_parsing/block_look_option_indicator_gap`.
 */
internal object OptionIndicatorGapLook {
    fun resolve(fc: Map<String, Any?>?): Double? =
        BlockLooks.number(fc?.get("option_indicator_gap"))?.let { BlockLooks.clamp(it, 0.0, 40.0) }
}

/**
 * an `agreement` block's checkbox size, corner and consent text size. `field_config.checkbox_size` in points, clamped
 * 16–40 (unset 22); `field_config.checkbox_corner_radius` in points, clamped 0 to half the side (unset 6); `field_config.agreement_font_size` in points, clamped 10–24 (unset null: 13 as before). The
 * single consent and every row of `consents`. iOS `AgreementLook`, console `resolveAgreementLook`; shared fixture
 * `dto_parsing/block_look_agreement`.
 */
internal data class AgreementLook(val checkboxRadius: Double, val fontSize: Double?, val checkboxSize: Double = 22.0) {
    companion object {
        fun resolve(fc: Map<String, Any?>?): AgreementLook {
            val size = BlockLooks.number(fc?.get("checkbox_size"))?.let { BlockLooks.clamp(it, 16.0, 40.0) } ?: 22.0
            return AgreementLook(
                checkboxRadius = minOf(BlockLooks.number(fc?.get("checkbox_corner_radius"))?.let { maxOf(0.0, it) } ?: 6.0, size / 2),
                fontSize = BlockLooks.number(fc?.get("agreement_font_size"))?.let { BlockLooks.clamp(it, 10.0, 24.0) },
                checkboxSize = size,
            )
        }
    }
}

/**
 * the weight of the row in a `date_wheel_picker`'s band: `field_config.wheel_selected_font_weight`, a CSS-style
 * weight rounded to the nearest 100 and clamped 100–900. Unset: null, the row stays bold as before. iOS
 * `DateWheelWeightLook`, console `resolveDateWheelSelectedWeight`; shared fixture `dto_parsing/block_look_date_wheel_weight`.
 */
internal object DateWheelWeightLook {
    fun resolve(fc: Map<String, Any?>?): Int? =
        BlockLooks.number(fc?.get("wheel_selected_font_weight"))?.let { BlockLooks.clamp(Math.round(it / 100.0) * 100.0, 100.0, 900.0).toInt() }
}

/**
 * where a `rating` block's stars and label sit inside the block: its `horizontal_align` (`left` / `leading` /
 * `start` → leading, `right` / `trailing` / `end` → trailing), else centred as before. iOS `RatingAlignLook`, console
 * `resolveRatingAlignment`; shared fixture `dto_parsing/block_look_rating_align`.
 */
internal object RatingAlignLook {
    fun resolve(horizontalAlign: String?): String = when (horizontalAlign?.trim()?.lowercase()) {
        "left", "leading", "start" -> "leading"
        "right", "trailing", "end" -> "trailing"
        else -> "center"
    }

    fun horizontal(horizontalAlign: String?): androidx.compose.ui.Alignment.Horizontal = when (resolve(horizontalAlign)) {
        "leading" -> androidx.compose.ui.Alignment.Start
        "trailing" -> androidx.compose.ui.Alignment.End
        else -> androidx.compose.ui.Alignment.CenterHorizontally
    }
}

/**
 * the diameter of a round indicator's unselected disc (`radio_unselected_fill_color`): the authored ring's size
 * (`RadioRingLook`) so disc and selected ring match, else 22 as before; null when no unselected fill is authored. iOS
 * `RadioDiscLook`, console `resolveRadioDiscSize`; shared fixture `dto_parsing/block_look_radio_disc`.
 */
internal object RadioDiscLook {
    fun size(fc: Map<String, Any?>?): Double? {
        if (BlockLooks.string(fc?.get("radio_unselected_fill_color")) == null) return null
        return RadioRingLook.resolve(fc)?.size ?: 22.0
    }
}

/**
 * a `date_wheel_picker`'s rows on a drum: `field_config.wheel_row_height` (points, 24–60; null keeps 40) and
 * `field_config.wheel_row_angle` (degrees per row, 0–30; 0 keeps the flat wheel). A row `d` rows from the band is drawn
 * R·sin(d·angle) from it (R = row height / angle in radians), scaled by cos(d·angle); at 90° or more it is not drawn.
 * iOS `WheelCurveLook`, console `resolveWheelCurve` / `wheelRowTransform`; shared fixture `dto_parsing/block_look_wheel_curve`.
 */
internal object WheelCurveLook {
    data class Transform(val offset: Double, val scale: Double, val visible: Boolean)

    fun rowHeight(fc: Map<String, Any?>?): Double? = BlockLooks.number(fc?.get("wheel_row_height"))?.let { BlockLooks.clamp(it, 24.0, 60.0) }

    fun angle(fc: Map<String, Any?>?): Double = BlockLooks.number(fc?.get("wheel_row_angle"))?.let { BlockLooks.clamp(it, 0.0, 30.0) } ?: 0.0

    fun transform(d: Double, rowHeight: Double, angle: Double): Transform {
        if (angle <= 0.0) return Transform(0.0, 1.0, true)
        val a = angle * Math.PI / 180.0
        val theta = d * a
        if (kotlin.math.abs(theta) >= Math.PI / 2) return Transform(0.0, 0.0, false)
        return Transform(rowHeight / a * kotlin.math.sin(theta) - d * rowHeight, kotlin.math.cos(theta), true)
    }
}

/**
 * draws a lazy wheel's row `index` where [WheelCurveLook] puts it for its live distance from the band: shifted
 * towards the band and scaled, or not at all past 90°. Reads the list's layout in the draw phase only, so scrolling
 * redraws the rows without recomposing them. A flat wheel (angle 0) adds nothing.
 */
internal fun androidx.compose.ui.Modifier.wheelCurve(
    state: androidx.compose.foundation.lazy.LazyListState,
    index: Int,
    angle: Double,
    verticalOnly: Boolean = false,
): androidx.compose.ui.Modifier = if (angle <= 0.0) this else this.then(
    androidx.compose.ui.Modifier.graphicsLayer {
        val info = state.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return@graphicsLayer
        if (item.size <= 0) return@graphicsLayer
        val centre = (info.viewportStartOffset + info.viewportEndOffset) / 2f
        val d = ((item.offset + item.size / 2f) - centre) / item.size
        val t = WheelCurveLook.transform(d.toDouble(), item.size.toDouble(), angle)
        translationY = t.offset.toFloat()
        // `wheel_row_scale: "vertical"` keeps the row's width (`WheelRowLook.scaleX`).
        scaleX = WheelRowLook.scaleX(verticalOnly, t.scale).toFloat()
        scaleY = t.scale.toFloat()
        alpha = if (t.visible) 1f else 0f
    },
)

/**
 * where a grid `input_select` tile's content sits up and down a tile taller than it
 * (`field_config.grid_cell_vertical_alignment`: `top` | `center` | `bottom`). Unset or anything else is `center`, as iOS
 * always drew it (Android pinned it to the top). iOS `GridCellVerticalAlignment`, console
 * `resolveGridCellVerticalAlignment`; shared fixture `dto_parsing/block_look_grid_cell_vertical_alignment`.
 */
internal object GridCellVerticalAlignment {
    fun resolve(fc: Map<String, Any?>?): String {
        val v = (fc?.get("grid_cell_vertical_alignment") as? String)?.trim()?.lowercase() ?: ""
        return if (v == "top" || v == "bottom") v else "center"
    }
}

/**
 * a `date_wheel_picker`'s selection band and columns. `field_config.wheel_band_shape: "capsule"` rounds the band
 * to half the row pitch; anything else keeps radius 8. `field_config.wheel_column_layout: "packed"` sizes each column to
 * its widest value ([sizer]) at the wheel's font size and band weight, `field_config.wheel_column_gap` (0–80, default 24)
 * apart, the group centred; anything else keeps today's even columns. iOS `WheelLayoutLook`, console `resolveWheelLayout`;
 * shared fixture `dto_parsing/block_look_wheel_layout`.
 */
/**
 * `field_config.wheel_band_color`: the date wheel's selection band in that colour, drawn as authored (its own alpha);
 * absent, blank or not a string = null, the highlight at [WheelBand.OPACITY] (today's look). iOS `WheelBandColorLook`,
 * console `resolveWheelBandColor`; shared fixture `dto_parsing/block_look_wheel_band_color`.
 */
internal object WheelBandColorLook {
    fun resolve(fc: Map<String, Any?>?): String? = BlockLooks.string(fc?.get("wheel_band_color"))?.trim()?.takeIf { it.isNotEmpty() }
}

internal object WheelLayoutLook {
    data class Look(val capsule: Boolean, val packed: Boolean, val gap: Double)

    const val ROUNDED_RADIUS = 8.0
    const val DEFAULT_GAP = 24.0

    fun resolve(fc: Map<String, Any?>?): Look {
        val shape = BlockLooks.string(fc?.get("wheel_band_shape"))?.trim()?.lowercase()
        val layout = BlockLooks.string(fc?.get("wheel_column_layout"))?.trim()?.lowercase()
        val gap = BlockLooks.number(fc?.get("wheel_column_gap"))?.let { BlockLooks.clamp(it, 0.0, 80.0) } ?: DEFAULT_GAP
        return Look(capsule = shape == "capsule", packed = layout == "packed", gap = gap)
    }

    fun bandRadius(look: Look, rowHeight: Double): Double = if (look.capsule) rowHeight / 2 else ROUNDED_RADIUS

    /** "0000" for the year, "00" for the day, hour and minute; null for month and AM/PM (their own widest label). */
    fun sizer(column: String): String? = when (column) {
        "year" -> "0000"
        "day", "hour", "minute" -> "00"
        else -> null
    }
}

/**
 * a `date_wheel_picker`'s band row and the drum's squash. `field_config.wheel_selected_font_size` (points, a number
 * or numeric string, clamped 10–48) is the font size of the row in the band; null keeps it at `font_size`.
 * `field_config.wheel_row_scale: "vertical"` (trimmed, any case) squashes rows on a curved drum only vertically, so the
 * edge rows keep their width; anything else keeps the uniform shrink. iOS `WheelRowLook`, console `resolveWheelRows` /
 * `wheelRowScaleX`; shared fixture `dto_parsing/block_look_wheel_rows`.
 */
internal object WheelRowLook {
    data class Look(val selectedFontSize: Double?, val verticalOnly: Boolean)

    fun resolve(fc: Map<String, Any?>?): Look = Look(
        selectedFontSize = BlockLooks.number(fc?.get("wheel_selected_font_size"))?.let { BlockLooks.clamp(it, 10.0, 48.0) },
        verticalOnly = (fc?.get("wheel_row_scale") as? String)?.trim()?.lowercase() == "vertical",
    )

    /** The horizontal scale of a row the drum scales by [scale]: 1 when the squash is vertical only. */
    fun scaleX(verticalOnly: Boolean, scale: Double): Double = if (verticalOnly) 1.0 else scale
}

/**
 * an `orbiting_icons` loader item's `icon`: an all-ASCII value is an SF Symbol NAME (`sparkles`, `heart.fill`), drawn as
 * its glyph (nothing when it maps to none); any other value is text, an emoji. iOS `OrbitIcon`; shared fixture
 * `dto_parsing/block_look_orbit_icon`.
 */
internal object OrbitIcon {
    fun kind(icon: String?): String = when {
        icon.isNullOrEmpty() -> "none"
        icon.all { it.code < 128 } -> "symbol"
        else -> "text"
    }
}

/**
 * an `orbiting_icons` loader's spacing and ring. `field_config.progress_line_gap` (points, a number or numeric
 * string, clamped 20–120, default 20) is the space between the progress line and the orbit; the caption stays
 * [STACK_SPACING] below the orbit, so the two can differ. `field_config.ring_opacity` (0–1, default 0.5) is the orbit
 * ring's opacity. iOS `OrbitSpacing`, console `resolveOrbitSpacing`; shared fixture `dto_parsing/block_look_orbit_spacing`.
 */
internal object OrbitSpacing {
    const val STACK_SPACING = 20.0
    data class Resolved(val lineGap: Double, val ringOpacity: Double)

    fun resolve(fc: Map<String, Any?>?): Resolved = Resolved(
        lineGap = BlockLooks.number(fc?.get("progress_line_gap"))?.let { BlockLooks.clamp(it, STACK_SPACING, 120.0) } ?: STACK_SPACING,
        ringOpacity = BlockLooks.number(fc?.get("ring_opacity"))?.let { BlockLooks.clamp(it, 0.0, 1.0) } ?: 0.5,
    )
}

/**
 * a segmented `progress_bar`'s fill and track. `field_config.segment_fill: "proportional"` fills the segments
 * continuously to [Look.fraction] — `progress_value` (0–1, or 0–100 when above 1; clamped) when set, else `filled / total`
 * — so the fill can end part-way through a segment; anything else fills whole segments, as before.
 * `field_config.segment_track_shape: "capsule"` rounds only the track's two outer ends (half the bar height) and leaves
 * every inner segment end square; anything else rounds each segment by `corner_radius`, as before. iOS
 * `SegmentedBarLook`, console `resolveSegmentedBar`; shared fixture `dto_parsing/block_look_segmented_bar`.
 */
internal object SegmentedBarLook {
    data class Look(val proportional: Boolean, val capsule: Boolean, val fraction: Double)

    fun resolve(fc: Map<String, Any?>?, progressValue: Any?, filled: Int, total: Int): Look {
        val proportional = BlockLooks.string(fc?.get("segment_fill"))?.trim()?.lowercase() == "proportional"
        val capsule = BlockLooks.string(fc?.get("segment_track_shape"))?.trim()?.lowercase() == "capsule"
        val pv = BlockLooks.number(progressValue)
        val fraction = when {
            !proportional -> if (total > 0) BlockLooks.clamp(minOf(filled, total).toDouble() / total, 0.0, 1.0) else 0.0
            pv != null -> BlockLooks.clamp(if (pv > 1) pv / 100 else pv, 0.0, 1.0)
            else -> if (total > 0) BlockLooks.clamp(filled.toDouble() / total, 0.0, 1.0) else 0.0
        }
        return Look(proportional, capsule, fraction)
    }

    /**
     * How much of segment [index] (0-based, of [total]) is filled, 0–1. Whole segments unless proportional. With
     * [weights], a proportional fill runs over the weighted track: segment [index] holds `fraction × sum − (weights
     * before it)` of its own weight.
     */
    fun fill(look: Look, index: Int, total: Int, filled: Int, weights: List<Double>? = null): Double {
        if (!look.proportional) return if (index < filled) 1.0 else 0.0
        if (weights != null) {
            val before = weights.take(index).sum()
            return BlockLooks.clamp((look.fraction * weights.sum() - before) / weights[index], 0.0, 1.0)
        }
        return BlockLooks.clamp(look.fraction * total - index, 0.0, 1.0)
    }

    /**
     * `field_config.segment_weights`: one positive number (or numeric string) per segment, each segment's share of the
     * track proportional to its weight; the count is then the number of weights. Entries that are not positive numbers
     * are dropped; fewer than 2 kept (or not a list) is null and the track keeps `total_segments` equal parts. At most 50.
     * iOS `SegmentedBarLook.weights`, console `resolveSegmentWeights`; shared fixture
     * `dto_parsing/block_look_segment_weights`.
     */
    fun weights(fc: Map<String, Any?>?): List<Double>? {
        val raw = fc?.get("segment_weights") as? List<*> ?: return null
        val out = mutableListOf<Double>()
        for (v in raw) {
            val n = BlockLooks.number(v)
            if (n != null && n > 0) out.add(n)
            if (out.size >= 50) break
        }
        return if (out.size >= 2) out else null
    }
}

/**
 * The space a step's block column puts ABOVE a block: [GAP] between two blocks, none above the first, and none above a
 * spacer or a divider, whose own height (`spacer_height`) or margin (`divider_margin_y`) is the space the author set,
 * as the console draws them (owner decision). Every pair of blocks used to sit [GAP] apart, so each spacer added 12 to
 * what was authored. iOS `StepBlockGap`.
 */
internal object StepBlockGap {
    const val GAP = 12f
    /**
     * [blockSpacing] is the flow's authored zone gap (`settings.block_spacing`). Set (finite, >= 0), it is EVERY
     * gap after the first block, spacers and dividers included, as the console preview (a flex `gap`) and iOS
     * (`VStack(spacing:)`) draw it. Unset keeps the rule above.
     */
    fun above(isFirst: Boolean, type: String, blockSpacing: Double? = null): Float {
        if (isFirst) return 0f
        val authored = blockSpacing?.takeIf { it.isFinite() && it >= 0.0 }
        if (authored != null) return authored.toFloat()
        return if (type == "spacer" || type == "divider") 0f else GAP
    }
}

/**
 * The fixed icon column of a left-aligned sign-in block (`button_text_align: "leading"`): as wide as its widest drawn glyph,
 * so every label starts on one line. Each glyph sits centred in it, and a button with no glyph leaves it empty. [gap] is the
 * space to the label for a provider that sets no `icon_spacing`: 10 when a Facebook mark is in the block (its clear space),
 * else null and this surface keeps its own. iOS `SocialIconColumn`, console `resolveSocialIconColumn`; fixture
 * `dto_parsing/block_look_social_icon_column`.
 */
internal data class SocialIconColumn(val width: Double, val gap: Double?) {
    companion object {
        /** A sign-in button's glyph width in dp; null when it draws none. [chip] = the white disc a coloured Google mark sits on. */
        private fun glyphWidth(p: SocialProvider, chip: Boolean): Double? {
            if (p.show_icon == false) return null
            val size = SocialIconSizeLook.resolve(p.icon_size)
            if (!p.icon_url.isNullOrBlank()) return size ?: 20.0
            return when (p.type.trim().lowercase()) {
                "facebook" -> size ?: 20.0
                "google" -> (size ?: 18.0) + (if (chip) 6.0 else 0.0)
                "apple" -> size ?: 18.0
                "email" -> if (p.show_icon == true) size ?: 20.0 else null
                else -> null
            }
        }

        /** Null = no button draws a glyph, so there is no column. */
        fun resolve(providers: List<SocialProvider>, chip: (SocialProvider) -> Boolean): SocialIconColumn? {
            val width = providers.mapNotNull { glyphWidth(it, chip(it)) }.maxOrNull() ?: return null
            val meta = providers.any {
                it.type.trim().lowercase() == "facebook" && glyphWidth(it, false) != null && it.icon_url.isNullOrBlank() &&
                    SocialIconSpacingLook.resolve(it.icon_spacing) == null
            }
            return SocialIconColumn(width, if (meta) 10.0 else null)
        }
    }
}
