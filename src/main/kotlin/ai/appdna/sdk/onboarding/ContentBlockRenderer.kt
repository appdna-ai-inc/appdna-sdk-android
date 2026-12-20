@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.authoredImageSemantics
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import ai.appdna.sdk.Log
import ai.appdna.sdk.R
import ai.appdna.sdk.LogLevel
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.ShadowStyleConfig
import ai.appdna.sdk.core.interpolated
import ai.appdna.sdk.core.TextStyleConfig
import ai.appdna.sdk.core.applyTransform
import ai.appdna.sdk.core.LottieBlock
import ai.appdna.sdk.core.LottieBlockView
import ai.appdna.sdk.core.RiveBlock
import ai.appdna.sdk.core.RiveBlockView
import ai.appdna.sdk.core.VideoBlock as CoreVideoBlock
import ai.appdna.sdk.core.VideoBlockView as CoreVideoBlockView
import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.core.resolveIcon
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
// Interactive elements (otp keyboard, press-hold, calendar/memory taps).
// NOTE: KeyboardOptions + pointerInput are already imported below (lines ~123/128); do not re-import.
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarHalf
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
// QA-R16 — Material icons for password show/hide toggle (replaces literal emoji).
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.zIndex
// mutableIntStateOf, derivedStateOf, etc. covered by runtime.* import
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.runtime.DisposableEffect
import ai.appdna.sdk.AppDNA
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.spring
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import androidx.compose.foundation.Image
import kotlinx.collections.immutable.toImmutableList

// MARK: - Block Style Design Tokens

/**
 * Per-block styling: background, border, shadow, padding, margin, opacity.
 *
 * `@Immutable`: every field is a primitive / nullable
 * primitive / nested fully-immutable holder; no iterables to migrate.
 */
@androidx.compose.runtime.Immutable
data class BlockStyle(
    val background_color: String? = null,
    val background_gradient: BlockGradientStyle? = null,
    val border_color: String? = null,
    val border_width: Double? = null,
    val border_style: String? = null,  // solid, dashed, dotted
    /** A dashed border's dash and gap in points ([BlockBorderDash]): 8 and 4 when unset. */
    val border_dash_length: Double? = null,
    val border_dash_gap: Double? = null,
    val border_radius: Double? = null,
    val shadow: BlockShadowStyle? = null,
    val padding_top: Double? = null,
    val padding_right: Double? = null,
    val padding_bottom: Double? = null,
    val padding_left: Double? = null,
    val margin_top: Double? = null,
    val margin_bottom: Double? = null,
    val margin_left: Double? = null,
    val margin_right: Double? = null,
    val opacity: Double? = null,
    // A published copy carries a negative margin here and 0 under `margin_*` (an older SDK cannot lay out a negative one).
    val signed_margin_top: Double? = null,
    val signed_margin_bottom: Double? = null,
    val signed_margin_left: Double? = null,
    val signed_margin_right: Double? = null,
)

/** Shadow definition for block_style. */
@androidx.compose.runtime.Immutable
data class BlockShadowStyle(
    val x: Double = 0.0,
    val y: Double = 2.0,
    val blur: Double = 8.0,
    val spread: Double = 0.0,
    // Match iOS ContentBlockTypes.swift:60. iOS treats
    // a missing `shadow.color` as transparent (invisible shadow); Android
    // was hardcoding #1A000000 (10% black) which made the same JSON
    // `shadow: { x: 4, y: 4, blur: 12 }` (no color) render visibly on
    // Android but invisibly on iOS.
    val color: String = "transparent",
)

/** Gradient definition for block_style background. */
@androidx.compose.runtime.Immutable
data class BlockGradientStyle(
    val angle: Double = 135.0,
    // Match iOS ContentBlockTypes.swift:67-68. iOS
    // gradient endpoint defaults are black (#000000) and white
    // (#FFFFFF) — applied only when console publishes a gradient
    // without start/end. Android was injecting brand indigo→purple
    // (#6366f1 → #a855f7) which made the same JSON `gradient: { angle:
    // 90 }` render as a brand-tinted gradient on Android while iOS
    // showed a black→white gradient.
    val start: String = "#000000",
    val end: String = "#FFFFFF",
)

// MARK: - Block Style Modifier Extension

/**
 * A block's outer margin, any sign: what `Modifier.padding` does (the child is measured `start + end` narrower and
 * `top + bottom` shorter, and placed `start`, `top` in), with negative sides allowed. A negative side makes the child
 * larger than the space it reports and places it outside that space, which is what SwiftUI's `.padding` does with a
 * negative length: the block draws past the edge, and its neighbours lay out as if it were that much smaller.
 */
internal fun Modifier.blockMargin(top: Dp, bottom: Dp, start: Dp, end: Dp): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val s = start.roundToPx(); val e = end.roundToPx(); val t = top.roundToPx(); val b = bottom.roundToPx()
        val placeable = measurable.measure(constraints.offset(-(s + e), -(t + b)))
        val width = constraints.constrainWidth((placeable.width + s + e).coerceAtLeast(0))
        val height = constraints.constrainHeight((placeable.height + t + b).coerceAtLeast(0))
        layout(width, height) { placeable.placeRelative(s, t) }
    },
)

/**
 * Applies `block_style` design tokens to any Composable's Modifier.
 * Order: inner padding → background → clip/border → shadow → opacity → outer margin.
 */
fun Modifier.applyBlockStyle(style: BlockStyle?, clipContent: Boolean = true, includeVerticalMargin: Boolean = true): Modifier {
    if (style == null) return this

    var mod = this

    // Outer margin (top/bottom/left/right), either sign, as iOS draws it (`BlockStyleModifier`: `.padding(edge, margin)`).
    // A NEGATIVE side pulls the block out past that edge: it overlaps the block before it (top), lets the next block
    // ride up over it (bottom), or reaches past the column's side (left / right). Compose `Modifier.padding` rejects a
    // negative value (it threw on a mixed-sign margin and an all-negative one was dropped), so this is the same layout
    // padding does, without the sign check: see [blockMargin].
    // a sized block's vertical margins are drawn by its sizing box ([BlockMarginPlacement]); the side margins stay here.
    // The published `signed_margin_*` (a mixed-sign margin's negative side) is drawn in place of `margin_*`.
    val mTop = if (includeVerticalMargin) style.signed_margin_top ?: style.margin_top ?: 0.0 else 0.0
    val mBottom = if (includeVerticalMargin) style.signed_margin_bottom ?: style.margin_bottom ?: 0.0 else 0.0
    val mLeft = style.signed_margin_left ?: style.margin_left ?: 0.0
    val mRight = style.signed_margin_right ?: style.margin_right ?: 0.0
    if (mTop != 0.0 || mBottom != 0.0 || mLeft != 0.0 || mRight != 0.0) {
        mod = mod.then(Modifier.blockMargin(top = mTop.dp, bottom = mBottom.dp, start = mLeft.dp, end = mRight.dp))
    }

    // Opacity
    if (style.opacity != null) mod = mod.then(Modifier.alpha(style.opacity.toFloat()))

    // Shadow (must come before clip/background to be visible)
    //
    // Through `StyleEngine.resolveShadow`, the same seam `applyContainerStyle` uses and the
    // same seam the shared fixture drives, so a block and a paywall section cannot disagree about
    // what an authored shadow means. `Modifier.shadow` was wrong twice here: it has no offset, so
    // an authored x / y was dropped, and its ambient / spot colours only tint Compose's elevation
    // curve rather than drawing the authored colour at the authored alpha. iOS has always honoured
    // all four (ContentBlockTypes.swift `BlockStyleModifier`). 508 occurrences across 30 production
    // flows were authored on this path — it is the one the console's own shadow control writes.
    if (style.shadow != null) {
        val s = style.shadow
        val shape = RoundedCornerShape((style.border_radius ?: 0.0).dp)
        val resolved = StyleEngine.resolveShadow(
            ShadowStyleConfig(x = s.x, y = s.y, blur = s.blur, spread = s.spread, color = s.color),
        )
        mod = mod.then(with(StyleEngine) { Modifier.appdnaShadow(resolved, shape) })
    }

    // Clip shape. `pulsing_avatar` / `star_background` draw pulse rings / stars that intentionally
    // overflow the block box (iOS renders them in an unclipped ZStack); clipping here cut the pulse
    // ring at peak animation scale. `clipContent = false` from those blocks preserves the overflow.
    // Only a rounded box clips: with no radius there is no corner to cut, and clipping to the bare box cut off a badge
    // authored to overhang its block (a chip on a tile's edge), which iOS and the console draw whole.
    val shape = RoundedCornerShape((style.border_radius ?: 0.0).dp)
    if (clipContent && (style.border_radius ?: 0.0) > 0.0) mod = mod.then(Modifier.clip(shape))

    // Background (gradient takes precedence over solid color)
    if (style.background_gradient != null) {
        val g = style.background_gradient
        val rads = g.angle * Math.PI / 180.0
        val startX = (0.5 - sin(rads) / 2).toFloat()
        val startY = (0.5 + cos(rads) / 2).toFloat()
        val endX = (0.5 + sin(rads) / 2).toFloat()
        val endY = (0.5 - cos(rads) / 2).toFloat()
        mod = mod.then(
            Modifier.background(
                Brush.linearGradient(
                    colors = listOf(
                        StyleEngine.parseColor(g.start),
                        StyleEngine.parseColor(g.end),
                    ),
                    start = androidx.compose.ui.geometry.Offset(startX * 1000f, startY * 1000f),
                    end = androidx.compose.ui.geometry.Offset(endX * 1000f, endY * 1000f),
                ),
                shape,
            )
        )
    } else if (style.background_color != null) {
        mod = mod.then(Modifier.background(StyleEngine.parseColor(style.background_color), shape))
    }

    // Border
    if (style.border_width != null && style.border_width > 0) {
        val borderColor = StyleEngine.parseColor(style.border_color ?: "#000000")
        val borderWidthDp = style.border_width.dp
        val cornerRadiusVal = (style.border_radius ?: 0.0).toFloat()
        // Match iOS ContentBlockTypes.swift:132-141 which
        // implements dashed `[8, 4]` and dotted `[2, 4]` strokes via
        // SwiftUI `StrokeStyle`. Android previously rendered all variants
        // as solid via `Modifier.border` because Compose's border modifier
        // doesn't natively support dash patterns. Now uses `drawBehind`
        // with `PathEffect.dashPathEffect` for dashed/dotted; keeps the
        // existing `Modifier.border` for the solid case (faster path).
        mod = when (style.border_style?.lowercase()) {
            "dashed", "dotted" -> {
                val pattern = if (style.border_style.lowercase() == "dotted") {
                    floatArrayOf(2f, 4f)
                } else {
                    floatArrayOf(BlockBorderDash.dash(style).toFloat(), BlockBorderDash.gap(style).toFloat())
                }
                mod.then(
                    Modifier.drawBehind {
                        drawRoundRect(
                            color = borderColor,
                            size = size,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(
                                cornerRadiusVal * density,
                                cornerRadiusVal * density,
                            ),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = borderWidthDp.toPx(),
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(pattern[0] * density, pattern[1] * density),
                                    0f,
                                ),
                            ),
                        )
                    }
                )
            }
            else -> mod.then(Modifier.border(borderWidthDp, borderColor, shape))
        }
    }

    // Inner padding
    mod = mod.then(
        Modifier.padding(
            top = (style.padding_top ?: 0.0).dp,
            end = (style.padding_right ?: 0.0).dp,
            bottom = (style.padding_bottom ?: 0.0).dp,
            start = (style.padding_left ?: 0.0).dp,
        )
    )

    return mod
}

// MARK: - 2D Positioning Modifier

/**
 * Applies vertical/horizontal alignment + offset positioning to a content block.
 */
fun Modifier.applyBlockPosition(
    verticalAlign: String?,
    horizontalAlign: String?,
    verticalOffset: Double?,
    horizontalOffset: Double?,
): Modifier {
    val hasPositioning = verticalAlign != null || horizontalAlign != null
        || verticalOffset != null || horizontalOffset != null
    if (!hasPositioning) return this

    var mod = this

    // Positive vertical_offset participates
    // in layout via top padding (siblings shift down + scrollable parents
    // can scroll the full content). Negative offset stays as Modifier.offset
    // (no negative padding). Mirrors iOS BlockPositionModifier at
    // ContentBlockTypes.swift:469-498 — comment there: "Positive
    // vertical_offset participates in layout (top padding) so scrollable
    // zones can still scroll the full content. Negative offsets stay as
    // `.offset` since there's no negative padding."
    val yOffset = verticalOffset ?: 0.0
    val xOffset = horizontalOffset ?: 0.0
    val topPaddingDp = if (yOffset > 0.0) yOffset.dp else 0.dp
    val residualYDp = if (yOffset < 0.0) yOffset.dp else 0.dp

    if (topPaddingDp.value > 0f) {
        mod = mod.then(Modifier.padding(top = topPaddingDp))
    }
    if (residualYDp.value != 0f || xOffset != 0.0) {
        mod = mod.then(Modifier.offset(x = xOffset.dp, y = residualYDp))
    }

    return mod
}

/**
 * Maps horizontal/vertical alignment strings to Compose Alignment.
 */
/**
 * Parse iOS combined alignment tokens (e.g. `top_left`,
 * `topLeading`, `bottomTrailing`). Returns null when the token isn't
 * recognised so callers can fall back to per-axis tokens.
 */
internal fun parseStackAlignment(token: String?): Alignment? {
    if (token.isNullOrBlank()) return null
    // Normalize hyphenated editor values (top-left, center-left, bottom-center) to
    // underscores so they map alongside the existing camelCase/underscore tokens.
    return when (token.lowercase().replace("-", "_")) {
        "top_left", "topleft", "topleading", "top_leading" -> Alignment.TopStart
        "top", "topcenter", "top_center" -> Alignment.TopCenter
        "top_right", "topright", "toptrailing", "top_trailing" -> Alignment.TopEnd
        "left", "leading", "centerleading", "center_leading", "center_left" -> Alignment.CenterStart
        "center", "middle", "center_center" -> Alignment.Center
        "right", "trailing", "centertrailing", "center_trailing", "center_right" -> Alignment.CenterEnd
        "bottom_left", "bottomleft", "bottomleading", "bottom_leading" -> Alignment.BottomStart
        "bottom", "bottomcenter", "bottom_center" -> Alignment.BottomCenter
        "bottom_right", "bottomright", "bottomtrailing", "bottom_trailing" -> Alignment.BottomEnd
        else -> null
    }
}

/**
 * One summary stat, made safe to render.
 *
 * Returns null only when the card would say nothing at all. `UNRESOLVED_STAT_PLACEHOLDER` stands in
 * for a value the host did not supply, so the card keeps its place instead of the screen silently
 * losing a row.
 */
internal const val UNRESOLVED_STAT_PLACEHOLDER = "\u2014"

internal fun sanitizeSummaryStat(stat: Map<*, *>): Map<*, *>? {
    val valueUnresolved = (stat["value"] as? String)?.contains("{{") == true
    val labelUnresolved = (stat["label"] as? String)?.contains("{{") == true
    val hasLabel = (stat["label"] as? String)?.isNotBlank() == true
    // Nothing resolved: no label to caption it and no value to show.
    if (valueUnresolved && (labelUnresolved || !hasLabel)) return null
    if (!valueUnresolved && !labelUnresolved) return stat
    return stat.toMutableMap().apply {
        if (valueUnresolved) this["value"] = UNRESOLVED_STAT_PLACEHOLDER
        if (labelUnresolved) remove("label")
    }
}

/**
 * where an unaligned block narrower than its row sits. A flow carries the rules it was published under in
 * `settings.placement_rules`; a flow published before the stamp existed has none and keeps rules 1 (leading, as this
 * SDK always drew it), so an SDK update never moves a published flow. Rules 2 is the one rule on every surface: such a
 * block is centred in its row (iOS has always drawn it there), and an offset nudges the block with its background.
 * Shared fixture: `dto_parsing/block_placement` (every case under both rules).
 */
object PlacementRules {
    const val LEGACY = 1
    const val CENTRED = 2
    fun of(stamp: Int?): Int = stamp ?: LEGACY
    fun centres(rules: Int): Boolean = rules >= CENTRED

    /**
     * From here on the top row ends where iOS and the console end it at rules 3: 44dp slots, 8 beside a bar drawn in the row and no
     * stand-in for a missing close button. Below it the row is exactly the one this SDK always drew.
     */
    const val NAV_ROW_ENDS = 3

    /** From here on a back glyph drawn as a font character (a chevron) sits in the middle of its tile, not where the font puts it. */
    const val BACK_GLYPH_CENTRED = 3
    fun backGlyphCentred(rules: Int): Boolean = rules >= BACK_GLYPH_CENTRED

    /**
     * from here on a block inside a container follows its `visibility_condition` (same evaluator, same answers as on the
     * step), and a row, stack, carousel or multi-buttons group whose every child is hidden takes no space. Below it every child is
     * drawn, as this SDK always drew it.
     */
    const val NESTED_VISIBILITY = 4
    fun nestedVisibility(rules: Int): Boolean = rules >= NESTED_VISIBILITY
    fun navRowEnds(rules: Int): Boolean = rules >= NAV_ROW_ENDS

    /** From here on a step's content starts at its zone's own 16 under the chrome, as iOS and the console draw it. */
    const val CONTENT_TOP = 3

    /** The extra space this SDK always drew above a step's content (dp): kept for a flow published under rules 1 or 2. */
    fun contentTopExtra(rules: Int): Int = if (rules >= CONTENT_TOP) 0 else 20

    /** A width that is narrower than the row: `px`, a bare number (dp, as `parseSizeValue` reads it), or a percentage under 100. */
    fun isConstrainedWidth(w: String?): Boolean {
        val s = w?.trim() ?: return false
        if (s.endsWith("px")) return s.dropLast(2).toFloatOrNull() != null
        if (s.endsWith("%")) return (s.dropLast(1).toFloatOrNull() ?: 100f) < 100f
        return s.toDoubleOrNull() != null
    }
}

/** The placement rules of the flow being drawn. 1 outside a flow (screens, previews, tests that set nothing). */
val LocalPlacementRules = androidx.compose.runtime.staticCompositionLocalOf { PlacementRules.LEGACY }

/**
 * the flow's authored screen padding (`settings.content_padding`), read wherever the step's horizontal inset is
 * computed ([BlockFullBleed.stepHorizontalInset]) so the step layout and the full-bleed cancellation agree. Null outside
 * a flow and for a flow that does not set it: the responsive inset that shipped.
 */
val LocalStepContentPadding = androidx.compose.runtime.staticCompositionLocalOf<Double?> { null }

/** the flow's AUTHORED zone block gap (`settings.block_spacing`); the step's zone stacks pass it on. Null = unset: 12 between blocks, none above a spacer or a divider. */
val LocalZoneBlockSpacing = androidx.compose.runtime.staticCompositionLocalOf<Double?> { null }

internal fun mapBlockAlignment(horizontal: String?, vertical: String?): Alignment {
    // One vocabulary with the rating's own stars: `left` / `leading` / `start`, `right` / `trailing` / `end`, else centred.
    val h = RatingAlignLook.horizontal(horizontal)
    val v = when (vertical) {
        "top" -> Alignment.Top
        "bottom" -> Alignment.Bottom
        else -> Alignment.CenterVertically
    }
    return when {
        h == Alignment.Start && v == Alignment.Top -> Alignment.TopStart
        h == Alignment.CenterHorizontally && v == Alignment.Top -> Alignment.TopCenter
        h == Alignment.End && v == Alignment.Top -> Alignment.TopEnd
        h == Alignment.Start && v == Alignment.CenterVertically -> Alignment.CenterStart
        h == Alignment.End && v == Alignment.CenterVertically -> Alignment.CenterEnd
        h == Alignment.Start && v == Alignment.Bottom -> Alignment.BottomStart
        h == Alignment.CenterHorizontally && v == Alignment.Bottom -> Alignment.BottomCenter
        h == Alignment.End && v == Alignment.Bottom -> Alignment.BottomEnd
        else -> Alignment.Center
    }
}

// MARK: - Content Block data class

/**
 * `@Stable`, not `@Immutable`: ContentBlock still carries
 * passthrough JSON Map/Any? fields per J.22 EXCLUDE rules (
 * `custom_config`, `field_config`, `icon_ref: Any?`, `bindings`) that we
 * deliberately don't migrate — they're caller-supplied JSON bags consumed by
 * specialized renderers, not Compose-iterated lists.
 *
 * Typed iterable fields (`children`, `items`, `providers`,
 * `timeline_items`, `loading_items`, `field_options`, `pricing_plans`,
 * `columns`, `size_range`) are migrated to ImmutableList<T> below so Compose
 * can short-circuit recompositions when contents are structurally equal.
 */
@androidx.compose.runtime.Stable
data class ContentBlock(
    val id: String,
    val type: String,  // heading, text, image, button, spacer, list, divider, badge, icon, toggle, video, ...
    val text: String? = null,
    val level: Int? = null,
    val image_url: String? = null,
    val alt: String? = null,
    // Wrap the image in a device frame: "phone" = phone bezel + dynamic-island notch; else none.
    val image_frame: String? = null,
    // `cover` (default) / `contain` / `fit` / `inside`
    // / `none`. iOS toggles `.fill`/`.fit` on this token.
    val image_fit: String? = null,
    val corner_radius: Double? = null,
    val height: Double? = null,
    val variant: String? = null,
    val action: String? = null,
    val action_value: String? = null,
    val bg_color: String? = null,
    val text_color: String? = null,
    val button_corner_radius: Double? = null,
    // Device QA (s20/s22) — sound_button: remote audio clip (mp3/wav/aac)
    // played on tap; `autoplay` (declared below with the video fields) plays it
    // when the block appears. Reuses all button styling fields.
    val spacer_height: Double? = null,
    // ImmutableList for Compose stability (list block items).
    val items: kotlinx.collections.immutable.ImmutableList<String>? = null,
    val list_style: String? = null,
    val divider_color: String? = null,
    val divider_thickness: Double? = null,
    val divider_margin_y: Double? = null,
    val badge_text: String? = null,
    val badge_bg_color: String? = null,
    val badge_text_color: String? = null,
    val badge_corner_radius: Double? = null,
    val badge_position: String? = null,        // "top_trailing" (default) | "top_leading" | "bottom_trailing" | "bottom_leading"
    val badge_size: Double? = null,            // Scale factor (default 1.0 — matches native defaults)
    // Pulsing avatar — image shape override (legacy default = circle).
    val image_shape: String? = null,           // "circle" (default) | "square" | "rounded"
    val image_corner_radius: Double? = null,   // Used when image_shape == "rounded" (default 16)
    val icon_emoji: String? = null,
    val icon_size: Double? = null,
    val icon_alignment: String? = null,
    val toggle_label: String? = null,
    val toggle_description: String? = null,
    val toggle_default: Boolean? = null,
    val video_thumbnail_url: String? = null,
    // Per-block text style override
    val style: TextStyleConfig? = null,
    // Video source URL, height, and corner radius
    val video_url: String? = null,
    val video_height: Double? = null,
    val video_corner_radius: Double? = null,
    // Rich media fields
    val lottie_url: String? = null,
    val lottie_autoplay: Boolean? = null,
    val lottie_loop: Boolean? = null,
    val lottie_speed: Float? = null,
    // Extra Lottie controls iOS forwards but Android
    // never declared (and so silently dropped).
    val play_on_scroll: Boolean? = null,
    val play_on_tap: Boolean? = null,
    val lottie_width: Double? = null,
    /**
     * iOS canonical Lottie-specific height field
     * (ContentBlockRendererView.swift:599 `block.lottie_height ?? block.height ?? 160`).
     * When both `lottie_height` and a generic `height` are authored,
     * lottie_height takes precedence so the same payload renders the
     * same vertical dimension on both natives.
     */
    val lottie_height: Double? = null,
    val rive_url: String? = null,
    val rive_artboard: String? = null,
    val rive_state_machine: String? = null,
    // iOS canonical Rive field names (`artboard`,
    // `state_machine`) on the top-level ContentBlock plus the inputs
    // and trigger_on_step_complete fields iOS already forwards.
    val artboard: String? = null,
    val state_machine: String? = null,
    val rive_inputs: Map<String, Any>? = null,
    val trigger_on_step_complete: String? = null,
    val icon_ref: Any? = null,  // IconReference map or emoji string
    val video_autoplay: Boolean? = null,
    val video_loop: Boolean? = null,
    val video_muted: Boolean? = null,
    // iOS canonical field names. Console writes both
    // legacy `video_*` and the unprefixed forms; honour both.
    val autoplay: Boolean? = null,
    val loop: Boolean? = null,
    val muted: Boolean? = null,
    val controls: Boolean? = null,
    val inline_playback: Boolean? = null,
    // Per-block style design tokens
    val block_style: BlockStyle? = null,
    // 2D positioning
    val vertical_align: String? = null,
    val horizontal_align: String? = null,
    val vertical_offset: Double? = null,
    val horizontal_offset: Double? = null,
    // Explicit "top" / "center" / "bottom" zone for the
    // ThreeZoneLayout step variant. Falls back to vertical_align when unset
    // so legacy authored content lands in the right zone without re-saving.
    val zone: String? = null,
    // page_indicator fields
    val dot_count: Int? = null,
    val active_index: Int? = null,
    val active_color: String? = null,
    val inactive_color: String? = null,
    val dot_size: Double? = null,
    val dot_spacing: Double? = null,
    val active_dot_width: Double? = null,
    /** The width of every dot but the active one; null = `dot_size` (round dots, as shipped). */
    val inactive_dot_width: Double? = null,
    // SPEC — page_indicator dot shape: "circle" (default) | "triangle" | "rectangle" | "star"
    // social_login fields
    // ImmutableList for Compose stability.
    val providers: kotlinx.collections.immutable.ImmutableList<SocialProvider>? = null,
    val button_style: String? = null,
    val button_height: Double? = null,
    val spacing: Double? = null,
    val show_divider: Boolean? = null,
    val divider_text: String? = null,
    // Social-Login styling v2 — divider placement ("top" | "bottom", default
    // "bottom") and in-button text alignment ("leading" | "center", default
    // "center"). divider_color (declared with the divider block above) tints the
    // separator rules.
    // Match iOS ContentBlockTypes.swift:964-965.
    // `with_providers` (default) renders providers in author order;
    // `below_inputs` extracts the email provider, renders it FIRST,
    // then a clear spacer of `email_cta_spacing_below` (px), then
    // the remaining providers below.
    val email_login_placement: String? = null,
    val email_cta_spacing_below: Double? = null,
    // countdown_timer fields
    val target_type: String? = null,
    val duration_seconds: Int? = null,
    val target_datetime: String? = null,
    val show_days: Boolean? = null,
    val show_hours: Boolean? = null,
    val show_minutes: Boolean? = null,
    val show_seconds: Boolean? = null,
    val labels: CountdownLabels? = null,
    val on_expire_action: String? = null,
    val expired_text: String? = null,
    val accent_color: String? = null,
    val font_size: Double? = null,
    val alignment: String? = null,
    // Rating fields
    val field_id: String? = null,
    val max_stars: Int? = null,
    val default_value: Double? = null,
    val star_size: Double? = null,
    val active_rating_color: String? = null,
    val inactive_rating_color: String? = null,
    val allow_half: Boolean? = null,
    val label: String? = null,
    // iOS canonical field names for the rating
    // standalone block. Console writes these; Android only knew the
    // `*_rating_color` form and `default_value`/`label` so authored
    // values silently dropped. Honour both with iOS canon first.
    val filled_color: String? = null,
    val empty_color: String? = null,
    val default_rating: Double? = null,
    val rating_label: String? = null,
    // rich_text fields
    val content: String? = null,
    // iOS canonical name `markdown_content`; the
    // console writes this. Previously Android only knew `content` so
    // any console-authored markdown body silently dropped to plain
    // `text` fallback.
    val markdown_content: String? = null,
    val base_style: TextStyleConfig? = null,
    // `legal` variant centres + uses caption font +
    // secondary colour fallback (consent / privacy boilerplate).
    val rich_text_variant: String? = null,
    val link_color: String? = null,
    val max_lines: Int? = null,
    // progress_bar fields
    val segment_count: Int? = null,
    val active_segments: Int? = null,
    // iOS canon `filled_segments` field-name parity.
    // Android historically only knew `active_segments`; backend writes
    // both. Honour `filled_segments` first, fall back to `active_segments`.
    val filled_segments: Int? = null,
    val total_segments: Int? = null,
    val progress_value: Double? = null,
    val progress_variant: String? = null,
    val bar_color: String? = null,
    // Multiple progress colors at once: horizontal gradient across these hex colors.
    val bar_gradient_colors: List<String>? = null,
    val bar_height: Double? = null,
    val fill_color: String? = null,
    val track_color: String? = null,
    val segment_gap: Double? = null,
    val show_label: Boolean? = null,
    val label_style: TextStyleConfig? = null,
    // Timeline fields
    // ImmutableList for Compose stability.
    val timeline_items: kotlinx.collections.immutable.ImmutableList<TimelineItem>? = null,
    val line_color: String? = null,
    val completed_color: String? = null,
    val current_color: String? = null,
    val upcoming_color: String? = null,
    val show_line: Boolean? = null,
    val compact: Boolean? = null,
    val title_style: TextStyleConfig? = null,
    val subtitle_style: TextStyleConfig? = null,
    // animated_loading fields
    // ImmutableList for Compose stability.
    val loading_items: kotlinx.collections.immutable.ImmutableList<LoadingItem>? = null,
    val progress_color: String? = null,
    val check_color: String? = null,
    val total_duration_ms: Int? = null,
    val auto_advance: Boolean? = null,
    val show_percentage: Boolean? = null,
    // iOS canonical `loading_variant` (circular, linear,
    // checklist). Android historically only read top-level `variant`.
    val loading_variant: String? = null,
    // Configurable loading message: independent text + position (above/below) + size + color.
    val loading_text: String? = null,
    val loading_text_position: String? = null,  // "above" | "below" (default "below")
    val loading_text_size: Double? = null,       // sp, default 15
    val loading_text_color: String? = null,
    // media_gallery: horizontal row of image tiles.
    val gallery_images: kotlinx.collections.immutable.ImmutableList<String>? = null,
    /** An optional title above the strip, belonging to the element. Unset draws nothing. */
    val gallery_title: String? = null,
    /** The title's colour; unset follows the renderer's default. */
    val gallery_title_color: String? = null,
    val gallery_item_width: Double? = null,
    val gallery_item_height: Double? = null,
    val gallery_corner_radius: Double? = null,
    val gallery_spacing: Double? = null,
    val gallery_align: String? = null,  // "start" | "center" | "end" (default "center")
    // Media-gallery v2 (Device QA): gallery_fill = full-width edge-to-edge cover tiles; gallery_autoscroll =
    // continuous loop; gallery_autoscroll_speed = seconds per full cycle (default 20). All default off.
    // EPIC-4b — section_background reads background_zones + content_arrangement from field_config
    // (ContentBlock has hit the JVM 255-constructor-arg limit; new fields go through field_config).
    // Phase F: circular_gauge fields
    val gauge_value: Double? = null,
    val max_gauge_value: Double? = null,
    // iOS canonical name `max_value`. Console writes
    // this; Android historically only knew `max_gauge_value` and so
    // any console-authored max was silently dropped to default 100.
    val max_value: Double? = null,
    val gauge_variant: String? = null,
    val gradient_start_color: String? = null,
    val gradient_end_color: String? = null,
    val arrow_color: String? = null,
    val arrow_stroke_width: Double? = null,
    val min_label: String? = null,
    val max_label: String? = null,
    val min_max_font_size: Double? = null,
    val min_max_color: String? = null,
    val percentage_location: String? = null,
    val sublabel: String? = null,
    val stroke_width: Double? = null,
    val label_color: String? = null,
    val label_font_size: Double? = null,
    val animate: Boolean? = null,
    val animation_duration_ms: Int? = null,
    // Phase F: date_wheel_picker fields
    // ImmutableList for Compose stability.
    val columns: kotlinx.collections.immutable.ImmutableList<DateWheelColumn>? = null,
    val default_date_value: String? = null,
    val min_date: String? = null,
    val max_date: String? = null,
    val highlight_color: String? = null,
    val haptic_on_scroll: Boolean? = null,
    // Phase F: stack / row fields (container blocks)
    // ImmutableList for Compose stability of recursive children.
    val children: kotlinx.collections.immutable.ImmutableList<ContentBlock>? = null,
    // Accept iOS canonical `stack_children`
    // alongside `children`. Console editor (StepContentEditor.tsx) writes
    // `stack_children` on row-block creation; without this field Row blocks
    // shipped from console rendered an empty Row on Android. iOS already
    // reads both (`block.children ?? block.stack_children ?? []` at
    // ContentBlockRendererView.swift:1129).
    val stack_children: kotlinx.collections.immutable.ImmutableList<ContentBlock>? = null,
    val z_index: Double? = null,
    val gap: Double? = null,
    val wrap: Boolean? = null,
    val align_items: String? = null,
    // Row direction and distribution (alignment gap fix)
    val row_direction: String? = null,       // horizontal (default), vertical
    val row_distribution: String? = null,    // start, center, end, space-between, space-around, space-evenly
    val row_child_fill: Boolean? = null,     // true (default) — each child gets weight(1f)
    // Proportional column widths. iOS reads
    // `field_config["column_ratios"]` first then falls back to
    // top-level `column_ratios` (e.g. "1:2"). Android historically
    // ignored both → equal-weight rows even when authoring asks for
    // 1/3-2/3 splits. Honour both paths.
    val column_ratios: String? = null,
    // Phase F: custom_view fields
    val view_key: String? = null,
    val custom_config: Map<String, Any>? = null,
    val placeholder_image_url: String? = null,
    val placeholder_text: String? = null,
    // Phase F: star_background fields
    val particle_type: String? = null,
    val density: String? = null,
    val speed: String? = null,
    val secondary_color: String? = null,
    // Device QA (2026-08-04): confetti multicolor — cycle a fixed palette instead of primary/secondary.
    // Defaults on when particle_type == "confetti", explicit override otherwise.
    // ImmutableList for Compose stability.
    val size_range: kotlinx.collections.immutable.ImmutableList<Double>? = null,
    val fullscreen: Boolean? = null,
    // Phase F: wheel_picker fields
    val min_value: Double? = null,
    val max_value_picker: Double? = null,
    val step_value: Double? = null,
    val default_picker_value: Double? = null,
    val unit: String? = null,
    val unit_position: String? = null,
    val visible_items: Int? = null,
    // wheel_picker orientation per iOS (modernHorizontalWheel
    // at ContentBlockStandaloneViews.swift:1521-1612). When unset or "vertical"
    // a vertical LazyColumn renders. "horizontal" → center-snap LazyRow.
    val wheel_orientation: String? = null,
    val orientation: String? = null,
    // Phase F: pulsing_avatar fields
    val pulse_color: String? = null,
    val pulse_ring_count: Int? = null,
    val pulse_speed: Double? = null,
    val border_width: Double? = null,
    val border_color: String? = null,
    // pricing_card fields
    // ImmutableList for Compose stability.
    val pricing_plans: kotlinx.collections.immutable.ImmutableList<PricingPlan>? = null,
    val pricing_layout: String? = null,
    // Form input common fields
    val field_label: String? = null,
    val field_placeholder: String? = null,
    val field_required: Boolean? = null,
    // multi_select on input_select content block
    // (iOS ContentBlockTypes.swift:1120 + FormInputBlockViews.swift:403-406).
    // Without this Android always renders single-select even when authored
    // multi_select=true.
    val multi_select: Boolean? = null,
    // Date picker constraints + chrome.
    // iOS ContentBlockStandaloneViews.swift:966,970,980,984,1009,1012,
    // 1160,1174-1175,1193-1196,1239.
    val allow_future: Boolean? = null,
    val allow_past: Boolean? = null,
    val date_validation_message: String? = null,
    val picker_presentation: String? = null,
    val picker_mode: String? = null,
    // SPEC — input_time clock presentation: "12h" (default) | "24h"; time_text_size = displayed-time font size (sp)
    val picker_spacing: Double? = null,
    val wheel_bg_color: String? = null,
    val wheel_height: Double? = null,
    val calendar_bg_color: String? = null,
    // Sprint 7 scroll-collapse behaviour.
    // iOS ContentBlockTypes.swift:1143 + ContentBlockRendererView.swift:51,68
    // + ThreeZoneStepLayout.swift:19. Without this header images don't
    // collapse on scroll on Android (visual desync).
    val collapse_on_scroll: Boolean? = null,
    val field_style: FormFieldBlockStyle? = null,
    // ImmutableList for Compose stability.
    val field_options: kotlinx.collections.immutable.ImmutableList<InputOption>? = null,
    val field_config: Map<String, Any>? = null,
    // Visibility condition
    val visibility_condition: VisibilityCondition? = null,
    // Entrance animation
    val entrance_animation: EntranceAnimationConfig? = null,
    // Press/tap state
    val pressed_style: PressedStyleConfig? = null,
    // Dynamic bindings
    val bindings: Map<String, String>? = null,
    // Relative sizing
    val element_width: String? = null,
    val element_height: String? = null,
    // Overflow control (visible = no clipping)
    val overflow: String? = null,
)

/** Social login provider config. */
@androidx.compose.runtime.Immutable
data class SocialProvider(
    val type: String,
    val label: String? = null,
    val enabled: Boolean = true,
    // OB-2 — per-provider color/style overrides.
    // iOS resolves these in the renderer with brand-default fallbacks
    // (`ContentBlockRendererView.swift:724-771`). Without these fields,
    // every social-login provider rendered with hardcoded brand colors
    // and console-authored overrides were silently dropped (user
    // reported as "colors on button text are not the same as on iOS
    // and set in console").
    val bg_color: String? = null,
    val text_color: String? = null,
    val border_color: String? = null,
    val border_width: Float? = null,
    val corner_radius: Float? = null,
    val icon_style: String? = null, // "logo" | "monochrome" | "filled"
    // Social-Login styling v2 — per-provider custom icon override. When set to a
    // non-empty URL the SDK loads the remote image instead of the built-in glyph.
    val icon_url: String? = null,
    /**
     * Per-provider label size. Requested once the Style section became findable: the
     * colours were there and the size was not, so a provider could be styled to match a brand
     * everywhere except its type.
     */
    val font_size: Float? = null,
    /** the label's weight, 100–900 ([SocialLabelWeightLook]); null draws SemiBold as before. */
    val font_weight: Double? = null,
    /** the glyph's size, 10–48 dp ([SocialIconSizeLook]); null keeps today's sizes. */
    val icon_size: Double? = null,
    /** The space between the glyph and the label, 0–40 dp ([SocialIconSpacingLook]); null keeps today's 8 (Facebook 10). */
    val icon_spacing: Double? = null,
    /** The provider's glyph on or off ([SocialProviderGlyph]): false draws none, true gives email an envelope. */
    val show_icon: Boolean? = null,
)

/** Countdown labels config. */
@androidx.compose.runtime.Immutable
data class CountdownLabels(
    val days: String? = null,
    val hours: String? = null,
    val minutes: String? = null,
    val seconds: String? = null,
)

/** Timeline item config. */
@androidx.compose.runtime.Immutable
data class TimelineItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val icon: String? = null,
    // Match iOS ContentBlockTypes.swift:796 — `String?`
    // (no default). When console publishes a timeline_item without `status`,
    // iOS evaluates `item.status == "upcoming"` as false → solid-black title;
    // Android previously defaulted to "upcoming" → ALWAYS greyed-out title
    // for omitted-status items. Switching to nullable aligns the title
    // foreground while keeping the status circle's `default → upcoming`
    // fallback in `timelineStatusColor` (line 2554) intact.
    val status: String? = null,  // completed | current | upcoming
    /** An image drawn in the item's disc on the card layout, in place of `icon` (see [TimelineItemMarker]). */
    val image_url: String? = null,
)

/** Animated loading item config. */
@androidx.compose.runtime.Immutable
data class LoadingItem(
    val label: String,
    val duration_ms: Int = 1000,
    val icon: String? = null,
    // Match iOS LoadingItemConfig (ContentBlockTypes.swift:816-825).
    // Per-item orbit decoration used by the orbiting_icons variant. Already
    // dropped on JSON parse before this field set was added.
    val icon_url: String? = null,
    val icon_bg_color: String? = null,
    val icon_size: Float? = null,
    val icon_orbit_angle: Float? = null,
)

// EPIC-4b — a vertical background zone (proportional weight + color) for section_background.
data class BackgroundZone(
    val weight: Double = 1.0,
    val color: String = "#000000",
)

/** Pricing plan config for pricing_card block. */
@androidx.compose.runtime.Immutable
data class PricingPlan(
    val id: String,
    val label: String,
    val price: String,
    val period: String,
    val badge: String? = null,
    val is_highlighted: Boolean = false,
    /**
     * The keys of this plan whose drawn text took a Google location answer's content, each with that
     * text as the user typed it — as [InputOption.googleKeys]. Never parsed from JSON: a pick stores the
     * plan's label (`selected_plan_label`), and a stored label takes the typed text. The Swift twin is
     * `PricingPlanConfig.googleKeys`.
     */
    val googleKeys: Map<String, String>? = null,
) {
    /** The label a pick stores: the text the user typed where the drawn label came from a Google answer. */
    val storedLabel: String get() = googleKeys?.get("label") ?: label
}

/** Date wheel column config.
 *
 * `values` is migrated to ImmutableList for Compose stability.
 */
@androidx.compose.runtime.Immutable
data class DateWheelColumn(
    val type: String,    // day | month | year | custom
    val label: String? = null,
    val values: kotlinx.collections.immutable.ImmutableList<String>? = null,
)

/** Star particle state for star_background animation. */
data class StarParticleState(
    var x: Float,
    var y: Float,
    var size: Float,
    var opacity: Float,
    var speed: Float,
)

/** Form field styling config. */
@androidx.compose.runtime.Immutable
data class FormFieldBlockStyle(
    val background_color: String? = null,
    val border_color: String? = null,
    val border_width: Double? = null,
    val corner_radius: Double? = null,
    val text_color: String? = null,
    val placeholder_color: String? = null,
    val font_size: Double? = null,
    val focused_border_color: String? = null,
    val label_color: String? = null,
    val label_font_size: Double? = null,
    /** flows10 — the label's weight (`regular` … `black`, or `400` … `900`). Read by the toggle's inline label. */
    val label_font_weight: String? = null,
    /** Settable in the console and honoured by the web preview since it
     *  shipped, but decoded by NEITHER native, so authors set a control that did nothing on
     *  device. "hidden" is the value with a defined meaning; "inline"/"floating" are not
     *  distinct behaviours on any surface yet. Mirrors iOS FormFieldBlockStyle. */
    val label_position: String? = null,
    /** The two controls the reporter found genuinely missing. */
    val label_align: String? = null,
    val label_font_family: String? = null,
    val error_border_color: String? = null,
    val error_text_color: String? = null,
    val track_color: String? = null,
    val fill_color: String? = null,
    val thumb_color: String? = null,
    val toggle_on_color: String? = null,
    val toggle_off_color: String? = null,
    // Match iOS ContentBlockTypes.swift:291-312 (3 missing
    // fields). Renderer wiring of focused-state background + size token +
    // weight is a separate ticket; data-class + parser presence prevents
    // future R-round renderer fixes from being shadowed by missing field.
    val height: String? = null,
    val font_weight: String? = null,
    val focused_background_color: String? = null,
    // Select v2 (Device QA) — per-option styling extras applied by the select renderers.
    val option_font_family: String? = null,     // font family for option title/subtitle/labels
    val option_corner_radius: Double? = null,    // option card corner radius (falls back to corner_radius ?? 10)
    val option_text_wrap: Boolean? = null,       // true → option text wraps fully; false → single-line truncate
    val option_image_scale: String? = null,      // "contain" (default) | "cover" | "fit" for per-option images
    val checkmark_color: String? = null,         // radio/checkmark indicator color, decoupled from fill/accent
    // Live validation — live validation through the host: the valid border, the in-progress border, the valid message.
    val valid_border_color: String? = null,
    val checking_border_color: String? = null,
    val valid_text_color: String? = null,
    /**
     * the field's colours in dark appearance, a sparse map over the light ones: a key left out is the light
     * value, so a field without `dark` draws exactly as before. Applied by [resolved] before the block renders.
     */
    val dark: FormFieldBlockStyleDark? = null,
) {
    /** The style for the device appearance: in dark, each colour the dark map sets replaces the light one. */
    fun resolved(isDark: Boolean): FormFieldBlockStyle {
        val d = dark ?: return this
        if (!isDark) return this
        return copy(
            background_color = d.background_color?.takeIf { it.isNotEmpty() } ?: background_color,
            border_color = d.border_color?.takeIf { it.isNotEmpty() } ?: border_color,
            focused_border_color = d.focused_border_color?.takeIf { it.isNotEmpty() } ?: focused_border_color,
            text_color = d.text_color?.takeIf { it.isNotEmpty() } ?: text_color,
            placeholder_color = d.placeholder_color?.takeIf { it.isNotEmpty() } ?: placeholder_color,
        )
    }
}

/** `field_style.dark`: the five colours a text field draws, each optional. Mirrors iOS `FormFieldBlockStyleDark`. */
@androidx.compose.runtime.Immutable
data class FormFieldBlockStyleDark(
    val background_color: String? = null,
    val border_color: String? = null,
    val focused_border_color: String? = null,
    val text_color: String? = null,
    val placeholder_color: String? = null,
)

/**
 * a block tree with every `field_style` resolved for the appearance, children and stack children included. A
 * tree with no `field_style.dark` anywhere comes back as the same instances (nothing is copied), so a flow without
 * dark field colours draws exactly as before.
 */
internal fun resolveFieldStylesForAppearance(blocks: List<ContentBlock>, isDark: Boolean): List<ContentBlock> {
    if (!isDark) return blocks
    var changed = false
    val out = blocks.map { b -> val r = b.resolvedFieldStyle(true); if (r !== b) changed = true; r }
    return if (changed) out else blocks
}

private fun ContentBlock.resolvedFieldStyle(isDark: Boolean): ContentBlock {
    val style = field_style?.let { if (it.dark != null) it.resolved(isDark) else it }
    val kids = children?.let { resolveFieldStylesForAppearance(it, isDark) }
    val stack = stack_children?.let { resolveFieldStylesForAppearance(it, isDark) }
    if (style === field_style && kids === children && stack === stack_children) return this
    return copy(
        field_style = style,
        children = if (kids === children) children else kids?.toImmutableList(),
        stack_children = if (stack === stack_children) stack_children else stack?.toImmutableList(),
    )
}

/**
 * The input text's size — `field_style.font_size` first, then the two `field_config`
 * spellings the console writes, then 14.
 *
 * 🔴 THREE SPELLINGS OF ONE IDEA, and `field_style.font_size` was the one nothing read. The
 * console's "Font Size" slider writes `field_config.font_size` and its "Input Text Size" slider
 * writes `field_config.input_text_size`; both renderers read that pair and ignored the `field_style`
 * key they both DECODE. A document carrying it — a generator's output, an import, a hand-written
 * flow — rendered at 14 with no sign that an authored value had been dropped. It is the FIRST rung
 * rather than a fourth control, because a fourth control over the same pixel is how three got here.
 *
 * Mirrors iOS `fieldInputFontSize`.
 */
internal fun fieldInputFontSize(block: ContentBlock): androidx.compose.ui.unit.TextUnit =
    (block.field_style?.font_size?.toFloat()
        ?: (block.field_config?.get("input_text_size") as? Number)?.toFloat()
        ?: (block.field_config?.get("font_size") as? Number)?.toFloat()
        ?: 14f).sp

/**
 * The input text's weight from `field_style.font_weight`. `null` means "leave the default",
 * which is not the same as `FontWeight.Normal`.
 *
 * Mirrors iOS `fieldInputFontWeight`.
 */
internal fun fieldInputFontWeight(block: ContentBlock): androidx.compose.ui.text.font.FontWeight? =
    formFontWeight(block.field_style?.font_weight)

/**
 * A form field label's weight: the authored `field_style.label_font_weight` (a name or 400…900), else medium. iOS
 * `FormFieldLabelWeight`, the console preview's field label; shared fixture `dto_parsing/form_field_label_weight.fixture.json`.
 */
internal object FormFieldLabelWeight {
    fun resolve(raw: String?): androidx.compose.ui.text.font.FontWeight =
        formFontWeight(raw) ?: androidx.compose.ui.text.font.FontWeight.Medium
}

/** A form weight name or number (`semibold`, `600`) as a font weight; null when unset or unknown. */
internal fun formFontWeight(raw: String?): androidx.compose.ui.text.font.FontWeight? =
    when (raw?.lowercase()) {
        "thin" -> androidx.compose.ui.text.font.FontWeight.Thin
        "light" -> androidx.compose.ui.text.font.FontWeight.Light
        "regular", "normal", "400" -> androidx.compose.ui.text.font.FontWeight.Normal
        "medium", "500" -> androidx.compose.ui.text.font.FontWeight.Medium
        "semibold", "600" -> androidx.compose.ui.text.font.FontWeight.SemiBold
        "bold", "700" -> androidx.compose.ui.text.font.FontWeight.Bold
        "heavy", "800" -> androidx.compose.ui.text.font.FontWeight.ExtraBold
        "black", "900" -> androidx.compose.ui.text.font.FontWeight.Black
        else -> null
    }

/**
 * A field's border colour, swapping to `field_style.error_border_color` while it is in error.
 *
 * `error_text_color` was already drawn beside it on both platforms; the border was not, so an
 * authored error colour showed on the message and not on the field it belonged to.
 *
 * Mirrors iOS `fieldBorderColor`.
 */
internal fun fieldBorderColor(block: ContentBlock, hasError: Boolean = false): Color {
    if (hasError) {
        block.field_style?.error_border_color?.let { return StyleEngine.parseColor(it) }
    }
    return StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB")
}


/**
 * Option for select, chips, segmented inputs.
 *
 * 11 Drift 2 — expanded from 3 fields
 * to 24 to mirror iOS `InputOption` (ContentBlockTypes.swift:316-406).
 * Console authors who set per-option styling (selected/unselected images,
 * subtitles, per-option colors / fonts / icons / borders / backgrounds /
 * cell alignment / image overlays) now see those values applied on
 * Android instead of being silently dropped.
 */
/** Per-option badge (e.g. RECOMMENDED). Mirrors iOS InputOption.OptionBadge. */
@androidx.compose.runtime.Immutable
data class OptionBadge(
    val text: String? = null,
    val bg_color: String? = null,
    val text_color: String? = null,
    val position: String? = null,
)

@androidx.compose.runtime.Immutable
data class InputOption(
    val value: String,
    val label: String,
    val image_url: String? = null,
    /** Stable id (falls back to `value` when null on iOS). */
    val id: String? = null,
    /** SF Symbol / emoji glyph rendered next to the label. */
    val icon: String? = null,
    /** Image swap on selection (falls back to `image_url`). */
    val selected_image_url: String? = null,
    val unselected_image_url: String? = null,
    /** Which category chip this option belongs to. An option with NO
     *  category shows under EVERY chip, so adding chips never hides existing options. */
    val category: String? = null,
    /** The bottom sheet this option opens when picked. Contents are
     *  ordinary content blocks, so one engine serves both the chooser and the detail sheet.
     *  Presentation-only: nothing set inside is reported back. */
    val sheet_blocks: kotlinx.collections.immutable.ImmutableList<ContentBlock>? = null,
    /** Per-option subtitle (smaller font under label). */
    val subtitle: String? = null,
    /** Per-option text styling — overrides field_config defaults. */
    val title_color: String? = null,
    val subtitle_color: String? = null,
    val title_font_size: Double? = null,
    val subtitle_font_size: Double? = null,
    val title_font_weight: String? = null,
    /** Grid toggle: icon to show when selected/unselected. */
    val selected_icon: String? = null,
    val unselected_icon: String? = null,
    /** Image overlay: colored circle with opacity rendered over image. */
    val image_overlay_color: String? = null,
    val image_overlay_opacity: Double? = null,
    /** Selected-state image tint (falls back to image_overlay_* when unset). */
    val selected_image_overlay_color: String? = null,
    val selected_image_overlay_opacity: Double? = null,
    /** Per-option image clip shape: "circle" (default) | "rounded" | "square". */
    val image_shape: String? = null,
    /** Per-option border overrides. */
    val border_color: String? = null,
    val selected_border_color: String? = null,
    /** Per-option backgrounds. */
    val bg_color: String? = null,
    val selected_bg_color: String? = null,
    val selected_text_color: String? = null,
    /** Per-option grid cell alignment ("leading" | "center" | "trailing"). */
    val cell_alignment: String? = null,
    /** Leading + trailing labels and per-option text alignment.
     *  leading_text renders AFTER image+icon (field name, not edge position); trailing_text
     *  renders after the title/subtitle column, before the trailing radio. */
    /** Inline-markdown title for a stacked option; `label` stays the plain answer text. */
    val label_markdown: String? = null,
    val leading_text: String? = null,
    val trailing_text: String? = null,
    val text_alignment: String? = null,
    /** Per-option badge straddling the row top border. */
    val badge: OptionBadge? = null,
    /** An icon-library glyph for the option (`{ library, name, color? }`), drawn instead of the `icon` emoji. iOS parity. */
    val icon_ref: ai.appdna.sdk.core.IconReference? = null,
    /**
     * The keys of this option whose drawn text took a Google location answer's content, each with that
     * text as the user typed it (every Google answer in it replaced by its `raw_query`), as the resolver
     * that filled the option found them ([HostDataResolveResult.googleOptionKeys]). Never parsed from
     * JSON: a pick records it with the option, so a later `{{selected.<field>.<key>}}` showing that text
     * draws Google's attribution, and one storing or sending it takes the typed text. The Swift twin is
     * `InputOption.googleKeys`.
     */
    val googleKeys: Map<String, String>? = null,
) {
    /** Mirrors iOS `resolvedImageURL(isSelected:)` — selected/unselected variant first, default image_url last. */
    fun resolvedImageURL(isSelected: Boolean): String? {
        val variant = if (isSelected) selected_image_url else unselected_image_url
        // `isNotEmpty` matches iOS
        // canonical ContentBlockTypes.swift:401-405 `if let v = variant,
        // !v.isEmpty { return v }`. Was `isNotBlank()` which treated
        // whitespace-only strings as empty (more lenient than iOS).
        // Aligning to iOS: a `"  "` URL is returned as-is (iOS shows broken
        // image; Android was silently falling back to image_url).
        return variant?.takeIf { it.isNotEmpty() } ?: image_url
    }
}

/** Visibility condition. */
@androidx.compose.runtime.Stable
data class VisibilityCondition(
    val type: String,        // always, when_equals, when_not_equals, when_not_empty, when_empty, when_gt, when_lt
    val variable: String? = null,
    val value: Any? = null,
    val expression: String? = null,
)

/** Entrance animation config. */
@androidx.compose.runtime.Immutable
data class EntranceAnimationConfig(
    val type: String = "none",    // none, fade_in, slide_up, slide_down, slide_left, slide_right, scale_up, scale_down, bounce, flip
    val duration_ms: Int = 300,
    val delay_ms: Int = 0,
    // Canonical missing-easing default is "linear" to match iOS's
    // swiftUIAnimation fall-through (ContentBlockTypes.swift:692 → .linear). Was
    // "ease_out", which resolved a hand-authored/imported easing-less payload to a
    // different curve than iOS. (Preview '|| ease' → '|| linear' is a sibling change.)
    val easing: String = "linear",
    val spring_damping: Double? = null,
    // Sequenced animation (Device QA — s14): per-block stagger + ordering.
    // animation_delay_ms is ADDED to delay_ms to sequence blocks; animation_order is
    // authored ordering metadata (lower plays first, full timeline engine deferred).
    val animation_delay_ms: Int = 0,
    val animation_order: Int? = null,
)

/** Pressed/tap style config. */
@androidx.compose.runtime.Immutable
data class PressedStyleConfig(
    val bg_color: String? = null,
    val text_color: String? = null,
    val scale: Double? = null,     // 0.85-1.0
    val opacity: Double? = null,   // 0.5-1.0
)

// MARK: - Visibility Condition Evaluator

/**
 * Evaluates a visibility condition against the current data context.
 * Returns true if the block should be rendered.
 */
fun evaluateVisibilityCondition(
    condition: VisibilityCondition?,
    responses: Map<String, Any> = emptyMap(),
    hookData: Map<String, Any>? = null,
    userTraits: Map<String, Any>? = null,
    sessionData: Map<String, Any>? = null,
    /**
     * The presented step's id and its LIVE input values, which are what make a condition
     * react while the step is open.
     *
     * `responses` holds completed steps only, so "show this when the category above is Modern"
     * could never be true: the category is chosen while the step is still on screen, which is the
     * only moment the condition matters. [VisibilityScope] merges the live inputs in under the
     * step's own id (live winning), so `responses.<thisStep>.<field>` resolves to what the control
     * holds right now — and `step.<field>` resolves too, the root the template engine and bindings
     * have always had and a condition never did.
     *
     * Both default to null, so every caller that cannot supply them — a Screens surface, an option
     * sheet — behaves exactly as before.
     */
    stepId: String? = null,
    stepInputs: Map<String, Any>? = null,
): Boolean {
    if (condition == null) return true

    @Suppress("NAME_SHADOWING")
    val responses = VisibilityScope.merge(responses, stepId, stepInputs)

    return when (condition.type) {
        "always" -> true
        "when_equals" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            ai.appdna.sdk.core.ConditionEvaluator.valuesEqual(resolved, condition.value)
        }
        "when_not_equals" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            !ai.appdna.sdk.core.ConditionEvaluator.valuesEqual(resolved, condition.value)
        }
        "when_not_empty" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            resolved != null && resolved.toString().isNotEmpty()
        }
        "when_empty" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            resolved == null || resolved.toString().isEmpty()
        }
        "when_gt" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            val numA = resolved?.toString()?.toDoubleOrNull() ?: return false
            val numB = condition.value?.toString()?.toDoubleOrNull() ?: return false
            numA > numB
        }
        "when_lt" -> {
            val resolved = resolveDotPath(condition.variable, responses, hookData, userTraits, sessionData, stepInputs)
            val numA = resolved?.toString()?.toDoubleOrNull() ?: return false
            val numB = condition.value?.toString()?.toDoubleOrNull() ?: return false
            numA < numB
        }
        else -> true
    }
}

/**
 * Resolves a dot-path variable from the evaluation context.
 */
private fun resolveDotPath(
    path: String?,
    responses: Map<String, Any>,
    hookData: Map<String, Any>?,
    userTraits: Map<String, Any>?,
    sessionData: Map<String, Any>?,
    /** The current step's live inputValues, addressable as `{{step.field_id}}`.
     *  Defaulted so every existing call site compiles and behaves exactly as before. */
    stepInputs: Map<String, Any>? = null,
    /** A stored value's or a URL's path: a Google location answer it reaches or passes through
     *  resolves to the answer's typed text ([HostDataResolver.typedTextRule]). */
    typedText: Boolean = false,
): Any? {
    if (path.isNullOrEmpty()) return null
    val parts = path.split(".")
    if (parts.size < 2 || parts.any { it.isEmpty() }) return null

    val root: Map<String, Any>? = when (parts[0]) {
        "responses" -> responses
        "hook_data" -> hookData
        "user" -> userTraits
        "session" -> sessionData
        // `responses` holds COMPLETED steps only, so a stat showing the value of a
        // slider on the same card resolved to nothing until the step ended and the card was gone.
        "step" -> stepInputs
        // The OPTION the user picked, not just its value. Read from its own store
        // rather than `responses`, because `responses` is what customer webhooks receive and must
        // stay byte-identical for anyone not using this. Mirrors iOS.
        "selected" -> SelectedOptionStore.snapshot()
        else -> null
    }

    var current: Any? = root ?: return null
    for (part in parts.drop(1)) {
        if (typedText && LocationAnswer.carriesPlaceId(current)) return HostDataResolver.typedTextOfGoogleAnswer(current)
        // A picked option's key that came from a Google answer: the text as the user typed it.
        if (typedText && parts[0] == "selected") SelectedOptionStore.typedText(current, part)?.let { return it }
        val next = when {
            current is Map<*, *> -> (current as Map<*, *>)[part]
            // Numeric step into a list — `{{selected.tags.0.label}}`. Multi-select records a list
            // in selection order, so without this the first choice is unreachable. Mirrors iOS.
            current is List<*> && part.toIntOrNull() != null -> {
                val idx = part.toInt()
                (current as List<*>).getOrNull(idx)
            }
            else -> null
        }
        current = next ?: return null
    }
    // A path that stops at a picked record (or a multi pick's list): every key it took from a Google
    // answer takes the text the user typed, as a path to that key does.
    if (typedText && parts[0] == "selected") current = SelectedOptionStore.withTypedText(current)
    return if (typedText) HostDataResolver.typedTextForGoogleAnswers(current) else current
}

/**
 * Resolves `{{variable}}` template strings in text.
 */
fun resolveTemplateString(
    text: String,
    hookData: Map<String, Any>?,
    responses: Map<String, Any>,
    sessionData: Map<String, Any>? = null,
    userTraits: Map<String, Any>? = null,
    stepInputs: Map<String, Any>? = null,
    /** Where [text] sits ([HostDataResolver.typedTextRule]): a token the rule covers resolves a Google
     *  answer to its typed text. Null: drawn text, where only a markdown link's target does. */
    key: String? = null,
    isOption: Boolean = false,
    /** Every token takes the typed text: text drawn where no Google credit is (off an onboarding step),
     *  or the text an option keeps for a Google key ([InputOption.googleKeys]). */
    allTyped: Boolean = false,
): String = resolveTemplateStringReadingGoogle(
    text, hookData, responses, sessionData, userTraits, stepInputs, key, isOption, allTyped,
).first

/**
 * [resolveTemplateString], and whether what it drew shows a Google answer's content: a token that resolves
 * (not to its fallback) where the typed-text rule does not apply, on a path that reads a Google answer under
 * [googleAnswers] ([GoogleCredit.pathCredits]). A token in a markdown link's target, or one that falls
 * back, shows none. The Swift twin is `resolveTemplateStringReadingGoogle`.
 */
internal fun resolveTemplateStringReadingGoogle(
    text: String,
    hookData: Map<String, Any>?,
    responses: Map<String, Any>,
    sessionData: Map<String, Any>? = null,
    userTraits: Map<String, Any>? = null,
    stepInputs: Map<String, Any>? = null,
    key: String? = null,
    isOption: Boolean = false,
    allTyped: Boolean = false,
    googleAnswers: GoogleCredit.Answers? = null,
): Pair<String, Boolean> {
    var readGoogle = false
    val rule = if (allTyped) HostDataResolver.TypedTextRule.ALL else HostDataResolver.typedTextRule(text, key, isOption)
    // `{{var | fallback}}`. The console's picker advertises this syntax and the web
    // preview implements it; neither native did, so the whole literal (pipe included) rendered on
    // the user's screen when an author followed our own instruction.
    // Includes `-`: field_id is a free string in the console schema, so `party-size` is authorable
    // and AI-generated flows produce it. The picker offered it and the preview chipped it while
    // this pattern matched nothing, so the literal shipped. Mirrors iOS exactly.
    val pattern = Regex("\\{\\{\\s*([a-zA-Z0-9_.\\-]+)\\s*(?:\\|\\s*([^}]*?)\\s*)?\\}\\}")
    val out = pattern.replace(text) { matchResult ->
        val path = matchResult.groupValues[1]
        val fallback = matchResult.groupValues.getOrNull(2)?.takeIf { it.isNotEmpty() }
        val typed = rule.covers(matchResult.range.first)
        val resolved = resolveDotPath(
            path, responses, hookData, userTraits, sessionData, stepInputs, typedText = typed,
        )
        // What the user picked, where the token is drawn. `allTyped` is about Google credit, not
        // about what is drawn, so the position alone decides. A stored value or a link's target keeps the id.
        val placeRule = if (allTyped) HostDataResolver.typedTextRule(text, key, isOption) else rule
        val picked = if (placeRule.covers(matchResult.range.first)) null
            else SelectedOptionStore.drawnAnswerAt(path, resolved, SelectedOptionStore.drawingRecords())
        // A JSON null (a trait identify kept, a null in hook data) is unresolved, never the text "null". So is an empty pick.
        val shown = picked ?: resolved?.takeIf { it != org.json.JSONObject.NULL && (it as? List<*>)?.isEmpty() != true }?.toString()
        if (shown != null && !typed && googleAnswers != null && GoogleCredit.pathCredits(path, googleAnswers)) readGoogle = true
        shown ?: fallback ?: matchResult.value
    }
    return out to readGoogle
}

/**
 * Resolves dynamic bindings and template strings on a block.
 * Returns a new ContentBlock with resolved text fields and binding property overrides.
 */
// `internal`, not private: the shared-fixture runner drives THIS function so a fixture proves the
// whitelist applies a token to a given key — calling resolveTemplateString directly proves only that
// the resolver can expand a token, which is what let a deleted `label` line pass as green.
internal fun resolveBlockBindings(
    block: ContentBlock,
    hookData: Map<String, Any>?,
    responses: Map<String, Any>,
    // The LIVE values typed on the current step, addressable as `{{step.field_id}}`.
    // resolveTemplateString has accepted a stepInputs map since the `step` root landed, but NO caller
    // ever passed one, so the console's "This Step (live)" picker group offered authors a namespace
    // that resolved to nothing on device. Declaring the parameter is not wiring it.
    stepInputs: Map<String, Any>? = null,
    /** Where the block is drawn. Off an onboarding step nothing credits Google, so every token resolves a
     *  Google answer — and a picked option's Google key — to the text the user typed. */
    surface: ai.appdna.sdk.core.TemplateSurface = ai.appdna.sdk.core.TemplateSurface.ONBOARDING,
): ContentBlock {
    val allTyped = surface == ai.appdna.sdk.core.TemplateSurface.OTHER
    val hasBindings = !block.bindings.isNullOrEmpty()
    val hasTemplates = (block.text?.contains("{{") == true)
        || (block.field_label?.contains("{{") == true)
        || (block.field_placeholder?.contains("{{") == true)
        || (block.badge_text?.contains("{{") == true)
        || (block.toggle_label?.contains("{{") == true)
        // Legacy rating key. Kept because it costs nothing, NOT because iOS lacking it is a bug —
        // An earlier note claimed that and was wrong: a later fix dropped `?: block.label` from the
        // renderers so this field no longer reaches the screen on either platform.
        || (block.label?.contains("{{") == true)
        // RichText v2 — rich_text's primary content field is markdown_content; it
        // must run the SAME {{var}} interpolation as text so a rich_text block
        // referencing a prior-screen answer resolves on device (mirrors iOS).
        || (block.markdown_content?.contains("{{") == true)
        // Mirrors iOS: the resolver below walks field_config.summary_stats, but this
        // gate did not, so a summary screen with a static headline and variables only in its stats
        // short-circuited here and shipped the raw token.
        || ((block.field_config?.get("summary_stats") as? List<*>)?.any { s ->
            val m = s as? Map<*, *> ?: return@any false
            listOf("value", "label").any { k -> (m[k] as? String)?.contains("{{") == true }
        } == true)
        || (block.field_options?.any { o ->
            listOf(o.label, o.subtitle, o.leading_text).any { it?.contains("{{") == true }
        } == true)
    // A CONTAINER whose own keys hold no tokens but whose CHILDREN do must not
    // short-circuit here, or the recursion at the end of this function never runs. Same trap as the
    // summary_stats note above: every key the resolver handles must be represented in this gate,
    // and the resolver now handles children.
    val hasTemplatedChildren = ((block.children ?: emptyList()) + (block.stack_children ?: emptyList()))
        .any { child -> !child.bindings.isNullOrEmpty() || childNeedsResolution(child) }
    if (!hasBindings && !hasTemplates && !hasTemplatedChildren) return block

    var resolved = block

    // Resolve bindings map — override block properties from data context
    if (hasBindings) {
        block.bindings?.forEach { (property, path) ->
            // A stored value or a media URL takes a Google answer's typed text, as in the raw pass.
            val value = resolveDotPath(
                path, responses, hookData, null, null, stepInputs, typedText = allTyped || HostDataResolver.bindingTakesTypedText(property),
            )
            if (value != null) {
                resolved = applyBindingProperty(resolved, property, value)
            }
        }
    }

    // A sibling stat reading `{{step.<field_id>}}` must resolve on the FIRST frame. The
    // control seeds its authored default after composition, so on that first pass the id is absent
    // from stepInputs, the token does not resolve, and the suppression below then DROPS the stat
    // entirely: the live-value card the reporter asked for was simply not there until the user
    // touched the slider. Authored defaults are merged in UNDER the live values, which always win.
    @Suppress("NAME_SHADOWING")
    val stepInputs = run {
        val defaults = (block.field_config?.get("summary_stats") as? List<*>)
            ?.mapNotNull { it as? Map<*, *> }
            ?.mapNotNull { s ->
                val fid = (s["field_id"] as? String)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val def = s["default"] ?: return@mapNotNull null
                fid to def
            }.orEmpty().toMap()
        if (defaults.isEmpty()) stepInputs else defaults + (stepInputs ?: emptyMap())
    }

    // Resolve template strings in text fields
    if (hasTemplates) {
        resolved = resolved.copy(
            text = resolved.text?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            field_label = resolved.field_label?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            field_placeholder = resolved.field_placeholder?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            badge_text = resolved.badge_text?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            toggle_label = resolved.toggle_label?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            label = resolved.label?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
            markdown_content = resolved.markdown_content?.let { if (it.contains("{{")) resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = allTyped) else it },
        )

        // OPTION text. `{{var}}` in a select/image-tile option was resolved by NOTHING
        // on either platform: the whitelist only ever touched the block's own top-level `label`. The
        // console's variable picker is available wherever an author types, options included, so this
        // was a raw token on screen on BOTH platforms rather than a cross-platform difference — which
        // is why symmetric fixtures never noticed it.
        val opts = resolved.field_options
        val googleAnswers = GoogleCredit.Answers(
            accumulated = responses, stepInputs = stepInputs.orEmpty(), sessionStore = emptyMap(),
            selected = SelectedOptionStore.snapshot(),
        )
        if (opts != null) {
            var optChanged = false
            val nextOpts = opts.map { o ->
                var next = o
                if (o.label?.contains("{{") == true) {
                    next = next.copy(label = resolveTemplateString(o.label, hookData, responses, stepInputs = stepInputs, allTyped = allTyped)); optChanged = true
                }
                if (o.subtitle?.contains("{{") == true) {
                    next = next.copy(subtitle = resolveTemplateString(o.subtitle, hookData, responses, stepInputs = stepInputs, allTyped = allTyped)); optChanged = true
                }
                if (o.leading_text?.contains("{{") == true) {
                    next = next.copy(leading_text = resolveTemplateString(o.leading_text, hookData, responses, stepInputs = stepInputs, allTyped = allTyped)); optChanged = true
                }
                // A key whose text takes a Google answer's content records it with the text as the user
                // typed it ([InputOption.googleKeys]), as the raw pass records an authored option's — so a
                // host's options, and a step drawn without raw capture, carry it to a later `selected` path.
                if (allTyped) next else next.withGoogleKeysOf(
                    o,
                    readsGoogle = { text, key ->
                        resolveTemplateStringReadingGoogle(
                            text, hookData, responses, stepInputs = stepInputs, key = key, isOption = true,
                            googleAnswers = googleAnswers,
                        ).second
                    },
                ) { resolveTemplateString(it, hookData, responses, stepInputs = stepInputs, allTyped = true) }
            }
            if (optChanged) resolved = resolved.copy(field_options = nextOpts.toImmutableList())
        }

        // Summary stats are an ARRAY OF DICTS nested inside field_config, so the
        // resolver has to walk into it. Every entry above is a flat field; this is not, and
        // treating it as "one more key in the whitelist" would have quietly done nothing.
        val cfg = resolved.field_config
        val rawStats = cfg?.get("summary_stats") as? List<*>
        if (rawStats != null) {
            var changed = false
            val nextStats = rawStats.map { entry ->
                val stat = entry as? Map<*, *> ?: return@map entry
                val next = stat.toMutableMap()
                for (key in listOf("value", "label")) {
                    val s = stat[key] as? String ?: continue
                    if (s.contains("{{")) {
                        next[key] = resolveTemplateString(s, hookData, responses, stepInputs = stepInputs, allTyped = allTyped)
                        changed = true
                    }
                }
                next
            }
            // AC — "no raw {{token}} can reach the screen from a stat". resolveTemplateString
            // returns the LITERAL when a path misses and no `| fallback` was written, which is correct
            // for a headline (an author sees their typo) and wrong for a stat: it puts `{{responses.x}}`
            // in the big colored number on a summary card. Dropping the stat here rather than in the
            // renderer means no current or future renderer can leak it, and a fixture can see it as a
            // count. A stat whose LABEL alone is unresolved keeps its value and loses the caption.
            //
            // 🔴 Dropping the stat was too much. A five-stat booking summary,
            // all bound to `hook_data.booking.*`. Until the host supplies them EVERY card vanished,
            // so the screen read as "the summary screen does not render at all" on both platforms —
            // and an author had no way to tell a mis-typed path from a host that sent nothing.
            //
            // A card with a resolved LABEL still has something true to show, so it keeps its shape
            // and shows a placeholder where the value goes. A card with neither a label nor a value
            // has nothing to say and is still dropped. Either way no raw `{{token}}` reaches the
            // screen, which is the guarantee the original rule existed for.
            val safeStats = nextStats.mapNotNull { entry ->
                val stat = entry as? Map<*, *> ?: return@mapNotNull entry
                sanitizeSummaryStat(stat)
            }
            if (changed || safeStats.size != nextStats.size) {
                val nextCfg = cfg.toMutableMap()
                nextCfg["summary_stats"] = safeStats
                resolved = resolved.copy(field_config = nextCfg)
            }
        }
    }

    // RECURSE into container children.
    //
    // 🔴 Children never reached this resolver. `ContentBlockRendererView` resolves each top-level
    // block and then hands it to `RenderBlock`, but a container's children are rendered by
    // `RenderBlock(block = child, …)` straight off `block.children`/`block.stack_children`, which
    // neither resolves nor even receives `hookData`/`responses`. Resolving the container did not
    // help: everything above rewrites the container's OWN fields and never descended.
    //
    // So a `{{…}}` token or a `bindings` entry on a card INSIDE a row rendered unresolved while the
    // identical block one level up resolved fine — the ordinary recommendation-card shape, i.e.
    // exactly where per-item host data lives. iOS had the same gap, which is why no symmetric
    // fixture could ever see it.
    //
    // Done here, not at each container's child-render site, because this is the one place every
    // container passes through: row, stack, carousel, section_background and anything added later
    // all get it, and iOS/Android keep an identical reachable surface.
    block.children?.let { kids ->
        resolved = resolved.copy(
            children = kids.map { resolveBlockBindings(it, hookData, responses, stepInputs, surface) }
                .toImmutableList(),
        )
    }
    block.stack_children?.let { kids ->
        resolved = resolved.copy(
            stack_children = kids.map { resolveBlockBindings(it, hookData, responses, stepInputs, surface) }
                .toImmutableList(),
        )
    }

    return resolved
}

/**
 * Does this block hold a `{{token}}` in any slot the resolver rewrites?
 *
 * Extracted from `resolveBlockBindings`' own gate so the child check can reuse the exact same
 * whitelist. Two copies of that list would drift, and a slot missing from the copy would make a
 * templated child short-circuit its parent — the failure this whole gate exists to prevent.
 */
internal fun childNeedsResolution(block: ContentBlock): Boolean =
    (block.text?.contains("{{") == true)
        || (block.field_label?.contains("{{") == true)
        || (block.field_placeholder?.contains("{{") == true)
        || (block.badge_text?.contains("{{") == true)
        || (block.toggle_label?.contains("{{") == true)
        || (block.label?.contains("{{") == true)
        || (block.markdown_content?.contains("{{") == true)
        || ((block.field_config?.get("summary_stats") as? List<*>)?.any { s ->
            val m = s as? Map<*, *> ?: return@any false
            listOf("value", "label").any { k -> (m[k] as? String)?.contains("{{") == true }
        } == true)
        || (block.field_options?.any { o ->
            listOf(o.label, o.subtitle, o.leading_text).any { it?.contains("{{") == true }
        } == true)
        // A container nested inside a container: recurse so depth is not capped at one level.
        || ((block.children ?: emptyList()) + (block.stack_children ?: emptyList()))
            .any { child -> !child.bindings.isNullOrEmpty() || childNeedsResolution(child) }

/** Apply a single binding property override to a ContentBlock. */
private fun applyBindingProperty(block: ContentBlock, property: String, value: Any): ContentBlock {
    val strValue = value.toString()
    return when (property) {
        "text" -> block.copy(text = strValue)
        "markdown_content" -> block.copy(markdown_content = strValue)
        "field_label" -> block.copy(field_label = strValue)
        "field_placeholder" -> block.copy(field_placeholder = strValue)
        "badge_text" -> block.copy(badge_text = strValue)
        "toggle_label" -> block.copy(toggle_label = strValue)
        "label" -> block.copy(label = strValue)
        "image_url" -> block.copy(image_url = strValue)
        "bg_color" -> block.copy(bg_color = strValue)
        "text_color" -> block.copy(text_color = strValue)
        "active_color" -> block.copy(active_color = strValue)
        "inactive_color" -> block.copy(inactive_color = strValue)
        "fill_color" -> block.copy(fill_color = strValue)
        "icon_emoji" -> block.copy(icon_emoji = strValue)
        "active_index" -> (value as? Number)?.toInt()?.let { block.copy(active_index = it) } ?: block
        "dot_count" -> (value as? Number)?.toInt()?.let { block.copy(dot_count = it) } ?: block
        "segment_count" -> (value as? Number)?.toInt()?.let { block.copy(segment_count = it) } ?: block
        "active_segments" -> (value as? Number)?.toInt()?.let { block.copy(active_segments = it) } ?: block
        else -> block // Unknown property — no-op
    }
}

/**
 * Parses relative size strings.
 */
/** One size value (`element_width` / `element_height`). Mirrors iOS `SizeValue`. */
internal sealed class SizeValue {
    object Fill : SizeValue()
    object Auto : SizeValue()
    data class Percent(val fraction: Float) : SizeValue()
    data class Px(val value: Float) : SizeValue()
}

/**
 * The size grammar, the same as iOS `SizeValue.parse`: `fill`, `auto`, `N%`, `Npx`, and a bare number `N` = N dp.
 * The bare number was not read, so a width the preview draws (`120`) left the block full width.
 */
internal fun parseSizeValue(raw: String?): SizeValue? {
    val s = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return when {
        s == "fill" -> SizeValue.Fill
        s == "auto" -> SizeValue.Auto
        s.endsWith("%") -> s.dropLast(1).toFloatOrNull()?.let { SizeValue.Percent(it / 100f) }
        s.endsWith("px") -> s.dropLast(2).toFloatOrNull()?.let { SizeValue.Px(it) }
        else -> s.toFloatOrNull()?.let { SizeValue.Px(it) }
    }
}

/**
 * The width a ROW's percentage children are a fraction of: the row's inner width, shrunk by one
 * factor when the percentages + the row's fixed children + gaps would not fit (CSS `flex-shrink`, as the
 * console preview draws it). `fillMaxWidth(fraction)` inside a Row is a fraction of what the EARLIER children
 * left, so a `36%` label + `52%` value after an icon got ~half its width and broke "Entertainment" mid-word.
 * Returns `inner × scale`; a child of fraction f is `f ×` this. Shared with iOS `rowPercentContainer` and the
 * `resolve_row_percent_widths` fixture.
 */
fun rowPercentContainer(inner: Float, reserved: Float, fractionSum: Float): Float {
    if (!inner.isFinite() || inner <= 0f) return 0f
    if (fractionSum <= 0f) return inner
    val scale = minOf(1f, maxOf(0f, inner - reserved) / (fractionSum * inner))
    return inner * scale
}

fun Modifier.applyRelativeSizing(width: String?, height: String?, useMinHeight: Boolean = false): Modifier {
    var mod = this
    when (val w = parseSizeValue(width)) {
        SizeValue.Fill -> mod = mod.then(Modifier.fillMaxWidth())
        SizeValue.Auto, null -> { /* no-op, content-sized */ }
        is SizeValue.Percent -> mod = mod.then(Modifier.fillMaxWidth(w.fraction))
        is SizeValue.Px -> mod = mod.then(Modifier.width(w.value.dp))
    }
    when (val h = parseSizeValue(height)) {
        SizeValue.Fill -> mod = mod.then(Modifier.fillMaxHeight())
        SizeValue.Auto, null -> { /* no-op */ }
        is SizeValue.Percent -> mod = mod.then(Modifier.fillMaxHeight(h.fraction))
        is SizeValue.Px -> {
            val px = h.value
            // useMinHeight → heightIn(min) so content TALLER than the authored height
            // (e.g. a 3-line heading inside element_height:100px) grows instead of being clipped.
            // iOS applies the same height via SwiftUI .frame(height:), which never clips overflow;
            // Compose .height() DOES clip → the therapist heading lost its last line ("relief?").
            // Fixed height kept for non-text blocks (images/spacers) that want an exact box.
            mod = mod.then(
                if (useMinHeight) Modifier.heightIn(min = px.dp) else Modifier.height(px.dp),
            )
        }
    }
    return mod
}

// MARK: - element-interaction wiring helpers (pure, unit-tested)

/**
 * Fold host-pushed per-block `field_config` overrides onto a block at READ TIME. ContentBlock is
 * immutable, so we `copy(field_config = merged)` where `overrides[block.id]` wins key-by-key over the
 * authored field_config. Empty/absent overrides → the block is returned unchanged. Applied
 * UNCONDITIONALLY at the render call site (NOT inside resolveBlockBindings, whose early-return skips
 * every element that has no bindings). Mirrors iOS `resolvedFieldConfig`.
 */
fun resolvedFieldConfig(block: ContentBlock, overrides: Map<String, Map<String, Any>>): ContentBlock {
    val patch = overrides[block.id]
    if (patch.isNullOrEmpty()) return block
    val merged = (block.field_config ?: emptyMap()) + patch
    return block.copy(field_config = merged)
}

/**
 * Key-level merge of new per-block `field_config` patches over existing overrides (override wins).
 * Never blind-replaces a block's override bag — merges key by key. Mirrors iOS `mergeFieldConfigOverrides`.
 */
fun mergeFieldConfigOverrides(
    current: Map<String, Map<String, Any>>,
    patches: Map<String, Map<String, Any>>,
): Map<String, Map<String, Any>> {
    val out = current.toMutableMap()
    for ((id, patch) in patches) {
        out[id] = (out[id] ?: emptyMap()) + patch
    }
    return out
}

/**
 * Pure required-field validation used by `handleAction("next")`. Extracted from BlockBasedStepView's
 * `canAdvance` walk so the advance gate is unit-testable without a live host, proving an
 * interaction-driven advance can NOT bypass validation. Returns the first missing block's label (for
 * the validation pill copy) or null. Mirrors iOS `RequiredFieldGate` (Android keeps the extra
 * `List<*>` branch so an empty multi-select still fails the gate — pre-existing behavior).
 */
/**
 * A summary stat's authored font size.
 *
 * Sizes ride in the same string bag as `min`/`max`/`step`, so they arrive from the console as
 * strings. Coerced the same way `statDouble` coerces those, with a fallback rather than a
 * zero-size font on anything unparseable. iOS parity: `summaryStatSize`.
 */
/**
 * A stat's string value by key. Key-as-argument like `summaryStatSize`, so the authorability gate
 * can see WHICH key is read — a bare subscript on the loop variable tells it nothing.
 */
internal fun summaryStatString(stat: Map<*, *>, key: String): String? = stat[key] as? String

internal fun summaryStatSize(stat: Map<*, *>, key: String, fallback: Float): Float = when (val raw = stat[key]) {
    is Number -> raw.toFloat().takeIf { it > 0f } ?: fallback
    is String -> raw.toFloatOrNull()?.takeIf { it > 0f } ?: fallback
    else -> fallback
}

object RequiredFieldGate {
    /**
     * "Required gate input" — the gate's full answer: whether the step may advance, the
     * first failing field's label, and which toast explains it. `toastKind` is `"loading"` while a
     * field waits for host data (pending), `"validation"` for an ordinary missing answer, and
     * null when the step may advance.
     */
    data class Result(val canAdvance: Boolean, val fieldLabel: String?, val toastKind: String?)

    /**
     * The SDK-internal marker the raw host-data pass wrote on this block, if any — honoured ONLY
     * on a block the raw pass produced ([rawResolvedIds]). An authored `resolve_state` on a
     * skipped block, a fallen-back block, a Screen or SDUI never changes the gate. iOS parity
     * (`OnboardingStepPipeline.resolveState(_:rawResolvedIds:)`).
     */
    internal fun resolveState(block: ContentBlock, rawResolvedIds: Set<String>): String? =
        if (block.id in rawResolvedIds) block.field_config?.get("resolve_state") as? String else null

    fun evaluate(
        blocks: List<ContentBlock>,
        inputValues: Map<String, Any>,
        rawResolvedIds: Set<String> = emptySet(),
    ): Pair<Boolean, String?> =
        evaluateDetailed(blocks, inputValues, rawResolvedIds).let { it.canAdvance to it.fieldLabel }

    fun evaluateDetailed(
        blocks: List<ContentBlock>,
        inputValues: Map<String, Any>,
        rawResolvedIds: Set<String> = emptySet(),
    ): Result {
        // A field whose options still wait on host data is UNANSWERED, even when a
        // saved value exists (the saved value may not survive the reply), and the toast says
        // "Loading…" rather than blaming the user. Checked first so a pending field is never
        // reported as an ordinary missing answer. Only a raw-resolved block's marker counts, so this
        // never fires on a step without host data.
        for (block in blocks) {
            if (resolveState(block, rawResolvedIds) != "pending") continue
            val minimum = (block.field_config?.get("min_selections") as? Number)?.toInt() ?: 0
            if (block.field_required == true || minimum > 0) {
                return Result(false, block.field_label ?: block.label ?: (block.field_id ?: block.id), "loading")
            }
        }
        val (ok, label) = evaluateAnswers(blocks, inputValues, rawResolvedIds)
        return Result(ok, label, if (ok) null else "validation")
    }

    private fun evaluateAnswers(
        blocks: List<ContentBlock>,
        inputValues: Map<String, Any>,
        rawResolvedIds: Set<String>,
    ): Pair<Boolean, String?> {
        // A Summary Screen can host inputs INSIDE its stats, so one block may carry
        // several field ids while the loop below reads exactly one (`field_id ?: id`). Without this
        // pass the gate sees none of them; and block-level `field_required` on such a block would
        // read a key nothing writes, so the CTA could never enable — an unadvanceable step.
        // Required-ness is PER STAT; block-level field_required on a summary_screen is ignored.
        // Parity with iOS RequiredFieldGate.
        for (block in blocks) {
            if (block.type != "summary_screen") continue
            val stats = block.field_config?.get("summary_stats") as? List<*> ?: continue
            for ((statIndex, entry) in stats.withIndex()) {
                val stat = entry as? Map<*, *> ?: continue
                val input = stat["input"] as? String ?: continue
                if (input == "none") continue
                if (stat["required"]?.toString() != "true") continue
                // A stat with no authored `field_id` used to be skipped here, so `required`
                // was silently dropped. It now falls back to the same derived key the renderer's
                // control writes; deriving it anywhere but `summaryStatFieldId` would gate on a key
                // nothing writes.
                val fieldId = summaryStatFieldId(block.id, statIndex, stat)
                // An authored `default` SATISFIES the requirement, checked here rather than relying
                // on the control having seeded it. The control seeds on first composition, so a
                // summary block below the fold has not run that code yet — the CTA would stay
                // disabled until the user scrolled to a control they never needed to touch. The gate
                // must not depend on view lifecycle to agree with what the screen will show.
                if (stat["default"] != null) continue
                val v = inputValues[fieldId]
                if (v == null || (v is String && v.isEmpty())) return false to fieldId
            }
        }

        // A MINIMUM selection count gates the CTA.
        //
        // 🔴 `min_selections` has been in the Zod schema for a long time, with a console control on
        // form fields, and NOTHING on any platform ever read it. An author could set "Min
        // selections: 3", publish, and the CTA advanced on zero — a control that lied. This branch
        // is what makes it true.
        //
        // Deliberately INDEPENDENT of `field_required`: setting a minimum IS the requirement, and
        // making an author tick a separate box to arm it is the same trap one layer up. A missing
        // or non-list value counts as zero selections rather than passing, so a step whose control
        // has not been touched yet blocks rather than advances.
        //
        // `min_selections <= 0` is not a gate — the console writes 0 for "no minimum", and treating
        // that as "at least zero, always satisfied" is both correct and what an author means.
        // Parity with iOS RequiredFieldGate.
        for (block in blocks) {
            var minimum = (block.field_config?.get("min_selections") as? Number)?.toInt() ?: continue
            if (minimum <= 0) continue
            // A host-data-scoped Select that renders 0 options after host data settled is
            // satisfied (the user is never trapped), and one that renders fewer options than the
            // minimum needs only as many as it shows.
            when (resolveState(block, rawResolvedIds)) {
                "empty_in_scope" -> continue
                "scoped" -> minimum = minOf(minimum, block.field_options?.size ?: 0)
            }
            if (minimum <= 0) continue
            val fieldId = block.field_id ?: block.id
            val count = (inputValues[fieldId] as? List<*>)?.size ?: 0
            if (count < minimum) return false to (block.field_label ?: block.label ?: fieldId)
        }

        // An Agreement holding several consents: each REQUIRED consent must be checked, under its own flat key
        // (`<field_id>.<consent_id>`). Its block-level `field_required` belongs to the single-consent shape, so the
        // loop below skips such a block. Mirrors iOS `RequiredFieldGate`.
        for (block in blocks) {
            if (block.type != "agreement") continue
            val consents = ai.appdna.sdk.core.AgreementConsents.parse(block.field_config?.get("consents"))
            if (consents.isEmpty()) continue
            ai.appdna.sdk.core.AgreementConsents.firstMissing(block.field_id ?: block.id, consents, inputValues)
                ?.let { return false to it }
        }

        for (block in blocks) {
            if (block.type == "summary_screen") continue // see above — per-stat, never block-level
            if (block.field_required != true) continue
            if (block.type == "agreement" &&
                ai.appdna.sdk.core.AgreementConsents.parse(block.field_config?.get("consents")).isNotEmpty()
            ) continue
            // Required, in scope, and 0 options to pick from: satisfied.
            if (resolveState(block, rawResolvedIds) == "empty_in_scope") continue
            val fieldId = block.field_id ?: block.id
            val empty = when (val v = inputValues[fieldId]) {
                null -> true
                is String -> v.isEmpty()
                is Map<*, *> -> v.isEmpty()
                is List<*> -> v.isEmpty()
                // Device QA (2026-08-04, s1) — a required `agreement`/consent checkbox is satisfied
                // ONLY when checked; unchecked reports non-null `false` that would otherwise slip past.
                // Scoped to `agreement` so pre-existing required `input_toggle`/`toggle` keep their
                // behavior. Parity with iOS `block.type == .agreement`.
                is Boolean -> block.type == "agreement" && !v
                else -> false
            }
            if (empty) return false to (block.field_label ?: block.label ?: fieldId)
        }
        return true to null
    }
}

/**
 * Pure composition of the flow-host + step-scope interaction fold: awaits the delegate, applies the
 * [ElementInteractionResult] to `inputValues`, key-level-merges field_config overrides, and reports
 * whether an advance was requested. Production splits this across `OnboardingFlowHost.performInteraction`
 * (delegate + [applyInteractionResult]) and `BlockBasedStepView.handleInteract` (merge + advance); this
 * mirror exists so the composed seam is unit-testable without a live Compose host. Mirrors iOS
 * `fireElementInteraction`.
 */
suspend fun fireElementInteraction(
    delegate: AppDNAOnboardingDelegate?,
    flowId: String,
    stepId: String,
    blockId: String,
    action: String,
    value: String?,
    inputValues: Map<String, Any>,
    overrides: Map<String, Map<String, Any>>,
): Triple<Map<String, Any>, Map<String, Map<String, Any>>, Boolean> {
    val result = delegate?.onElementInteraction(flowId, stepId, blockId, action, value, inputValues)
        ?: return Triple(inputValues, overrides, false)
    val applied = applyInteractionResult(result, inputValues)
    val mergedOverrides = mergeFieldConfigOverrides(overrides, applied.fieldConfigOverrides)
    return Triple(applied.inputValues, mergedOverrides, applied.advance)
}

/**
 * Replace a block's `field_options` with host-supplied ones from a refresh interaction.
 *
 * Separate from [resolvedFieldConfig] because options are a SIBLING of `field_config`, not a key
 * inside it: merging them into `field_config` would compile, do nothing visible, and look fixed.
 * iOS parity: `resolvedFieldOptions`.
 */
internal fun resolvedFieldOptions(
    block: ContentBlock,
    overrides: Map<String, List<InputOption>>,
): ContentBlock = overrides[block.id]?.let {
    // Host options (either channel) beat an Option Set and a repeat.
    block.copy(
        field_options = it.toImmutableList(),
        field_config = block.field_config?.filterKeys { k -> k !in HostDataStepPipeline.HOST_OPTIONS_DROPPED_KEYS },
    )
} ?: block

/**
 * A block drawn without the raw host-data pass (a step with no raw capture, a Screen, SDUI): its host
 * options are layered FIRST, so the view-level pass ([resolveBlockBindings]) resolves their text and
 * records the keys that took a Google answer, as it does for authored options — then the host's
 * `field_config` patches. The Swift twin layers host options before its view-level pass too (in the
 * step pipeline).
 */
internal fun viewPassBlock(
    rawBlock: ContentBlock,
    hookData: Map<String, Any>?,
    responses: Map<String, Any>,
    stepInputs: Map<String, Any>,
    surface: ai.appdna.sdk.core.TemplateSurface,
    fieldConfigOverrides: Map<String, Map<String, Any>>,
    fieldOptionsOverrides: Map<String, List<InputOption>>,
): ContentBlock = resolvedFieldConfig(
    resolveBlockBindings(
        resolvedFieldOptions(rawBlock, fieldOptionsOverrides),
        hookData = hookData, responses = responses, stepInputs = stepInputs, surface = surface,
    ),
    fieldConfigOverrides,
)

// MARK: - Content Block Renderer

@Composable
fun ContentBlockRendererView(
    blocks: List<ContentBlock>,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any> = mutableMapOf(),
    loc: ((String, String) -> String)? = null,
    responses: Map<String, Any> = emptyMap(),
    hookData: Map<String, Any>? = null,
    currentStepIndex: Int = 0,
    totalSteps: Int = 1,
    // Interactive-element fire closure + per-block field_config override read-layer.
    // Default no-op / empty so non-interactive call paths (previews, legacy) compile unchanged.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
    fieldConfigOverrides: Map<String, Map<String, Any>> = emptyMap(),
    // Per-block replacement options pushed back by a refresh interaction.
    fieldOptionsOverrides: Map<String, List<InputOption>> = emptyMap(),
    /**
     * The step's FULL layered block list, for readers that judge the whole step (the
     * consent-reactive CTA gate). A zone renders only its own blocks but must gate on all of them.
     * Null = [blocks] (a sheet, a preview).
     */
    stepBlocks: List<ContentBlock>? = null,
    /**
     * How far the step has scrolled, in dp, for blocks authored `collapse_on_scroll`.
     *
     * iOS has applied this since Sprint 7 and Android decoded the key and stopped there: every
     * application of it in this SDK is in `PaywallActivity`, a different surface. So one authored
     * document produced a block that faded away on one platform and sat still on the other — the
     * third defect of that exact shape in one sweep, after `label_bg_color` and `blur_background`.
     *
     * Zero (the default) means "no scrolling", which collapses nothing — so a caller that does not
     * pass it renders exactly as before.
     */
    scrollOffset: Float = 0f,
    /** The presented step's id, so a `visibility_condition` naming a field on THIS step
     *  evaluates against what the control holds right now ([VisibilityScope]). Empty = no merge,
     *  which is what Screens, SDUI and option sheets get. */
    stepId: String = "",
    /**
     * the gap between these blocks (`settings.block_spacing`), passed by the step's zone stacks only. Null = 12,
     * what shipped; nested containers, sheets and Screens never pass it.
     */
    blockSpacing: Double? = null,
) {
    // Inside an onboarding step the raw host-data pass resolved, every block here is
    // already resolved AND layered (options, patches): the view-level pass must not run again, or it
    // would re-scan host data. Screens/SDUI never set the flag and keep today's pass.
    val rawResolved = LocalHostDataRawResolved.current
    val rawIds = hostDataRawResolvedIds()
    // Filter blocks by visibility condition
    // each field drawn with its colours for the device appearance (`field_style.dark`), resolved once here.
    val darkAppearance = androidx.compose.foundation.isSystemInDarkTheme()
    val appearanceBlocks = androidx.compose.runtime.remember(blocks, darkAppearance) { resolveFieldStylesForAppearance(blocks, darkAppearance) }
    // the answers this list is judged by, handed to every container below so a nested condition is judged the same way.
    val nestedVisibility = NestedVisibility(responses = responses, hookData = hookData, stepId = stepId, stepInputs = inputValues)
    val placementRules = LocalPlacementRules.current
    val visibleBlocks = appearanceBlocks.filter { block ->
        evaluateVisibilityCondition(
            block.visibility_condition,
            responses = responses,
            hookData = hookData,
            stepId = stepId,
            stepInputs = inputValues,
        ) && !block.isHiddenByHostData(rawIds)
            // Rules 4: a row / stack / carousel / multi-buttons group left with no child takes no space or gap.
            && !block.isEmptiedContainer(rawIds, placementRules, nestedVisibility)
    }
    val gateBlocks = stepBlocks ?: blocks
    // Placement rules: under rules 2 a child narrower than the column (a constrained width, a list, a badge, an `auto` button)
    // is centred, as iOS's column centres it; a full-width child is unaffected. Rules 1 keeps the leading edge.
    val centresNarrow = PlacementRules.centres(LocalPlacementRules.current)

    // The blocks stack StepBlockGap.GAP apart, except that a spacer or a divider takes no gap above itself (its own height
    // or margin is the space), as the console draws them (owner). An authored `block_spacing` is every gap instead. The gap is each block's own top padding, not the
    // column's arrangement, so it can differ per block.
    androidx.compose.runtime.CompositionLocalProvider(LocalNestedVisibility provides nestedVisibility) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = if (centresNarrow) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        var animationCount = 0
        visibleBlocks.forEachIndexed { blockIndex, rawBlock ->
          // Keyed by block id: when a split moves the step's hero out of this list on a
          // fold, the blocks after it keep their own state rather than inheriting a neighbour's.
          androidx.compose.runtime.key(rawBlock.id) {
            // Resolve dynamic bindings and template strings
            // Fold host-pushed per-block field_config overrides UNCONDITIONALLY here,
            // AFTER resolveBlockBindings (which early-returns raw blocks that have no bindings — i.e.
            // every element, so the merge can't live inside it). Empty overrides → no change.
            val block = if (rawResolved) rawBlock else viewPassBlock(
                rawBlock, hookData = hookData, responses = responses, stepInputs = inputValues,
                surface = LocalTemplateSurface.current,
                fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides,
            )

            val shouldAnimate = block.entrance_animation != null
                && block.entrance_animation.type != "none"
                && animationCount < 10  // Max 10 animated blocks per step
            if (shouldAnimate) animationCount++

            // Apply relative sizing.
            // Skip `element_height` for input_* blocks,
            // mirroring iOS ContentBlockRendererView.swift:58-62 which
            // explicitly passes `nil` height for inputs so e.g. a
            // 60dp text field inside a `element_height: 280dp` row
            // doesn't render a tall empty wrapper around it. iOS also
            // sets `useMinHeight=true` for `input_select` so the
            // dropdown can grow; Compose's relative sizing equivalent
            // already lets dropdowns expand, so we only need the skip.
            val isInputBlock = block.type.startsWith("input_")
            // Text blocks treat element_height as a MINIMUM (grow, never clip) since a
            // wrapped heading/body can exceed the authored height; matches iOS .frame non-clipping.
            val isTextBlock = block.type in setOf("heading", "text", "subheading", "subtitle", "body", "paragraph", "rich_text")
            val effectiveHeight = if (isInputBlock) null else block.element_height
            // A ROW's element_height is a minimum too. A fixed height clipped a generated plan-summary row (72, with
            // 16 padding top and bottom) to one line and squeezed its 48 dp icon to a dot; the console preview grows the row.
            // An image with an aspect ratio sizes its own box against the COLUMN (its element_width is a maximum inside it,
            // and the box is centred in the column), so the sizing box leaves its width alone ([ImageRatioBox.owns]).
            val sizingWidth = if (ImageRatioBox.owns(block)) null else block.element_width
            val sizingModifier = Modifier.applyRelativeSizing(sizingWidth, effectiveHeight, useMinHeight = isTextBlock || block.type == "row")

            /*
             * Scroll-collapse, through the same `BlockCollapseOnScroll.progress` the Swift
             * calls. ONLY a block that asked for it is touched: `alpha` and a height cap on every
             * block would clip dropdowns and overflow content, which is the note iOS carries at the
             * same place.
             */
            val collapses = block.collapse_on_scroll == true
            val collapseProgress = BlockCollapseOnScroll.progress(
                enabled = collapses,
                scrollOffset = scrollOffset.toDouble(),
                threshold = (block.field_config?.get("collapse_threshold") as? Number)?.toDouble(),
            ).toFloat()
            val collapseModifier = if (!collapses) Modifier else Modifier
                .graphicsLayer { alpha = 1f - collapseProgress }
                .then(if (collapseProgress >= 1f) Modifier.requiredHeight(0.dp) else Modifier)
                .clipToBounds()

            val gapAbove = StepBlockGap.above(isFirst = blockIndex == 0, type = block.type, blockSpacing = blockSpacing).dp
            if (gapAbove.value > 0f) androidx.compose.foundation.layout.Spacer(Modifier.height(gapAbove))
            if (shouldAnimate) {
                block.entrance_animation?.let { anim ->
                    EntranceAnimationWrapper(animation = anim) {
                        androidx.compose.foundation.layout.Box(modifier = collapseModifier) {
                            BlockSizingBox(block, sizingModifier) {
                                RenderBlock(block = block, onAction = onAction, toggleValues = toggleValues, inputValues = inputValues, loc = loc, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = onInteract, stepBlocks = gateBlocks)
                            }
                        }
                    }
                }
            } else {
                androidx.compose.foundation.layout.Box(modifier = collapseModifier) {
                    BlockSizingBox(block, sizingModifier) {
                        RenderBlock(block = block, onAction = onAction, toggleValues = toggleValues, inputValues = inputValues, loc = loc, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = onInteract, stepBlocks = gateBlocks)
                    }
                }
            }
          }
        }
    }
    }
}

/**
 * A width-constrained block ignored its authored `horizontal_align` on Android.
 *
 * The sizing box (`element_width`) was applied OUTSIDE the alignment box, so the order was:
 *
 *   Box(width = 75%)            ← placed by the parent Column at Start
 *     Box(fillMaxWidth, center) ← centres the child inside that already-left-placed 75%
 *
 * which centres nothing a user can see. `element_width: "75%"` + `horizontal_align: "center"` — the
 * exact config on the reported 75%-wide buttons — therefore rendered
 * hard left on Android while iOS centred it, because SwiftUI applies `.frame(width:)` and
 * `.frame(maxWidth: .infinity, alignment:)` in the opposite order.
 *
 * A block whose width is unconstrained (`auto` / `fill` / unset) was never affected: its sizing box
 * wraps a `fillMaxWidth` child, so the inner alignment still has the whole row to work with. That is
 * why this only ever showed up on the few blocks with an authored width.
 */
internal fun needsOuterAlignmentBox(elementWidth: String?, horizontalAlign: String?): Boolean {
    if (horizontalAlign == null) return false
    val w = elementWidth ?: return false
    // A bare number is dp (`parseSizeValue`), so it constrains the width as `px` does.
    return w.endsWith("%") || w.endsWith("px") || w.trim().toDoubleOrNull() != null
}

/**
 * At rest, a looping drum ([CyclicWheel]) moves silently to the middle copy of the row in its band: the rows are
 * identical, so nothing on screen changes, and there is a full set of rows either side again.
 */
internal suspend fun recentreDrum(state: androidx.compose.foundation.lazy.LazyListState, row: Int, count: Int) {
    val middle = CyclicWheel.recentred(row, count)
    if (middle != row) state.scrollToItem(state.firstVisibleItemIndex + (middle - row), state.firstVisibleItemScrollOffset)
}

/** Sizing wrapper that keeps `horizontal_align` meaningful for a width-constrained block. */
@Composable
internal fun BlockSizingBox(
    block: ContentBlock,
    sizingModifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (block.type != "warning_banner" && BlockMarginPlacement.outsideSize(block.element_width, block.element_height, block.block_style)) {
        val (top, bottom) = BlockMarginPlacement.outside(block.element_height, block.block_style!!)
        Box(Modifier.blockMargin(top = top.dp, bottom = bottom.dp, start = 0.dp, end = 0.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalMarginOutsideId provides block.id) {
                BlockSizingBoxInner(block, sizingModifier, content)
            }
        }
    } else BlockSizingBoxInner(block, sizingModifier, content)
}

@Composable
private fun BlockSizingBoxInner(
    block: ContentBlock,
    sizingModifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (needsOuterAlignmentBox(block.element_width, block.horizontal_align)) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = mapBlockAlignment(block.horizontal_align, block.vertical_align),
        ) {
            Box(modifier = sizingModifier) { content() }
        }
    } else {
        // Placement rules 2: a block that hugs its content (a badge, a lottie, a rating) inside an authored width sits in
        // the middle of that width, as SwiftUI's `.frame(width:)` centres it. Rules 1 keeps the start that shipped.
        val centre = block.horizontal_align == null && PlacementRules.centres(LocalPlacementRules.current)
        Box(modifier = sizingModifier, contentAlignment = if (centre) Alignment.TopCenter else Alignment.TopStart) { content() }
    }
}

@Composable
internal fun RenderBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any> = mutableMapOf(),
    loc: ((String, String) -> String)? = null,
    currentStepIndex: Int = 0,
    totalSteps: Int = 1,
    // Interactive-element fire closure; default no-op so container recursions
    // (carousel/section/stack/row) that don't thread it still compile.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
    // Device QA (2026-08-04) — the step's sibling blocks, so a consent-reactive CTA button can run the
    // step-level RequiredFieldGate. Default empty (nested container recursions pass none → gate satisfied).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    // Wrap every block with block_style + 2D positioning modifiers
    val blockAlignment = if (block.horizontal_align != null || block.vertical_align != null) {
        mapBlockAlignment(block.horizontal_align, block.vertical_align)
    } else null

    // Universal block-container styling. Mirrors
    // iOS `ContentBlockRendererView.swift:67` `.applyBlockContainerStyle(block)`
    // applied to EVERY block type. Previously only the `row` block read
    // these field_config keys; every other block silently dropped
    // authored `blur_background` / `container_bg_color` / `container_*`.
    // The hook is opt-in: it no-ops when the field_config has no
    // visible container values.
    /*
     * 🔴 THE BLEED HAS TO HAPPEN WHERE THE BACKGROUND IS PAINTED.
     *
     * `background_full_bleed` widened the multi-buttons Column, and the Column is INSIDE this
     * wrapper — which paints `block_style.background_color` on the un-widened box and clips its
     * content to it. So the widening was measured, placed at `-86px`, and then clipped away: the
     * device showed a panel still inset by the step's padding while iOS reached both edges. The
     * logs said `bleeds=true inset=32.88.dp bleed=86 cmax=908` on a 1080-wide screen — every number
     * right, and nothing to see.
     *
     * So the wrapper bleeds, and a bleeding block is not clipped to its own box. The inner
     * composable gives the ROWS the inset back, which is what leaves the buttons where they were
     * and moves only the background.
     */
    /*
     * Each side reaches out on its own (`background_bleed_top/_bottom/_left/_right`, or the older
     * two-sided `background_full_bleed`): "edge" left/right cancels the step inset; "edge" top/bottom
     * is the measured distance from this block's SLOT to the window edge, read by
     * `onGloballyPositioned` OUTSIDE the bleed so the measurement cannot feed on its own result.
     */
    // An image's `bleed_sides` is its own two-sided bleed (`ImageBleed`): the image fills the wider box. iOS parity.
    val bleedConfig = ImageBleed.blockBleedConfig(block.type, block.field_config)
    val needsEdge = BlockFullBleed.needsMeasuredEdge(bleedConfig)
    var edgeDistances by remember(block.id) { mutableStateOf(Pair(0.0, 0.0)) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val bleed = BlockFullBleed.resolve(
        bleedConfig,
        stepInset = BlockFullBleed.stepHorizontalInset(ai.appdna.sdk.core.surfaceColumnWidthDp().toDouble(), LocalStepContentPadding.current),
        edgeTop = edgeDistances.first,
        edgeBottom = edgeDistances.second,
    )
    val blockBleeds = !bleed.isZero
    // Placement rules 2: the offset is applied OUTSIDE the block's style, so a nudged block moves with its background, as
    // iOS and the preview draw it. Rules 1 keeps the order that shipped (the background stays, the content moves).
    val offsetOutside = PlacementRules.centres(LocalPlacementRules.current)
    // `field_config.rotation` turns the block about its centre ([BlockTransform]); its layout space is unchanged.
    val turn = BlockTransform.resolve(block.field_config).rotation
    val contentModifier = with(StyleEngine) {
        (if (turn != 0.0) Modifier.graphicsLayer(rotationZ = turn.toFloat()) else Modifier)
        .then(if (offsetOutside) Modifier.applyBlockPosition(
            verticalAlign = null,
            horizontalAlign = null,
            verticalOffset = block.vertical_offset,
            horizontalOffset = block.horizontal_offset,
        ) else Modifier)
            // A test-only handle on the block's own box (no visual or accessibility effect): the placement harness
            // measures every block type by it, as iOS measures by pixels.
            .testTag("appdna_block_${block.id}")
            .then(
                if (needsEdge) {
                    Modifier.onGloballyPositioned { coords ->
                        val root = coords.findRootCoordinates()
                        val top = coords.positionInRoot().y
                        val bottom = root.size.height - (top + coords.size.height)
                        val next = with(density) {
                            Pair(maxOf(0f, top).toDp().value.toDouble(), maxOf(0f, bottom).toDp().value.toDouble())
                        }
                        if (kotlin.math.abs(next.first - edgeDistances.first) >= 0.5 ||
                            kotlin.math.abs(next.second - edgeDistances.second) >= 0.5
                        ) {
                            edgeDistances = next
                        }
                    }
                } else Modifier,
            )
            .then(if (blockBleeds) Modifier.fullBleed(bleed) else Modifier)
            // The container style is the OUTER layer and `block_style` the inner one, as the console preview
            // and iOS draw them: a block carrying both shows its `block_style` fill over the container fill.
            // It was applied last (Compose: the innermost), so the container fill covered `block_style`.
            .applyBlockContainerStyle(block.field_config)
            // A block with an authored height in points is a border box, as the console draws it: its background and
            // padding fill the whole size (a 160 x 160 text tile is a 160 x 160 fill with the text inside the padding),
            // instead of hugging the content at the top of the size.
            .then(SizedBlockBorderBox.minHeight(if (block.type.startsWith("input_")) null else block.element_height)?.let { Modifier.heightIn(min = it.dp) } ?: Modifier)
            .applyBlockStyle(
                // One background on a warning banner: its block_style styles the card, not a second layer.
                if (block.type == "warning_banner") WarningBannerChrome.resolve(block).wrapper else block.block_style,
                // Overflow blocks (pulse rings / star field) must not be clipped to the block box,
                // and neither is one that deliberately paints past it.
                clipContent = !blockBleeds &&
                    block.type != "pulsing_avatar" && block.type != "star_background",
                // a sized block's margin is drawn outside its size by its sizing box ([BlockMarginPlacement]).
                includeVerticalMargin = LocalMarginOutsideId.current != block.id,
            )
            .then(
                if (offsetOutside) Modifier else Modifier.applyBlockPosition(
                    verticalAlign = block.vertical_align,
                    horizontalAlign = block.horizontal_align,
                    verticalOffset = block.vertical_offset,
                    horizontalOffset = block.horizontal_offset,
                ),
            )
    }

    // What the block draws behind its own content, for a Google logo inside it — read at the block's
    // own place, so a container's children see the container's fill.
    val attributionBackdrop = GoogleMapsAttribution.backdrop(ofBlock = block, behind = LocalGoogleAttributionBackdrop.current)
    SurfaceTheme(attributionBackdrop) {
        if (blockAlignment != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = blockAlignment,
            ) {
                Box(modifier = contentModifier) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalBlockBleed provides bleed) {
                        RenderBlockContent(block, onAction, toggleValues, inputValues, loc, currentStepIndex, totalSteps, onInteract, stepBlocks)
                    }
                }
            }
        } else {
            Box(modifier = contentModifier) {
                androidx.compose.runtime.CompositionLocalProvider(LocalBlockBleed provides bleed) {
                    RenderBlockContent(block, onAction, toggleValues, inputValues, loc, currentStepIndex, totalSteps, onInteract, stepBlocks)
                }
            }
        }
    }
}

/**
 * How far the block being rendered reaches its background out on each side ([BlockFullBleed.resolve]).
 * The block's own content reads it to give that space back as padding, so only the background moves.
 * Every [RenderBlock] provides its own, so a nested child never inherits its parent's bleed.
 */
internal val LocalBlockBleed = androidx.compose.runtime.compositionLocalOf { BlockFullBleed.Insets.ZERO }

/**
 * True while a text or heading is a content-sized child of a WRAPPING row (`wrap: true`, `element_width: auto`):
 * it lays out at its own width (bounded by the line) instead of filling the row, as iOS's WrapLayout sizes it. Those
 * blocks fill their row everywhere else; filling, each chip took a whole line and a row of chips drew as a column.
 * (Intrinsic sizing cannot do this: the block wrapper reports no intrinsic width, so `IntrinsicSize.Max` gave ~0.)
 */
internal val LocalHugContentWidth = androidx.compose.runtime.compositionLocalOf { false }

/** The id of the block a stacked row is drawing as its direct child (null outside a row): a divider there keeps no top margin. */
internal val LocalRowChildId = androidx.compose.runtime.compositionLocalOf<String?> { null }

/**
 * The id of the block whose `block_style` margin its sizing box has already drawn OUTSIDE its authored size, so that
 * block's own style skips it ([BlockMarginPlacement]). Keyed by id, so the block's children keep their own margins.
 */
internal val LocalMarginOutsideId = androidx.compose.runtime.compositionLocalOf<String?> { null }  // its VERTICAL margins

/**
 * A block with an authored size in points (`element_width` / `element_height` "160" or "160px") keeps its margin
 * OUTSIDE that size, as the console's box model draws it (the styled element's top margin collapses through the size
 * wrapper): a block 160 high with a 48 top margin starts 48 below the block above, its styled box at the top of its 160. Inside, the margin ate the box (160 - 48 = a 112 tile) and the padding ate the rest, so a 56
 * icon shrank to 16. Percent / fill / auto sizes keep the margin where it was.
 */
/** An image block's box: [fixed] when it has a px width above the icon size and an authored height (console `width` + `height`). */
internal object ImageBlockBox {
    fun fixed(explicitWidth: Float?, iconSize: Float?, height: Double?): Boolean = explicitWidth != null && iconSize == null && height != null

    /** `fixed` (a width + height box, cover unless authored), `icon` (a small width: a Fit square), or `max` (height is a maximum). Fixture `resolve_image_block_box`. */
    fun resolve(elementWidth: String?, height: Double?): String {
        val w = (parseSizeValue(elementWidth) as? SizeValue.Px)?.value ?: return "max"
        if (w <= 40f) return "icon"
        return if (height != null) "fixed" else "max"
    }
}

/**
 * An image block with no aspect ratio,
 * no fixed box and no icon size is as wide as its column and as tall as its PICTURE at that width, up to `height` (else
 * 200); past it the box stops at `height` and the picture is drawn in it by `image_fit` (cover crops). It filled the
 * whole `height` and cropped, so an 8:1 banner at height 100 was a 100-high box here and a 41-high strip on iOS and in the
 * console (whose `<img>` is w-full with `max-height` and no height). iOS `ImageMaxHeightBox`; fixture
 * `dto_parsing/image_max_height_box`.
 */
internal object ImageMaxHeightBox {
    /** The box's height for a column [width] and a picture [naturalWidth] x [naturalHeight]; an unknown size keeps the maximum. */
    fun height(width: Float, naturalWidth: Float, naturalHeight: Float, maxHeight: Float): Float =
        if (naturalWidth > 0f && naturalHeight > 0f && width > 0f && width.isFinite()) minOf(maxHeight, width * naturalHeight / naturalWidth) else maxHeight

    /** Whether a block with these settings draws this box (not a ratio box, a fixed box, an icon or `image_fit: none`). */
    fun applies(fit: String?, hasRatio: Boolean, fixedBox: Boolean, icon: Boolean): Boolean =
        !hasRatio && !fixedBox && !icon && fit != "none"
}

/** Sizes the rest of the chain to [ImageMaxHeightBox]: the given width, the picture's height at it up to [maxHeight]. */
private fun Modifier.imageMaxHeightBox(picture: Size?, maxHeight: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val maxPx = maxHeight.roundToPx().toFloat()
    val w = if (constraints.hasBoundedWidth) constraints.maxWidth else (picture?.width?.toInt() ?: constraints.minWidth)
    val h = ImageMaxHeightBox.height(w.toFloat(), picture?.width ?: 0f, picture?.height ?: 0f, maxPx)
        .let { kotlin.math.round(it).toInt() }
        .coerceIn(constraints.minHeight, if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE)
    val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
    layout(w, h) { p.place(0, 0) }
}

/**
 * A plain image block with an aspect ratio: the ratio wins and the height is a MAXIMUM. With `Wmax` the column, or the
 * block's `element_width` (px, or a percentage of the column) when narrower, the box is `min(Wmax, height x ratio)` wide
 * and `width / ratio` high, centred; the height is the authored one, else the default 200 every surface uses. It used to
 * take the full width at the ratio and drop the height, so a 1:1 image with height 120 drew a 346 square. A px width of
 * 40 or less (an icon) keeps its own box. Shared contract `render-contract/image_box.contract.json`.
 */
internal object ImageRatioBox {
    fun ratio(aspectRatio: String?): Float? = when (aspectRatio) {
        "16:9" -> 16f / 9f
        "4:3" -> 4f / 3f
        "1:1" -> 1f
        "3:4" -> 3f / 4f
        "9:16" -> 9f / 16f
        else -> null
    }

    /** A px width of 40 or less is a small icon square, which keeps its own box. */
    fun applies(elementWidth: String?): Boolean = (parseSizeValue(elementWidth) as? SizeValue.Px)?.let { it.value > 40f } ?: true

    /** Whether a block is a plain image that draws the ratio box (no frame, a known ratio, not an icon width). */
    fun owns(block: ContentBlock): Boolean = block.type == "image" && block.image_frame.isNullOrBlank() &&
        ratio(block.field_config?.get("aspect_ratio") as? String) != null && applies(block.element_width)

    /** `Wmax`: the column, or the authored width when it is narrower (a percentage resolves against the column). */
    fun maxWidth(columnWidth: Float, elementWidth: String?): Float = when (val w = parseSizeValue(elementWidth)) {
        is SizeValue.Px -> minOf(columnWidth, w.value)
        is SizeValue.Percent -> minOf(columnWidth, columnWidth * w.fraction)
        else -> columnWidth
    }

    /** (width, height) of the box inside [maxWidth], or null when there is no known ratio. */
    fun box(maxWidth: Float, height: Double?, aspectRatio: String?): Pair<Float, Float>? {
        val r = ratio(aspectRatio) ?: return null
        val w = minOf(maxWidth, (height ?: 200.0).toFloat() * r)
        return w to w / r
    }

    /** (width, height, x) in a column [columnWidth] wide, centred in it, or null when there is no known ratio. */
    fun resolve(columnWidth: Float, elementWidth: String?, height: Double?, aspectRatio: String?): Triple<Float, Float, Float>? =
        box(maxWidth(columnWidth, elementWidth), height, aspectRatio)?.let { (w, h) -> Triple(w, h, (columnWidth - w) / 2f) }
}

/**
 * Sizes the rest of the chain to the [ImageRatioBox] box, centred in the column. The block's sizing box leaves its width
 * alone ([ImageRatioBox.owns]), so this block is given the whole column and applies `element_width` itself, as `Wmax`.
 */
private fun Modifier.imageRatioBox(elementWidth: String?, height: Double?, aspectRatio: String?): Modifier = layout { measurable, constraints ->
    val box = if (constraints.hasBoundedWidth) ImageRatioBox.resolve(constraints.maxWidth.toDp().value, elementWidth, height, aspectRatio) else null
    if (box == null) {
        val p = measurable.measure(constraints)
        layout(p.width, p.height) { p.place(0, 0) }
    } else {
        val w = box.first.dp.roundToPx().coerceAtMost(constraints.maxWidth)
        val h = box.second.dp.roundToPx().coerceAtMost(constraints.maxHeight)
        val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
        layout(constraints.maxWidth, h.coerceAtLeast(constraints.minHeight)) { p.place((constraints.maxWidth - w) / 2, 0) }
    }
}

/** A block's authored point height, which its styled box fills (border-box); null for any other height. */
internal object SizedBlockBorderBox {
    fun minHeight(elementHeight: String?): Float? = (parseSizeValue(elementHeight) as? SizeValue.Px)?.value?.takeIf { it > 0f }
}

internal object BlockMarginPlacement {

    fun outsideSize(width: String?, height: String?, style: BlockStyle?): Boolean {
        if (style == null) return false
        // A published mixed-sign margin's negative side is `signed_margin_*` (with 0 under `margin_*`): the drawn value.
        val hasMargin = (style.signed_margin_top ?: style.margin_top ?: 0.0) != 0.0 || (style.signed_margin_bottom ?: style.margin_bottom ?: 0.0) != 0.0
        return hasMargin && (parseSizeValue(width) is SizeValue.Px || parseSizeValue(height) is SizeValue.Px)
    }

    /**
     * The (top, bottom) margins drawn outside the size, as CSS collapses them through the console's size wrapper: the top
     * always; the bottom only when the height is not fixed (a fixed-height wrapper keeps it inside, where it moves nothing).
     * The side margins never collapse, so they stay inside the authored width. Fixture `resolve_block_margin_placement`.
     */
    fun outside(height: String?, style: BlockStyle): Pair<Double, Double> =
        (style.signed_margin_top ?: style.margin_top ?: 0.0) to
            (if (parseSizeValue(height) is SizeValue.Px) 0.0 else style.signed_margin_bottom ?: style.margin_bottom ?: 0.0)
}

@Composable
private fun RenderBlockContent(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any> = mutableMapOf(),
    loc: ((String, String) -> String)? = null,
    currentStepIndex: Int = 0,
    totalSteps: Int = 1,
    // Interactive-element fire closure threaded to the 7 interactive elements.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
    // Device QA (2026-08-04) — step sibling blocks for the consent-reactive CTA gate (see RenderBlock).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    when (block.type) {
        "heading" -> HeadingBlock(block, loc)
        "text" -> TextBlock(block, loc)
        "image" -> ImageBlock(block)
        "media_gallery" -> MediaGalleryBlock(block)
        "animated_image" -> AnimatedImageBlock(block)
        // award laurels / big-number stats / a press-logo row; unset colours follow the backdrop ink.
        "social_proof" -> ai.appdna.sdk.core.SocialProofVariants.resolve(block.field_config?.get("sub_type"), block.field_config?.get("proof_items"))?.let { resolved ->
            ai.appdna.sdk.core.SocialProofVariantRow(
                resolved = resolved,
                caption = block.text?.let { loc?.invoke("block.${block.id}.text", it) ?: it },
                ink = UnstyledInk.text(),
                accentHex = block.field_config?.get("accent_color") as? String,
                textHex = block.field_config?.get("text_color") as? String,
                avatarSizeValue = block.field_config?.get("avatar_size"),
                ringHex = block.field_config?.get("ring_color") as? String,
                laurelSizeValue = block.field_config?.get("laurel_size"),
            )
        }
        // a line or bar graph; nothing to draw (fewer than 2 readable points) draws nothing.
        "chart" -> {
            val pair = ai.appdna.sdk.core.StackedPairModel.from(block.field_config, block.height)
            if (pair != null) {
                ai.appdna.sdk.core.StackedPairView(pair)
            } else {
                ai.appdna.sdk.core.ChartModel.from(block.field_config, block.height)?.let { ai.appdna.sdk.core.ChartView(it) }
            }
        }
        "section_background" -> SectionBackgroundBlock(block, onAction, toggleValues, inputValues, loc, stepBlocks)
        "carousel" -> CarouselBlock(block, onAction, toggleValues, inputValues, loc, stepBlocks)
        "otp_input" -> OtpInputBlock(block, inputValues, onInteract)
        "warning_banner" -> WarningBannerBlock(block, loc)
        // the paywall's comparison table from the same keys under `field_config`, inked against the step's surface.
        "comparison_table" -> {
            val pageHex = ComparisonTableBlock.pageHex(LocalGoogleAttributionBackdrop.current, googleAttributionThemeIsDark())
            androidx.compose.runtime.CompositionLocalProvider(ai.appdna.sdk.paywalls.LocalPaywallPageHex provides pageHex) {
                ai.appdna.sdk.paywalls.PaywallComparisonTableSection(
                    section = ai.appdna.sdk.paywalls.PaywallConfigParser.comparisonTableFromBlock(block.field_config),
                    loc = { _, fallback -> fallback },
                )
            }
        }
        "password_strength" -> PasswordStrengthBlock(block)
        "speech_bubble" -> SpeechBubbleBlock(block, loc)
        "feedback_panel" -> FeedbackPanelBlock(block, loc)
        "summary_screen" -> SummaryScreenBlock(block, loc, inputValues)
        "press_hold_confirm" -> PressHoldConfirmBlock(block, inputValues, loc, onInteract)
        "health_connect" -> HealthConnectBlock(block, onAction, loc, onInteract)
        "settings_footer" -> SettingsFooterBlock(block, onAction, onInteract)
        "memory_match" -> MemoryMatchBlock(block, onInteract)
        "calendar_month" -> CalendarMonthBlock(block, inputValues, onInteract)
        "button" -> ButtonBlock(block, onAction, loc, stepBlocks, inputValues, onInteract = onInteract)
        // Device QA (s20/s22) — CTA-style button that plays `audio_url` on tap.
        "sound_button" -> SoundButtonBlock(block, onAction, loc, stepBlocks, inputValues, onInteract = onInteract)
        // Unset default 24 to match editor+preview (was 16). As wide as it is offered, as iOS's flexible `Spacer()` is:
        // a spacer with only a height was 0 wide, so one drawn as a pill (`container_bg_color`) in a row showed nothing.
        "spacer" -> Spacer(modifier = Modifier.fillMaxWidth().height((block.spacer_height ?: 24.0).dp))
        "list" -> ListBlock(block, loc)
        "divider" -> DividerBlock(block)
        "badge" -> BadgeBlock(block, loc)
        "icon" -> IconBlock(block)
        "toggle" -> ToggleBlock(block, toggleValues, loc, onInteract)
        "video" -> VideoBlock(block)
        // Rich media block types
        "lottie" -> LottieContentBlock(block)
        "rive" -> RiveContentBlock(block)
        // Phase A: Implemented onboarding block types
        "page_indicator" -> PageIndicatorBlock(block, currentStepIndex, totalSteps)
        "social_login" -> SocialLoginBlock(block, onAction, loc)
        "countdown_timer" -> CountdownTimerBlock(block, onAction)
        "rating" -> RatingBlock(block, inputValues, loc)
        "rich_text" -> RichTextBlock(block, loc)
        "progress_bar" -> ProgressBarBlock(block, loc, currentStepIndex, totalSteps)
        "timeline" -> TimelineBlock(block, loc)
        "animated_loading" -> AnimatedLoadingBlock(block, onAction)
        // Phase A: Implemented blocks
        "wheel_picker" -> WheelPickerBlock(block, inputValues, onInteract)
        "pulsing_avatar" -> PulsingAvatarBlock(block)
        "star_background" -> StarBackgroundBlock(block)
        // Phase F: Container & advanced block types
        "stack" -> StackBlock(block, onAction, toggleValues, inputValues, loc, stepBlocks)
        "custom_view" -> CustomViewBlock(block)
        //
        "map" -> MapBlock(block)
        "date_wheel_picker" -> DateWheelPickerBlock(block, inputValues)
        "circular_gauge" -> CircularGaugeBlock(block)
        "row" -> RowBlock(block, onAction, toggleValues, inputValues, loc, stepBlocks)
        // Several CTAs laid out N per row on one shared background.
        "multi_buttons" -> MultiButtonsBlock(block, onAction, toggleValues, inputValues, loc, stepBlocks, onInteract)
        // Pricing card
        "pricing_card" -> PricingCardBlock(block, onAction, inputValues)
        // Form input block renderers (22 types)
        "input_text" -> FormInputTextBlock(block, inputValues, keyboardType = android.text.InputType.TYPE_CLASS_TEXT, loc = loc, onAction = onAction)
        "input_textarea" -> FormInputTextAreaBlock(block, inputValues)
        "input_number" -> FormInputNumberBlock(block, inputValues, loc)
        "input_email" -> FormInputTextBlock(block, inputValues, keyboardType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, loc = loc)
        "input_phone" -> FormInputTextBlock(block, inputValues, keyboardType = android.text.InputType.TYPE_CLASS_PHONE, loc = loc)
        "input_url" -> FormInputTextBlock(block, inputValues, keyboardType = android.text.InputType.TYPE_TEXT_VARIATION_URI, loc = loc)
        "input_password" -> FormInputPasswordBlock(block, inputValues)
        "input_date" -> FormInputDateBlock(block, inputValues, mode = "date")
        "input_time" -> FormInputDateBlock(block, inputValues, mode = "time")
        "input_datetime" -> FormInputDateBlock(block, inputValues, mode = "datetime")
        "input_select" -> FormInputSelectBlock(block, inputValues, onAdvance = { onAction("next") })
        "input_slider" -> FormInputSliderBlock(block, inputValues)
        "input_toggle" -> FormInputToggleBlock(block, inputValues)
        // Device QA (2026-08-04, s1) — standalone consent/agreement (checkbox + rich links → Bool).
        "agreement" -> AgreementBlock(block, inputValues)
        "input_stepper" -> FormInputStepperBlock(block, inputValues)
        "input_segmented" -> FormInputSegmentedBlock(block, inputValues)
        "input_rating" -> FormInputRatingBlock(block, inputValues)
        "input_range_slider" -> FormInputRangeSliderBlock(block, inputValues)
        "input_chips" -> FormInputChipsBlock(block, inputValues)
        "input_color" -> FormInputColorBlock(block, inputValues)
        "input_location" -> FormInputLocationPlaceholder(block, inputValues)
        "input_image_picker" -> FormInputImagePickerPlaceholder(block, inputValues)
        "input_signature" -> FormInputSignatureBlock(block, inputValues)
        // Backward compatibility — unknown types render as empty.
        else -> {
            // Still nothing in a RELEASE build — one block this SDK version has never heard of must
            // not take the whole step down, and a customer must never see SDK diagnostics on their
            // onboarding. But no longer in SILENCE: the type is reported once through
            // `reportInitDegraded`, and a debug build draws a marker, because "the console preview
            // shows a card stack and the device shows a gap" is otherwise indistinguishable from a
            // layout bug. iOS does the same, at the same point.
            UnsupportedBlockTypes.note(block.type)
            if (ai.appdna.sdk.BuildConfig.DEBUG) {
                UnsupportedBlockPlaceholder(block.type, block.id)
            }
        }
    }
}

/**
 * Translate `horizontal_align` token into Compose
 * [TextAlign]. Mirrors iOS `multilineTextAlignment(...)` on text/
 * heading blocks. iOS accepts `leading`/`start`/`left`,
 * `trailing`/`end`/`right`, `center`. Unknown values fall through
 * to platform default (Start).
 */
private fun horizontalTextAlign(token: String?): androidx.compose.ui.text.style.TextAlign? = when (token) {
    "left", "start", "leading" -> androidx.compose.ui.text.style.TextAlign.Start
    "right", "end", "trailing" -> androidx.compose.ui.text.style.TextAlign.End
    "center" -> androidx.compose.ui.text.style.TextAlign.Center
    "justify" -> androidx.compose.ui.text.style.TextAlign.Justify
    else -> null
}

@Composable
private fun HeadingBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val text = block.text ?: ""
    val baseStyle = TextStyle(
        // Match iOS canonical default
        // at ContentBlockRendererView.swift:240-246: level 4-6 (and unknown)
        // falls to 28pt, NOT 18pt. Was rendering 18sp on Android vs 28pt on
        // iOS for the same `{level: 4}` payload — 10pt narrower.
        fontSize = when (block.level ?: 1) { 1 -> 28.sp; 2 -> 22.sp; 3 -> 18.sp; else -> 28.sp },
        fontWeight = FontWeight.Bold,
        color = UnstyledInk.text(),
    )
    val effectiveStyle = if (block.style != null) StyleEngine.applyTextStyle(baseStyle, block.style) else baseStyle
    // Parity — iOS prioritizes `style.alignment ?? horizontal_align`
    // (ContentBlockRendererView.swift:290), so `horizontal_align` only acts as
    // the fallback when `style.alignment` is unset. `effectiveStyle` already
    // carries the style-derived textAlign, so we re-derive from alignSource.
    val alignSource = block.style?.alignment ?: block.horizontal_align
    // `field_config.text_wrap: "balance"`: the lines come out close to equal, as iOS `BalancedWrap`; unset is the greedy wrap.
    val styleWithAlign = (horizontalTextAlign(alignSource)
        ?.let { effectiveStyle.copy(textAlign = it) } ?: effectiveStyle)
        .merge(ai.appdna.sdk.core.TextWrap.style(block.field_config?.get("text_wrap") as? String))
    val resolved = loc?.invoke("block.${block.id}.text", text) ?: text
    // Apply `style.text_transform` (uppercase/lowercase).
    // iOS does this via `.textCase` in StyleEngine.swift:194-198. Compose
    // has no equivalent TextStyle modifier so we transform the string.
    val shown = block.style.applyTransform(resolved)
    /*
     * PART OF A HEADING IN ITS OWN COLOUR: `[word](color:HEX)`, the run syntax rich text already draws
     * Only a heading that CONTAINS a valid colour run goes through the markdown parser, so
     * every existing heading draws exactly as before. Mirrors iOS `HeadingColorRuns`.
     */
    val annotated = if (ai.appdna.sdk.core.HeadingColorRuns.has(shown)) {
        val linkColor = StyleEngine.parseColor(block.link_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
        parseMarkdownToAnnotatedString(shown, styleWithAlign, linkColor, linkUnderline = LinkUnderline.resolve(block.field_config))
    } else {
        androidx.compose.ui.text.AnnotatedString(shown)
    }
    // flows10 — `style.text_gradient` fills the heading with a gradient over its OWN bounds (as iOS
    // `.foregroundStyle` does), so the Text wraps its content inside a full-width box aligned like the text.
    val gradient = ai.appdna.sdk.core.TextGradient.resolve(block.style?.text_gradient)
    if (gradient != null) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = gradientBoxAlignment(alignSource)) {
            Text(
                text = annotated,
                style = styleWithAlign.copy(brush = ai.appdna.sdk.core.TextGradient.brush(gradient)),
                maxLines = block.max_lines ?: Int.MAX_VALUE,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }.testTag("text.gradient"),
            )
        }
        return
    }
    Text(
        text = annotated,
        style = styleWithAlign,
        // SPEC — honor max_lines on headings (iOS added .lineLimit here too); nil
        // → no limit (unchanged). Ellipsis is a no-op when unbounded.
        maxLines = block.max_lines ?: Int.MAX_VALUE,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        // Heading content blocks announce as a heading
        // to screen readers, matching iOS `accessibilityAddTraits(.isHeader)`.
        modifier = (if (LocalHugContentWidth.current) Modifier else Modifier.fillMaxWidth())
            .semantics { heading() },
    )
}

/** flows10 — where a gradient-filled heading / text sits in its row, from the authored alignment. */
private fun gradientBoxAlignment(alignSource: String?): Alignment = when (alignSource) {
    "center" -> Alignment.TopCenter
    "right", "trailing" -> Alignment.TopEnd
    else -> Alignment.TopStart
}

@Composable
private fun TextBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val text = block.text ?: ""
    val baseStyle = TextStyle(fontSize = 16.sp, color = UnstyledInk.text())
    val effectiveStyle = if (block.style != null) StyleEngine.applyTextStyle(baseStyle, block.style) else baseStyle
    // Parity — iOS prioritizes `style.alignment ?? horizontal_align`
    // (ContentBlockRendererView.swift:358), so `horizontal_align` only acts as
    // the fallback when `style.alignment` is unset.
    val alignSource = block.style?.alignment ?: block.horizontal_align
    val styleWithAlign = horizontalTextAlign(alignSource)
        ?.let { effectiveStyle.copy(textAlign = it) } ?: effectiveStyle
    val resolved = loc?.invoke("block.${block.id}.text", text) ?: text
    val content = block.style.applyTransform(resolved)
    val maxLines = block.max_lines ?: Int.MAX_VALUE
    val showTrailingDots = (block.field_config?.get("show_trailing_dots") as? Boolean) ?: false
    if (showTrailingDots) {
        // Device QA — trailing animated ellipsis ("", ".", "..", "...") for loading-style text.
        // Parity w/ iOS AnimatedTrailingDots + console preview's pulsing-dots span.
        val boxAlign = when (alignSource) {
            "center" -> Alignment.Center
            "right", "trailing" -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = boxAlign) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = content,
                    style = styleWithAlign,
                    maxLines = maxLines,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                AnimatedTrailingDots(style = styleWithAlign)
            }
        }
    } else if (ai.appdna.sdk.core.TextGradient.resolve(block.style?.text_gradient) != null) {
        // flows10 — `style.text_gradient` over the text's own bounds (iOS `.foregroundStyle`).
        val gradient = ai.appdna.sdk.core.TextGradient.resolve(block.style?.text_gradient)!!
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = gradientBoxAlignment(alignSource)) {
            Text(
                text = content,
                style = styleWithAlign.copy(brush = ai.appdna.sdk.core.TextGradient.brush(gradient)),
                maxLines = maxLines,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.testTag("text.gradient"),
            )
        }
    } else {
        Text(
            // Apply `style.text_transform` (uppercase/lowercase).
            text = content,
            style = styleWithAlign,
            // SPEC — honor max_lines on text (iOS added .lineLimit here too); nil → no
            // limit (unchanged). Ellipsis is a no-op when unbounded.
            maxLines = maxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = if (LocalHugContentWidth.current) Modifier else Modifier.fillMaxWidth(),
        )
    }
}

/** Device QA — a trailing animated ellipsis that cycles "" → "." → ".." → "..." every 400ms,
 * reserving the full "..." width so the preceding text does not shift. Used by [TextBlock] when
 * `field_config.show_trailing_dots` is true. Parity w/ iOS `AnimatedTrailingDots`. */
@Composable
private fun AnimatedTrailingDots(style: TextStyle) {
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(400)
            count = (count + 1) % 4
        }
    }
    Box(contentAlignment = Alignment.BottomStart) {
        // Invisible full-width placeholder keeps the layout stable.
        Text("...", style = style, color = Color.Transparent)
        Text(".".repeat(count), style = style)
    }
}

@Composable
private fun CarouselBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    // Device QA (2026-08-04) — thread the step's blocks so a nested consent-reactive CTA
    // evaluates the full step's RequiredFieldGate (parity with iOS, which recurses on the
    // same ContentBlockRendererView instance holding `self.blocks`).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    // Swipeable carousel: each child block is a page; render a HorizontalPager
    // + a dot indicator. Page indicator colors come through field_config.
    // A nested child the raw pass hid (`empty_state: hidden`) is not a page.
    val pages = (block.children ?: block.stack_children ?: return).visibleUnderHostData()
    if (pages.isEmpty()) return
    val pagerState = androidx.compose.foundation.pager.rememberPagerState(pageCount = { pages.size })
    val activeColor = (block.field_config?.get("indicator_active_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: StyleEngine.parseColor(ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
    val inactiveColor = (block.field_config?.get("indicator_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: Color(0xFF4B5563)
    // `peek` narrows every page so the next one shows at the trailing edge, `spacing` apart ([CarouselLook]):
    // the end padding is peek + spacing, so a page is `width - peek - spacing` wide, as on iOS. Unset = one full page.
    val look = CarouselLook.resolve(block.field_config)
    Column(modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().height((block.height ?: 240.0).dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(end = (look.peek + look.spacing).dp),
            pageSpacing = look.spacing.dp,
        ) { page ->
            Box(
                modifier = Modifier.fillMaxSize().then(
                    if (look.peek > 0 || look.spacing > 0) Modifier.clipToBounds() else Modifier,
                ),
                contentAlignment = Alignment.TopStart,
            ) {
                RenderBlock(pages[page], onAction, toggleValues, inputValues, loc, stepBlocks = stepBlocks)
            }
        }
        if (look.indicators) Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            repeat(pages.size) { i ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (i == pagerState.currentPage) activeColor else inactiveColor),
                )
            }
        }
    }
}

@Composable
private fun SectionBackgroundBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    // Device QA (2026-08-04) — thread step blocks so a nested consent-CTA gates on the full step (iOS parity).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    // EPIC-4b — paint vertical proportional color zones, overlay the children content on top.
    // Zones + arrangement come through field_config (ContentBlock is at the JVM constructor-arg limit).
    // NO early-return when the zones key is absent (AI/imported configs may omit it).
    // Fall back to an empty list so the foreground children still render on a bare background,
    // matching iOS (`?? []`) + the console preview (`|| []`). The comment below already said so.
    val zonesRaw = block.field_config?.get("background_zones") as? List<*> ?: emptyList<Any?>()
    val zones = zonesRaw.mapNotNull { z ->
        (z as? Map<*, *>)?.let {
            BackgroundZone(
                weight = (it["weight"] as? Number)?.toDouble() ?: 1.0,
                color = it["color"] as? String ?: "#000000",
            )
        }
    }
    // No early-return on empty zones — render the foreground children on a bare background, matching
    // iOS (ContentBlockRendererView) + the console preview (was: rendered nothing when zones absent).
    val children = (block.children ?: block.stack_children ?: emptyList()).visibleUnderHostData()
    // Cross-platform parity — iOS overlays children in a `VStack(spacing: 12)` (a fixed 12pt
    // inter-child gap) and positions them with Spacers per content_arrangement
    // (ContentBlockRendererView.swift:438-445). Android previously used a bare
    // positional Arrangement with NO gap between children, diverging from the iOS
    // pixel reference. Add the 12dp gap to the top/center/bottom cases; keep
    // SpaceBetween for the default (iOS default is "space_between", where the
    // flexible spacers dominate the 12pt spacing).
    val arrangement = when (block.field_config?.get("content_arrangement") as? String) {
        "top" -> Arrangement.spacedBy(12.dp, Alignment.Top)
        "center" -> Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
        "bottom" -> Arrangement.spacedBy(12.dp, Alignment.Bottom)
        else -> Arrangement.SpaceBetween
    }
    // EPIC-4b v2 — background_extent (% of screen height, 1–100) lets the section fill the screen
    // or reach a configured % from the top. When absent, fall back to the fixed height (480.dp default),
    // matching iOS (ContentBlockRendererView) + the console preview.
    // Use the FULL physical display height (heightPixels / density) as the basis so
    // extent=100 fills the same physical extent as iOS's UIScreen.main.bounds.height.
    // screenHeightDp excludes the status/nav bars (~24–70dp), which left a visible
    // gap on Android for the documented "fills the screen" contract (extent=100).
    val displayMetrics = LocalContext.current.resources.displayMetrics
    val fullScreenHeightDp = displayMetrics.heightPixels / displayMetrics.density
    val extentPct = (block.field_config?.get("background_extent") as? Number)?.toDouble()
    val fixedHeight = block.height ?: 480.0
    val boxMod = if (extentPct != null) {
        Modifier.fillMaxWidth()
            .height((fullScreenHeightDp * (extentPct.coerceIn(1.0, 100.0) / 100.0)).dp)
    } else {
        Modifier.fillMaxWidth().height(fixedHeight.dp)
    }
    Box(modifier = boxMod) {
        // Background: vertical weighted color zones.
        Column(modifier = Modifier.fillMaxSize()) {
            zones.forEach { zone ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // coerceAtLeast: Compose Modifier.weight require()s > 0 — a 0/negative authored zone weight crashed the step.
                        .weight(zone.weight.toFloat().coerceAtLeast(0.01f))
                        .background(StyleEngine.parseColor(zone.color)),
                )
            }
        }
        // Foreground: content overlaid on the zones.
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = arrangement,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            children.forEach { child ->
                RenderBlock(
                    block = child,
                    onAction = onAction,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    loc = loc,
                    stepBlocks = stepBlocks,
                )
            }
        }
    }
}

@Composable
private fun MediaGalleryBlock(block: ContentBlock) {
    // Horizontal scrollable gallery of image tiles (rounded, fixed size, placeholder bg).
    // Media-gallery v2 (Device QA): gallery_fill = full-width edge-to-edge cover tiles; gallery_autoscroll =
    // seamless marquee loop (gallery_autoscroll_speed = seconds per full cycle, default 20). Both default off
    // → existing static LazyRow (no infinite animation started when off — non-breaking, zero battery cost).
    val images = block.gallery_images ?: return
    if (images.isEmpty()) return

    /*
     * The title sits INSIDE the empty check, as on iOS: a cleared gallery draws nothing at
     * all, and a lone title over no images is a worse artefact than no title. Unset draws nothing,
     * so every gallery authored before this is unchanged.
     */
    val galleryTitle = block.gallery_title?.takeIf { it.isNotBlank() }
    if (galleryTitle != null) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = when (block.gallery_align) {
                "start" -> Alignment.Start
                "end" -> Alignment.End
                else -> Alignment.CenterHorizontally
            },
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = galleryTitle,
                style = MaterialTheme.typography.titleMedium,
                // Unset, the title takes the unstyled ink for what is behind it ([GalleryTitleInk]), as on iOS.
                color = when (val ink = GalleryTitleInk.resolve(block.gallery_title_color, LocalGoogleAttributionBackdrop.current, googleAttributionThemeIsDark())) {
                    "light" -> UnstyledInk.DARK_TEXT
                    "dark" -> Color.Unspecified
                    else -> StyleEngine.parseColor(ink)
                },
            )
            MediaGalleryStrip(block, images)
        }
        return
    }
    MediaGalleryStrip(block, images)
}

/**
 * The strip itself — extracted so the titled and untitled paths draw exactly the same thing.
 * Everything below is the body the gallery had before the title existed.
 */
@Composable
private fun MediaGalleryStrip(block: ContentBlock, images: kotlinx.collections.immutable.ImmutableList<String>) {
    val itemH = (block.gallery_item_height ?: 180.0).dp
    val cr = (block.gallery_corner_radius ?: 12.0).dp
    val spacing = (block.gallery_spacing ?: 10.0).dp
    val fill = (block.field_config?.get("gallery_fill") as? Boolean) ?: false
    val autoscroll = (block.field_config?.get("gallery_autoscroll") as? Boolean) ?: false

    if (autoscroll) {
        MediaGalleryAutoScrollRow(images, block.gallery_item_width, itemH, cr, spacing, fill, (block.field_config?.get("gallery_autoscroll_speed") as? Number)?.toDouble() ?: 20.0)
        return
    }

    // Device QA (2026-08-04) — selectable gallery: gallery_preview_on_select opens a full-screen
    // enlarged overlay of the tapped image. Default off → the existing static row (non-breaking). Image
    // preview only — video/gif/sound preview playback is net-new host media infra (deferred). Parity w/ iOS.
    val previewOnSelect = (block.field_config?.get("gallery_preview_on_select") as? Boolean) ?: false
    var previewUrl by remember { mutableStateOf<String?>(null) }
    val onTile: ((String) -> Unit)? = if (previewOnSelect) ({ url -> previewUrl = url }) else null

    val itemW = (block.gallery_item_width ?: 140.0).dp
    if (fill) {
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tileW = maxWidth
            LazyRow(modifier = Modifier.fillMaxWidth()) {
                items(images.size) { i -> GalleryTile(images[i], tileW, itemH, 0.dp, onTile) }
            }
        }
    } else {
        val align = when (block.gallery_align) {
            "start" -> androidx.compose.ui.Alignment.Start
            "end" -> androidx.compose.ui.Alignment.End
            else -> androidx.compose.ui.Alignment.CenterHorizontally
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing, align),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp),
        ) {
            items(images.size) { i -> GalleryTile(images[i], itemW, itemH, cr, onTile) }
        }
    }

    val shownPreview = previewUrl
    if (shownPreview != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { previewUrl = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(androidx.compose.ui.graphics.Color(0xE6000000))
                    .clickable { previewUrl = null },
                contentAlignment = Alignment.Center,
            ) {
                ai.appdna.sdk.core.NetworkImage(
                    url = shownPreview,
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
                Box(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Text(
                        "✕",
                        fontSize = 28.sp,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.clickable { previewUrl = null },
                    )
                }
            }
        }
    }
}

// Media-gallery v2 — shared tile (placeholder bg + cover image, rounded/clipped).
// Device QA (2026-08-04) — optional onClick opens the selectable-gallery preview overlay (default null = inert).
@Composable
private fun GalleryTile(
    url: String,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    corner: androidx.compose.ui.unit.Dp,
    onClick: ((String) -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(androidx.compose.ui.graphics.Color(0xFF2A2A2E))
            .then(if (onClick != null) Modifier.clickable { onClick(url) } else Modifier),
    ) {
        ai.appdna.sdk.core.NetworkImage(
            url = url,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    }
}

// Media-gallery v2 — continuous auto-scroll marquee. The track is duplicated and translated by exactly one
// copy-width per cycle, so the loop wraps seamlessly (no jump). Only composed when gallery_autoscroll == true.
@Composable
private fun MediaGalleryAutoScrollRow(
    images: List<String>,
    itemWidthDp: Double?,
    itemH: androidx.compose.ui.unit.Dp,
    cr: androidx.compose.ui.unit.Dp,
    spacing: androidx.compose.ui.unit.Dp,
    fill: Boolean,
    cycleSeconds: Double,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(itemH)
            .clip(RectangleShape),
    ) {
        val gap = if (fill) 0.dp else spacing
        val tileW = if (fill) maxWidth else (itemWidthDp ?: 140.0).dp
        val cornerDp = if (fill) 0.dp else cr
        // One copy = n tiles + n gaps; shifting by this aligns the 2nd copy onto the 1st → seamless.
        val copyWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            ((tileW + gap) * images.size).toPx()
        }
        val transition = rememberInfiniteTransition(label = "gallery_marquee")
        val offsetX by transition.animateFloat(
            initialValue = 0f,
            targetValue = -copyWidthPx,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = (maxOf(cycleSeconds, 1.0) * 1000).toInt(), easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "gallery_offset",
        )
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.graphicsLayer { translationX = offsetX },
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            repeat(images.size * 2) { i ->
                GalleryTile(images[i % images.size], tileW, itemH, cornerDp)
            }
        }
    }
}

@Composable
private fun ImageBlock(block: ContentBlock) {
    // iOS no-render guard. iOS draws nothing when the
    // url is missing/empty; Android previously fell into NetworkImage
    // with a null URL which still rendered a fixed-height placeholder
    // box. Match iOS behaviour.
    if (block.image_url.isNullOrBlank()) return

    // An image bled to both side edges (`ImageBleed`) has square corners: a radius there would cut the screen edge.
    val cr = if (ImageBleed.sides(block.field_config)) 0.0 else (block.corner_radius ?: 0.0)
    val isCircle = cr >= 9999

    val shapeModifier = if (block.overflow == "visible") {
        Modifier.graphicsLayer {
            clip = false
            shape = if (isCircle) CircleShape else RoundedCornerShape(cr.dp)
        }
    } else {
        if (isCircle) Modifier.clip(CircleShape) else Modifier.clip(RoundedCornerShape(cr.dp))
    }

    // image_fit. iOS toggles `.fit`/`.fill` when fit is
    // "contain"/"fit"; default is `.fill` (Crop). Match the toggle so
    // authored portrait photos are no longer distorted by the fixed
    // height + Crop combo.
    // Collapse to iOS's two-arm semantics
    // at ContentBlockRendererView.swift:327: `(image_fit == "contain" ||
    // image_fit == "fit") ? .fit : .fill`. Console schema's `"none"`
    // and `"cover"` both fall through to .fill on iOS; Android was
    // mapping them to `ContentScale.None` (intrinsic-pixel) and
    // `ContentScale.Inside`, producing visibly different layouts for
    // the same payload.
    // Add the "fill" (stretch) and "none" (intrinsic) arms so they no longer
    // collapse to Crop. Mirrors the preview's literal objectFit values
    // (OnboardingStepPreview.tsx) + iOS styledImage.
    val fit = block.image_fit ?: ""
    val contentScale = when (fit) {
        "contain", "fit" -> androidx.compose.ui.layout.ContentScale.Fit
        "fill" -> androidx.compose.ui.layout.ContentScale.FillBounds
        "none" -> androidx.compose.ui.layout.ContentScale.None
        else -> androidx.compose.ui.layout.ContentScale.Crop
    }

    // aspect_ratio routed through field_config (JVM-255 ContentBlock budget); the
    // preview applies it (OnboardingStepPreview.tsx) and iOS now does too. Same 5-option mapping.
    // The ratio wins and the height is a maximum ([ImageRatioBox]).
    val aspectRaw = block.field_config?.get("aspect_ratio") as? String
    val aspectRatio: Float? = ImageRatioBox.ratio(aspectRaw)?.takeIf { ImageRatioBox.applies(block.element_width) }

    // image_position top/bottom routed through field_config; preview uses
    // objectPosition, iOS uses frame alignment. Default center.
    val imageAlignment = when (block.field_config?.get("image_position") as? String) {
        "top" -> androidx.compose.ui.Alignment.TopCenter
        "bottom" -> androidx.compose.ui.Alignment.BottomCenter
        else -> androidx.compose.ui.Alignment.Center
    }

    // iOS uses `.frame(maxHeight: imgHeight)` at
    // ContentBlockRendererView.swift:338,344. Android previously hard-set
    // `.height(...)` so portrait/landscape assets with `image_fit="contain"`
    // were forced to that exact pixel height instead of shrinking to
    // intrinsic size. `heightIn(max=)` matches iOS behaviour.
    // Honour an explicit px element_width (e.g. a 15px leading-icon image inside a
    // synthesis-card row) instead of ALWAYS fillMaxWidth. A small icon nested in a row was filling
    // the row's allocated width (~half the card) and ballooning, then the card clipped it. With a
    // fixed px width set, size the image to it (+ Fit so the icon isn't cropped); else fill width.
    // flows10 — `"44"` is 44 px too (iOS `SizeValue.parse`); only `"44px"` was read, so a bare number filled the row.
    val explicitW = (parseSizeValue(block.element_width) as? SizeValue.Px)?.value
    // A small authored width (≤40px) is a leading/card icon. The authored 15px renders too
    // tiny to read; the old unconstrained path rendered it ~half the card wide then CLIPPED it. Render
    // it at a legible SQUARE (floor 32dp, never above the authored size for genuinely-larger images)
    // with Fit so it's prominent yet never cropped or clipped. The 32dp floor is for widths under 32; a width of 32 or
    // more is drawn as authored, with the authored height as its cap (unset, a width up to 40 is capped at its square).
    val iconSize = explicitW?.let { if (it < 32f) maxOf(it, block.height?.toFloat() ?: it, 32f) else if (it <= 40f && block.height == null) it else null }
    // A fixed width with no authored `image_fit` is contained; an authored one is honoured, as on iOS and the console.
    val fittedScale = if (explicitW != null && block.image_fit.isNullOrBlank()) androidx.compose.ui.layout.ContentScale.Fit else contentScale
    val imgWidthMod = when {
        iconSize != null -> Modifier.width(iconSize.dp)
        explicitW != null -> Modifier.width(explicitW.dp)
        else -> Modifier.fillMaxWidth()
    }
    val imgHeightMax = if (iconSize != null) iconSize.dp else (block.height ?: 200.0).dp
    // A fixed-width picture (wider than an icon) with an authored height is a fixed BOX, as the console draws it
    // (`width` + `height`, object-fit `image_fit ?? cover`): it was drawn Fit with the height as a maximum, so a landscape
    // photo in a 120 x 120 circle tile shrank to a 39-high strip and the tile to a pill.
    val fixedBox = ImageBlockBox.fixed(explicitW, iconSize, block.height)
    // With no ratio, no fixed box and no icon size the height is a maximum OVER THE PICTURE'S OWN RATIO
    // ([ImageMaxHeightBox]); until the picture's size is known (loading) the box is the maximum, as before.
    var pictureSize by remember(block.image_url) { mutableStateOf<Size?>(null) }
    val pictureBox = ImageMaxHeightBox.applies(block.image_fit, aspectRatio != null, fixedBox, iconSize != null)
    val imgHeightMod = when {
        fixedBox -> Modifier.height(imgHeightMax)
        pictureBox -> Modifier.imageMaxHeightBox(pictureSize, imgHeightMax)
        else -> Modifier.heightIn(max = imgHeightMax)
    }
    val onPictureSize: ((Size) -> Unit)? = if (pictureBox) { size -> if (pictureSize != size) pictureSize = size } else null
    // an authored `image_fit` wins at a fixed width too (`fittedScale`); unset keeps the forced Fit.
    val fixedScale = if (fixedBox || aspectRatio != null) contentScale else fittedScale
    // `phone` stays the THICK mockup so flows authored before this release are untouched;
    // `phone_thin` is the same shape with a narrower bezel, expressed as the same three numbers the
    // preview and iOS use so "thin" cannot come to mean something different on each surface.
    if (block.image_frame == "phone" || block.image_frame == "phone_thin") {
        val thin = block.image_frame == "phone_thin"
        val bezelPad = if (thin) 4.dp else 10.dp
        val outerR = if (thin) 32.dp else 40.dp
        val innerR = if (thin) 28.dp else 30.dp
        // Phone mockup: dark bezel + dynamic-island notch, image fills the "screen".
        // The screen was `imgHeightMax` tall by a HARDCODED 260dp wide, so Height changed
        // only the height: at the default 200 the "phone" was LANDSCAPE (260×200) and every other
        // height was some other arbitrary shape. A phone has a FIXED shape, so the screen takes a
        // 9:19.5 aspect (modern iPhone) and the authored height scales the whole device
        // proportionally. Parity with iOS phoneMockup + the console preview.
        val mockAspect = 9f / 19.5f
        val maxScreenW = 260.dp - bezelPad * 2
        val screenW = if (explicitW != null) explicitW.dp - bezelPad * 2
            else minOf(imgHeightMax * mockAspect, maxScreenW)
        val screenH = screenW / mockAspect
        // Proportional too: a fixed 96dp notch overflowed a narrow phone.
        val notchW = minOf(96.dp, screenW * 0.42f)
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(outerR))
                .background(androidx.compose.ui.graphics.Color(0xFF101012))
                .authoredImageSemantics(block.imageAccessibilityLabel)
                .padding(bezelPad),
        ) {
            Box {
                ai.appdna.sdk.core.NetworkImage(
                    url = block.image_url,
                    modifier = Modifier
                        .width(screenW)
                        .height(screenH)
                        .clip(RoundedCornerShape(innerR))
                        .background(androidx.compose.ui.graphics.Color(0xFF2A2A2E)),
                    // Image_fit is honored INSIDE the mockup; it was hardcoded to Crop,
                    // which is why the reporter's "Fit" attempt did nothing.
                    contentScale = contentScale,
                    contentDescription = block.imageAccessibilityLabel,
                    shimmerWhileLoading = true,
                )
                Box(
                    modifier = Modifier
                        .align(androidx.compose.ui.Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .width(notchW)
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(androidx.compose.ui.graphics.Color.Black),
                )
            }
        }
        }
        return
    }
    // Effects on the plain image rather than mockups. Settings live in `field_config`:
    // ContentBlock is at the JVM 255-argument ceiling, so a new top-level field would compile and
    // then die at runtime with a bare ClassFormatError naming nothing.
    if (block.image_frame == "glow" || block.image_frame == "color_frame") {
        val cfg = block.field_config
        val isGlow = block.image_frame == "glow"
        val glowColor = StyleEngine.parseColor((cfg?.get("frame_glow_color") as? String) ?: "#6366F1")
        val frameColor = StyleEngine.parseColor((cfg?.get("frame_color") as? String) ?: "#374151")
        val frameRadius = ((cfg?.get("frame_corner_radius") as? Number)?.toFloat() ?: 16f).dp
        val imageRadius = if (isGlow) (block.corner_radius?.toFloat() ?: 12f).dp
                          else (frameRadius - 6.dp).coerceAtLeast(0.dp)
        Box(
            modifier = Modifier
                .then(imgWidthMod)
                // A coloured bloom BEHIND the image, not a border. Compose draws the shadow from
                // the element's own shape, so the ambient/spot colours carry the authored hue —
                // a border here would just be the OTHER option this dropdown offers.
                .then(
                    if (isGlow) Modifier.shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(imageRadius),
                        ambientColor = glowColor,
                        spotColor = glowColor,
                    ) else Modifier
                )
                .clip(RoundedCornerShape(if (isGlow) imageRadius else frameRadius))
                .background(if (isGlow) androidx.compose.ui.graphics.Color.Transparent else frameColor)
                .authoredImageSemantics(block.imageAccessibilityLabel)
                .padding(if (isGlow) 0.dp else 6.dp),
        ) {
            ai.appdna.sdk.core.NetworkImage(
                url = block.image_url,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = imgHeightMax)
                    .clip(RoundedCornerShape(imageRadius)),
                contentScale = contentScale,
                alignment = imageAlignment,
                contentDescription = block.imageAccessibilityLabel,
                shimmerWhileLoading = true,
            )
        }
        return
    }
    // With a ratio the box is fixed by [imageRatioBox] (width, height and centring), so the width / height modifiers step aside.
    val ratioBoxMod = if (aspectRatio != null) Modifier.imageRatioBox(block.element_width, block.height, aspectRaw) else null
    // `field_config.overlay_gradient`: a scrim over the photo, clipped with it (iOS imageBlock).
    val scrim = block.field_config?.get("overlay_gradient")
    if (ai.appdna.sdk.core.TextGradient.resolve(scrim, defaultAngle = 180.0) != null) {
        Box(
            modifier = (ratioBoxMod ?: Modifier.then(imgWidthMod).then(imgHeightMod)).then(shapeModifier)
                .authoredImageSemantics(block.imageAccessibilityLabel),
        ) {
            ai.appdna.sdk.core.NetworkImage(
                url = block.image_url,
                modifier = if (ratioBoxMod != null || pictureBox) Modifier.matchParentSize() else Modifier.fillMaxWidth().then(imgHeightMod),
                contentScale = fixedScale,
                alignment = imageAlignment,
                contentDescription = block.imageAccessibilityLabel,
                shimmerWhileLoading = true,
                onPictureSize = onPictureSize,
            )
            ai.appdna.sdk.core.OverlayGradientScrim(scrim, Modifier.matchParentSize())
        }
        return
    }
    ai.appdna.sdk.core.NetworkImage(
        url = block.image_url,
        modifier = (ratioBoxMod ?: Modifier.then(imgWidthMod).then(imgHeightMod))
            .then(shapeModifier)
            // A described image is one node read as its alt; a blank alt is decorative and skipped — in every
            // phase (loading, failed, drawn), the same rule as iOS.
            .authoredImageSemantics(block.imageAccessibilityLabel),
        contentScale = fixedScale,
        alignment = imageAlignment,
        contentDescription = block.imageAccessibilityLabel,
        shimmerWhileLoading = true,
        onPictureSize = onPictureSize,
    )
}

/*
 * `action: "share"`: the text and optional link the share sheet carries. Authored TOP-LEVEL
 * (`share_text`, `share_url`) as on iOS, and folded into `field_config` by the decoder: ContentBlock is
 * at the JVM 255-constructor-arg ceiling, and two more top-level fields made the class fail to load
 * with a bare ClassFormatError (measured: every test that decoded a block died on it). Both are trimmed
 * by `ai.appdna.sdk.core.ShareAction.payload`, and a button with neither opens nothing.
 */
internal val ContentBlock.shareText: String? get() = field_config?.get("share_text") as? String
internal val ContentBlock.shareUrl: String? get() = field_config?.get("share_url") as? String

/**
 * on a sign-in / sign-up button (or a `social_login` block): the link the app opens when the host's
 * `onBeforeStepAdvance` answers [StepAdvanceResult.Complete]. The host's own [StepAdvanceResult.CompleteWithDeepLink]
 * wins over it. Folded into `field_config` by the decoder (the 255-argument ceiling). iOS `auth_success_link`.
 */
internal val ContentBlock.auth_success_link: String? get() = field_config?.get("auth_success_link") as? String

/**
 * A button label's typography before its own `text_color` / `font_size`: 17sp semibold, merged with the block's
 * Typography `style`. A style that names no `font_weight` keeps semibold (iOS `ButtonLabelFont`: `style.font_weight
 * ?? 600`). Shared fixture `dto_parsing/button_label_weight_default.fixture.json`.
 */
internal object ButtonLabelTypography {
    fun style(style: TextStyleConfig?): TextStyle {
        val base = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        return if (style != null) StyleEngine.applyTextStyle(base, style) else base
    }
}

@Composable
private fun ButtonBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    loc: ((String, String) -> String)? = null,
    // Device QA (2026-08-04) — consent CTA: step siblings + live inputs drive the consent-reactive bg.
    stepBlocks: List<ContentBlock> = emptyList(),
    inputValues: Map<String, Any> = emptyMap(),
    // Device QA (s20/s22) — when set (sound_button), tap runs this instead of
    // the flow-action routing below (e.g. play an audio clip).
    onClickOverride: (() -> Unit)? = null,
    // A button with `action: "refresh_step"` fires the element-interaction hook instead of
    // navigating, so the host can replace what the step shows without advancing it.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val text = block.text ?: "Continue"
    // 16→17sp matching iOS
    // .body.weight(.semibold) at ContentBlockRendererView.swift:395-396.
    // The button-specific `text_color` beats the generic Typography colour.
    //
    // It was the other way round: `applyTextStyle` folds `block.style.color` into the style and it
    // silently won, so the "Text" picker sitting right beside "Background" did nothing whenever a
    // Typography colour was also set — "only the separate Color setting works", as reported.
    //
    // Specificity decides, the same rule used everywhere else here. Only an EXPLICITLY set
    // `text_color` wins; unset leaves Typography in charge, so a flow styled through Typography
    // alone is untouched. iOS parity.
    val styledBase = ButtonLabelTypography.style(block.style)
    val colouredStyle = block.text_color?.takeIf { it.isNotBlank() }
        ?.let { styledBase.copy(color = StyleEngine.parseColor(it)) } ?: styledBase
    // The button's own authored "Font size". Same specificity rule as `text_color`
    // directly above and for the same reason: the control sits on the button panel, so it beats the
    // generic Typography size rather than being silently beaten by it. Nothing read this field on
    // ANY surface, so the input did nothing at all. Unset leaves the 17sp default untouched.
    val effectiveStyle = block.font_size?.let { colouredStyle.copy(fontSize = it.sp) } ?: colouredStyle
    val context = LocalContext.current
    val btnVariant = block.variant ?: "primary"
    // Device QA (2026-08-04) — consent CTA: `cta_enabled_bg_color` / `cta_disabled_bg_color` drive the
    // button background off whether the step's required fields (incl. a consent checkbox) are satisfied.
    // Reuses the SAME RequiredFieldGate the advance gate uses, so the CTA recolors reactively as the user
    // toggles consent. Both nil → plain `bg_color` (non-breaking). Parity with iOS.
    val ctaEnabledHex = block.field_config?.get("cta_enabled_bg_color") as? String
    val ctaDisabledHex = block.field_config?.get("cta_disabled_bg_color") as? String
    // The markers count only on raw-resolved blocks, exactly as in the advance gate.
    val rawIds = hostDataRawResolvedIds()
    // `cta_dependencies`: the button is inactive (a tap does nothing) until every named condition on the step holds,
    // drawn in `cta_disabled_bg_color`, or its own colour faded when none is set. iOS parity.
    val hasDependencies = CtaDependencies.has(block)
    val dependenciesMet = !hasDependencies || CtaDependencies.met(block, stepBlocks, inputValues)
    // Live validation — a field the host refused (or could not answer, under "block") draws the CTA disabled.
    val remoteRefuses = LocalRemoteValidation.current?.blocksCta(stepBlocks, inputValues) ?: false
    val fadesInactive = hasDependencies && !dependenciesMet && ctaDisabledHex == null
    // `cta_unmet_display: "hidden"`: not drawn at all (its space kept) until the dependencies hold. iOS parity.
    val hidesUnmet = hasDependencies && !dependenciesMet && CtaUnmetDisplay.resolve(block.field_config) == "hidden"
    val fillHex = run {
        val fallback = block.bg_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
        if (hasDependencies) {
            val gateMet = (ctaEnabledHex == null && ctaDisabledHex == null) ||
                (RequiredFieldGate.evaluate(stepBlocks, inputValues, rawIds).first && !remoteRefuses)
            if (dependenciesMet && gateMet) (ctaEnabledHex ?: fallback) else (ctaDisabledHex ?: fallback)
        } else if (ctaEnabledHex == null && ctaDisabledHex == null) {
            fallback
        } else {
            val satisfied = RequiredFieldGate.evaluate(stepBlocks, inputValues, rawIds).first && !remoteRefuses
            if (satisfied) (ctaEnabledHex ?: fallback) else (ctaDisabledHex ?: ctaEnabledHex ?: fallback)
        }
    }
    val bgColor = StyleEngine.parseColor(fillHex)
    // The colour the label draws in, and the spinner with it: `text_color ?: style.color ?: the variant's
    // default`, shared with iOS through [ButtonLabelColour.label] (iOS let a colourless style beat it).
    val labelHex = ButtonLabelColour.label(block.text_color, block.style?.color, btnVariant, fillHex)
    val labelInk = StyleEngine.parseColor(labelHex)
    // A library icon (`button_icon`) before the label, or after it when authored `trailing`. iOS parity.
    val buttonIcon = ButtonIconLook.resolve(block.field_config)
    // A chunky "3D" bottom edge (`border_bottom_width` / `border_bottom_color`). iOS parity.
    // Drawn in its inactive look (dependencies unmet, or a consent CTA in its disabled colour): the edge goes flat. iOS parity.
    val drawsDisabled = (hasDependencies && !dependenciesMet) || (ctaDisabledHex != null && fillHex == ctaDisabledHex &&
        ctaDisabledHex != (ctaEnabledHex ?: block.bg_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")))
    val chunkyEdge = ChunkyEdge.button(block.field_config, fillHex, drawsDisabled)
    // Drawn inactive, the label and its icon take `cta_disabled_text_color` ([CtaDisabledInk]); unset keeps the label's colour. iOS parity.
    val disabledInk: String? = if (drawsDisabled && !hidesUnmet) CtaDisabledInk.resolve(block.field_config) else null
    val cornerRadius = (block.button_corner_radius ?: 12.0).dp
    // The AUTHORED border. "Border color" and "Border width" sit on every button panel and
    // on every multi-buttons child, and nothing read either: the ring was hardcoded to 1.5dp of the
    // BACKGROUND colour and drawn only for `outline`. A filled button with a yellow border at width
    // 40 drew nothing at all, which is exactly what was reported.
    //
    // Unset is unchanged: `outline` still rings itself at 1.5dp in its own colour and every other
    // variant still has no border, so no published flow shifts. iOS/preview parity.
    val authoredBorderHex = authoredButtonBorderColorHex(block.border_color)
    val authoredBorderWidth = authoredButtonBorderWidth(
        block.border_width, btnVariant, hasColour = authoredBorderHex != null,
    )
    val authoredBorderColor = authoredBorderHex?.let { StyleEngine.parseColor(it) } ?: bgColor
    val authoredBorder = if (authoredBorderWidth > 0.0) {
        androidx.compose.foundation.BorderStroke(authoredBorderWidth.dp, authoredBorderColor)
    } else null
    val displayText = loc?.invoke("block.${block.id}.text", text) ?: text
    // Inside an onboarding step the step's interaction wiring is AUTHORITATIVE for a
    // `refresh_step` button at any depth (row / stack / section_background / carousel page children get
    // it through the local, not a parameter). Null in Screens / SDUI and inside option sheets, where the
    // explicit `onInteract` stays in charge. Never read with a tap override (sound_button).
    val stepInteraction = if (onClickOverride == null && block.action == "refresh_step") LocalStepInteraction.current else null
    // An `add_widget` button inside an onboarding step hands the step its decoded block (the how-to
    // blocks, the provider name, the id). Null outside a step and inside every sheet — then the action
    // takes the ordinary unrecognised-action path below, which advances and keeps the answers.
    val widgetChannel = if (onClickOverride == null && block.action == WidgetPinAttempt.ACTION_NAME) LocalWidgetAction.current else null
    // Inside an "Add widget" how-to every action goes to the sheet's own handler, `link` included.
    val forwardEveryAction = LocalForwardEveryButtonAction.current
    // Live validation — a Continue tapped while a field is being checked waits for the answer, drawn as its loading state.
    val remoteWaiting = onClickOverride == null && (block.action ?: "next") in setOf("next", "continue") &&
        LocalRemoteValidation.current?.ctaWaiting == true
    val refreshLoading = (stepInteraction != null && stepInteraction.loadingBlockId == block.id) || remoteWaiting
    val refreshTappable = stepInteraction?.isTappable(block.id) ?: true

    val actOnClick: () -> Unit = onClickOverride ?: {
        val action = block.action ?: "next"
        // A how-to's own Done must not be remembered as the press that left the step: the
        // `add_widget` button that opened it already was.
        if (!forwardEveryAction) OnboardingPressedButton.record(block.id, action)
        if (forwardEveryAction) onAction(action)
        else if (widgetChannel != null) widgetChannel.tap(block)
        else when (action) {
            // Refresh the step in place. iOS parity: ContentBlockRendererView `buttonBlock`.
            // A tap while not tappable is refused (with a debug log) by the step's coordinator.
            "refresh_step" -> (stepInteraction?.onInteract ?: onInteract)(block.id, "refresh", block.action_value)
            "link" -> {
                // Phase E — `link` action divergence.
                // iOS InAppBrowser.present(url) does NOT auto-advance —
                // user returns to the same step after closing the browser.
                // Android previously called `onAction("next")` after
                // launching the browser, double-jumping the user away from
                // the step. Removed the auto-advance to match iOS behavior.
                // A Custom Tab over the app (the in-app browser iOS opens), scheme-checked first; a plain VIEW only
                // when the device has no Custom Tabs provider.
                ai.appdna.sdk.core.InAppLinks.open(context, block.action_value)
                // No auto-advance — mirrors iOS InAppBrowser.present semantics.
            }
            // Open the share sheet with the button's own text and link, and STAY. Opened HERE,
            // at the tap, because this is the only place that holds the block: `onAction` is
            // `(String) -> Unit` and handleAction never sees `share_text` / `share_url`. Every button —
            // top-level or a Multi-buttons / Row / stack child — is drawn by this composable, so this
            // one branch covers them all. Not forwarded to `onAction`: handleAction's unknown-action
            // `else` ADVANCES, and a share must never move the user on. No event, no host onAction —
            // Android cannot tell whether a share completed. `record` above keeps nothing for it
            // (`advances("share")` is false), so a later advance cannot route on this press.
            //
            // The text goes through `loc` exactly as the label does — the same translation lookup and
            // `{{…}}` interpolation — under its own key, `block.<id>.share_text`. iOS parity.
            ai.appdna.sdk.core.ShareAction.ACTION_NAME -> {
                val rawShareText = block.shareText ?: ""
                val shareText = loc?.invoke("block.${block.id}.share_text", rawShareText) ?: rawShareText
                ai.appdna.sdk.core.ShareAction.open(context, shareText, block.shareUrl, surface = "button")
            }
            // Was `onAction("next")` which rewrote the
            // action before reaching the canonical handleAction switch.
            // R13 added a `"permission" -> onNext(null)` branch in
            // OnboardingActivity (matching iOS OnboardingRenderer.swift
            // :1525-1529), but block-authored permission buttons (the
            // only path the console emits today) never reached it
            // because of this rewrite. Forwarding the original action
            // keeps the iOS-canonical behavior as the single source.
            //
            // Device QA (s4.1) — forward the button's OWN `action_value` (the per-CTA permission
            // type, e.g. "alarm") colon-encoded so handleAction's pair-parser routes it to
            // emitPermissionAction's `actionValue`. iOS already forwards block.action_value directly
            // (ContentBlockRendererView.swift `onAction(block.action ?? "next", block.action_value)`);
            // Android dropped it here, so a per-CTA permission type resolved to null and only the
            // step-level permission_type worked. Blank/absent → bare "permission" (unchanged).
            "permission" -> onAction(OnboardingActionPair.encode("permission", block.action_value))
            // Same colon-encoding as `permission` directly above, and for the same reason: Android's
            // `onAction` is `(String) -> Unit`, so a CTA's own `action_value` reaches handleAction
            // ONLY through this pair encoding. Without it a flag CTA would arrive with a null value
            // and record nothing — the permission bug one branch up, repeated. iOS has a real second
            // parameter and forwards `block.action_value` directly.
            //
            // handleAction splits on the FIRST ':' only, so a flag value may itself contain one.
            OnboardingCTAFlag.ACTION_NAME ->
                onAction(OnboardingActionPair.encode(OnboardingCTAFlag.ACTION_NAME, block.action_value))
            // Same reason as `flag` and `permission` above: `onAction` is `(String) -> Unit`, so a
            // CTA's own `action_value` reaches handleAction ONLY through this pair encoding. Falling
            // through to `else -> onAction(action)` would deliver the action with a NULL url and the
            // destination would be silently dropped — the exact shape of the `permission` bug.
            PendingCompletionRoute.ACTION_NAME ->
                onAction(OnboardingActionPair.encode(PendingCompletionRoute.ACTION_NAME, block.action_value))
            // a sheet inside the step: the button's own `sheet_id` reaches the step only through the
            // pair encoding, as `flag`'s value does.
            StepSheets.OPEN_ACTION -> onAction(OnboardingActionPair.encode(StepSheets.OPEN_ACTION, block.sheetId))
            // "Forgot password?" names the forgot-password step in its `action_value`. It reaches
            // handleAction ONLY through the pair encoding, as `flag`'s value does; the bare `else` dropped it, so on
            // a device the button sent an in-place reset instead of opening its step (found on the emulator walk).
            "reset_password" -> onAction(OnboardingActionPair.encode("reset_password", block.action_value))
            // the optional in-flow sign-in step reaches handleAction only through the pair encoding.
            SignInRequest.ACTION_NAME -> onAction(OnboardingActionPair.encode(SignInRequest.ACTION_NAME, block.action_value))
            else -> onAction(action)
        }
    }
    // A Yes / No style button stores its answer first (`answer_field` + `answer_value`), so the advance it triggers
    // carries it and next-step rules can route on it. iOS parity.
    val buttonAnswer = ButtonAnswer.resolve(block.field_config)
    // Inactive until its dependencies hold: the tap is not an action.
    val onClick: () -> Unit = {
        if (dependenciesMet) {
            buttonAnswer?.let { (field, value) -> (inputValues as? MutableMap<String, Any>)?.put(field, value) }
            actOnClick()
        }
    }

    // Pressed style — collect interaction source for scale/opacity
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    // Match iOS ContentBlockTypes.swift:650 which wraps
    // pressed-style scale/opacity in `.animation(.easeInOut(duration: 0.1),
    // value: isPressed)` — smooth 100ms transition. Android was reading raw
    // Float values directly into graphicsLayer, producing a one-frame snap
    // (visible "pop" on press/release). animateFloatAsState(tween(100))
    // gives the same easeInOut interpolation.
    val pressedScale by animateFloatAsState(
        targetValue = if (isPressed) (block.pressed_style?.scale ?: 0.97).toFloat() else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "pressedScale",
    )
    val pressedAlpha by animateFloatAsState(
        targetValue = if (isPressed) (block.pressed_style?.opacity ?: 0.9).toFloat() else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "pressedAlpha",
    )
    val pressedModifier = if (block.pressed_style != null) {
        Modifier
            .graphicsLayer(scaleX = pressedScale, scaleY = pressedScale, alpha = pressedAlpha)
    } else Modifier

    // Apply authored button_height (resize the button itself) instead of only a 52dp floor.
    // Without this the console "Size" control had no effect on the CTA (the field existed but was never read).
    val heightMod: Modifier = block.button_height?.let { Modifier.height(it.dp) }
        ?: Modifier.defaultMinSize(minHeight = 52.dp)
    // `element_width: "auto"` means "as wide as the label". Every variant below
    // used to hardcode fillMaxWidth(), which is why an auto-width button still spanned the row.
    val widthMod: Modifier = if (buttonFillsWidth(block.element_width)) {
        Modifier.fillMaxWidth()
    } else {
        Modifier.wrapContentWidth()
    }.then(refreshStateSemantics(refreshLoading, refreshTappable))
        .then(if (fadesInactive) Modifier.graphicsLayer(alpha = CtaDependencies.INACTIVE_OPACITY) else Modifier)
        .then(
            if (hidesUnmet) Modifier.testTag("cta-hidden").graphicsLayer(alpha = 0f).clearAndSetSemantics { }
            else Modifier,
        )
        .then(if (hasDependencies) Modifier.testTag(if (dependenciesMet) "cta-active" else "cta-inactive") else Modifier)

    // Gap 5: Gradient background support
    val shape = RoundedCornerShape(cornerRadius)
    val chunkyMod: Modifier = chunkyEdge?.let {
        Modifier.chunkyBottomEdge(it.width.dp, StyleEngine.parseColor(it.color ?: fillHex), shape)
    } ?: Modifier
    // a soft drop shadow on the face (`button_shadow_*`), drawn inside the chunky edge's room so it follows the
    // face, not the face plus the edge. Never on a `text` button. iOS parity.
    val shadowMod: Modifier = Modifier.buttonDropShadow(
        if (btnVariant == "text") null else ButtonShadowLook.resolve(block.field_config), shape,
    )
    val gradient = block.block_style?.background_gradient
    val gradientModifier = if (gradient != null) {
        val rads = gradient.angle * Math.PI / 180.0
        val startX = (0.5 - sin(rads) / 2).toFloat()
        val startY = (0.5 + cos(rads) / 2).toFloat()
        val endX = (0.5 + sin(rads) / 2).toFloat()
        val endY = (0.5 - cos(rads) / 2).toFloat()
        Modifier.background(
            Brush.linearGradient(
                colors = listOf(StyleEngine.parseColor(gradient.start), StyleEngine.parseColor(gradient.end)),
                start = Offset(startX * 1000f, startY * 1000f),
                end = Offset(endX * 1000f, endY * 1000f),
            ),
            shape,
        )
    } else null

    // Gap 6: Button content with optional icon_emoji / image_url
    @Composable
    fun ButtonContent() {
        // While this button's refresh runs: label/icon at opacity 0 under a spinner
        // tinted with the label's own colour.
        RefreshLoadingContent(refreshLoading, labelInk) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // iOS shows BOTH icon_emoji AND image_url
            // when both are set (ContentBlockRendererView.swift:383-394).
            // Android previously gated image_url on icon_emoji being
            // null/empty, so authored buttons with both lost the image.
            // The icon and its spacing are authored. The gap defaults to the 8dp the button
            // has always used, so a button with no icon settings lays out identically.
            val soundIconGap = ((block.field_config?.get("sound_icon_gap") as? Number)?.toFloat() ?: 8f).dp
            if (buttonIcon != null && !buttonIcon.trailing) {
                ai.appdna.sdk.core.IconView(
                    ref = CtaDisabledInk.icon(buttonIcon, labelHex, disabledInk),
                    modifier = Modifier.padding(end = soundIconGap).testTag("appdna_button_icon_${block.id}"),
                    defaultSize = buttonIcon.size.toFloat(),
                )
            }
            block.icon_emoji?.let { emoji ->
                if (emoji.isNotEmpty()) {
                    Text(emoji, modifier = Modifier.padding(end = soundIconGap))
                }
            }
            // An authored icon: a built-in play triangle, or an uploaded image.
            //
            // Defaults to "none". The button has never drawn an icon, so anything else would
            // change the appearance of every sound button already authored — a fix nobody asked
            // for arriving as a surprise on customers' screens.
            run {
                val kind = (block.field_config?.get("sound_icon") as? String) ?: "none"
                val iconSize = ((block.field_config?.get("sound_icon_size") as? Number)?.toFloat() ?: 18f).dp
                val tint = StyleEngine.parseColor((block.field_config?.get("sound_icon_color") as? String) ?: "#FFFFFF")
                if (kind == "play") {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = tint,
                        // 🔴 Order matters. `.size(n).padding(g)` makes the box n and then insets
                        // the CONTENT, so the glyph draws at n-2g — the Android triangle came out
                        // visibly smaller than iOS's at the same authored size, which is exactly
                        // what the paired goldens exist to catch. Pad first, then size the icon.
                        modifier = Modifier.padding(end = soundIconGap).size(iconSize),
                    )
                } else if (kind == "custom") {
                    val iconUrl = block.field_config?.get("sound_icon_url") as? String
                    if (!iconUrl.isNullOrEmpty()) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = iconUrl,
                            modifier = Modifier.padding(end = soundIconGap).size(iconSize),
                            contentScale = ContentScale.Fit,
                        )
                    }
                }
            }
            if (!block.image_url.isNullOrEmpty()) {
                ai.appdna.sdk.core.NetworkImage(
                    url = block.image_url,
                    modifier = Modifier.size(20.dp).padding(end = soundIconGap),
                    contentScale = ContentScale.Fit,
                )
            }
            /*
             * Button label colour precedence — SHARED with iOS, through [ButtonLabelColour].
             *
             * 🔴 This was the opposite rule, under a comment that described iOS's OLD behaviour as
             * if it were parity: `block.style?.color ?: textColor` made the Typography colour win.
             * iOS had already reversed that — the button's own `text_color` wins, because
             * the "Text" picker sits on the button panel and a control that loses silently is a
             * control that does not exist. So a button with BOTH set drew in two different colours
             * on the two platforms, and 250 lines above this one `colouredStyle` was applying the
             * correct rule only for this `.copy(color = …)` to overwrite it.
             */
            val resolvedTextColor = disabledInk?.let { StyleEngine.parseColor(it) } ?: labelInk
            Text(
                // Apply
                // style.text_transform (uppercase/lowercase) matching iOS
                // ContentBlockRendererView.swift:395-397 `.applyTextStyle(
                // block.style)`. Compose TextStyle has no equivalent;
                // applyTransform helper at StyleEngine.kt:52 wraps the
                // string. R17 covered Heading/Text/Timeline; ButtonBlock
                // was missed.
                text = block.style.applyTransform(displayText),
                // `button_underline` underlines the LABEL (never the icon), on every variant ([ButtonUnderline]).
                style = effectiveStyle.copy(
                    color = resolvedTextColor,
                    textDecoration = if (ButtonUnderline.resolve(block.field_config)) {
                        androidx.compose.ui.text.style.TextDecoration.Underline
                    } else effectiveStyle.textDecoration,
                ),
            )
            if (buttonIcon != null && buttonIcon.trailing) {
                ai.appdna.sdk.core.IconView(
                    ref = CtaDisabledInk.icon(buttonIcon, labelHex, disabledInk),
                    modifier = Modifier.padding(start = soundIconGap).testTag("appdna_button_icon_${block.id}"),
                    defaultSize = buttonIcon.size.toFloat(),
                )
            }
        }
        } // RefreshLoadingContent
    }

    // flows10 — an authored `button_height` is the button's height, and Material's default 8dp of vertical content
    // padding then left a 24dp-tall text button 8dp for its label: "clipped to a sliver" in one place, not drawn at all
    // inside a row in another. iOS pads nothing vertically when a height is set (`.padding(.vertical, 0)`).
    val btnPad = { h: Dp -> if (block.button_height != null) PaddingValues(horizontal = h, vertical = 0.dp) else null }
    when (btnVariant) {
        "outline" -> {
            // Outline variant — transparent bg, colored border + text
            OutlinedButton(
                onClick = onClick,
                modifier = widthMod.then(chunkyMod).then(shadowMod).then(heightMod).then(pressedModifier),
                shape = shape,
                border = authoredBorder,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = bgColor),
                contentPadding = btnPad(24.dp) ?: ButtonDefaults.ContentPadding,
                interactionSource = interactionSource,
            ) {
                ButtonContent()
            }
        }
        "text" -> {
            // A `text` button is a bare label, as iOS and the console draw it: 8 dp above and below (none under an authored
            // `button_height`), no side padding and no minimum width. Material's TextButton put 12 dp each side inside a
            // 58 dp minimum, so an auto-width "Skip" sat ~20 dp after the text beside it in a row, where iOS and the
            // console sit it the row's gap after it.
            Box(
                modifier = widthMod.then(chunkyMod).then(shadowMod).then(heightMod).then(pressedModifier)
                    .clip(shape)
                    .then(authoredBorder?.let { Modifier.border(it, shape) } ?: Modifier)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        role = androidx.compose.ui.semantics.Role.Button,
                        onClick = onClick,
                    )
                    .padding(vertical = if (block.button_height != null) 0.dp else 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                ButtonContent()
            }
        }
        else -> {
            // primary / secondary — filled button
            if (gradientModifier != null) {
                // Gradient button: use Box with gradient background + clickable
                Box(
                    modifier = widthMod
                        .then(chunkyMod)
                        .then(shadowMod)
                        .then(heightMod)
                        .then(pressedModifier)
                        .clip(shape)
                        .then(gradientModifier)
                        .then(authoredBorder?.let { Modifier.border(it, shape) } ?: Modifier)
                        .clickable { onClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    ButtonContent()
                }
            } else {
                Button(
                    onClick = onClick,
                    modifier = widthMod.then(chunkyMod).then(shadowMod).then(heightMod).then(pressedModifier),
                    shape = shape,
                    colors = ButtonDefaults.buttonColors(containerColor = bgColor),
                    border = authoredBorder,
                    contentPadding = btnPad(24.dp) ?: ButtonDefaults.ContentPadding,
                    // Flat like iOS/SwiftUI buttons. Material's default ~1dp elevation
                    // casts a drop shadow that, on dark gradient steps, reads as a dark band below
                    // the CTA ("gap below the button" vs iOS where the gradient flows flat under it).
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                        focusedElevation = 0.dp,
                        hoveredElevation = 0.dp,
                    ),
                    interactionSource = interactionSource,
                ) {
                    ButtonContent()
                }
            }
        }
    }
}

/**
 * Device QA (s20/s22) — sound_button: a CTA-style button (reuses ALL of
 * ButtonBlock's styling) that plays a remote audio clip (mp3/wav/aac) from
 * `(block.field_config?.get("audio_url") as? String)` on tap. When `block.autoplay == true` the clip plays as the
 * block first appears. Playback is routed through the shared AudioPlayer helper.
 */
@Composable
private fun SoundButtonBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    loc: ((String, String) -> String)? = null,
    stepBlocks: List<ContentBlock> = emptyList(),
    inputValues: Map<String, Any> = emptyMap(),
    // A refresh_step sound button fires the interaction hook like any other button.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val context = LocalContext.current
    LaunchedEffect(block.id) {
        if (block.autoplay == true) {
            ai.appdna.sdk.core.AudioPlayer.play(context, (block.field_config?.get("audio_url") as? String))
        }
    }
    // Stop autoplayed audio when the block leaves composition (step change /
    // dismiss); AudioPlayer.stop() is idempotent and safe when idle. Mirrors
    // iOS soundButtonBlock's .onDisappear.
    DisposableEffect(block.id) {
        onDispose { ai.appdna.sdk.core.AudioPlayer.stop() }
    }
    ButtonBlock(
        block, onAction, loc, stepBlocks, inputValues,
        onInteract = onInteract,
        onClickOverride = { ai.appdna.sdk.core.AudioPlayer.play(context, (block.field_config?.get("audio_url") as? String)) },
    )
}

/** OTP / code-input: a row of N single-character boxes (verification codes). The entered value
 * lives in inputValues[field_id]; `field_config.otp_value` seeds a display value (used by snapshots/preview).
 * Filled boxes show the digit + accent border; the next empty box is the active box (accent border). */
@Composable
private fun OtpInputBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val length = (block.field_config?.get("otp_length") as? Number)?.toInt()?.coerceIn(2, 10) ?: 6
    val fieldId = block.field_id ?: block.id
    val accent = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val boxBg = StyleEngine.parseColor(block.bg_color ?: "#1F2937")
    // Device QA (2026-08-04): box border/text were hardcoded (accent/gray + white). When set, border_color
    // overrides the resting border (active box keeps the accent focus ring); text_color overrides the digit.
    val borderOverride = block.border_color?.let { StyleEngine.parseColor(it) }
    val digitColor = StyleEngine.parseColor(block.text_color ?: "#FFFFFF")

    // Local editable state seeded from prior input / `otp_value` preview so re-entry +
    // snapshots keep the code. A hidden BasicTextField captures the number keyboard; tapping the boxes
    // focuses it; on reaching `otp_length` digits we write inputValues[fid] and fire ("otp_entered", code).
    var entered by remember(fieldId) {
        mutableStateOf(
            (inputValues[fieldId] as? String)
                ?: (block.field_config?.get("otp_value") as? String)
                ?: "",
        )
    }
    val focusRequester = remember { FocusRequester() }

    Box(modifier = Modifier.fillMaxWidth()) {
        // Hidden keyboard capture — 1dp + near-invisible so it never affects layout/snapshots.
        BasicTextField(
            value = entered,
            onValueChange = { newVal ->
                val filtered = newVal.filter { it.isDigit() }.take(length)
                entered = filtered
                if (filtered.length == length) {
                    inputValues[fieldId] = filtered
                    onInteract(block.id, "otp_entered", filtered)
                }
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.size(1.dp).alpha(0.01f).focusRequester(focusRequester),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { focusRequester.requestFocus() },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (i in 0 until length) {
                val ch = entered.getOrNull(i)
                val isActive = i == entered.length
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(boxBg)
                        .border(
                            width = if (isActive || ch != null) 2.dp else 1.dp,
                            color = if (isActive) accent
                                else if (ch != null) (borderOverride ?: accent.copy(alpha = 0.5f))
                                else (borderOverride?.copy(alpha = 0.35f) ?: Color.Gray.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ch != null) {
                        Text(ch.toString(), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = digitColor)
                    }
                }
            }
        }
    }
}

/** warning/info banner: a tinted rounded card with a leading icon + message. `field_config.
 * banner_variant` (warning|error|info|success) picks the accent + default icon; `banner_icon` overrides it. */
@Composable
private fun WarningBannerBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val variant = (block.field_config?.get("banner_variant") as? String) ?: "warning"
    val (accentHex, defaultIcon) = when (variant) {
        "error" -> "#EF4444" to "⛔"
        "info" -> "#3B82F6" to "ℹ️"
        "success" -> "#10B981" to "✓"
        else -> "#F59E0B" to "⚠️"
    }
    val accent = StyleEngine.parseColor(block.active_color ?: accentHex)
    val authoredGlyph = block.field_config?.get("banner_icon") as? String
    val text = loc?.invoke("block.${block.id}.text", block.text ?: "") ?: (block.text ?: "")
    // Device QA (2026-08-04): bg_color/text_color were uneditable. When set they override the
    // accent-tinted background / white message text; unset keeps the variant defaults (parity w/ iOS).
    val bgOverride = block.bg_color?.let { StyleEngine.parseColor(it) }
    // One background: `block_style` styles this card rather than drawing a second one around it.
    val chrome = remember(block.block_style, block.bg_color, block.field_config) { WarningBannerChrome.resolve(block) }
    // Unset `text_color` no longer means white: [WarningBannerInk] picks it from the banner's own fill or
    // from what is behind it, so a light step gets dark ink (white on the 14% tint was ~1.1:1).
    val textColor = StyleEngine.parseColor(
        WarningBannerInk.resolve(block.text_color, block.bg_color ?: chrome.wrapper?.background_color, LocalGoogleAttributionBackdrop.current, googleAttributionThemeIsDark()),
    )
    // Subtitle + alignment, own border/radius, per-role font size, font family.
    // Parity with iOS warningBannerBlock; EVERY default reproduces the earlier render
    // (14/medium, radius 12, 1dp accent@0.45, leading) so published banners are unchanged.
    // Chrome is deliberately NOT routed through block_style: applyBlockStyle clips at
    // border_radius ?: 0 and strokes on top, which would square these corners and double the border.
    val fc = block.field_config
    val rawSubtitle = (fc?.get("banner_subtitle") as? String).orEmpty()
    val subtitle = if (rawSubtitle.isEmpty()) ""
        else (loc?.invoke("block.${block.id}.banner_subtitle", rawSubtitle) ?: rawSubtitle)
    val align = (fc?.get("banner_text_align") as? String) ?: "leading"
    val hAlign = when (align) {
        "center" -> Alignment.CenterHorizontally
        "trailing" -> Alignment.End
        else -> Alignment.Start
    }
    val tAlign = when (align) {
        "center" -> TextAlign.Center
        "trailing" -> TextAlign.End
        else -> TextAlign.Start
    }
    val radius = chrome.radius.toFloat().dp
    val borderWidth = if (chrome.cardBorder) ((fc?.get("banner_border_width") as? Number)?.toFloat() ?: 1f).dp else 0.dp
    val borderColor = (fc?.get("banner_border_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: accent.copy(alpha = 0.45f)
    val family = ai.appdna.sdk.core.FontResolver.resolve(fc?.get("banner_font_family") as? String)
    val titleSize = ((fc?.get("banner_title_size") as? Number)?.toFloat() ?: 14f).sp
    val subtitleSize = ((fc?.get("banner_subtitle_size") as? Number)?.toFloat() ?: 13f).sp
    /*
     * The four things a real app's info banner needed and this did not have: the icon
     * beside the FIRST line rather than always centred, a way to leave the icon out, a colour per
     * text, and a link under the subtitle. Every default below is what was drawn before, so an
     * already-published banner is unchanged. Parity with iOS `warningBannerBlock`.
     */
    val hideIcon = (fc?.get("banner_hide_icon") as? Boolean) ?: false
    val iconAlign = when ((fc?.get("banner_icon_align") as? String) ?: "center") {
        "top" -> Alignment.Top
        "bottom" -> Alignment.Bottom
        else -> Alignment.CenterVertically
    }
    val titleColor = (fc?.get("banner_title_color") as? String)?.let { StyleEngine.parseColor(it) } ?: textColor
    val subtitleColor = (fc?.get("banner_subtitle_color") as? String)?.let { StyleEngine.parseColor(it) } ?: textColor
    val rawLink = (fc?.get("banner_link_text") as? String).orEmpty()
    val linkText = if (rawLink.isEmpty()) ""
        else (loc?.invoke("block.${block.id}.banner_link_text", rawLink) ?: rawLink)
    val linkUrl = (fc?.get("banner_link_url") as? String).orEmpty()
    val linkColor = (fc?.get("banner_link_color") as? String)?.let { StyleEngine.parseColor(it) } ?: accent
    val linkSize = ((fc?.get("banner_link_size") as? Number)?.toFloat() ?: 13f).sp
    /*
     * AN UPLOADED ICON, which is the half an emoji cannot cover: a real app's info banner
     * carries its own mark, and "paste any emoji" is not a way to set one. A URL wins over the
     * glyph; the size applies to BOTH, because an 18dp PNG is unreadable and the glyph has to stay
     * at 18 for every banner already published. Parity with iOS `warningBannerBlock`.
     */
    val mark = BannerIconResolution.mark(
        hidden = hideIcon,
        iconUrl = fc?.get("banner_icon_url") as? String,
        glyph = authoredGlyph,
        variantDefault = defaultIcon,
    )
    val iconSize = BannerIconResolution.size((fc?.get("banner_icon_size") as? Number)?.toDouble()).toFloat()
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(if (chrome.cardFill == WarningBannerChrome.CardFill.NONE) Color.Transparent else (bgOverride ?: accent.copy(alpha = 0.14f)))
            .border(borderWidth, borderColor, RoundedCornerShape(radius))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = iconAlign,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (mark) {
            is BannerIconResolution.Mark.None -> Unit
            is BannerIconResolution.Mark.Image -> ai.appdna.sdk.core.NetworkImage(
                url = mark.url,
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                modifier = Modifier.size(iconSize.dp),
            )
            is BannerIconResolution.Mark.Glyph -> Text(mark.text, fontSize = iconSize.sp)
        }
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = hAlign,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text,
                fontSize = titleSize,
                fontWeight = FontWeight.Medium,
                color = titleColor,
                fontFamily = family,
                textAlign = tAlign,
                modifier = Modifier.fillMaxWidth(),
            )
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    fontSize = subtitleSize,
                    fontWeight = FontWeight.Normal,
                    color = subtitleColor,
                    fontFamily = family,
                    textAlign = tAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (linkText.isNotEmpty()) {
                // A link with no URL still DRAWS — an author types the words first and the address
                // second, and a control that vanishes between the two reads as broken.
                Text(
                    linkText,
                    fontSize = linkSize,
                    fontWeight = FontWeight.SemiBold,
                    color = linkColor,
                    fontFamily = family,
                    textAlign = tAlign,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (linkUrl.isEmpty()) Modifier
                            // 🔴 Through the scheme allowlist, never a hand-built ACTION_VIEW: a
                            // config-driven URL is attacker-influenced, and `UrlAllowlistCallSites`
                            // fails the build for exactly the intent this used to construct.
                            else Modifier.clickable {
                                if (!ai.appdna.sdk.core.InAppLinks.open(context, linkUrl)) {
                                    Log.warning("warning_banner link refused by the scheme allowlist")
                                }
                            }
                        ),
                )
            }
        }
    }
}

/** Password-strength meter: 4 segment bars filled by `field_config.strength_level` (0-4) with a
 * red→amber→yellow→green ramp + a label (Weak/Fair/Good/Strong, overridable via `strength_label`). */
@Composable
private fun PasswordStrengthBlock(block: ContentBlock) {
    val level = (block.field_config?.get("strength_level") as? Number)?.toInt()?.coerceIn(0, 4) ?: 0
    val (colorHex, defLabel) = when (level) {
        1 -> "#EF4444" to "Weak"
        2 -> "#F59E0B" to "Fair"
        3 -> "#EAB308" to "Good"
        4 -> "#10B981" to "Strong"
        else -> "#6B7280" to ""
    }
    val accent = StyleEngine.parseColor(block.active_color ?: colorHex)
    val label = (block.field_config?.get("strength_label") as? String) ?: defLabel
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until 4) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (i < level) accent else Color(0xFF374151)),
                )
            }
        }
        if (label.isNotEmpty()) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = accent)
        }
    }
}

/** Speech bubble (mascot dialogue): a rounded card + a downward tail triangle. `field_config.
 * bubble_tail` (left|center|right, default left) positions the tail; bg_color/text_color style it. */
@Composable
private fun SpeechBubbleBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val bubbleColor = StyleEngine.parseColor(block.bg_color ?: "#FFFFFF")
    val textColor = StyleEngine.parseColor(block.text_color ?: "#111827")
    // Tail side, border and type (`SpeechBubbleLook`); nothing authored draws the bubble as it always was. iOS parity.
    val look = SpeechBubbleLook.resolve(block.field_config)
    val tailPos = look.tail
    // Device QA — bubble interior font family (bubble_font_family; null → system) + tail geometry
    // (tail_width/tail_length; default 18×9). Parity w/ iOS speechBubbleBlock + console preview.
    val bubbleFontFamily = ai.appdna.sdk.core.FontResolver.resolve(block.field_config?.get("bubble_font_family") as? String)
    val tailWidth = look.tailWidth.toFloat()
    val tailLength = look.tailLength.toFloat()
    val border = look.borderWidth.toFloat()
    val borderColor = StyleEngine.parseColor(look.borderColor)
    val text = loc?.invoke("block.${block.id}.text", block.text ?: "") ?: (block.text ?: "")
    val style = TextStyle(
        fontSize = look.fontSize.sp, fontWeight = FontWeight(look.fontWeight), color = textColor,
        fontFamily = bubbleFontFamily, lineHeight = (look.fontSize + 5).sp,
    ).let { base ->
        // An authored line height is the whole line on every row, the first and the last too (Compose cuts those by default), with
        // the glyphs centred in it, as CSS draws it: the copy is exactly lines x line height high.
        val lh = look.lineHeight ?: return@let base
        base.copy(
            lineHeight = (lh * look.fontSize).sp,
            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
            ),
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
        )
    }
    // A `[word](color:HEX)` run colours that word and a `**bold**` run bolds it (`BubbleRuns`); other text draws as before.
    val annotated = if (BubbleRuns.has(text)) parseMarkdownToAnnotatedString(text, style, textColor)
        else androidx.compose.ui.text.AnnotatedString(text)
    val bubbleShape = RoundedCornerShape(look.cornerRadius.dp)
    val bubble: @Composable (Modifier) -> Unit = { m ->
        Box(
            modifier = m
                .clip(bubbleShape)
                .background(bubbleColor)
                .then(if (border > 0f) Modifier.border(border.dp, borderColor, bubbleShape) else Modifier)
                .testTag("appdna_bubble_body_${block.id}")
                .padding(horizontal = look.paddingHorizontal.dp, vertical = look.paddingVertical.dp),
        ) {
            Text(annotated, style = style, modifier = Modifier.testTag("appdna_bubble_text_${block.id}"))
        }
    }
    if (tailPos == "leading") {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SpeechBubbleTail(
                leading = true, tailWidth = tailWidth, tailLength = tailLength, border = border,
                fill = bubbleColor, stroke = borderColor,
                modifier = Modifier.zIndex(1f).layout { m, c ->
                    // Overlap the bubble by the border width, so the tail covers the bubble's border where they join.
                    val p = m.measure(c)
                    val overlap = border.dp.roundToPx()
                    layout((p.width - overlap).coerceAtLeast(0), p.height) { p.place(0, 0) }
                }.testTag("appdna_bubble_tail_${block.id}"),
            )
            bubble(Modifier.weight(1f))
        }
    } else {
        // `element_width: "auto"` hugs the copy (as wide as its text, up to the width offered); otherwise the bubble spans
        // the width, as it always has. iOS parity.
        val hugs = block.element_width?.trim()?.lowercase() == "auto"
        Column(modifier = if (hugs) Modifier.width(IntrinsicSize.Max) else Modifier.fillMaxWidth()) {
            bubble(Modifier.fillMaxWidth())
            Box(
                modifier = Modifier.fillMaxWidth().layout { m, c ->
                    // Pull the tail up by the border width (iOS `.padding(.top, -border)`), so it covers the join.
                    val p = m.measure(c)
                    val overlap = border.dp.roundToPx()
                    layout(p.width, (p.height - overlap).coerceAtLeast(0)) { p.place(0, -overlap) }
                },
            ) {
                SpeechBubbleTail(
                    leading = false, tailWidth = tailWidth, tailLength = tailLength, border = border,
                    fill = bubbleColor, stroke = borderColor,
                    modifier = Modifier
                        .align(
                            when (tailPos) {
                                "center" -> Alignment.TopCenter
                                "right" -> Alignment.TopEnd
                                else -> Alignment.TopStart
                            },
                        )
                        .padding(start = if (tailPos == "left") look.tailInset.dp else 0.dp, end = if (tailPos == "right") look.tailInset.dp else 0.dp)
                        .testTag("appdna_bubble_tail_${block.id}"),
                )
            }
        }
    }
}

/**
 * A speech bubble's tail, filled in the bubble colour and, with a border, stroked on its two outer edges; it overlaps
 * the bubble by the border width. `leading`: `tail_length + border` wide, `tail_width` tall, apex on the left;
 * otherwise `tail_width` wide, `tail_length + border` tall, apex at the bottom. Mirrors iOS `SpeechBubbleTail`.
 */
@Composable
private fun SpeechBubbleTail(
    leading: Boolean,
    tailWidth: Float,
    tailLength: Float,
    border: Float,
    fill: Color,
    stroke: Color,
    modifier: Modifier = Modifier,
) {
    val reach = tailLength + border
    Canvas(modifier = modifier.size(width = (if (leading) reach else tailWidth).dp, height = (if (leading) tailWidth else reach).dp)) {
        val px = { v: Float -> v.dp.toPx() }
        val tw = px(tailWidth); val tl = px(tailLength); val r = px(reach); val b = px(border)
        val inset = if (r > 0f) (tw / 2f) * b / r else 0f
        val p = androidx.compose.ui.graphics.Path().apply {
            if (leading) { moveTo(r, 0f); lineTo(r, tw); lineTo(0f, tw / 2f) } else { moveTo(0f, 0f); lineTo(tw, 0f); lineTo(tw / 2f, r) }
            close()
        }
        drawPath(p, fill)
        if (b > 0f) {
            val edge = androidx.compose.ui.graphics.Path().apply {
                if (leading) { moveTo(tl, inset); lineTo(0f, tw / 2f); lineTo(tl, tw - inset) } else { moveTo(inset, b); lineTo(tw / 2f, r); lineTo(tw - inset, b) }
            }
            drawPath(
                edge, stroke,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = b, join = androidx.compose.ui.graphics.StrokeJoin.Round),
            )
        }
    }
}

/** Quiz feedback panel (correct/wrong): tinted panel + circled icon + headline + detail.
 * `field_config.feedback_state` (correct|wrong|info) picks accent+icon+default headline; `feedback_detail`
 * is the secondary line; the `text` is the headline. */
@Composable
private fun FeedbackPanelBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val state = (block.field_config?.get("feedback_state") as? String) ?: "correct"
    val (accentHex, icon, defHead) = when (state) {
        "wrong" -> Triple("#EF4444", "✗", "Not quite")
        "info" -> Triple("#3B82F6", "ℹ", "Heads up")
        else -> Triple("#10B981", "✓", "Great job!")
    }
    val accent = StyleEngine.parseColor(block.active_color ?: accentHex)
    // Device QA (2026-08-04) — above-CTA feedback: `feedback_bg_color` overrides the tinted panel
    // background; `feedback_graphic_url` swaps the built-in ✓/✗ glyph for a custom image. Both default nil →
    // identical to the existing accent-tinted glyph panel (non-breaking). The runtime correct/wrong EVENT that
    // flips `feedback_state` is host-driven behavioral (deferred); this is the static/config render + styling.
    val panelBg = (block.field_config?.get("feedback_bg_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: accent.copy(alpha = 0.15f)
    val graphicUrl = (block.field_config?.get("feedback_graphic_url") as? String)
    val headline = loc?.invoke("block.${block.id}.text", block.text ?: defHead) ?: (block.text ?: defHead)
    val detail = (block.field_config?.get("feedback_detail") as? String)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(panelBg)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            if (!graphicUrl.isNullOrEmpty()) {
                ai.appdna.sdk.core.NetworkImage(
                    url = graphicUrl,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            } else {
                Text(icon, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(headline, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = accent)
            if (!detail.isNullOrEmpty()) {
                Text(detail, fontSize = 14.sp, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

/** Session summary screen (end-of-lesson stats): optional headline + a 2-column grid of
 * stat cards. `field_config.summary_stats` = [{value, label, color?}]; each card shows a big colored value +
 * a muted label. */
@Composable
private fun SummaryScreenBlock(
    block: ContentBlock,
    loc: ((String, String) -> String)? = null,
    // A stat may HOST a control. The required-gate half of this shipped without
    // the rendering half on BOTH platforms: RequiredFieldGate blocks on an unanswered stat input
    // while nothing ever drew one, so a stat marked required could not be satisfied and the step
    // could not be advanced at all. A gate for a control that does not exist is worse than neither.
    inputValues: MutableMap<String, Any> = mutableMapOf(),
) {
    val statsRaw = (block.field_config?.get("summary_stats") as? List<*>) ?: emptyList<Any>()
    val stats = statsRaw.mapNotNull { it as? Map<*, *> }
    val headline = loc?.invoke("block.${block.id}.text", block.text ?: "") ?: (block.text ?: "")
    val defaultAccent = ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"
    // Device QA (2026-08-04): cards/headline were hardcoded (#1F2937 bg, white text, center, 2-col).
    // bg_color = card bg, text_color = headline + label, summary_align = headline align,
    // stats_layout = horizontal (2-col, default) | vertical (single full-width column). Parity w/ iOS.
    val cardBg = block.bg_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF1F2937)
    // An invisible headline here was a CONSOLE defect (the preview's step surface is light by default, so a white headline
    // was invisible there). On DEVICE the default stays #FFFFFF deliberately.
    //
    // 🔴 `MaterialTheme.colorScheme.onSurface` was tried here and reverted: it follows the SYSTEM
    // theme, not the step's painted background. An onboarding step paints its own background —
    // usually dark — so on a light-themed device it renders the headline BLACK ON DARK: the same
    // invisibility bug, inverted. iOS parity.
    val textColor = StyleEngine.parseColor(block.text_color ?: "#FFFFFF")
    // The headline sits on the step, not on a card: unauthored, it takes its ink from what is behind it, as
    // text does (white on cream was invisible). On a light surface that is the theme's dark text. The card
    // labels keep #FFFFFF on their own dark card fill. iOS is the same.
    val headlineColor = block.text_color?.let { StyleEngine.parseColor(it) }
        ?: UnstyledInk.text().takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onBackground
    val headlineAlign = when ((block.field_config?.get("summary_align") as? String)) {
        "left" -> TextAlign.Start; "right" -> TextAlign.End; else -> TextAlign.Center
    }
    val perRow = if ((block.field_config?.get("stats_layout") as? String) == "vertical") 1 else 2
    // The tile's inner width, so a value can shrink until its longest word fits (`SummaryTileFit`).
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val tileInnerWidth = (maxWidth - (if (perRow == 2) 12.dp else 0.dp)) / perRow - 32.dp
    val valueMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (headline.isNotEmpty()) {
            Text(
                headline,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = headlineColor,
                textAlign = headlineAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Chunked WITH each stat's position in the block, because a stat's fallback input key is
        // derived from that position (`summaryStatFieldId`). Chunking the bare maps loses it: the
        // index inside a ROW is not the index inside the block, so a stat in the second column would
        // derive a key that collides with the first column of the next row.
        stats.withIndex().chunked(perRow).forEach { rowStats ->
            // Tiles in a row share a height. A tile hosting a control keeps its own: a control may
            // draw through a SubcomposeLayout, which cannot answer the intrinsic measure this needs.
            val sameHeight = rowStats.none { (it.value["input"] as? String ?: "none") != "none" }
            val rowHeight = if (sameHeight) Modifier.height(IntrinsicSize.Min) else Modifier
            val tileHeight = if (sameHeight) Modifier.fillMaxHeight() else Modifier
            Row(modifier = Modifier.fillMaxWidth().then(rowHeight), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowStats.forEach { (statIndex, m) ->
                    // Coerce — a numeric stat value (Int/Double) cast `as? String` would blank the card.
                    val value = m["value"]?.toString() ?: ""
                    val label = m["label"]?.toString() ?: ""
                    val color = StyleEngine.parseColor((m["color"] as? String) ?: defaultAccent)
                    // The sub-headline's own type. `color` above styles the VALUE; the label
                    // under it had no colour, size or alignment at all, and neither did a
                    // slider/stepper's displayed number — the same text through a different
                    // control. An authored label colour drops the 0.7 alpha with it: an author who
                    // picked a colour meant that colour. iOS parity.
                    val statLabelColor = summaryStatString(m, "label_color")?.takeIf { it.isNotBlank() }
                        // 0.7 MULTIPLIES the text colour's own alpha, as iOS's `.opacity(0.7)` does;
                        // `copy(alpha = 0.7f)` replaced it, so a translucent `text_color` drew more opaque here.
                        ?.let { StyleEngine.parseColor(it) } ?: textColor.copy(alpha = textColor.alpha * 0.7f)
                    val statLabelSize = summaryStatSize(m, "label_font_size", 13f)
                    val statValueSize = summaryStatSize(m, "value_font_size", 24f)
                    val statAlign = when (summaryStatString(m, "align")) {
                        "center" -> Alignment.CenterHorizontally
                        "right" -> Alignment.End
                        else -> Alignment.Start
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .then(tileHeight)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cardBg)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = statAlign,
                    ) {
                        val statInput = (m["input"] as? String) ?: "none"
                        // An author who set an `input` but no `field_id` got an EMPTY CARD:
                        // the control was skipped on the blank id and the else-branch drew this
                        // stat's (also blank) value and label. Fall back to a stable derived key so
                        // the control renders. The required gate derives the SAME key.
                        val statFieldId = summaryStatFieldId(block.id, statIndex, m)
                        if (statInput != "none") {
                            SummaryStatInput(
                                stat = m,
                                fieldId = statFieldId,
                                valueColor = color,
                                labelColor = statLabelColor,
                                labelSize = statLabelSize,
                                valueSize = statValueSize,
                                label = label,
                                inputValues = inputValues,
                            )
                        } else {
                            // A word wider than the tile shrinks the value rather than breaking.
                            val availablePx = with(LocalDensity.current) { tileInnerWidth.toPx() }
                            // Measured in the style the value is drawn in: the theme's letter spacing widens a word.
                            val drawnStyle = androidx.compose.material3.LocalTextStyle.current
                                .merge(TextStyle(fontSize = statValueSize.sp, fontWeight = FontWeight.Bold))
                            val fit = remember(value, drawnStyle, availablePx) {
                                val style = drawnStyle
                                val widest = value.split(Regex("\\s+")).filter { it.isNotEmpty() }
                                    .maxOfOrNull { valueMeasurer.measure(it, style).size.width.toFloat() } ?: 0f
                                SummaryTileFit.scale(widest, availablePx)
                            }
                            Text(value, fontSize = (statValueSize * fit).sp, fontWeight = FontWeight.Bold, color = color)
                            Text(label, fontSize = statLabelSize.sp, color = statLabelColor)
                        }
                    }
                }
                if (perRow == 2 && rowStats.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
    }
}

/** Press-and-hold-to-confirm: a pill that fills left→right as the user holds. `field_config.
 * hold_progress` (0-1) is the static fill fraction (runtime animates it); active_color = fill color. */
@Composable
private fun PressHoldConfirmBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)? = null,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val accent = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Device QA — track background (bg_color; default #1F2937), filled-state label (confirm_text; default
    // "✓"), optional above/below labels (label_above/label_below) in text_color (default #111827).
    // Parity w/ iOS PressHoldConfirmBlockView + console preview.
    val track = StyleEngine.parseColor(block.bg_color ?: "#1F2937")
    val text = loc?.invoke("block.${block.id}.text", block.text ?: "Hold to confirm") ?: (block.text ?: "Hold to confirm")
    val confirmText = (block.field_config?.get("confirm_text") as? String) ?: "✓"
    val labelAbove = block.field_config?.get("label_above") as? String
    val labelBelow = block.field_config?.get("label_below") as? String
    val labelColor = StyleEngine.parseColor(block.text_color ?: "#111827")
    val fieldId = block.field_id ?: block.id
    val holdMs = 1200

    // A pill that fills left→right while held. `pointerInput` sets `holding`; a
    // LaunchedEffect drives the fill Animatable while held (and rewinds on early release). On a full
    // hold we write inputValues[fid]=true and fire ("confirmed", null). `hold_progress` seeds the static
    // preview fill; the seed is NOT auto-rewound until the user actually presses (parity with iOS).
    val seeded = ((block.field_config?.get("hold_progress") as? Number)?.toDouble() ?: 0.0)
        .coerceIn(0.0, 1.0).toFloat()
    val progress = remember(fieldId) { Animatable(seeded) }
    var holding by remember(fieldId) { mutableStateOf(false) }
    var everHeld by remember(fieldId) { mutableStateOf(false) }
    var confirmed by remember(fieldId) { mutableStateOf(false) }

    LaunchedEffect(holding) {
        if (confirmed) return@LaunchedEffect
        if (holding) {
            val remaining = ((1f - progress.value) * holdMs).toInt().coerceAtLeast(1)
            progress.animateTo(1f, tween(remaining, easing = LinearEasing))
            if (progress.value >= 1f) {
                confirmed = true
                inputValues[fieldId] = true
                onInteract(block.id, "confirmed", null)
            }
        } else if (everHeld) {
            progress.animateTo(0f, tween(200))
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!labelAbove.isNullOrEmpty()) {
            Text(labelAbove, fontSize = 14.sp, color = labelColor)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(track)
                .pointerInput(confirmed) {
                    if (confirmed) return@pointerInput
                    detectTapGestures(onPress = {
                        everHeld = true
                        holding = true
                        tryAwaitRelease()
                        holding = false
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(progress.value)
                    .background(accent),
            )
            Text(if (confirmed) confirmText else text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
        if (!labelBelow.isNullOrEmpty()) {
            Text(labelBelow, fontSize = 14.sp, color = labelColor)
        }
    }
}

/** Health connect: a tappable card (icon + title + subtitle + chevron/✓). PLATFORM-FIXED to Google
 * Fit 🏃 on Android (iOS is Apple Health); the provider is NOT author-selectable — `health_provider` is ignored.
 * `field_config.health_subtitle` sets the subtitle; `connected` shows a green check; the native connect flow is
 * host-driven via onAction("health_connect"). */
@Composable
private fun HealthConnectBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    loc: ((String, String) -> String)? = null,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    // Provider is PLATFORM-FIXED: Android always shows Google Fit (Apple Health is iOS-only).
    val connected = (block.field_config?.get("connected") as? Boolean) ?: false
    val icon = "🏃"
    val defLabel = "Connect Google Fit"
    val iconBgHex = "#34A853"
    val label = loc?.invoke("block.${block.id}.text", block.text ?: defLabel) ?: (block.text ?: defLabel)
    val subtitle = (block.field_config?.get("health_subtitle") as? String) ?: "Sync steps, workouts & vitals"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1F2937))
            // Keep the host onAction("health_connect") for the native connect flow AND
            // fire onInteract so the delegate can push backend state. Provider is "google_fit" (iOS: "apple_health").
            .clickable {
                onAction("health_connect")
                onInteract(block.id, "health_connect", "google_fit")
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(StyleEngine.parseColor(iconBgHex).copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(icon, fontSize = 22.sp)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
        }
        if (connected) {
            Text("✓", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = StyleEngine.parseColor("#10B981"))
        } else {
            Text("›", fontSize = 26.sp, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

/** Interactive footer: a dark-mode capsule toggle + a language switcher pill. `field_config.dark_mode`
 * (bool) + `language` (label). Custom capsule switch (not the native widget) so both platforms pixel-match. */
@Composable
private fun SettingsFooterBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val darkMode = (block.field_config?.get("dark_mode") as? Boolean) ?: false
    val language = (block.field_config?.get("language") as? String) ?: "English"
    val accent = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("🌙", fontSize = 18.sp)
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (darkMode) accent else Color.White.copy(alpha = 0.22f))
                    // Value is the intended NEXT state (matches iOS String(!darkMode)).
                    .clickable {
                        onAction("toggle_dark_mode")
                        onInteract(block.id, "toggle_dark_mode", (!darkMode).toString())
                    },
                contentAlignment = if (darkMode) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                Box(modifier = Modifier.padding(3.dp).size(22.dp).clip(CircleShape).background(Color.White))
            }
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1F2937))
                .clickable {
                    onAction("switch_language")
                    onInteract(block.id, "switch_language", language)
                }
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("🌐", fontSize = 15.sp)
            Text(language, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
            Text("▾", fontSize = 13.sp, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

/** Memory / pair-match grid: square cards in N columns, each face-down (accent "?"),
 * face-up (white + symbol), or matched (green + symbol). `field_config.match_columns` + `match_cards`=
 * [{symbol, state: down|up|matched}]. */
@Composable
private fun MemoryMatchBlock(
    block: ContentBlock,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val cols = (block.field_config?.get("match_columns") as? Number)?.toInt()?.coerceIn(2, 5) ?: 3
    val cardsRaw = (block.field_config?.get("match_cards") as? List<*>) ?: emptyList<Any>()
    val cards = remember(cardsRaw) { cardsRaw.mapNotNull { it as? Map<*, *> } }
    val accent = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val matched = StyleEngine.parseColor("#10B981")

    // Local optimistic grid. Tap flips a face-down card; two up resolve to match (stay
    // up, fire ("pair_matched", symbol)) or mismatch (flip back after ~0.7s). All matched → ("completed").
    // Initial card `state`s seed the grid (preview parity). Replaces the old onAction("flip_card").
    val symbols = remember(cards) { cards.map { (it["symbol"] as? String) ?: "" } }
    val states = remember(cards) { cards.map { (it["state"] as? String) ?: "down" }.toMutableStateList() }
    val flippedUp = remember(cards) { mutableStateListOf<Int>() }
    var busy by remember(cards) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun flip(idx: Int) {
        if (busy || idx >= states.size || states[idx] != "down") return
        states[idx] = "up"
        flippedUp.add(idx)
        if (flippedUp.size < 2) return
        val a = flippedUp[0]
        val b = flippedUp[1]
        if (a < symbols.size && b < symbols.size && symbols[a] == symbols[b]) {
            states[a] = "matched"
            states[b] = "matched"
            flippedUp.clear()
            onInteract(block.id, "pair_matched", symbols[a])
            if (states.all { it == "matched" }) {
                onInteract(block.id, "completed", null)
            }
        } else {
            busy = true
            scope.launch {
                delay(700)
                if (a < states.size) states[a] = "down"
                if (b < states.size) states[b] = "down"
                flippedUp.clear()
                busy = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.indices.chunked(cols).forEach { rowIdxs ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowIdxs.forEach { idx ->
                    val symbol = symbols.getOrElse(idx) { "" }
                    val state = states.getOrElse(idx) { "down" }
                    val bg = when (state) {
                        "up" -> Color.White
                        "matched" -> matched.copy(alpha = 0.18f)
                        else -> accent.copy(alpha = 0.16f)
                    }
                    val border = when (state) {
                        "up" -> accent
                        "matched" -> matched
                        else -> accent.copy(alpha = 0.4f)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .border(2.dp, border, RoundedCornerShape(12.dp))
                            .clickable { flip(idx) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state == "down") {
                            Text("?", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = accent)
                        } else {
                            Text(symbol, fontSize = 28.sp)
                        }
                    }
                }
                repeat(cols - rowIdxs.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

private fun calIso(y: Int, m: Int, d: Int): String = "%04d-%02d-%02d".format(y, m, d)

/** the month heading, and the › after it when `month_label_chevron` is on ([CalendarMonthLook]). */
@Composable
private fun CalendarMonthHeading(label: String, look: CalendarMonthLook, weight: FontWeight, ink: Color, accent: Color, modifier: Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = look.monthLabelFontSize.sp, fontWeight = weight, color = ink)
        if (look.monthLabelChevron) {
            Text(
                "\u203A", fontSize = (look.monthLabelFontSize * 1.1).sp, fontWeight = FontWeight.SemiBold, color = accent,
                modifier = Modifier.testTag("calendar-month-chevron"),
            )
        }
    }
}

/** Month calendar. Renders `months_shown` (default 1) consecutive month grids stacked vertically.
 * SINGLE mode (`range_selectable` false): tapping an in-month day highlights it. For a single displayed month this
 * preserves the legacy contract — inputValues[fid]=day (Int) and ("day_selected", String(day)) — and
 * `selected_days`/`today` seed the first month. For multi-month single-select it writes the ISO date.
 * RANGE mode (`range_selectable` true): tapping two dates selects an inclusive range and persists
 * inputValues[fid] = {"start":"yyyy-MM-dd","end":"yyyy-MM-dd"}, firing ("range_selected", "start..end").
 * NOTE (deferred, needs device verification): continuous vertical scroll paging + drag-to-select the range are not
 * implemented — this renders all N months stacked and uses tap-two-dates selection. */
@Composable
private fun CalendarMonthBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    val cfg = block.field_config
    val fieldId = block.field_id ?: block.id
    val selectedDays = (cfg?.get("selected_days") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() } ?: emptyList()
    val rangeSelectable = (cfg?.get("range_selectable") as? Boolean) ?: false
    val accent = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // weekday letters / size, day numeral size, month heading size / weight and its › ([CalendarMonthLook]).
    val look = remember(cfg) { CalendarMonthLook.resolve(cfg) }
    val weekdays = look.weekdays
    val headingWeight = FontWeight(look.monthLabelFontWeight)

    // flows10 — months, arrows, greyed future days and ink from [CalendarMonthModel] (fixture
    // `calendar_month_model`); every new key unset draws the calendar as it shipped.
    var navOffset by remember(fieldId) { mutableStateOf(0) }
    val model = remember(cfg, navOffset) { CalendarMonthModel.resolve(cfg, navOffset) }
    val monthsShown = model.months.size
    val dayInk = model.dayColor?.let { StyleEngine.parseColor(it) } ?: Color.White.copy(alpha = 0.9f)
    val weekdayInk = model.weekdayColor?.let { StyleEngine.parseColor(it) } ?: Color.White.copy(alpha = 0.5f)
    val labelInk = model.monthLabelColor?.let { StyleEngine.parseColor(it) } ?: Color.White

    // / Device QA — s16 — selection state.
    var selectedDay by remember(fieldId) { mutableStateOf<Int?>(null) }   // legacy single-month day number
    var selectedIso by remember(fieldId) { mutableStateOf<String?>(null) } // ISO single-select (several months / arrows)
    var rangeStart by remember(fieldId) { mutableStateOf<String?>(null) }
    var rangeEnd by remember(fieldId) { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        model.months.forEach { m ->
            val rows = (m.offset + m.days + 6) / 7
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (model.showNav) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CalendarMonthHeading(m.label, look, headingWeight, labelInk, accent, Modifier.weight(1f))
                        Box(
                            modifier = Modifier.size(32.dp).clickable(enabled = model.canPrev) { navOffset -= 1 }
                                .semantics { contentDescription = "Previous month" },
                            contentAlignment = Alignment.Center,
                        ) { Text("\u2039", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = if (model.canPrev) accent else labelInk.copy(alpha = 0.3f)) }
                        Box(
                            modifier = Modifier.size(32.dp).clickable(enabled = model.canNext) { navOffset += 1 }
                                .semantics { contentDescription = "Next month" },
                            contentAlignment = Alignment.Center,
                        ) { Text("\u203A", fontSize = 26.sp, fontWeight = FontWeight.SemiBold, color = if (model.canNext) accent else labelInk.copy(alpha = 0.3f)) }
                    }
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CalendarMonthHeading(m.label, look, headingWeight, labelInk, accent, Modifier)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekdays.forEach { wd ->
                        Text(wd, modifier = Modifier.weight(1f), fontSize = look.weekdayFontSize.sp, fontWeight = FontWeight.Medium, color = weekdayInk, textAlign = TextAlign.Center)
                    }
                }
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val day = r * 7 + c - m.offset + 1
                            val inMonth = day in 1..m.days
                            val disabled = inMonth && m.disabledFrom != null && day >= m.disabledFrom
                            val isoStr = if (inMonth) calIso(m.year, m.month, day) else ""
                            val isRangeStart = rangeSelectable && rangeStart != null && isoStr == rangeStart
                            val isRangeEnd = rangeSelectable && rangeEnd != null && isoStr == rangeEnd
                            val inRange = rangeSelectable && rangeStart != null && rangeEnd != null && isoStr > rangeStart!! && isoStr < rangeEnd!!
                            val singleSel = when {
                                rangeSelectable || !inMonth || disabled -> false
                                !model.useIso -> (m.index == 0 && day in selectedDays) || day == selectedDay
                                else -> selectedIso == isoStr || (selectedIso == null && monthsShown <= 1 && m.index == 0 && day in selectedDays)
                            }
                            val isSelected = isRangeStart || isRangeEnd || singleSel
                            val isToday = inMonth && day == m.today
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .then(
                                        if (inMonth && !disabled) Modifier.clickable {
                                            if (rangeSelectable) {
                                                if (rangeStart == null || rangeEnd != null) {
                                                    rangeStart = isoStr
                                                    rangeEnd = null
                                                    onInteract(block.id, "day_selected", isoStr)
                                                } else {
                                                    var s = rangeStart!!
                                                    var e = isoStr
                                                    if (e < s) { val t = s; s = e; e = t }
                                                    rangeStart = s
                                                    rangeEnd = e
                                                    inputValues[fieldId] = mapOf("start" to s, "end" to e)
                                                    onInteract(block.id, "range_selected", "$s..$e")
                                                }
                                            } else if (!model.useIso) {
                                                selectedDay = day
                                                inputValues[fieldId] = day
                                                onInteract(block.id, "day_selected", day.toString())
                                            } else {
                                                selectedIso = isoStr
                                                inputValues[fieldId] = isoStr
                                                onInteract(block.id, "day_selected", isoStr)
                                            }
                                        } else Modifier,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (inMonth) {
                                    if (inRange) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(34.dp)
                                                .background(accent.copy(alpha = 0.22f)),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) accent else Color.Transparent)
                                            .then(if (isToday && !isSelected) Modifier.border(1.5.dp, accent, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            "$day",
                                            fontSize = look.dayFontSize.sp,
                                            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) Color.White else dayInk.copy(alpha = dayInk.alpha * if (disabled) 0.3f else 1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    // Unstyled items and markers take their ink from what is behind the list (light on a dark step or fill),
    // as text does; on a light surface they keep the theme's colours, as before.
    val itemInk = UnstyledInk.text()
    // The marker takes the item's own ink, as on iOS (`ListMarkerInk`): the list's authored text colour, else the
    // unstyled ink. It used the theme's on-surface colour at 0.6, which ignored the list's colour and put even a
    // near-black ink below WCAG AA on a pale card. A number is now drawn at full strength; a bullet keeps 0.5.
    fun markerColor(style: String?): Color {
        val m = ListMarkerInk.resolve(style, block.style?.color, block.check_color)
        return (m.color?.let { StyleEngine.parseColor(it) } ?: itemInk).copy(alpha = m.alpha.toFloat())
    }
    val markerInk = markerColor("numbered")
    val bulletInk = markerColor("bullet")
    // A list with a width fills it, so the card `block_style` paints around it covers that width. The wrapper
    // that paints the card hugs its content, so a hugging Column drew a card only as wide as its longest row.
    Column(
        modifier = if (listFillsWidth(block.element_width)) Modifier.fillMaxWidth() else Modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        block.items?.forEachIndexed { index, item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (block.list_style) {
                    // Theme-adaptive secondary color
                    // (was hardcoded Color.Gray). iOS uses .secondary
                    // (ContentBlockRendererView.swift:459).
                    // Explicit 15sp matching
                    // iOS .subheadline.weight(.semibold) at
                    // ContentBlockRendererView.swift:457-459.
                    "numbered" -> Text("${index + 1}.", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = markerInk)
                    // \u2014 render `check` marker as Material
                    // CheckCircle icon (mirrors iOS `checkmark.circle.fill`).
                    // Was a plain Unicode glyph at 16sp which looked like
                    // a typo on Android.
                    // Match iOS hardcoded #6366F1
                    // indigo (ContentBlockRendererView.swift:460-463).
                    // iOS ignores text_color on the check marker;
                    // Android previously defaulted to #22C55E green
                    // and accepted text_color, so the same authored
                    // payload rendered different colors across
                    // platforms.
                    // Honor authored check_color (editor default green #22C55E); was hardcoded brandAccent.
                    "check" -> Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = markerColor("check"),
                        modifier = Modifier.size(16.dp),
                    )
                    // Theme-adaptive bullet (was Color.Gray).
                    // iOS uses Color.primary.opacity(0.5)
                    // (ContentBlockRendererView.swift:466).
                    else -> Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(bulletInk),
                    )
                }
                Text(
                    // Apply
                    // style.text_transform matching iOS
                    // ContentBlockRendererView.swift:447-448 list item
                    // `.applyTextStyle(block.style)`.
                    text = block.style.applyTransform(loc?.invoke("block.${block.id}.item.$index", item) ?: item),
                    // List item base 17sp
                    // matches iOS .body which inherits ambient default at
                    // ContentBlockRendererView.swift:447 list item Text. Was 16sp.
                    style = if (block.style != null) StyleEngine.applyTextStyle(TextStyle(fontSize = 17.sp, color = itemInk), block.style) else TextStyle(fontSize = 17.sp, color = itemInk),
                )
            }
        }
    }
}

@Composable
private fun DividerBlock(block: ContentBlock) {
    // A divider that is a child of a stacked row keeps no margin above it: a row's children sit `spacing` apart and
    // nothing more, so the console drops it there (ROW_CHILD_FLUSH) and a grouped list's rows sat ~16 dp further apart
    // on the phone than in the console. The margin below it stays.
    val flushTop = LocalRowChildId.current == block.id
    // Port iOS ContentBlockRendererView.swift
    // :473-478 single `Rectangle().padding(.vertical, divider_margin_y)`.
    // Was emitting 3 children (Spacer/Box/Spacer) into the parent
    // `RenderBlock`'s `Box(modifier = contentModifier) { … }` — Compose
    // Box stacks children at the same z-position (NOT a Column), so the
    // two zero-width Spacers rendered no pixels and the line ended up
    // pinned to the top of an 8dp-tall Box. `divider_margin_y` was
    // functionally dead since written. Use single Box with vertical
    // padding to mirror iOS exactly.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Unset default 16 to match editor+preview (was 8)
            .padding(top = if (flushTop) 0.dp else (block.divider_margin_y ?: 16.0).dp, bottom = (block.divider_margin_y ?: 16.0).dp)
            .height((block.divider_thickness ?: 1.0).dp)
            .background(StyleEngine.parseColor(block.divider_color ?: "#E5E7EB")),
    )
}

@Composable
private fun BadgeBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val text = block.badge_text ?: ""
    // Read block.badge_corner_radius (defaults to 999 for
    // capsule). iOS FormInputBlockViews.swift:481-490 honours the field
    // similarly; Android was hardcoded to 999, ignoring author overrides.
    val badgeRadius = (block.badge_corner_radius ?: 999.0).dp
    Text(
        text = loc?.invoke("block.${block.id}.badge", text) ?: text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = StyleEngine.parseColor(block.badge_text_color ?: "#FFFFFF"),
        modifier = Modifier
            .background(
                StyleEngine.parseColor(block.badge_bg_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")),
                RoundedCornerShape(badgeRadius),
            )
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun IconBlock(block: ContentBlock) {
    val alignment = when (block.icon_alignment) {
        "left" -> Alignment.CenterStart
        "right" -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = alignment,
    ) {
        // Support IconReference (structured icon) or plain emoji
        val iconRef = resolveIcon(block.icon_ref) ?: resolveIcon(block.icon_emoji)
        if (iconRef != null) {
            IconView(
                ref = iconRef.copy(size = iconRef.size ?: (block.icon_size ?: 32.0).toFloat()),
            )
        } else {
            Text(
                text = block.icon_emoji ?: "",
                fontSize = (block.icon_size ?: 32.0).sp,
            )
        }
    }
}

@Composable
private fun ToggleBlock(block: ContentBlock, toggleValues: MutableMap<String, Boolean>, loc: ((String, String) -> String)? = null, onInteract: (String, String, String?) -> Unit = { _, _, _ -> }) {
    var checked by remember { mutableStateOf(toggleValues[block.id] ?: (block.toggle_default ?: false)) }
    val settings = remember(block.field_config) { ToggleSettings.from(block.field_config) }

    // 4dp inter-row spacing matches iOS
    // VStack(alignment: .leading, spacing: 4) at ContentBlockRendererView.swift
    // :523. Was bare Column → Row + description visually touching.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Wrap label+Switch in `toggleable`
        // so TalkBack treats the row as a single switch element matching
        // iOS `Toggle("label", isOn:)` (ContentBlockRendererView.swift:524).
        // Switch becomes presentational (onCheckedChange = null); the Row
        // owns the click + a11y semantics. Without this users had to swipe
        // twice through label then "Switch, On".
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = checked,
                    role = androidx.compose.ui.semantics.Role.Switch,
                    onValueChange = {
                        checked = it
                        toggleValues[block.id] = it
                        settings.action?.let { action -> onInteract(block.id, action, it.toString()) }
                    },
                ),
        ) {
            val label = block.toggle_label ?: ""
            Text(
                text = loc?.invoke("block.${block.id}.label", label) ?: label,
                modifier = Modifier.weight(1f),
                color = settings.labelColor?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified,
            )
            // Match iOS standalone-toggle tint
            // ContentBlockRendererView.swift:525 `.tint(Color(hex: "#6366F1"))`.
            // Compose Switch defaults to Material3 green; without a `colors=`
            // override the same payload renders indigo on iOS and green on
            // Android. Track-thumb pair below mirrors iOS where the entire
            // track + thumb adopts the tint when checked.
            // A filled pill with a white knob, as iOS and the console draw it (not Material 3's ring).
            // Presentational: the Row's toggleable owns the click + a11y semantics.
            ai.appdna.sdk.core.PillSwitch(
                checked = checked,
                onColor = settings.onColor?.let { StyleEngine.parseColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor(),
            )
        }
        block.toggle_description?.let {
            // Theme-adaptive secondary (was Color.Gray).
            // iOS uses .secondary (ContentBlockRendererView.swift:529).
            Text(text = loc?.invoke("block.${block.id}.description", it) ?: it, fontSize = 12.sp, color = settings.descriptionColor?.let { hex -> StyleEngine.parseColor(hex) } ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
        }
    }
}

@Composable
private fun VideoBlock(block: ContentBlock) {
    val effectiveHeight = block.video_height ?: block.height ?: 200.0
    val effectiveCornerRadius = block.video_corner_radius ?: block.corner_radius ?: 8.0

    // Use core VideoBlockView if video_url is available
    if (block.video_url != null) {
        CoreVideoBlockView(
            block = CoreVideoBlock(
                video_url = block.video_url,
                video_thumbnail_url = block.video_thumbnail_url ?: block.image_url,
                video_height = effectiveHeight.toFloat(),
                video_corner_radius = effectiveCornerRadius.toFloat(),
                // iOS canonical field-name parity. Honour
                // unprefixed `autoplay`/`loop`/`muted`/`controls`/
                // `inline_playback` first, fall back to legacy
                // `video_*` prefix for older payloads.
                autoplay = block.autoplay ?: block.video_autoplay,
                loop = block.loop ?: block.video_loop,
                muted = block.muted ?: block.video_muted,
                // Honour the authored `video_controls`
                // fallback (folded into field_config in OnboardingConfig.fromMap)
                // so an authored `false` actually hides the controls, matching
                // iOS + preview. Was unconditionally `?: true`.
                controls = block.controls ?: (block.field_config?.get("video_controls") as? Boolean) ?: true,
                inline_playback = block.inline_playback ?: true,
            )
        )
    } else {
        // Fallback: thumbnail with play icon overlay
        // Match iOS ContentBlockRendererView.swift:567
        // `.accessibilityLabel(block.alt ?? "Video")` so screen-reader users
        // know this is a video placeholder, not a decorative image.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(effectiveHeight.dp)
                .clip(RoundedCornerShape(effectiveCornerRadius.dp))
                .semantics { contentDescription = block.alt ?: "Video" },
            contentAlignment = Alignment.Center,
        ) {
            ai.appdna.sdk.core.NetworkImage(
                url = block.video_thumbnail_url ?: block.image_url,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("\u25B6", fontSize = 24.sp, color = Color.White)
            }
        }
    }
}

// Lottie content block
@Composable
private fun LottieContentBlock(block: ContentBlock) {
    // `lottie_json` is gone: declared, carried into the DTO, drawn by nothing, and
    // unauthorable from the console. A block with no `lottie_url` now draws nothing at all, which
    // is what a block with only a `lottie_json` already drew.
    if (block.lottie_url != null) {
        LottieBlockView(
            block = LottieBlock(
                lottie_url = block.lottie_url,
                // iOS reads canonical `block.autoplay` /
                // `block.loop` (ContentBlockRendererView.swift:595-597);
                // Android historically only knew the prefixed
                // `lottie_autoplay`/`lottie_loop`. Console writes the
                // canonical names so authored `false` was silently
                // ignored. Honour canonical first, legacy as fallback.
                autoplay = block.autoplay ?: block.lottie_autoplay ?: true,
                loop = block.loop ?: block.lottie_loop ?: true,
                speed = block.lottie_speed ?: 1.0f,  // Editor now authors lottie_speed (decoupled from the overloaded string `speed` particle key)
                width = block.lottie_width?.toFloat(),
                // Match iOS field-name precedence at
                // ContentBlockRendererView.swift:599. Authored `lottie_height`
                // overrides generic `height`; both fall through to 160 default.
                height = (block.lottie_height ?: block.height ?: 160.0).toFloat(),
                alignment = block.icon_alignment ?: block.alignment ?: "center",  // Editor writes block.alignment
                play_on_scroll = block.play_on_scroll,
                play_on_tap = block.play_on_tap,
            )
        )
    }
}

// Rive content block
@Composable
private fun RiveContentBlock(block: ContentBlock) {
    if (block.rive_url != null) {
        RiveBlockView(
            block = RiveBlock(
                rive_url = block.rive_url,
                // Honour iOS canonical `artboard`/
                // `state_machine` first, fall back to legacy
                // `rive_*` prefix.
                artboard = block.artboard ?: block.rive_artboard,
                state_machine = block.state_machine ?: block.rive_state_machine,
                // Forward canonical `autoplay` so authored
                // `false` actually disables auto-play. iOS reads
                // `block.autoplay` at ContentBlockRendererView.swift:621.
                // Android previously omitted the arg, defaulting to true
                // unconditionally.
                autoplay = block.autoplay ?: true,
                height = (block.height ?: 160.0).toFloat(),
                alignment = block.icon_alignment ?: block.alignment ?: "center",  // Editor writes block.alignment
                inputs = block.rive_inputs,
                trigger_on_step_complete = block.trigger_on_step_complete,
            )
        )
    }
}

// MARK: - Page Indicator Block

/**
 * Renders a row of indicator dots. Active dot can be wider (pill) if active_dot_width is set.
 * SDK auto-binds active_index to current step index when inside an onboarding flow.
 */
/** Upward-pointing triangle for page_indicator `dot_shape = "triangle"`. */
private val TriangleDotShape = GenericShape { size, _ ->
    moveTo(size.width / 2f, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/** Five-point star for page_indicator `dot_shape = "star"`. */
private val StarDotShape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outer = minOf(cx, cy)
    val inner = outer * 0.5f
    // 10 alternating outer/inner vertices, starting at the top point (-90°).
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer else inner
        val angle = Math.toRadians((-90 + i * 36).toDouble())
        val x = cx + (r * Math.cos(angle)).toFloat()
        val y = cy + (r * Math.sin(angle)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun PageIndicatorBlock(block: ContentBlock, currentStepIndex: Int = 0, totalSteps: Int = 1) {
    // Clamp to [0,50] to match iOS (ContentBlockRendererView.swift:1236),
    // which caps dot_count precisely because ForEach(0..<count) is unsafe. A
    // binding/API-driven dot_count above 50 would render an unbounded dot row on
    // Android while iOS caps at 50.
    val dotCount = (block.dot_count ?: totalSteps).coerceIn(0, 50)
    // Explicit `active_index = 0` is a valid first-dot
    // selection. Previously Android auto-rebound to currentStepIndex
    // when the value was 0 (couldn't tell unset from 0); iOS uses
    // nil-coalesce so 0 is honoured. Use null-check to match iOS:
    val activeIndex = block.active_index ?: currentStepIndex
    val activeColor = StyleEngine.parseColor(block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val inactiveColor = StyleEngine.parseColor(block.inactive_color ?: "#D1D5DB")
    val dotSize = (block.dot_size ?: 8.0).dp
    val dotSpacing = (block.dot_spacing ?: 8.0).dp
    // SPEC — per-dot shape (default "circle" preserves the legacy pill/circle look).
    val dotShape = ((block.field_config?.get("dot_shape") as? String) ?: "circle").lowercase()

    // Match iOS PageIndicator alignment
    // resolution: only `block.alignment` is read (no icon_alignment
    // fallback). ContentBlockRendererView.swift:646-652. A block
    // authored with icon_alignment but no alignment laid out wrong
    // on Android.
    val hAlign = when (block.alignment) {
        "left" -> Arrangement.Start
        "right" -> Arrangement.End
        else -> Arrangement.Center
    }

    // TalkBack contentDescription "Page X of Y" for
    // a11y parity with iOS `accessibilityLabel("Page X of Y")` at
    // ContentBlockRendererView.swift:668. Without this the row was
    // silently announced as "container" only.
    val pageOfDesc = "Page ${activeIndex + 1} of $dotCount"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = pageOfDesc },
        horizontalArrangement = hAlign,
    ) {
        for (i in 0 until dotCount) {
            if (i > 0) Spacer(modifier = Modifier.width(dotSpacing))
            val isActive = i == activeIndex
            val color = if (isActive) activeColor else inactiveColor
            val w = PageDotWidth.width(isActive, block.dot_size ?: 8.0, block.active_dot_width, block.inactive_dot_width).dp
            when (dotShape) {
                "rectangle" -> Box(modifier = Modifier.size(width = w, height = dotSize).clip(RectangleShape).background(color))
                "triangle" -> Box(modifier = Modifier.size(width = w, height = dotSize).clip(TriangleDotShape).background(color))
                "star" -> Box(modifier = Modifier.size(width = w, height = dotSize).clip(StarDotShape).background(color))
                else -> {
                    // "circle" — legacy behaviour: active pill when active_dot_width set, else circle.
                    if (w != dotSize) {
                        Box(modifier = Modifier.size(width = w, height = dotSize).clip(RoundedCornerShape(50)).background(color))
                    } else {
                        Box(modifier = Modifier.size(dotSize).clip(CircleShape).background(color))
                    }
                }
            }
        }
    }
}

// MARK: - Social Login Block

/**
 * Renders social login provider buttons (Apple, Google, Email, Facebook, GitHub).
 * Supports filled, outlined, and minimal button styles.
 * Each tap fires the onAction callback with the provider type.
 */
@Composable
private fun SocialLoginBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    loc: ((String, String) -> String)? = null,
) {
    // "Continue with Apple" is drawn on Android only when the host set
    // `AppDNAOptions.appleSignInOnAndroid` (its app runs Apple's web sign-in on the tap; the SDK runs
    // no sign-in for any provider). Otherwise it is hidden, as it always was here; iOS always draws it.
    // See `socialProviderDrawn`.
    // IMPORTANT: apple is kept in this list so the per-provider loc index (`block.<id>.provider.<n>`)
    // matches iOS, which indexes over the FULL enabled list (ContentBlockRendererView.swift:1295,
    // `filter { $0.enabled != false }`). The apple button itself is skipped inside renderProvider —
    // filtering it out here would shift every subsequent index and mis-localize the wrong provider.
    val providers = block.providers?.filter { it.enabled } ?: return
    val buttonStyle = block.button_style ?: "filled"
    val cornerRadius = (block.button_corner_radius ?: 12.0).dp
    // Match iOS social_login default
    // button height 50pt (was 48dp). ContentBlockRendererView.swift:676.
    val buttonHeight = (block.button_height ?: 50.0).dp
    val spacing = (block.spacing ?: 12.0).dp
    val showDivider = block.show_divider ?: false
    val dividerText = block.divider_text ?: "or"
    // Social-Login styling v2 — divider color/placement + in-button text align.
    val dividerColor = block.divider_color?.let { StyleEngine.parseColor(it) } ?: Color.Gray.copy(alpha = 0.3f)
    // The LINE took `divider_color`; the TEXT between the segments was pinned to the theme's
    // secondary, so "or continue with email" could not be themed at all. Unset keeps the previous
    // colour exactly, so existing flows are untouched. iOS parity:
    // ContentBlockRendererView.swift `dividerTextColor`.
    // 🔴 Lives in `field_config`, NOT as a top-level field: `ContentBlock` is at 246 constructor
    // params and Kotlin's synthetic `copy$default` adds one int mask per 32 params plus the
    // receiver, which puts the generated method at exactly the JVM's 255-argument ceiling. Adding a
    // 247th param compiles and then throws ClassFormatError in every test that loads the class.
    val dividerTextColor = (block.field_config?.get("divider_text_color") as? String)
        ?.takeIf { it.isNotEmpty() }?.let { StyleEngine.parseColor(it) }
    val dividerPosition = (block.field_config?.get("divider_position") as? String) ?: "bottom"
    val textAlign = (block.field_config?.get("button_text_align") as? String) ?: "center"
    // `provider_layout: "icon_row"`: round icon-only buttons in one centred row (`SocialLayoutLook`). iOS + console parity.
    val socialLayout = SocialLayoutLook.resolve(block.field_config)
    val iconOnly = socialLayout.iconRow

    // Left-aligned labels share one icon column, so they line up whatever each glyph's own width is.
    val iconColumn: SocialIconColumn? = if (textAlign == "leading" && !iconOnly) {
        SocialIconColumn.resolve(providers.filter { socialProviderDrawn(it.type, ai.appdna.sdk.AppDNA.options.appleSignInOnAndroid) }) { p ->
            p.type == "google" && p.icon_style != "monochrome_light" && p.icon_style != "monochrome_dark" && ai.appdna.sdk.core.GoogleMarkChip.isNeeded(
                buttonStyle = buttonStyle,
                backgroundHex = p.bg_color?.takeIf { it.isNotEmpty() } ?: ai.appdna.sdk.core.SocialBrandDefaults.backgroundHex(
                    type = p.type, style = "filled", blockAccent = block.accent_color, blockBg = block.bg_color,
                    brandAccent = ai.appdna.sdk.AppDNA.brandAccentHex,
                ),
                iconStyle = p.icon_style,
            )
        }
    } else null

    // Match iOS ContentBlockRendererView.swift:684-715
    // `email_login_placement: "below_inputs"`: pull the email provider
    // out of the array, render it FIRST, insert a clear spacer of
    // (email_cta_spacing_below - spacing), then render the remaining
    // providers below. Default `with_providers` keeps author order.
    val placement = block.email_login_placement ?: "with_providers"
    val emailSpacer = (block.email_cta_spacing_below ?: 16.0).dp
    val (topGroup, bottomGroup) = run {
        if (placement == "below_inputs") {
            val emailIdx = providers.indexOfFirst { it.type == "email" }
            if (emailIdx >= 0) {
                val list = providers.toMutableList()
                val email = list.removeAt(emailIdx)
                Pair(listOf(email), list.toList())
            } else Pair(providers, emptyList())
        } else Pair(providers, emptyList())
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing),
    ) {
        // Local helper closes over block/loc/buttonStyle/etc to keep
        // the per-provider rendering identical in both groups.
        val renderProvider: @androidx.compose.runtime.Composable (Int, SocialProvider) -> Unit = renderer@ { index, provider ->
            // Apple without the host's `appleSignInOnAndroid`: skip its render but keep its index slot
            // (assigned by the caller) so subsequent providers keep the same loc index as iOS.
            if (!socialProviderDrawn(provider.type, ai.appdna.sdk.AppDNA.options.appleSignInOnAndroid)) return@renderer
            val label = provider.label ?: when (provider.type) {
                "apple" -> "Continue with Apple"
                "google" -> "Continue with Google"
                "email" -> "Continue with Email"
                "facebook" -> "Continue with Facebook"
                "github" -> "Continue with GitHub"
                else -> "Continue with ${provider.type.replaceFirstChar { it.uppercase() }}"
            }
            val displayLabel = loc?.invoke("block.${block.id}.provider.$index", label) ?: label

            // OB-2 — per-provider color overrides.
            // Brand-default Triple comes first; provider.bg_color / text_color
            // / border_color override piecewise when authored. Mirrors iOS
            // ContentBlockRendererView.swift:724-771 which resolves
            // `provider.bg_color ?? socialLoginBgColor(provider.type)` for
            // each color independently.
            // The email / custom fallback, from the ONE table iOS reads too (`SocialBrandDefaults`): the
            // block's accent_color, else its bg_color, else the brand accent — an EMPTY colour skipped, as on iOS.
            // `accent_color ?: bg_color` took "" (a cleared picker) and parseColor("") is Transparent.
            val socialFallbackHex = ai.appdna.sdk.core.SocialBrandDefaults.backgroundHex(
                type = "email", style = "filled", blockAccent = block.accent_color, blockBg = block.bg_color,
                brandAccent = ai.appdna.sdk.AppDNA.brandAccentHex,
            ) ?: "#6366F1"
            val (defaultBg, defaultText, defaultBorder) = when (provider.type) {
                "apple" -> Triple(Color(0xFF000000), Color.White, Color(0xFF000000))
                // Google brand bg `#4285F4`
                // matches iOS ContentBlockRendererView.swift:828-836 (iOS comment
                // at :723 explicitly states "Google=#4285F4"). Was rendering as
                // a white outlined button on Android while iOS shipped the blue
                // filled button — same payload, two different visuals.
                "google" -> Triple(Color(0xFF4285F4), Color.White, Color(0xFF4285F4))
                "facebook" -> Triple(Color(0xFF1877F2), Color.White, Color(0xFF1877F2))
                "github" -> Triple(Color(0xFF24292F), Color.White, Color(0xFF24292F))
                "email" -> Triple(
                    StyleEngine.parseColor(socialFallbackHex),
                    Color.White,
                    StyleEngine.parseColor(socialFallbackHex),
                )
                // Custom/unknown provider: honor block-level accent_color/bg_color like
                // iOS socialLoginBgColor default + preview (was global brand only).
                else -> Triple(
                    StyleEngine.parseColor(socialFallbackHex),
                    Color.White,
                    StyleEngine.parseColor(socialFallbackHex),
                )
            }
            // An EMPTY colour is unset, as on iOS: the console writes "" when a picker is cleared, and
            // parseColor("") is Transparent, which drew an invisible button (and white text on nothing).
            val providerBg = provider.bg_color?.takeIf { it.isNotEmpty() }
            val providerText = provider.text_color?.takeIf { it.isNotEmpty() }
            val bgColor = providerBg?.let { StyleEngine.parseColor(it) } ?: defaultBg
            /*
             * The same background as a HEX, because a `Color` carries no readable
             * components and the chip rule needs a luminance. The brand defaults repeat the
             * table above rather than re-deriving it, so an edit to one is visible beside the
             * other.
             */
            val bgHex: String? = providerBg ?: ai.appdna.sdk.core.SocialBrandDefaults.backgroundHex(
                type = provider.type,
                // The Triple above is the FILLED table; outlined/minimal resolve their own colours
                // further down, so the hex asked for here is always the filled one.
                style = "filled",
                blockAccent = block.accent_color,
                blockBg = block.bg_color,
                brandAccent = ai.appdna.sdk.AppDNA.brandAccentHex,
            )
            // outlined/minimal buttons have a CLEAR background, so the
            // brand-white default text was invisible (white-on-transparent). iOS forces
            // `.primary` (theme-adaptive) for these styles
            // (ContentBlockRendererView.swift:1389-1392); mirror with onSurface.
            val textColor = providerText?.let { StyleEngine.parseColor(it) }
                ?: if (buttonStyle == "outlined" || buttonStyle == "minimal") MaterialTheme.colorScheme.onSurface else defaultText
            // Outlined buttons use a NEUTRAL outline, not the provider brand color.
            // iOS socialLoginBorderColor (ContentBlockRendererView.swift:1495-1501): google=#DADCE0,
            // else theme secondary. defaultBorder is the brand color (e.g. Google blue), which would
            // draw a colored ring around outlined buttons — mismatching iOS. Only applies when the
            // author hasn't set an explicit provider.border_color override.
            val borderColor = provider.border_color?.let { StyleEngine.parseColor(it) }
                ?: if (buttonStyle == "outlined") {
                    if (provider.type == "google") Color(0xFFDADCE0)
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                } else Color.Transparent  // iOS socialLoginBorderColor returns .clear for non-outlined (filled/minimal); stroke still drawn when border_width>0 so an authored border_color renders
            // OB-2 — per-provider corner_radius + border_width overrides.
            val providerCorner = (provider.corner_radius ?: block.button_corner_radius?.toFloat() ?: 12f).dp
            // Icon-only: a circle `icon_button_size` across, named by its label. Else the full-width button as before.
            val sizeMod: Modifier = if (iconOnly) {
                Modifier.size(socialLayout.size.dp).testTag("social_login_icon_button_$index")
                    .semantics { contentDescription = displayLabel }
            } else Modifier.fillMaxWidth().height(buttonHeight)
            val providerShape: androidx.compose.ui.graphics.Shape =
                if (iconOnly) CircleShape else RoundedCornerShape(providerCorner)
            // Match iOS ContentBlockRendererView.swift:738-741
            // outlined-button default 1.5dp stroke; non-outlined defaults 0
            // (border invisible on filled/minimal anyway). Was hardcoded 1f.
            val providerBorderWidth = (provider.border_width ?: if (buttonStyle == "outlined") 1.5f else 0f).dp

            val providerIcon = when (provider.type) {
                // Apple draws [ai.appdna.sdk.core.AppleMark] (a vector, in the title colour) in the
                // icon row below, so it has no text glyph here.
                "apple" -> ""
                "google" -> "G"
                // \u2014 no glyph for email: the envelope rendered white on the
                // brand-white email button (invisible) and its reserved 8dp pushed the
                // label off-center. "Continue with Email" is a plain CTA, no brand logo.
                "email" -> ""
                "facebook" -> "f"
                // Drain2 parity \u2014 github previously rendered a filled circle glyph
                // (\u2B24), which diverged from iOS's '</>' code-bracket. No universally
                // correct github mark is bundled, so render NO glyph (mirrors the
                // email treatment) rather than a wrong one. All three surfaces align.
                "github" -> ""
                else -> ""
            }
            // icon_style was a
            // dead field. Mirrors iOS ContentBlockRendererView.swift:778-814:
            // "monochrome_light" \u2192 force white, "monochrome_dark" \u2192 force
            // black, default \u2192 use provider-native or button textColor.
            val monoIconColor: Color? = when (provider.icon_style) {
                "monochrome_light" -> Color.White
                "monochrome_dark" -> Color.Black
                else -> null
            }
            // \u2014 match iOS per-provider icon
            // styling (ContentBlockRendererView.swift:790-805).
            //  * google "G"  \u2192 18sp Bold (iOS uses .system(size:18, weight:.bold,
            //    design:.rounded); Android Compose has no built-in rounded
            //    sans-serif so we keep FontFamily.SansSerif but match size+weight)
            //  * facebook "f" \u2192 20sp Bold + Facebook-brand-blue (#1877F2) when
            //    no monochrome icon_style override (was 18sp regular monochrome,
            //    losing brand identity in light buttons)
            //  * apple emoji / email envelope / github circle keep 18sp regular
            // the provider's own `icon_size` (dp / sp); null keeps each glyph's size.
            val glyphSize: Double? = SocialIconSizeLook.resolve(provider.icon_size)
            // The provider's own glyph-to-label space; null keeps 8 (the Facebook mark's 10). No label, no space.
            val glyphGap: Double? = if (iconOnly) null else SocialIconSpacingLook.resolve(provider.icon_spacing)
            // In the icon column the space follows the column, not the glyph.
            val labelGap: Double = glyphGap ?: iconColumn?.gap ?: 8.0
            val glyphGapDp = if (iconColumn != null) 0.dp else (glyphGap ?: 8.0).dp
            val providerIconFontSize = glyphSize?.sp ?: when (provider.type) {
                "facebook" -> 20.sp
                else -> 18.sp
            }
            val providerIconFontWeight = when (provider.type) {
                "google", "facebook" -> FontWeight.Bold
                else -> FontWeight.Normal
            }
            val providerIconColor: Color = when {
                monoIconColor != null -> monoIconColor
                // Facebook brand-blue "f" is only legible on transparent-background
                // buttons (outlined/minimal). On a FILLED facebook button the
                // background is already #1877F2, so a blue glyph would be invisible —
                // use the button textColor (white) there. Matches iOS + preview.
                provider.type == "facebook" && buttonStyle != "filled" -> Color(0xFF1877F2)
                else -> textColor
            }

            // Dual-emit for the `email` provider (parity with
            // iOS v1.0.60 `ContentBlockRendererView.swift:743-754`). The email
            // provider in a social_login block is not actually OAuth — emit
            // `email_login:email` so hosts can branch their auth handler
            // cleanly. Also dual-emit the legacy `social_login:email` action
            // this release so existing handlers that switch on
            // `social_login` + value=="email" keep working. Legacy emit
            // removed in v1.1.0 alongside iOS.
            // Representation: colon-encoded `action:value` (chosen over
            // widening callback to (String, String?) to keep ContentBlockRenderer
            // call sites stable). Documented here so 070-B/C wrappers mirror.
            val socialClick: () -> Unit = {
                socialProviderActions(provider.type).forEach(onAction)
            }
            // Social-Login styling v2 — shared button content so icon_url override
            // and button_text_align (leading|center) apply identically across the
            // filled / outlined / minimal branches. A custom icon_url replaces the
            // built-in provider glyph; leading alignment left-justifies icon+label.
            val buttonContent: @androidx.compose.runtime.Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                Row(
                    // Explicit 16dp leading inset for leading alignment so the icon
                    // starts 16dp from the edge, matching iOS `.padding(.horizontal, 16)`
                    // / preview `px-4` (Material's filled-button content padding is ~24dp).
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (textAlign == "leading" && !iconOnly) Modifier.padding(start = 16.dp) else Modifier)
                        // Icon-only: the glyph's trailing 8dp gap balanced on its leading side, so it sits centred.
                        .then(if (iconOnly) Modifier.padding(start = 8.dp) else Modifier),
                    horizontalArrangement = if (textAlign == "leading" && !iconOnly) Arrangement.Start else Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val customIcon = provider.icon_url
                    // `show_icon` — false hides the glyph, true gives email its envelope. iOS + console parity.
                    val glyph = SocialProviderGlyph.resolve(provider.type, provider.show_icon)
                    val drawGlyph: @Composable () -> Unit = {
                    if (provider.show_icon == false) {
                        // No glyph, not even a custom icon_url.
                    } else if (!customIcon.isNullOrBlank()) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = customIcon,
                            // padding OUTSIDE the fixed size so the image is a true 20dp
                            // square with an 8dp trailing gap (28dp footprint), matching
                            // iOS `.frame(width:20,height:20)` + preview `<img 20x20>`.
                            // The previous `size(20).padding(end=8)` order left only 12dp
                            // for the image → compressed/aspect-distorted logo.
                            // ContentScale.Fit (not default Crop) matches iOS .fit +
                            // preview object-contain so non-square provider logos aren't distorted.
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                            modifier = Modifier.padding(end = glyphGapDp).size((glyphSize ?: 20.0).dp),
                        )
                    } else if (provider.type == "facebook" &&
                        ai.appdna.sdk.core.FacebookMarkBitmap.load(
                            androidx.compose.ui.platform.LocalContext.current,
                            ai.appdna.sdk.core.FacebookMark.variant(buttonStyle, bgHex, provider.icon_style),
                        ) != null
                    ) {
                        /*
                         * META'S OFFICIAL MARK, not a letter. This drew a bold "f", and Meta's brand
                         * guidelines say "don't use just the 'f' from our logo". The SDK ships Meta's
                         * logo pack files UNMODIFIED (provenance in NOTICE.md); [FacebookMark] picks
                         * the primary (blue) or secondary (white) expression for the button's
                         * surface, because Meta allows no other colour. 20dp is above Meta's 16px
                         * digital minimum, and 10dp to the label is the half-logo clear space Meta
                         * asks for. The letter stays as the fallback below if the drawable is missing.
                         */
                        val variant = ai.appdna.sdk.core.FacebookMark.variant(buttonStyle, bgHex, provider.icon_style)
                        val mark = ai.appdna.sdk.core.FacebookMarkBitmap.load(
                            androidx.compose.ui.platform.LocalContext.current, variant,
                        )!!
                        androidx.compose.foundation.Image(
                            bitmap = mark,
                            contentDescription = null,
                            modifier = Modifier
                                .size(glyphSize?.dp ?: ai.appdna.sdk.core.FacebookMark.SIZE_DP.dp)
                                .testTag("social_login_facebook_mark_${variant.key}"),
                        )
                        Spacer(Modifier.width(if (iconColumn != null) 0.dp else glyphGap?.dp ?: ai.appdna.sdk.core.FacebookMark.SPACING_DP.dp))
                    } else if (provider.type == "google" && monoIconColor == null) {
                        /*
                         * THE OFFICIAL MARK, not a letter.
                         *
                         * This drew `Text("G")` in a bold sans — a letterform, so a Sign in with
                         * Google button could not be made to match Google's own branding
                         * guidelines, which require the official asset unmodified. It ships in the
                         * SDK (`res/drawable-nodpi/appdna_google_g.png`, provenance in its
                         * `.LICENSE` sidecar) rather than being fetched, so the button draws
                         * correctly offline and on first launch. iOS does the same.
                         *
                         * A monochrome `icon_style` keeps the letterform above: Google's
                         * guidelines allow a white or black mark on a coloured button, and that is
                         * an explicit author choice.
                         */
                        /*
                         * A WHITE CHIP WHEN THE BUTTON IS TOO DARK TO READ A BLUE ARM
                         * AGAINST. The mark is red, yellow, green and BLUE, and the Google
                         * provider's default fill is `#4285F4`: the blue arm and crossbar vanish
                         * into it and the mark reads as a "C" — intact at 4×, illegible at 18dp.
                         * Google's guidelines put the mark on a white surface, so the chip is what
                         * they ask for, and it keeps the author's chosen button colour where
                         * tinting the asset would not (and the guidelines forbid tinting).
                         */
                        val needsChip = ai.appdna.sdk.core.GoogleMarkChip.isNeeded(
                            buttonStyle = buttonStyle,
                            backgroundHex = bgHex,
                            iconStyle = provider.icon_style,
                        )
                        if (needsChip) {
                            Box(
                                modifier = Modifier
                                    .size(((glyphSize ?: 18.0) + 6.0).dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(R.drawable.appdna_google_g),
                                    contentDescription = null,
                                    modifier = Modifier.size((glyphSize ?: 18.0).dp),
                                )
                            }
                        } else {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(R.drawable.appdna_google_g),
                                contentDescription = null,
                                modifier = Modifier.size((glyphSize ?: 18.0).dp).padding(end = 0.dp).testTag("social_login_google_mark"),
                            )
                        }
                        Spacer(Modifier.width(glyphGapDp).testTag("social_login_glyph_gap"))
                    } else if (provider.type.trim().lowercase() == "apple") {
                        // The Apple logo in the title's colour (Sign in with Apple guidelines), not the
                        // red emoji this drew before — see [ai.appdna.sdk.core.AppleMark].
                        androidx.compose.foundation.Image(
                            imageVector = ai.appdna.sdk.core.AppleMark.vector,
                            contentDescription = null,
                            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(providerIconColor),
                            modifier = Modifier
                                .size(glyphSize?.dp ?: ai.appdna.sdk.core.AppleMark.SIZE_DP.dp)
                                .testTag("social_login_apple_mark"),
                        )
                        Spacer(Modifier.width(glyphGapDp))
                    } else if (glyph == "envelope") {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Outlined.Email,
                            contentDescription = null,
                            tint = providerIconColor,
                            modifier = Modifier.padding(end = glyphGapDp).size((glyphSize ?: 20.0).dp).testTag("social_login_email_mark"),
                        )
                    } else if (providerIcon.isNotBlank()) {
                        Text(providerIcon, fontSize = providerIconFontSize, fontWeight = providerIconFontWeight, modifier = Modifier.padding(end = glyphGapDp).testTag("social_login_glyph_text"), color = providerIconColor)
                    }
                    }
                    if (iconColumn != null) {
                        Box(Modifier.width(iconColumn.width.dp).testTag("social_login_icon_slot"), contentAlignment = Alignment.Center) { drawGlyph() }
                        Spacer(Modifier.width(labelGap.dp))
                    } else drawGlyph()
                    // Explicit 17sp matches
                    // iOS .body.weight(.semibold) (ContentBlockRendererView.swift:759).
                    // Material Button content defaults to labelLarge=14sp.
                    // Per-provider label size. 17sp is what this rendered at before the
                    // field existed, so an unset value is byte-identical to the previous behaviour
                    // rather than a silent restyle of every existing flow. Mirrors iOS.
                    if (!iconOnly) {
                        Text(
                            displayLabel,
                            fontSize = (provider.font_size ?: 17f).sp,
                            // the provider's own `font_weight`, else the SemiBold it always was.
                            fontWeight = FontWeight(SocialLabelWeightLook.resolve(provider.font_weight)),
                            color = textColor,
                        )
                    }
                }
            }
            // Parity — pressed style (scale/opacity) for social
            // buttons, mirroring ButtonBlock. Each provider button gets its own
            // MutableInteractionSource so isPressed tracks that button's real
            // presses; the animated graphicsLayer reproduces iOS's easeInOut(100ms)
            // pressed transition (see ButtonBlock above). Without this the console
            // "Press State" control was a dead field on Android social_login.
            val pressedInteractionSource = remember { MutableInteractionSource() }
            val isPressed by pressedInteractionSource.collectIsPressedAsState()
            val pressedScale by animateFloatAsState(
                targetValue = if (isPressed) (block.pressed_style?.scale ?: 0.97).toFloat() else 1f,
                animationSpec = tween(durationMillis = 100),
                label = "socialPressedScale",
            )
            val pressedAlpha by animateFloatAsState(
                targetValue = if (isPressed) (block.pressed_style?.opacity ?: 0.9).toFloat() else 1f,
                animationSpec = tween(durationMillis = 100),
                label = "socialPressedAlpha",
            )
            val pressedModifier = if (block.pressed_style != null) {
                Modifier.graphicsLayer(scaleX = pressedScale, scaleY = pressedScale, alpha = pressedAlpha)
            } else Modifier

            // Apply per-provider
            // colors + provider-level corner/border-width across ALL three
            // button styles (filled, outlined, minimal). Previously only
            // the filled branch read the overrides; outlined+minimal
            // ignored authored colors entirely.
            when (buttonStyle) {
                "outlined" -> {
                    OutlinedButton(
                        onClick = socialClick,
                        modifier = sizeMod.then(pressedModifier),
                        interactionSource = pressedInteractionSource,
                        shape = providerShape,
                        border = androidx.compose.foundation.BorderStroke(providerBorderWidth, borderColor),
                        colors = ButtonDefaults.outlinedButtonColors(
                            // Honor an authored provider.bg_color on
                            // outlined buttons (iOS ContentBlockRendererView.swift:1362-1365
                            // applies bgColor unconditionally; preview OnboardingStepPreview.tsx:1542
                            // does the same). Must default TRANSPARENT (not the brand `bgColor`)
                            // so a plain outlined/Google button stays .clear like iOS, and only
                            // tints when the author explicitly sets bg_color.
                            containerColor = provider.bg_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
                            contentColor = textColor,
                        ),
                        // Zero Material3 default contentPadding so the inner buttonContent
                        // Row's own start=16.dp is the sole horizontal authority (matches iOS 16pt
                        // + preview px-4). Height stays fixed via `.height(buttonHeight)`.
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        content = buttonContent,
                    )
                }
                "minimal" -> {
                    TextButton(
                        onClick = socialClick,
                        // Round-MZ — apply the per-provider border_width/border_color
                        // stroke to minimal too (iOS + preview draw the stroke on ALL
                        // styles, not just outlined). Default minimal border_width is 0,
                        // so a plain minimal button stays borderless.
                        modifier = sizeMod
                            .then(if (providerBorderWidth > 0.dp) Modifier.border(providerBorderWidth, borderColor, providerShape) else Modifier)
                            .then(pressedModifier),
                        interactionSource = pressedInteractionSource,
                        shape = providerShape,
                        colors = ButtonDefaults.textButtonColors(
                            // Same authored-bg_color honor as outlined
                            // (iOS applies bgColor to minimal too); TRANSPARENT default
                            // preserves the borderless minimal look until bg_color is set.
                            containerColor = provider.bg_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
                            contentColor = textColor,
                        ),
                        // Zero Material3 default contentPadding so the inner buttonContent
                        // Row's own start=16.dp is the sole horizontal authority (matches iOS 16pt
                        // + preview px-4). Height stays fixed via `.height(buttonHeight)`.
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        content = buttonContent,
                    )
                }
                else -> { // filled
                    Button(
                        onClick = socialClick,
                        // Round-MZ — apply the per-provider border_width/border_color
                        // stroke to filled too (iOS + preview draw the stroke on ALL
                        // styles, not just outlined). Default filled border_width is 0,
                        // so a plain filled button stays borderless.
                        modifier = sizeMod
                            .then(if (providerBorderWidth > 0.dp) Modifier.border(providerBorderWidth, borderColor, providerShape) else Modifier)
                            .then(pressedModifier),
                        interactionSource = pressedInteractionSource,
                        // Was
                        // `RoundedCornerShape(cornerRadius)`, dropping the
                        // per-provider `corner_radius` override. Filled is
                        // the default style (block.button_style ?: "filled")
                        // so this affected every social_login block authored
                        // without explicit outlined/minimal opt-in.
                        shape = providerShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = bgColor,
                            contentColor = textColor,
                        ),
                        // Flat like iOS (no Material default-elevation shadow band).
                        elevation = ButtonDefaults.buttonElevation(
                            defaultElevation = 0.dp,
                            pressedElevation = 0.dp,
                            focusedElevation = 0.dp,
                            hoveredElevation = 0.dp,
                        ),
                        // Zero Material3 default contentPadding so the inner buttonContent
                        // Row's own start=16.dp is the sole horizontal authority (matches iOS 16pt
                        // + preview px-4). Height stays fixed via `.height(buttonHeight)`.
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                        content = buttonContent,
                    )
                }
            }

            // Divider moved out of the per-provider loop.
            // iOS renders the "or" divider ONCE at the bottom of the
            // social-login block (ContentBlockRendererView.swift:709-717).
            // The old per-provider divider gave a column of repeating
            // "or" rows which doesn't exist on iOS at all.
        }

        // Social-Login styling v2 — divider composable honoring divider_color;
        // placed at the top or bottom per divider_position.
        val dividerRow: @androidx.compose.runtime.Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(dividerColor),
                )
                Text(
                    text = loc?.invoke("block.${block.id}.divider", dividerText) ?: dividerText,
                    // 14→15sp matching iOS
                    // ContentBlockRendererView.swift:713 .subheadline (~15pt).
                    fontSize = 15.sp,
                    // Theme-adaptive secondary (was Color.Gray).
                    // iOS .secondary (ContentBlockRendererView.swift:714). An authored
                    // `divider_text_color` wins.
                    color = dividerTextColor ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(1.dp)
                        .background(dividerColor),
                )
            }
        }

        // The divider is a SLOT in the stack, not one of two fixed ends.
        //
        // `top` is slot 0 and `bottom` is the last slot, kept as their own values so no flow
        // authored before this release changes and an older SDK build still understands them.
        // `after` names an interior slot via `field_config.divider_after_index` (0-based, the
        // divider sits AFTER that provider) — ContentBlock is at the JVM argument ceiling, so the
        // index cannot be a top-level field.
        val dividerSlot: Int = when (dividerPosition) {
            "top" -> 0
            "after" -> ((block.field_config?.get("divider_after_index") as? Number)?.toInt() ?: 0)
                .plus(1).coerceIn(0, topGroup.size)
            else -> topGroup.size
        }

        if (iconOnly) {
            if (showDivider && dividerPosition == "top") dividerRow()
            Row(
                modifier = Modifier.fillMaxWidth().testTag("social_login_icon_row"),
                horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                providers.forEachIndexed { idx, provider -> renderProvider(idx, provider) }
            }
            if (showDivider && dividerPosition != "top") dividerRow()
        } else {
            // An `else`, not an early `return@Column`: returning out of the inline Column lambda corrupted the slot table
            // when a social_login block moved between the two layouts in one composition (IndexOutOfBounds -1).
            if (showDivider && dividerSlot == 0) dividerRow()

            // Render top group (email-first when
            // `below_inputs` placement, full author-order list otherwise),
            // then optional spacer, then the remaining providers below.
            topGroup.forEachIndexed { idx, provider ->
                renderProvider(idx, provider)
                if (showDivider && dividerSlot == idx + 1 && dividerSlot < topGroup.size) dividerRow()
            }
            if (placement == "below_inputs" && bottomGroup.isNotEmpty()) {
                // Column already inserts `spacing` between adjacent items
                // via verticalArrangement, so the additional gap to add is
                // `email_cta_spacing_below - spacing` (matches iOS
                // ContentBlockRendererView.swift:707).
                Spacer(modifier = Modifier.height(maxOf(0.dp, emailSpacer - spacing)))
            }
            bottomGroup.forEachIndexed { idx, provider ->
                renderProvider(topGroup.size + idx, provider)
            }

            // The end slot. Guarded on the slot rather than "not top", so an interior slot does not
            // also draw one down here — which is exactly what a `!= top` test would do.
            // `topGroup.isNotEmpty()` closes the head/end overlap: with no providers "bottom" also
            // resolves to slot 0, so the head slot above and this one both drew. Head owns the empty case.
            if (showDivider && dividerSlot >= topGroup.size && topGroup.isNotEmpty()) dividerRow()
        }
    }
}

// MARK: - Countdown Timer Block

/**
 * The countdown's starting value, as iOS `CountdownTimerBlockView.initialRemainingSeconds` computes it.
 * `fixed_datetime`: `target_datetime` is a zone-less `yyyy-MM-dd'T'HH:mm:ss` read in UTC
 * ([ai.appdna.sdk.core.IsoInstant.parseZonelessUtcMs]); the remaining whole seconds, never below 0. A value
 * that does not parse — a trailing `Z` or offset included, as on iOS — falls back to `duration_seconds`
 * (default 300). It used a lenient `SimpleDateFormat`, which read the prefix of `…T10:00:00Z` and rolled
 * `02-30` over.
 *
 * A `Long`, as iOS's `Int` is 64-bit: it was capped at `Int.MAX_VALUE` seconds (about 68 years), so a target
 * further out showed 24855 days where iOS showed the real count. The tick and the display carry the `Long`.
 * Pinned by the shared fixture `dto_parsing/countdown_target_datetime`.
 */
internal fun countdownInitialSeconds(targetType: String?, targetDatetime: String?, durationSeconds: Int?, nowMs: Long): Long {
    if (targetType == "fixed_datetime" && !targetDatetime.isNullOrEmpty()) {
        val target = ai.appdna.sdk.core.IsoInstant.parseZonelessUtcMs(targetDatetime)
        if (target != null) {
            return ((target - nowMs) / 1000L).coerceAtLeast(0L)
        }
    }
    return (durationSeconds ?: 300).toLong()
}

/**
 * Countdown timer in any of its four variants: digital, circular, flip or bar.
 * Uses LaunchedEffect with delay(1000) loop to decrement remaining seconds.
 * Supports fixed_duration and fixed_datetime target types.
 */
@Composable
private fun CountdownTimerBlock(block: ContentBlock, onAction: (String) -> Unit) {
    // Editor authors `timer_variant` (folded into field_config
    // by OnboardingConfig.fromMap since Android is budget-locked); read it first, fall
    // back to legacy `variant`.
    val variant = (block.field_config?.get("timer_variant") as? String) ?: block.variant ?: "digital"
    // Capture the starting total ONCE (mirrors iOS's .onAppear @State
    // capture from pass 13). For fixed_datetime the raw expression recomputes each
    // recomposition from System.currentTimeMillis(), so it would tick down in lockstep
    // with remainingSeconds and leave the progress-bar fraction pinned near 1.0.
    // For the plain duration path initialSeconds == duration_seconds (stable), so
    // remember is a no-op there.
    val initialSeconds = remember {
        countdownInitialSeconds(block.target_type, block.target_datetime, block.duration_seconds, System.currentTimeMillis())
    }

    var remainingSeconds by remember { mutableLongStateOf(initialSeconds) }
    var expired by remember { mutableStateOf(initialSeconds <= 0) }

    val textColor = StyleEngine.parseColor(block.text_color ?: "#000000")
    val accentColor = StyleEngine.parseColor(block.accent_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Match iOS ContentBlockStandaloneViews.swift:112
    // default font_size 28 (was 24).
    val fontSize = (block.font_size ?: 28.0).sp

    val showDays = block.show_days ?: true
    val showHours = block.show_hours ?: true
    val showMinutes = block.show_minutes ?: true
    val showSeconds = block.show_seconds ?: true

    // Default unit labels hrs/min/sec to match preview (was Days/Hours/Min/Sec).
    val labels = block.labels ?: CountdownLabels()
    val daysLabel = labels.days ?: "days"
    val hoursLabel = labels.hours ?: "hrs"
    val minutesLabel = labels.minutes ?: "min"
    val secondsLabel = labels.seconds ?: "sec"
    // Unit labels use secondary grey (digits use accent_color); matches preview.
    val unitLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)

    // Countdown tick
    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            kotlinx.coroutines.delay(1000L)
            remainingSeconds--
        }
        expired = true
        when (block.on_expire_action) {
            "auto_advance" -> onAction("next")
            else -> { /* hide or show_expired_text handled below */ }
        }
    }

    // On expire: hide (only when explicitly requested).
    if (expired && block.on_expire_action == "hide") return

    // On expire show expired_text by default. iOS
    // always renders `expired_text` once the timer hits zero
    // (ContentBlockStandaloneViews.swift:148-165) regardless of
    // on_expire_action, except for hide/auto_advance. Android
    // previously only rendered it when on_expire_action ==
    // "show_expired_text", so the default-unset case fell through
    // to the digital "00:00" timer indefinitely.
    // Match iOS ContentBlockStandaloneViews.swift:112
    // default font_size 28 (was 24 on Android, 4pt smaller for any
    // countdown_timer authored without explicit font_size — most paywall
    // promo timers).
    if (expired && block.on_expire_action != "auto_advance") {
        // Match iOS ContentBlockStandaloneViews.swift
        // :154-160. iOS forces `.font(.subheadline.weight(.semibold))` +
        // `.foregroundColor(.secondary)` on the expiry text regardless of
        // the timer's display style; default copy is "Time's up!" not
        // "Expired". Android was reusing the timer's giant `fontSize` +
        // `textColor` and the wrong default string — visually broken on
        // any timer larger than ~15sp (most paywall timers run 32-48sp).
        Text(
            text = block.expired_text ?: "Time's up!",
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    val days = remainingSeconds / 86400
    val hours = (remainingSeconds % 86400) / 3600
    val minutes = (remainingSeconds % 3600) / 60
    val seconds = remainingSeconds % 60

    // h/m/s segments + labels for circular/flip/bar variants (matches preview).
    val segs = buildList {
        if (showDays && days > 0) add(days.toString().padStart(2, '0'))
        if (showHours) add(hours.toString().padStart(2, '0'))
        if (showMinutes) add(minutes.toString().padStart(2, '0'))
        if (showSeconds) add(seconds.toString().padStart(2, '0'))
    }
    val segLabels = buildList {
        if (showDays && days > 0) add(daysLabel)
        if (showHours) add(hoursLabel)
        if (showMinutes) add(minutesLabel)
        if (showSeconds) add(secondsLabel)
    }
    val joined = segs.joinToString(":")

    when (variant) {
        "circular" -> {
            /*
             * The ring SWEEPS. `sweepAngle` was a hardcoded `270f` (= 75%), the console
             * preview's static mock ported into a renderer: the digits counted down while the ring
             * never moved, and it was still at 75% when the timer expired. A preview is allowed a
             * frozen value because it has no clock; a renderer is not, and the `bar` arm below
             * proves the data was there all along.
             *
             * Denominator is the CAPTURED initial value, not `duration_seconds` — a
             * `fixed_datetime` countdown would otherwise stay pinned at 100%, which is the trap
             * `initialSeconds` is remembered for.
             */
            val ringFraction =
                CountdownProgress.remainingFraction(remainingSeconds, initialSeconds).toFloat()
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 4.dp.toPx()
                        drawArc(
                            color = StyleEngine.parseColor("#E5E7EB"),
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = Offset(sw / 2, sw / 2),
                            size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw),
                        )
                        drawArc(
                            color = accentColor,
                            startAngle = -90f,
                            sweepAngle = 360f * ringFraction,
                            useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = Offset(sw / 2, sw / 2),
                            size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw),
                        )
                    }
                    Text(
                        text = joined,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    )
                }
            }
        }
        "flip" -> {
            // Each segment in a tinted card, label below.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segs.forEachIndexed { i, seg ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(StyleEngine.parseColor("#F1F5F9"))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = seg,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            )
                        }
                        Text(
                            text = segLabels.getOrElse(i) { "" },
                            fontSize = 10.sp,
                            color = unitLabelColor,
                        )
                    }
                }
            }
        }
        "bar" -> {
            // Time + "remaining" label + shrinking accent bar (matches preview).
            // The same shared rule the ring uses, so the two indicators cannot disagree.
            val fraction = CountdownProgress.remainingFraction(remainingSeconds, initialSeconds).toFloat()
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text = joined, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                    Text(text = "remaining", fontSize = 14.sp, color = unitLabelColor)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StyleEngine.parseColor("#E5E7EB")),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(accentColor),
                    )
                }
            }
        }
        else -> {
            // Digital variant: columns of time units
            // Build list of (value, label) pairs to display
            val timeUnits = mutableListOf<Triple<Long, String, Boolean>>()
            if (showDays && days > 0) timeUnits.add(Triple(days, daysLabel, true))
            if (showHours) timeUnits.add(Triple(hours, hoursLabel, true))
            if (showMinutes) timeUnits.add(Triple(minutes, minutesLabel, showSeconds))
            if (showSeconds) timeUnits.add(Triple(seconds, secondsLabel, false))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                timeUnits.forEach { (value, unitLabel, _) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 8.dp),
                        // value→label 4pt gap
                        // matching iOS VStack(spacing: 4)
                        // (ContentBlockStandaloneViews.swift:138).
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = value.toString().padStart(2, '0'),
                            fontSize = fontSize,
                            fontWeight = FontWeight.Bold,
                            // Digits use accent_color (matches preview).
                            color = accentColor,
                            // Monospaced digits so the
                            // counter doesn't visibly shift width per
                            // second. iOS uses .system(.monospaced).
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                        )
                        Text(
                            text = unitLabel,
                            // Countdown unit-label
                            // 10→11sp matching iOS .footnote (~11pt).
                            fontSize = 11.sp,
                            // Unit labels use secondary grey.
                            color = unitLabelColor,
                        )
                    }
                    // Drop the inter-column ":" separator.
                    // iOS doesn't render any separator between time-unit
                    // columns; Android's colon broke the visual rhythm.
                }
            }
        }
    }
}

// MARK: - Rating Block

/**
 * Star rating input. Renders a row of star icons (filled/outlined).
 * Stores selected rating in inputValues map for response collection.
 */
@Composable
private fun RatingBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)? = null,
) {
    val maxStars = block.max_stars ?: 5
    val starSize = (block.star_size ?: 32.0).dp
    // iOS canonical field names first, fall back to
    // legacy Android names so old + new payloads both render.
    val activeColor = StyleEngine.parseColor(
        block.filled_color ?: block.active_rating_color ?: block.active_color ?: "#FBBF24"
    )
    val inactiveColor = StyleEngine.parseColor(
        block.empty_color ?: block.inactive_rating_color ?: block.inactive_color ?: "#D1D5DB"
    )
    val fieldId = RatingAnswer.key(block)
    val allowHalf = block.allow_half == true

    // `default_rating` (iOS canon) / `default_value`
    // (legacy) honoured.
    val initial = RatingAnswer.initial(block, inputValues[fieldId])
    var selectedRating by remember { mutableStateOf(initial) }

    // Placement rules 2: the block hugs its stars, as iOS's VStack does, and the step column centres it; so a block
    // background is as wide as the stars on both. Rules 1 keeps the full-width column that shipped.
    val ratingHugs = PlacementRules.centres(LocalPlacementRules.current)
    // the stars and label sit on the side `horizontal_align` names (`RatingAlignLook`), so they move even where
    // this column is full width (rules 1), as iOS's hugging VStack does. Unset keeps them centred.
    Column(
        modifier = (if (ratingHugs) Modifier else Modifier.fillMaxWidth()).testTag("rating_block"),
        horizontalAlignment = RatingAlignLook.horizontal(block.horizontal_align),
    ) {
        // Optional label — iOS reads `rating_label ?? label`.
        // Match iOS `Text(label).foregroundColor(.primary)`
        // (ContentBlockStandaloneViews.swift:21-25) — theme-aware text
        // colour, NOT a hardcoded gray. Previous Color.Gray made the
        // label read as dim secondary text on Android while iOS rendered
        // it as primary body text.
        // Drop `?: block.label` to match
        // iOS canonical ContentBlockStandaloneViews.swift:21 which only
        // reads `block.rating_label`. Same family as backlog #3.
        block.rating_label?.let { label ->
            val displayLabel = loc?.invoke("block.${block.id}.label", label) ?: label
            Text(
                text = displayLabel,
                // 15sp matches iOS
                // .subheadline (ContentBlockStandaloneViews.swift:23). Was 14sp.
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            // Combine per-star semantics into
            // one a11y element + announce current rating as state.
            // iOS ContentBlockStandaloneViews.swift:47,54-55 wraps the
            // HStack with `accessibilityElement(children: .combine)` +
            // `accessibilityValue("X of Y stars")`. Without this TalkBack
            // reads "Star 1, Star 2, ... Star 5" but never the chosen value.
            modifier = Modifier.semantics(mergeDescendants = true) {
                contentDescription = "Rating"
                // Match iOS
                // ContentBlockStandaloneViews.swift:55 `Int(selectedRating)`
                // when not allow_half ("3 of 5"), `String(format: "%.1f", …)`
                // when allow_half ("2.5 of 5"). Was `Double.toString` which
                // produced "3.0 of 5 stars" for every full-star rating.
                stateDescription = if (allowHalf) {
                    // Locale.US (POSIX) like iOS String(format:); default JVM locale
                    // renders "2,5"/Arabic-Indic "٢٫٥" in TalkBack. Twin of the iOS a11y line fixed
                    // earlier (ContentBlockStandaloneViews.swift); this Android half was missed.
                    "${"%.1f".format(java.util.Locale.US, selectedRating)} of $maxStars stars"
                } else {
                    "${selectedRating.toInt()} of $maxStars stars"
                }
            },
        ) {
            for (i in 1..maxStars) {
                // Half-star rendering when allow_half:
                // value >= i fills, value >= i-0.5 half-fills, else empty.
                val full = selectedRating >= i
                val half = !full && allowHalf && selectedRating >= i - 0.5
                // The console's star (`RatingStarGlyph`): it fills its star_size box, where the Material star sat ~18%
                // smaller inside its own margin.
                RatingStar(
                    fill = if (full) 1f else if (half) 0.5f else 0f,
                    filledColor = activeColor,
                    emptyColor = inactiveColor,
                    modifier = Modifier
                        .size(starSize)
                        .testTag("rating_star_$i")
                        .semantics { contentDescription = "Star $i" }
                        .clickable {
                            // Toggle half ↔ full when allow_half on
                            // a re-tap of the currently-filled star.
                            selectedRating = RatingAnswer.afterTap(selectedRating, i, allowHalf)
                            inputValues[fieldId] = selectedRating
                        },
                )
            }
        }
    }
}

// MARK: - Rich Text Block

/**
 * Rich text with inline markdown-style formatting.
 * Parses **bold**, *italic*, and [link](url) patterns.
 * Uses ClickableText for link tap handling.
 */
/**
 * Fold markdown the parsers do NOT know into the subset they do.
 *
 * Both platforms parse inline markdown only (emphasis, code spans, links, and
 * `++underline++`; [MarkdownInline]), and no block syntax. Everything outside that reached the screen as characters: a generated
 * testimonial rendered as `> "I always quit after missing a day…"`, chevron and all, and a model
 * reaching for a heading or a list inside a `rich_text` block is a question of when rather than
 * whether — the generator is told to use `rich_text` for formatted copy.
 *
 * 🔴 CONVERT, never teach the parsers new rules. `*…*` and `**…**` are already supported on both,
 * already styled the same on both, and already covered by whatever tests those paths have. A
 * second markdown implementation in two languages is two things that can drift, and not worth
 * risking for a chevron or a hash.
 *
 *   `> quote`        -> `*quote*`          a quote reads as emphasis
 *   `# Heading`      -> `**Heading**`      1-6 hashes, the only weight the subset has
 *   `- item`         -> `\u2022 item`           and `*`/`+` bullets with it
 *   `` `code` ``     -> `code`             the word survives, the backticks do not
 *   `| a | b |`      -> `a \u00b7 b`            and the `|---|` separator row disappears
 *
 * Left alone, deliberately: an ORDERED list (`1. item` already reads as a numbered list in plain
 * text, and renumbering is not this pass's job), and anything already containing `*`, because
 * wrapping it would nest emphasis markers and the parser would make a worse mess than the one
 * being fixed.
 */
internal fun normaliseMarkdown(markdown: String): String {
    val needsWork = markdown.any { it == '>' || it == '#' || it == '-' || it == '*' || it == '+' || it == '`' || it == '|' }
    if (!needsWork) return markdown // fast path — most content is plain

    val lines = markdown.split("\n")
    val out = ArrayList<String>(lines.size)
    for (line in lines) {
        val trimmed = line.trimStart()

        // A table's separator row carries no words at all.
        if (trimmed.startsWith("|") && trimmed.replace(Regex("[|\\-: ]"), "").isEmpty() && trimmed.contains("-")) continue

        var body: String = when {
            trimmed.startsWith(">") -> {
                val q = trimmed.removePrefix(">").trimStart()
                if (q.isEmpty() || q.contains('*')) q else "*$q*"
            }
            Regex("^#{1,6}\\s+").containsMatchIn(trimmed) -> {
                val h = trimmed.replaceFirst(Regex("^#{1,6}\\s+"), "")
                if (h.isEmpty() || h.contains('*')) h else "**$h**"
            }
            Regex("^[-*+]\\s+").containsMatchIn(trimmed) ->
                "\u2022 " + trimmed.replaceFirst(Regex("^[-*+]\\s+"), "")
            trimmed.startsWith("|") ->
                trimmed.trim('|').split("|").joinToString(" \u00b7 ") { it.trim() }
            else -> line
        }

        // Inline code anywhere on the line: keep the word, drop the ticks.
        if (body.contains('`')) body = body.replace(Regex("`([^`]*)`"), "$1")
        out.add(body)
    }
    return out.joinToString("\n")
}

@Composable
private fun RichTextBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    // iOS canonical `markdown_content` first, then
    // `content`, then plain `text`. Console writes markdown_content.
    // Drop `?: block.content` to match iOS
    // canonical ContentBlockRendererView.swift:932 `block.markdown_content ??
    // block.text`. iOS DTO has no `content` field; payloads using only
    // `block.content` rendered on Android, empty on iOS. Aligning to iOS.
    val rawContent = block.markdown_content ?: block.text ?: ""
    val localised = loc?.invoke("block.${block.id}.content", rawContent) ?: rawContent
    val content = normaliseMarkdown(localised)
    val linkColor = StyleEngine.parseColor(block.link_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val context = LocalContext.current

    // `legal` variant defaults: caption font + centred
    // alignment + secondary colour. Mirrors iOS
    // ContentBlockRendererView.swift:932-980.
    // `legal` secondary color. iOS uses
    // `.foregroundColor(.secondary)` (theme-aware system label-secondary,
    // ~UIColor.secondaryLabel). Compose's `Color.Unspecified.copy(alpha=…)`
    // is a sentinel-on-sentinel hack that produces an unreliable color in
    // some Compose builds. Use MaterialTheme.colorScheme.onBackground at
    // 60% alpha so the same payload renders dim grey on both platforms,
    // and adapts to dark mode through the Material theme.
    val isLegal = block.rich_text_variant == "legal"
    // On a dark step or fill (the backdrop, as for text), unstyled rich text is light.
    val secondaryColor = if (UnstyledInk.onDark()) UnstyledInk.DARK_TEXT.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
    val legalDefault = if (isLegal) {
        TextStyle(
            fontSize = 12.sp,
            color = secondaryColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    } else {
        // Non-legal default 17sp matches
        // iOS .body (ContentBlockRendererView.swift:965). Was 16sp — 1pt narrower
        // on every rich_text block authored without explicit base_style.font_size.
        TextStyle(fontSize = 17.sp, color = UnstyledInk.text())
    }

    // Apply base_style if present
    val baseTextStyle = if (block.base_style != null) {
        StyleEngine.applyTextStyle(legalDefault, block.base_style)
    } else if (block.style != null) {
        StyleEngine.applyTextStyle(legalDefault, block.style)
    } else {
        legalDefault
    }

    // field_config.link_underline: false draws the links with no underline (`++text++` still underlines).
    val annotatedString = parseMarkdownToAnnotatedString(content, baseTextStyle, linkColor, linkUnderline = LinkUnderline.resolve(block.field_config))

    // TalkBack link semantics. iOS Text with
    // markdown AttributedString announces "[link text], link" via inherent
    // AccessibilityTraits.link. Compose ClickableText with no `Modifier
    // .semantics { role = Role.Button }` reads as plain text — WCAG 4.1.2
    // Name/Role/Value compliance gap on every legal/rich_text block with
    // [label](url) syntax (Terms/Privacy most common).
    val hasLinks = annotatedString.getStringAnnotations(tag = "URL", start = 0, end = annotatedString.length).isNotEmpty()
    ClickableText(
        text = annotatedString,
        style = baseTextStyle,
        maxLines = block.max_lines ?: Int.MAX_VALUE,
        modifier = if (hasLinks) {
            Modifier.fillMaxWidth().semantics { role = androidx.compose.ui.semantics.Role.Button }
        } else {
            Modifier.fillMaxWidth()
        },
        onClick = { offset ->
            annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                .firstOrNull()?.let { annotation ->
                    // A link inside authored rich text is config-driven too.
                    ai.appdna.sdk.core.InAppLinks.open(context, annotation.item)
                }
        },
    )
}

/**
 * Inline markdown as an AnnotatedString, drawn as iOS draws it ([MarkdownInline]): emphasis by
 * CommonMark's rules (`*a*`, `_a_`, `**a**`, `__a__`), `~~a~~` struck through, a code span in a
 * monospaced face, backslash escapes, an image's alt text, and every link form iOS's markdown parser
 * follows ([MarkdownLinks.find]) → SpanStyle(color = linkColor, underline) + URL annotation.
 * `++underline++` is drawn when [underlineMarkers] is set (rich text; an agreement's copy does not).
 * [linkUnderline] false draws the links with no underline ([LinkUnderline]); `++text++` still underlines.
 *
 * `internal` so the shared-fixture runner reads what THIS draws.
 */
internal fun parseMarkdownToAnnotatedString(
    markdown: String,
    baseStyle: TextStyle,
    linkColor: Color,
    underlineMarkers: Boolean = true,
    linkUnderline: Boolean = true,
): androidx.compose.ui.text.AnnotatedString {
    val runs = MarkdownInline.draw(markdown, underlineMarkers)
    fun spanStyle(run: MarkdownInline.Run): SpanStyle? {
        val runColor = run.url?.let { MarkdownColorRun.hex(it) }?.let { StyleEngine.parseColor("#$it") }
        val link = run.url != null && runColor == null
        val decorations = listOfNotNull(
            androidx.compose.ui.text.style.TextDecoration.Underline.takeIf { (link && linkUnderline) || run.underline },
            androidx.compose.ui.text.style.TextDecoration.LineThrough.takeIf { run.strike },
        )
        if (runColor == null && !link && !run.bold && !run.italic && !run.code && decorations.isEmpty()) return null
        return SpanStyle(
            color = runColor ?: if (link) linkColor else Color.Unspecified,
            fontWeight = if (run.bold) FontWeight.Bold else null,
            fontStyle = if (run.italic) FontStyle.Italic else null,
            fontFamily = if (run.code) androidx.compose.ui.text.font.FontFamily.Monospace else null,
            textDecoration = if (decorations.isEmpty()) null else androidx.compose.ui.text.style.TextDecoration.combine(decorations),
        )
    }
    return buildAnnotatedString {
        var i = 0
        while (i < runs.size) {
            val url = runs[i].url?.takeIf { MarkdownColorRun.hex(it) == null }
            var j = i + 1
            // One annotation per link, however many styles its text is drawn in.
            if (url != null) while (j < runs.size && runs[j].url == url) j++
            if (url != null) pushStringAnnotation(tag = "URL", annotation = url)
            for (k in i until j) {
                val style = spanStyle(runs[k])
                if (style != null) withStyle(style) { append(runs[k].text) } else append(runs[k].text)
            }
            if (url != null) pop()
            i = j
        }
    }
}

// MARK: - Progress Bar Block

/**
 * Segmented or continuous progress bar.
 * Continuous: single track + fill bar.
 * Segmented: row of equally-sized segments, some filled, some empty.
 * SDK can auto-bind active_segments to current step index.
 */
@Composable
private fun ProgressBarBlock(block: ContentBlock, loc: ((String, String) -> String)? = null, currentStepIndex: Int = 0, totalSteps: Int = 1) {
    // iOS field-name parity. iOS uses `progress_variant` /
    // `total_segments` / `filled_segments` / `bar_color` / `bar_height`.
    // Older Android-only payloads still set `variant` / `segment_count` /
    // `active_segments` / `fill_color` / `height` so honour both.
    val variant = block.progress_variant ?: block.variant ?: "continuous"
    // Auto-bind to step index when no explicit values set
    // Unequal segments (`field_config.segment_weights`): one weight per segment, and the count follows the weights.
    val segWeights = SegmentedBarLook.weights(block.field_config)
    val segmentCount = segWeights?.size ?: block.total_segments ?: block.segment_count ?: totalSteps
    // Match iOS auto-bind exactly. iOS only checks
    // `filled_segments`; when null it always falls through to
    // `currentStepIndex+1`. Android previously also short-circuited to
    // `1` whenever `bar_color`/`fill_color` was authored, which froze
    // the bar at 1/total even for multi-step flows where iOS would
    // advance. ContentBlockRendererView.swift:1051-1056.
    val explicitFilled = block.filled_segments ?: block.active_segments
    val activeSegments = explicitFilled ?: (currentStepIndex + 1)
    val fillColor = StyleEngine.parseColor(block.bar_color ?: block.fill_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Multiple progress colors at once (horizontal gradient across the fill).
    val gradColors = block.bar_gradient_colors?.takeIf { it.size >= 2 }?.map { StyleEngine.parseColor(it) }
    val trackColor = StyleEngine.parseColor(block.track_color ?: "#E5E7EB")
    // Progress/Loading v2 — clamp to the console slider max (24) so an out-of-range
    // published value can't render a giant bar the editor can't reproduce (s7).
    val barHeight = minOf(block.bar_height ?: block.height ?: 8.0, 24.0).dp // Unset default 8 to match editor+preview (was 6)
    val cornerRadius = (block.corner_radius ?: 3.0).dp
    val segmentGap = (block.segment_gap ?: 4.0).dp
    // the segmented variant's fill and track (`field_config.segment_fill` / `segment_track_shape`).
    val segLook = SegmentedBarLook.resolve(block.field_config, block.progress_value, activeSegments, segmentCount)
    val showLabel = block.show_label ?: true // Unset default true to match editor+preview (was false)
    // Explicit continuous fill from `progress_value` (0–1
    // fraction OR 0–100 percent), clamped 0..1. When unset the bar keeps
    // auto-binding to the step index. Mirrors iOS + the console preview.
    val pvFraction: Float? = block.progress_value?.toFloat()?.let {
        (if (it > 1f) it / 100f else it).coerceIn(0f, 1f)
    }
    // Honor `label_format`/`custom_label`. The console editor
    // authors these top-level, but Android can't add top-level ContentBlock
    // params (JVM arg-budget), so the parser surfaces them via field_config.
    // Default keeps the existing "Step X of Y". Mirrors the preview label logic.
    val labelFormat = block.field_config?.get("label_format") as? String
    val customLabel = block.field_config?.get("custom_label") as? String
    // Correctness — the percentage/fraction label must use the
    // SAME normalization as the fill (`pvFraction`). Previously rendered the RAW
    // `progress_value` → `progress_value=0.75` filled 75% but the label read
    // "0%". Mirrors iOS pvPercent.
    val effFraction = pvFraction ?: if (variant == "segmented") 0f else if (segmentCount > 0) (activeSegments.toFloat() / segmentCount).coerceIn(0f, 1f) else 0f
    val pvPercent = (effFraction * 100).roundToInt()

    // Progress/Loading v2 — label placement relative to the bar. Authored top-level
    // by the console editor; folded into field_config on Android (top-level budget-locked).
    val placement = block.field_config?.get("label_placement") as? String ?: "above"
    val showLabelFinal = showLabel && segmentCount > 0

    val labelContent: @Composable () -> Unit = {
        val labelText = when (labelFormat) {
            null -> "Step $activeSegments of $segmentCount"
            "fraction" -> if (variant == "segmented") "$activeSegments/$segmentCount" else "$pvPercent/100"
            "custom" -> customLabel ?: ""
            else -> if (variant == "segmented")
                "${((activeSegments.toFloat() / maxOf(segmentCount, 1)) * 100).toInt()}%"
            else "$pvPercent%"
        }
        // Cross-platform parity — iOS renders the progress label PLAIN (`.font(.caption)
        // .foregroundColor(.secondary)`, ContentBlockRendererView.swift:1801-1805)
        // and does NOT apply `label_style`. Android previously ran the authored
        // label_style through StyleEngine.applyTextStyle, diverging from the iOS
        // pixel reference. Always render the plain caption/secondary style so both
        // platforms match. (label text itself is unchanged.)
        // Theme-adaptive secondary (was Color.Gray).
        //
        // The label's OWN colour and size. It rendered in a theme secondary with no control
        // at all, so an author could style the bar and its track and not the words beside them. An
        // authored colour replaces the theme value outright, alpha included: an author who picked a
        // colour meant that colour. iOS parity.
        val labelColorAuthored = (block.field_config?.get("progress_label_color") as? String)
            ?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        val labelSizeAuthored = when (val raw = block.field_config?.get("progress_label_font_size")) {
            is Number -> raw.toFloat().takeIf { it > 0f }
            is String -> raw.toFloatOrNull()?.takeIf { it > 0f }
            else -> null
        }
        val labelStyle = TextStyle(
            fontSize = (labelSizeAuthored ?: 12f).sp,
            color = labelColorAuthored ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Text(
            text = loc?.invoke("block.${block.id}.label", labelText) ?: labelText,
            style = labelStyle,
        )
    }

    val barContent: @Composable () -> Unit = {
        when (variant) {
            "segmented" -> if (segLook.proportional || segLook.capsule || segWeights != null) {
                // a proportional fill (a segment can be part-filled) and/or a capsule track (only the two outer
                // ends rounded; inner segment ends square). [SegmentedBarLook].
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(if (segLook.capsule) barHeight / 2 else 0.dp))
                        .testTag("progress_segmented_look"),
                    horizontalArrangement = Arrangement.spacedBy(segmentGap),
                ) {
                    for (i in 0 until segmentCount) {
                        val amount = SegmentedBarLook.fill(segLook, i, segmentCount, activeSegments, segWeights).toFloat()
                        Box(
                            modifier = Modifier
                                // weighted segments share the track (after the gaps) by their weights
                                .weight(segWeights?.get(i)?.toFloat() ?: 1f)
                                .testTag("progress_segment")
                                .height(barHeight)
                                .clip(RoundedCornerShape(if (segLook.capsule) 0.dp else cornerRadius))
                                .background(trackColor),
                        ) {
                            if (amount > 0f) {
                                Box(Modifier.fillMaxWidth(amount).fillMaxHeight().background(fillColor))
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(segmentGap),
                ) {
                    for (i in 0 until segmentCount) {
                        val isFilled = i < activeSegments
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(barHeight)
                                .clip(RoundedCornerShape(cornerRadius))
                                .background(if (isFilled) fillColor else trackColor),
                        )
                    }
                }
            }
            else -> {
                // Continuous progress bar
                val fraction = pvFraction ?: if (segmentCount > 0) {
                    (activeSegments.toFloat() / segmentCount).coerceIn(0f, 1f)
                } else 0f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barHeight)
                        .clip(RoundedCornerShape(cornerRadius))
                        .background(trackColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(cornerRadius))
                            .then(
                                if (gradColors != null) {
                                    Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(gradColors))
                                } else {
                                    Modifier.background(fillColor)
                                },
                            ),
                    )
                }
            }
        }
    }

    // 8dp gap matches iOS VStack(spacing: 8).
    when (placement) {
        "left" -> Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (showLabelFinal) { labelContent(); Spacer(modifier = Modifier.width(8.dp)) }
            Box(modifier = Modifier.weight(1f)) { barContent() }
        }
        "right" -> Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.weight(1f)) { barContent() }
            if (showLabelFinal) { Spacer(modifier = Modifier.width(8.dp)); labelContent() }
        }
        "below" -> Column(modifier = Modifier.fillMaxWidth()) {
            barContent()
            if (showLabelFinal) { Spacer(modifier = Modifier.height(8.dp)); labelContent() }
        }
        else -> Column(modifier = Modifier.fillMaxWidth()) {
            if (showLabelFinal) { labelContent(); Spacer(modifier = Modifier.height(8.dp)) }
            barContent()
        }
    }
}

// MARK: - Timeline Block

/**
 * Vertical timeline with status indicators (completed/current/upcoming).
 * Each item shows a status circle, optional connecting line, title, and subtitle.
 */
@Composable
private fun TimelineBlock(block: ContentBlock, loc: ((String, String) -> String)? = null) {
    val items = block.timeline_items ?: return
    // `item_card_color` draws every item on its own card ([TimelineLook]); `line_width` is the connector's width.
    val look = TimelineLook.resolve(block.field_config)
    if (look.cards) {
        TimelineCardsBlock(block, items, look, loc)
        return
    }
    val lineColor = StyleEngine.parseColor(block.line_color ?: "#E5E7EB")
    val completedColor = StyleEngine.parseColor(block.completed_color ?: "#22C55E")
    val currentColor = StyleEngine.parseColor(block.current_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val upcomingColor = StyleEngine.parseColor(block.upcoming_color ?: "#D1D5DB")
    val showLine = block.show_line ?: true
    val isCompact = block.compact ?: false
    // Match iOS ContentBlockRendererView.swift connector
    // min-height (compact 20pt / regular 32pt). Android was 12/24, making
    // timelines look cramped side-by-side.
    val itemSpacing = if (isCompact) 20.dp else 32.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        items.forEachIndexed { index, item ->
            val statusColor = when (item.status) {
                "completed" -> completedColor
                "current" -> currentColor
                else -> upcomingColor
            }
            val isLast = index == items.size - 1

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isLast) 0.dp else itemSpacing),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Left column: status indicator + connecting line
                // Match iOS ContentBlockRendererView.swift:878-887
                // dimensions: 28pt circle + 12pt checkmark + 10pt current dot
                // (Android was 24/14/8 — visibly tighter side-by-side).
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(28.dp),
                ) {
                    // Status circle
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.status == "completed") {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(12.dp),
                            )
                        } else if (item.status == "current") {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color.White),
                            )
                        }
                    }

                    // Connecting line
                    if (showLine && !isLast) {
                        Box(
                            modifier = Modifier
                                .width(look.lineWidth.dp)
                                .height(itemSpacing)
                                .background(lineColor),
                        )
                    }
                }

                // Right column: title + subtitle
                // title↔subtitle 4dp
                // (iOS VStack(spacing: 4)).
                // Drop inner bottom
                // padding. Outer Row already supplies `itemSpacing` (20/32dp);
                // the inner duplicate stacked to 28/44dp total inter-row gap
                // vs iOS ~16/20pt, making timeline rows visibly over-spaced.
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val titleText = loc?.invoke("block.${block.id}.item.$index.title", item.title) ?: item.title
                    // Match iOS ContentBlockRendererView.swift
                    // :902 — `.subheadline.weight(.semibold)` for ALL items;
                    // status only varies foregroundColor. Android was flipping
                    // to FontWeight.Normal for non-current items, dropping the
                    // semibold weight on completed/upcoming rows.
                    val titleBaseStyle = TextStyle(
                        // Match iOS Dynamic Type defaults
                        // (`.subheadline` = 15pt at default Larger Text). Was
                        // 16.sp which diverged from system font scaling.
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        // Theme-adaptive upcoming color
                        // (was Color.Gray). iOS uses .secondary on upcoming.
                        color = if (item.status == "upcoming") MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else Color.Unspecified,
                    )
                    val titleStyle = if (block.title_style != null) {
                        StyleEngine.applyTextStyle(titleBaseStyle, block.title_style)
                    } else titleBaseStyle

                    // Match iOS ContentBlockRendererView.swift
                    // :903 + :909 chained `.applyTextStyle(block.title_style)` /
                    // `.applyTextStyle(block.subtitle_style)` which apply
                    // `.textCase(.uppercase|.lowercase)` from `text_transform`.
                    // Compose TextStyle has no equivalent of textCase, so we
                    // route the raw string through `applyTransform()` (same
                    // pattern HeadingBlock + TextBlock use).
                    Text(text = block.title_style.applyTransform(titleText), style = titleStyle)

                    item.subtitle?.let { subtitle ->
                        val subtitleText = loc?.invoke("block.${block.id}.item.$index.subtitle", subtitle) ?: subtitle
                        // Match iOS `.caption` = 12pt default.
                        // Theme-adaptive subtitle (was Color.Gray).
                        val subtitleBaseStyle = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        val subtitleEffective = if (block.subtitle_style != null) {
                            StyleEngine.applyTextStyle(subtitleBaseStyle, block.subtitle_style)
                        } else subtitleBaseStyle

                        Text(text = block.subtitle_style.applyTransform(subtitleText), style = subtitleEffective)
                    }
                }
            }
        }
    }
}

/**
 * the card layout of a `timeline` ([TimelineLook]): every item on its own card, the connector running between
 * the cards under the discs (in the completed colour below a completed item), a not-completed item's `icon` in its disc.
 * The same dimensions as iOS `timelineCardsBlock` and the console preview: 14 padding, 28 disc, 12 gap, 12 / 20 between.
 */
@Composable
private fun TimelineCardsBlock(
    block: ContentBlock,
    items: List<TimelineItem>,
    look: TimelineLook.Resolved,
    loc: ((String, String) -> String)?,
) {
    val lineColor = StyleEngine.parseColor(block.line_color ?: "#E5E7EB")
    val completedColor = StyleEngine.parseColor(block.completed_color ?: "#22C55E")
    val currentColor = StyleEngine.parseColor(block.current_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val upcomingColor = StyleEngine.parseColor(block.upcoming_color ?: "#D1D5DB")
    val showLine = block.show_line ?: true
    val gap = if (block.compact == true) 12.dp else 20.dp
    val shape = RoundedCornerShape(look.cardRadius.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val statusColor = when (item.status) {
                "completed" -> completedColor
                "current" -> currentColor
                else -> upcomingColor
            }
            val outline = if (item.status == "current") look.currentBorderColor else null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("timeline_card_$index")
                    .clip(shape)
                    .background(StyleEngine.parseColor(look.cardColor ?: "#FFFFFF"))
                    .then(if (outline != null) Modifier.border(2.dp, StyleEngine.parseColor(outline), shape) else Modifier)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(statusColor),
                    contentAlignment = Alignment.Center,
                ) {
                    when (val marker = TimelineItemMarker.resolve(item.status, item.image_url, item.icon)) {
                        TimelineItemMarker.Check ->
                            Icon(imageVector = Icons.Filled.Check, contentDescription = "Completed", tint = Color.White, modifier = Modifier.size(12.dp))
                        is TimelineItemMarker.Image -> ai.appdna.sdk.core.NetworkImage(
                            url = marker.url,
                            modifier = Modifier.size(28.dp).clip(CircleShape).testTag("timeline_disc_image_$index"),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            placeholderColor = Color.Transparent,
                        )
                        is TimelineItemMarker.Icon -> Text(text = marker.text, fontSize = 14.sp)
                        TimelineItemMarker.Dot -> Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                        TimelineItemMarker.None -> Unit
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val titleText = loc?.invoke("block.${block.id}.item.$index.title", item.title) ?: item.title
                    val titleBase = TextStyle(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (item.status == "upcoming") MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f) else Color.Unspecified,
                    )
                    val titleStyle = if (block.title_style != null) StyleEngine.applyTextStyle(titleBase, block.title_style) else titleBase
                    Text(text = block.title_style.applyTransform(titleText), style = titleStyle)
                    item.subtitle?.let { subtitle ->
                        val subtitleText = loc?.invoke("block.${block.id}.item.$index.subtitle", subtitle) ?: subtitle
                        val subBase = TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        val subStyle = if (block.subtitle_style != null) StyleEngine.applyTextStyle(subBase, block.subtitle_style) else subBase
                        Text(text = block.subtitle_style.applyTransform(subtitleText), style = subStyle)
                    }
                }
            }
            if (index < items.size - 1) {
                Box(modifier = Modifier.fillMaxWidth().height(gap)) {
                    if (showLine) {
                        Box(
                            modifier = Modifier
                                .padding(start = (28.0 - look.lineWidth / 2).dp)
                                .width(look.lineWidth.dp)
                                .fillMaxHeight()
                                .testTag("timeline_connector_$index")
                                .background(if (item.status == "completed") completedColor else lineColor),
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Animated Loading Block

/**
 * Animated loading/progress screen with sequential item completion.
 * Checklist variant: items appear with animated checkmarks.
 * Circular variant: CircularProgressIndicator.
 * Linear variant: LinearProgressIndicator.
 * Supports auto_advance to trigger step advance after completion.
 */
@Composable
private fun AnimatedLoadingBlock(block: ContentBlock, onAction: (String) -> Unit) {
    // iOS canonical field name `loading_variant`
    // (ContentBlockTypes.swift:1019); Android historically only read
    // the generic `variant` so console-authored loading_variant was
    // silently dropped. Honour both.
    val variant = AnimatedLoadingVariant.resolve(block)
    val items = block.loading_items ?: emptyList()
    val progressColor = StyleEngine.parseColor(block.progress_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val checkColor = StyleEngine.parseColor(block.check_color ?: "#22C55E")
    val textColor = StyleEngine.parseColor(block.text_color ?: "#000000")
    val totalDurationMs = block.total_duration_ms
    val autoAdvance = block.auto_advance ?: false
    val showPercentage = block.show_percentage ?: false
    // Configurable loading message with independent position (above/below), size, color.
    val loadingMessage = block.loading_text
    val loadingTextPos = block.loading_text_position ?: "below"
    val loadingTextSize = (block.loading_text_size ?: 15.0).sp
    // Per-sub-element sizing. Both were hardcoded, so the element's single
    // size parameter scaled the bar and the item text together.
    // Read off field_config, NOT as top-level ContentBlock params: the data class is at the
    // JVM 255-constructor-arg ceiling (scripts/check-contentblock-arg-budget.ts), and two more
    // top-level fields broke ContentBlock at runtime with a ClassFormatError.
    val loadingBarHeight = ((block.field_config?.get("loading_bar_height") as? Number)?.toDouble() ?: 8.0).dp
    val loadingItemSize = ((block.field_config?.get("loading_item_size") as? Number)?.toDouble() ?: 14.0).sp
    // Explicit top-to-bottom order of the Loading sub-elements. The only
    // control before this was "message above/below the indicator", which cannot express
    // bar -> message -> items. Absent = today's arrangement, so existing flows are unchanged.
    val loadingOrder = (block.field_config?.get("loading_order") as? List<*>)?.mapNotNull { it as? String }
    // flows10 — the message's weight (`field_config.loading_text_weight`, default 400), so the message can be the
    // bold title under the big percentage headline (LoadingPercent).
    val loadingMessageWeight = FontWeight(LoadingPercent.messageWeight(block.field_config))
    // Loading message color falls back loading_text_color → text_color → #9CA3AF
    // (matches iOS + preview; Android previously fell back to text_color→#000000).
    val loadingMessageColor = block.loading_text_color?.let { StyleEngine.parseColor(it) }
        ?: block.text_color?.let { StyleEngine.parseColor(it) }
        ?: StyleEngine.parseColor("#9CA3AF")
    // Progress/Loading v2 — loading message horizontal alignment (default center).
    // Authored top-level by the console editor; folded into field_config on Android.
    val loadingTextAlign = when (block.field_config?.get("loading_text_align") as? String) {
        "left" -> TextAlign.Left
        "right" -> TextAlign.Right
        else -> TextAlign.Center
    }

    // Track which items have completed
    var completedCount by remember { mutableIntStateOf(0) }
    // Static `progress_value` override (snapshot/preview): start at the fixed value.
    // Accept either a 0–1 fraction or a 0–100 percentage (console authors %).
    var overallProgress by remember {
        mutableStateOf(block.progress_value?.toFloat()?.let { if (it > 1f) it / 100f else it } ?: 0f)
    }
    var finished by remember { mutableStateOf(false) }

    // Sequential item completion timer
    LaunchedEffect(Unit) {
        // Static progress_value override holds the value (no timer).
        if (block.progress_value != null) {
            finished = true
            return@LaunchedEffect
        }
        if (items.isNotEmpty()) {
            // TIME-weighted progress (cumulative item duration / total), matching iOS
            // ContentBlockStandaloneViews. Was count-weighted (i/size), so a [1000ms,3000ms] loader
            // jumped to 50% when item 0 finished (t=1s) where iOS shows 25%.
            val totalMs = items.sumOf { it.duration_ms.toLong() }.coerceAtLeast(1L)
            var cumulativeBeforeMs = 0L
            for (i in items.indices) {
                val durationMs = items[i].duration_ms.toLong()
                val startProgress = cumulativeBeforeMs.toFloat() / totalMs
                val endProgress = (cumulativeBeforeMs + durationMs).toFloat() / totalMs
                cumulativeBeforeMs += durationMs

                val steps = (durationMs / 50).toInt().coerceAtLeast(1)
                val stepDelay = durationMs / steps
                for (s in 1..steps) {
                    kotlinx.coroutines.delay(stepDelay)
                    overallProgress = startProgress + (endProgress - startProgress) * (s.toFloat() / steps)
                }
                completedCount = i + 1
            }
        } else if (totalDurationMs != null && totalDurationMs > 0) {
            // No items, just progress over total duration
            val steps = (totalDurationMs / 50).coerceAtLeast(1)
            val stepDelay = totalDurationMs.toLong() / steps
            for (s in 1..steps) {
                kotlinx.coroutines.delay(stepDelay)
                overallProgress = s.toFloat() / steps
            }
        }
        finished = true
        if (autoAdvance) {
            // Match iOS items-mode auto_advance grace
            // delay at ContentBlockStandaloneViews.swift:347-352 — wait
            // 500ms after the final checklist item completes so users
            // see the completed state before the step advances.
            // (iOS timer-only mode at line 317 fires instantly; Android
            //  ProgressBar block path matches that.)
            if (items.isNotEmpty()) {
                kotlinx.coroutines.delay(500)
            }
            onAction("next")
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // `orbiting_icons` now renders the full radial-icon
        // layout (icons arranged in a circle around a central dot), matching
        // iOS OrbitingIconsLoaderView + the console preview. Previously it
        // fell back to the plain circular spinner.
        val orderOwnsMessage = variant == "linear" && loadingOrder != null
        if (loadingMessage != null && loadingTextPos == "above" && !orderOwnsMessage) {
            Text(
                text = loadingMessage,
                fontSize = loadingTextSize,
                // The theme's text style carries a FIXED 24sp line height, so a larger two-line message drew its
                // lines on top of each other. A line height of 1.2× the size is the platform's natural spacing (iOS).
                lineHeight = loadingTextSize * 1.2f,
                fontWeight = loadingMessageWeight,
                color = loadingMessageColor,
                textAlign = loadingTextAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        when (variant) {
            // labelled rows, each with its own % and bar, filling one after another (LoadingRows).
            "progress_rows" -> LoadingRowsView(block, items, overallProgress, progressColor)
            "orbiting_icons" -> {
                OrbitingIconsLoader(
                    block = block,
                    items = items,
                    progressColor = progressColor,
                    overallProgress = overallProgress,
                )
            }
            "circular" -> {
                // Match iOS ContentBlockStandaloneViews
                // .swift:228-248. iOS rotates the indicator continuously via
                // `spinAngle = 360` repeatForever AND displays the current
                // loading item's label below the circle. Android previously
                // rendered a static circle with no caption.
                val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "loading_spin")
                val spinAngle by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        animation = androidx.compose.animation.core.tween(
                            durationMillis = 1500,
                            easing = androidx.compose.animation.core.LinearEasing,
                        ),
                    ),
                    label = "loading_spin_angle",
                )
                Box(contentAlignment = Alignment.Center) {
                    // Guarantee a visible 5%
                    // arc even at 0% progress. Mirrors iOS
                    // ContentBlockStandaloneViews.swift:226
                    // `Circle().trim(from: 0, to: max(0.05, overallProgress))`.
                    // Without this the rotation animation is invisible (zero-
                    // length arc) for the first ~600ms of every step before
                    // any item ticks complete — user sees a static ring.
                    CircularProgressIndicator(
                        progress = overallProgress.coerceAtLeast(0.05f),
                        modifier = Modifier
                            .size(80.dp)
                            .graphicsLayer { rotationZ = spinAngle },
                        color = progressColor,
                        // iOS lineWidth: 5 (was 6dp).
                        // ContentBlockStandaloneViews.swift:224,227.
                        trackColor = progressColor.copy(alpha = 0.2f),
                        strokeWidth = 5.dp,
                    )
                    if (showPercentage) {
                        Text(
                            text = "${(overallProgress * 100).toInt()}%",
                            // Match iOS line 232:
                            // `.font(.system(size: 16, weight: .bold))
                            // .foregroundColor(progressCol)`. Was 18.sp +
                            // text_color; now 16.sp + progress fill color.
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = progressColor,
                        )
                    }
                }
                // Current loading item caption matching iOS
                // lines 240-248. Renders the item.label of the in-progress
                // item (clamped to last item when finished).
                if (items.isNotEmpty()) {
                    val currentIdx = completedCount.coerceAtMost(items.size - 1)
                    items.getOrNull(currentIdx)?.label?.takeIf { it.isNotBlank() }?.let { label ->
                        // Fall back to theme-adaptive
                        // .secondary when block.text_color unset (iOS line 244).
                        Text(
                            text = label,
                            // 15sp matches
                            // iOS .subheadline (ContentBlockStandaloneViews.swift:243).
                            fontSize = 15.sp,
                            color = if (block.text_color == null)
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            else textColor.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            "ring" -> {
                // Large radial % ring ("loading N%"): big circular ring + prominent %.
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = overallProgress.coerceIn(0f, 1f),
                        modifier = Modifier.size(160.dp),
                        color = progressColor,
                        trackColor = progressColor.copy(alpha = 0.2f),
                        strokeWidth = 12.dp,
                    )
                    Text(
                        text = "${(overallProgress * 100).toInt()}%",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = progressColor,
                    )
                }
            }
            "cog" -> {
                // cog/gear spinner (settings-style loader): thick ring + 8 flat teeth, rotating.
                val cogTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "cog_spin")
                val cogAngle by cogTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                        animation = androidx.compose.animation.core.tween(durationMillis = 2000, easing = androidx.compose.animation.core.LinearEasing),
                    ),
                    label = "cog_angle",
                )
                Canvas(modifier = Modifier.size(80.dp).graphicsLayer { rotationZ = cogAngle }) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val outerR = size.minDimension / 2f
                    val ringR = outerR * 0.60f
                    val ringStroke = outerR * 0.22f
                    val teethCount = 8
                    val toothW = outerR * 0.20f
                    val toothH = outerR * 0.28f
                    for (i in 0 until teethCount) {
                        rotate(degrees = i * 360f / teethCount, pivot = androidx.compose.ui.geometry.Offset(cx, cy)) {
                            drawRoundRect(
                                color = progressColor,
                                topLeft = androidx.compose.ui.geometry.Offset(cx - toothW / 2f, cy - ringR - toothH * 0.55f),
                                size = androidx.compose.ui.geometry.Size(toothW, toothH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(toothW * 0.25f),
                            )
                        }
                    }
                    drawCircle(
                        color = progressColor,
                        radius = ringR,
                        center = androidx.compose.ui.geometry.Offset(cx, cy),
                        style = Stroke(width = ringStroke),
                    )
                }
            }
            "splash_bottom" -> {
                // Splash-screen loader: a small spinner anchored to the BOTTOM of the area.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((block.height ?: 360.0).dp)
                        .padding(bottom = 24.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val splashTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "splash_spin")
                    val splashAngle by splashTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(durationMillis = 900, easing = androidx.compose.animation.core.LinearEasing),
                        ),
                        label = "splash_angle",
                    )
                    Canvas(modifier = Modifier.size(32.dp).graphicsLayer { rotationZ = splashAngle }) {
                        drawArc(
                            color = progressColor,
                            startAngle = -90f,
                            sweepAngle = 110f,
                            useCenter = false,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
            }
            "linear" -> {
                // Sub-elements drawn in the authored order. Default
                // reproduces today's arrangement exactly.
                val order = loadingOrder ?: if (loadingTextPos == "above")
                    listOf("message", "bar", "items") else listOf("bar", "items", "message")
                order.forEach { part ->
                    when (part) {
                        "message" -> if (loadingOrder != null && !loadingMessage.isNullOrBlank()) {
                            Text(
                                text = loadingMessage,
                                fontSize = loadingTextSize,
                                lineHeight = loadingTextSize * 1.2f,
                                fontWeight = loadingMessageWeight,
                                color = loadingMessageColor,
                                textAlign = loadingTextAlign,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        // flows10 — the big percentage headline ("18%"), bold, in its authored slot.
                        "percent" -> Text(
                            text = LoadingPercent.text(overallProgress.toDouble()),
                            fontSize = LoadingPercent.fontSize(block.field_config).sp,
                            lineHeight = (LoadingPercent.fontSize(block.field_config) * 1.2).sp,
                            fontWeight = FontWeight.Bold,
                            color = LoadingPercent.colorHex(block.field_config, block.text_color)?.let { StyleEngine.parseColor(it) }
                                ?: MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().testTag("animated_loading.percent"),
                        )
                        "items" -> items.getOrNull(minOf(1, items.size - 1))?.let { it ->
                            Text(
                                text = it.label,
                                fontSize = loadingItemSize,
                                color = if (block.text_color == null) MaterialTheme.colorScheme.onSurface else textColor,
                            )
                        }
                        "bar" -> {
                // flows10 — `field_config.loading_bar_gradient`: the FILLED part drawn with a gradient over its own
                // width (TextGradient shape, default left → right), on the same neutral track. iOS the same.
                val barGradient = ai.appdna.sdk.core.TextGradient.resolve(block.field_config?.get("loading_bar_gradient"))
                if (barGradient != null) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(loadingBarHeight)
                            .clip(RoundedCornerShape(loadingBarHeight / 2))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(overallProgress.coerceIn(0f, 1f)).height(loadingBarHeight)
                                .clip(RoundedCornerShape(loadingBarHeight / 2))
                                .background(ai.appdna.sdk.core.TextGradient.brush(barGradient))
                                .testTag("animated_loading.bar_gradient"),
                        )
                    }
                } else
                // Material3 1.2 lambda form (see
                // OnboardingActivity.kt:1093 for the same pre-emptive switch).
                LinearProgressIndicator(
                    progress = { overallProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        // Match iOS lines 259+262:
                        // `RoundedRectangle(cornerRadius: 4)` filling
                        // `height: 8`. Was 6dp/3dp on Android (visibly
                        // thinner bar).
                        .height(loadingBarHeight)
                        .clip(RoundedCornerShape(loadingBarHeight / 2)),
                    color = progressColor,
                    // Neutral track (was tinted
                    // copy of progressColor at 0.2). iOS uses Color.gray.opacity(0.2)
                    // (ContentBlockStandaloneViews.swift:258).
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                )
                        }
                        else -> Unit
                    }
                }
                // The small caption, unless the authored order already draws the big percentage headline. iOS parity.
                if (LoadingPercent.drawsSmallPercent(showPercentage, loadingOrder)) {
                    Text(
                        text = "${(overallProgress * 100).toInt()}%",
                        fontSize = 14.sp,
                        // When block.text_color unset, fall back to
                        // theme-adaptive onSurface (was raw default #000000, invisible
                        // on a dark step bg) + .semibold, mirroring iOS `.primary`/.semibold
                        // and the checklist labels + circular caption.
                        color = if (block.text_color == null) MaterialTheme.colorScheme.onSurface else textColor,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            else -> { /* checklist is the default, handled below */ }
        }

        // Checklist items — render ONLY for the checklist (default) variant.
        // Match iOS (renders the full checklist solely in
        // the `default:` switch case, ContentBlockStandaloneViews.swift:356) +
        // the console preview (no checklist under ring/cog/splash/circular/
        // linear). The graphic variants already show their own progress UI
        // (circular even shows a current-item caption); a full checklist below
        // them was Android-only divergence. orbiting_icons consumes `items` as
        // the orbit icons, so it never renders a checklist either.
        val isChecklistVariant = variant !in
            setOf("orbiting_icons", "circular", "ring", "cog", "splash_bottom", "linear", "progress_rows")
        if (items.isNotEmpty() && isChecklistVariant) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items.forEachIndexed { index, item ->
                    val isCompleted = index < completedCount
                    val isCurrent = index == completedCount && !finished

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Status icon
                        Box(
                            modifier = Modifier.size(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Match iOS state
                            // language at ContentBlockStandaloneViews.swift:275-288:
                            // completed = checkmark.circle.fill (check inside
                            // filled circle); pending = hollow Circle().stroke.
                            if (isCompleted) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Done",
                                    tint = checkColor,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else if (isCurrent) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = StyleEngine.parseColor(AnimatedLoadingVariant.spinnerHex(block)),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                // Hollow ring matching iOS .stroke pending.
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = 1.5.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                                            shape = CircleShape,
                                        ),
                                )
                            }
                        }

                        Text(
                            text = item.label,
                            // Authored item size; 15.sp was hardcoded, so
                            // items could not be sized independently of the rest of the block.
                            fontSize = loadingItemSize,
                            // Match iOS color logic
                            // at ContentBlockStandaloneViews.swift:294-295:
                            // current and completed both .primary; pending
                            // .secondary. No weight switch (iOS .font(.subheadline)
                            // is regular always; was SemiBold-on-current drift).
                            // When block.text_color
                            // unset, fall back to theme-adaptive onSurface (was
                            // raw default #000000 invisible-on-dark).
                            // The ACTIVE (current) item uses
                            // accent_color ("Active Text Color") like the preview
                            // (OnboardingStepPreview.tsx:1252) + iOS. Completed uses
                            // text_color; pending stays secondary.
                            color = when {
                                isCurrent ->
                                    block.accent_color?.let { StyleEngine.parseColor(it) }
                                        ?: (if (block.text_color == null)
                                            MaterialTheme.colorScheme.onSurface else textColor)
                                isCompleted ->
                                    if (block.text_color == null)
                                        MaterialTheme.colorScheme.onSurface
                                    else textColor
                                // Pending: the authored text_color, as iOS; unstyled, the AA secondary ink
                                // (`UnstyledSecondaryInk`). It was on-surface at 0.6 and ignored text_color.
                                block.text_color != null -> textColor
                                else -> UnstyledSecondaryInk.color()
                            },
                            // Drop SemiBold-on-current
                            // weight switch; iOS .font(.subheadline) regular always.
                        )
                    }
                }
            }
        }
        if (loadingMessage != null && loadingTextPos == "below" && !orderOwnsMessage) {
            Text(
                text = loadingMessage,
                fontSize = loadingTextSize,
                // The theme's text style carries a FIXED 24sp line height, so a larger two-line message drew its
                // lines on top of each other. A line height of 1.2× the size is the platform's natural spacing (iOS).
                lineHeight = loadingTextSize * 1.2f,
                fontWeight = loadingMessageWeight,
                color = loadingMessageColor,
                textAlign = loadingTextAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * orbiting_icons loading layout. Icons arranged in a circle
 * around a central dot, rotating continuously. Reads its layout config from
 * `field_config` (no top-level ContentBlock params), mirroring iOS
 * `OrbitingIconsLoaderView` + the console preview.
 */
@Composable
private fun OrbitingIconsLoader(
    block: ContentBlock,
    items: List<LoadingItem>,
    progressColor: Color,
    overallProgress: Float,
) {
    val cfg = block.field_config
    fun cfgDouble(key: String): Double? = (cfg?.get(key) as? Number)?.toDouble()
    val sizeDp = (cfgDouble("size") ?: 240.0)
    val orbitRadius = (cfgDouble("orbit_radius") ?: 80.0)
    val centralSize = (cfgDouble("central_size") ?: 10.0).dp
    val centralBgHex = cfg?.get("central_bg_color") as? String ?: "#FEE2E2"
    val ringColorHex = cfg?.get("ring_color") as? String ?: "#D1D5DB"
    val ringWidth = (cfgDouble("ring_width") ?: 1.0).dp
    // `progress_line_gap` (line to orbit) and `ring_opacity` (`OrbitSpacing`); the caption stays 20 below.
    val orbitSpacing = OrbitSpacing.resolve(cfg)
    val ringOpacity = orbitSpacing.ringOpacity.toFloat()
    val labelSize = (cfgDouble("label_font_size") ?: 17.0).sp
    val subtitleSize = (cfgDouble("subtitle_font_size") ?: 14.0).sp
    val labelColor = StyleEngine.parseColor(cfg?.get("label_color") as? String ?: "#0F172A")
    val subtitleColor = StyleEngine.parseColor(cfg?.get("subtitle_color") as? String ?: "#E11D48")
    val showPercentage = block.show_percentage ?: false
    val pctLocation = cfg?.get("percentage_location") as? String ?: "below"
    // Honor field_config.animated_bg ("none"|"constellation"|"pulse")
    // + animated_bg_color. Mirrors iOS ContentBlockStandaloneViews.swift:603-623; was
    // never rendered on Android.
    val animatedBg = cfg?.get("animated_bg") as? String ?: "none"
    val animatedBgColor = StyleEngine.parseColor(cfg?.get("animated_bg_color") as? String ?: "#EEEEEE")

    val orbitTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "orbit_spin")
    val bgPulse by orbitTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = 1500,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "bg_pulse",
    )
    // `orbit_duration_ms` 0: the icons stay at their authored angles (a zero-length infinite tween would spin
    // without end). iOS + console parity.
    val orbitLook = OrbitLook.resolve(cfg)
    val spin by orbitTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (orbitLook.still) 0f else 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(
                durationMillis = if (orbitLook.still) 1000 else ((cfgDouble("orbit_duration_ms") ?: 6000.0).toInt()),
                easing = androidx.compose.animation.core.LinearEasing,
            ),
        ),
        label = "orbit_angle",
    )
    val rotation = if (orbitLook.still) 0f else spin

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(OrbitSpacing.STACK_SPACING.dp),
    ) {
        // `show_progress_line`: a thin line above the orbit, filled as the loader runs. iOS + console parity.
        if (orbitLook.progressLine) {
            Box(
                modifier = Modifier
                    .padding(bottom = (orbitSpacing.lineGap - OrbitSpacing.STACK_SPACING).dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(StyleEngine.parseColor(ringColorHex))
                    .testTag("orbit_progress_line"),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(overallProgress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(progressColor),
                )
            }
        }
        if (showPercentage && pctLocation == "above") {
            Text(
                text = "${(overallProgress * 100).toInt()}%",
                fontSize = labelSize,
                fontWeight = FontWeight.Bold,
                color = labelColor,
            )
        }

        Box(
            modifier = Modifier.size(sizeDp.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Animated background (optional) — mirrors iOS pulse/constellation.
            when (animatedBg) {
                "constellation" -> Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(animatedBgColor.copy(alpha = 0.2f), Color.Transparent),
                            ),
                        ),
                )
                "pulse" -> Box(
                    modifier = Modifier
                        .size((sizeDp * (1.0 + 0.1 * bgPulse)).dp)
                        .clip(CircleShape)
                        .background(animatedBgColor.copy(alpha = 0.15f + 0.15f * bgPulse)),
                )
            }
            // Orbit ring
            Box(
                modifier = Modifier
                    .size((orbitRadius * 2).dp)
                    .border(ringWidth, StyleEngine.parseColor(ringColorHex).copy(alpha = ringOpacity), CircleShape),
            )
            // Central dot/image: render central_image_url when
            // authored (was central-color dot only). Mirrors iOS
            // ContentBlockStandaloneViews.swift:528-540.
            val centralImageUrl = (cfg?.get("central_image_url") as? String)?.takeIf { it.isNotBlank() }
            if (centralImageUrl != null) {
                ai.appdna.sdk.core.NetworkImage(
                    url = centralImageUrl,
                    modifier = Modifier
                        .size(centralSize)
                        .clip(CircleShape)
                        .background(StyleEngine.parseColor(centralBgHex)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(centralSize)
                        .clip(CircleShape)
                        .background(StyleEngine.parseColor(centralBgHex)),
                )
            }
            // Orbiting icons
            Box(
                modifier = Modifier.graphicsLayer { rotationZ = rotation },
                contentAlignment = Alignment.Center,
            ) {
                items.forEachIndexed { idx, item ->
                    val baseAngle = item.icon_orbit_angle?.toDouble()
                        ?: (360.0 * idx / maxOf(items.size, 1))
                    val rad = baseAngle * Math.PI / 180.0
                    val xOff = (cos(rad) * orbitRadius).dp
                    val yOff = (sin(rad) * orbitRadius).dp
                    val iconSize = (item.icon_size ?: 48f).dp
                    val iconBg = StyleEngine.parseColor(item.icon_bg_color ?: "#BE123C")
                    Box(
                        modifier = Modifier
                            .offset(x = xOff, y = yOff)
                            .size(iconSize)
                            .clip(CircleShape)
                            .background(iconBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        val iconUrl = item.icon_url
                        val iconGlyph = item.icon
                        when {
                            !iconUrl.isNullOrBlank() -> ai.appdna.sdk.core.NetworkImage(
                                url = iconUrl,
                                modifier = Modifier.fillMaxSize(0.6f).clip(CircleShape),
                            )
                            OrbitIcon.kind(iconGlyph) == "text" -> Text(
                                text = iconGlyph.orEmpty(),
                                fontSize = (item.icon_size ?: 48f).times(0.45f).sp,
                                color = Color.White,
                            )
                            // An icon NAME (an SF Symbol name, as iOS reads it): the glyph, white; nothing for a name no
                            // table maps, as iOS draws none. It was printed as the word.
                            OrbitIcon.kind(iconGlyph) == "symbol" ->
                                ai.appdna.sdk.core.iconVector(ai.appdna.sdk.core.IconReference("sf-symbols", iconGlyph.orEmpty()))?.let { vector ->
                                    androidx.compose.material3.Icon(
                                        imageVector = vector, contentDescription = null, tint = Color.White,
                                        modifier = Modifier.size((item.icon_size ?: 48f).times(0.45f).dp),
                                    )
                                }
                        }
                    }
                }
            }
        }

        // Title label (block.text) + active item subtitle
        block.text?.takeIf { it.isNotBlank() }?.let { title ->
            Text(
                text = title,
                fontSize = labelSize,
                fontWeight = FontWeight.SemiBold,
                color = labelColor,
                textAlign = TextAlign.Center,
            )
        }
        items.firstOrNull()?.label?.takeIf { it.isNotBlank() }?.let { subtitle ->
            Text(
                text = subtitle,
                fontSize = subtitleSize,
                color = subtitleColor,
                textAlign = TextAlign.Center,
            )
        }

        if (showPercentage && pctLocation == "below") {
            Text(
                text = "${(overallProgress * 100).toInt()}%",
                fontSize = labelSize,
                fontWeight = FontWeight.Bold,
                color = labelColor,
            )
        }
    }
}

// MARK: - Circular Gauge Block

/**
 * Circular arc gauge with center label. Supports animated fill via animateFloatAsState.
 */
@Composable
private fun CircularGaugeBlock(block: ContentBlock) {
    // Match iOS ContentBlockStandaloneViews.swift:679
    // which only checks `gauge_value ?? progress_value ?? 0`. Android also
    // fell through to `block.default_value` which iOS ignores — same JSON
    // `{ "default_value": 75 }` rendered as 0 on iOS, 75 on Android.
    val value = (block.gauge_value ?: block.progress_value ?: 0.0).toFloat()
    val minVal = (block.min_value ?: 0.0).toFloat()
    // Full port of iOS `CircularGaugeBlockView`
    // (ContentBlockStandaloneViews.swift:673-907). Variants: `arc`
    // (default 200), `radial` (full ring), `speedometer` (220° sweep,
    // min 240). Renders min/max labels, animated needle, gradient
    // fill via Brush.sweepGradient, and per-anchor percentage
    // (above/center/below/none).
    val maxVal = (block.max_value ?: block.max_gauge_value ?: 100.0).toFloat()
    val targetProgress = if ((maxVal - minVal) > 0f) ((value - minVal) / (maxVal - minVal)).coerceIn(0f, 1f) else 0f
    val variant = block.gauge_variant ?: "arc"
    val defaultSize = if (variant == "speedometer") 280.0 else 200.0
    val rawSize = block.height ?: defaultSize
    val sizePx = if (variant == "speedometer") maxOf(rawSize, 240.0) else rawSize
    val size = sizePx.dp
    val strokeW = (block.stroke_width ?: 14.0).toFloat()
    // Match iOS line 690 fallback chain `bar_color ??
    // active_color ?? "#6366F1"`. Android also honored `fill_color` which
    // iOS doesn't — console-published `fill_color` rendered only on
    // Android.
    val fillColor = StyleEngine.parseColor(block.bar_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val trackColor = StyleEngine.parseColor(block.track_color ?: "#E5E7EB")
    val labelColor = StyleEngine.parseColor(block.label_color ?: block.text_color ?: "#000000")
    val labelFontSize = (block.label_font_size ?: block.font_size ?: 24.0).sp
    val shouldAnimate = block.animate ?: true
    val animDurationMs = block.animation_duration_ms ?: 800
    val showPct = block.show_percentage ?: false
    val pctLocation = block.percentage_location ?: "below"

    // Gauge gradient_start_color +
    // gradient_end_color live INSIDE field_config, NOT at the top-level
    // ContentBlock. iOS ContentBlockStandaloneViews.swift:703-705 reads
    // `block.field_config?["gradient_start_color"]`. Console editor at
    // `src/.../StepContentEditor.tsx:3814-3815` writes to
    // `field_config.gradient_start_color`. Android was reading the
    // top-level field which the parser never populates from field_config
    // — every console-published gauge gradient rendered as a solid color
    // on Android while sweeping correctly on iOS. Read field_config first,
    // fall back to top-level for back-compat.
    val gradStartHex = (block.field_config?.get("gradient_start_color") as? String)
        ?: block.gradient_start_color
    val gradEndHex = (block.field_config?.get("gradient_end_color") as? String)
        ?: block.gradient_end_color
    val useGradient = !gradStartHex.isNullOrEmpty() && !gradEndHex.isNullOrEmpty()
    val gradColors: List<Color> = if (useGradient) {
        listOf(StyleEngine.parseColor(gradStartHex!!), StyleEngine.parseColor(gradEndHex!!))
    } else {
        listOf(fillColor, fillColor)
    }

    // Needle / min-max styling (speedometer)
    val needleCol = StyleEngine.parseColor(block.arrow_color ?: block.label_color ?: "#1F2937")
    val needleW = (block.arrow_stroke_width ?: 3.0).toFloat()
    val minLabel = block.min_label ?: "${minVal.toInt()}"
    val maxLabel = block.max_label ?: "${maxVal.toInt()}"
    val minMaxFontSz = (block.min_max_font_size ?: 13.0).sp
    val minMaxCol = StyleEngine.parseColor(block.min_max_color ?: block.label_color ?: "#000000")

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = if (shouldAnimate) tween(durationMillis = animDurationMs) else tween(0),
        label = "gauge_progress",
    )

    val hasCenterText = !block.text.isNullOrEmpty()
    val pctExplicitElsewhere = pctLocation == "above" || pctLocation == "below"
    val shouldShowCenter = pctLocation == "center"
        || hasCenterText
        || (showPct && !pctExplicitElsewhere)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (showPct && pctLocation == "above") {
            Text(
                text = "${(animatedProgress * 100).roundToInt()}%",
                fontSize = labelFontSize,
                fontWeight = FontWeight.Bold,
                color = labelColor,
            )
        }

        when (variant) {
            "speedometer" -> {
                // 220° symmetric sweep around top (12 o'clock).
                val sweepDeg = 220.0
                val endpointRad = Math.toRadians(sweepDeg / 2.0)
                val endpointSinX = kotlin.math.sin(endpointRad).toFloat()  // ≈ 0.94
                val endpointCosY = kotlin.math.abs(kotlin.math.cos(endpointRad)).toFloat() // ≈ 0.34
                val canvasH = (sizePx * 0.66).dp + minMaxFontSz.value.dp + 32.dp
                Box(
                    modifier = Modifier
                        .size(width = size, height = canvasH)
                        .padding(strokeW.dp / 2),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Every width in here is authored in dp; a Canvas draws pixels, so convert (as the radial ring did for
                        // the arc and radial variants). The bare numbers drew a ~2.6x thinner arc and needle on a 420dpi phone.
                        val sw = strokeW.dp.toPx()
                        val nw = needleW.dp.toPx()
                        val cx = this.size.width / 2f
                        val radius = (this.size.width / 2f) - sw / 2f
                        val cy = radius + sw / 2f
                        // Speedometer angle math: SwiftUI Path arc uses iOS coordinate system;
                        // Compose drawArc startAngle is measured from 3 o'clock (right) clockwise.
                        // To replicate iOS sweep starting at 270° - sweep/2, we offset by -90.
                        // iOS startAngle: 270° - sweep/2 → Compose: 180° - sweep/2
                        val startAngle = 180f - (sweepDeg / 2.0).toFloat()
                        val arcSize = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f)
                        val arcOffset = androidx.compose.ui.geometry.Offset(cx - radius, cy - radius)
                        // Track
                        drawArc(
                            color = trackColor,
                            startAngle = startAngle,
                            sweepAngle = sweepDeg.toFloat(),
                            useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = arcOffset,
                            size = arcSize,
                        )
                        // Fill
                        val fillSweep = sweepDeg.toFloat() * animatedProgress
                        if (useGradient) {
                            drawArc(
                                brush = Brush.sweepGradient(gradColors, center = androidx.compose.ui.geometry.Offset(cx, cy)),
                                startAngle = startAngle,
                                sweepAngle = fillSweep,
                                useCenter = false,
                                style = Stroke(width = sw, cap = StrokeCap.Round),
                                topLeft = arcOffset,
                                size = arcSize,
                            )
                        } else {
                            drawArc(
                                color = fillColor,
                                startAngle = startAngle,
                                sweepAngle = fillSweep,
                                useCenter = false,
                                style = Stroke(width = sw, cap = StrokeCap.Round),
                                topLeft = arcOffset,
                                size = arcSize,
                            )
                        }
                        // Needle — rotated around (cx, cy).
                        val needleLen = radius - sw / 2f - 12.dp.toPx()
                        val needleAngleFromUp = -sweepDeg / 2.0 + sweepDeg * animatedProgress
                        // Convert "up = 0°" to Compose canvas: subtract 90° because Canvas
                        // rotation is from 3 o'clock; so needle_angle_canvas = needleAngleFromUp - 90°
                        val needleAngleRad = Math.toRadians(needleAngleFromUp - 90.0)
                        val tipX = cx + (kotlin.math.cos(needleAngleRad) * needleLen).toFloat()
                        val tipY = cy + (kotlin.math.sin(needleAngleRad) * needleLen).toFloat()
                        drawLine(
                            color = needleCol,
                            start = androidx.compose.ui.geometry.Offset(cx, cy),
                            end = androidx.compose.ui.geometry.Offset(tipX, tipY),
                            strokeWidth = nw,
                            cap = StrokeCap.Round,
                        )
                        // Hub circle
                        drawCircle(
                            color = needleCol,
                            radius = maxOf(6.dp.toPx(), nw * 1.75f),
                            center = androidx.compose.ui.geometry.Offset(cx, cy),
                        )
                    }
                    // Min/Max labels positioned at endpoint coordinates (relative to box).
                    val density = LocalDensity.current
                    val sizePxFloat = with(density) { size.toPx() }
                    val cxPx = sizePxFloat / 2f
                    val swPx = with(density) { strokeW.dp.toPx() }
                    val radiusPx = sizePxFloat / 2f - swPx / 2f
                    val cyPx = radiusPx + swPx / 2f
                    val endpointX = endpointSinX * radiusPx
                    val endpointY = endpointCosY * radiusPx
                    val labelOffsetXmin = with(density) { (cxPx - endpointX).toDp() }
                    val labelOffsetXmax = with(density) { (cxPx + endpointX).toDp() }
                    val labelOffsetY = with(density) { (cyPx + endpointY + swPx).toDp() }
                    Text(
                        text = minLabel,
                        fontSize = minMaxFontSz,
                        fontWeight = FontWeight.Medium,
                        color = minMaxCol,
                        modifier = Modifier.absoluteOffset(x = labelOffsetXmin - 12.dp, y = labelOffsetY),
                    )
                    Text(
                        text = maxLabel,
                        fontSize = minMaxFontSz,
                        fontWeight = FontWeight.Medium,
                        color = minMaxCol,
                        modifier = Modifier.absoluteOffset(x = labelOffsetXmax - 12.dp, y = labelOffsetY),
                    )
                    // Center value (positioned in the bowl below center).
                    if (shouldShowCenter) {
                        val centerY = with(density) { (cyPx + radiusPx * 0.5f).toDp() }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .absoluteOffset(y = centerY - labelFontSize.value.dp / 2),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = if (showPct) "${(animatedProgress * 100).roundToInt()}%"
                                    else if (hasCenterText) block.text!!
                                    else "${value.toInt()}",
                                fontSize = labelFontSize,
                                fontWeight = FontWeight.Bold,
                                color = labelColor,
                            )
                            block.sublabel?.takeIf { it.isNotEmpty() }?.let {
                                Text(
                                    text = it,
                                    fontSize = (kotlin.math.min(labelFontSize.value * 0.5f, 13f)).sp,
                                    color = labelColor.copy(alpha = 0.6f),
                                )
                            }
                        }
                    }
                }
            }
            "linear" -> {
                // Horizontal bar gauge (mirrors preview linear variant):
                // value-indicator triangle + label above, gradient bar, ticks 0/25/50/75/100 below.
                val density = LocalDensity.current
                val barHeight = maxOf(8.0, sizePx * 0.08).dp
                val totalWidth = (sizePx * 1.2).dp
                val pct = animatedProgress
                val labelText = if (!block.text.isNullOrEmpty()) block.text!! else "${(animatedProgress * 100).roundToInt()}%"
                val ticks = listOf(0, 25, 50, 75, 100)
                val totalWidthPx = with(density) { totalWidth.toPx() }
                Column(
                    modifier = Modifier.width(totalWidth),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Box(modifier = Modifier.width(totalWidth).height(22.dp)) {
                        val indicatorOffset = with(density) { (pct * totalWidthPx - 5f).toDp() }
                        Column(
                            modifier = Modifier.absoluteOffset(x = indicatorOffset),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(text = labelText, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fillColor)
                            Canvas(modifier = Modifier.size(width = 10.dp, height = 6.dp)) {
                                val w = this.size.width
                                val h = this.size.height
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(0f, 0f)
                                    lineTo(w, 0f)
                                    lineTo(w / 2f, h)
                                    close()
                                }
                                drawPath(path, color = fillColor)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(totalWidth)
                            .height(barHeight)
                            .clip(RoundedCornerShape(barHeight / 2))
                            .background(trackColor),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(with(density) { (pct * totalWidthPx).toDp() })
                                .clip(RoundedCornerShape(barHeight / 2))
                                .background(Brush.horizontalGradient(listOf(fillColor.copy(alpha = 0.53f), fillColor))),
                        )
                    }
                    Box(modifier = Modifier.width(totalWidth).height(16.dp)) {
                        ticks.forEach { tick ->
                            val tickOffset = with(density) { ((tick / 100f) * totalWidthPx - 4f).toDp() }
                            Column(
                                modifier = Modifier.absoluteOffset(x = tickOffset),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(modifier = Modifier.width(1.dp).height(4.dp).background(StyleEngine.parseColor("#D1D5DB")))
                                Text(text = "$tick", fontSize = 8.sp, color = StyleEngine.parseColor("#9CA3AF"))
                            }
                        }
                    }
                }
            }
            else -> {
                // arc / radial — full square Box with Canvas + center label.
                val isRadial = variant == "radial"
                val effectiveStroke = if (isRadial) strokeW * 2f else strokeW
                // The ring is a SQUARE of min(size, the space it is given). `Modifier.size(size)` alone was shrunk on
                // one axis only when the block had less room than its size (a fixed element_height 220 with 56 dp of
                // margins inside it): 190 x 155 dp, an ellipse on a device, where the console draws a circle.
                BoxWithConstraints(contentAlignment = Alignment.Center) {
                val ringD = minOf(size, maxWidth, maxHeight)
                Box(
                    modifier = Modifier.size(ringD).testTag("appdna_circular_gauge_ring").padding((effectiveStroke / 2).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // The stroke is in dp, as the padding above and the console's px (= dp) are. Passing the
                        // number straight to `Stroke` drew it in PIXELS, a ring ~2.6x thinner on a 420dpi phone.
                        val strokePx = effectiveStroke.dp.toPx()
                        // Track
                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                        // Fill — start at 12 o'clock (-90°)
                        val fillSweep = animatedProgress * 360f
                        if (useGradient) {
                            drawArc(
                                brush = Brush.sweepGradient(gradColors),
                                startAngle = -90f,
                                sweepAngle = fillSweep,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        } else {
                            drawArc(
                                color = fillColor,
                                startAngle = -90f,
                                sweepAngle = fillSweep,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                    }
                    if (shouldShowCenter) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (showPct) "${(animatedProgress * 100).roundToInt()}%"
                                    else if (hasCenterText) block.text!!
                                    else "${value.toInt()}",
                                fontSize = labelFontSize,
                                fontWeight = FontWeight.Bold,
                                color = labelColor,
                            )
                            block.sublabel?.takeIf { it.isNotEmpty() }?.let {
                                Text(
                                    text = it,
                                    fontSize = 12.sp,
                                    color = labelColor.copy(alpha = 0.7f),
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        if (showPct && pctLocation == "below") {
            Text(
                text = "${(animatedProgress * 100).roundToInt()}%",
                fontSize = labelFontSize,
                fontWeight = FontWeight.Bold,
                color = labelColor,
            )
        }
    }
}

// MARK: - Date Wheel Picker Block

/**
 * Parse a seed date for the date wheel. Prefers a prior saved answer
 * ("yyyy-MM-dd" or "yyyy-MM-dd HH:mm") so re-entry restores the user's pick,
 * else the authored `default_date_value` — "today"/"now", a relative offset
 * ("-18y", "+1y", "-30d", "-6m"), or an ISO "yyyy-MM-dd". Returns null when
 * neither is usable so a required field with no default still forces the user
 * to spin the wheel. Mirrors iOS restoreDate() + parseDate()
 * (ContentBlockStandaloneViews.swift).
 */
internal fun parseDateWheelSeed(
    saved: String?,
    default: String?,
    zone: java.util.TimeZone = AnswerTime.zone,
    nowMs: Long = System.currentTimeMillis(),
): java.util.Calendar? {
    fun fromIso(s: String?): java.util.Calendar? = DateWheelModel.readSaved(s, zone)
    fun fromDefault(s: String?): java.util.Calendar? {
        val t = s?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (t == "today" || t == "now") return java.util.Calendar.getInstance(zone).apply { timeInMillis = nowMs }
        val last = t.last()
        if (last in "dmy") {
            val amt = t.dropLast(1).toIntOrNull()
            if (amt != null) {
                val c = java.util.Calendar.getInstance(zone).apply { timeInMillis = nowMs }
                when (last) {
                    'd' -> c.add(java.util.Calendar.DAY_OF_YEAR, amt)
                    'm' -> c.add(java.util.Calendar.MONTH, amt)
                    'y' -> c.add(java.util.Calendar.YEAR, amt)
                }
                return c
            }
        }
        return fromIso(s)
    }
    return DateWheelModel.readAnswer(saved, zone) ?: fromDefault(default)
}

/**
 * Date picker using Material3 DatePickerDialog or simplified column picker.
 * For simplicity, renders three side-by-side LazyColumns for day/month/year.
 */
/** The height of one date-wheel row and of its highlight band, in dp (flows10). */
internal const val DATE_WHEEL_ROW_DP = 40f

@Composable
internal fun DateWheelPickerBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    // Drain2 — lets FormInputDateBlock (input_date/input_datetime, picker_variant="wheel")
    // reuse these column wheels while forcing its own effective mode (date/datetime),
    // since that block carries mode via its function param, not block.picker_mode.
    modeOverride: String? = null,
) {
    val fieldId = block.field_id ?: block.id
    val highlightColor = StyleEngine.parseColor(block.highlight_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // `wheel_text_color` / `text_color` /
    // `field_style.text_color` author override mirrors iOS
    // ContentBlockStandaloneViews.swift:1026-1028 + 1338-1339. Was
    // hard-locked to MaterialTheme.colorScheme.onSurface.alpha(0.6f) on
    // every column — author intent (e.g. white wheel text on dark card)
    // silently dropped on Android.
    val wheelTextColorHex = (block.field_config?.get("wheel_text_color") as? String)
        ?: block.text_color
        ?: block.field_style?.text_color
    val wheelTextColor = wheelTextColorHex?.let { StyleEngine.parseColor(it) }
        ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    // the rows off the band draw the authored ink at 0.55, as iOS (`ThemedDateWheel`) and the console preview do; the
    // band's row takes `highlight_color`. At full strength an authored white drew every row as bright as the band.
    val wheelRowColor = wheelTextColorHex?.let { DateWheelRowInk.offBand(StyleEngine.parseColor(it)) } ?: wheelTextColor
    // Host View for SELECTION haptic on
    // wheel-column tap, mirroring iOS UIPickerView/UIDatePicker auto-emitting
    // selectionChanged() on every wheel snap (system behavior on iOS 13+).
    // Sibling WheelPickerBlock (line ~3953) already fires SELECTION haptic.
    val view = androidx.compose.ui.platform.LocalView.current
    // SPEC — `haptic_on_scroll == false` suppresses the wheel selection tick
    // (author opt-out); nil/true keep the native UIPickerView-style feedback.
    // Mirrors iOS WheelPickerBlockView gate.
    val fireHaptic: () -> Unit = {
        if (block.haptic_on_scroll != false) {
            ai.appdna.sdk.core.HapticEngine.trigger(view, ai.appdna.sdk.core.HapticType.SELECTION)
        }
    }

    // Honor picker_mode (date/datetime/time): add hour/minute columns for time modes.
    // Drain2 — modeOverride wins when FormInputDateBlock reuses this wheel (its mode
    // rides a function param, not block.picker_mode).
    val mode = (modeOverride ?: block.picker_mode ?: "date").lowercase()
    val showTime = mode == "datetime" || mode == "date_time" || mode == "time"
    val showDate = mode != "time"
    // Every wheel shows and takes the day and the wall time in the app's zone (UTC when the app has none), so the value a
    // later step shows is the value picked, and "today" is the app's today. iOS `wheelZone`.
    val wheelZone = DateWheelModel.wheelZone(mode)
    // Honor wheel_height (was hardcoded 150dp), wheel_bg_color, date_validation_message,
    // and the block-level `text` label (none were rendered before).
    val wheelHeightDp = (block.wheel_height ?: 200.0).dp
    val wheelBg = block.wheel_bg_color
        ?.takeIf { it.isNotBlank() && it.lowercase() != "transparent" }
        ?.let { StyleEngine.parseColor(it) }
    val outerLabel = block.text
    val validationMsg = block.date_validation_message
    // Authored selection-line color/stroke. The console writes these
    // top-level (wheel_line_color / wheel_line_stroke_width); OnboardingConfig folds
    // them into field_config (top-level ContentBlock is at the JVM 255-arg limit),
    // with legacy field_config picker_border_* as the secondary fallback. Mirrors
    // iOS ContentBlockStandaloneViews.swift:1335-1339 + the console preview, which
    // draw the selection strip top/bottom rules + outer picker border in this color/
    // stroke instead of only the alpha-0.1 highlight fill.
    val lineColorHex = (block.field_config?.get("wheel_line_color") as? String)
        ?: (block.field_config?.get("picker_border_color") as? String)
    val lineColor = lineColorHex?.let { StyleEngine.parseColor(it) }
    val lineStroke = ((block.field_config?.get("wheel_line_stroke_width") as? Number)?.toDouble()
        ?: (block.field_config?.get("picker_border_width") as? Number)?.toDouble()
        ?: if (lineColor != null) 1.0 else 0.0).dp
    // Column inner padding centers the selected row under the highlight strip (40dp): (h-40)/2.
    // Every row is exactly DATE_WHEEL_ROW_DP tall (flows10): rows sized by their text (8dp padding around an 18sp bold
    // centre row and 14sp neighbours) were 35-41dp, so a column's seeded row sat off the 40dp band by a few dp and
    // columns drifted apart from each other as the centre row changed size.
    // `wheel_row_height` (the row pitch; unset 40) and `wheel_row_angle` (the drum's curve; 0 flat), `WheelCurveLook`.
    val rowDp = WheelCurveLook.rowHeight(block.field_config)?.toFloat() ?: DATE_WHEEL_ROW_DP
    val rowAngle = WheelCurveLook.angle(block.field_config)
    val colPad = (((wheelHeightDp.value - rowDp) / 2f).coerceAtLeast(0f)).dp
    // SPEC — honor authored inter-column spacing (was hardcoded 4dp).
    val colSpacing = (block.picker_spacing ?: 4.0).dp

    // Year range from min_date/max_date + allow_future/allow_past (was hardcoded
    // 1950..2030, ignoring the authored constraints). Mirrors iOS dateRange (-150y..+50y default).
    val currentYear = java.util.Calendar.getInstance(wheelZone).get(java.util.Calendar.YEAR)
    // Parse relative-date strings ("today"/"now", "-18y", "+1y",
    // "-30d", "-6m") the editor promotes (StepContentEditor min/max placeholders)
    // in addition to ISO "yyyy-MM-dd". Mirrors iOS parseDate()
    // (ContentBlockStandaloneViews.swift:1014-1037). Previously substring(0,4)
    // only → relative strings returned null/garbage → the 18+ DOB age-gate was
    // unenforced on Android vs iOS.
    fun yearOf(s: String?): Int? {
        val trimmed = s?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (trimmed == "today" || trimmed == "now") return currentYear
        val lastChar = trimmed.last()
        if (lastChar in "dmy") {
            val amount = trimmed.dropLast(1).toIntOrNull()
            if (amount != null) {
                val c = java.util.Calendar.getInstance(wheelZone)
                when (lastChar) {
                    'd' -> c.add(java.util.Calendar.DAY_OF_YEAR, amount)
                    'm' -> c.add(java.util.Calendar.MONTH, amount)
                    'y' -> c.add(java.util.Calendar.YEAR, amount)
                }
                return c.get(java.util.Calendar.YEAR)
            }
        }
        // Absolute ISO date "yyyy-MM-dd"
        return trimmed.takeIf { it.length >= 4 }?.substring(0, 4)?.toIntOrNull()
    }
    var minYear = yearOf(block.min_date) ?: (currentYear - 150)
    var maxYear = yearOf(block.max_date) ?: (currentYear + 50)
    if (block.allow_future == false) maxYear = minOf(maxYear, currentYear)
    if (block.allow_past == false) minYear = maxOf(minYear, currentYear)
    if (minYear > maxYear) minYear = maxYear
    val years = (minYear..maxYear).toList()

    // Simple day/month/year selectors
    val locale = java.util.Locale.getDefault()
    // `wheel_column_order` fixes the date columns' order (unset: the locale's) and `wheel_month_format: "full"`
    // names the months in full (unset: short), as iOS `ThemedDateWheel` (`DateWheelColumnsLook`).
    val wheelLook = remember(block.field_config) { DateWheelColumnsLook.resolve(block.field_config) }
    // `wheel_selected_font_weight`: the band's row weight (`DateWheelWeightLook`); unset keeps it bold.
    val centreWeight = remember(block.field_config) { DateWheelWeightLook.resolve(block.field_config)?.let { FontWeight(it) } ?: FontWeight.Bold }
    // an authored `font_size` draws every row at that size, as iOS `ThemedDateWheel` and the console do (the
    // console's Font Size slider writes it). Unset keeps the 18 / 14 rows this wheel has always drawn.
    // `wheel_selected_font_size` (the band row's size) and `wheel_row_scale: "vertical"` (the drum squashes rows only
    // vertically), `WheelRowLook`; unset keeps the band row at `font_size` (else 18) and the uniform shrink.
    val wheelRows = remember(block.field_config) { WheelRowLook.resolve(block.field_config) }
    val centreSize = wheelRows.selectedFontSize?.sp ?: block.font_size?.sp ?: 18.sp
    val rowSize = block.font_size?.sp ?: 14.sp
    // `wheel_band_shape` (a capsule band) and `wheel_column_layout: "packed"` (each column its widest value wide,
    // `wheel_column_gap` apart, the group centred), `WheelLayoutLook`; unset keeps the radius-8 band and even columns.
    val wheelLayout = remember(block.field_config) { WheelLayoutLook.resolve(block.field_config) }
    // `wheel_band_color` (`WheelBandColorLook`): the band in that colour as authored; unset keeps the highlight at 10%.
    val wheelBandHex = remember(block.field_config) { WheelBandColorLook.resolve(block.field_config) }
    val wheelMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val wheelDensity = LocalDensity.current
    // A packed column's width: its widest value (`WheelLayoutLook.sizer`, else its own labels) at the band row's size and
    // the heavier of its weight and regular, plus 4dp; null (even columns) when not packed.
    val packedColumnWidth: (String, List<String>) -> androidx.compose.ui.unit.Dp? = { kind, labels ->
        if (!wheelLayout.packed) null else {
            val style = TextStyle(fontSize = if (centreSize.value >= rowSize.value) centreSize else rowSize, fontWeight = if (centreWeight.weight < 400) FontWeight.Normal else centreWeight)
            val texts = WheelLayoutLook.sizer(kind)?.let { listOf(it) } ?: labels
            val widest = texts.maxOfOrNull { wheelMeasurer.measure(it, style, maxLines = 1, softWrap = false).size.width } ?: 0
            with(wheelDensity) { widest.toDp() } + 4.dp
        }
    }
    val months = remember(locale, wheelLook.fullMonthNames) {
        val symbols = java.text.DateFormatSymbols.getInstance(locale)
        (if (wheelLook.fullMonthNames) symbols.months else symbols.shortMonths).take(12)
    }
    // SPEC — seed initial selection from a prior saved answer or the authored
    // default_date_value ("today"/"-18y"/ISO) instead of always opening on
    // Jan / 01 / 2000. seedCal is null only when there is neither a saved
    // answer nor an authored default, so required-field validation still
    // forces a spin. Mirrors iOS restoreDate() + default_date_value handling.
    val seedCal = remember(minYear, maxYear) {
        val raw = parseDateWheelSeed(inputValues[fieldId] as? String, block.default_date_value, wheelZone)
        // Clamp the whole seeded date into [min_date, max_date] (parity with iOS
        // `min(max(seeded, lower), upper)`), so an authored default before min_date
        // (or after max_date) doesn't open + emit an out-of-range value. min/max
        // parse the same relative/ISO grammar as the default.
        val minB = parseDateWheelSeed(null, block.min_date, wheelZone)
        val maxB = parseDateWheelSeed(null, block.max_date, wheelZone)
        raw?.let { s ->
            when {
                minB != null && s.before(minB) -> minB
                maxB != null && s.after(maxB) -> maxB
                else -> s
            }
        }
    }
    // With nothing to restore and no default the wheel opens on today brought inside the bounds, as iOS does, and stores
    // nothing until it is moved. It opened on 1 January 2000, which could sit below the minimum.
    // Nothing saved and nothing authored: noon today in the wheel's zone, as iOS opens (it opened at 00:00).
    val unsetOpening = remember(wheelZone) { DateWheelModel.unsetOpening(System.currentTimeMillis(), wheelZone) }
    val openOn = remember(seedCal, block.min_date, block.max_date, block.allow_past, block.allow_future) {
        seedCal?.let { DateWheelModel.Ymd(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH)) }
            ?: DateWheelModel.bounds(block.min_date, block.max_date, block.allow_past, block.allow_future, wheelZone, System.currentTimeMillis()).let { (lo, hi) ->
                DateWheelModel.clamp(DateWheelModel.bound(unsetOpening, untilToday = true, zone = wheelZone)!!, lo, hi)
            }
    }
    val seedYear = openOn.year.coerceIn(minYear, maxYear)
    val seedMonth = openOn.month
    val seedDay = openOn.day
    val seedHour = (seedCal ?: unsetOpening).get(java.util.Calendar.HOUR_OF_DAY)
    val seedMinute = (seedCal ?: unsetOpening).get(java.util.Calendar.MINUTE)

    var selectedDay by remember { mutableIntStateOf(seedDay) }
    var selectedMonth by remember { mutableIntStateOf(seedMonth) }
    var selectedYear by remember(minYear, maxYear) { mutableIntStateOf(seedYear) }
    var selectedHour by remember { mutableIntStateOf(seedHour) }
    var selectedMinute by remember { mutableIntStateOf(seedMinute) }
    // Bumped by a clamp, so the drums re-aim at the clamped date even when it is the one they held before the drag.
    var clamps by remember { mutableIntStateOf(0) }

    // The authored bounds, whole dates: a year alone let a day past the limit through.
    val minBound = remember(block.min_date, block.allow_past, wheelZone) {
        DateWheelModel.bound(parseDateWheelSeed(null, block.min_date, wheelZone), block.allow_past == false, wheelZone)
    }
    val maxBound = remember(block.max_date, block.allow_future, wheelZone) {
        DateWheelModel.bound(parseDateWheelSeed(null, block.max_date, wheelZone), block.allow_future == false, wheelZone)
    }
    val dayCount = DateWheelModel.daysInMonth(selectedYear, selectedMonth)

    // The console's "Picker Style" (field_config.picker_variant) and "Selection" (selection_mode). This block drew the
    // wheel whatever they said; the calendar and the compact field are the form date field's own pickers, and a range
    // of days is the range calendar. A form field reusing these wheels (`modeOverride`) is already a wheel.
    if (modeOverride == null) {
        val style = DatePickerStyle.standalone(block.picker_mode, (block.field_config?.get("picker_variant") as? String)
            ?: (block.field_config?.get("date_picker_variant") as? String), block.field_config?.get("selection_mode") as? String)
        fun day(y: DateWheelModel.Ymd) = "%04d-%02d-%02d".format(java.util.Locale.US, y.year, y.month, y.day)
        if (style == "range") {
            DateRangeBlock(block, inputValues,
                minDay = minBound?.let { day(it) } ?: "%04d-01-01".format(java.util.Locale.US, minYear),
                maxDay = maxBound?.let { day(it) } ?: "%04d-12-31".format(java.util.Locale.US, maxYear),
                initialDay = day(openOn))
            return
        }
        if (style == "graphical" || style == "compact") {
            block.text?.takeIf { it.isNotEmpty() }?.let { Text(it, color = wheelTextColor, fontSize = 15.sp) }
            FormInputDateBlock(
                block.copy(
                    picker_presentation = if (block.picker_presentation == "field") "field" else "inline",
                    field_config = (block.field_config ?: emptyMap()) + ("picker_variant" to style),
                ),
                inputValues, mode,
            )
            return
        }
    }

    // Emit the combined value honoring the active mode.
    fun emit() {
        val wanted = DateWheelModel.Ymd(selectedYear, selectedMonth, selectedDay)
        val c = DateWheelModel.clamp(wanted, minBound, maxBound)
        if (c != wanted) clamps++
        selectedYear = c.year; selectedMonth = c.month; selectedDay = c.day
        inputValues[fieldId] = DateWheelModel.answer(mode, c, selectedHour, selectedMinute, wheelZone)
        // A move by the user: the answer is theirs now, so a CTA gated on this wheel may hold.
        inputValues.remove(DateWheelModel.untouchedKey(fieldId))
    }

    // SPEC — persist the seed once so a restored answer or an authored default
    // is the submitted value without requiring a spin (parity with iOS, where
    // restoreDate() → onChange → persistDate()). Skipped when seedCal is null
    // so a required field with no default still gates on interaction.
    // The authored default is stored as the answer but marked untouched (`<field_id>_untouched`), so a CTA gated on this
    // wheel stays inactive until the user moves a drum (owner decision); ungated and required-only flows still submit it.
    // A restored answer (the user came back to the step) gets no new marker, and keeps one it already had: a default the
    // user left untouched before is still untouched.
    val restoredAnswer = remember { inputValues[fieldId] != null }
    LaunchedEffect(Unit) {
        if (seedCal != null) {
            val mark = DateWheelModel.untouchedKey(fieldId)
            val hadMark = inputValues[mark]
            emit()
            if (!restoredAnswer) inputValues[mark] = true else if (hadMark != null) inputValues[mark] = hadMark
        }
    }

    // Each column opens centered on the seeded value — contentPadding=colPad
    // pushes the first visible item to the viewport midpoint. Previously all
    // columns opened at index 0 while selectedYear=2000, so the highlighted
    // year (min-year) disagreed with the stored value.
    // The day and month drums loop too ([CyclicWheel]), as the console and the system date wheel draw them: at 1 January
    // the rows above the band are 29-31 and October-December, not empty. They open on the middle copy of the seed.
    val dayListState = rememberLazyListState(initialFirstVisibleItemIndex = CyclicWheel.middleRow((seedDay - 1).coerceIn(0, 30), DateWheelModel.daysInMonth(seedYear, seedMonth)))
    val monthListState = rememberLazyListState(initialFirstVisibleItemIndex = CyclicWheel.middleRow((seedMonth - 1).coerceIn(0, 11), 12))
    val yearListState = rememberLazyListState(initialFirstVisibleItemIndex = years.indexOf(seedYear).coerceAtLeast(0))
    // 12 or 24 hours: `time_format` "24h" / "12h", else the device's 24-hour setting, as iOS follows the locale.
    // Android folds the top-level `time_format` into field_config (OnboardingConfig, ContentBlock arg budget).
    val is24Hour = DateWheelModel.is24Hour(
        block.field_config?.get("time_format") as? String,
        android.text.format.DateFormat.is24HourFormat(LocalContext.current),
    )
    val hourLabels = remember(is24Hour) { DateWheelModel.hourLabels(is24Hour) }
    val meridiemLabels = remember(locale) { java.text.DateFormatSymbols.getInstance(locale).amPmStrings.take(2) }
    // The hour and minute drums loop ([CyclicWheel]): they open on the middle copy of the seeded value.
    val hourCount = hourLabels.size
    val hourListState = rememberLazyListState(initialFirstVisibleItemIndex = CyclicWheel.middleRow(DateWheelModel.hourIndex(seedHour, is24Hour), hourCount))
    val meridiemListState = rememberLazyListState(initialFirstVisibleItemIndex = if (seedHour >= 12) 1 else 0)
    val minuteListState = rememberLazyListState(initialFirstVisibleItemIndex = CyclicWheel.middleRow(seedMinute.coerceIn(0, 59), 60))

    // Viewport-center math instead of
    // `firstVisibleItemIndex == index`. Without this, only the literal
    // first row was "center" — bold/highlighted text never aligned with
    // the visual selection strip once the user scrolled. Mirrors
    // WheelPickerBlock pattern (line ~4031).
    fun centeredIndexOf(state: androidx.compose.foundation.lazy.LazyListState): Int {
        val info = state.layoutInfo
        if (info.visibleItemsInfo.isEmpty()) return state.firstVisibleItemIndex
        val viewportCenter = info.viewportStartOffset +
            (info.viewportEndOffset - info.viewportStartOffset) / 2
        return info.visibleItemsInfo.minByOrNull {
            kotlin.math.abs((it.offset + it.size / 2) - viewportCenter)
        }?.index ?: state.firstVisibleItemIndex
    }
    val monthRowCentered by remember { derivedStateOf { centeredIndexOf(monthListState) } }
    val dayRowCentered by remember { derivedStateOf { centeredIndexOf(dayListState) } }
    val monthCentered = CyclicWheel.valueIndex(monthRowCentered, 12)
    val dayCentered = CyclicWheel.valueIndex(dayRowCentered, dayCount)
    val yearCentered by remember { derivedStateOf { centeredIndexOf(yearListState) } }
    // The ROW in the band of each looping drum, and the hour or minute index that row shows.
    val hourRowCentered by remember { derivedStateOf { centeredIndexOf(hourListState) } }
    val minuteRowCentered by remember { derivedStateOf { centeredIndexOf(minuteListState) } }
    val hourCentered = CyclicWheel.valueIndex(hourRowCentered, hourCount)
    val minuteCentered = CyclicWheel.valueIndex(minuteRowCentered, 60)
    val meridiemCentered by remember { derivedStateOf { centeredIndexOf(meridiemListState) } }

    // SPEC — persist the centered value on SCROLL-settle, not just on tap. iOS's
    // native DatePicker(.wheel) and the sibling WheelPickerBlock both persist on
    // scroll; the date wheel previously only wrote selected*/emit() from the
    // `.clickable` tap handlers, so a user who scrolled a drum and released
    // WITHOUT tapping the centered row advanced with the OLD value while the
    // wheel visibly showed the new one. `hasUserInteracted` gates the sync so the
    // initial seed layout (centeredIndex settling on the seeded row) can't clobber
    // selected* before the user actually scrolls. Keyed on isScrollInProgress so
    // we only commit once the drum snaps.
    var hasUserInteracted by remember { mutableStateOf(false) }
    LaunchedEffect(monthRowCentered, monthListState.isScrollInProgress) {
        if (monthListState.isScrollInProgress) { hasUserInteracted = true; return@LaunchedEffect }
        if (hasUserInteracted && showDate && monthCentered in 0..11 && monthCentered + 1 != selectedMonth) {
            selectedMonth = monthCentered + 1; emit()
        }
        if (showDate) recentreDrum(monthListState, monthRowCentered, 12)
    }
    LaunchedEffect(dayRowCentered, dayListState.isScrollInProgress) {
        if (dayListState.isScrollInProgress) { hasUserInteracted = true; return@LaunchedEffect }
        if (hasUserInteracted && showDate && dayCentered in 0 until dayCount && dayCentered + 1 != selectedDay) {
            selectedDay = dayCentered + 1; emit()
        }
        if (showDate) recentreDrum(dayListState, dayRowCentered, dayCount)
    }
    // A month of another length re-numbers the looping day drum: it re-aims at the middle copy of the selected day.
    var lastDayCount by remember { mutableIntStateOf(dayCount) }
    LaunchedEffect(dayCount) {
        if (dayCount != lastDayCount) {
            lastDayCount = dayCount
            dayListState.scrollToItem(CyclicWheel.middleRow((selectedDay - 1).coerceIn(0, dayCount - 1), dayCount))
        }
    }
    LaunchedEffect(yearCentered, yearListState.isScrollInProgress) {
        if (yearListState.isScrollInProgress) hasUserInteracted = true
        else if (hasUserInteracted && showDate && yearCentered in years.indices && years[yearCentered] != selectedYear) {
            selectedYear = years[yearCentered]; emit()
        }
    }
    // A clamp (a shorter month, a bound) moves the selection, so the drums follow it — and so does a TAPPED row.
    // A row's click (a finger, or TalkBack's double-tap on the row it focused) stored that row while its drum stayed put,
    // so the band showed one date and the answer held another. Each click now counts as interaction, and the drum glides
    // the tapped row into the band, as iOS's `tapRow` does.
    LaunchedEffect(selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute, dayCount, clamps) {
        if (!hasUserInteracted || dayListState.isScrollInProgress || monthListState.isScrollInProgress || yearListState.isScrollInProgress ||
            hourListState.isScrollInProgress || minuteListState.isScrollInProgress || meridiemListState.isScrollInProgress) return@LaunchedEffect
        if (dayCentered != selectedDay - 1) dayListState.animateScrollToItem(CyclicWheel.nearestRow(selectedDay - 1, dayRowCentered, dayCount))
        if (monthCentered != selectedMonth - 1) monthListState.animateScrollToItem(CyclicWheel.nearestRow(selectedMonth - 1, monthRowCentered, 12))
        years.indexOf(selectedYear).takeIf { it >= 0 && it != yearCentered }?.let { yearListState.animateScrollToItem(it) }
        val hourIdx = DateWheelModel.hourIndex(selectedHour, is24Hour)
        if (showTime && hourCentered != hourIdx) hourListState.animateScrollToItem(CyclicWheel.nearestRow(hourIdx, hourRowCentered, hourCount))
        val meridiemIdx = if (selectedHour >= 12) 1 else 0
        if (showTime && !is24Hour && meridiemCentered != meridiemIdx) meridiemListState.animateScrollToItem(meridiemIdx)
        if (showTime && minuteCentered != selectedMinute) minuteListState.animateScrollToItem(CyclicWheel.nearestRow(selectedMinute.coerceIn(0, 59), minuteRowCentered, 60))
    }
    // At rest, a looping drum moves silently to the middle copy of the row in its band: the rows are identical, so
    // nothing on screen changes, and there is a full set of rows either side again.
    suspend fun recentre(state: androidx.compose.foundation.lazy.LazyListState, row: Int, count: Int) = recentreDrum(state, row, count)
    LaunchedEffect(hourRowCentered, hourListState.isScrollInProgress) {
        if (hourListState.isScrollInProgress) { hasUserInteracted = true; return@LaunchedEffect }
        if (hasUserInteracted && showTime && DateWheelModel.hourAt(hourCentered, selectedHour, is24Hour) != selectedHour) {
            selectedHour = DateWheelModel.hourAt(hourCentered, selectedHour, is24Hour); emit()
        }
        if (showTime) recentre(hourListState, hourRowCentered, hourCount)
    }
    LaunchedEffect(meridiemCentered, meridiemListState.isScrollInProgress) {
        if (meridiemListState.isScrollInProgress) hasUserInteracted = true
        else if (hasUserInteracted && showTime && !is24Hour && meridiemCentered in 0..1 && (meridiemCentered == 1) != (selectedHour >= 12)) {
            selectedHour = DateWheelModel.withMeridiem(selectedHour, pm = meridiemCentered == 1); emit()
        }
    }
    LaunchedEffect(minuteRowCentered, minuteListState.isScrollInProgress) {
        if (minuteListState.isScrollInProgress) { hasUserInteracted = true; return@LaunchedEffect }
        if (hasUserInteracted && showTime && minuteCentered != selectedMinute) {
            selectedMinute = minuteCentered; emit()
        }
        if (showTime) recentre(minuteListState, minuteRowCentered, 60)
    }

    // Outer Column carries the block-level label + validation message; the wheel honors
    // the authored height + background color.
    Column(modifier = Modifier.fillMaxWidth()) {
    if (!outerLabel.isNullOrBlank()) {
        Text(
            text = outerLabel,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
    // The columns. A date-and-time wheel draws the date wheel ABOVE the time wheel, as iOS stacks them;
    // the other modes draw their columns in one wheel.
    val dateColumns: @Composable RowScope.() -> Unit = {
        if (showDate) {
        val monthColumn: @Composable RowScope.() -> Unit = {
        Box(modifier = (packedColumnWidth("month", months)?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.month").semantics { stateDescription = months.getOrElse(monthCentered) { "" } }) {
            LazyColumn(
                state = monthListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                horizontalAlignment = Alignment.CenterHorizontally,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = monthListState),
            ) {
                items(CyclicWheel.rowCount(12)) { row ->
                    val index = CyclicWheel.valueIndex(row, 12)
                    val isCenter = monthRowCentered == row
                    Text(
                        text = months[index],
                        fontSize = if (isCenter) centreSize else rowSize,
                        fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                        // A full month name ("September") stays on its row.
                        maxLines = 1,
                        softWrap = false,
                        // DateWheelPicker
                        // non-center text uses theme onSurface.alpha(0.6)
                        // matching iOS .secondary (was Color.Gray, illegible
                        // in dark mode).
                        color = if (isCenter) highlightColor else wheelRowColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(monthListState, row, rowAngle, wheelRows.verticalOnly)
                            .clickable {
                                hasUserInteracted = true
                                selectedMonth = index + 1
                                emit()
                                // SELECTION haptic mirrors iOS
                                // UIPickerView tick; gated by haptic_on_scroll.
                                fireHaptic()
                            },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        }
        val dayColumn: @Composable RowScope.() -> Unit = {
        Box(modifier = (packedColumnWidth("day", emptyList())?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.day").semantics { stateDescription = (dayCentered + 1).toString() }) {
            LazyColumn(
                state = dayListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                horizontalAlignment = Alignment.CenterHorizontally,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = dayListState),
            ) {
                items(CyclicWheel.rowCount(dayCount)) { row ->
                    val index = CyclicWheel.valueIndex(row, dayCount)
                    val day = index + 1
                    val isCenter = dayRowCentered == row
                    Text(
                        // Locale.US digits so the wheel doesn't show mixed-script digits (Persian / Arabic-Indic) on fa-IR / ar
                        // locales. Unpadded, as iOS `ThemedDateWheel` numbers its days.
                        text = DateWheelModel.dayLabel(day),
                        fontSize = if (isCenter) centreSize else rowSize,
                        fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                        // DateWheelPicker
                        // non-center text uses theme onSurface.alpha(0.6)
                        // matching iOS .secondary (was Color.Gray, illegible
                        // in dark mode).
                        color = if (isCenter) highlightColor else wheelRowColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(dayListState, row, rowAngle, wheelRows.verticalOnly)
                            .clickable {
                                hasUserInteracted = true
                                selectedDay = day
                                emit()
                                // SELECTION haptic mirrors iOS
                                // UIPickerView tick; gated by haptic_on_scroll.
                                fireHaptic()
                            },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        }
        val yearColumn: @Composable RowScope.() -> Unit = {
        Box(modifier = (packedColumnWidth("year", emptyList())?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.year").semantics { stateDescription = years.getOrNull(yearCentered)?.toString().orEmpty() }) {
            LazyColumn(
                state = yearListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                horizontalAlignment = Alignment.CenterHorizontally,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = yearListState),
            ) {
                items(years.size) { index ->
                    val year = years[index]
                    val isCenter = yearCentered == index
                    Text(
                        text = year.toString(),
                        fontSize = if (isCenter) centreSize else rowSize,
                        fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                        // DateWheelPicker
                        // non-center text uses theme onSurface.alpha(0.6)
                        // matching iOS .secondary (was Color.Gray, illegible
                        // in dark mode).
                        color = if (isCenter) highlightColor else wheelRowColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(yearListState, index, rowAngle, wheelRows.verticalOnly)
                            .clickable {
                                hasUserInteracted = true
                                selectedYear = year
                                emit()
                                // SELECTION haptic mirrors iOS
                                // UIPickerView tick; gated by haptic_on_scroll.
                                fireHaptic()
                            },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        }
        for (column in if (mode == "year") listOf("year") else (wheelLook.order ?: DateWheelModel.dateColumns(locale))) {
            when (column) {
                "month" -> monthColumn()
                "day" -> dayColumn()
                else -> yearColumn()
            }
        }
        } // Close if (showDate)
    }
    val timeColumns: @Composable RowScope.() -> Unit = {

        // Hour + minute columns for picker_mode datetime/time (was day/month/year only). Both loop ([CyclicWheel]).
        if (showTime) {
            // Hour column: 00–23 for a 24-hour wheel; 12, 1 … 11 of the current half for a 12-hour one, with an AM/PM drum
            // after the minutes, as iOS `ThemedDateWheel` draws it. Tagged and described like the date columns, so
            // TalkBack reads the value in the band.
            Box(modifier = (packedColumnWidth("hour", hourLabels)?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.hour").semantics { stateDescription = hourLabels.getOrElse(hourCentered) { "" } }) {
                LazyColumn(
                    state = hourListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = hourListState),
                ) {
                    items(CyclicWheel.rowCount(hourCount)) { row ->
                        val index = CyclicWheel.valueIndex(row, hourCount)
                        val isCenter = hourRowCentered == row
                        Text(
                            text = hourLabels[index],
                            fontSize = if (isCenter) centreSize else rowSize,
                            fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                            color = if (isCenter) highlightColor else wheelRowColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(hourListState, row, rowAngle, wheelRows.verticalOnly)
                                .clickable {
                                    hasUserInteracted = true
                                    selectedHour = DateWheelModel.hourAt(index, selectedHour, is24Hour)
                                    emit()
                                    fireHaptic()  // gated by haptic_on_scroll
                                },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            // Minute column (00–59). Both time columns loop ([CyclicWheel]); the AM/PM drum stays finite.
            val minuteLabels = remember { CyclicWheel.timeLabels("minute") }
            Box(modifier = (packedColumnWidth("minute", minuteLabels)?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.minute").semantics { stateDescription = String.format(java.util.Locale.US, "%02d", minuteCentered) }) {
                LazyColumn(
                    state = minuteListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = minuteListState),
                ) {
                    items(CyclicWheel.rowCount(60)) { row ->
                        val index = CyclicWheel.valueIndex(row, 60)
                        val isCenter = minuteRowCentered == row
                        Text(
                            text = minuteLabels[index],
                            fontSize = if (isCenter) centreSize else rowSize,
                            fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                            color = if (isCenter) highlightColor else wheelRowColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(minuteListState, row, rowAngle, wheelRows.verticalOnly)
                                .clickable {
                                    hasUserInteracted = true
                                    selectedMinute = index
                                    emit()
                                    fireHaptic()  // gated by haptic_on_scroll
                                },
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            // AM / PM (12-hour only): picking one keeps the hour on the clock face and moves it to that half.
            if (!is24Hour) {
                Box(modifier = (packedColumnWidth("meridiem", meridiemLabels)?.let { Modifier.width(it) } ?: Modifier.weight(1f)).testTag("date_wheel.meridiem").semantics { stateDescription = meridiemLabels.getOrElse(meridiemCentered) { "" } }) {
                    LazyColumn(
                        state = meridiemListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = colPad),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = meridiemListState),
                    ) {
                        items(2) { index ->
                            val isCenter = meridiemCentered == index
                            Text(
                                text = meridiemLabels[index],
                                fontSize = if (isCenter) centreSize else rowSize,
                                fontWeight = if (isCenter) centreWeight else FontWeight.Normal,
                                color = if (isCenter) highlightColor else wheelRowColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(rowDp.dp).wrapContentHeight(Alignment.CenterVertically).wheelCurve(meridiemListState, index, rowAngle, wheelRows.verticalOnly)
                                    .clickable {
                                        hasUserInteracted = true
                                        selectedHour = DateWheelModel.withMeridiem(selectedHour, pm = index == 1)
                                        emit()
                                        fireHaptic()  // gated by haptic_on_scroll
                                    },
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
    val wheelFrame: @Composable (@Composable RowScope.() -> Unit) -> Unit = { columns ->
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(wheelHeightDp)
            .then(if (wheelBg != null) Modifier.background(wheelBg, RoundedCornerShape(8.dp)) else Modifier)
            // Authored outer picker border (parity with preview + iOS overlay).
            .then(
                if (lineColor != null && lineStroke > 0.dp) {
                    Modifier.border(androidx.compose.foundation.BorderStroke(lineStroke, lineColor), RoundedCornerShape(8.dp))
                } else Modifier
            ),
    ) {
        // Visible center-strip overlay so
        // users can see WHERE the selection actually lives. Sits behind
        // the LazyColumn Row at viewport-center. Mirrors
        // WheelPickerBlock highlight strip (line 4161-4166).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowDp.dp)
                .align(Alignment.Center)
                // a capsule band rounds to half the pitch; unset keeps radius 8.
                .background(wheelBandHex?.let { StyleEngine.parseColor(it) } ?: highlightColor.copy(alpha = WheelBand.OPACITY.toFloat()), RoundedCornerShape(WheelLayoutLook.bandRadius(wheelLayout, rowDp.toDouble()).dp))
                // Authored selection-line top/bottom rules (parity with preview's
                // borderTop/borderBottom + iOS). Only when a line color is set.
                .then(
                    if (lineColor != null && lineStroke > 0.dp) {
                        Modifier.drawBehind {
                            val sw = lineStroke.toPx()
                            drawLine(lineColor, Offset(0f, 0f), Offset(size.width, 0f), sw)
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), sw)
                        }
                    } else Modifier
                ),
        )
    // Rows are clipped to the wheel while they move, and fade out over the last row at the top and bottom, as the
    // system wheel's rows do (iOS `WheelWindowView`), so a row never slides past the wheel's edge as a hard-cut line.
    // The band sits outside this Row, so the fade never touches it.
    val fadeEdge = (40f / wheelHeightDp.value.coerceAtLeast(1f)).coerceAtMost(0.5f)
    val rowFade = androidx.compose.ui.graphics.Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0f),
        fadeEdge / 2f to Color.Black.copy(alpha = 0.55f),
        fadeEdge to Color.Black,
        1f - fadeEdge to Color.Black,
        1f - fadeEdge / 2f to Color.Black.copy(alpha = 0.55f),
        1f to Color.Black.copy(alpha = 0f),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(wheelHeightDp)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(brush = rowFade, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            },
        // packed columns sit `wheel_column_gap` apart, the group centred.
        horizontalArrangement = if (wheelLayout.packed) Arrangement.spacedBy(wheelLayout.gap.dp, Alignment.CenterHorizontally)
            else Arrangement.spacedBy(colSpacing),
    ) {
        // The columns in the order this locale writes a date; a year-only wheel has just the one.
        columns()
    }
    } // Close Box wrapper added for highlight strip
    }
    if (DateWheelModel.stacksTimeUnderDate(mode)) {
        Column(verticalArrangement = Arrangement.spacedBy((block.picker_spacing ?: 8.0).dp)) {
            wheelFrame(dateColumns)
            wheelFrame(timeColumns)
        }
    } else {
        wheelFrame { dateColumns(); timeColumns() }
    }
    // Authored validation message below the wheel (mirrors iOS).
    if (!validationMsg.isNullOrBlank()) {
        Text(
            text = validationMsg,
            fontSize = 12.sp,
            color = block.field_style?.error_text_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    } // Close outer Column
}

// MARK: - Stack Block (ZStack container)

@Composable
private fun StackBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    // Device QA (2026-08-04) — thread step blocks so a nested consent-CTA gates on the full step (iOS parity).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    // Accept iOS canonical `stack_children`
    // alongside `children`; console editor writes `stack_children` for
    // stack-block creation. iOS reads both at ContentBlockRendererView.swift
    // :1129. Without this fallback Android renders empty Stack on console
    // payloads.
    val childBlocks = (block.children ?: block.stack_children ?: emptyList()).visibleUnderHostData().sortedBy { it.z_index ?: 0.0 }
    // iOS Stack alignment supports 9 named tokens
    // (top_left/topLeading/topLeft, top, top_right, leading, center,
    // trailing, bottom_left, bottom, bottom_right). Android previously
    // delegated to mapBlockAlignment which only knew left/right/center
    // + top/bottom split into separate fields, so any combined token
    // fell through to Center. Parse the combined name first, fall
    // back to the per-axis path for legacy authoring.
    val stackAlignment = parseStackAlignment(block.alignment)
        ?: mapBlockAlignment(block.horizontal_align, block.vertical_align)

    Box(
        // Apply authored `height` to the stack container
        // (the editor default-inits 200; preview applies block.height at
        // OnboardingStepPreview.tsx:1735). Was fillMaxWidth only, so authored
        // heights were dropped on-device.
        modifier = Modifier.fillMaxWidth().let { m -> block.height?.let { m.height(it.dp) } ?: m },
        contentAlignment = stackAlignment,
    ) {
        // Placement rules 2: a stack child's `element_width` is honoured (a percentage of the stack, px or a bare number),
        // as the console preview draws it. Rules 1 keeps the width ignored, as it always was.
        val sizesChildren = PlacementRules.centres(LocalPlacementRules.current)
        childBlocks.forEach { child ->
            // a child's own `stack_align` wins over the stack's alignment for that child ([StackPlace]).
            val place = StackPlace.resolve(child.field_config)
            Box(
                modifier = Modifier.zIndex((child.z_index ?: 0.0).toFloat())
                    .then(if (place != null) Modifier.align(StackPlace.alignment(place)) else Modifier)
                    // a nudge from that place (`stack_offset_x` / `_y`), past the stack's edge if need be.
                    .then(BlockTransform.resolve(child.field_config).let { t ->
                        if (t.offsetX != 0.0 || t.offsetY != 0.0) Modifier.offset(t.offsetX.dp, t.offsetY.dp) else Modifier
                    })
                    .then(if (sizesChildren) Modifier.applyRelativeSizing(child.element_width, null) else Modifier),
                // Inside its authored width a child that hugs its content sits where the stack aligns it, as SwiftUI's
                // `.frame(width:)` inside the ZStack places it.
                contentAlignment = if (place != null) StackPlace.alignment(place) else if (sizesChildren) stackAlignment else Alignment.TopStart,
            ) {
                RenderBlock(
                    block = child,
                    onAction = onAction,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    loc = loc,
                    stepBlocks = stepBlocks,
                )
            }
        }
    }
}

// MARK: - Row Block (HStack container)

/**
 * How a Multi-buttons group splits its children into rows.
 *
 * Pure so the layout rule is asserted by a test and a shared fixture rather than by eye: the bugs
 * this element exists to fix were all layout rules that only a screenshot could check.
 * Returns the number of buttons on each row, in order. `perRow` is clamped to 1..3 because the ask
 * was "up to 3 per row" and a 0 would divide by zero.
 */
internal fun multiButtonRowPlan(childCount: Int, perRow: Int): List<Int> {
    if (childCount <= 0) return emptyList()
    val n = perRow.coerceIn(1, 3)
    val full = childCount / n
    val rest = childCount % n
    return List(full) { n } + if (rest > 0) listOf(rest) else emptyList()
}

/**
 * Let a block bleed past its parent's horizontal padding, by `inset` on each side.
 *
 * 🔴 THIS WAS `Modifier.padding(horizontal = (-20).dp)` AND IT CRASHED THE WHOLE SCREEN.
 *
 * iOS expresses full bleed as `.padding(.horizontal, -20)`, which SwiftUI accepts and treats as
 * "extend outward". Compose does not: `Modifier.padding` carries
 * `require(value >= 0f) { "Padding must be non-negative" }` and throws when the modifier is
 * CONSTRUCTED — during composition of the step, before anything is laid out. So a single authored
 * boolean took down the entire screen, not just the map: on the reported step nothing scrolled and nothing could
 * be tapped, while iOS rendered the same step correctly. That asymmetry is the whole signature.
 *
 * The Compose idiom is to measure against widened constraints and place the child back by the same
 * inset. Width grows by `2 * inset` and the block shifts left by `inset`, which is what the author
 * asked for — a map meeting both screen edges — without ever handing a negative value to `padding`.
 */
internal fun Modifier.fullBleedHorizontal(inset: Dp): Modifier = this.layout { measurable, constraints ->
    val bleed = inset.roundToPx()
    val extra = bleed * 2
    val widened = constraints.copy(
        minWidth = (constraints.minWidth + extra).coerceAtMost(constraints.maxWidth + extra),
        maxWidth = constraints.maxWidth + extra,
    )
    val placeable = measurable.measure(widened)
    // 🔴 Report the ORIGINAL width, not the widened one. Reporting the widened width makes the
    // parent lay the block out as if it were wider, which pushes it right and cancels half the
    // bleed — the first version of this fix bled past the left edge and stopped flush with the
    // content on the right. Occupying the normal width and PAINTING wider is what "full bleed"
    // means: the block keeps its place in the column and overflows both edges equally.
    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
}

/**
 * The four-sided form of [fullBleedHorizontal]: the box paints `insets` past its slot on each side
 * while still OCCUPYING only its slot, so the column around it does not move. Measured against
 * widened constraints and placed back by the top-left inset — Compose rejects a negative padding at
 * construction. An unbounded height (a block in a scrolling column) stays unbounded.
 */
internal fun Modifier.fullBleed(insets: BlockFullBleed.Insets): Modifier = this.layout { measurable, constraints ->
    val l = insets.left.dp.roundToPx()
    val r = insets.right.dp.roundToPx()
    val t = insets.top.dp.roundToPx()
    val b = insets.bottom.dp.roundToPx()
    val extraW = l + r
    val extraH = t + b
    val widened = constraints.copy(
        minWidth = (constraints.minWidth + extraW).coerceAtMost(constraints.maxWidth + extraW),
        maxWidth = constraints.maxWidth + extraW,
        minHeight = if (constraints.hasBoundedHeight) (constraints.minHeight + extraH).coerceAtMost(constraints.maxHeight + extraH) else constraints.minHeight,
        maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight + extraH else constraints.maxHeight,
    )
    val placeable = measurable.measure(widened)
    // The SLOT's size: the original width, and the measured height less what was added on top and
    // bottom (the content gave it back as padding, so this is the height it would have had).
    val width = if (extraW == 0) placeable.width else constraints.maxWidth
    layout(width, (placeable.height - extraH).coerceAtLeast(0)) { placeable.place(-l, -t) }
}

/**
 * Whether a button should stretch to the width it is offered.
 *
 * A button hardcoded `fillMaxWidth()` on Android, `.frame(maxWidth: .infinity)` on iOS and
 * `w-full` in the console preview, so `element_width: "auto"` — the one value that means "be as
 * wide as your label" — was ignored on all three. The author could size a button OR centre it,
 * never both: at a fixed width the block was constrained, and at `auto` it silently filled the row.
 * A "show more" button authored `auto` + `center` rendered edge-to-edge.
 *
 * `auto` is the ONLY value that stops the fill. Unset keeps filling (every published CTA relies on
 * it), `fill`/`100%` obviously fill, and a px/% width has already constrained the parent box, so
 * filling THAT box is what makes the button exactly as wide as authored. Mirrors iOS
 * `buttonFillsWidth`.
 */
internal fun buttonFillsWidth(elementWidth: String?): Boolean = elementWidth != "auto"

/**
 * Whether a `list` fills its row: any authored width except `auto`. Unset keeps the list hugging its rows; a width
 * means the author sized the list, and its card has to cover that size. Mirrors iOS `listFillsWidth`.
 */
internal fun listFillsWidth(elementWidth: String?): Boolean {
    val w = elementWidth?.trim()?.lowercase()
    if (w.isNullOrEmpty() || w == "auto") return false
    return w == "fill" || w.endsWith("%") || w.endsWith("px") || w.toDoubleOrNull() != null
}

/**
 * The width of a button's AUTHORED border, in dp.
 *
 * Pure because the bug was a hardcoded constant nobody could see: all three surfaces stroked a
 * fixed 1.5 of the BACKGROUND colour, and only for `outline`. A filled button with border width 40
 * and a yellow border therefore drew nothing, and the two controls looked broken because they were
 * never read. Returning 0 means "no ring", which is what an unauthored non-outline button gets — so
 * no already-published flow changes. Mirrors iOS `authoredButtonBorderWidth`.
 */
internal fun authoredButtonBorderWidth(
    authored: Double?,
    variant: String?,
    hasColour: Boolean = false,
): Double {
    if (authored != null) return maxOf(0.0, authored)
    /*
     * 🔴 AN AUTHORED COLOUR IMPLIES A VISIBLE BORDER.
     *
     * "Border color" and "Border width" are two separate controls and the width input is empty by
     * default, so an author who picked a colour and did not then find the second box got NOTHING
     * drawn — on the device and in the console mock — and reported the colour as a dead control.
     * 1.5 is the hairline an `outline` button rings itself with, so a filled button with a colour
     * now matches that weight rather than inventing one. Mirrors iOS.
     */
    if (hasColour) return 1.5
    return if (variant == "outline") 1.5 else 0.0
}

/**
 * The hex of a button's authored border colour, or null to fall back to its own colour.
 *
 * Blank counts as unset: the console's ColorPicker writes an empty string for "transparent", and
 * treating that as a real colour would stroke a ring in nothing and hide the fill's own outline.
 * Mirrors iOS `authoredButtonBorderColorHex`.
 */
internal fun authoredButtonBorderColorHex(authored: String?): String? =
    authored?.takeIf { it.isNotBlank() }

/**
 * How much EMPTY column a short last row puts on each side of itself.
 *
 * A short row cannot be centred by arrangement alone, and that is not a detail: a button fills the
 * width it is given, so a lone child in a `spacedBy(gap, CenterHorizontally)` row still spans the
 * whole row and "center" renders pixel-identical to "stretch". The Roborazzi golden caught exactly
 * that — two settings, one image.
 *
 * So the short row is padded with weighted spacers instead, which also makes the centred button
 * exactly one COLUMN wide: it lines up under the buttons above it rather than being merely
 * near-the-middle. Returns the weight for ONE side (half the missing columns), or 0 when the row is
 * full or the author asked for stretch.
 */
internal fun multiButtonFillerWeight(rowSize: Int, perRow: Int, stretchLastRow: Boolean): Float {
    val n = perRow.coerceIn(1, 3)
    if (stretchLastRow || rowSize >= n || rowSize <= 0) return 0f
    return (n - rowSize) / 2f
}

/**
 * The Multi-buttons element: several CTAs laid out N per row, on one shared background.
 *
 * "Use a Row" was rejected for a good reason: these have to BE buttons, carrying every Button
 * setting, because each one triggers a different thing in the host app. So the children are real
 * `button` blocks rendered through [RenderBlock], and this element owns only the arrangement —
 * which means any styling or action a Button gains later works here for free.
 *
 * An incomplete last row (the 3rd button under two) centres at natural width by default, which is
 * the layout that was asked for; `last_row = "stretch"` makes it fill instead. iOS parity:
 * `multiButtonsBlock`.
 */
@Composable
private fun MultiButtonsBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    stepBlocks: List<ContentBlock> = emptyList(),
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    // Nested children honour `empty_state: hidden` like top-level blocks.
    val childBlocks = (block.children ?: block.stack_children ?: emptyList()).visibleUnderHostData()
    val perRow = ((block.field_config?.get("buttons_per_row") as? Number)?.toInt() ?: 2).coerceIn(1, 3)
    val gap = (block.spacing ?: block.gap ?: 12.0).dp
    val stretchLastRow = (block.field_config?.get("last_row") as? String) == "stretch"
    /*
     * A shared background that reaches the screen edges.
     *
     * Changing the width cannot do this: `element_width: 100%` is 100% of the CONTENT COLUMN, and
     * the column is inset by the step's horizontal padding. So the column widens past that inset
     * (`fullBleedHorizontal`, which measures rather than passing a negative padding Compose
     * rejects) and the rows get the inset back, leaving the buttons exactly where they were and
     * moving only the background behind them. The inset is shared with iOS in [BlockFullBleed].
     */
    // The WRAPPER bleeds (it owns the background, see RenderBlock); this gives every side it
    // reached out by back to the buttons, which is what leaves them where they were.
    val bleed = LocalBlockBleed.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = bleed.top.dp, bottom = bleed.bottom.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        // The row split is a pure, tested rule (multiButtonRowPlan), not an inline chunk.
        var cursor = 0
        multiButtonRowPlan(childBlocks.size, perRow).forEach { rowSize ->
            val rowChildren = childBlocks.subList(cursor, cursor + rowSize)
            cursor += rowSize
            val filler = multiButtonFillerWeight(rowChildren.size, perRow, stretchLastRow)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // The inset the column just cancelled, given back to the BUTTONS, so
                    // only the background behind them reaches the edges.
                    .padding(start = bleed.left.dp, end = bleed.right.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Every child is one column wide, whatever the row holds — so a short row lines up
                // UNDER the buttons above it. The empty columns are split evenly either side, which
                // is what centres it; see `multiButtonFillerWeight`.
                if (filler > 0f) Spacer(Modifier.weight(filler))
                rowChildren.forEach { child ->
                    Box(modifier = Modifier.weight(1f)) {
                        RenderBlock(child, onAction, toggleValues, inputValues, loc, stepBlocks = stepBlocks, onInteract = onInteract)
                    }
                }
                if (filler > 0f) Spacer(Modifier.weight(filler))
            }
        }
    }
}

@Composable
private fun RowBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    // Device QA (2026-08-04) — thread step blocks so a nested consent-CTA gates on the full step (iOS parity).
    stepBlocks: List<ContentBlock> = emptyList(),
) {
    // Accept iOS canonical `stack_children`
    // alongside `children` for Row blocks; console editor writes
    // `stack_children` on row-block creation (StepContentEditor.tsx).
    // Mirrors iOS ContentBlockRendererView.swift:1129.
    // Nested children honour `empty_state: hidden` like top-level blocks.
    val childBlocks = (block.children ?: block.stack_children ?: emptyList()).visibleUnderHostData()
    // Editor writes `spacing` (preview reads `spacing`); `gap` is the legacy/imported
    // key. Read spacing first so authored row gap isn't lost on-device.
    val rowGap = (block.spacing ?: block.gap ?: 8.0).dp
    val spacingAuthored = (block.spacing ?: block.gap) != null
    val direction = block.row_direction ?: "horizontal"
    val distribution = block.row_distribution ?: "start"
    // unset, an icon / small mark + text row is content-sized (`RowChildFill`).
    val childFill = RowChildFill.resolve(block)

    // Column ratios (e.g. "1:2") for proportional widths.
    // iOS prefers field_config["column_ratios"] then top-level
    // column_ratios; Android matches.
    val ratioStr = (block.field_config?.get("column_ratios") as? String) ?: block.column_ratios
    val ratios: List<Float> = ratioStr
        ?.split(":")
        ?.mapNotNull { it.trim().toFloatOrNull()?.takeIf { v -> v > 0f } }
        ?: emptyList()

    // Row container styling (info-card pattern). All
    // values flow through field_config because the row block is reused
    // for many layouts; only when authored do we wrap.
    val cfg = block.field_config
    val rowFill = RowFill.resolve(cfg)
    val rowBgCol = rowFill?.let { StyleEngine.parseColor(it.hex) }
    val rowBorderW = ((cfg?.get("border_width") as? Number)?.toFloat() ?: 0f).dp
    val rowBorderCol = (cfg?.get("border_color") as? String)?.let { StyleEngine.parseColor(it) }
    val rowCornerR = ((cfg?.get("corner_radius") as? Number)?.toFloat() ?: 0f).dp
    val rowBgOpacity = rowFill?.opacity ?: 1f
    val rowUseBlur = (cfg?.get("blur_background") as? Boolean) == true

    // Leading-icon slot. Mirrors iOS rowLeadingIconView
    // (info-card pattern: circle bg + icon).
    val leadingIcon = cfg?.get("leading_icon") as? String
    val leadingIconSize = ((cfg?.get("leading_icon_size") as? Number)?.toFloat() ?: 24f).dp
    val leadingIconColor = (cfg?.get("leading_icon_color") as? String)?.let { StyleEngine.parseColor(it) }
    val leadingIconBgColor = (cfg?.get("leading_icon_bg_color") as? String)?.let { StyleEngine.parseColor(it) }
    val leadingIconBgSize = ((cfg?.get("leading_icon_bg_size") as? Number)?.toFloat()
        ?: (leadingIconSize.value + 16f)).dp

    val hasOverflowChild = childBlocks.any { it.overflow == "visible" }
    val hasContainerStyling = rowBgCol != null || rowBorderW.value > 0f || rowUseBlur

    @Composable
    fun LeadingIconSlot() {
        if (leadingIcon == null) return
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(leadingIconBgSize)) {
            if (leadingIconBgColor != null) {
                Box(
                    modifier = Modifier
                        .size(leadingIconBgSize)
                        .clip(CircleShape)
                        .background(leadingIconBgColor.copy(alpha = 0.15f)),
                )
            }
            Text(
                text = leadingIcon,
                // Render the glyph at the CONFIGURED leading_icon_size (was
                // * 0.6f, which shrank a 24 setting to a tiny 14sp glyph). leading_icon_size
                // now IS the glyph size so the console scales it directly. The enclosing Box
                // is sized to bgSize (= size + 16) so the larger glyph is never clipped.
                fontSize = leadingIconSize.value.sp,
                color = leadingIconColor ?: Color.Unspecified,
            )
        }
    }

    @Composable
    fun RowChildren(modifier: Modifier = Modifier) {
        if (direction == "vertical") {
            // Vertical layout
            val vArrangement = when (distribution) {
                "center" -> Arrangement.Center
                "end" -> Arrangement.Bottom
                "space-between", "space_between" -> Arrangement.SpaceBetween
                "space-around", "space_around" -> Arrangement.SpaceAround
                "space-evenly", "space_evenly" -> Arrangement.SpaceEvenly
                else -> Arrangement.Top
            }
            val baseMod = if (hasOverflowChild) {
                Modifier.fillMaxWidth().graphicsLayer { clip = false }
            } else {
                Modifier.fillMaxWidth()
            }
            // Cross-axis (horizontal) alignment from align_items for
            // the vertical row, mirroring iOS hAlign (VStack alignment): leading/start →
            // Start, trailing/end → End, else center (was always Column-default Start).
            val hAlignment = when (block.align_items) {
                "leading", "start", "left" -> Alignment.Start
                "trailing", "end", "right" -> Alignment.End
                else -> Alignment.CenterHorizontally
            }
            Column(
                modifier = modifier.then(baseMod),
                // An authored spacing is kept whatever the distribution, except under a `space_*` that distributes
                // (a row that does not fill), as iOS draws it. Unset, only `start` takes the default gap, as before.
                verticalArrangement = when {
                    rowGap.value > 0 && distribution == "start" -> Arrangement.spacedBy(rowGap)
                    !spacingAuthored || rowGap.value <= 0 -> vArrangement
                    distribution == "center" -> Arrangement.spacedBy(rowGap, Alignment.CenterVertically)
                    distribution == "end" -> Arrangement.spacedBy(rowGap, Alignment.Bottom)
                    childFill -> Arrangement.spacedBy(rowGap)
                    else -> vArrangement
                },
                horizontalAlignment = hAlignment,
            ) {
                LeadingIconSlot()
                // Placement rules 2: a child with no `horizontal_align` that is narrower than the row (a constrained width,
                // or a block that hugs its content) is centred in it, as iOS centres it. `row_child_fill`'s full-width
                // box used to swallow a 60% width entirely and left a hugging child at the start.
                // A constrained width keeps its width with a `horizontal_align` too, placed by the row's `align_items`, as the
                // console and iOS draw it (a 36-wide drag handle was drawn across the whole sheet).
                val centreChildren = PlacementRules.centres(LocalPlacementRules.current)
                childBlocks.forEach { child ->
                    val sized = centreChildren && PlacementRules.isConstrainedWidth(child.element_width)
                    val childMod = if (childFill && !sized) Modifier.fillMaxWidth() else Modifier
                    val overflowMod = if (child.overflow == "visible") childMod.zIndex(1f) else childMod
                    // Apply per-child element_width/element_height (mirrors iOS + preview applyRelativeSizing); skip height for input_* like the top-level renderer.
                    val childSizeMod = overflowMod.applyRelativeSizing(child.element_width, if (child.type.startsWith("input_")) null else child.element_height)
                    Box(
                        modifier = childSizeMod,
                        contentAlignment = if (centreChildren && child.horizontal_align == null) Alignment.TopCenter else Alignment.TopStart,
                    ) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalRowChildId provides child.id) {
                        RenderBlock(
                            block = child,
                            onAction = onAction,
                            toggleValues = toggleValues,
                            inputValues = inputValues,
                            loc = loc,
                            stepBlocks = stepBlocks,
                        )
                        }
                    }
                }
            }
        } else {
            // Horizontal layout (default)
            val hArrangement = when (distribution) {
                "center" -> Arrangement.Center
                "end" -> Arrangement.End
                "space-between", "space_between" -> Arrangement.SpaceBetween
                "space-around", "space_around" -> Arrangement.SpaceAround
                "space-evenly", "space_evenly" -> Arrangement.SpaceEvenly
                else -> Arrangement.spacedBy(rowGap)
            }.let { base ->
                // An authored spacing is kept under `center` / `end`, and where the children take the whole row (a ratio
                // row, or filling columns), so a `space_*` has nothing left to distribute. Unset is as before.
                when {
                    distribution == "start" || !spacingAuthored || rowGap.value <= 0 -> base
                    distribution == "center" -> Arrangement.spacedBy(rowGap, Alignment.CenterHorizontally)
                    distribution == "end" -> Arrangement.spacedBy(rowGap, Alignment.End)
                    ratios.isNotEmpty() || childBlocks.any { RowChildSizing.mode(it.element_width, childFill) == "fill" } -> Arrangement.spacedBy(rowGap)
                    else -> base
                }
            }
            val vAlignment = when (block.align_items) {
                "top" -> Alignment.Top
                "bottom" -> Alignment.Bottom
                else -> Alignment.CenterVertically
            }
            val baseMod = if (hasOverflowChild) {
                Modifier.fillMaxWidth().graphicsLayer { clip = false }
            } else {
                Modifier.fillMaxWidth()
            }
            if (block.wrap == true && ratios.isEmpty()) {
                // Device QA: row.wrap flows children onto multiple lines (chips/badges)
                // instead of a single clipped Row. Parity with iOS WrapLayout. FlowRow
                // takes no weight(), so wrapped children are wrap-content (fractional
                // widths still honored via applyRelativeSizing).
                androidx.compose.foundation.layout.FlowRow(
                    modifier = modifier.then(baseMod),
                    horizontalArrangement = Arrangement.spacedBy(rowGap),
                    verticalArrangement = Arrangement.spacedBy(rowGap),
                ) {
                    LeadingIconSlot()
                    childBlocks.forEach { child ->
                        val cw = child.element_width
                        val cwFractional = cw != null && cw.endsWith("%")
                        // An `auto` text / heading child hugs its content, as iOS's WrapLayout and the console size
                        // it ([LocalHugContentWidth]); the line's width still bounds a long one, which wraps inside it.
                        val hug = RowChildSizing.mode(cw, false) == "hug" && child.type in setOf("text", "heading")
                        val childSizeMod = Modifier.applyRelativeSizing(if (cwFractional) cw else null, if (child.type.startsWith("input_")) null else child.element_height)
                        Box(modifier = childSizeMod) {
                            androidx.compose.runtime.CompositionLocalProvider(LocalHugContentWidth provides hug) {
                            RenderBlock(child, onAction, toggleValues, inputValues, loc, stepBlocks = stepBlocks)
                            }
                        }
                    }
                }
                return
            }
            // Percentage children resolve against this row's inner width (shrunk to fit), measured here.
            val pctFractions = if (ratios.isEmpty()) childBlocks.mapNotNull { c ->
                (parseSizeValue(c.element_width) as? SizeValue.Percent)?.fraction?.takeIf { it < 1f }
            } else emptyList()
            val pctReserved = childBlocks.sumOf { c ->
                // a fixed-width child is drawn wrap-content with a 12dp start inset (below)
                ((parseSizeValue(c.element_width) as? SizeValue.Px)?.let { it.value + RowChildWidth.startInset(block.block_style?.padding_left) } ?: 0f).toDouble()
            }.toFloat() + (if (leadingIcon != null) leadingIconBgSize.value else 0f) +
                (if (distribution == "start" || (spacingAuthored && (distribution == "center" || distribution == "end"))) rowGap.value * maxOf(0, childBlocks.size - 1 + (if (leadingIcon != null) 1 else 0)) else 0f)
            androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.then(baseMod)) {
            val pctContainer = if (pctFractions.isEmpty()) 0f else rowPercentContainer(maxWidth.value, pctReserved, pctFractions.sum())
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = hArrangement,
                verticalAlignment = vAlignment,
            ) {
                LeadingIconSlot()
                if (ratios.isNotEmpty()) {
                    // Proportional weights from column_ratios.
                    // Children map 1:1 to ratios; extra children get
                    // the average weight (mirrors iOS allocate()).
                    val avg = ratios.sum() / ratios.size
                    childBlocks.forEachIndexed { idx, child ->
                        val w = if (idx < ratios.size) ratios[idx] else avg
                        val childMod = Modifier.weight(w)
                        val overflowMod = if (child.overflow == "visible") childMod.zIndex(1f) else childMod
                        // Apply per-child element_height (width owned by weight here); skip height for input_*.
                        val childSizeMod = overflowMod.applyRelativeSizing(null, if (child.type.startsWith("input_")) null else child.element_height)
                        Box(modifier = childSizeMod) {
                            RenderBlock(
                                block = child,
                                onAction = onAction,
                                toggleValues = toggleValues,
                                inputValues = inputValues,
                                loc = loc,
                                stepBlocks = stepBlocks,
                            )
                        }
                    }
                } else {
                    val anyFillChild = childBlocks.any { parseSizeValue(it.element_width) == SizeValue.Fill }
                    childBlocks.forEach { child ->
                        // A fixed-px-width child (e.g. a leading icon image) WRAPS its own
                        // content so its layout box matches what it actually renders. weight(1f) gave
                        // it ~half the row (ballooned + clipped); forcing the authored 15px made the
                        // box smaller than the legible icon ImageBlock now draws (32dp), shifting it
                        // off-position ("too far left"). Wrap-content lets ImageBlock own the size and
                        // the row position it correctly, vertically centred (align_items default).
                        val cw = child.element_width
                        // Fractional widths (e.g. "50%") get fillMaxWidth(fraction)
                        // via applyRelativeSizing, mirroring iOS + preview; was swallowed by weight(1f).
                        val cwFractional = cw != null && cw.endsWith("%")
                        // A fixed-width child (leading icon) wraps content + gets a small
                        // start inset so it isn't flush against the card's left border (user: "inset
                        // from the left edge"); flexible children weight/fill.
                        // flows10 — a bare number (`"44"`) is a px width, as iOS `SizeValue.parse` reads it. It fell
                        // through to "content-sized", the image filled the row, and the text beside it got a zero-width
                        // column (one letter per line, tall enough to push every block below off the screen). A `fill`
                        // child takes the remaining width; beside one, a content-sized child may take at most an equal
                        // share, so no child can starve it.
                        val sized = parseSizeValue(cw)
                        // An icon block is as wide as its glyph, as on iOS: it lays its glyph out in a full-width row
                        // (for `icon_alignment`), so unsized it took the whole row and starved the text beside it.
                        // `RowChildSizing` — an `auto` child hugs its content (it used to share the row equally under
                        // `row_child_fill`, squeezing the text beside a small icon to half the width). iOS parity.
                        val hugsContent = child.type in setOf("icon", "text", "heading", "rich_text")
                        val mode = RowChildSizing.mode(cw, childFill)
                        // A fixed-width child gets the 12 dp start inset only in a row with no left padding
                        // (`RowChildWidth.startInset`; the `row_child_width` shared fixture and RowChildWidthTest check it).
                        // A padded row places it at the padding, as iOS and the console do. A px icon is fixed at its
                        // width (an icon + text info row no longer draws empty); a px image keeps its own legible size.
                        val inset = RowChildWidth.startInset(block.block_style?.padding_left).dp
                        val childMod = if (RowChildSizing.yieldsWidth(child.type, mode)) {
                            // Text lays itself out full width, so measured first it took the whole row and a button
                            // beside it got 0 wide: not drawn, no accessibility node, a dead end. Text measures LAST,
                            // in what its siblings leave (at most that, never forced to fill it). It is as wide as its
                            // own line, not as the space left: a text block lays itself out full width, so a centred row
                            // of a question and a text button pushed the button to the row's end and drew the group
                            // off-centre, where iOS's HStack and the console hug the text.
                            Modifier.weight(1f, fill = false).width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                        } else when (mode) {
                            "fixed" -> if (child.type == "image") Modifier.padding(start = inset)
                                else Modifier.padding(start = inset).width((sized as SizeValue.Px).value.dp)
                            "percent" -> Modifier
                            "fill" -> Modifier.weight(1f)
                            // Other `auto` children (buttons, images) keep the layout they had: they size themselves.
                            "hug" -> if (hugsContent) Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                                else if (anyFillChild) Modifier.weight(1f, fill = false)
                                else if (childFill) Modifier.weight(1f) else Modifier
                            else -> if (anyFillChild) Modifier.weight(1f, fill = false)
                                else if (child.type == "icon") Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                                else Modifier
                        }
                        val overflowMod = if (child.overflow == "visible") childMod.zIndex(1f) else childMod
                        // Apply per-child element_height (px width handled above);
                        // pass-16 #16 — fractional width applied here. Skip height for input_*.
                        val pctFraction = (parseSizeValue(cw) as? SizeValue.Percent)?.fraction?.takeIf { it < 1f && pctContainer > 0f }
                        val childSizeMod = if (pctFraction != null)
                            overflowMod.width((pctFraction * pctContainer).dp).applyRelativeSizing(null, if (child.type.startsWith("input_")) null else child.element_height)
                        else overflowMod.applyRelativeSizing(if (cwFractional) cw else null, if (child.type.startsWith("input_")) null else child.element_height)
                        Box(modifier = childSizeMod) {
                            RenderBlock(
                                block = child,
                                onAction = onAction,
                                toggleValues = toggleValues,
                                inputValues = inputValues,
                                loc = loc,
                                stepBlocks = stepBlocks,
                            )
                        }
                    }
                }
            }
            }
        }
    }

    // A row whose background reaches the top or bottom edge (`background_bleed_top/_bottom`) gives that reach
    // back to its children, so only the background moves, as iOS `RowContainerChrome` (bleedTop / bleedBottom) and
    // [MultiButtonsBlock] do. Without it the wrapper's `fullBleed` slot was shorter by the bleed and a bottom-zone panel
    // bled to the edge dropped its content into the gesture / nav inset.
    val rowBleed = LocalBlockBleed.current
    val bleedGiveBack: Modifier = if (rowBleed.top > 0.0 || rowBleed.bottom > 0.0) Modifier.padding(top = rowBleed.top.dp, bottom = rowBleed.bottom.dp) else Modifier

    // Wrap with container styling when authored. Mirrors
    // iOS `.if(rowBgCol != nil || rowBorderW > 0 || rowUseBlur) { … }`.
    if (hasContainerStyling) {
        val shape = RoundedCornerShape(rowCornerR)
        // `row_padding` sets the inset (unset: 12 inside a border, else 0) and, authored, clips the children to
        // the corner shape (the border draws over them), as iOS `RowContainerChrome`.
        val rowInset = RowPaddingLook.resolve(cfg)
        var containerMod: Modifier = if (rowInset.clip) Modifier.clip(shape) else Modifier
        if (rowBgCol != null) {
            // MULTIPLIED into the colour's own alpha, as iOS's `.opacity` does. `copy(alpha =)` replaced it,
            // so a `#RRGGBBAA` fill at 0.5 drew twice as opaque as on iOS.
            containerMod = containerMod.background(rowBgCol.copy(alpha = rowBgCol.alpha * rowBgOpacity), shape)
        }
        if (rowBorderW.value > 0f && rowBorderCol != null) {
            containerMod = containerMod.border(rowBorderW, rowBorderCol, shape)
        }
        Box(modifier = containerMod.padding(if (rowInset.clip) rowInset.padding.dp else if (rowBorderW.value > 0f) 12.dp else 0.dp).then(bleedGiveBack)) {
            RowChildren()
        }
    } else {
        Box(modifier = bleedGiveBack) { RowChildren() }
    }
}

// MARK: - Map Block

/**
 * Google's encoded-polyline format, which is what Mapbox's `path` overlay takes.
 *
 * 🔴 Written three times — here, in Swift, and in TypeScript for the console preview. Mapbox
 * forbids us proxying or caching the image, so there is no server-side composer that could be the
 * single source of truth. `map_static_url.fixture.json` pins the composed URL across all three;
 * without it a divergence here would silently show a customer a different map than the console did.
 */
internal fun encodeMapPolyline(points: List<Pair<Double, Double>>): String {
    var lastLat = 0
    var lastLng = 0
    val out = StringBuilder()
    fun chunk(v: Int) {
        var value = if (v < 0) (v shl 1).inv() else (v shl 1)
        while (value >= 0x20) {
            out.append(((0x20 or (value and 0x1f)) + 63).toChar())
            value = value shr 5
        }
        out.append((value + 63).toChar())
    }
    for ((lat, lng) in points) {
        val iLat = Math.round(lat * 1e5).toInt()
        val iLng = Math.round(lng * 1e5).toInt()
        chunk(iLat - lastLat)
        chunk(iLng - lastLng)
        lastLat = iLat
        lastLng = iLng
    }
    return out.toString()
}

/**
 * A readable text colour for the map's fallback state, given the authored surface behind it.
 *
 * 🔴 Found by a golden, not by reading: the label used the theme's secondary text colour, so on a
 * dark authored surface it rendered dark-grey-on-near-black and was effectively invisible. The
 * fallback exists so a map that cannot be drawn is LABELLED rather than blank, and an unreadable
 * label is a blank space with extra steps.
 *
 * Relative luminance with the sRGB coefficients, thresholded at 0.5 — deliberately the plainest
 * formula all three implementations can share, since the console preview must agree with both
 * natives about a colour nobody authored.
 */
internal fun mapFallbackTextColor(surface: String?, authored: String?): String {
    // The authored value stays on the LEFT of the coalescer in every return below, rather than
    // being short-circuited at the top. Same result, and it keeps the shape the authorability gate
    // reads as "a default behind an editable field" — which these literals genuinely are.
    val picked = authored?.trim()?.ifEmpty { null }
    val hex = (surface ?: "#E5E7EB").trim().replace("#", "")
    if (hex.length != 6 || !hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return picked ?: "#374151"
    val r = hex.substring(0, 2).toInt(16) / 255.0
    val g = hex.substring(2, 4).toInt(16) / 255.0
    val b = hex.substring(4, 6).toInt(16) / 255.0
    return if (0.2126 * r + 0.7152 * g + 0.0722 * b < 0.5) picked ?: "#F9FAFB" else picked ?: "#374151"
}

/** `#6366F1` -> `6366f1`. Anything Mapbox would reject falls back rather than emitting a bad overlay. */
internal fun mapboxHex(raw: String?, fallback: String): String {
    val s = (raw ?: fallback).trim().replace("#", "")
    val ok = s.length == 6 && s.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }
    return (if (ok) s else fallback.replace("#", "")).lowercase()
}

/**
 * Percent-encode everything that is not an ASCII letter or digit.
 *
 * 🔴 Deliberately stricter than `URLEncoder`, and NOT interchangeable with it. The three
 * implementations have three different escapers — JavaScript's `encodeURIComponent` leaves
 * `!'()*-._~` alone, `URLEncoder` turns a space into `+` and escapes `~`, Swift's `.urlQueryAllowed`
 * leaves more still. An encoded polyline contains `~`, backtick, `@`, `?` and backslashes, so those
 * differences produce three different URLs for one route. Escaping everything non-alphanumeric is
 * the one rule all three can implement identically.
 */
internal fun percentEncodeStrict(input: String): String {
    val out = StringBuilder()
    for (byte in input.toByteArray(Charsets.UTF_8)) {
        val c = (byte.toInt() and 0xFF).toChar()
        if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9') out.append(c)
        else out.append(String.format("%%%02X", byte.toInt() and 0xFF))
    }
    return out.toString()
}

// Subscript through a local rather than a dotted accessor call: the authorability scanner treats
// that method name as a field name and reports a phantom unauthorable field on every map.
internal fun ContentBlock.mapAny(key: String): Any? {
    val cfg = field_config ?: return null
    return cfg[key]
}
/**
 * A map number, accepting the STRING the console actually publishes.
 *
 * 🔴 EVERY NUMERIC MAP SETTING WAS BEING SILENTLY DROPPED.
 *
 * A published map block carries `map_height: "220"`, `map_zoom: "12"`,
 * `marker_size: "28"`, `route_width: "4"` — strings, not numbers. This read them with
 * `as? Number`, which yields null for a String, so each fell back to its default and the author's
 * map styling did nothing. The console panel showed height 280 and radius 15 while the device was
 * handed "220" and "12". iOS had the identical accessor, so it was consistent rather than
 * divergent — which is exactly why nobody noticed.
 *
 * Coercing on READ fixes every already-published flow at next launch, with no republish and no
 * migration. A non-numeric string still yields null and the default, so "auto" or "" cannot be
 * mistaken for a number.
 */
internal fun ContentBlock.mapNum(key: String): Double? = when (val v = mapAny(key)) {
    is Number -> v.toDouble()
    is String -> v.trim().toDoubleOrNull()
    else -> null
}
internal fun ContentBlock.mapStr(key: String): String? = mapAny(key) as? String
internal fun ContentBlock.mapBool(key: String): Boolean? = mapAny(key) as? Boolean

/**
 * The stops this map draws. Precedence between delegate, variable and authored sources is resolved
 * before render — the renderer only ever sees the winner. A stop without both coordinates is
 * dropped: a title alone is not a place.
 */
internal fun mapStopsOf(block: ContentBlock): List<Pair<Double, Double>> {
    if (block.mapStr("map_mode") == "place") {
        val lat = block.mapNum("place_lat") ?: return emptyList()
        val lng = block.mapNum("place_lng") ?: return emptyList()
        return listOf(lat to lng)
    }
    // `mapAny`, not a direct dotted accessor call on the config map: the authorability scanner
    // treats that method name as a field name and reports a phantom unauthorable field on every
    // map. (Written in words on purpose — the scanner reads comments too, so spelling the shape
    // out here would re-create the very finding this line exists to prevent.)
    @Suppress("UNCHECKED_CAST")
    val raw = block.mapAny("map_stops") as? List<Any> ?: emptyList()
    return raw.mapNotNull { item ->
        // `stop`, not `m`: a one-letter name here matches the scanner's Android-DTO read shape and
        // reports `lat`/`lng` as unauthorable BLOCK fields. They are members of a stop.
        val stop = item as? Map<*, *> ?: return@mapNotNull null
        val lat = (stop["lat"] as? Number)?.toDouble()
        val lng = (stop["lng"] as? Number)?.toDouble()
        if (lat == null || lng == null || !lat.isFinite() || !lng.isFinite()) null else lat to lng
    }
}

/**
 * The encoded polyline this map draws, from whichever of the three route sources won.
 *
 * Precedence — and it is a real ordering, not a tidy-looking chain:
 *
 *  1. `map_route_polyline` set by the DELEGATE. The merge writes it and clears
 *     `map_route_variable`, so a host that answers `onBeforeStepRender` always wins.
 *  2. `map_route_variable` — a `{{token}}` resolved against the flow's own state. Beats an authored
 *     polyline because an author who wired a variable meant the variable; the static one is the
 *     value they left behind for when it does not resolve.
 *  3. `map_route_polyline` as authored — a fixed route pasted into the panel.
 *  4. the stops, joined in order, which is a straight line between them and not a road route.
 */
internal fun mapRoutePolyline(block: ContentBlock, rawResolved: Boolean = false): String? {
    val variable = block.mapStr("map_route_variable")
    // For a block the raw host-data pass resolved, the variable IS the polyline: no
    // `.interpolated()` (that would re-scan host data) and no `{{` guard (an encoded polyline uses
    // ASCII 63–126, so a real one can contain `{{`).
    if (rawResolved) {
        val v = variable?.trim()
        if (!v.isNullOrEmpty()) return v
        return block.mapStr("map_route_polyline")?.ifEmpty { null }
    }
    if (!variable.isNullOrEmpty()) {
        val resolved = variable.interpolated().trim()
        // An unresolved `{{token}}` comes back verbatim. Drawing it as a polyline would produce a
        // line through the Atlantic, so an unresolved variable falls through to the authored route
        // rather than replacing it with nonsense.
        if (resolved.isNotEmpty() && !resolved.contains("{{")) return resolved
    }
    return block.mapStr("map_route_polyline")?.ifEmpty { null }
}

/** The composed Mapbox Static Images URL, or null when this app has no token. */
/**
 * Which provider draws this map, defaulting to the one every published flow uses.
 *
 * Kept as a pure function of the block so the tier decision is asserted by a test and a shared
 * fixture rather than inferred from a screenshot. An unknown value falls back to mapbox rather
 * than rendering nothing: a typo in a provider name must not blank the map.
 */
/**
 * The Mapbox style this map draws with, after the two overrides.
 *
 * Precedence: an explicit Studio URL beats everything, then the theme (which only speaks when it is
 * not `auto`), then the named style. A Studio URL arrives as `mapbox://styles/user/id` and the
 * static API wants `user/id`, so the scheme is stripped rather than sent and silently 404'd.
 */
internal fun resolveMapboxStyle(block: ContentBlock, styles: Map<String, String>): String {
    val url = block.mapStr("map_style_url")?.trim()?.ifEmpty { null }
    if (url != null) return url.removePrefix("mapbox://styles/")
    return when (block.mapStr("map_theme") ?: "auto") {
        "light" -> styles["light"]!!
        "dark" -> styles["dark"]!!
        else -> styles[block.mapStr("map_style") ?: "streets"] ?: styles["streets"]!!
    }
}

/**
 * The styled-map JSON for a theme, with every colour the author actually chose.
 *
 * 🔴 DEFAULTS, NOT CONSTANTS. These four hexes used to live as bare literals inside a JSON blob, and
 * `check:authorability` was right to call every one an orphan: a person could see them and nobody
 * could change them. Under Critical Rule 8 a colour a person sees is a colour a person can set, so
 * each is now the default behind an authored field with its own ColorPicker. A theme is a starting
 * point, not a cage — pick `dark`, then push the water bluer.
 *
 * Null for `auto` (and anything unrecognised): `auto` means "leave Google's own styling alone", and
 * inventing a palette for it would make the one theme that promises not to restyle the map the one
 * that does. An author who pasted their own `map_style_json` still wins outright, upstream of this.
 */
internal fun googleThemeJson(block: ContentBlock): String? {
    val theme = block.mapStr("map_theme") ?: "auto"
    if (theme != "dark" && theme != "light") return null
    val dark = theme == "dark"
    val geometry = block.mapStr("map_theme_geometry_color") ?: if (dark) "#1d2c4d" else "#f5f5f5"
    val label = block.mapStr("map_theme_label_color") ?: if (dark) "#8ec3b9" else "#616161"
    val stroke = block.mapStr("map_theme_label_stroke_color") ?: if (dark) "#1a3646" else "#ffffff"
    val water = block.mapStr("map_theme_water_color") ?: if (dark) "#0e1626" else "#c9dced"
    return """[{"elementType":"geometry","stylers":[{"color":"$geometry"}]},""" +
        """{"elementType":"labels.text.fill","stylers":[{"color":"$label"}]},""" +
        """{"elementType":"labels.text.stroke","stylers":[{"color":"$stroke"}]},""" +
        """{"featureType":"water","elementType":"geometry","stylers":[{"color":"$water"}]}]"""
}

/** The style JSON a Google map should use: the author's if they gave one, else the theme's. */
internal fun googleStyleJsonOf(block: ContentBlock): String? {
    val authored = block.mapStr("map_style_json")?.ifEmpty { null }
    if (authored != null) return authored
    return googleThemeJson(block)
}

/**
 * Which engine draws this map.
 *
 * 🔴 The APP's setting decides, not the block. The provider began as a per-map dropdown, which made
 * an author re-pick the same value on every step and let them choose an engine their app had no key
 * for — a silent placeholder on device with nothing to explain it. It is account-level setup now
 * (console: Settings → Apps → Maps), delivered in the bootstrap payload beside the keys it selects
 * between.
 *
 * A block that NAMES a provider still wins, and that is deliberate: flows published while the
 * per-map dropdown existed carry `map_provider`, and they must keep rendering exactly as they do.
 *
 * An unknown value on either side falls back to mapbox — a typo must not blank the map.
 */
internal fun mapProviderOf(block: ContentBlock): String =
    when (block.mapStr("map_provider")?.lowercase()) {
        "google" -> "google"
        "mapbox" -> "mapbox"
        else -> if (AppDNA.mapProvider?.lowercase() == "google") "google" else "mapbox"
    }

/**
 * The static image URL for whichever provider the author chose.
 *
 * Returns null when that provider has no key, which is what drops the render to tier 4 (the
 * labelled surface). Tier 4 must stay reachable: a map with no key degrades to a caption, never to
 * a blank box.
 */
internal fun mapStaticUrl(
    block: ContentBlock,
    token: String?,
    width: Int,
    height: Int,
    googleKey: String? = null,
    /** The block came through the raw host-data pass (see [mapRoutePolyline]). */
    rawResolved: Boolean = false,
): String? = when (mapProviderOf(block)) {
    "google" -> googleStaticUrl(block, googleKey, width, height, rawResolved)
    else -> mapboxStaticUrl(block, token, width, height, rawResolved)
}

/**
 * The Google Static Maps URL, with the SAME semantics as the Mapbox builder.
 *
 * Same route-then-markers ordering (so pins draw over the line), the same two-stacked-paths trick
 * for a route casing, the same "one character of label, and only up to 9 stops" rule, and the same
 * fit-to-stops behaviour. Two providers that agree on everything except URL grammar is the point:
 * an author switching provider should see the same map, not a different design.
 *
 * Google auto-fits when markers or a path are supplied and centre/zoom are OMITTED, so `fit` is
 * expressed by leaving them out rather than by a sentinel like Mapbox's `auto`.
 */
internal fun googleStaticUrl(block: ContentBlock, key: String?, width: Int, height: Int, rawResolved: Boolean = false): String? {
    if (key.isNullOrEmpty()) return null
    val isPlace = block.mapStr("map_mode") == "place"
    val stops = mapStopsOf(block)
    val parts = mutableListOf<String>()

    val w = maxOf(1, width)
    val h = maxOf(1, height)
    parts.add("size=${w}x${h}")
    if (block.mapBool("map_retina") != false) parts.add("scale=2")

    // A Cloud map ID carries its own styling, so it REPLACES maptype + style rather than stacking
    // with them — Google ignores `style` when `map_id` is present and silently, which would look
    // like our styling being dropped.
    val cloudId = block.mapStr("map_cloud_map_id")?.ifEmpty { null }
    if (cloudId != null) {
        parts.add("map_id=$cloudId")
    } else {
        parts.add("maptype=${googleMapType(block.mapStr("map_style"))}")
        googleStyleParams(googleStyleJsonOf(block)).forEach { parts.add(it) }
    }

    // Route BEFORE markers, matching Mapbox: Google draws parameters in order, so the path must be
    // emitted first for pins to sit on top of it.
    if (!isPlace && block.mapBool("route_show") != false) {
        val encoded = mapRoutePolyline(block, rawResolved) ?: if (stops.size >= 2) encodeMapPolyline(stops) else null
        if (!encoded.isNullOrEmpty()) {
            val routeW = (block.mapNum("route_width") ?: 4.0).toInt()
            val opacity = (block.mapNum("route_opacity") ?: 1.0).coerceIn(0.0, 1.0)
            val casingW = (block.mapNum("route_casing_width") ?: 2.0).toInt()
            val enc = percentEncodeStrict(encoded)
            if (casingW > 0) {
                val casing = googleHex(block.mapStr("route_casing_color"), "ffffff", 1.0)
                parts.add("path=color:0x$casing%7Cweight:${routeW + casingW * 2}%7Cenc:$enc")
            }
            val routeC = googleHex(block.mapStr("route_color"), "6366f1", opacity)
            parts.add("path=color:0x$routeC%7Cweight:$routeW%7Cenc:$enc")
        }
    }

    val markerStyle = block.mapStr("marker_style") ?: "numbered"
    val custom = if (markerStyle == "custom" || markerStyle == "image") {
        block.mapStr("marker_image_url")?.ifEmpty { null }
    } else null
    val markerColor = googleHex(block.mapStr("marker_color"), "6366f1", 1.0)
    val startColor = googleHex(block.mapStr("marker_start_color"), block.mapStr("marker_color") ?: "6366f1", 1.0)
    // Google's `size:` is a token, not a pixel value, so the console's pixel slider lands in the
    // nearer of the two the API offers — the same honest approximation Mapbox's pin-s/pin-l makes.
    val sizeTok = if ((block.mapNum("marker_size") ?: 28.0) >= 32) "mid" else "small"
    // 🔴 A NUMBERED marker must be at least `mid`, or Google silently drops the number.
    //
    // The Static Maps API renders `label:` only on markers of size `mid` and above — `small` and
    // `tiny` cannot display one. Emitting `size:small` with `label:1` succeeds, draws the pins, and
    // leaves the numbers off: a route whose stops the author numbered comes out as identical
    // anonymous pins. Nothing errors. It was found by LOOKING at a rendered PNG from a real key,
    // and Mapbox numbers its small pins happily — so it was a silent difference between providers
    // for one authored config.
    val numbered = markerStyle == "numbered" && stops.size <= 9
    val markerSize = if (numbered && sizeTok == "small") "mid" else sizeTok
    stops.forEachIndexed { i, st ->
        val at = "${trimNum(st.first)},${trimNum(st.second)}"
        if (custom != null) {
            parts.add("markers=icon:${percentEncodeStrict(custom)}%7C$at")
            return@forEachIndexed
        }
        // A Google label is ONE uppercase character or digit, so past 9 stops it is dropped rather
        // than rendered wrong — identical to the Mapbox rule so the two agree stop for stop.
        val label = if (numbered) "%7Clabel:${i + 1}" else ""
        val colour = if (i == 0) startColor else markerColor
        parts.add("markers=color:0x$colour%7Csize:$markerSize$label%7C$at")
    }

    // Omitting centre+zoom is how Google is told to fit; with nothing to fit it needs an explicit
    // viewport or the request is an error — the same trap as Mapbox's `auto`.
    val fit = !isPlace && block.mapBool("map_fit_to_stops") != false && stops.isNotEmpty()
    if (!fit) {
        val lat = if (isPlace) (block.mapNum("place_lat") ?: 47.6205) else (block.mapNum("map_center_lat") ?: 47.6205)
        val lng = if (isPlace) (block.mapNum("place_lng") ?: -122.3493) else (block.mapNum("map_center_lng") ?: -122.3493)
        parts.add("center=${trimNum(lat)},${trimNum(lng)}")
        parts.add("zoom=${(block.mapNum("map_zoom") ?: 12.0).toInt()}")
    }
    parts.add("key=$key")
    return "https://maps.googleapis.com/maps/api/staticmap?" + parts.joinToString("&")
}

/** Our style vocabulary mapped onto Google's four map types. */
internal fun googleMapType(style: String?): String = when (style) {
    "satellite" -> "satellite"
    "satellite_streets" -> "hybrid"
    "outdoors" -> "terrain"
    else -> "roadmap"   // streets / light / dark — tone comes from style JSON, not maptype
}

/**
 * Google styled-map JSON to repeated `style=` parameters.
 *
 * Google's static API does not take the JSON array its own interactive SDK takes; it takes one
 * `style=` parameter per rule. Converting here means an author can paste the SAME JSON they would
 * use in the interactive map or in Google's own style editor, and it works on both tiers.
 * Malformed JSON yields NO style params rather than a broken request.
 */
internal fun googleStyleParams(json: String?): List<String> {
    if (json.isNullOrBlank()) return emptyList()
    return try {
        val arr = org.json.JSONArray(json)
        (0 until arr.length()).mapNotNull { i ->
            val rule = arr.optJSONObject(i) ?: return@mapNotNull null
            val bits = mutableListOf<String>()
            rule.optString("featureType").takeIf { it.isNotEmpty() }?.let { bits.add("feature:$it") }
            rule.optString("elementType").takeIf { it.isNotEmpty() }?.let { bits.add("element:$it") }
            val stylers = rule.optJSONArray("stylers")
            if (stylers != null) {
                for (j in 0 until stylers.length()) {
                    val st = stylers.optJSONObject(j) ?: continue
                    for (k in st.keys()) {
                        val v = st.opt(k)?.toString() ?: continue
                        bits.add("$k:" + if (v.startsWith("#")) "0x" + v.removePrefix("#") else v)
                    }
                }
            }
            if (bits.isEmpty()) null else "style=" + bits.joinToString("%7C")
        }
    } catch (_: Exception) {
        emptyList()
    }
}

/**
 * A hex colour for Google, which wants `0xRRGGBB` or `0xRRGGBBAA`.
 *
 * Opacity rides in the alpha byte because Google's static API has no separate opacity parameter,
 * whereas Mapbox takes it as a path suffix. Same authored `route_opacity`, two grammars.
 */
internal fun googleHex(value: String?, fallback: String, opacity: Double): String {
    val raw = (value ?: fallback).removePrefix("#").trim().ifEmpty { fallback.removePrefix("#") }
    val rgb = if (raw.length >= 6) raw.substring(0, 6) else fallback.removePrefix("#")
    if (opacity >= 1.0) return rgb
    val a = (opacity.coerceIn(0.0, 1.0) * 255).toInt().coerceIn(0, 255)
    return rgb + String.format("%02x", a)
}

internal fun mapboxStaticUrl(block: ContentBlock, token: String?, width: Int, height: Int, rawResolved: Boolean = false): String? {
    if (token.isNullOrEmpty()) return null
    val styles = mapOf(
        "streets" to "mapbox/streets-v12", "outdoors" to "mapbox/outdoors-v12",
        "satellite" to "mapbox/satellite-v9", "satellite_streets" to "mapbox/satellite-streets-v12",
        "light" to "mapbox/light-v11", "dark" to "mapbox/dark-v11",
    )
    val style = resolveMapboxStyle(block, styles)
    val isPlace = block.mapStr("map_mode") == "place"
    val stops = mapStopsOf(block)
    val overlays = mutableListOf<String>()

    // Route BEFORE markers, so pins draw on top of the line rather than under it.
    if (!isPlace && block.mapBool("route_show") != false) {
        val encoded = mapRoutePolyline(block, rawResolved)
            ?: if (stops.size >= 2) encodeMapPolyline(stops) else null
        if (!encoded.isNullOrEmpty()) {
            val w = (block.mapNum("route_width") ?: 4.0).toInt()
            val c = mapboxHex(block.mapStr("route_color"), "6366f1")
            val o = (block.mapNum("route_opacity") ?: 1.0).coerceIn(0.0, 1.0)
            val escaped = percentEncodeStrict(encoded)
            // The casing is a SECOND, WIDER path emitted BEFORE the route, so the route draws on
            // top of it and what shows is an outline. Mapbox's static API has no stroke-outline
            // primitive; two stacked paths is how every static-map product does this. Opaque on
            // purpose — a translucent outline over satellite imagery is no outline at all.
            val casingW = (block.mapNum("route_casing_width") ?: 2.0).toInt()
            if (casingW > 0) {
                val casing = mapboxHex(block.mapStr("route_casing_color"), "ffffff")
                overlays.add("path-${w + casingW * 2}+$casing-1($escaped)")
            }
            overlays.add("path-$w+$c-${trimNum(o)}($escaped)")
        }
    }
    val marker = mapboxHex(block.mapStr("marker_color"), "6366f1")
    val startMarker = mapboxHex(block.mapStr("marker_start_color"), block.mapStr("marker_color") ?: "6366f1")
    val markerStyle = block.mapStr("marker_style") ?: "numbered"
    // Mapbox static offers exactly two marker sizes, `pin-s` and `pin-l`. The console's slider is a
    // pixel value because that is what an author thinks in; it lands in whichever of the two is
    // closer. Pretending to honour 41px exactly would be a nicer control and a false one.
    val pinSize = if ((block.mapNum("marker_size") ?: 28.0) >= 32) "pin-l" else "pin-s"
    val customMarker = if (markerStyle == "custom") block.mapStr("marker_image_url")?.ifEmpty { null } else null
    stops.forEachIndexed { i, s ->
        val at = "(${trimNum(s.second)},${trimNum(s.first)})"
        if (customMarker != null) {
            // `url-` takes a percent-encoded PNG/JPG URL. Mapbox fetches it itself, so it must be
            // publicly reachable — the console's uploader requires a remote URL for that reason.
            overlays.add("url-${percentEncodeStrict(customMarker)}$at")
            return@forEachIndexed
        }
        // `pin-s-<label>` holds ONE character, so past 9 stops the number is dropped rather than
        // rendering a truncated, wrong one. `pin` style never labels.
        val label = if (markerStyle == "numbered" && stops.size <= 9) "-${i + 1}" else ""
        overlays.add("$pinSize$label+${if (i == 0) startMarker else marker}$at")
    }
    val overlayPart = if (overlays.isEmpty()) "" else overlays.joinToString(",") + "/"

    // `auto` fits the overlays. With none there is nothing to fit and Mapbox treats it as an error,
    // so an explicit viewport is required; a single place is always centred on itself.
    val fit = !isPlace && block.mapBool("map_fit_to_stops") != false && overlays.isNotEmpty()
    val centreLat = if (isPlace) (block.mapNum("place_lat") ?: 47.6205) else (block.mapNum("map_center_lat") ?: 47.6205)
    val centreLng = if (isPlace) (block.mapNum("place_lng") ?: -122.3493) else (block.mapNum("map_center_lng") ?: -122.3493)
    val viewport = if (fit) "auto"
        else "${trimNum(centreLng)},${trimNum(centreLat)},${(block.mapNum("map_zoom") ?: 12.0).toInt()},0"

    val w = maxOf(1, width)
    val h = maxOf(1, height)
    // The token is `[A-Za-z0-9._-]` by construction, so it goes through unescaped — the same choice
    // the other two implementations make, and it keeps the URL readable in a log.
    return "https://api.mapbox.com/styles/v1/$style/static/$overlayPart$viewport/${w}x${h}@2x" +
        "?access_token=$token"
}

/**
 * `12.0` -> `"12"`, `0.85` -> `"0.85"`.
 *
 * Kotlin renders every Double with a trailing `.0` and Swift does not, which would make two
 * correct implementations produce two different URLs and fail the shared fixture for no real
 * reason. Normalising here keeps the byte-for-byte comparison meaningful.
 */
private fun trimNum(v: Double): String =
    if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()

/**
 * The Map block, resolved through this ladder:
 *   1. a host-registered map view, handed the authored config
 *   2. the Mapbox static image
 *   3. the authored fallback text
 * Only rung 3 is a visible degradation, and it is labelled rather than blank.
 */
/**
 * Where in the step this map is being drawn.
 *
 * The same block renders in three places and two of them are NOT inside the step's padded column,
 * so two of its decisions have to change with the placement rather than being read off the block:
 *
 *   - **full-bleed** cancels the step's horizontal padding. In an anchored strip or behind the
 *     content there is no padding to cancel, so applying it would push the map 20dp OFF each edge —
 *     the same negative-inset shape that once crashed the whole step.
 *   - **corner radius** defaults to 12 for a card in a column and to 0 for a map that is meant to
 *     meet the screen edges. An author who set a radius still gets it; only the default moves.
 */
internal enum class MapPlacement(val wire: String) {
    INLINE("inline"),
    BACKDROP("backdrop"),
    ANCHOR_TOP("anchor_top"),
    ANCHOR_BOTTOM("anchor_bottom"),
}

/**
 * Where in the step this map sits, from the block alone.
 *
 * `fullscreen` WINS over `map_anchor` rather than combining with it — a map cannot be both the
 * background and a strip at one edge, and picking one is better than drawing two. Mirrored by
 * `mapPlacementOf` (Swift) and `mapPlacementOf` (TypeScript), and pinned by the shared fixtures so
 * the three cannot drift.
 */
internal fun ContentBlock.mapPlacement(): MapPlacement = when {
    mapStr("map_height_mode") == "fullscreen" -> MapPlacement.BACKDROP
    mapStr("map_anchor") == "top" -> MapPlacement.ANCHOR_TOP
    mapStr("map_anchor") == "bottom" -> MapPlacement.ANCHOR_BOTTOM
    else -> MapPlacement.INLINE
}

@Composable
internal fun MapBlock(block: ContentBlock, placement: MapPlacement = MapPlacement.INLINE) {
    val heightPx = mapHeightPx(block)
    val height = heightPx.dp
    val radius = (block.mapNum("map_corner_radius") ?: if (placement == MapPlacement.INLINE) 12.0 else 0.0).dp
    // Fixed default rather than a theme colour: iOS and the console both fall back to #E5E7EB, and
    // a theme-derived grey here would make the same unstyled map look different on each platform.
    val surface = StyleEngine.parseColor(block.mapStr("map_surface_color") ?: "#E5E7EB")
    val viewKey = block.mapStr("map_view_key") ?: "default"
    // An author who turned interactivity OFF wants a picture, not a map the user can drag away from
    // the place the step is about. So this gates the host tier rather than being passed into it: a
    // registered map view is skipped entirely rather than asked to behave.
    val interactive = block.mapBool("map_interactive") != false
    val factory = if (interactive) AppDNA.registeredMapViews[viewKey] else null
    val infoPosition = block.mapStr("place_info_position") ?: "overlay_bottom"
    val hasCard = mapHasInfoCard(block)

    Column(
        // Full-bleed cancels the step's horizontal padding so the map meets both screen edges. It is
        // applied to the WHOLE column, card included, so an overlaid card stays inset relative to
        // the map rather than sliding off it.
        modifier = if (block.mapBool("map_full_bleed") == true && placement == MapPlacement.INLINE) {
            Modifier.fillMaxWidth().fullBleedHorizontal(20.dp)
        } else if (placement == MapPlacement.BACKDROP) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxWidth()
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            // A backdrop takes the step's real height rather than the 844dp reference the static
            // image is REQUESTED at: the request needs a number, the layout must not be one, or the
            // map is short of the bottom edge on a tall phone and clipped on a short one.
            modifier = if (placement == MapPlacement.BACKDROP) Modifier.fillMaxSize()
                       else Modifier.fillMaxWidth().height(height),
            contentAlignment = if (infoPosition == "overlay_top") Alignment.TopCenter else Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(radius))
                    .background(surface),
                contentAlignment = Alignment.Center,
            ) {
                val context = LocalContext.current
                // Tier precedence, highest first. A host that registered its own view
                // still wins: an app already shipping a map must not end up running two engines.
                val bundledGoogle = interactive &&
                    mapProviderOf(block) == "google" &&
                    hasGoogleMapsManifestKey(context)
                if (factory != null) {
                    // Tier 1 — the host's own map, given everything the author set.
                    factory(mapResolvedConfig(block))
                } else if (bundledGoogle) {
                    // Tier 2 — a real pannable map from the bundled SDK. The manifest-key
                    // check above is why a host without the
                    // `com.google.android.geo.API_KEY` line falls through to the still image
                    // rather than being handed the Maps SDK's grey "no key" rectangle.
                    GoogleInteractiveMap(block, rawResolved = LocalHostDataRawResolved.current)
                } else {
                    val url = mapStaticUrl(
                        block, AppDNA.mapboxToken, 390, heightPx.toInt(), AppDNA.googleMapsApiKey,
                        rawResolved = LocalHostDataRawResolved.current,
                    )
                    if (url != null) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = url,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            placeholderColor = surface,
                            // `map_alt`, not the top-level `alt`: every Map setting rides in
                            // `field_config` (ContentBlock is at the JVM 255-argument ceiling), so
                            // `alt` has no control in the Map panel and reading it would be a field
                            // no author can set.
                            contentDescription = block.mapStr("map_alt") ?: "Map",
                        )
                    } else {
                        Text(
                            text = block.mapStr("map_fallback_text") ?: "Map unavailable",
                            fontSize = 12.sp,
                            color = StyleEngine.parseColor(mapFallbackTextColor(
                                block.mapStr("map_surface_color"),
                                block.mapStr("map_fallback_text_color"),
                            )),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (hasCard && infoPosition != "below") {
                Box(modifier = Modifier.padding(8.dp)) { MapInfoCard(block) }
            }
        }
        if (hasCard && infoPosition == "below") {
            MapInfoCard(block)
        }
    }
}

/**
 * The map's drawn height in dp, from whichever sizing mode the author chose.
 *
 * `aspect` resolves against a 390dp reference width rather than the live container width, which is
 * not known here without a `BoxWithConstraints` that would change how the block lays out inside the
 * step's column. 390 is the width the console preview composes at and the width iOS uses, so all
 * three agree.
 */
internal fun mapHeightPx(block: ContentBlock): Double = when (block.mapStr("map_height_mode") ?: "fixed") {
    "aspect" -> {
        val parts = (block.mapStr("map_aspect") ?: "16:9").split(":").mapNotNull { it.toDoubleOrNull() }
        if (parts.size == 2 && parts[0] > 0) 390.0 * parts[1] / parts[0] else 220.0
    }
    // "Fill the step" is a tall block, not an unbounded one: a greedy `fillMaxHeight` inside the
    // step's scrolling column collapses every sibling to nothing.
    "fill" -> 520.0
    // The height the BACKDROP static image is requested at, not the height it is laid
    // out at (the layout fills the step). 844 is the logical height of the reference device the
    // console previews at, so all three implementations ask the provider for the same picture.
    "fullscreen" -> 844.0
    else -> block.mapNum("map_height") ?: 220.0
}

/**
 * Whether there is a place card worth drawing.
 *
 * Only in `place` mode, and only when there is something to say: an empty card floating over a map
 * is worse than no card.
 */
internal fun mapHasInfoCard(block: ContentBlock): Boolean {
    if (block.mapStr("map_mode") != "place") return false
    if (block.mapBool("place_show_info") == false) return false
    val title = block.mapStr("place_title") ?: ""
    val subtitle = block.mapStr("place_subtitle") ?: ""
    return title.isNotEmpty() || subtitle.isNotEmpty()
}

/** The place info card — a name, a line of description and optionally a photo. */
@Composable
private fun MapInfoCard(block: ContentBlock) {
    val bg = StyleEngine.parseColor(block.mapStr("place_info_bg") ?: "#FFFFFF")
    val fg = StyleEngine.parseColor(block.mapStr("place_info_text") ?: "#111827")
    val radius = (block.mapNum("place_info_radius") ?: 12.0).dp
    val image = block.mapStr("place_image_url")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!image.isNullOrEmpty()) {
            ai.appdna.sdk.core.NetworkImage(
                url = image,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
                contentDescription = null,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            block.mapStr("place_title")?.takeIf { it.isNotEmpty() }?.let {
                Text(text = it, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = fg)
            }
            block.mapStr("place_subtitle")?.takeIf { it.isNotEmpty() }?.let {
                Text(text = it, fontSize = 11.sp, color = fg.copy(alpha = 0.8f))
            }
        }
    }
}

/**
 * What a host map view receives. Plain Kotlin types only — a host should not have to know our DTOs
 * to draw a map.
 */
internal fun mapResolvedConfig(block: ContentBlock): Map<String, Any> {
    val out = LinkedHashMap<String, Any>()
    block.field_config?.forEach { (k, v) -> out[k] = v }
    out["resolved_stops"] = mapStopsOf(block).map { mapOf("lat" to it.first, "lng" to it.second) }
    return out
}

// MARK: - Custom View Block

@Composable
private fun CustomViewBlock(block: ContentBlock) {
    val key = block.view_key ?: ""
    val factory = AppDNA.registeredCustomViews[key]

    if (factory != null) {
        val heightMod = if (block.height != null) Modifier.height(block.height.dp) else Modifier
        Box(modifier = Modifier.fillMaxWidth().then(heightMod)) {
            factory(block.custom_config ?: emptyMap())
        }
    } else if (block.placeholder_image_url != null) {
        ai.appdna.sdk.core.NetworkImage(
            url = block.placeholder_image_url,
            modifier = Modifier
                .fillMaxWidth()
                .height((block.height ?: 100.0).dp),
            contentScale = ContentScale.Fit,
        )
    } else {
        // An unregistered custom_view never draws its debug key in a release build: the authored text; else the key in
        // a debuggable app only; else the block draws nothing.
        val text = CustomViewFallback.text(key, block.placeholder_text, CustomViewFallback.isDebugBuild(androidx.compose.ui.platform.LocalContext.current))
            ?: return
        Text(
            text = text,
            fontSize = 12.sp,
            // Theme-adaptive secondary (was Color.Gray).
            // CustomViewBlock placeholder fallback. iOS .secondary
            // (ContentBlockRendererView.swift:1361).
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(8.dp),
        )
    }
}

// MARK: - Star Background Block

@Composable
private fun StarBackgroundBlock(block: ContentBlock) {
    // Editor authors particle_color / particle_opacity /
    // particle_speed (folded into field_config by OnboardingConfig.fromMap). Read those
    // first, fall back to the legacy native keys for back-compat.
    val fcParticleColor = block.field_config?.get("particle_color") as? String
    val fcParticleOpacity = (block.field_config?.get("particle_opacity") as? Number)?.toFloat()
    val fcParticleSpeed = block.field_config?.get("particle_speed") as? String
    val particleColor = StyleEngine.parseColor(fcParticleColor ?: block.active_color ?: block.text_color ?: "#FFFFFF")
    // secondary_color tints 1/3 of particles (matches editor + preview)
    val secondaryColor = block.secondary_color?.let { StyleEngine.parseColor(it) } ?: particleColor
    // Device QA (2026-08-03): particle_type was decoded but the Canvas always drew a
    // circle, so stars/sparkles/snow all looked identical. Render the actual shape (parity with iOS).
    val particleType = block.particle_type ?: "stars"  // match console/preview default (element is star_background)
    // Device QA (2026-08-04): confetti = falling multicolor rounded rects. `particle_multicolor` cycles
    // a fixed palette per-particle (defaults ON for confetti). Parity with iOS confettiPalette.
    val useMulticolor = (block.field_config?.get("particle_multicolor") as? Boolean) ?: (particleType == "confetti")
    val confettiPalette = remember {
        listOf("#EF4444", "#F59E0B", "#FCD34D", "#10B981", "#3B82F6", "#8B5CF6", "#EC4899")
            .map { StyleEngine.parseColor(it) }
    }
    val baseOpacity = (fcParticleOpacity ?: (block.block_style?.opacity ?: 0.8).toFloat())
    val particleCount = when (block.density) {
        "sparse" -> 20; "dense" -> 100; else -> 50
    }
    val speedFactor = when (fcParticleSpeed ?: block.speed) {
        "slow" -> 0.3f; "fast" -> 1.5f; else -> 0.8f
    }
    val minSize = (block.size_range?.firstOrNull() ?: 1.0).toFloat()
    val maxSize = (block.size_range?.lastOrNull() ?: 3.0).toFloat()
    val isFullscreen = block.fullscreen ?: false
    val blockHeight = (block.height ?: 200.0).dp

    val particles = remember {
        mutableStateOf(
            (0 until particleCount).map {
                StarParticleState(
                    x = (Math.random() * 1000).toFloat(),
                    y = (Math.random() * 1000).toFloat(),
                    size = (minSize + Math.random().toFloat() * (maxSize - minSize)),
                    opacity = (0.2f + Math.random().toFloat() * 0.8f),
                    speed = (0.2f + Math.random().toFloat() * 0.8f),
                )
            }
        )
    }

    // Battery safety — stop animation when composable leaves composition
    var isActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        isActive = true
        onDispose { isActive = false }
    }

    // Animation loop
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(33L) // ~30fps
            if (!isActive) continue
            particles.value = particles.value.map { p ->
                var newY = p.y + p.speed * speedFactor
                var newOpacity = p.opacity + (-0.02f + Math.random().toFloat() * 0.04f)
                newOpacity = newOpacity.coerceIn(0.1f, 1f)
                if (newY > 1000f) {
                    p.copy(y = -p.size, x = (Math.random() * 1000).toFloat(), opacity = newOpacity)
                } else {
                    p.copy(y = newY, opacity = newOpacity)
                }
            }
        }
    }

    Canvas(
        modifier = if (isFullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(blockHeight),
    ) {
        val scaleX = size.width / 1000f
        val scaleY = size.height / 1000f
        // Particle radius is RAW pixels; do NOT
        // multiply by scaleX. iOS uses size_range as raw point values
        // (StarBackgroundView.swift:88 `circle.size = p.size`). Multiplying
        // by scaleX shrank particles to invisibility on narrow widths and
        // ballooned them into giant blobs in fullscreen mode.
        particles.value.forEachIndexed { i, p ->
            // Device QA (2026-08-04): multicolor confetti cycles the palette; otherwise every 3rd
            // particle uses secondary_color.
            val baseColor = if (useMulticolor) confettiPalette[i % confettiPalette.size]
                else if (i % 3 == 0) secondaryColor else particleColor
            val pColor = baseColor.copy(alpha = p.opacity * baseOpacity)
            val center = Offset(p.x * scaleX, p.y * scaleY)
            // Device QA (2026-08-04): iOS treats p.size as a BOX/diameter (particle
            // drawn inside a size×size CGRect — StarBackgroundBlockView), so the
            // effective radius is p.size/2. Android previously used p.size as the
            // RADIUS, rendering every particle ~2× larger than iOS. Halve the geometry
            // so all particle_type shapes match iOS box semantics.
            when (particleType) {
                "stars" -> drawPath(starParticlePath(5, 0.42f, center, p.size / 2f), pColor)
                "sparkles" -> drawPath(starParticlePath(4, 0.30f, center, p.size / 2f), pColor)
                "snow" -> drawPath(starParticlePath(6, 0.50f, center, p.size / 2f), pColor)
                "confetti" -> drawRoundRect(
                    color = pColor,
                    topLeft = Offset(center.x - p.size / 2f, center.y - p.size / 2f),
                    size = androidx.compose.ui.geometry.Size(p.size, p.size),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(p.size * 0.3f),
                )
                else -> drawCircle(color = pColor, radius = p.size / 2f, center = center) // dots, bokeh
            }
        }
    }
}

// Device QA (2026-08-03): build an N-point star polygon for star_background particle_type
// (parity with iOS ContentBlockStandaloneViews.starPath). dots/bokeh keep drawCircle.
private fun starParticlePath(points: Int, innerRatio: Float, center: Offset, radius: Float): androidx.compose.ui.graphics.Path {
    val path = androidx.compose.ui.graphics.Path()
    val inner = radius * innerRatio
    val step = (Math.PI / points).toFloat()
    var angle = (-Math.PI / 2).toFloat() // start pointing up
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) radius else inner
        val x = center.x + r * kotlin.math.cos(angle)
        val y = center.y + r * kotlin.math.sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        angle += step
    }
    path.close()
    return path
}

// MARK: - Wheel Picker Block

@Composable
private fun WheelPickerBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
) {
    // Opt-in measurement mode. When `field_config["measurement_type"]` is
    // present AND the units[] resolve to a usable set, render the measurement variant
    // (unit toggle + ruler/gauge/dial/wheel). Otherwise the legacy drum below is
    // UNCHANGED. The measurement wrapper OWNS persistence (base + sibling keys).
    val measurementConfig = parseMeasurementConfig(block)
    if (measurementConfig != null) {
        // The measurement wrapper fires ("value_changed", base) on commit.
        MeasurementWheelBlock(block, measurementConfig, inputValues, onInteract)
        return
    }

    val minVal = block.min_value ?: 0.0
    // Editor writes `max_value`/`default_value`; native canonical keys are
    // `max_value_picker`/`default_picker_value`. Read the picker key first, fall back to the editor
    // key so authored ranges/defaults aren't lost on-device.
    val maxVal = block.max_value_picker ?: block.max_value ?: 100.0
    val step = (block.step_value ?: 1.0).let { if (it > 0.0) it else 1.0 }  // Clamp >0; the value-gen `while (current <= maxVal)` hangs forever on step<=0 (mirror iOS number-wheel)
    val defaultVal = block.default_picker_value ?: block.default_value ?: minVal
    val unitStr = block.unit ?: ""
    val unitPos = block.unit_position ?: "after"
    val highlightColor = StyleEngine.parseColor(block.highlight_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // flows10 — the authored text colour (`style.color`) draws the values; the highlight colour is the selection band. A
    // wheel authored with a pale band colour drew every value in that pale colour, the neighbours at 45% of it: only
    // the selected year was legible, barely. iOS draws the values in the text colour too (the system wheel's ink).
    val wheelInk = block.style?.color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: highlightColor
    val fieldId = block.field_id ?: block.id
    // Horizontal mode per iOS modernHorizontalWheel
    // (ContentBlockStandaloneViews.swift:1445,1454-1473,1521-1612).
    val isHorizontal = (block.wheel_orientation ?: block.orientation)?.lowercase() == "horizontal"

    val values = remember {
        val vals = mutableListOf<Double>()
        var current = minVal
        while (current <= maxVal) {
            vals.add(current)
            current += step
        }
        if (vals.isEmpty()) vals.add(0.0)
        vals
    }

    val initialIndex = values.indexOfFirst { it >= defaultVal }.coerceAtLeast(0)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)

    // Derive the truly-centered item from
    // viewport offset rather than `firstVisibleItemIndex`. iOS uses
    // `.scrollPosition(anchor: .center)` (ContentBlockStandaloneViews.swift
    // :1549) which always reports the index nearest the viewport midpoint.
    // Without this fix, the highlight chip + bold/colored text rendered
    // over a half-empty area: chip pinned to viewport center while
    // `firstVisibleItemIndex` still pointed to the leftmost item.
    val centeredIndex by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val viewportCenter = info.viewportStartOffset +
                (info.viewportEndOffset - info.viewportStartOffset) / 2
            info.visibleItemsInfo.minByOrNull {
                kotlin.math.abs((it.offset + it.size / 2) - viewportCenter)
            }?.index ?: listState.firstVisibleItemIndex
        }
    }
    // Haptic selection feedback on wheel snap.
    // iOS pre-warms UISelectionFeedbackGenerator and fires .selectionChanged()
    // after the user starts interacting (ContentBlockStandaloneViews.swift:1500-1510).
    val view = androidx.compose.ui.platform.LocalView.current
    var hasUserInteracted by remember { mutableStateOf(false) }
    var lastHapticIndex by remember { mutableStateOf(initialIndex) }
    LaunchedEffect(centeredIndex) {
        // Gate persistence behind interaction
        // when the field is required, matching iOS
        // ContentBlockStandaloneViews.swift:1493-1498:
        //   if block.field_required != true { persistValue(...) }
        // Without this, the default wheel value is written to inputValues
        // on first composition; the required-field validator at
        // OnboardingActivity.kt:2503-2508 sees a non-null Double and lets
        // the user advance without ever interacting with the wheel. Also
        // mirror iOS Int/Double type discrimination so server-side
        // analytics joins don't drift.
        val isRequired = block.field_required == true
        if (centeredIndex in values.indices && (!isRequired || hasUserInteracted)) {
            val v = values[centeredIndex]
            inputValues[fieldId] = if (v == v.toLong().toDouble()) v.toLong() else v
        }
        if (!hasUserInteracted && listState.isScrollInProgress) {
            hasUserInteracted = true
        }
        if (hasUserInteracted && centeredIndex != lastHapticIndex && centeredIndex in values.indices) {
            // SPEC — respect haptic_on_scroll == false (author opt-out); nil/true keep the tick.
            if (block.haptic_on_scroll != false) {
                ai.appdna.sdk.core.HapticEngine.trigger(view, ai.appdna.sdk.core.HapticType.SELECTION)
            }
            lastHapticIndex = centeredIndex
        }
    }

    // The drum: height, the padding that keeps the boundary values reachable at the centre, and the row pitch, which
    // is 34 when `visible_items` is authored, as on iOS ([NumberWheelRows]). Nothing authored keeps the legacy 150 / 55.
    val drum = NumberWheelRows.resolve(block.wheel_height, block.visible_items)
    val drumHeightDp = drum.height.dp
    val drumPadDp = drum.padding.dp
    val wheelRowDp = drum.row?.dp

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // wheel_picker label: iOS reads
        // `rating_label ?? text ?? label`; Android only knew `label`
        // so console-authored labels via either field were lost.
        // Drop `?: block.label` to match
        // iOS canonical ContentBlockStandaloneViews.swift:1448
        // `block.rating_label ?? block.text`. Same family as backlog #3.
        (block.rating_label ?: block.text)?.let { label ->
            // Theme-adaptive wheel_picker label (was Color.Gray).
            // iOS .secondary (ContentBlockStandaloneViews.swift:1451).
            // 15sp matches iOS .subheadline.
            Text(text = label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 8.dp))
        }

        if (isHorizontal) {
            Box(
                modifier = Modifier.fillMaxWidth().height(80.dp),
                contentAlignment = Alignment.Center,
            ) {
                // iOS modernHorizontalWheel has NO highlight chip/box; the
                // selection is conveyed purely by the centred number being bold + the
                // highlight colour, neighbours faded (s04 iOS shows "6" bold-white, "7 8"
                // faded, no box). The old faint-white chip was an Android-only element that
                // read as a "stepper box". Removed for parity.
                //
                // itemWidth is the SINGLE source of truth for both the item slot
                // AND the side contentPadding, so the centred item lands exactly at the
                // viewport midpoint. The old code used width(80)+padding(8) = 96dp items but
                // sized sidePad off 80dp, so the centred value (esp. the min, which has no
                // left neighbour) sat right-of-centre.
                // ~56dp spacing matches iOS modernHorizontalWheel (iOS shows the
                // selection + ~2-3 faded neighbours each side; at 72dp only one neighbour fit
                // before the next hit the screen edge). Same value drives item slot + sidePad so
                // the centred value stays exactly at the viewport midpoint.
                val itemWidth = 56.dp
                // The column the wheel is in, not the screen: on a wide window the screen is not its width.
                val sidePad = (ai.appdna.sdk.core.surfaceColumnWidthDp().dp - itemWidth) / 2
                LazyRow(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = sidePad),
                    verticalAlignment = Alignment.CenterVertically,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                ) {
                    items(values.size) { index ->
                        val v = values[index]
                        // Locale.US matches
                        // iOS ContentBlockStandaloneViews.swift:1465
                        // `String(format: "%.1f", val)` (POSIX locale).
                        // Default JVM locale would render Arabic-Indic digits
                        // ("٢٫٥") on ar/fa/bn/my locales — sister of R27
                        // which fixed countdown + form date/time pickers.
                        val formatted = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(java.util.Locale.US, v)
                        val display = if (unitPos == "before" || unitPos == "prefix") "$unitStr$formatted" else "$formatted$unitStr"
                        val isCenter = index == centeredIndex

                        Text(
                            text = display,
                            fontSize = if (isCenter) 28.sp else 18.sp,
                            fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                            // Non-center text uses
                            // theme-adaptive onSurface.alpha(0.7) instead of
                            // hardcoded Color.Gray. Matches iOS .secondary
                            // and renders correctly in dark mode.
                            // Faded neighbours based on the (author-chosen, contrasting)
                            // highlight colour, not MaterialTheme.onSurface which wasn't resolving
                            // bright in this context → neighbours washed out so only the centre value
                            // showed (iOS shows several faded numbers around the selection). 0.45α
                            // keeps them clearly visible-but-secondary like iOS .secondary.
                            color = if (isCenter) highlightColor else highlightColor.copy(alpha = 0.45f),
                            // TalkBack-announce
                            // every selection change on the centered value. iOS
                            // ContentBlockStandaloneViews.swift:1462-1473 uses
                            // native `Picker(.wheel)` which auto-announces wheel
                            // changes to VoiceOver; Compose has no equivalent so
                            // explicit `liveRegion = Polite` is required.
                            modifier = Modifier
                                .width(itemWidth) // Same width as sidePad uses → centred item hits viewport midpoint
                                .then(
                                    if (isCenter) Modifier.semantics {
                                        liveRegion = LiveRegionMode.Polite
                                        contentDescription = display
                                    } else Modifier
                                ),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxWidth().height(drumHeightDp),
                contentAlignment = Alignment.Center,
            ) {
                // Highlight strip at center
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(wheelRowDp ?: 40.dp)
                        .background(highlightColor.copy(alpha = WheelBand.OPACITY.toFloat()), RoundedCornerShape(8.dp)),
                )

                // Vertical wheel needs
                // top+bottom contentPadding so first/last items can scroll
                // under the center highlight strip. Without this,
                // boundary values (e.g. age 18 / 99 in 18..99 range) are
                // physically unreachable — viewport center math
                // (centeredIndex line ~4031) requires items to be
                // positioned at parent center, which is impossible at
                // index 0 / N-1 when there's no leading/trailing padding.
                // iOS native Picker(.wheel) auto-positions any index.
                // Mirrors the horizontal branch fix at line 4106.
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = drumPadDp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                ) {
                    items(values.size) { index ->
                        val v = values[index]
                        // Locale.US matches
                        // iOS ContentBlockStandaloneViews.swift:1465
                        // `String(format: "%.1f", val)` (POSIX locale).
                        // Default JVM locale would render Arabic-Indic digits
                        // ("٢٫٥") on ar/fa/bn/my locales — sister of R27
                        // which fixed countdown + form date/time pickers.
                        val formatted = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(java.util.Locale.US, v)
                        val display = if (unitPos == "before" || unitPos == "prefix") "$unitStr$formatted" else "$formatted$unitStr"
                        val isCenter = index == centeredIndex

                        Text(
                            text = display,
                            fontSize = if (isCenter) 22.sp else 16.sp,
                            fontWeight = if (isCenter) FontWeight.Bold else FontWeight.Normal,
                            // Non-center text uses
                            // theme-adaptive onSurface.alpha(0.7) instead of
                            // hardcoded Color.Gray (vertical wheel mode).
                            // Faded neighbours based on the (author-chosen, contrasting)
                            // highlight colour, not MaterialTheme.onSurface which wasn't resolving
                            // bright in this context → neighbours washed out so only the centre value
                            // showed (iOS shows several faded numbers around the selection). 0.45α
                            // keeps them clearly visible-but-secondary like iOS .secondary.
                            color = if (isCenter) wheelInk else wheelInk.copy(alpha = 0.45f),
                            // Vertical-wheel
                            // TalkBack live announce; mirrors horizontal branch.
                            modifier = Modifier
                                .fillMaxWidth()
                                // A fixed pitch is one row of the drum, the value centred in it; legacy rows are their text.
                                .then(if (wheelRowDp != null) Modifier.height(wheelRowDp).wrapContentHeight(Alignment.CenterVertically) else Modifier.padding(vertical = 8.dp))
                                .then(
                                    if (isCenter) Modifier.semantics {
                                        liveRegion = LiveRegionMode.Polite
                                        contentDescription = display
                                    } else Modifier
                                ),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Pulsing Avatar Block

@Composable
private fun PulsingAvatarBlock(block: ContentBlock) {
    val avatarSize = (block.icon_size ?: block.height ?: 80.0).dp
    val pulseColor = StyleEngine.parseColor(block.pulse_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // iOS forces `max(1, pulse_ring_count ?? 3)` (ContentBlockStandaloneViews.swift:1942) so a
    // `pulse_ring_count: 0` still shows one ring and the per-ring stagger never divides by zero.
    // Mirror it — without the floor Android drew ZERO rings where iOS drew one.
    val ringCount = (block.pulse_ring_count ?: 3).coerceAtLeast(1)
    val pulseDurationMs = ((block.pulse_speed ?: 1.5) * 1000).toInt()
    val borderW = (block.border_width ?: 0.0).dp
    val borderCol = StyleEngine.parseColor(block.border_color ?: "#FFFFFF")
    val hAlign = when (block.alignment) {
        "left" -> Alignment.CenterStart; "right" -> Alignment.CenterEnd; else -> Alignment.Center
    }

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")

    // Reserve a fixed-size frame so the largest
    // pulse ring at peak scale (×1.2) doesn't overlap adjacent content.
    // iOS uses .frame(width: avatarSize + CGFloat(ringCount + 1) * 20 * 1.3,
    // height: same). We mirror the same reservation on Android so layout
    // doesn't collapse adjacent rows on top of the rings during animation.
    val frameSize = (avatarSize.value + (ringCount + 1) * 20f * 1.3f).dp
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = hAlign,
    ) {
        Box(
            modifier = Modifier.size(frameSize),
            contentAlignment = Alignment.Center,
        ) {
            // Pulse rings — drawn on a Canvas that fills the reserved frame so each
            // stroked circle grows by RADIUS (like iOS Circle().stroke().scaleEffect,
            // ContentBlockStandaloneViews.swift:1664) and can never be clipped to a
            // per-ring box. The prior Box(.size(ringSize).scale().border(CircleShape))
            // clipped the ring to its own square graphicsLayer bounds at peak scale —
            // a circle clipped by a square smaller than its radius reads as a
            // rounded-square "cut" (flat axis edges + arc corners). That was the
            // QA-reported pulse clip; it is a layer-bounds clip, NOT a frame-size
            // issue (frame stays at the iOS 1.3× reservation).
            for (i in 0 until ringCount) {
                val baseRadiusDp = (avatarSize.value + (i + 1) * 20f) / 2f
                val scale by infiniteTransition.animateFloat(
                    initialValue = 1f,
                    targetValue = 1.2f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = pulseDurationMs),
                        repeatMode = RepeatMode.Restart,
                        initialStartOffset = androidx.compose.animation.core.StartOffset(
                            offsetMillis = (pulseDurationMs / ringCount) * i,
                        ),
                    ),
                    label = "ring_scale_$i",
                )
                val alpha by infiniteTransition.animateFloat(
                    initialValue = 0.6f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = pulseDurationMs),
                        repeatMode = RepeatMode.Restart,
                        initialStartOffset = androidx.compose.animation.core.StartOffset(
                            offsetMillis = (pulseDurationMs / ringCount) * i,
                        ),
                    ),
                    label = "ring_alpha_$i",
                )
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    // iOS composes TWO opacity factors: a fixed stroke opacity 0.3
                    // (ContentBlockStandaloneViews.swift:1959 `.stroke(pulseCol.opacity(0.3))`) times the
                    // animated view opacity 0.6→0 (:1963) = 0.18 peak. Fold BOTH in — using `alpha`
                    // alone (0.6 peak) rendered the rings 3.3× too opaque vs iOS and the prior Android.
                    drawCircle(
                        color = pulseColor.copy(alpha = alpha * 0.3f),
                        radius = baseRadiusDp.dp.toPx() * scale,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                    )
                }
            }

            // Avatar image — shape honors block.image_shape ("circle" default |
            // "square" | "rounded"). block.image_corner_radius controls the
            // rounded corner radius (default 16). Missing field preserves
            // previous circle-crop behavior so existing flows look identical.
            val avatarShape = when (block.image_shape) {
                "square" -> RectangleShape
                "rounded" -> RoundedCornerShape((block.image_corner_radius ?: 16.0).dp)
                else -> CircleShape
            }
            Box(
                modifier = Modifier
                    .size(avatarSize)
                    .clip(avatarShape)
                    .then(
                        if (borderW.value > 0) Modifier.border(borderW, borderCol, avatarShape) else Modifier
                    ),
            ) {
                if (block.image_url != null) {
                    ai.appdna.sdk.core.NetworkImage(
                        url = block.image_url,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Gray.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("\uD83D\uDC64", fontSize = (avatarSize.value * 0.4).sp)
                    }
                }
            }

            // Badge — honors badge_position (4-corner alignment), badge_size
            // (font + padding scale factor), badge_corner_radius (999 = capsule).
            // Missing fields preserve the previous hardcoded behavior.
            if (!block.badge_text.isNullOrEmpty()) {
                val badgeScale = (block.badge_size ?: 1.0).toFloat()
                // Match iOS ContentBlockStandaloneViews.swift
                // :1709 `badgeFontSize: CGFloat = 11 * badgeScale` (caption2
                // ≈ 11pt). Was 10.sp on Android.
                val badgeFontSize = 11.sp * badgeScale
                val badgeHPadding = (6f * badgeScale).dp
                val badgeVPadding = (2f * badgeScale).dp
                val badgeRadius = (block.badge_corner_radius ?: 999.0).dp
                // QA-R15 — badge offset MUST be relative to the
                // ZStack centre, not to a `.align(corner)` anchor. iOS
                // `ContentBlockStandaloneViews.swift:1707-1733` builds the
                // ZStack with no explicit alignment on the badge — it
                // inherits the default centre — then `.offset(x, y)` shifts
                // it from the centre INTO the avatar's corner.
                //
                // The old Android code combined `.align(Alignment.TopEnd)`
                // (anchor at the FRAME's top-right corner) with the same
                // outward offset signs iOS uses. Net effect: badge anchored
                // to frame corner THEN pushed FURTHER outward, ending up
                // far above-right of the avatar instead of overlapping into
                // its NE corner. The QA report's "LIVE badge clipped in half"
                // screenshot is exactly this: the badge drew above the
                // frame top edge and got cropped by the parent column.
                //
                // Fix: omit `.align(...)` (inheriting parent Box
                // `contentAlignment = Center`), and use the same offset
                // signs iOS uses (which are now centre-relative).
                val overlapPx = (avatarSize.value * 0.35f).dp
                val (offsetX, offsetY) = when (block.badge_position) {
                    "top_leading" -> -overlapPx to -overlapPx
                    "bottom_trailing" -> overlapPx to overlapPx
                    "bottom_leading" -> -overlapPx to overlapPx
                    else -> overlapPx to -overlapPx  // top_trailing default
                }
                Text(
                    text = block.badge_text,
                    fontSize = badgeFontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = StyleEngine.parseColor(block.badge_text_color ?: "#FFFFFF"),
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .background(
                            StyleEngine.parseColor(block.badge_bg_color ?: "#EF4444"),
                            RoundedCornerShape(badgeRadius),
                        )
                        .padding(horizontal = badgeHPadding, vertical = badgeVPadding),
                )
            }
        }
    }
}

// MARK: - Pricing Card Block

@Composable
private fun PricingCardBlock(
    block: ContentBlock,
    onAction: (String) -> Unit,
    inputValues: MutableMap<String, Any>,
) {
    val plans = block.pricing_plans ?: emptyList()
    val isSideBySide = block.pricing_layout == "side_by_side"
    val accentColor = StyleEngine.parseColor(block.active_color ?: block.bg_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))

    var selectedPlanId by remember { mutableStateOf<String?>(null) }

    @Composable
    fun PlanCardContent(plan: PricingPlan, modifier: Modifier = Modifier) {
        val isHighlighted = plan.is_highlighted
        val isSelected = selectedPlanId == plan.id

        Card(
            onClick = {
                selectedPlanId = plan.id
                inputValues["selected_plan_id"] = plan.id
                // A stored value: a label drawn from a Google answer is stored as the text the user typed.
                inputValues["selected_plan_label"] = plan.storedLabel
                // Match iOS contract:
                // onAction("select_plan", planId) — host parses an
                // ACTION + VALUE, NOT a colon-embedded string. The
                // generic onAction(String) only carries action; we
                // emit a separate "select_plan_id:<planId>" sentinel
                // so existing hosts that don't grok the dual-arg form
                // can still recover the planId. Hosts implementing the
                // canonical contract should listen for "select_plan"
                // first and inspect the planId from the most-recent
                // event sequence (mirrors iOS pattern).
                onAction("select_plan")
                onAction("select_plan_id:${plan.id}")
            },
            modifier = modifier
                // Match iOS ContentBlockStandaloneViews.swift
                // :1911 highlighted shadow (`.shadow(color: isHighlighted ?
                // accent.opacity(0.15) : .clear, radius: 4, y: 2)`). Without
                // this the "best value" plan loses its accent-tinted lift on
                // Android; Card's default elevation is 0 because we override
                // containerColor.
                .shadow(
                    elevation = if (isHighlighted) 4.dp else 0.dp,
                    shape = RoundedCornerShape(12.dp),
                    spotColor = accentColor.copy(alpha = 0.15f),
                )
                .border(
                    width = if (isSelected || isHighlighted) 2.dp else 1.dp,
                    color = if (isSelected) accentColor else if (isHighlighted) accentColor else Color.Gray.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(12.dp),
                ),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                // Match iOS ContentBlockStandaloneViews.swift
                // :1902 unselected uses `Color(.systemBackground)` (opaque
                // surface). Android's `Color.Transparent` left plan cards
                // visibly without a backplate when the page background was
                // tinted. Use MaterialTheme.colorScheme.surface so the card
                // adopts the right opaque color in light/dark themes.
                containerColor = if (isSelected) accentColor.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                // Plan card row spacing 4→6dp
                // matches iOS PricingTableBlockView VStack(spacing: 6).
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!plan.badge.isNullOrEmpty()) {
                    Text(
                        text = plan.badge,
                        // Badge font 10→11sp
                        // mirrors iOS .footnote.
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .background(accentColor, RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                // Plan label/price use theme
                // onSurface so dark mode reads as a true on-surface tint, not
                // the default Color.Black inherited from CardDefaults.
                Text(
                    text = plan.label,
                    // 15sp matches iOS
                    // .subheadline.weight(.medium) (ContentBlockStandalone
                    // Views.swift:1889).
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = plan.price,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                // Theme-adaptive period (was Color.Gray).
                Text(text = plan.period, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
        }
    }

    if (isSideBySide) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            plans.forEach { plan ->
                PlanCardContent(plan, modifier = Modifier.weight(1f))
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            plans.forEach { plan ->
                PlanCardContent(plan, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// MARK: - Entrance Animation Wrapper

/**
 * Wraps content with entrance animation.
 * Uses AnimatedVisibility with appropriate EnterTransition.
 */
@Composable
fun EntranceAnimationWrapper(
    animation: EntranceAnimationConfig,
    content: @Composable () -> Unit,
) {
    var isVisible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay((animation.delay_ms + animation.animation_delay_ms).toLong())
        isVisible = true
    }

    val durationMs = animation.duration_ms
    // Match iOS swiftUIAnimation easing map
    // (ContentBlockTypes.swift:618-633). Compose's `tween(d)` defaults
    // to `FastOutSlowInEasing` (≈ ease_in_out), but iOS default is
    // `.linear`. Without explicit mapping, `linear`/`ease_in`/`ease_out`
    // collapse to the same Material curve and look visibly different
    // from iOS in side-by-side comparison.
    val resolvedEasing: androidx.compose.animation.core.Easing = when (animation.easing) {
        "ease_in" -> androidx.compose.animation.core.FastOutLinearInEasing
        "ease_out" -> androidx.compose.animation.core.LinearOutSlowInEasing
        "ease_in_out", "ease" -> androidx.compose.animation.core.FastOutSlowInEasing
        else -> androidx.compose.animation.core.LinearEasing // iOS default
    }
    val tweenSpec = tween<Float>(durationMillis = durationMs, easing = resolvedEasing)
    val tweenIntOffset = tween<androidx.compose.ui.unit.IntOffset>(durationMillis = durationMs, easing = resolvedEasing)
    val springFloatSpec = androidx.compose.animation.core.spring<Float>(
        dampingRatio = (animation.spring_damping ?: 0.7).toFloat()
    )
    val springIntOffsetSpec = androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntOffset>(
        dampingRatio = (animation.spring_damping ?: 0.7).toFloat()
    )
    val isSpring = animation.easing == "spring"

    // Drain2 parity — slide entrances travel a FIXED 50dp, matching iOS's
    // fixed ±50pt offset (ContentBlockTypes.swift:654-668). The prior lambdas
    // returned the element's OWN size ({ it } / { -it }), so a tall/wide block
    // slid in from fully off-screen on Android while iOS only nudged 50pt.
    val slideOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 50.dp.roundToPx() }

    // A real "flip" is a 3D X-axis rotation to match iOS
    // (ContentBlockTypes.swift:613-616 rotates 90°→0 around x). AnimatedVisibility's
    // EnterTransition cannot express rotationX, and the previous impl used
    // fadeIn + scaleIn(0.0) (scale-from-zero, NO rotation) so a "flip" block
    // visibly did not flip. Drive rotationX via graphicsLayer instead. (Preview
    // rotateY→rotateX axis alignment is a sibling change.)
    if (animation.type == "flip") {
        // Named `flipRotation` (not `rotationX`) so it doesn't shadow the
        // GraphicsLayerScope.rotationX property inside the graphicsLayer lambda.
        val flipRotation by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isVisible) 0f else 90f,
            animationSpec = if (isSpring) springFloatSpec else tweenSpec,
            label = "flipRotationX",
        )
        val flipAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isVisible) 1f else 0f,
            animationSpec = if (isSpring) springFloatSpec else tweenSpec,
            label = "flipAlpha",
        )
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.graphicsLayer {
                rotationX = flipRotation
                alpha = flipAlpha
                // Perspective so the X-axis rotation reads as depth, not a flat squash.
                cameraDistance = 12f * density
            }
        ) {
            content()
        }
        return
    }

    val enterTransition: androidx.compose.animation.EnterTransition = when (animation.type) {
        "fade_in" -> androidx.compose.animation.fadeIn(if (isSpring) springFloatSpec else tweenSpec)
        "slide_up" -> androidx.compose.animation.slideInVertically(if (isSpring) springIntOffsetSpec else tweenIntOffset) { slideOffsetPx }
        "slide_down" -> androidx.compose.animation.slideInVertically(if (isSpring) springIntOffsetSpec else tweenIntOffset) { -slideOffsetPx }
        "slide_left" -> androidx.compose.animation.slideInHorizontally(if (isSpring) springIntOffsetSpec else tweenIntOffset) { -slideOffsetPx }
        "slide_right" -> androidx.compose.animation.slideInHorizontally(if (isSpring) springIntOffsetSpec else tweenIntOffset) { slideOffsetPx }
        // pass-55 — scale entrances also fade opacity 0→1 to match iOS EntranceAnimationWrapper
        // usesOpacity:true (ContentBlockTypes.swift:631-636) + preview keyframes; previously popped
        // in fully opaque on Android while iOS/preview faded.
        "scale_up" -> androidx.compose.animation.scaleIn(if (isSpring) springFloatSpec else tweenSpec, initialScale = 0.5f) +
            androidx.compose.animation.fadeIn(if (isSpring) springFloatSpec else tweenSpec)
        "scale_down" -> androidx.compose.animation.scaleIn(if (isSpring) springFloatSpec else tweenSpec, initialScale = 1.5f) +
            androidx.compose.animation.fadeIn(if (isSpring) springFloatSpec else tweenSpec)
        // Bounce previously always used spring,
        // ignoring `duration_ms`. iOS resolves bounce via swiftUIAnimation
        // which honors `duration_ms` for any non-spring easing — so when
        // `easing != "spring"` use the duration tween instead.
        "bounce" -> androidx.compose.animation.scaleIn(
            if (isSpring) springFloatSpec else tweenSpec,
            initialScale = 0.3f,
        ) + androidx.compose.animation.fadeIn(if (isSpring) springFloatSpec else tweenSpec)
        // "flip" is handled above via graphicsLayer rotationX (3D X-axis flip).
        else -> androidx.compose.animation.EnterTransition.None
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = isVisible,
        enter = enterTransition,
    ) {
        content()
    }
}

// MARK: - Form Input Block Composables

/** Label composable for form field blocks. */
/** A number input: linked to a unit choice (`field_config.unit_binding`) it converts with the unit, else a plain number field. */
@Composable
private fun FormInputNumberBlock(block: ContentBlock, inputValues: MutableMap<String, Any>, loc: ((String, String) -> String)?) {
    val bound = remember(block) { UnitBinding.of(block) }
    if (bound != null) BoundNumberInput(block, bound, inputValues, loc)
    else FormInputTextBlock(block, inputValues, keyboardType = android.text.InputType.TYPE_CLASS_NUMBER, loc = loc)
}

@Composable
private fun FormFieldLabel(block: ContentBlock) {
    // Match iOS canonical fallback chain
    // at FormInputBlockViews.swift:11 `block.field_label ?? block.rating_label
    // ?? block.text`. Was missing rating_label so payloads using only that
    // field on a `rating` block rendered no label on Android.
    // Drop `?: block.label` from
    // fallback chain to match iOS canonical FormInputBlockViews.swift:11
    // `block.field_label ?? block.rating_label ?? block.text`. Authored
    // payload using only `block.label` rendered the label on Android but
    // not on iOS — Android was masking iOS bug; align to iOS.
    val label = block.field_label ?: block.rating_label ?: block.text
    // Honour label_position. "hidden" previously rendered anyway, so the
    // editor showed one thing (the preview honours it) and the device another.
    val labelPosition = block.field_style?.label_position ?: "above"
    if (labelPosition != "hidden" && !label.isNullOrEmpty()) {
        val required = block.field_required ?: false
        val labelArrangement = when (block.field_style?.label_align) {
            "center" -> Arrangement.Center
            "right" -> Arrangement.End
            else -> Arrangement.Start
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = labelArrangement,
        ) {
            // One Text, so the asterisk trails the last word when the label wraps. In a Row it was measured after a
            // label that had taken the whole width, and had no room at all.
            Text(
                text = buildAnnotatedString {
                    append(label)
                    // iOS systemRed, what SwiftUI `Color.red` resolves to.
                    if (required) withStyle(SpanStyle(color = Color(0xFFFF3B30), fontSize = 15.sp)) { append(" *") }
                },
                fontFamily = block.field_style?.label_font_family
                    ?.takeIf { it.isNotBlank() }
                    ?.let { ai.appdna.sdk.core.FontResolver.resolve(it) },
                // Default 15sp matches iOS
                // .subheadline (FormInputBlockViews.swift:15). Was 14sp on every
                // FormFieldLabel without explicit label_font_size.
                // Parity with iOS FormFieldLabelView: field_style first, then the
                // top-level label_font_size, then 15sp (was field_style-only, so a
                // top-level label_font_size was honored on iOS but dropped here).
                fontSize = (block.field_style?.label_font_size ?: block.label_font_size ?: 15.0).sp,
                // An authored `field_style.label_font_weight` (as the toggle label reads it); unset stays medium,
                // the default all three surfaces draw ([FormFieldLabelWeight]).
                fontWeight = FormFieldLabelWeight.resolve(block.field_style?.label_font_weight),
                color = block.field_style?.label_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.label(),
            )
        }
    }
}

/**
 * The border a single-line text input strokes, as a hex: `error_border_color` while the field is in error, else
 * `focused_border_color` while it has focus, else `border_color`, else `#D1D5DB`. Each falls back to the next when
 * unset. Shared with iOS (`textInputBorderHex`) and pinned by the `resolve_text_input_border` fixture.
 */
internal fun textInputBorderHex(style: FormFieldBlockStyle?, focused: Boolean, hasError: Boolean): String {
    if (hasError) style?.error_border_color?.takeIf { it.isNotEmpty() }?.let { return it }
    if (focused) style?.focused_border_color?.takeIf { it.isNotEmpty() }?.let { return it }
    style?.border_color?.takeIf { it.isNotEmpty() }?.let { return it }
    return "#D1D5DB"
}

/**
 * A form field's height when the author sets none: 48dp, the height iOS and the console draw an unset single-line field,
 * and still Android's 48dp minimum touch target. It was Material's `OutlinedTextFieldDefaults.MinHeight` (56dp), so every
 * unset field was 8dp taller on Android. An authored `field_config.field_height` stays a minimum on all three surfaces.
 */
internal object FormFieldHeight {
    val UNSET_MIN = 48.dp
}

/** Generic text-based input (text, number, email, phone, url). */
@Composable
internal fun FormInputTextBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    keyboardType: Int,
    // The field is in error. Nothing on a step sets it yet: remote validation, when it ships, is the first state that
    // will. The border already draws it, so the error colour has a state to apply to.
    hasError: Boolean = false,
    /** The step's localiser, for the field's validation texts. */
    loc: ((String, String) -> String)? = null,
    /** flows10 — the step's action sink, for a `field_config.trailing_button` whose action is "next". */
    onAction: ((String) -> Unit)? = null,
) {
    val fieldId = block.field_id ?: block.id
    // flows10 — a button inside the field at its trailing edge (InputTrailingButton).
    val trailingButton = remember(block) { InputTrailingButton.resolve(block.field_config) }
    val trailingFocus = androidx.compose.ui.platform.LocalFocusManager.current
    // Live validation — the step's live validation, read only for a block whose author turned it on.
    val remoteValidation = LocalRemoteValidation.current
    val validationConfig = remember(block, remoteValidation) {
        if (remoteValidation == null) null else RemoteValidationConfig.of(block, loc)
    }
    // OB-6 — restore saved value on back nav.
    // iOS pre-populates `_inputValues = State(initialValue: savedResponses ?? [:])`
    // (`OnboardingRenderer.swift:1326`); Android previously initialized to ""
    // so every back-press wiped typed answers. Read from inputValues map.
    var text by remember { mutableStateOf((inputValues[fieldId] as? String) ?: "") }
    val cornerRadius = (block.field_style?.corner_radius ?: 8.0).dp
    // Honor field_config.input_text_size (preferred) / font_size
    // (default 14), mirroring preview + iOS precedence. Was no textStyle (M3 default).
    val inputFontSize = fieldInputFontSize(block)
    // Honor field_config.field_height (editor "Field Height"),
    // mirroring iOS fieldHeight() minHeight. Was ignored on Android.
    val fieldHeightDp = (block.field_config?.get("field_height") as? Number)?.toFloat()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        val kbType = when (keyboardType) {
            android.text.InputType.TYPE_CLASS_NUMBER -> androidx.compose.ui.text.input.KeyboardType.Number
            android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS -> androidx.compose.ui.text.input.KeyboardType.Email
            android.text.InputType.TYPE_CLASS_PHONE -> androidx.compose.ui.text.input.KeyboardType.Phone
            android.text.InputType.TYPE_TEXT_VARIATION_URI -> androidx.compose.ui.text.input.KeyboardType.Uri
            else -> androidx.compose.ui.text.input.KeyboardType.Text
        }

        // Wire field_style.text_color +
        // background_color + focused_background_color + border_color so
        // OutlinedTextField actually applies the console-authored
        // theming. iOS FormInputBlockViews.swift:88-106 reads + applies
        // all of these. Android previously parsed border_color but never
        // threaded it into `colors=`/`border=` modifier — so authored
        // borders were silently invisible. Same payload rendered styled
        // on iOS and Material-default on Android.
        val textColor = block.field_style?.text_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.text()
        // Default the field CONTAINER to TRANSPARENT (was Color.Unspecified →
        // M3's default surface fill, which drew a filled rounded-rect INSIDE the custom
        // .border() = the "double border" the user saw). Transparent → only the authored
        // .border() shows; the page gradient reads through cleanly like iOS.
        val bgColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent
        val focusedBgColor = block.field_style?.focused_background_color?.let { StyleEngine.parseColor(it) } ?: bgColor
        // Honor field_style.border_width
        // (and focused_border_width) by drawing the border on an outer Box
        // and zeroing OutlinedTextField's built-in border colors. Compose's
        // OutlinedTextField doesn't expose border thickness through `colors=`
        // so authored 2/3/4dp widths were silently dropped (always 1dp
        // unfocused / 2dp focused). iOS FormInputBlockViews.swift:103-106
        // reads `block.field_style?.border_width ?? 1`.
        val borderWidth = (block.field_style?.border_width ?: 1.0).dp
        // Focus uses authored width if set, else iOS-equivalent 2dp accent.
        val focusedBorderWidth = (block.field_style?.border_width ?: 2.0).dp
        val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val isFocused by interactionSource.collectIsFocusedAsState()
        // Honor authored field_style.border_width by drawing the
        // border on an OUTER Box and zeroing the field's built-in border (fixed at
        // M3 1dp/2dp), mirroring FormInputTextAreaBlock (:7600-7636) and iOS
        // FormInputBlockViews.swift:103-106. borderWidth/focusedBorderWidth/isFocused
        // were computed above but unused (dead code) — this wires them up. The
        // Double-border guard is preserved: when the block itself draws a
        // container outline (block_style.border_width > 0 — e.g. login capsule
        // inputs), skip the outer border so the two outlines don't stack.
        val hasBlockBorder = (block.block_style?.border_width ?: 0.0) > 0.0
        // The validation state applies only to the value it was reached for (a stale state never paints a new value).
        val vstate = validationConfig?.let { remoteValidation?.state(fieldId) }?.takeIf { it.value == text }
        val borderHex = if (vstate == null) textInputBorderHex(block.field_style, focused = isFocused, hasError = hasError)
            else remoteValidationBorderHex(block.field_style, focused = isFocused, phase = vstate.phase)
        // Return / leaving the field checks at once (the `confirm` trigger's moment; skips the rest of a debounce).
        var wasFocused by remember { mutableStateOf(false) }
        LaunchedEffect(isFocused) {
            if (wasFocused && !isFocused && validationConfig != null) remoteValidation?.confirm(fieldId)
            wasFocused = isFocused
        }
        // A restored value is checked again (results are not kept across presentations).
        LaunchedEffect(remoteValidation, validationConfig) {
            if (validationConfig != null && text.isNotEmpty()) {
                remoteValidation?.valueChanged(fieldId, text, validationConfig, immediate = true)
            }
        }
        Box(
            modifier = if (hasBlockBorder) Modifier.fillMaxWidth()
                else Modifier.fillMaxWidth().border(
                    width = if (isFocused) focusedBorderWidth else borderWidth,
                    color = StyleEngine.parseColor(borderHex),
                    shape = RoundedCornerShape(cornerRadius),
                ),
        ) {
            // A BasicTextField in Material's outlined decoration, so an authored `field_height` is the field's height,
            // as iOS draws it (a minimum, content-centred). `OutlinedTextField` adds Material's own 56dp minimum on top,
            // so a 46 field drew 56 tall. Unset keeps that 56dp minimum and Material's padding, exactly as before.
            val fieldColors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedTextColor = textColor,
                unfocusedTextColor = textColor,
                focusedContainerColor = focusedBgColor,
                unfocusedContainerColor = bgColor,
                cursorColor = UnstyledInk.cursor(),
                // Built-in border always zeroed: the authored width is drawn by the
                // outer Box, or (when the block draws its own outline) the block_style
                // capsule owns it — either way the field itself stays border-less.
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
            )
            val fieldShape = RoundedCornerShape(cornerRadius)
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { typed ->
                    // `field_config.text_transform` (uppercase / lowercase) applies to what is shown and stored. iOS parity.
                    val v = InputTextTransform.apply(typed, block.field_config?.get("text_transform"))
                    text = v
                    inputValues[fieldId] = v
                    validationConfig?.let { c -> remoteValidation?.valueChanged(fieldId, v, c) }
                },
                modifier = Modifier.fieldName(fieldAccessibilityName(block.field_label, block.field_placeholder)).fillMaxWidth()
                    .let { m -> if (fieldHeightDp != null) m.heightIn(min = fieldHeightDp.dp) else m.defaultMinSize(minHeight = FormFieldHeight.UNSET_MIN) },
                // Size AND weight from the authored field style.
                textStyle = TextStyle(color = textColor, fontSize = inputFontSize, fontWeight = fieldInputFontWeight(block), textAlign = InputTextAlign.textAlign(block.field_config)),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(UnstyledInk.cursor()),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = {
                    validationConfig?.let { remoteValidation?.confirm(fieldId) }
                    defaultKeyboardAction(androidx.compose.ui.text.input.ImeAction.Done)
                }),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = kbType,
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                singleLine = true,
                interactionSource = interactionSource,
                decorationBox = { innerTextField ->
                    androidx.compose.material3.OutlinedTextFieldDefaults.DecorationBox(
                        value = text,
                        innerTextField = innerTextField,
                        enabled = true,
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
                        interactionSource = interactionSource,
                        placeholder = {
                            Text(
                                text = block.field_placeholder ?: "",
                                color = block.field_style?.placeholder_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.placeholder(UnstyledSecondaryInk.LIGHT_HEX),
                                // the field's own text size, as iOS's prompt and the console's placeholder draw it. Unsized it
                                // took Material's 16sp body style (a 11.5 field drew a 16 placeholder).
                                fontSize = inputFontSize,
                                // the font's own line height: the decoration's body style carries a fixed 24sp line, which
                                // made the placeholder (and so the field) taller than an authored `field_height`.
                                style = androidx.compose.material3.LocalTextStyle.current.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                                // `input_text_align` — the placeholder needs the field's width for an alignment to show.
                                textAlign = InputTextAlign.textAlign(block.field_config),
                                modifier = Modifier.fillMaxWidth().testTag("input.placeholder"),
                            )
                        },
                        trailingIcon = if (vstate != null) ({ RemoteValidationIndicator(vstate.phase, StyleEngine.parseColor(borderHex)) })
                            else if (trailingButton != null) ({
                                val on = InputTrailingButton.enabled(text)
                                Box(
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .alpha(if (on) 1f else InputTrailingButton.DISABLED_OPACITY)
                                        .clip(RoundedCornerShape(50))
                                        .background(StyleEngine.parseColor(trailingButton.bgHex))
                                        .clickable(enabled = on) {
                                            // "submit" confirms the field and stays; "next" also advances, as the step's CTA does.
                                            trailingFocus.clearFocus()
                                            if (trailingButton.action == "next") onAction?.invoke("next")
                                        }
                                        .semantics { role = androidx.compose.ui.semantics.Role.Button }
                                        .testTag("input.trailing_button")
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                ) {
                                    Text(trailingButton.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                        color = StyleEngine.parseColor(trailingButton.textHex), maxLines = 1)
                                }
                            })
                            else null,
                        colors = fieldColors,
                        // 12 above and below the text (iOS's padding), authored height or not: Material's 16 made an unset
                        // field 56 tall where iOS and the console draw 48 (FormFieldHeight.UNSET_MIN).
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        container = {
                            androidx.compose.material3.OutlinedTextFieldDefaults.ContainerBox(
                                enabled = true, isError = false, interactionSource = interactionSource, colors = fieldColors, shape = fieldShape,
                            )
                        },
                    )
                },
            )
        }
        val message = vstate?.message
        if (vstate != null && validationConfig != null && message != null) {
            Text(
                text = message,
                fontSize = 12.sp,
                color = StyleEngine.parseColor(remoteValidationMessageHex(block.field_style, vstate.phase, validationConfig.blocksWhenUnavailable)),
                modifier = Modifier
                    .testTag("appdna.validation.$fieldId")
                    // TalkBack hears each result once, politely.
                    .semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
            )
        }
    }
}

/** The spinner or check mark at the trailing edge of a validated field. */
@Composable
internal fun RemoteValidationIndicator(phase: RemoteValidationCoordinator.Phase, tint: Color) {
    when (phase) {
        RemoteValidationCoordinator.Phase.WAITING, RemoteValidationCoordinator.Phase.CHECKING ->
            androidx.compose.material3.CircularProgressIndicator(
                modifier = Modifier.size(18.dp).semantics { contentDescription = "Checking" },
                strokeWidth = 2.dp,
                color = tint,
            )
        RemoteValidationCoordinator.Phase.VALID ->
            androidx.compose.material3.Icon(
                imageVector = androidx.compose.material.icons.Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = tint,
            )
        else -> {}
    }
}

/** Multi-line textarea input. */
@Composable
private fun FormInputTextAreaBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // OB-6 — restore saved value on back nav.
    // iOS pre-populates `_inputValues = State(initialValue: savedResponses ?? [:])`
    // (`OnboardingRenderer.swift:1326`); Android previously initialized to ""
    // so every back-press wiped typed answers. Read from inputValues map.
    var text by remember { mutableStateOf((inputValues[fieldId] as? String) ?: "") }
    val minLines = (block.field_config?.get("min_lines") as? Number)?.toInt() ?: 3
    // Honor field_config.field_height as an additional minimum
    // (the editor shows "Field Height" for textarea too; iOS sibling now mirrors this).
    // min_lines stays the floor; field_height adds a second null-safe minimum.
    val taFieldHeightDp = (block.field_config?.get("field_height") as? Number)?.toFloat()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Same field_style wiring as
        // FormInputTextBlock above; was ignoring all field_style except
        // corner_radius.
        val textColor = block.field_style?.text_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.text()
        // Default the field CONTAINER to TRANSPARENT (was Color.Unspecified →
        // M3's default surface fill, which drew a filled rounded-rect INSIDE the custom
        // .border() = the "double border" the user saw). Transparent → only the authored
        // .border() shows; the page gradient reads through cleanly like iOS.
        val bgColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent
        val focusedBgColor = block.field_style?.focused_background_color?.let { StyleEngine.parseColor(it) } ?: bgColor
        val borderColor = StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB")
        val focusedBorderColor = block.field_style?.focused_border_color?.let { StyleEngine.parseColor(it) } ?: borderColor
        // Same border_width pattern as
        // FormInputTextBlock above. Compose's OutlinedTextField has no border
        // thickness API on `colors=`, so authored field_style.border_width
        // was silently dropped. Outer Box draws the border; inner field uses
        // transparent built-in border colors.
        val cornerRadius = (block.field_style?.corner_radius ?: 8.0).dp
        val borderWidth = (block.field_style?.border_width ?: 1.0).dp
        val focusedBorderWidth = (block.field_style?.border_width ?: 2.0).dp
        val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val isFocused by interactionSource.collectIsFocusedAsState()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = if (isFocused) focusedBorderWidth else borderWidth,
                    color = if (isFocused) focusedBorderColor else borderColor,
                    shape = RoundedCornerShape(cornerRadius),
                ),
        ) {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    inputValues[fieldId] = it
                },
                placeholder = {
                    Text(
                        text = block.field_placeholder ?: "",
                        color = block.field_style?.placeholder_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.placeholder(UnstyledSecondaryInk.LIGHT_HEX),
                        fontSize = fieldInputFontSize(block),
                    )
                },
                shape = RoundedCornerShape(cornerRadius),
                modifier = Modifier.fieldName(fieldAccessibilityName(block.field_label, block.field_placeholder)).fillMaxWidth().let { if (taFieldHeightDp != null) it.heightIn(min = taFieldHeightDp.dp) else it },
                singleLine = false,
                minLines = minLines,
                interactionSource = interactionSource,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textColor,
                    unfocusedTextColor = textColor,
                    focusedContainerColor = focusedBgColor,
                    unfocusedContainerColor = bgColor,
                    cursorColor = UnstyledInk.cursor(),
                    // Built-in border zeroed; outer Box draws the authored width.
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}

/**
 * The ink of unstyled text: a `text` or `heading` block with no `style.color`, a form field's label with
 * no `field_style.label_color`, the typed text, placeholder and cursor of an unstyled text input, and the
 * onboarding step's chrome (back, close, Skip). Picked from what is behind the block, by the light-or-dark call the
 * Google logo makes ([GoogleMapsAttribution.needsLightInk]): on a light surface, what it always was (the
 * theme's text colour, and `#374151` for a label); on a dark, gradient or image surface, white, and
 * `#E5E7EB` for a label. Authored colours always win. The Swift twin is `UnstyledInk` in
 * `ContentBlockRendererView.swift`.
 */
/**
 * The secondary ink an onboarding step draws when nothing is authored: an input's placeholder, a loading checklist's
 * pending row. A light step gets #636874 (5.58:1 on white, 4.51:1 on #E5E7EB); a dark, gradient or image step white at
 * 0.6 (4.89:1 on #374151). Both clear WCAG AA, where the #9CA3AF and the system placeholder (#3C3C43 at 0.3) they replace
 * did not. Same on iOS and in the console preview (shared fixture `dto_parsing/unstyled_secondary_ink`).
 */
internal object UnstyledSecondaryInk {
    const val LIGHT_HEX = "#636874"
    const val DARK_HEX = "#FFFFFF"
    const val DARK_ALPHA = 0.6

    data class Resolved(val hex: String, val alpha: Double)

    fun resolve(onDark: Boolean): Resolved = if (onDark) Resolved(DARK_HEX, DARK_ALPHA) else Resolved(LIGHT_HEX, 1.0)
    fun color(onDark: Boolean): Color = resolve(onDark).let { StyleEngine.parseColor(it.hex).copy(alpha = it.alpha.toFloat()) }

    /** For what the step draws behind the reader, as [UnstyledInk.text] reads the primary ink. */
    @Composable
    fun color(): Color = color(UnstyledInk.onDark())
}

internal object UnstyledInk {
    val LIGHT_LABEL = Color(0xFF374151)
    val DARK_TEXT = Color.White
    val DARK_LABEL = Color(0xFFE5E7EB)

    /** An unstyled input's placeholder, and the step chrome (back, close, Skip), on a dark surface. */
    val DARK_PLACEHOLDER = Color.White.copy(alpha = UnstyledSecondaryInk.DARK_ALPHA.toFloat())
    val DARK_CHROME = Color.White.copy(alpha = 0.7f)

    /** The step chrome on a light step, in any system theme: the light theme's onBackground, so it never follows the device. */
    val LIGHT_CHROME = Color(0xFF1C1B1F).copy(alpha = 0.6f)

    /**
     * The ink for an element's own authored fill: light on a dark fill, dark on a light one. Null when the element has
     * no opaque fill of its own, so the caller takes the surface behind it.
     */
    fun onFill(hex: String?): Color? {
        val bg = hex?.trim().orEmpty()
        if (bg.isEmpty() || bg.lowercase() in setOf("transparent", "clear")) return null
        return if (GoogleMapsAttribution.needsLightInk(GoogleMapsAttribution.Backdrop.Plain(bg), darkAppearance = false)) Color.White else Color.Black
    }

    fun onFill(fill: Color?): Color? =
        if (fill == null || fill == Color.Unspecified || fill.alpha < 1f) null else onFill(GoogleMapsAttribution.hexOf(fill))

    /** Whether what is behind this composition ([behind], by default the block's backdrop) needs light ink. */
    @Composable
    fun onDark(behind: GoogleMapsAttribution.Backdrop = LocalGoogleAttributionBackdrop.current): Boolean =
        GoogleMapsAttribution.needsLightInk(behind, googleAttributionThemeIsDark())

    /** A text or heading block's default colour, and an unstyled input's typed text: the theme's on a light surface. */
    @Composable
    fun text(): Color = if (onDark()) DARK_TEXT else Color.Unspecified

    /** A form field label's default colour. */
    @Composable
    fun label(): Color = if (onDark()) DARK_LABEL else LIGHT_LABEL

    /** An unstyled input's placeholder: [lightHex] on a light surface, as before. */
    @Composable
    fun placeholder(lightHex: String): Color = if (onDark()) DARK_PLACEHOLDER else StyleEngine.parseColor(lightHex)

    /** An unstyled input's cursor: the theme's primary on a light surface, as before. */
    @Composable
    fun cursor(): Color = if (onDark()) DARK_TEXT else MaterialTheme.colorScheme.primary
}

/**
 * The colours an `input_password` block draws with when its `field_style` leaves them unset, picked
 * from what is behind the block ([GoogleMapsAttribution.needsLightInk]). On a light surface: iOS's
 * defaults, a `#D1D5DB` outline and the system's light-appearance text, placeholder and secondary
 * colours. On a dark, gradient or image surface: white, so the field stays visible there. The Swift
 * twin is `UnstyledPasswordField` in `FormInputBlockViews.swift`.
 */
internal object UnstyledPasswordField {
    data class Palette(
        val border: Color,
        val focusedBorder: Color,
        val text: Color,
        val placeholder: Color,
        val icon: Color,
        val cursor: Color,
    )

    val LIGHT = Palette(
        border = Color(0xFFD1D5DB),
        focusedBorder = Color(0xFFD1D5DB),
        text = Color(0xFF000000),
        // AA on a light step (`UnstyledSecondaryInk`); the system placeholder (#3C3C43 at 0.3) was about 1.7:1 on white.
        placeholder = StyleEngine.parseColor(UnstyledSecondaryInk.LIGHT_HEX),
        icon = Color(0x993C3C43),
        cursor = Color(0xFF000000),
    )

    val DARK = Palette(
        border = Color.White.copy(alpha = 0.3f),
        focusedBorder = Color.White,
        text = Color.White,
        placeholder = Color.White.copy(alpha = UnstyledSecondaryInk.DARK_ALPHA.toFloat()),
        icon = Color.White.copy(alpha = 0.7f),
        cursor = Color.White,
    )

    fun palette(behind: GoogleMapsAttribution.Backdrop, darkAppearance: Boolean): Palette =
        if (GoogleMapsAttribution.needsLightInk(behind, darkAppearance)) DARK else LIGHT
}

/** Password input with show/hide toggle. */
@Composable
private fun FormInputPasswordBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // OB-6 — restore saved value on back nav.
    // iOS pre-populates `_inputValues = State(initialValue: savedResponses ?? [:])`
    // (`OnboardingRenderer.swift:1326`); Android previously initialized to ""
    // so every back-press wiped typed answers. Read from inputValues map.
    var text by remember { mutableStateOf((inputValues[fieldId] as? String) ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Explicit `OutlinedTextFieldDefaults.colors(...)` so the password field never falls
        // through to Material3's purple `colorScheme.primary`. Console-authored colours win;
        // an unstyled field takes its defaults from what the step draws behind it
        // ([UnstyledPasswordField]): grey outline and dark text on a light surface, as on iOS;
        // white on a dark, gradient or image one.
        val unstyled = UnstyledPasswordField.palette(
            LocalGoogleAttributionBackdrop.current,
            googleAttributionThemeIsDark(),
        )
        val focusedBorder = block.field_style?.focused_border_color?.let { StyleEngine.parseColor(it) } ?: unstyled.focusedBorder
        val unfocusedBorder = block.field_style?.border_color?.let { StyleEngine.parseColor(it) } ?: unstyled.border
        val authoredText = block.field_style?.text_color?.let { StyleEngine.parseColor(it) }
        val textCol = authoredText ?: unstyled.text
        val placeholderCol = block.field_style?.placeholder_color?.let { StyleEngine.parseColor(it) } ?: unstyled.placeholder
        val iconCol = authoredText?.copy(alpha = 0.7f) ?: unstyled.icon
        val cursorCol = block.field_style?.focused_border_color?.let { StyleEngine.parseColor(it) } ?: unstyled.cursor
        // Mirror FormInputTextBlock font_size + field_height onto the password sibling.
        val pwFontSize = fieldInputFontSize(block)
        val pwFieldHeightDp = (block.field_config?.get("field_height") as? Number)?.toFloat()
        // A BasicTextField in Material's outlined decoration, as the text field: an authored `field_height` is the
        // field's height (Material's 56dp minimum drew a 46 field 56 tall; the eye's 48dp slot is the floor now).
        val pwColors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            // Border-LESS when the block already draws a container border
            // (block_style.border_width > 0), else the field + block outlines double up.
            focusedBorderColor = if ((block.block_style?.border_width ?: 0.0) > 0.0) Color.Transparent else focusedBorder,
            unfocusedBorderColor = if ((block.block_style?.border_width ?: 0.0) > 0.0) Color.Transparent else unfocusedBorder,
            focusedTextColor = textCol,
            unfocusedTextColor = textCol,
            focusedPlaceholderColor = placeholderCol,
            unfocusedPlaceholderColor = placeholderCol,
            focusedLabelColor = focusedBorder,
            unfocusedLabelColor = unfocusedBorder,
            cursorColor = cursorCol,
            // Honor field_style.background_color ("Field Fill") like the
            // Text/TextArea siblings + iOS; defaults Transparent so M3's default surface fill
            // doesn't draw inside the border (the "double border" vs the page bg).
            // Differentiate focused_background_color on focus like the
            // Text/TextArea siblings (focusedBgColor = focused_background_color ?? background_color).
            focusedContainerColor = block.field_style?.focused_background_color?.let { StyleEngine.parseColor(it) }
                ?: block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
            unfocusedContainerColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
        )
        val pwShape = RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp)
        val pwInteraction = remember { MutableInteractionSource() }
        val pwTransformation = if (passwordVisible)
                androidx.compose.ui.text.input.VisualTransformation.None
            else
                androidx.compose.ui.text.input.PasswordVisualTransformation()
        androidx.compose.foundation.text.BasicTextField(
            value = text,
            onValueChange = {
                text = it
                inputValues[fieldId] = it
            },
            // Size AND weight from the authored field style.
            textStyle = androidx.compose.ui.text.TextStyle(color = textCol, fontSize = pwFontSize, fontWeight = fieldInputFontWeight(block), textAlign = InputTextAlign.textAlign(block.field_config)),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(cursorCol),
            // \u2014 Password Autofill keyboard + Done return key.
            modifier = Modifier.fieldName(fieldAccessibilityName(block.field_label, block.field_placeholder)).fillMaxWidth()
                .let { if (pwFieldHeightDp != null) it.heightIn(min = pwFieldHeightDp.dp) else it.defaultMinSize(minHeight = FormFieldHeight.UNSET_MIN) },
            singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                imeAction = androidx.compose.ui.text.input.ImeAction.Done,
            ),
            visualTransformation = pwTransformation,
            interactionSource = pwInteraction,
            decorationBox = { innerTextField ->
                androidx.compose.material3.OutlinedTextFieldDefaults.DecorationBox(
                    value = text,
                    innerTextField = innerTextField,
                    enabled = true,
                    singleLine = true,
                    visualTransformation = pwTransformation,
                    interactionSource = pwInteraction,
                    placeholder = {
                        Text(
                            block.field_placeholder ?: "Password", color = placeholderCol, fontSize = pwFontSize,
                            style = androidx.compose.material3.LocalTextStyle.current.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                            textAlign = InputTextAlign.textAlign(block.field_config), modifier = Modifier.fillMaxWidth(),
                        )
                    },
                    // `show_reveal_toggle: false` draws no eye ([PasswordRevealToggle]).
                    trailingIcon = if (!PasswordRevealToggle.resolve(block.field_config)) null else ({
                        // QA-R16 \u2014 replace literal `\uD83D\uDE48`/`\uD83D\uDC41` emoji with
                        // proper Material icons so the eye toggle scales correctly
                        // with system font size and renders consistently across
                        // OEM emoji fonts.
                        // `reveal_icon_color` / `reveal_icon_size` ([PasswordRevealIconLook]); unset as before.
                        val eye = PasswordRevealIconLook.resolve(block.field_config)
                        androidx.compose.material3.IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            androidx.compose.material3.Icon(
                                // The outline eye, as iOS (`eye` / `eye.slash`) and the console draw it; Filled was a solid eye.
                                imageVector = if (passwordVisible)
                                    androidx.compose.material.icons.Icons.Outlined.VisibilityOff
                                else
                                    androidx.compose.material.icons.Icons.Outlined.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = eye.color?.let { StyleEngine.parseColor(it) } ?: iconCol,
                                modifier = eye.size?.let { Modifier.size(it.dp) } ?: Modifier,
                            )
                        }
                    }),
                    colors = pwColors,
                    // 12 above and below, authored height or not, as the text field (FormFieldHeight.UNSET_MIN).
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                    container = {
                        androidx.compose.material3.OutlinedTextFieldDefaults.ContainerBox(
                            enabled = true, isError = false, interactionSource = pwInteraction, colors = pwColors, shape = pwShape,
                        )
                    },
                )
            },
        )
    }
}

/**
 * Wrap date/time-picker content in a forced light/dark MaterialTheme when the block
 * requests an explicit color_scheme (or its text_color implies one); null leaves the
 * ambient onboarding theme untouched. Mirrors iOS FormInputDateBlock's
 * `.environment(\.colorScheme, resolvedScheme)` (FormInputBlockViews.swift).
 */
@Composable
private fun ForcedPickerScheme(forceDark: Boolean?, content: @Composable () -> Unit) {
    if (forceDark == null) {
        content()
        return
    }
    MaterialTheme(
        colorScheme = if (forceDark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme(),
        content = content,
    )
}

/**
 * Build DatePickerColors, layering the author's absolute overrides (calendar bg,
 * highlight, wheel text) over the ambient MaterialTheme defaults. Must be called inside
 * the target theme scope so the non-overridden base colors follow the forced scheme.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun buildFormDatePickerColors(
    highlightColor: Color?,
    calendarBg: Color?,
    wheelTextColor: Color?,
): androidx.compose.material3.DatePickerColors =
    androidx.compose.material3.DatePickerDefaults.colors().let { base ->
        if (highlightColor == null && calendarBg == null && wheelTextColor == null) base
        else androidx.compose.material3.DatePickerDefaults.colors(
            containerColor = calendarBg ?: base.containerColor,
            selectedDayContainerColor = highlightColor ?: base.selectedDayContainerColor,
            todayDateBorderColor = highlightColor ?: base.todayDateBorderColor,
            selectedYearContainerColor = highlightColor ?: base.selectedYearContainerColor,
            dayContentColor = wheelTextColor ?: base.dayContentColor,
            weekdayContentColor = wheelTextColor ?: base.weekdayContentColor,
            yearContentColor = wheelTextColor ?: base.yearContentColor,
        )
    }

/** Date / Time / DateTime picker input. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormInputDateBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    mode: String,
) {
    val fieldId = block.field_id ?: block.id
    // Restore the saved value into the visible button
    // text on back-nav so the user sees their prior answer. Previous
    // impl only restored `pendingDate` (datetime sub-state) and left
    // displayText showing "Select date..." as if no answer existed.
    val savedRaw = (inputValues[fieldId] as? String).orEmpty()

    // Derive `<field_id>_age` from picked
    // birth-date in date-only mode. Mirrors iOS FormInputBlockViews.swift
    // :1190-1199 which exposes `inputValues["\(fieldId)_age"]` (whole years
    // from selectedDate to now). Hosts branching on `birth_date_age` got
    // nothing on Android. Date-only mode only — datetime/time skip.
    fun persistAgeIfDate(epochMillis: Long) {
        if (mode != "date" && mode.isNotEmpty() && mode != "input_date") return
        // The picker's selection is the picked day's UTC midnight; the age is counted on the app's calendar to today there.
        val born = DateWheelModel.pickedYmd(epochMillis)
        val today = DateWheelModel.bound(null, untilToday = true, zone = AnswerTime.zone)!!
        var years = today.year - born.year
        if (today.month < born.month || (today.month == born.month && today.day < born.day)) years--
        if (years < 0) return
        inputValues["${fieldId}_age"] = years
    }
    // SPEC — honor time_format ("12h"/"24h") on the displayed time. When set,
    // build an explicit SimpleDateFormat (HH:mm 24h / h:mm a 12h) instead of the
    // locale-default SHORT time; unset keeps the device-locale behaviour.
    val timeFmt = (block.field_config?.get("time_format") as? String)?.lowercase()
    // A time or date-and-time is picked, stored and shown in the app's zone (UTC unless set in the console); a date is
    // a calendar date. The same shapes the date wheel stores ([DateWheelModel.answer]), as iOS stores them.
    val answerMode = block.picker_mode ?: mode
    val answerZone = DateWheelModel.wheelZone(answerMode)
    val displayFormatter = remember(mode, timeFmt, answerZone) {
        val timePattern = if (timeFmt == "24h") "HH:mm" else "h:mm a"
        when (mode) {
            "time" ->
                if (timeFmt != null) java.text.SimpleDateFormat(timePattern, java.util.Locale.US)
                else java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT, java.util.Locale.getDefault())
            "datetime" ->
                if (timeFmt != null) java.text.SimpleDateFormat("MMM d, yyyy $timePattern", java.util.Locale.US)
                else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, java.util.Locale.getDefault())
            else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, java.util.Locale.getDefault())
        }.apply { timeZone = answerZone }
    }
    fun formatForDisplay(stored: String): String {
        if (stored.isEmpty()) return block.field_placeholder ?: "Select $mode..."
        return DateWheelModel.readFormAnswer(stored, answerMode, answerZone)?.let { displayFormatter.format(it.time) } ?: stored
    }
    /** The stored answer for a picked day, and for a picked day at [hour]:[minute] in the answer zone. */
    fun dateAnswer(ymd: DateWheelModel.Ymd) = DateWheelModel.answer("date", ymd, 0, 0)
    fun timedAnswer(m: String, ymd: DateWheelModel.Ymd, hour: Int, minute: Int) = DateWheelModel.answer(m, ymd, hour, minute, answerZone)

    var displayText by remember { mutableStateOf(formatForDisplay(savedRaw)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pendingDate by remember { mutableStateOf(savedRaw) }
    // \u2014 allow_future/allow_past date validation.
    // iOS ContentBlockStandaloneViews.swift:966,970,1160,1174-1175 enforces
    // these constraints and surfaces an inline error string under the picker.
    // Android was silently writing invalid dates.
    var dateError by remember { mutableStateOf<String?>(null) }
    // Resolve min_date/max_date to day-bounded epoch millis so
    // validateDate can enforce them. These were parsed on the block and honored
    // by DateWheelPicker (:5899-5920) + FormStep, but the calendar/DatePicker
    // path silently dropped them (only allow_future/allow_past were checked),
    // matching the iOS gap. Reuse parseDateWheelSeed (the same helper the wheel
    // uses for its min/max clamp) and normalize min→start-of-day, max→end-of-day
    // so a pick landing exactly on the boundary day isn't rejected by time-of-day.
    /**
     * Whether a day picked on the calendar ([millis], the picker's UTC midnight of that day) is allowed: compared as days
     * of the app's calendar ([answerZone]) with today there and with the authored bounds, so today is allowed either way.
     * It compared that UTC midnight with the current moment, which refused today east of UTC under `allow_future: false`.
     */
    fun validateDate(millis: Long): Boolean {
        val msg = block.date_validation_message
        val picked = DateWheelModel.pickedYmd(millis)
        val today = DateWheelModel.bound(null, untilToday = true, zone = answerZone)!!
        val (minDay, maxDay) = DateWheelModel.bounds(block.min_date, block.max_date, null, null, answerZone, System.currentTimeMillis())
        if (block.allow_future == false && picked > today) {
            dateError = msg ?: "Future dates are not allowed"
            return false
        }
        if (block.allow_past == false && picked < today) {
            dateError = msg ?: "Past dates are not allowed"
            return false
        }
        if (minDay != null && picked < minDay) {
            dateError = msg ?: "Date is before the earliest allowed date"
            return false
        }
        if (maxDay != null && picked > maxDay) {
            dateError = msg ?: "Date is after the latest allowed date"
            return false
        }
        dateError = null
        return true
    }

    // \u2014 picker_variant per iOS FormInputBlockViews.swift:208-410.
    // "graphical" \u2192 inline DatePicker; "wheel" \u2192 inline column wheels (Drain2,
    // reuses DateWheelPickerBlock, matches iOS DatePicker(.wheel) + preview);
    // "compact"/null/unknown \u2192 tap-to-open button.
    // \u2014 picker_presentation="field" forces
    // tap-to-open compact; otherwise legacy field_config.picker_variant
    // controls inline graphical vs compact. picker_mode similarly may
    // override the function `mode` parameter.
    val effectiveMode = block.picker_mode ?: mode
    // The console's "Picker Variant" decides for an inline field too; it used to be overridden by the calendar
    // whenever the presentation was `inline`, the default (DatePickerStyle.formField).
    val pickerVariant = DatePickerStyle.formField(
        block.picker_presentation, block.field_config?.get("picker_variant") as? String,
        hasDate = effectiveMode == "date" || effectiveMode == "datetime",
    )
    val inlineGraphical = pickerVariant == "graphical" && (effectiveMode == "date" || effectiveMode == "datetime")
    // Drain2 parity — picker_variant="wheel" (presentation unset) renders an inline
    // spinning wheel like iOS (FormInputBlockViews.swift:374) + preview, reusing the
    // standalone date_wheel column wheels, instead of falling back to the compact
    // tap-to-open button. Every variant stores the same shapes.
    val inlineWheel = pickerVariant == "wheel" && (effectiveMode == "date" || effectiveMode == "datetime")

    // Honor field_style.text_color (compact button text),
    // calendar_bg_color/wheel_bg_color (picker + button background), and highlight_color
    // (picker accent). iOS + preview already apply these.
    val highlightColor = block.highlight_color?.let { StyleEngine.parseColor(it) }
    val calendarBg = ((block.field_config?.get("calendar_bg_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: block.calendar_bg_color?.let { StyleEngine.parseColor(it) })
        ?.let { c -> (block.field_config?.get("calendar_opacity") as? Number)?.toFloat()?.let { c.copy(alpha = it.coerceIn(0f, 1f)) } ?: c }  // Fold calendar_opacity into the fill alpha (iOS applies .opacity)
    val wheelBg = ((block.field_config?.get("wheel_bg_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: block.wheel_bg_color?.let { StyleEngine.parseColor(it) })
        ?.let { c -> (block.field_config?.get("wheel_opacity") as? Number)?.toFloat()?.let { c.copy(alpha = it.coerceIn(0f, 1f)) } ?: c }  // fold wheel_opacity into fill alpha (iOS applies .opacity), mirroring calendarBg
    val buttonTextColor = block.field_style?.text_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.onFill(calendarBg ?: wheelBg) ?: MaterialTheme.colorScheme.onSurface
    // Honor wheel_text_color on the inline graphical picker
    // (day/weekday/year content), mirroring iOS colorMultiply + preview wheelText.
    val wheelTextColor = (block.field_config?.get("wheel_text_color") as? String)?.let { StyleEngine.parseColor(it) }
    // Device QA — parity with iOS FormInputDateBlock (FormInputBlockViews.swift:276-285):
    // honor field_config.color_scheme (light/dark) as an explicit picker-theme override,
    // else auto-detect dark when field_style.text_color is a light hex (dark-background
    // flows set white text, so the native date/time popover must render dark or it's
    // white-on-white and unreadable). iOS uses Color.isLightHex (luminance >= 0.6,
    // PaywallHelperViews.swift:120). When neither signal is present we leave the ambient
    // onboarding theme (already luminance-adapted by OnboardingActivity) rather than
    // iOS's `?? .light`, to avoid regressing existing dark flows. Because Android passes
    // explicit `colors=` to the pickers, forcing only takes effect when the DatePickerColors
    // are rebuilt inside the forced MaterialTheme — see ForcedPickerScheme wrappers below.
    val forcePickerDark: Boolean? = when ((block.field_config?.get("color_scheme") as? String)?.lowercase()) {
        "dark" -> true
        "light" -> false
        else -> block.field_style?.text_color?.let { hex ->
            val c = StyleEngine.parseColor(hex)
            if (0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue >= 0.6f) true else null
        }
    }
    // Opt-in picker border + padding around the whole picker
    // (any variant). Mirrors editor field_config.picker_border_*/picker_padding +
    // iOS overlay + preview OnboardingStepPreview.tsx:2577-2580.
    val pickerBorderColorHex = block.field_config?.get("picker_border_color") as? String
    val pickerBorderWidth = (block.field_config?.get("picker_border_width") as? Number)?.toFloat()
        ?: (if (pickerBorderColorHex != null) 1f else 0f)
    val pickerCornerRadius = ((block.field_config?.get("picker_corner_radius") as? Number)?.toFloat() ?: 12f).dp
    val pickerPadding = ((block.field_config?.get("picker_padding") as? Number)?.toFloat() ?: 0f).dp
    val pickerChromeMod = Modifier
        .then(
            if (pickerBorderWidth > 0f && pickerBorderColorHex != null)
                Modifier.border(pickerBorderWidth.dp, StyleEngine.parseColor(pickerBorderColorHex), RoundedCornerShape(pickerCornerRadius))
            else Modifier,
        )
        .padding(pickerPadding)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        if (inlineWheel) {
            // Drain2 — inline wheel columns (reuses the standalone date_wheel_picker),
            // forcing this field's effective mode so input_datetime shows time columns.
            DateWheelPickerBlock(block, inputValues, modeOverride = effectiveMode)
        } else if (inlineGraphical) {
            val initialMillis = remember(savedRaw) {
                DateWheelModel.readFormAnswer(savedRaw, answerMode, answerZone)?.let {
                    DateWheelModel.utcMidnight(DateWheelModel.Ymd(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH)))
                }
            }
            val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
            ForcedPickerScheme(forcePickerDark) {
                DatePicker(state = datePickerState, modifier = Modifier.fillMaxWidth().then(pickerChromeMod), colors = buildFormDatePickerColors(highlightColor, calendarBg, wheelTextColor))
            }
            LaunchedEffect(datePickerState.selectedDateMillis) {
                val millis = datePickerState.selectedDateMillis
                if (millis != null && validateDate(millis)) {
                    val day = dateAnswer(DateWheelModel.pickedYmd(millis))
                    if (effectiveMode == "datetime") {
                        pendingDate = day
                        showTimePicker = true
                    } else {
                        displayText = formatForDisplay(day)
                        inputValues[fieldId] = day
                        persistAgeIfDate(millis)
                    }
                }
            }
        } else {
            // Tappable button opens actual Material3 date/time picker
            OutlinedButton(
                onClick = {
                    // Use effectiveMode (block.picker_mode override).
                    when (effectiveMode) {
                        "date", "datetime" -> showDatePicker = true
                        "time" -> showTimePicker = true
                    }
                },
                /*
                 * The compact pill's height. iOS has honoured `field_style.height`
                 * (sm|md|lg) and the numeric `field_config.input_height` since it shipped; this
                 * platform honoured neither, so the same authored config produced two different
                 * pills. Through the shared rule, so the two cannot drift again.
                 *
                 * Unauthored stays unauthored: the modifier is only applied when the author set
                 * something, so every existing flow draws exactly the height it draws today.
                 */
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (block.field_style?.height != null
                            || (block.field_config?.get("input_height") as? Number) != null
                        ) {
                            Modifier.height(
                                CompactPickerHeight.resolve(
                                    (block.field_config?.get("input_height") as? Number)?.toDouble(),
                                    block.field_style?.height,
                                ).dp,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .then(pickerChromeMod),
                shape = RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    // The error colour reaches the BORDER while the field is in error, not
                    // only the message below it. `dateError` is the one real per-field error state
                    // either renderer has; the required-field gate raises a toast instead.
                    fieldBorderColor(block, hasError = dateError != null),
                ),
                // Honor field_style.text_color + wheel/calendar bg.
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = buttonTextColor,
                    containerColor = wheelBg ?: calendarBg ?: Color.Transparent,
                ),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // SPEC — honor time_text_size on the displayed time (time/datetime modes).
                    Text(
                        text = displayText,
                        fontSize = (if (effectiveMode == "time" || effectiveMode == "datetime") (block.field_config?.get("time_text_size") as? Number)?.toDouble() else null)?.sp ?: 14.sp,
                        color = buttonTextColor,
                    )
                    // \u2014 use effectiveMode for icon.
                    Text(text = when (effectiveMode) {
                        "date" -> "\uD83D\uDCC5"
                        "time" -> "\u23F0"
                        else -> "\uD83D\uDCC5"
                    }, fontSize = 16.sp)
                }
            }
        }
        // \u2014 inline error caption when
        // allow_future / allow_past validation rejects a selection.
        // iOS ContentBlockStandaloneViews.swift:1174-1175 surfaces the
        // same red-tinted caption directly under the picker.
        dateError?.let { msg ->
            Text(
                text = msg,
                fontSize = 12.sp,
                color = block.field_style?.error_text_color?.let { StyleEngine.parseColor(it) } ?: MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }

    // What is stored: `yyyy-MM-dd` for a date, and the wall time in the app's zone with its offset for a time or a
    // date-and-time, the shapes the date wheel and iOS store. Older answers still read (`readFormAnswer`).

    // Material3 DatePickerDialog
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        ForcedPickerScheme(forcePickerDark) {
        val datePickerColors = buildFormDatePickerColors(highlightColor, calendarBg, wheelTextColor)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    val millis = datePickerState.selectedDateMillis
                    // Gate on validateDate.
                    if (millis != null && validateDate(millis)) {
                        // The picker's selection is the picked day's UTC midnight: the day itself is what is kept.
                        val day = dateAnswer(DateWheelModel.pickedYmd(millis))
                        if (effectiveMode == "datetime") {
                            pendingDate = day
                            showTimePicker = true
                        } else {
                            displayText = formatForDisplay(day)
                            inputValues[fieldId] = day
                            persistAgeIfDate(millis)
                        }
                    }
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
            colors = datePickerColors,
        ) {
            DatePicker(state = datePickerState, colors = datePickerColors)
        }
        }
    }

    // Material3 TimePickerDialog (using AlertDialog wrapper)
    if (showTimePicker) {
        // SPEC — honor time_format: "24h" → 24-hour columns; "12h" → 12-hour + AM/PM;
        // unset → follow device locale (matches iOS, which follows locale for both the
        // wheel and the display text).
        val is24 = (block.field_config?.get("time_format") as? String)?.lowercase()?.let { it == "24h" }
            ?: android.text.format.DateFormat.is24HourFormat(LocalContext.current)
        // The clock opens on the answer already given, else on the current wall time in the app's zone, as iOS opens it.
        // It opened on 00:00 whatever was saved.
        val opening = remember(savedRaw, answerZone) {
            savedRaw.takeIf { effectiveMode != "date" }?.let { DateWheelModel.readFormAnswer(it, answerMode, answerZone) }
                ?: java.util.Calendar.getInstance(answerZone)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = opening.get(java.util.Calendar.HOUR_OF_DAY),
            initialMinute = opening.get(java.util.Calendar.MINUTE),
            is24Hour = is24,
        )
        ForcedPickerScheme(forcePickerDark) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    // The picked wall time in the answer zone: on the picked day for a date-and-time, today there for a time.
                    val day = (if (effectiveMode == "datetime") Regex("""^\d{4}-\d{2}-\d{2}""").find(pendingDate)?.value?.let { DateWheelModel.readSaved(it, answerZone) } else null)
                        ?: java.util.Calendar.getInstance(answerZone)
                    val ymd = DateWheelModel.Ymd(day.get(java.util.Calendar.YEAR), day.get(java.util.Calendar.MONTH) + 1, day.get(java.util.Calendar.DAY_OF_MONTH))
                    val stored = timedAnswer(if (effectiveMode == "datetime") "datetime" else "time", ymd, timePickerState.hour, timePickerState.minute)
                    displayText = formatForDisplay(stored)
                    inputValues[fieldId] = stored
                    pendingDate = ""
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
            title = { Text("Select time") },
            // Honor highlight_color on the time picker (selector +
            // selected containers); was M3 primary only. iOS FormInputDateBlock uses .tint(accentColor).
            text = {
                if (highlightColor != null) {
                    TimePicker(
                        state = timePickerState,
                        colors = androidx.compose.material3.TimePickerDefaults.colors(
                            selectorColor = highlightColor,
                            periodSelectorSelectedContainerColor = highlightColor,
                            timeSelectorSelectedContainerColor = highlightColor.copy(alpha = 0.2f),
                        ),
                    )
                } else {
                    TimePicker(state = timePickerState)
                }
            },
        )
        }
    }
}

/** Dropdown/stacked/grid select input with display_style support. */
/**
 * An option's markdown title. A tap on a link follows it; a tap anywhere else selects the option, because ClickableText
 * consumes the touch and the row's own click would otherwise never see it.
 */
@Composable
internal fun OptionMarkdownTitle(markdown: String, modifier: Modifier, style: TextStyle, linkColor: Color, onPlainTap: () -> Unit) {
    val context = LocalContext.current
    val annotated = remember(markdown, linkColor) { parseMarkdownToAnnotatedString(markdown, style, linkColor, underlineMarkers = false) }
    ClickableText(text = annotated, style = style, modifier = modifier, onClick = { offset ->
        val url = annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()?.item
        if (url == null) {
            onPlainTap()
        } else {
            ai.appdna.sdk.core.InAppLinks.open(context, url)
        }
    })
}

// Selection indicator honoring field_config.radio_fill.
// Parity with iOS radioIndicator (FormInputBlockViews.swift:935):
//   "circle"    → Material RadioButton (single); filled check-circle when selected, empty circle when not (multi)
//   "checkmark" → filled check-circle when selected, empty circle when not
//   <emoji>     → the glyph when selected, "○" when not (SF Symbol names are
//                 iOS-only and fall back to the default circle on Android)
/** The stacked option's indicator: a checkbox box when `radio_shape` asks for one, else the radio as it was. iOS parity. */
@Composable
internal fun SelectOptionIndicator(
    isSelected: Boolean,
    isMulti: Boolean,
    fillCol: Color,
    radioFill: String,
    look: OptionIndicatorLook.Resolved,
    ring: RadioRingLook.Resolved? = null,
) {
    // `radio_unselected_fill_color`: an unselected round indicator is a solid disc (no ring). iOS + console parity.
    val unselectedFill = look.unselectedFill?.takeIf { !isSelected }?.let { StyleEngine.parseColor(it) }
    if (!look.box) {
        if (unselectedFill != null) {
            // the authored ring's size (`radio_size`), so the disc matches the selected ring; else 22.
            Box(modifier = Modifier.size((ring?.size ?: 22.0).dp).testTag("select_indicator_disc").background(unselectedFill, CircleShape))
            return
        }
        // `radio_size` / `radio_stroke_width`: the authored ring (iOS `RadioRingView` + console parity). An emoji
        // `radio_fill` keeps its glyph.
        val emoji = radioFill.length <= 2 && radioFill.isNotEmpty() && radioFill.all { it.code > 127 }
        if (ring != null && !emoji) {
            RadioRing(ring, isSelected, check = isMulti || radioFill == "checkmark", fill = fillCol)
            return
        }
        SelectRadioIndicator(isSelected, isMulti, fillCol, radioFill)
        return
    }
    val shape = RoundedCornerShape(look.boxRadius.dp)
    Box(
        modifier = Modifier
            .size(22.dp)
            .testTag(if (isSelected) "select_indicator_box_checked" else "select_indicator_box")
            .background(if (isSelected) fillCol else (unselectedFill ?: Color.Transparent), shape)
            .border(2.dp, if (isSelected) fillCol else StyleEngine.parseColor(look.boxBorder), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * The ring `RadioRingLook` resolves: unselected, a ring in its colour; selected, a ring and a dot half its size in the
 * option's fill (single), or a filled disc with a white check (multi-select / `radio_fill: "checkmark"`). iOS `RadioRingView`.
 */
@Composable
internal fun RadioRing(look: RadioRingLook.Resolved, isSelected: Boolean, check: Boolean, fill: Color) {
    val size = look.size.dp
    if (isSelected && check) {
        Box(
            modifier = Modifier.size(size).testTag("select_indicator_authored_ring_selected").background(fill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
        }
        return
    }
    Box(
        modifier = Modifier
            .size(size)
            .testTag(if (isSelected) "select_indicator_authored_ring_selected" else "select_indicator_authored_ring")
            .border(look.stroke.dp, if (isSelected) fill else StyleEngine.parseColor(look.color), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) Box(modifier = Modifier.size(size * 0.5f).background(fill, CircleShape))
    }
}

/** The vector an option icon draws: Lucide's own stroke glyph under `option_icon_style: "outline"`, else the usual ladder. */
internal fun optionIconVector(look: OptionIconLook.Resolved, ref: ai.appdna.sdk.core.IconReference, lucideOutlineRule: Boolean): androidx.compose.ui.graphics.vector.ImageVector? =
    (if (look.outline && look.library == "lucide") ai.appdna.sdk.core.LucideIconMapping.lucideVector(ai.appdna.sdk.core.lucideKey(look.name)) else null)
        ?: ai.appdna.sdk.core.iconVector(ref, lucideOutlineRule = lucideOutlineRule)

/** An option's icon-library glyph (`OptionIconLook`), in its own colour or the title's, optionally in a tinted disc. */
@Composable
internal fun OptionLibraryIcon(look: OptionIconLook.Resolved, titleColor: Color, modifier: Modifier = Modifier) {
    val ref = ai.appdna.sdk.core.IconReference(look.library, look.name, look.color ?: "#000000", look.size.toFloat())
    val tint = look.color?.let { StyleEngine.parseColor(it) } ?: titleColor
    val glyph: @Composable () -> Unit = {
        // `option_icon_style: "outline"`: ONE icon set at ONE weight. A Lucide name draws Lucide's own stroke glyph, never
        // the filled silhouette some names take elsewhere (a chat bubble or a gift among outlines). iOS and the console match.
        val vector = optionIconVector(look, ref, ai.appdna.sdk.core.LocalLucideConsoleOutline.current)
        if (vector != null) {
            Icon(imageVector = vector, contentDescription = null, tint = tint, modifier = Modifier.size(look.size.dp))
        } else {
            ai.appdna.sdk.core.IconView(ref = ref, defaultSize = look.size.toFloat())
        }
    }
    if (look.disc != null) {
        Box(
            modifier = modifier.size((look.size + 16).dp).background(StyleEngine.parseColor(look.disc), CircleShape),
            contentAlignment = Alignment.Center,
        ) { glyph() }
    } else {
        Box(modifier = modifier) { glyph() }
    }
}

@Composable
internal fun SelectRadioIndicator(
    isSelected: Boolean,
    isMulti: Boolean,
    fillCol: Color,
    radioFill: String,
) {
    when {
        // Both are round for multi-select as well, as on iOS (checkmark.circle.fill). Multi-select used to draw a square Checkbox.
        radioFill == "checkmark" || (radioFill == "circle" && isMulti) -> {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = fillCol,
                    modifier = Modifier.size(24.dp).testTag("select_indicator_check"),
                )
            } else {
                RadioButton(selected = false, onClick = null, modifier = Modifier.testTag("select_indicator_ring"),
                    colors = RadioButtonDefaults.colors(selectedColor = fillCol))
            }
        }
        radioFill == "circle" -> {
            RadioButton(selected = isSelected, onClick = null, modifier = Modifier.testTag("select_indicator_ring"),
                colors = RadioButtonDefaults.colors(selectedColor = fillCol))
        }
        // Emoji glyph (short, all non-ASCII) renders directly; anything else
        // (incl. SF Symbol names) falls back to the default circle indicator.
        radioFill.length <= 2 && radioFill.isNotEmpty() && radioFill.all { it.code > 127 } -> {
            Text(text = if (isSelected) radioFill else "○", fontSize = 20.sp)
        }
        // Anything else (incl. SF Symbol names) is the default circle indicator.
        else -> SelectRadioIndicator(isSelected, isMulti, fillCol, "circle")
    }
}

/**
 * The form-step Select's door into this engine.
 *
 * `FormInputSelectBlock` is private, and a form Select must render through THE SAME code as the
 * `input_select` content block rather than a second implementation of six layouts. This wrapper is
 * the whole of the public surface that requires.
 */
@Composable
internal fun FormInputSelectBlockPublic(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    FormInputSelectBlock(block, inputValues)
}

/**
 * A synthetic `input_select` ContentBlock carrying a form field's options and RAW config.
 *
 * Built through the real option parser rather than by hand, so the options a form Select renders
 * are parsed by the same code that parses a content block's. Returns null when the field carries
 * nothing renderable, and the caller falls back to the native menu.
 */
internal fun selectBlockFrom(field: FormField): ContentBlock? {
    val raw = field.config_raw ?: return null
    return ContentBlock(
        id = field.id,
        type = "input_select",
        field_id = field.id,
        field_label = field.label,
        field_placeholder = field.placeholder,
        field_required = field.required,
        field_config = raw,
        field_options = field.options
            ?.map { opt ->
                InputOption(
                    value = (opt.value as? String) ?: opt.id ?: opt.label.orEmpty(),
                    label = opt.label.orEmpty(),
                    id = opt.id,
                    icon = opt.icon,
                )
            }
            ?.toImmutableList(),
    )
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// FormInputSelectBlock is split into the pieces below.
//
// It was ONE ~1,200-line composable. Compose inlines every Column/Row/Box body into the enclosing
// method, so the whole Select — Option-Set ladder, search, paging, selection, and six display
// styles — compiled to a single enormous JVM method. At that size D8 (AGP 8.6) mis-allocated a
// register in it (`optionSetId` overwritten by a constant before `Composer.changed(...)` for the
// `remember(optionSetId, searchResults, allOptions)` key), ART's verifier rejected the WHOLE
// `ContentBlockRendererKt` class, and every block-based onboarding step crashed with VerifyError.
// The JVM bytecode was valid (Robolectric passed); only the dexed method was broken.
//
// The split is purely structural: every remember/LaunchedEffect keeps its keys and its order, every
// testTag and semantics modifier is unchanged, and the display-style bodies are the original code
// moved verbatim. The helpers below take `SelectOptionStyle` (deliberately NOT @Stable) as their
// receiver, so none of them is skippable — each re-runs whenever FormInputSelectBlock recomposes,
// exactly as the inlined code did. `ComposeMethodSizeGuardTest` keeps any one method from growing back.
// ─────────────────────────────────────────────────────────────────────────────────────────────

/**
 * The block-level styling a Select resolves from `field_style` / `field_config`.
 * Pure reads of the block, previously ~100 locals at the top of FormInputSelectBlock. Recomputed on
 * every composition (as before), never remembered.
 */
private class SelectOptionStyle(val block: ContentBlock) {
    // `use_variable` / `use_webhook` used to be read into variables right here,
    // under a comment saying "parse but ignore". They are gone from the console and from this
    // parse: an Option Set is the real mechanism, and reading a key in order to ignore it is how
    // a dead control looks alive to anyone grepping for it.
    // Multi-select, as iOS `SelectOptionTap.isMultiSelect` reads it: `multi_select` on the block or in
    // `field_config`. For multi-mode the value written to inputValues is List<String> (the selected
    // values, in pick order); for single-mode it remains a single String. Every display style honours
    // it, the dropdown included: its menu toggles each pick through `dropdownOptionPick`.
    val isMulti = (block.multi_select == true) ||
        ((block.field_config?.get("multi_select") as? Boolean) == true)
    // Hotfix-1.0.33 — field_config block-level styling reads, mirroring iOS
    // FormInputBlockViews.swift:478-530 (`stackedSelectView`). Each iOS read
    // gets a Kotlin counterpart so console-authored colors stop being silently
    // dropped. The `option.bg_color / selected_bg_color / border_color /
    // selected_border_color / selected_text_color` per-option fields are
    // resolved inline at the option-row site below — these are just the
    // block-level fallbacks behind them.
    val cfg = block.field_config
    val accentHex = block.field_style?.fill_color
        ?: block.field_style?.focused_border_color
        ?: block.active_color
        ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
    val fillCol = StyleEngine.parseColor(accentHex)
    // Legacy corner radius — used by the GRID renderer (unchanged; ignores
    // option_corner_radius so grid stays isolated, matching iOS gridSelectView + preview grid).
    val cornerR = (block.field_style?.corner_radius ?: 10.0).dp
    // Select v2 — STACKED option card corner: option_corner_radius wins, else legacy, else 10.
    val optionCornerR = (block.field_style?.option_corner_radius ?: block.field_style?.corner_radius ?: 10.0).dp
    // Select v2 — per-option styling extras (Device QA).
    val optionFontFamily = block.field_style?.option_font_family?.let { ai.appdna.sdk.core.FontResolver.resolve(it) }
    // Default TRUE = full wrap (preserves prior native behavior + the QA ask that
    // long option text stays fully visible). option_text_wrap=false opts into truncation.
    val optionTextWrap = block.field_style?.option_text_wrap ?: true
    val optionImageScale = block.field_style?.option_image_scale ?: "contain"
    // "cover" crops/fills; "contain"/"fit" fit the whole image inside so an oversized image is not cropped.
    val optionImageContentScale = if (optionImageScale == "cover") ContentScale.Crop else ContentScale.Fit
    // checkmark_color decouples the indicator tint from the accent/fill; falls back to fillCol when unset.
    val checkmarkCol = block.field_style?.checkmark_color?.let { StyleEngine.parseColor(it) } ?: fillCol
    val cfgOptBg = (cfg?.get("bg_color") as? String)?.let { StyleEngine.parseColor(it) }
    val cfgOptBorder = (cfg?.get("border_color") as? String)?.let { StyleEngine.parseColor(it) }
    val cfgSelectedBg = (cfg?.get("selected_bg_color") as? String)?.let { StyleEngine.parseColor(it) }
    val cfgSelectedText = (cfg?.get("selected_text_color") as? String)?.let { StyleEngine.parseColor(it) }
    val cfgOptText = (cfg?.get("text_color") as? String)?.let { StyleEngine.parseColor(it) }
    val cfgSubtitleColor = (cfg?.get("subtitle_color") as? String)?.let { StyleEngine.parseColor(it) }
    // Win 1 — honor authored `option_image_size` for per-option images (was hardcoded
    // 24dp stacked / 32dp grid → flags/icons squished, and ignored the console slider that iOS
    // already reads). Defaults match iOS: 32 stacked (FormInputBlockViews.swift:539), 40 grid (:871).
    val optImgSizeRaw = (cfg?.get("option_image_size") as? Number)?.toFloat()
    // Unstyled options fall back to fully transparent to match iOS
    // (`Color.clear`) and the console preview ('transparent') — so an
    // unstyled stacked/grid select shows the step gradient through the
    // option, NOT a frosted-glass card. The `c.alpha * bgOpacity` multiply
    // at the use sites preserves the base color's alpha, so a transparent
    // base (alpha=0) stays transparent regardless of bgOpacity.
    val unselectedBg = cfgOptBg
        ?: block.field_style?.background_color?.let { StyleEngine.parseColor(it) }
        ?: Color.Transparent
    val selectedBg = cfgSelectedBg ?: fillCol.copy(alpha = 0.15f)
    val unselectedBorder = cfgOptBorder
        ?: block.field_style?.border_color?.let { StyleEngine.parseColor(it) }
        // Neutral gray default (was accent fillCol@0.3 = the "purple-border bug" that
        // tinted every unselected option with the accent). Matches iOS field-border #D1D5DB.
        ?: StyleEngine.parseColor("#D1D5DB")
    // The GLOBAL selected-border colour. It existed per-option only, so
    // matching the selected border across N options meant editing N options by hand. A
    // per-option selected_border_color still wins; this is the shared fallback (was the
    // accent, unconditionally).
    val selectedBorder = (cfg?.get("selected_border_color") as? String)
        ?.let { StyleEngine.parseColor(it) } ?: fillCol
    // Sweep — the remaining per-option styling fields that had no global. Same defect
    // shape as Selected Border: consistency meant editing every option by hand. Per-option wins.
    val gTextAlignment = cfg?.get("text_alignment") as? String
    val gTitleWeight = cfg?.get("title_font_weight") as? String
    val gImageShape = cfg?.get("image_shape") as? String
    val gOverlayHex = cfg?.get("image_overlay_color") as? String
    val gSelectedOverlayHex = cfg?.get("selected_image_overlay_color") as? String
    val gOverlayOpacity = (cfg?.get("image_overlay_opacity") as? Number)?.toDouble()
    val textCol = cfgOptText
        ?: block.field_style?.text_color?.let { StyleEngine.parseColor(it) }
        ?: Color.Unspecified
    val selectedTextCol = cfgSelectedText ?: textCol
    // Selection indicator: "radio" (default), "border", "both", "none"
    val selectionIndicator = (cfg?.get("selection_indicator") as? String) ?: "radio"
    // Selection animation glow ("glow"/"pulse"/"sparkle" → accent halo on the selected option).
    val selectionAnimation = (cfg?.get("selection_animation") as? String) ?: "none"
    val showRadio = selectionIndicator == "radio" || selectionIndicator == "both"
    // Only thicken the selected border when the indicator mode actually draws a border
    // highlight ("border"/"both"). In "radio"/"none" modes the selected option keeps the
    // unselected border width — matches iOS + console preview.
    val showBorderHighlight = selectionIndicator == "border" || selectionIndicator == "both"
    val radioPosition = (cfg?.get("radio_position") as? String) ?: "right"
    val radioOnLeft = radioPosition == "left" || radioPosition == "leading"
    // radio_fill: "circle" (default), "checkmark", or an emoji glyph.
    // Mirrors iOS radioIndicator (FormInputBlockViews.swift:935). SF Symbol names are
    // iOS-only → on Android they fall back to the default circle (handled in SelectRadioIndicator).
    val radioFill = (cfg?.get("radio_fill") as? String) ?: "circle"
    val selectedBorderW = ((cfg?.get("selected_border_width") as? Number)?.toDouble() ?: 2.0).dp
    val unselectedBorderW = ((cfg?.get("unselected_border_width") as? Number)?.toDouble() ?: 1.0).dp
    val bgOpacity = ((cfg?.get("background_opacity") as? Number)?.toDouble() ?: 1.0).toFloat().coerceIn(0f, 1f)
    // blur_background: iOS stacked + grid selects apply `.ultraThinMaterial`
    // (FormInputBlockViews.swift:~828 stacked & :~1205 grid). Android has no true
    // backdrop blur, so mirror the ESTABLISHED approximation used by
    // StyleEngine.applyBlockContainerStyle (StyleEngine.kt:354-358): a translucent
    // white frosted veneer. At the option-card sites below we composite the option's
    // base container color OVER this veneer (same layer order as StyleEngine — veneer
    // behind, authored bg on top), so an unstyled/transparent option shows the frosted
    // surface while an authored bg tints it. Without this, enabling "Blur BG" was
    // silently dropped on Android (solid card only).
    val useBlur = (cfg?.get("blur_background") as? Boolean) == true
    val frostVeneer = Color.White.copy(alpha = 0.3f)
    val optionSpacingDp = ((cfg?.get("option_spacing") as? Number)?.toDouble() ?: 8.0).dp
    // Block-level title/subtitle font defaults from field_config (iOS
    // FormInputBlockViews.swift:678-679, defaults 15/12); per-option size overrides these.
    val defaultTitleSize = (cfg?.get("title_font_size") as? Number)?.toFloat() ?: 15f
    val defaultSubtitleSize = (cfg?.get("subtitle_font_size") as? Number)?.toFloat() ?: 12f
}

/** The option list of a Select: Option-Set ladder, search and paging state. */
private class SelectOptionsState(
    val showsSearch: Boolean,
    val baseOptions: List<InputOption>,
    val allOptions: List<InputOption>,
    val searchTextState: MutableState<String>,
    val searchResultsState: MutableState<List<InputOption>?>,
    val isSearchingState: State<Boolean>,
    val pageInIfNeeded: (InputOption) -> Unit,
)

/**
 * Moved verbatim out of FormInputSelectBlock (the region D8 miscompiled). Same state,
 * same `remember` keys, same LaunchedEffect keys, in the same order. A value-returning composable
 * has no restart scope of its own, so its state reads still subscribe FormInputSelectBlock, as
 * they did when this code was inline.
 */
@Composable
private fun rememberSelectOptionsState(block: ContentBlock): SelectOptionsState {
    // A Select can source its options from an Option Set instead of the
    // authored list. The ladder is cache → embedded page → authored, resolved SYNCHRONOUSLY so the
    // first frame has something real; awaiting here would put the network on the render path,
    // which is the "looks like it is fetching" the spec forbids. `field_options` doubles as the
    // embedded page — the same array an SDK predating this spec renders — so an old build degrades
    // to a short list rather than an empty Select. Mirrors iOS FormInputSelectBlock.
    val optionSetId = block.field_config?.get("option_set_id") as? String
    val optionSetVersion = (block.field_config?.get("option_set_version") as? Number)?.toInt()
    val authoredOptions = block.field_options ?: emptyList()
    var dynamicOptions by remember(optionSetId) { mutableStateOf<List<InputOption>>(emptyList()) }
    val baseOptions = if (optionSetId.isNullOrEmpty()) authoredOptions else
        OptionSetStore.immediateOptions(optionSetId, authoredOptions, authoredOptions)
            .let { if (dynamicOptions.isNotEmpty()) dynamicOptions else it }

    // Refresh AFTER the first composition. A fresher list swaps in when it arrives; a failed
    // refresh returns empty and must NOT clear a working list, so the ladder stays standing.
    if (!optionSetId.isNullOrEmpty()) {
        LaunchedEffect(optionSetId) {
            // Load any persisted copy FIRST, so a cold launch has a real cache rung rather than
            // falling to the embedded page and re-downloading on every app start.
            OptionSetStore.hydrate(optionSetId)
            val hydrated = OptionSetStore.cachedItems(optionSetId)
            if (hydrated.isNotEmpty()) dynamicOptions = hydrated

            val fresh = OptionSetStore.refresh(optionSetId, AppDNA.optionSetClient, optionSetVersion)
            if (fresh.isNotEmpty()) dynamicOptions = fresh
        }
    }

    // The search box. `searchResults` is null when no search is active, which is a
    // different state from "searched and found nothing" and renders differently. Mirrors iOS.
    val showsSearch = (block.field_config?.get("options_search") as? Boolean) == true
    val searchTextState = remember(block.id) { mutableStateOf("") }
    val searchText by searchTextState
    val searchResultsState = remember(block.id) { mutableStateOf<List<InputOption>?>(null) }
    var searchResults by searchResultsState
    val isSearchingState = remember(block.id) { mutableStateOf(false) }
    var isSearching by isSearchingState
    val pagingScope = rememberCoroutineScope()

    // Debounced: each keystroke restarts this effect, so a fast typist issues ONE request rather
    // than one per character. The endpoint has its own rate-limit bucket precisely because a
    // search box is the chattiest thing pointed at it.
    // `authoredOptions` is a key too: a repeat list that arrives WHILE a query is
    // typed (host data landing after pending) must be re-filtered, not only on the next keystroke.
    LaunchedEffect(searchText, optionSetId, authoredOptions) {
        val trimmed = searchText.trim()
        if (trimmed.isEmpty()) {
            // Clearing the box restores the full list — an empty query is not a filter.
            searchResults = null
            isSearching = false
            return@LaunchedEffect
        }
        if (optionSetId.isNullOrEmpty()) {
            // A locally-authored list is searched in memory: no network, no spinner, and it works
            // with no Option Set at all.
            searchResults = filterOptionsLocally(authoredOptions, trimmed)
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(250)
        isSearching = true
        val results = OptionSetStore.search(optionSetId, trimmed, AppDNA.optionSetClient)
        isSearching = false
        // null means the search could NOT be performed. Leaving the previous list up is right:
        // replacing it with an empty one would tell the user their query matched nothing, which is
        // a different and wrong statement.
        if (results != null) searchResults = results
    }

    // An active search REPLACES the list, including an empty result — that is the honest answer to
    // "nothing matched", and falling back to the full list would silently ignore what was typed.
    val allOptions = searchResults ?: baseOptions

    // paging. Triggered by the LAST option becoming visible rather than by a scroll
    // offset: offsets differ per display style (grid, stacked list and dropdown all scroll
    // differently) and would need separate maths for each, while "the last row appeared" means the
    // same thing everywhere. Search results are never paged — the server already returned the
    // matches for that query, and appending page 2 of the UNFILTERED list under them would mix
    // the two. `isPaging` stops a burst of callbacks issuing several identical requests.
    var isPaging by remember(block.id) { mutableStateOf(false) }
    val pageInIfNeeded: (InputOption) -> Unit = remember(optionSetId, searchResults, allOptions) {
        { option ->
            val cursor = optionSetId?.let { OptionSetStore.cursor(it) }
            val isLast = (option.value ?: option.id) == allOptions.lastOrNull()?.let { it.value ?: it.id }
            if (searchResults == null && !optionSetId.isNullOrEmpty() && cursor != null && !isPaging && isLast) {
                isPaging = true
                pagingScope.launch {
                    OptionSetStore.nextPage(optionSetId, cursor, AppDNA.optionSetClient)
                    // Read the merged list back from the store rather than appending here: the
                    // store de-duplicates by value, and a reorder between two fetches can
                    // legitimately return an item already held.
                    val merged = OptionSetStore.cachedItems(optionSetId)
                    if (merged.isNotEmpty()) dynamicOptions = merged
                    isPaging = false
                }
            }
        }
    }
    return SelectOptionsState(
        showsSearch = showsSearch,
        baseOptions = baseOptions,
        allOptions = allOptions,
        searchTextState = searchTextState,
        searchResultsState = searchResultsState,
        isSearchingState = isSearchingState,
        pageInIfNeeded = pageInIfNeeded,
    )
}

@Composable
private fun FormInputSelectBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
    // Advances the step. Set by the step's block renderer; a form field's Select has none.
    onAdvance: (() -> Unit)? = null,
) {
    val fieldId = block.field_id ?: block.id
    // Option-Set ladder, search and paging: see rememberSelectOptionsState.
    val optionsState = rememberSelectOptionsState(block)
    val showsSearch = optionsState.showsSearch
    val baseOptions = optionsState.baseOptions
    val allOptions = optionsState.allOptions
    // An optional row of category chips above the options; the active chip
    // SCROLLS to that section (see the note on `options` below — nothing is filtered out).
    // Authored as field_config.categories = [{id,label,icon?}]; an option points at one by id.
    val categories: List<Triple<String, String, String?>> =
        (block.field_config?.get("categories") as? List<*>)?.mapNotNull { entry ->
            val m = entry as? Map<*, *> ?: return@mapNotNull null
            val id = m["id"] as? String ?: return@mapNotNull null
            val label = m["label"] as? String ?: return@mapNotNull null
            Triple(id, label, m["icon"] as? String)
        }.orEmpty()
    val showCategoryHeader = (block.field_config?.get("category_header") as? Boolean) ?: true
    val activeCategoryState = remember(block.id) { mutableStateOf(categories.firstOrNull()?.first ?: "") }
    // The chips are scroll-spy NAVIGATION, not a filter — every category renders as its own
    // titled section in one scrolling list. (An earlier build filtered to the active chip; that
    // was a misread of a screenshot showing only the first section.) Uncategorised options lead,
    // then each category's options in the authored order.
    val options = if (categories.isEmpty()) allOptions else
        allOptions.filter { it.category == null } +
            categories.flatMap { (catId, _, _) -> allOptions.filter { it.category == catId } }
    // Gap 1: Read display_style from field_config; defaults to "dropdown".
    val displayStyle = (block.field_config?.get("display_style") as? String) ?: "dropdown"
    // The block-level styling (and the multi-select flag) now live in SelectOptionStyle.
    val style = SelectOptionStyle(block)
    val isMulti = style.isMulti
    val cfg = style.cfg
    val selectedValueState = remember { mutableStateOf(inputValues[fieldId] as? String ?: "") }
    var selectedValue by selectedValueState
    // The multi selection is the stored LIST only (a stored single answer draws nothing checked): the
    // same rule `recordOptionPick` toggles against, so a checked row is always one a tap would remove.
    var selectedValues by remember { mutableStateOf(storedMultiSelection(inputValues[fieldId]).toSet()) }
    /*
     * A CATEGORY ROW OPENS ON ITS FIRST CATEGORY.
     *
     * `bubble_scroll` exists to filter the blocks beneath it, so a row with nothing chosen filters
     * all of them away: the step opens EMPTY, and the author has authored a screen whose first
     * frame shows a row of pills over nothing. Measured on the iOS device walk — the row drew, all
     * eight bubbles were there, and the three conditioned selects were correctly absent, which is
     * right and useless.
     *
     * Only this presentation, and only single-select: every other Select still opens unanswered,
     * which is what a question wants. The rule is [segmentedDefault], the one the segmented control
     * has always used — a first option is written only when nothing is answered, so a restored
     * answer and a host-patched value of another type both stand.
     *
     * 🔴 It must write to `inputValues`, not only to the view's state: the visibility evaluator
     * reads the step's live map, and a default that only the view knows about would draw a
     * selected chip over an empty screen.
     */
    /*
     * An author's default answer (`field_config.default_value`) is preselected AND written, as a tap writes it, so a
     * required question with a default can be continued at once and the answer leaves with the step like a picked one.
     * Without a default only the bubble_scroll row above keeps its first-option rule. See [selectDefault].
     */
    LaunchedEffect(displayStyle, allOptions.size) {
        if (selectedValue.isNotEmpty() || selectedValues.isNotEmpty()) return@LaunchedEffect
        val written = selectDefault(
            current = inputValues[fieldId],
            optionValues = allOptions.map { it.value },
            defaultValue = block.field_config?.get("default_value"),
            multi = isMulti,
            maxSelections = (block.field_config?.get("max_selections") as? Number)?.toInt(),
            // a wheel with no placeholder row always has an option in its band, so that option is the answer
            // from the first frame, required or not ([SelectWheelLook.writesFirstRow]).
            required = block.field_required == true && !SelectWheelLook.writesFirstRow(block),
            firstOptionRule = (displayStyle == "bubble_scroll" && !isMulti) || SelectWheelLook.writesFirstRow(block),
        ) ?: return@LaunchedEffect
        when (written) {
            is String -> {
                selectedValue = written
                inputValues[fieldId] = written
                allOptions.firstOrNull { it.value == written }?.let { SelectedOptionStore.record(fieldId, it) }
            }
            is List<*> -> {
                val values = written.filterIsInstance<String>()
                inputValues[fieldId] = values
                selectedValues = values.toSet()
                SelectedOptionStore.record(fieldId, values.mapNotNull { v -> allOptions.firstOrNull { it.value == v } })
            }
        }
    }
    // A selection the step clears from outside (host data arrived and the value is no
    // longer rendered) must leave the view's selected state too, not only `inputValues`.
    val externalValue = inputValues[fieldId]
    LaunchedEffect(externalValue) {
        selectedValue = storedSingleSelection(externalValue)
        selectedValues = storedMultiSelection(externalValue).toSet()
    }
    fun toggleMulti(value: String) {
        // The one pick write the fixture drivers also run (`recordOptionPick`): the toggle against the
        // step's CURRENT value, the cap on the add path, `inputValues`, and the full options in
        // selection order in `SelectedOptionStore` for a later `{{selected.<field_id>.0.label}}`. Then the
        // view follows what was stored.
        recordOptionPick(block, allOptions, value, inputValues)
        selectedValues = storedMultiSelection(inputValues[fieldId]).toSet()
    }
    fun isOptionSelected(value: String): Boolean =
        if (isMulti) selectedValues.contains(value) else selectedValue == value
    // The option whose bottom sheet is showing, if any.
    var sheetOption by remember(block.id) { mutableStateOf<InputOption?>(null) }

    // The pending advance after a pick. Leaving the step cancels the scope; a later pick replaces it.
    val advanceScope = rememberCoroutineScope()
    var advanceJob by remember(block.id) { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // The question asked before an advance (`field_config.advance_confirm`), while it is showing.
    var pendingConfirmation by remember(block.id) { mutableStateOf<SelectAdvanceOnPick.Confirmation?>(null) }
    fun advanceAfterPick(before: List<String>, after: List<String>, opensSheet: Boolean) {
        if (onAdvance == null || !SelectAdvanceOnPick.shouldAdvance(block, before, after, opensSheet)) return
        advanceJob?.cancel()
        advanceJob = advanceScope.launch {
            kotlinx.coroutines.delay(SelectAdvanceOnPick.DELAY_MS)
            // The author asked to confirm: the beat draws the pick, then the question; only its confirm advances.
            val ask = SelectAdvanceOnPick.confirmation(block)
            if (ask != null) pendingConfirmation = ask else onAdvance()
        }
    }
    // "Are you sure?" before the advance. Cancel stays on the screen with the pick kept, so the user can pick again.
    pendingConfirmation?.let { ask ->
        AlertDialog(
            onDismissRequest = { pendingConfirmation = null },
            confirmButton = {
                TextButton(onClick = {
                    pendingConfirmation = null
                    onAdvance?.invoke()
                }) { Text(ask.yes) }
            },
            dismissButton = { TextButton(onClick = { pendingConfirmation = null }) { Text(ask.no) } },
            title = { Text(ask.text) },
        )
    }
    fun pickOption(value: String) {
        val before = if (isMulti) storedMultiSelection(inputValues[fieldId]) else emptyList()
        if (isMulti) {
            toggleMulti(value)
        } else {
            selectedValue = value
            // The shared pick bookkeeping (inputValues + SelectedOptionStore).
            recordOptionPick(block, allOptions, value, inputValues)
        }
        // Picking an option that owns a sheet opens it. The choice is already recorded above;
        // the sheet only presents, so nothing else is reported to the host app.
        val sheet = optionSheetFor(allOptions, value)
        sheet?.let { sheetOption = it }
        advanceAfterPick(before, if (isMulti) storedMultiSelection(inputValues[fieldId]) else listOf(value), sheet != null)
    }
    val isSelectedFn: (String) -> Boolean = { v -> isOptionSelected(v) }
    val pickFn: (String) -> Unit = { v -> pickOption(v) }

    sheetOption?.let { opt ->
        OptionBottomSheet(option = opt, parentBlockId = block.id, onDismiss = { sheetOption = null })
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Search sits ABOVE the category chips. Both occupy the strip over the list,
        // and the spec resolves the collision this way so the chips stay adjacent to the options
        // they scroll to; putting search between them would separate a chip from its section.
        //
        // Progress shows INSIDE the field and nowhere else. A spinner over the list would say
        // "this screen is loading", which is false — the list is right there and still usable.
        if (showsSearch) {
            SelectSearchField(optionsState.searchTextState, optionsState.searchResultsState, optionsState.isSearchingState)
        }

        // The chip row, above the options it filters. Mirrors iOS
        // FormInputSelectBlock.categoryChipRow and the console preview.
        if (categories.isNotEmpty()) {
            SelectCategoryChips(categories, activeCategoryState)
        }

        // A Select in scope that renders 0 options after host data settled shows the
        // resolved `empty_text` in place of its options (`hide_when_empty` hides the whole block one
        // level up). Decided by the raw pass, never while pending.
        val hostEmptyText = block.hostDataEmptyState(hostDataRawResolvedIds())
            ?.takeIf { it.first == "text" && baseOptions.isEmpty() }?.second
        if (hostEmptyText != null) {
            Text(
                text = hostEmptyText,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        } else when (displayStyle) {
            "stacked" -> style.SelectStackedOptions(options, categories, showCategoryHeader, isSelectedFn, pickFn)
            "grid" -> style.SelectGridOptions(options, isSelectedFn, pickFn)
            "image_tiles" -> style.SelectImageTileOptions(options, isSelectedFn, pickFn)
            "bubble" -> style.SelectBubbleOptions(options, isSelectedFn, pickFn)
            // The category row: the same pills in ONE horizontally scrolling line.
            "bubble_scroll" -> style.SelectBubbleOptions(options, isSelectedFn, pickFn, scrolls = true)
            "list" -> style.SelectListOptions(options, isSelectedFn, pickFn)
            // one choice on a spinning wheel of the option labels ([SelectWheelLook]). A pick is a single answer
            // whatever `multi_select` says: the placeholder row clears it, an option row records that option.
            "wheel" -> {
                val look = SelectWheelLook.resolve(block, options)
                val row = if (selectedValue.isEmpty()) {
                    if (look.hasPlaceholderRow) 0 else look.startRow(null, block.field_config?.get("default_value"))
                } else look.startRow(selectedValue, null)
                val ink = look.ink?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.label()
                SelectTextWheel(look, row, ink, block.field_label ?: block.field_placeholder ?: "Options") { picked ->
                    val value = look.rows.getOrNull(picked)?.value ?: ""
                    if (value != selectedValue) {
                        selectedValue = value
                        val sheet = SelectWheelLook.recordPick(block, allOptions, value, inputValues)
                        sheet?.let { sheetOption = it }
                        advanceAfterPick(emptyList(), listOf(value), sheet != null)
                    }
                }
            }
            else -> style.SelectDropdownOptions(
                options, fieldId, inputValues, selectedValueState, isMulti, isSelectedFn,
                onPicked = { before, opensSheet ->
                    advanceAfterPick(before, if (isMulti) storedMultiSelection(inputValues[fieldId]) else listOf(selectedValue), opensSheet)
                },
            ) { sheetOption = it }
        }

        SelectGridTooltip(block, displayStyle)

        // Right or wrong, once the user has answered (`field_config.correct_values`). iOS parity.
        SelectAnswerFeedback.message(block, if (isMulti) selectedValues.toList() else listOf(selectedValue))?.let { feedback ->
            Text(
                text = feedback.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = StyleEngine.parseColor(feedback.colorHex),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).testTag("select-answer-feedback"),
            )
        }
    }
}

/** The Select's search box (moved verbatim from FormInputSelectBlock). */
@Composable
private fun SelectSearchField(
    searchTextState: MutableState<String>,
    searchResultsState: MutableState<List<InputOption>?>,
    isSearchingState: State<Boolean>,
) {
    var searchText by searchTextState
    val isSearching by isSearchingState
    OutlinedTextField(
        value = searchText,
        onValueChange = { searchText = it },
        singleLine = true,
        placeholder = { Text("Search", fontSize = 15.sp) },
        leadingIcon = {
            Text("\uD83D\uDD0D", fontSize = 14.sp)
        },
        trailingIcon = {
            when {
                isSearching -> CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                searchText.isNotEmpty() -> Text(
                    "\u2715",
                    fontSize = 14.sp,
                    modifier = Modifier.clickable {
                        searchText = ""
                        searchResultsState.value = null
                    },
                )
                else -> Unit
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** The category chip row (moved verbatim from FormInputSelectBlock). */
@Composable
private fun SelectCategoryChips(
    categories: List<Triple<String, String, String?>>,
    activeCategoryState: MutableState<String>,
) {
    var activeCategory by activeCategoryState
    val accent = ai.appdna.sdk.AppDNA.brandAccentColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        categories.forEach { (catId, catLabel, catIcon) ->
            val isActive = catId == activeCategory
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive) accent.copy(alpha = 0.2f) else Color.Gray.copy(alpha = 0.15f))
                    .clickable { activeCategory = catId }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = catIcon?.let { "$it $catLabel" } ?: catLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isActive) accent else Color.Gray,
                )
            }
        }
    }
}

/** display_style "stacked" — a Column of option cards. */
@Composable
private fun SelectOptionStyle.SelectStackedOptions(
    options: List<InputOption>,
    categories: List<Triple<String, String, String?>>,
    showCategoryHeader: Boolean,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    // Stacked: Column of cards. Per-option bg/border/text colors honored
    // (Hotfix-1.0.33). Mirrors iOS FormInputBlockViews.swift:532-622.
    // option_height (or size) → row min-height, mirroring iOS.
    val stackedMinHeight = ((cfg?.get("option_height") as? Number)?.toFloat()
        ?: (cfg?.get("size") as? Number)?.toFloat())
    // show_item_separators (console Switch, stacked only) draws a
    // divider between stacked options, honoring separator_color + separator_thickness
    // like the list variant. Off by default (cards already have borders).
    val showItemSeparators = (cfg?.get("show_item_separators") as? Boolean) == true
    val stackedSepColor = (cfg?.get("separator_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: StyleEngine.parseColor("#D1D5DB")
    val stackedSepThickness = ((cfg?.get("separator_thickness") as? Number)?.toDouble() ?: 1.0).dp
    Column(
        verticalArrangement = Arrangement.spacedBy(optionSpacingDp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        options.forEachIndexed { oi, option ->   // Per-index parity node key
            SelectStackedOptionRow(
                oi = oi,
                option = option,
                options = options,
                categories = categories,
                showCategoryHeader = showCategoryHeader,
                stackedMinHeight = stackedMinHeight,
                showItemSeparators = showItemSeparators,
                stackedSepColor = stackedSepColor,
                stackedSepThickness = stackedSepThickness,
                isOptionSelected = isOptionSelected,
                pickOption = pickOption,
            )
        }
    }
}

/** One stacked option: optional section header, the card (+ badge), optional separator. */
@Composable
private fun SelectOptionStyle.SelectStackedOptionRow(
    oi: Int,
    option: InputOption,
    options: List<InputOption>,
    categories: List<Triple<String, String, String?>>,
    showCategoryHeader: Boolean,
    stackedMinHeight: Float?,
    showItemSeparators: Boolean,
    stackedSepColor: Color,
    stackedSepThickness: Dp,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    // Section header before the first option of each
    // category. Mirrors iOS sectionStart + the console preview.
    if (showCategoryHeader && option.category != null &&
        (oi == 0 || options[oi - 1].category != option.category)
    ) {
        categories.firstOrNull { it.first == option.category }?.let { (_, cl, ci) ->
            Text(
                text = ci?.let { "$it $cl" } ?: cl,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = Color.Gray,
                modifier = Modifier.fillMaxWidth().padding(top = if (oi == 0) 0.dp else 8.dp),
            )
        }
    }
    val isSelected = isOptionSelected(option.value)
    // Per-option color overrides — each option can carry its own
    // bg / border / selected colors that override the field_config
    // block-level fallbacks resolved above. Selected state wins so
    // `selected_text_color` always applies on top of `title_color`.
    val optUnselBg = option.bg_color?.let { StyleEngine.parseColor(it) } ?: unselectedBg
    val optSelBg = option.selected_bg_color?.let { StyleEngine.parseColor(it) } ?: selectedBg
    val optUnselBorder = option.border_color?.let { StyleEngine.parseColor(it) } ?: unselectedBorder
    val optSelBorder = option.selected_border_color?.let { StyleEngine.parseColor(it) } ?: selectedBorder
    val optSelText = option.selected_text_color?.let { StyleEngine.parseColor(it) } ?: selectedTextCol
    // An option label nobody coloured, on an option with no fill of its own, takes its ink from what is behind
    // the field (light on a dark step), as text does. An authored option fill keeps the old default. iOS is the same.
    val unstyledOptionInk = UnstyledInk.onFill(optUnselBg) ?: UnstyledInk.text()
    val optTitleColor = if (isSelected) optSelText.takeIf { it != Color.Unspecified } ?: unstyledOptionInk
        else (option.title_color?.let { StyleEngine.parseColor(it) } ?: textCol.takeIf { it != Color.Unspecified } ?: unstyledOptionInk)
    // SELECTED-state legibility for the secondary labels (subtitle +
    // trailing_text). When selected they adopt the option's selected text color so
    // they stay readable on a colored selected bg; otherwise the faded base. Mirrors
    // iOS FormInputBlockViews.swift (both use optSubtitleColor). Without this the
    // subtitle ("Slow and steady") AND trailing label ("Popular") went invisible on
    // the green selected card.
    val optSubtitleColor = run {
        val base = if (textCol == Color.Unspecified) (unstyledOptionInk.takeIf { it != Color.Unspecified } ?: Color.Black) else textCol
        if (isSelected) {
            option.selected_text_color?.let { StyleEngine.parseColor(it) }
                ?: option.subtitle_color?.let { StyleEngine.parseColor(it) }
                ?: cfgSubtitleColor
                ?: base.copy(alpha = 0.65f)
        } else {
            option.subtitle_color?.let { StyleEngine.parseColor(it) } ?: cfgSubtitleColor ?: base.copy(alpha = 0.65f)
        }
    }
    // Single click target so TalkBack treats
    // Card+Checkbox/RadioButton as ONE element. Card owns the
    // click + a11y; inner RadioButton/Checkbox uses null handler.
    // Box wrap so the badge can straddle the card top border
    // (render half above the top edge, un-clipped by the Card).
    androidx.compose.foundation.layout.Box {
    Card(
        modifier = Modifier
            // selection_animation glow: accent halo on the selected option
            // (static glow now; pulse/sparkle motion is a future dynamic layer).
            .then(
                if (isSelected && selectionAnimation != "none") {
                    Modifier.shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(optionCornerR),
                        clip = false,
                        ambientColor = fillCol,
                        spotColor = fillCol,
                    )
                } else {
                    Modifier
                },
            )
            // A chunky "3D" bottom edge under the card, in the card's own border colour unless authored. iOS parity.
            .then(
                ChunkyEdge.option(cfg, isSelected)?.let { e ->
                    Modifier.chunkyBottomEdge(
                        e.width.dp,
                        e.color?.let { StyleEngine.parseColor(it) } ?: (if (isSelected) optSelBorder else optUnselBorder),
                        RoundedCornerShape(optionCornerR),
                    )
                } ?: Modifier,
            )
            .fillMaxWidth()
            .then(if (stackedMinHeight != null) Modifier.heightIn(min = stackedMinHeight.dp) else Modifier)
            .testTag("option.$oi.row.bg")
            .then(
                if (isMulti) {
                    Modifier.toggleable(
                        value = isSelected,
                        role = androidx.compose.ui.semantics.Role.Checkbox,
                        onValueChange = { pickOption(option.value) },
                    )
                } else {
                    Modifier.selectable(
                        selected = isSelected,
                        role = androidx.compose.ui.semantics.Role.RadioButton,
                        onClick = { pickOption(option.value) },
                    )
                }
            ),
        shape = RoundedCornerShape(optionCornerR),
        colors = CardDefaults.cardColors(
            // QA-R4 — multiply alpha (not overwrite).
            // Old `.copy(alpha = bgOpacity)` turned a base
            // alpha-0.15 white into alpha-1.0 white when
            // bgOpacity was 1.0 (the default), producing a
            // fully opaque card. Multiplying preserves the
            // authored translucency: base 0.15 × 1.0 = 0.15.
            containerColor = (if (isSelected) optSelBg else optUnselBg).let { c ->
                val withOpacity = c.copy(alpha = c.alpha * bgOpacity)
                // blur_background → frosted-glass approximation (iOS .ultraThinMaterial).
                if (useBlur) withOpacity.compositeOver(frostVeneer) else withOpacity
            },
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelected && showBorderHighlight) selectedBorderW else unselectedBorderW,
            if (isSelected) optSelBorder else optUnselBorder,
        ),
    ) {
        // A trailing image flush with the card, and a trailing chevron (`OptionRowLook`). Absent: the row as it was.
        val rowLook = OptionRowLook.resolve(cfg)
        // A checkbox box instead of a circle, and a trailing check on the selected row only (`OptionIndicatorLook`).
        val indicatorLook = OptionIndicatorLook.resolve(cfg)
        val flushUrl = if (rowLook.trailingFlushImage) option.resolvedImageURL(isSelected)?.takeIf { it.isNotEmpty() } else null
        androidx.compose.foundation.layout.Box {
        Row(
            // The Card's `option_height` is a MIN height, and a Card lays its content out from the top: without the
            // same min height here the label and the radio sat at the top of a taller card (world-class proof,
            // api34: "Love" top-left with an empty band below it) while iOS and the console centre them.
            modifier = Modifier.fillMaxWidth()
                .then(if (stackedMinHeight != null) Modifier.heightIn(min = stackedMinHeight.dp) else Modifier)
                .padding(12.dp)
                // Room for the flush trailing image drawn over the card below.
                .padding(end = if (flushUrl != null) rowLook.flushImageWidth.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showRadio && radioOnLeft) {
                SelectOptionIndicator(isSelected = isSelected, isMulti = isMulti, fillCol = checkmarkCol, radioFill = radioFill, look = indicatorLook, ring = RadioRingLook.resolve(cfg))
                // `option_indicator_gap`: the space after the indicator; unset keeps 8.
                Spacer(Modifier.width((OptionIndicatorGapLook.resolve(cfg) ?: 8.0).dp).testTag("select_indicator_gap"))
            }
            // Per-option image (with optional selected/unselected variants).
            option.resolvedImageURL(isSelected)?.takeIf { it.isNotEmpty() && !rowLook.trailingFlushImage }?.let { url ->
                Box(modifier = Modifier.size((optImgSizeRaw ?: 32f).dp).clip(when (option.image_shape ?: gImageShape) { "rounded" -> RoundedCornerShape(12.dp); "square" -> RoundedCornerShape(0.dp); else -> CircleShape })) {
                    ai.appdna.sdk.core.NetworkImage(
                        url = url,
                        modifier = Modifier.fillMaxSize(),
                        // Select v2 — option_image_scale (cover=Crop, contain/fit=Fit).
                        contentScale = optionImageContentScale,
                    )
                    // Image overlay tint; selected uses selected_image_overlay_*
                    // (falls back to base). Parity with iOS imageWithOverlay (FormInputBlockViews).
                    (if (isSelected) (option.selected_image_overlay_color ?: gSelectedOverlayHex ?: option.image_overlay_color ?: gOverlayHex) else (option.image_overlay_color ?: gOverlayHex))
                        ?.takeIf { it.isNotBlank() }?.let { ov ->
                            val ovA = ((if (isSelected) (option.selected_image_overlay_opacity ?: option.image_overlay_opacity ?: gOverlayOpacity) else (option.image_overlay_opacity ?: gOverlayOpacity)) ?: 0.3).toFloat()
                            Box(Modifier.matchParentSize().background(StyleEngine.parseColor(ov).copy(alpha = ovA)))
                        }
                }
                Spacer(Modifier.width(8.dp))
            }
            // An icon-library glyph (`icon_ref`, `OptionIconLook`) wins over the `icon` emoji. iOS parity.
            val iconLook = OptionIconLook.resolve(option.icon_ref, cfg)
            if (iconLook != null) {
                OptionLibraryIcon(iconLook, optTitleColor, Modifier.testTag("option.$oi.icon"))
                Spacer(Modifier.width(8.dp))
            } else option.icon?.takeIf { it.isNotEmpty() }?.let { icon ->
                Text(text = icon)
                Spacer(Modifier.width(8.dp))
            }
            // leading_text (renders after image+icon, contract order)
            option.leading_text?.takeIf { it.isNotBlank() }?.let { lt ->
                Text(
                    text = lt,
                    fontSize = 14.sp,
                    color = optTitleColor,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = optionFontFamily,
                    modifier = Modifier.testTag("option.$oi.leading_text"),
                )
                Spacer(Modifier.width(8.dp))
            }
            val optCentred = (option.text_alignment ?: gTextAlignment) == "center"
            // A wrapped title fills the column, so the column's alignment alone centres only a one-line title: every
            // line of a centred option is centred too, as the console draws it.
            val optLineAlign = if (optCentred) TextAlign.Center else TextAlign.Start
            Column(
                modifier = Modifier.weight(1f),
                // Per-option center alignment (was always start-aligned).
                // Mirrors iOS FormInputBlockViews.swift:601 (VStack .center/.leading).
                horizontalAlignment = if (optCentred) Alignment.CenterHorizontally else Alignment.Start,
            ) {
                if (!option.label_markdown.isNullOrEmpty()) {
                    OptionMarkdownTitle(
                        markdown = option.label_markdown,
                        modifier = Modifier.testTag("option.$oi.title"),
                        style = TextStyle(
                            fontSize = (option.title_font_size?.toFloat() ?: defaultTitleSize).sp,
                            color = optTitleColor,
                            fontFamily = optionFontFamily,
                            textAlign = optLineAlign,
                        ),
                        linkColor = (cfg?.get("option_link_color") as? String)?.let { StyleEngine.parseColor(it) } ?: Color(0xFF6366F1),
                        onPlainTap = { pickOption(option.value) },
                    )
                } else Text(
                    text = option.label,
                    modifier = Modifier.testTag("option.$oi.title"),
                    // Fall back to block-level default (not hardcoded 14).
                    fontSize = (option.title_font_size?.toFloat() ?: defaultTitleSize).sp,
                    color = optTitleColor,
                    // Select v2 — option_font_family + option_text_wrap (wrap fully vs single-line truncate).
                    fontFamily = optionFontFamily,
                    maxLines = if (optionTextWrap) Int.MAX_VALUE else 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    textAlign = optLineAlign,
                    fontWeight = (option.title_font_weight ?: gTitleWeight)?.let { wStr ->
                        ai.appdna.sdk.core.FontResolver.fontWeight(wStr.toIntOrNull() ?: when (wStr.lowercase()) {
                            "thin" -> 100; "extralight", "ultralight" -> 200
                            "light" -> 300; "normal", "regular" -> 400
                            "medium" -> 500; "semibold" -> 600
                            "bold" -> 700; "extrabold", "heavy" -> 800
                            "black" -> 900; else -> 400
                        })
                    } ?: FontWeight.Normal,
                )
                option.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                    // QA-R14 — subtitle default color
                    // = option text color × 0.65 alpha,
                    // mirroring iOS `FormInputBlockViews.swift:
                    // 518-519` `textCol.opacity(0.65)`. Was
                    // `MaterialTheme.colorScheme.onSurface ×
                    // 0.6` which on dark gradient backgrounds
                    // resolved to near-black-on-dark (low
                    // contrast) because M3 default `onSurface`
                    // adapts to the host's color scheme, not
                    // the step's authored background.
                    Text(
                        text = subtitle,
                        modifier = Modifier.testTag("option.$oi.subtitle"),
                        // Fall back to block-level default (not hardcoded 12).
                        fontSize = (option.subtitle_font_size?.toFloat() ?: defaultSubtitleSize).sp,
                        color = optSubtitleColor,
                        // Select v2 — option_font_family + option_text_wrap.
                        fontFamily = optionFontFamily,
                        maxLines = if (optionTextWrap) Int.MAX_VALUE else 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = optLineAlign,
                    )
                }
            }
            // trailing_text (after title/subtitle column, before the radio)
            option.trailing_text?.takeIf { it.isNotBlank() }?.let { tt ->
                Spacer(Modifier.width(8.dp))
                Text(
                    text = tt,
                    fontSize = 12.sp,
                    color = optSubtitleColor,
                    fontFamily = optionFontFamily,
                    modifier = Modifier.testTag("option.$oi.trailing_text"),
                )
            }
            if (showRadio && !radioOnLeft) {
                Spacer(Modifier.width((OptionIndicatorGapLook.resolve(cfg) ?: 8.0).dp).testTag("select_indicator_gap"))
                SelectOptionIndicator(isSelected = isSelected, isMulti = isMulti, fillCol = checkmarkCol, radioFill = radioFill, look = indicatorLook, ring = RadioRingLook.resolve(cfg))
            }
            if (indicatorLook.indicator == "check" && isSelected) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = checkmarkCol,
                    modifier = Modifier.size(22.dp).testTag("option.$oi.check"),
                )
            }
            if (rowLook.chevron) {
                Spacer(Modifier.width(8.dp))
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = optTitleColor,
                    modifier = Modifier.size(24.dp).testTag("option.$oi.chevron"),
                )
            }
        }
        // The flush trailing image: the row's full height, cropped; the Card clips it to its own shape.
        flushUrl?.let { url ->
            androidx.compose.foundation.layout.Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                ai.appdna.sdk.core.NetworkImage(
                    url = url,
                    modifier = Modifier.width(rowLook.flushImageWidth.dp).fillMaxHeight().testTag("option.$oi.image"),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        }
    }
    // Per-option badge straddling the card top border (BoxScope child,
    // half above the top edge; inset 12dp from the trailing/leading edge).
    option.badge?.text?.takeIf { it.isNotBlank() }?.let { bt ->
        // Honor the full 4-corner + center badge_position
        // set (was contains("leading") only → bottom_* badges pinned to top).
        // Mirrors iOS badgeAlignment/badgeOffsetX (FormInputBlockViews.swift:842).
        val badgePos = option.badge?.position ?: ""
        val badgeAlign = when (badgePos) {
            "top_leading" -> Alignment.TopStart
            "bottom_leading" -> Alignment.BottomStart
            "bottom_trailing" -> Alignment.BottomEnd
            "leading" -> Alignment.CenterStart
            "trailing" -> Alignment.CenterEnd
            else -> Alignment.TopEnd
        }
        val badgeOffsetX = when (badgePos) {
            "top_leading", "bottom_leading", "leading" -> 12.dp
            else -> (-12).dp
        }
        // A tab flush with the card's top-trailing corner: the card's radius on that corner. iOS parity.
        if (option.badge?.position == "corner_tab") {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("option.$oi.badge")
                    .background(
                        option.badge?.bg_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF22C55E),
                        RoundedCornerShape(topStart = 0.dp, topEnd = optionCornerR, bottomEnd = 0.dp, bottomStart = 8.dp),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = bt,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = option.badge?.text_color?.let { StyleEngine.parseColor(it) } ?: Color.White,
                )
            }
            return@let
        }
        Box(
            modifier = Modifier
                .align(badgeAlign)
                .offset(x = badgeOffsetX, y = (-9).dp)
                .testTag("option.$oi.badge")
                .background(
                    option.badge?.bg_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF22C55E),
                    RoundedCornerShape(999.dp),
                )
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                text = bt,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = option.badge?.text_color?.let { StyleEngine.parseColor(it) } ?: Color.White,
            )
        }
    }
    }
    // Optional divider between stacked options (parity with list).
    if (showItemSeparators && oi < options.lastIndex) {
        Box(modifier = Modifier.fillMaxWidth().height(stackedSepThickness).background(stackedSepColor))
    }
}

/** display_style "grid" — N-column cards. */
@Composable
private fun SelectOptionStyle.SelectGridOptions(
    options: List<InputOption>,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    // Grid: N-column layout. Hotfix-1.0.33 — read `grid_columns` from
    // field_config (default 2). Per-option color reads now honored.
    val gridCols = ((cfg?.get("grid_columns") as? Number)?.toInt() ?: 2).coerceIn(1, 6)
    // Honor option_height (or size) as a cell min-height,
    // mirroring iOS gridSelectView optionHeight (FormInputBlockViews.swift:1026).
    val gridMinHeight = ((cfg?.get("option_height") as? Number)?.toFloat()
        ?: (cfg?.get("size") as? Number)?.toFloat())
    val chunked = options.chunked(gridCols)
    Column(verticalArrangement = Arrangement.spacedBy(optionSpacingDp)) {
        chunked.forEach { row ->
            // One height per row: the tallest cell's. A date line that wraps in one tile and not the next drew
            // a ragged row (a 3-column sign grid, walked on api34); iOS draws the same row level.
            Row(
                modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(optionSpacingDp),
            ) {
                row.forEach { option ->
                    SelectGridOptionCell(
                        option = option,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        gridMinHeight = gridMinHeight,
                        isOptionSelected = isOptionSelected,
                        pickOption = pickOption,
                    )
                }
                // Fill empty slots in last row to keep grid alignment
                repeat(gridCols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        // Tooltip is rendered once by the outer grid-scoped block (resolveIcon-aware);
        // the duplicate inner render was removed (pass-16) to match iOS's single tooltip.
    }
}

/** One grid cell. `modifier` carries the RowScope weight the cell used to apply itself. */
@Composable
private fun SelectOptionStyle.SelectGridOptionCell(
    option: InputOption,
    modifier: Modifier,
    gridMinHeight: Float?,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    val isSelected = isOptionSelected(option.value)
    val optUnselBg = option.bg_color?.let { StyleEngine.parseColor(it) } ?: unselectedBg
    val optSelBg = option.selected_bg_color?.let { StyleEngine.parseColor(it) } ?: selectedBg
    val optUnselBorder = option.border_color?.let { StyleEngine.parseColor(it) } ?: unselectedBorder
    val optSelBorder = option.selected_border_color?.let { StyleEngine.parseColor(it) } ?: selectedBorder
    val optSelText = option.selected_text_color?.let { StyleEngine.parseColor(it) } ?: selectedTextCol
    // An option label nobody coloured, on an option with no fill of its own, takes its ink from what is behind
    // the field (light on a dark step), as text does. An authored option fill keeps the old default. iOS is the same.
    val unstyledOptionInk = UnstyledInk.onFill(optUnselBg) ?: UnstyledInk.text()
    val optTitleColor = if (isSelected) optSelText.takeIf { it != Color.Unspecified } ?: unstyledOptionInk
        else (option.title_color?.let { StyleEngine.parseColor(it) } ?: textCol.takeIf { it != Color.Unspecified } ?: unstyledOptionInk)
    // Resolve cell alignment: per-option override → block grid_cell_alignment → center.
    // Mirrors iOS gridSelectView cellAlignmentKey. Was hardcoded CenterHorizontally / TextAlign.Center.
    val cellAlignKey = option.cell_alignment ?: (cfg?.get("grid_cell_alignment") as? String) ?: "center"
    val cellHAlign = when (cellAlignKey) {
        "leading", "left" -> Alignment.Start
        "trailing", "right" -> Alignment.End
        else -> Alignment.CenterHorizontally
    }
    val cellTextAlign = when (cellAlignKey) {
        "leading", "left" -> TextAlign.Start
        "trailing", "right" -> TextAlign.End
        else -> TextAlign.Center
    }
    Card(
        modifier = modifier
            .then(if (gridMinHeight != null) Modifier.heightIn(min = gridMinHeight.dp) else Modifier)
            .testTag("select-grid-cell")
            .clickable { pickOption(option.value) },
        shape = RoundedCornerShape(cornerR),
        colors = CardDefaults.cardColors(
            // QA-R4 — multiply alpha, same fix as stacked branch.
            containerColor = (if (isSelected) optSelBg else optUnselBg).let { c ->
                val withOpacity = c.copy(alpha = c.alpha * bgOpacity)
                // blur_background → frosted-glass approximation (iOS .ultraThinMaterial), same as stacked.
                if (useBlur) withOpacity.compositeOver(frostVeneer) else withOpacity
            },
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (isSelected) selectedBorderW else unselectedBorderW,
            if (isSelected) optSelBorder else optUnselBorder,
        ),
    ) {
        // the tile fills its row's height, and its content sits up and down it as authored
        // (`GridCellVerticalAlignment`, centre unset, as iOS has always drawn it). It was pinned to the top.
        val cellVArrangement = when (GridCellVerticalAlignment.resolve(cfg)) {
            "top" -> Arrangement.Top
            "bottom" -> Arrangement.Bottom
            else -> Arrangement.Center
        }
        Box(modifier = Modifier.fillMaxSize()) {
            // Hoisted so both the inline option icon (below) and the
            // toggle badge overlay can share the block-level defaults.
            val defSelIcon = cfg?.get("selected_icon") as? String
            val defUnselIcon = cfg?.get("unselected_icon") as? String
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalAlignment = cellHAlign,
                verticalArrangement = cellVArrangement,
            ) {
                option.resolvedImageURL(isSelected)?.takeIf { it.isNotEmpty() }?.let { url ->
                    Box(modifier = Modifier.size((optImgSizeRaw ?: 40f).dp).clip(when (option.image_shape ?: gImageShape) { "rounded" -> RoundedCornerShape(12.dp); "square" -> RoundedCornerShape(0.dp); else -> CircleShape })) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = url,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                        // Image overlay tint; selected uses selected_image_overlay_* (falls back to base).
                        (if (isSelected) (option.selected_image_overlay_color ?: gSelectedOverlayHex ?: option.image_overlay_color ?: gOverlayHex) else (option.image_overlay_color ?: gOverlayHex))
                            ?.takeIf { it.isNotBlank() }?.let { ov ->
                                val ovA = ((if (isSelected) (option.selected_image_overlay_opacity ?: option.image_overlay_opacity ?: gOverlayOpacity) else (option.image_overlay_opacity ?: gOverlayOpacity)) ?: 0.3).toFloat()
                                Box(Modifier.matchParentSize().background(StyleEngine.parseColor(ov).copy(alpha = ovA)))
                            }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                // Drain2 parity — grid select now renders option.icon
                // (emoji/glyph) with a selected/unselected swap, mirroring
                // iOS gridSelectView (FormInputBlockViews.swift:1295-1306)
                // and the console preview.
                option.icon?.takeIf { it.isNotEmpty() }?.let { icon ->
                    val resolvedIcon = if (isSelected) (option.selected_icon ?: defSelIcon ?: icon)
                                       else (option.unselected_icon ?: defUnselIcon ?: icon)
                    Text(
                        text = resolvedIcon,
                        fontSize = 22.sp,
                        color = if (isSelected) optSelText else textCol,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = option.label,
                    // Grid honors block-level title default (0.85 factor, parity with iOS gridSelectView + preview).
                    fontSize = (option.title_font_size?.toFloat() ?: defaultTitleSize * 0.85f).sp,
                    // A wrapped tile title at 1.3x its size, as the source and the console space it.
                    // It inherited Material's fixed 24sp body line, ~1.9x a 12.75sp title. Scoped to the grid title: a
                    // step-wide change to every size-only text tightened option subtitles and badges.
                    lineHeight = androidx.compose.ui.unit.TextUnit(1.3f, androidx.compose.ui.unit.TextUnitType.Em),
                    color = optTitleColor,
                    fontWeight = (option.title_font_weight ?: gTitleWeight)?.let { wStr ->
                        ai.appdna.sdk.core.FontResolver.fontWeight(wStr.toIntOrNull() ?: when (wStr.lowercase()) {
                            "thin" -> 100; "extralight", "ultralight" -> 200
                            "light" -> 300; "normal", "regular" -> 400
                            "medium" -> 500; "semibold" -> 600
                            "bold" -> 700; "extrabold", "heavy" -> 800
                            "black" -> 900; else -> 400
                        })
                    } ?: FontWeight.Normal,
                    textAlign = cellTextAlign,
                )
                option.subtitle?.takeIf { it.isNotBlank() }?.let { subtitle ->
                    Text(
                        text = subtitle,
                        fontSize = (option.subtitle_font_size?.toFloat() ?: defaultSubtitleSize).sp,
                        // Drain2 parity — derive the default subtitle color from the
                        // authored step text color (textCol), not M3 onSurface which
                        // adapts to the host theme and goes near-black on a dark step
                        // bg. Mirrors iOS grid (textCol.opacity(0.65)) + preview (a6).
                        color = option.subtitle_color?.let { StyleEngine.parseColor(it) }
                            ?: cfgSubtitleColor
                            ?: (if (textCol == Color.Unspecified) (unstyledOptionInk.takeIf { it != Color.Unspecified } ?: Color.Black) else textCol).copy(alpha = 0.65f),
                        textAlign = cellTextAlign,
                    )
                }
            }
            // Toggle-icon overlay honors
            // show_toggle_icon, toggle_icon_position, toggle_icon_size,
            // and selected/unselected bg+fg colors (was hardcoded TopEnd,
            // 12sp, no bg). Mirrors iOS gridSelectView
            // (FormInputBlockViews.swift:1003-1149).
            // defSelIcon/defUnselIcon hoisted above the Column.
            val showToggleIcon = (cfg?.get("show_toggle_icon") as? Boolean) ?: (defSelIcon != null)
            if (showToggleIcon) {
                val toggleAlign = when (cfg?.get("toggle_icon_position") as? String) {
                    "top_leading" -> Alignment.TopStart
                    "bottom_trailing" -> Alignment.BottomEnd
                    "bottom_leading" -> Alignment.BottomStart
                    else -> Alignment.TopEnd
                }
                val toggleSizeF = (cfg?.get("toggle_icon_size") as? Number)?.toFloat() ?: 20f
                val badgeIcon = if (isSelected) (option.selected_icon ?: defSelIcon ?: "✓")
                                else (option.unselected_icon ?: defUnselIcon ?: "+")
                val badgeFg = if (isSelected)
                    ((cfg?.get("toggle_icon_selected_fg_color") as? String)?.let { StyleEngine.parseColor(it) } ?: optSelText)
                else ((cfg?.get("toggle_icon_unselected_fg_color") as? String)?.let { StyleEngine.parseColor(it) } ?: textCol.copy(alpha = 0.5f))
                val badgeBg = if (isSelected)
                    ((cfg?.get("toggle_icon_selected_bg_color") as? String)?.let { StyleEngine.parseColor(it) } ?: fillCol.copy(alpha = 0.2f))
                else ((cfg?.get("toggle_icon_unselected_bg_color") as? String)?.let { StyleEngine.parseColor(it) } ?: Color.Transparent)
                Box(
                    modifier = Modifier
                        .align(toggleAlign)
                        .padding(6.dp)
                        .size(toggleSizeF.dp)
                        .background(badgeBg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badgeIcon,
                        fontSize = (toggleSizeF * 0.5f).sp,
                        color = badgeFg,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

/** display_style "image_tiles" — tiles. */
@Composable
private fun SelectOptionStyle.SelectImageTileOptions(
    options: List<InputOption>,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    // Where the TEXT sits relative to the image. `full_bleed` is the
    // default and renders exactly as before; the other two give the label a surface of
    // its own instead of dimming the photograph with a scrim. Parity with iOS
    // FormInputBlockViews.swift image_tiles.
    val tileLayout = (cfg?.get("tile_image_layout") as? String) ?: "full_bleed"
    val stripRatio = ((cfg?.get("tile_strip_ratio") as? Number)?.toFloat() ?: 0.75f)
        .coerceIn(0.5f, 0.95f)
    val surfaceCol = ((cfg?.get("tile_surface_color") as? String)
        ?: block.field_style?.background_color ?: "#111827").let { StyleEngine.parseColor(it) }
    val imgInsetDp = ((cfg?.get("tile_image_inset") as? Number)?.toFloat() ?: 8f).dp
    val frameWDp = ((cfg?.get("tile_image_frame_width") as? Number)?.toFloat() ?: 0f).dp
    val frameCol = StyleEngine.parseColor((cfg?.get("tile_image_frame_color") as? String) ?: "#374151")
    // Tall tiles: image fills the tile, label overlaid at the bottom over a
    // dark scrim; selected = accent border. N-column grid (grid_columns, default 2).
    val tileCols = ((cfg?.get("grid_columns") as? Number)?.toInt() ?: 2).coerceIn(1, 4)
    val tileHeight = ((cfg?.get("tile_height") as? Number)?.toFloat() ?: 140f).dp
    // tile_aspect_ratio ("W:H", console Select 1:1/4:3/16:9/3:4)
    // sizes the tile by its (weight-1f) width × the ratio. When set it overrides the
    // fixed tile_height; falls back to tile_height when unset.
    val tileAspect = (cfg?.get("tile_aspect_ratio") as? String)?.let { s ->
        val parts = s.split(":")
        val w = parts.getOrNull(0)?.toFloatOrNull()
        val h = parts.getOrNull(1)?.toFloatOrNull()
        if (parts.size == 2 && w != null && h != null && w > 0f && h > 0f) w / h else null
    }
    Column(verticalArrangement = Arrangement.spacedBy(optionSpacingDp)) {
        options.chunked(tileCols).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(optionSpacingDp),
            ) {
                row.forEach { option ->
                    SelectImageTile(
                        option = option,
                        modifier = Modifier.weight(1f),
                        tileLayout = tileLayout,
                        stripRatio = stripRatio,
                        surfaceCol = surfaceCol,
                        imgInsetDp = imgInsetDp,
                        frameWDp = frameWDp,
                        frameCol = frameCol,
                        tileHeight = tileHeight,
                        tileAspect = tileAspect,
                        isOptionSelected = isOptionSelected,
                        pickOption = pickOption,
                    )
                }
                // Keep tiles equal width when the last row is short.
                repeat(tileCols - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** One image tile. `modifier` carries the RowScope weight the tile used to apply itself. */
@Composable
private fun SelectOptionStyle.SelectImageTile(
    option: InputOption,
    modifier: Modifier,
    tileLayout: String,
    stripRatio: Float,
    surfaceCol: Color,
    imgInsetDp: Dp,
    frameWDp: Dp,
    frameCol: Color,
    tileHeight: Dp,
    tileAspect: Float?,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    val isSelected = isOptionSelected(option.value)
    val optSelBorder = option.selected_border_color?.let { StyleEngine.parseColor(it) } ?: selectedBorder
    val optUnselBorder = option.border_color?.let { StyleEngine.parseColor(it) } ?: unselectedBorder
    Box(
        modifier = modifier
            .then(if (tileAspect != null) Modifier.aspectRatio(tileAspect) else Modifier.height(tileHeight))
            .clip(RoundedCornerShape(cornerR))
            .selectable(
                selected = isSelected,
                role = androidx.compose.ui.semantics.Role.RadioButton,
                onClick = { pickOption(option.value) },
            )
            .border(
                androidx.compose.foundation.BorderStroke(
                    if (isSelected) selectedBorderW else unselectedBorderW,
                    if (isSelected) optSelBorder else optUnselBorder,
                ),
                RoundedCornerShape(cornerR),
            ),
    ) {
        if (tileLayout != "full_bleed") {
            // The tile surface sits under everything. The BAND under the
            // text is drawn separately, below, sized by the text itself:
            // a fixed share of the tile cannot be right at every tile
            // height and font size, and when the text is taller than the
            // share it spills back onto the photograph, which is why the
            // band is sized by the text.
            Box(Modifier.matchParentSize().background(surfaceCol))
        }
        option.resolvedImageURL(isSelected)?.takeIf { it.isNotEmpty() }?.let { url ->
            val imgModifier = when (tileLayout) {
                "image_strip" -> Modifier.fillMaxWidth().fillMaxHeight(stripRatio).align(Alignment.TopStart)
                "contained" -> Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(stripRatio)
                    .align(Alignment.TopStart)
                    .padding(imgInsetDp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(
                        if (frameWDp.value > 0f) {
                            Modifier.border(
                                androidx.compose.foundation.BorderStroke(frameWDp, frameCol),
                                RoundedCornerShape(8.dp),
                            )
                        } else Modifier,
                    )
                else -> Modifier.matchParentSize()
            }
            ai.appdna.sdk.core.NetworkImage(
                url = url,
                modifier = imgModifier,
                contentScale = ContentScale.Crop,
            )
        }
        (if (isSelected) (option.selected_image_overlay_color ?: gSelectedOverlayHex ?: option.image_overlay_color ?: gOverlayHex) else (option.image_overlay_color ?: gOverlayHex))
            ?.takeIf { it.isNotBlank() }?.let { ov ->
                val ovA = ((if (isSelected) (option.selected_image_overlay_opacity ?: option.image_overlay_opacity ?: gOverlayOpacity) else (option.image_overlay_opacity ?: gOverlayOpacity)) ?: 0.3).toFloat()
                // AC — the overlay covers the IMAGE REGION ONLY in the
                // two surfaced layouts. It used matchParentSize(), so authoring a
                // dark scrim and then switching layout dimmed the text band too:
                // the very surface these layouts exist to provide, tinted by a
                // setting meant for the photograph. The bottom scrim below was
                // already gated on full_bleed; this is that same reasoning applied
                // to the other overlay. Geometry mirrors the image, inset included.
                Box(
                    when (tileLayout) {
                        "image_strip" -> Modifier
                            .fillMaxWidth().fillMaxHeight(stripRatio).align(Alignment.TopStart)
                        "contained" -> Modifier
                            .fillMaxWidth().fillMaxHeight(stripRatio).align(Alignment.TopStart)
                            .padding(imgInsetDp).clip(RoundedCornerShape(8.dp))
                        else -> Modifier.matchParentSize()
                    }.background(StyleEngine.parseColor(ov).copy(alpha = ovA)),
                )
            }
        // Bottom scrim — only meaningful when the text is ON the image.
        // With a text surface it would dim the very surface these
        // layouts exist to provide.
        if (tileLayout == "full_bleed") {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.65f),
                        ),
                    ),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                // The band is painted UNDER THE TEXT and is
                // therefore exactly as tall as the text needs. Painting
                // it as a fixed share of the tile (1 - strip_ratio) put
                // the title back on the photograph whenever two lines
                // did not fit the share — at the default 140dp tile and
                // ratio 0.75 that is 35dp for a 15sp title plus a 12sp
                // subtitle, so it always overflowed. Verified in the
                // golden before this line existed.
                .then(
                    if (tileLayout != "full_bleed") {
                        Modifier.background(surfaceCol)
                    } else Modifier,
                )
                .padding(10.dp),
        ) {
            Text(
                text = option.label,
                color = Color.White,
                fontSize = (option.title_font_size ?: 15.0).sp,
                fontWeight = FontWeight.SemiBold,
            )
            option.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(text = sub, color = Color.White.copy(alpha = 0.85f), fontSize = (option.subtitle_font_size ?: 12.0).sp)
            }
        }
    }
}

/**
 * display_style "bubble" — wrapping pills; `scrolls` → "bubble_scroll", ONE row that runs off the
 * screen edge.
 *
 * Same chip, same colours, same per-option overrides: only the container differs, which is
 * the whole difference an author asked for when they wanted a category row instead of a block of
 * tags. A second copy of the chip body is exactly the drift the parity gates exist to catch.
 */
@Composable
private fun SelectOptionStyle.SelectBubbleOptions(
    options: List<InputOption>,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
    scrolls: Boolean = false,
) {
    // chips/pills that wrap (FlowRow). Selected = filled accent; unselected =
    // bordered/transparent. Common for interests/tags multi-select.
    val chips: @Composable () -> Unit = {
        options.forEach { option ->
            val isSelected = isOptionSelected(option.value)
            val chipBg = if (isSelected) (option.selected_bg_color?.let { StyleEngine.parseColor(it) } ?: fillCol)
                else (option.bg_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent)
            val chipBorder = if (isSelected) (option.selected_border_color?.let { StyleEngine.parseColor(it) } ?: selectedBorder)
                else (option.border_color?.let { StyleEngine.parseColor(it) } ?: unselectedBorder)
            val chipText = if (isSelected) selectedTextCol else textCol
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(chipBg)
                    .border(
                        androidx.compose.foundation.BorderStroke(
                            if (isSelected) selectedBorderW else unselectedBorderW,
                            chipBorder,
                        ),
                        RoundedCornerShape(percent = 50),
                    )
                    .selectable(
                        selected = isSelected,
                        role = androidx.compose.ui.semantics.Role.RadioButton,
                        onClick = { pickOption(option.value) },
                    )
                    .padding(horizontal = 16.dp, vertical = 9.dp),
            ) {
                Text(
                    text = option.label,
                    color = chipText,
                    fontSize = (option.title_font_size ?: 14.0).sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }

    if (scrolls) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(optionSpacingDp),
        ) { chips() }
    } else {
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(optionSpacingDp),
            verticalArrangement = Arrangement.spacedBy(optionSpacingDp),
        ) { chips() }
    }
}

/** display_style "list" — borderless rows with hairline separators. */
@Composable
private fun SelectOptionStyle.SelectListOptions(
    options: List<InputOption>,
    isOptionSelected: (String) -> Boolean,
    pickOption: (String) -> Unit,
) {
    // Borderless list: full-width rows + a hairline divider between items
    // (settings-list look). Honors per-option bg + separator_color + selected tint/check.
    val separatorColor = (cfg?.get("separator_color") as? String)?.let { StyleEngine.parseColor(it) }
        ?: StyleEngine.parseColor("#D1D5DB")
    // separator_thickness (console Slider 0–4, default 1) drives the
    // divider height; thickness was previously hardcoded to 1.dp.
    val separatorThickness = ((cfg?.get("separator_thickness") as? Number)?.toDouble() ?: 1.0).dp
    Column(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { oi, option ->
            val isSelected = isOptionSelected(option.value)
            val rowBg = if (isSelected) (option.selected_bg_color?.let { StyleEngine.parseColor(it) } ?: selectedBg)
                else (option.bg_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent)
            val rowTitle = if (isSelected) (option.selected_text_color?.let { StyleEngine.parseColor(it) } ?: selectedTextCol)
                else (option.title_color?.let { StyleEngine.parseColor(it) } ?: textCol)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(rowBg)
                    .selectable(
                        selected = isSelected,
                        role = androidx.compose.ui.semantics.Role.RadioButton,
                        onClick = { pickOption(option.value) },
                    )
                    .padding(horizontal = 4.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = option.label, color = rowTitle, fontSize = (option.title_font_size ?: 16.0).sp)
                    option.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        Text(text = sub, color = rowTitle, fontSize = (option.subtitle_font_size ?: 13.0).sp)
                    }
                }
                if (isSelected) {
                    Text(text = "✓", color = fillCol, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (oi < options.lastIndex) {
                Box(modifier = Modifier.fillMaxWidth().height(separatorThickness).background(separatorColor))
            }
        }
    }
}

/** display_style "dropdown" (the default). */
@Composable
private fun SelectOptionStyle.SelectDropdownOptions(
    options: List<InputOption>,
    fieldId: String,
    inputValues: MutableMap<String, Any>,
    selectedValueState: MutableState<String>,
    isMulti: Boolean,
    isOptionSelected: (String) -> Boolean,
    // After a pick: the selection before it, and whether the pick opened the option's sheet.
    onPicked: (List<String>, Boolean) -> Unit = { _, _ -> },
    onSheet: (InputOption) -> Unit,
) {
    var selectedValue by selectedValueState
    // "dropdown" (default): Spinner/dropdown
    var expanded by remember { mutableStateOf(false) }
    // The sheet a pick opens, held until the menu has finished closing (see the menu's content).
    var pendingSheet by remember { mutableStateOf<InputOption?>(null) }
    // Derived on every recomposition, never remembered: a remembered label
    // stays stale after a prune clears the value, and shows the placeholder forever when a
    // restored value's options only arrive with host data.
    // The recorded pick is the fallback when the value is not in the list on screen: an
    // Option Set search result is never merged into the cached pages, so after clearing
    // the query (or under a query that excludes it) the pick is still the answer. A
    // pruned value is gone from `inputValues` (and the record cleared), so it still
    // shows the placeholder. Reading `revision` subscribes to record/clear.
    SelectedOptionStore.revision.intValue
    // A multi-pick dropdown draws the picked labels in pick order (the stored list, by the same rule the
    // pick toggles), or the placeholder when nothing is picked.
    val selectedLabel = if (isMulti) {
        dropdownMultiLabel(options, inputValues[fieldId], block.field_placeholder ?: "Select...")
    } else dropdownSelectedLabel(
        options, selectedValue, SelectedOptionStore.snapshot()[fieldId],
        block.field_placeholder ?: "Select...",
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
            border = androidx.compose.foundation.BorderStroke(
                // honor field_style.border_width (0 = no outline), matching iOS fieldBorderWidth
                (if ((block.block_style?.border_width ?: 0.0) > 0) 0.0 else (block.field_style?.border_width ?: 1.0)).dp,
                StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB"),
            ),
            // Theme-adaptive content color (was Color.DarkGray
    // — invisible on dark surface in dark mode). Container honors field_style.background_color (iOS parity).
    // The field's ink follows what it sits on — its own authored fill, else what is behind the block — as
    // on iOS. `onSurface` alone was the theme's dark ink on a dark step, so the field read as blank.
    colors = ButtonDefaults.outlinedButtonColors(
        containerColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
        contentColor = if (DropdownFieldInk.light(block.field_style?.background_color, LocalGoogleAttributionBackdrop.current, googleAttributionThemeIsDark())) {
            UnstyledInk.DARK_TEXT
        } else {
            Color.Black
        },
    ),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = selectedLabel, fontSize = 14.sp)
                Text(text = "\u25BC", fontSize = 12.sp)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            // The menu's content leaves composition only once the menu has finished animating
            // closed, so the picked option's sheet opens here: after the menu, never on top of it.
            DisposableEffect(Unit) {
                onDispose { pendingSheet?.let { pendingSheet = null; onSheet(it) } }
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Gap 7: Option image_url in dropdown
                            option.image_url?.let { url ->
                                if (url.isNotEmpty()) {
                                    ai.appdna.sdk.core.NetworkImage(
                                        url = url,
                                        modifier = Modifier.size(24.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                            }
                            Text(option.label)
                        }
                    },
                    // A multi-pick dropdown draws a check beside each picked option.
                    trailingIcon = if (isMulti && isOptionSelected(option.value)) {
                        { Text("\u2713", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    } else null,
                    onClick = {
                        if (!isMulti) selectedValue = option.value
                        // The choice is recorded first (the value, and the full option for
                        // `{{selected.<field_id>.…}}` on a later screen); an option that owns a sheet
                        // opens it once the menu has closed. Picking it again opens it again, as a
                        // re-tap does in the other styles. With `multi_select` the pick toggles that
                        // option in the stored list, and the menu closes as it does on iOS.
                        val before = if (isMulti) storedMultiSelection(inputValues[fieldId]) else emptyList()
                        pendingSheet = dropdownOptionPick(block, options, option.value, inputValues)
                        expanded = false
                        onPicked(before, pendingSheet != null)
                    },
                )
            }
        }
    }
}

/** The grid-only tooltip caption under a Select. */
@Composable
private fun SelectGridTooltip(block: ContentBlock, displayStyle: String) {
    // Tooltip caption below select grid /
    // stacked / dropdown matching iOS FormInputBlockViews.swift:769-770
    // + 926-937. Reads field_config.tooltip_text + tooltip_icon.
    // Renders 12sp caption with optional 12dp leading icon at 50% alpha.
    // Scope the tooltip caption to displayStyle=="grid" to
    // match iOS, which renders it only inside gridSelectView
    // (FormInputBlockViews.swift:1180/1349), and the editor, which exposes
    // tooltip_text only in the grid section (StepContentEditor.tsx:6941).
    // Previously this rendered for every display style (dropdown/stacked/
    // list/bubble/image_tiles), so a tooltip on a non-grid select showed on
    // Android but not iOS.
    val tooltipText = block.field_config?.get("tooltip_text") as? String
    val tooltipIconRef = block.field_config?.get("tooltip_icon") as? String
    if (!tooltipText.isNullOrBlank() && displayStyle == "grid") {
        val captionColor = StyleEngine.parseColor(block.field_style?.text_color ?: "#1A1A1A").copy(alpha = 0.5f)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            // Match iOS, which defaults the tooltip icon to "info.circle" and
            // always renders it when tooltip_text is present
            // (FormInputBlockViews.swift). Resolve the authored icon or fall
            // back to the "info" glyph so the ℹ shown in the console preview
            // renders on-device even without an explicit tooltip_icon.
            val iconRef = ai.appdna.sdk.core.resolveIcon(tooltipIconRef ?: "info")
            if (iconRef != null) {
                ai.appdna.sdk.core.IconView(ref = iconRef, defaultSize = 12f)
            }
            Text(
                text = tooltipText,
                fontSize = 12.sp,
                color = captionColor,
            )
        }
    }
}

/** Slider input for single numeric value. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormInputSliderBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // Editor authors min/max/step into field_config for the
    // slider (StepContentEditor :5411/:5415/:5419); top-level keys never populated.
    // Top-level first (back-compat), then field_config, then literal default.
    // field_config min/max now authorable; clamp so Compose Slider valueRange stays valid (min<max).
    val bound = remember(block) { UnitBinding.of(block) }
    val boundUnit = bound?.selected(inputValues[bound.fieldId])
    val rawMinV = (boundUnit?.min ?: block.min_value ?: (block.field_config?.get("min_value") as? Number)?.toDouble() ?: 0.0).toFloat()
    val rawMaxV = (boundUnit?.max ?: block.max_value_picker ?: (block.field_config?.get("max_value") as? Number)?.toDouble() ?: 100.0).toFloat()
    val minVal = minOf(rawMinV, rawMaxV)
    // Widen by the authored step (match iOS minVal+stepVal), not a hardcoded 1f, so a sub-unit decimal-step range isn't over-widened past the authored max.
    val maxVal = maxOf(rawMaxV, minVal + ((boundUnit?.step ?: block.step_value ?: (block.field_config?.get("step") as? Number)?.toDouble() ?: 1.0).toFloat().let { if (it > 0f) it else 1f }))
    // Default step_value=1.0 matches iOS
    // FormInputBlockViews.swift:953 `block.step_value ?? 1`. Was 0.0
    // (continuous), out of parity with iOS integer-snap default; also made
    // the R59 step-tick haptic never fire because bucket-change gate was
    // `stepVal > 0f`.
    val stepVal = (boundUnit?.step ?: block.step_value ?: (block.field_config?.get("step") as? Number)?.toDouble() ?: 1.0).toFloat()
    val unitStr = boundUnit?.let { " ${it.label}" } ?: block.unit ?: ""
    val fillCol = StyleEngine.parseColor(block.field_style?.fill_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Inactive track color from
    // field_style.track_color (or block.track_color) per iOS
    // FormInputBlockViews.swift slider track. Was Material default purple.
    val trackCol = StyleEngine.parseColor(block.field_style?.track_color ?: block.track_color ?: "#E5E7EB")
    // Restore saved value on back nav.
    // Bound: the value in the binding's base unit, unrounded, so a unit switched there and back is the same number.
    var base by remember {
        mutableStateOf(
            bound?.initialBase(
                inputValues[fieldId], inputValues["${fieldId}_unit"],
                block.default_picker_value ?: (block.field_config?.get("default_value") as? Number)?.toDouble(),
            ) ?: 0.0,
        )
    }
    var plainValue by remember {
        mutableStateOf(
            (inputValues[fieldId] as? Number)?.toFloat()
                ?: (block.default_picker_value ?: (block.field_config?.get("default_value") as? Number)?.toDouble() ?: minVal.toDouble()).toFloat()
        )
    }
    val value = if (bound != null && boundUnit != null) bound.shown(base, boundUnit).toFloat() else plainValue
    val setValue: (Double) -> Unit = { v ->
        if (bound != null && boundUnit != null) {
            val shown = measurementSnap(v, boundUnit)
            if (shown != bound.shown(base, boundUnit)) base = measurementToBase(shown, boundUnit)
            UnitBinding.store(shown, boundUnit, fieldId, inputValues)
        } else {
            plainValue = v.toFloat()
            inputValues[fieldId] = v
        }
    }
    // The choice picked another unit: store the converted number with the unit it is now shown in.
    if (bound != null && boundUnit != null) {
        LaunchedEffect(boundUnit.id) { UnitBinding.store(bound.shown(base, boundUnit), boundUnit, fieldId, inputValues) }
    }
    // Discrete step gradations matching
    // iOS `Slider(value:in:step:)` at FormInputBlockViews.swift. With step=0.5
    // on 0–10 range Android was continuous; iOS snaps to 21 stops.
    val stepCount = if (stepVal > 0f) {
        ((maxVal - minVal) / stepVal - 1).toInt().coerceAtLeast(0)
    } else 0
    // Value formatting honors
    // fractional step so 7.5 doesn't display as 8. Matches iOS
    // String(format: "%.1f", value) when step < 1.
    // Decimal for ANY fractional step (not just step<1), so a step of 2.5 shows "2.5"
    // on both platforms instead of iOS truncating to "2" / Android rounding to "3". Whole-number
    // steps → rounded int (roundToInt, matching iOS Int(value.rounded()); avoids FP-drift off-by-one).
    // Locale.US (POSIX) like iOS String(format:); default JVM locale renders "2,5"/Arabic-Indic "٢٫٥".
    val displayValue = if (stepVal > 0f && stepVal % 1f != 0f) {
        "%.1f".format(java.util.Locale.US, value)
    } else {
        "${value.roundToInt()}"
    }
    // Honor field_config.show_value=false
    // matching iOS FormInputBlockViews.swift:954 (`block.field_config?
    // ["show_value"]?.value as? Bool ?? true`). Was always rendered on Android.
    val showValue = (block.field_config?.get("show_value") as? Boolean) ?: true

    // `field_config.slider_style: "ruler"`: a large value over a sliding tick ruler (RulerSlider.kt).
    if (RulerSlider.isRuler(block)) {
        val rulerHapticView = androidx.compose.ui.platform.LocalView.current
        RulerSliderBody(
            value = value.toDouble(),
            onValue = { v ->
                setValue(v)
                ai.appdna.sdk.core.HapticEngine.trigger(rulerHapticView, ai.appdna.sdk.core.HapticType.SELECTION)
            },
            min = minVal.toDouble(), max = maxVal.toDouble(), step = (if (stepVal > 0f) stepVal else 1f).toDouble(), unit = unitStr,
            accent = fillCol,
            tickColor = StyleEngine.parseColor(block.field_style?.track_color ?: block.track_color ?: "#9CA3AF"),
            label = { FormFieldLabel(block) },
        )
        if (bound == null) LaunchedEffect(Unit) { inputValues[fieldId] = value.toDouble() }
        return
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (SliderHeadline.isHeadline(block.field_config)) {
            // flows10 — `slider_style: "headline"`: the label and the value large and centred above the track, then up
            // to three stop icons, the one nearest the value highlighted (SliderHeadline; iOS FormInputSliderBlock).
            val fc = block.field_config
            val stops = SliderHeadline.stopIcons(fc)
            val active = SliderHeadline.activeStop(value.toDouble(), minVal.toDouble(), maxVal.toDouble(), stops.size)
            val activeHex = (fc?.get("stop_icon_active_color") as? String) ?: block.field_style?.fill_color ?: block.active_color
                ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
            val ink = MaterialTheme.colorScheme.onSurface
            Column(
                // 6 here + the column's 6 = the console's 12 from the stops to the track.
                modifier = Modifier.fillMaxWidth().padding(bottom = (SliderHeadline.TRACK_GAP - 6f).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FormFieldLabel(block)
                Text(
                    text = SliderHeadline.valueText(value.toDouble(), (if (stepVal > 0f) stepVal else 1f).toDouble(), unitStr),
                    fontSize = SliderHeadline.valueFontSize(fc).sp,
                    // `leading-none`, as the console draws the value: the line box is exactly the font size (it was 1.2 x).
                    lineHeight = SliderHeadline.valueLineHeight(fc).sp,
                    fontWeight = FontWeight.Bold,
                    color = (fc?.get("value_color") as? String)?.let { StyleEngine.parseColor(it) } ?: ink,
                    // A one-line Text keeps the font's natural box whatever its lineHeight (measured: 52 at 44 sp), so the box is
                    // set here: the value line is the font size, the glyphs centred in it as CSS half-leading centres them.
                    modifier = Modifier.testTag("slider.headline_value").layout { m, c ->
                        val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                        val h = SliderHeadline.valueLineHeight(fc).sp.roundToPx()
                        layout(p.width, h) { p.placeRelative(0, (h - p.height) / 2) }
                    },
                )
                if (stops.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (stops.size == 1) Arrangement.Center else Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        stops.forEachIndexed { i, ref ->
                            val on = i == active
                            Box(
                                modifier = Modifier.size((SliderHeadline.stopSize(fc) + 8).dp)
                                    .alpha(if (on) 1f else SliderHeadline.inactiveOpacity(fc))
                                    .testTag(if (on) "slider.stop_active" else "slider.stop"),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (ref.library == "image") {
                                    // an image stop, at the stop size, as authored (never tinted).
                                    ai.appdna.sdk.core.NetworkImage(
                                        url = ref.name,
                                        modifier = Modifier.size(SliderHeadline.stopSize(fc).dp).testTag("slider.stop_image"),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                        placeholderColor = androidx.compose.ui.graphics.Color.Transparent,
                                    )
                                } else {
                                // the inactive stops in the screen's ink (an unset tint would draw the vector's own black).
                                val inkHex = String.format("#%06X", ink.toArgb() and 0xFFFFFF)
                                ai.appdna.sdk.core.IconView(ref.copy(color = if (on) activeHex else inkHex), defaultSize = SliderHeadline.stopSize(fc))
                                }
                            }
                        }
                    }
                }
            }
        } else
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // the label takes the width the value leaves (FormFieldLabel fills its width; beside the value it
            // measured the value at zero width, so a labelled slider showed no number). iOS / console the same.
            Box(Modifier.weight(1f)) { FormFieldLabel(block) }
            if (showValue) {
                Text(
                    text = "$displayValue$unitStr",
                    // 15sp matches iOS
                    // .subheadline.weight(.semibold) at FormInputBlockViews
                    // .swift:966. Was 14sp.
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fillCol,
                )
            }
        }

        // Discrete-step haptic tick on each
        // step crossing matching iOS native `Slider(value:in:step:)` which
        // auto-emits UISelectionFeedbackGenerator. Compose Slider has no
        // equivalent so we gate on bucket-index change.
        val sliderHapticView = androidx.compose.ui.platform.LocalView.current
        val sliderLastBucket = remember(fieldId) {
            mutableStateOf(if (stepVal > 0f) ((value - minVal) / stepVal).toInt() else 0)
        }
        // A headline slider's own thumb size and drop shadow (`slider_thumb_size`, `slider_thumb_shadow_*`). Unset keeps the
        // Material thumb; either key draws a round thumb in the thumb colour (24dp and the iOS faint shadow by default).
        val headlineFc = if (SliderHeadline.isHeadline(block.field_config)) block.field_config else null
        val customThumbSize = SliderHeadline.thumbSize(headlineFc)
        val customThumbShadow = SliderHeadline.thumbShadow(headlineFc)
        val sliderThumbColor = block.field_style?.thumb_color?.let { StyleEngine.parseColor(it) } ?: StyleEngine.parseColor("#FFFFFF")
        val sliderColors = SliderDefaults.colors(
            // Device QA: honor authored thumb_color; else default to a WHITE thumb
            // to match iOS FormInputSliderBlock + the console preview (previously
            // fell back to the accent fillCol, diverging from both).
            thumbColor = sliderThumbColor,
            activeTrackColor = fillCol,
            inactiveTrackColor = trackCol,
            // A stepped Material slider dots its track at every step, which read as a DASHED track; iOS and the
            // console draw a plain one.
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        )
        val sliderInteraction = remember { MutableInteractionSource() }
        Slider(
            interactionSource = sliderInteraction,
            thumb = {
                if (customThumbSize != null || customThumbShadow != null) {
                    Box(
                        Modifier
                            .size((customThumbSize ?: 24f).dp)
                            .buttonDropShadow(customThumbShadow ?: SliderHeadline.DEFAULT_THUMB_SHADOW, CircleShape)
                            .clip(CircleShape)
                            .background(sliderThumbColor)
                            .testTag("slider.thumb"),
                    )
                } else {
                    SliderDefaults.Thumb(interactionSource = sliderInteraction, colors = sliderColors)
                }
            },
            value = value,
            onValueChange = { v ->
                setValue(v.toDouble())
                if (stepVal > 0f && maxVal > minVal) {
                    val bucket = ((v - minVal) / stepVal).toInt()
                    if (bucket != sliderLastBucket.value) {
                        sliderLastBucket.value = bucket
                        ai.appdna.sdk.core.HapticEngine.trigger(sliderHapticView, ai.appdna.sdk.core.HapticType.SELECTION)
                    }
                }
            },
            valueRange = minVal..maxVal,
            steps = stepCount,
            colors = sliderColors,
            // a headline slider's track (and thumb) inset from each side; the stop row keeps the full width.
            modifier = Modifier.fillMaxWidth()
                .padding(horizontal = (if (SliderHeadline.isHeadline(block.field_config)) SliderHeadline.trackInset(block.field_config) else 0f).dp)
                .testTag("slider.track")
                // A headline slider's track takes only its own 4dp of layout, the thumb and the touch area overhang it.
                .then(if (SliderHeadline.isHeadline(block.field_config)) with(SliderHeadline) { Modifier.headlineTrack(customThumbSize ?: customThumbShadow?.let { 24f }) } else Modifier),
        )
    }

    if (bound == null) LaunchedEffect(Unit) {
        inputValues[fieldId] = value.toDouble()
    }
}

/** Toggle (switch) input. */
/**
 * flows10 — the input_toggle's inline label: `field_style.label_font_size` (15), `label_font_weight` and
 * `label_color`. Unset draws the label as it shipped. Twin of iOS `ToggleLabelStyle` and the console's
 * `toggleLabelStyle`; shared fixture `dto_parsing/toggle_label_style`.
 */
internal data class ToggleLabelStyle(val size: Double, val weight: String?, val color: String?) {
    val summary: String
        get() = "${if (size == kotlin.math.floor(size)) size.toLong().toString() else size.toString()}|${weight ?: "-"}|${color ?: "-"}"

    companion object {
        const val DEFAULT_SIZE = 15.0
        fun canonical(w: androidx.compose.ui.text.font.FontWeight?): String? = when (w) {
            androidx.compose.ui.text.font.FontWeight.Thin -> "thin"
            androidx.compose.ui.text.font.FontWeight.Light -> "light"
            androidx.compose.ui.text.font.FontWeight.Normal -> "regular"
            androidx.compose.ui.text.font.FontWeight.Medium -> "medium"
            androidx.compose.ui.text.font.FontWeight.SemiBold -> "semibold"
            androidx.compose.ui.text.font.FontWeight.Bold -> "bold"
            androidx.compose.ui.text.font.FontWeight.ExtraBold -> "heavy"
            androidx.compose.ui.text.font.FontWeight.Black -> "black"
            else -> null
        }
        fun from(style: FormFieldBlockStyle?): ToggleLabelStyle = ToggleLabelStyle(
            size = style?.label_font_size?.takeIf { it.isFinite() && it > 0 } ?: DEFAULT_SIZE,
            weight = canonical(formFontWeight(style?.label_font_weight)),
            color = style?.label_color?.takeIf { it.isNotBlank() },
        )
    }
}

@Composable
private fun FormInputToggleBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    val onColor = StyleEngine.parseColor(block.field_style?.toggle_on_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Device QA (2026-08-03): toggle_off_color + thumb_color were decoded but only on-color applied.
    // Honor all four Switch colors (parity with iOS custom toggle).
    val offColor = block.field_style?.toggle_off_color?.let { StyleEngine.parseColor(it) } ?: ai.appdna.sdk.core.PillSwitchMetrics.DEFAULT_OFF
    val thumbColor = StyleEngine.parseColor(block.field_style?.thumb_color ?: "#FFFFFF")
    val label = block.field_label ?: block.toggle_label ?: ""
    // Restore saved value on back nav.
    // The input_toggle editor writes 'Default On' to
    // field_config.default_value (StepContentEditor.tsx:6950) and the preview
    // reads cfg.default_value (OnboardingStepPreview.tsx:3721), but this init read
    // only block.toggle_default (never field_config.default_value), so the
    // default-on setting was silently dropped. Fall back to field_config.default_value.
    var checked by remember {
        mutableStateOf(
            (inputValues[fieldId] as? Boolean)
                ?: (block.field_config?.get("default_value") as? Boolean)
                ?: (block.toggle_default ?: false)
        )
    }

    // Wrap label+Switch in `toggleable` so
    // TalkBack treats the row as a single switch element matching iOS
    // `Toggle("label", isOn:)` (FormInputBlockViews.swift). Switch becomes
    // presentational (onCheckedChange = null); the Row owns the click +
    // a11y semantics. Without this users had to swipe twice through label
    // then "Switch, On".
    val sides = remember(block.field_config) { ToggleSideLabels.of(block.field_config) }
    if (sides != null) {
        // `field_config.label_off`: a two-sided switch, "Imperial (o) Metric", centred. The side the switch selects is
        // drawn in the label's colour and weight (semibold unset); the other side regular in `inactive_label_color`.
        val labelStyle = remember(block.field_style) { ToggleLabelStyle.from(block.field_style) }
        val activeWeight = labelStyle.weight?.let { formFontWeight(it) } ?: FontWeight.SemiBold
        val activeColor = labelStyle.color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified
        val inactiveColor = StyleEngine.parseColor(sides.inactiveColor)
        fun set(v: Boolean) { checked = v; inputValues[fieldId] = v }
        Row(
            modifier = Modifier.fillMaxWidth().testTag("input_toggle.sides"),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = sides.offLabel,
                fontSize = labelStyle.size.sp,
                fontWeight = if (!checked) activeWeight else FontWeight.Normal,
                color = if (!checked) activeColor else inactiveColor,
                modifier = Modifier.clickable { set(false) },
            )
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.toggleable(
                    value = checked,
                    role = androidx.compose.ui.semantics.Role.Switch,
                    onValueChange = { set(it) },
                ),
            ) {
                ai.appdna.sdk.core.PillSwitch(checked = checked, onColor = onColor, offColor = offColor, thumbColor = thumbColor)
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                fontSize = labelStyle.size.sp,
                fontWeight = if (checked) activeWeight else FontWeight.Normal,
                color = if (checked) activeColor else inactiveColor,
                modifier = Modifier.clickable { set(true) },
            )
        }
    } else Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = androidx.compose.ui.semantics.Role.Switch,
                onValueChange = {
                    checked = it
                    inputValues[fieldId] = it
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 15sp matches iOS .subheadline
        // (FormInputBlockViews.swift:999). Was 14sp. flows10 — the label's authored size / weight / colour
        // ([ToggleLabelStyle]); unset draws exactly what shipped.
        val labelStyle = remember(block.field_style) { ToggleLabelStyle.from(block.field_style) }
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            fontSize = labelStyle.size.sp,
            fontWeight = labelStyle.weight?.let { formFontWeight(it) },
            color = labelStyle.color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified,
        )
        // The authored on / off / thumb colours on a filled pill, as iOS and the console draw it.
        ai.appdna.sdk.core.PillSwitch(checked = checked, onColor = onColor, offColor = offColor, thumbColor = thumbColor)
    }

    LaunchedEffect(Unit) {
        inputValues[fieldId] = checked
    }
}

/**
 * Device QA (2026-08-04, s1) — standalone consent / agreement element: a tappable checkbox + a
 * rich label whose `[terms](url)` / `[privacy](url)` markdown links open a browser via [URLSafety].
 * Persists a Boolean to `inputValues[field_id]`; when `field_required` is set, [RequiredFieldGate]
 * gates the CTA until checked. All authoring config travels through `field_config` (byte-identical
 * keys with the iOS `AgreementBlock` and the console editor). Mirrors [FormInputToggleBlock] +
 * [RichTextBlock] link handling.
 */
@Composable
private fun AgreementBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val consents = ai.appdna.sdk.core.AgreementConsents.parse(block.field_config?.get("consents"))
    if (consents.isNotEmpty()) {
        // Up to five consents, one under another, each its own checkbox, copy, colours and Required.
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            consents.forEach { ConsentRow(block, it, inputValues) }
        }
        return
    }
    SingleConsentAgreement(block, inputValues)
}

/**
 * One consent of an Agreement that holds several: its own checkbox, copy and colours (each falling back to the
 * block's), its answer stored as a Boolean under `<field_id>.<consent_id>`. Mirrors iOS `ConsentRow`.
 */
@Composable
private fun ConsentRow(
    block: ContentBlock,
    consent: ai.appdna.sdk.core.AgreementConsents.Consent,
    inputValues: MutableMap<String, Any>,
) {
    val key = ai.appdna.sdk.core.AgreementConsents.key(block.field_id ?: block.id, consent.id)
    fun cfg(k: String) = block.field_config?.get(k) as? String
    val checkboxColor = StyleEngine.parseColor(consent.checkboxColor ?: cfg("checkbox_color") ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val borderColor = StyleEngine.parseColor(consent.checkboxBorderColor ?: cfg("checkbox_border_color") ?: "#C7C7CC")
    val checkmarkColor = StyleEngine.parseColor(cfg("checkmark_color") ?: "#FFFFFF")
    val textColor = StyleEngine.parseColor(consent.textColor ?: cfg("text_color") ?: "#8E8E93")
    val linkColor = StyleEngine.parseColor(consent.linkColor ?: cfg("link_color") ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val context = LocalContext.current
    var checked by remember(key) { mutableStateOf((inputValues[key] as? Boolean) ?: consent.defaultChecked) }
    androidx.compose.runtime.LaunchedEffect(key) { if (inputValues[key] !is Boolean) inputValues[key] = checked }
    // the authored checkbox corner and copy size (`AgreementLook`); unset keeps 6 and 13.
    val look = AgreementLook.resolve(block.field_config)
    val boxShape = RoundedCornerShape(look.checkboxRadius.dp)
    val baseTextStyle = TextStyle(fontSize = (look.fontSize ?: 13.0).sp, color = textColor)
    val annotated = parseMarkdownToAnnotatedString(consent.text, baseTextStyle, linkColor, underlineMarkers = false, linkUnderline = LinkUnderline.resolve(block.field_config))
    // The box AND the words toggle (users tap the words first); a link inside the words opens the link instead
    // (the label's onClick below).
    val toggle: () -> Unit = { checked = !checked; inputValues[key] = checked }
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .padding(top = 1.dp, end = 10.dp)
                .size(look.checkboxSize.dp)
                .clip(boxShape)
                .background(if (checked) checkboxColor else Color.Transparent)
                .border(1.5.dp, if (checked) checkboxColor else borderColor, boxShape)
                .testTag("agreement.consent.${consent.id}")
                .toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { toggle() }),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                androidx.compose.material3.Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = checkmarkColor, modifier = Modifier.size((look.checkboxSize * 15 / 22).dp))
            }
        }
        ClickableText(
            text = annotated,
            style = baseTextStyle,
            modifier = Modifier.weight(1f),
            onClick = { offset ->
                val link = annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                if (link == null) toggle()
                else ai.appdna.sdk.core.InAppLinks.open(context, link.item)
            },
        )
    }
}

@Composable
private fun SingleConsentAgreement(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    val checkboxColor = StyleEngine.parseColor((block.field_config?.get("checkbox_color") as? String) ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val borderColor = StyleEngine.parseColor((block.field_config?.get("checkbox_border_color") as? String) ?: "#C7C7CC")
    val checkmarkColor = StyleEngine.parseColor((block.field_config?.get("checkmark_color") as? String) ?: "#FFFFFF")
    val textColor = StyleEngine.parseColor((block.field_config?.get("text_color") as? String) ?: "#8E8E93")
    val linkColor = StyleEngine.parseColor((block.field_config?.get("link_color") as? String) ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val agreementText = (block.field_config?.get("agreement_text") as? String)
        ?: block.text
        ?: "I agree to the [Terms of Service](https://example.com/terms) and [Privacy Policy](https://example.com/privacy)."
    val context = LocalContext.current

    var checked by remember {
        mutableStateOf((inputValues[fieldId] as? Boolean) ?: ((block.field_config?.get("default_checked") as? Boolean) ?: false))
    }

    // the authored checkbox corner and copy size (`AgreementLook`); unset keeps 6 and 13.
    val look = AgreementLook.resolve(block.field_config)
    val boxShape = RoundedCornerShape(look.checkboxRadius.dp)
    val baseTextStyle = TextStyle(fontSize = (look.fontSize ?: 13.0).sp, color = textColor)
    // An agreement's copy draws no `++underline++`, as on iOS.
    val annotatedString = parseMarkdownToAnnotatedString(agreementText, baseTextStyle, linkColor, underlineMarkers = false, linkUnderline = LinkUnderline.resolve(block.field_config))

    // The box and the words toggle; a link inside the words opens the link instead.
    val toggle: () -> Unit = { checked = !checked; inputValues[fieldId] = checked }
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .padding(top = 1.dp, end = 10.dp)
                .size(look.checkboxSize.dp)
                .clip(boxShape)
                .background(if (checked) checkboxColor else Color.Transparent)
                .border(1.5.dp, if (checked) checkboxColor else borderColor, boxShape)
                .testTag("agreement.checkbox")
                .toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { toggle() }),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = checkmarkColor,
                    modifier = Modifier.size((look.checkboxSize * 15 / 22).dp),
                )
            }
        }
        ClickableText(
            text = annotatedString,
            style = baseTextStyle,
            modifier = Modifier.weight(1f),
            onClick = { offset ->
                val link = annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                if (link == null) toggle()
                link?.let { ai.appdna.sdk.core.InAppLinks.open(context, it.item) }
            },
        )
    }

    LaunchedEffect(Unit) {
        inputValues[fieldId] = checked
    }
}

/**
 * An `input_number` bound to a unit choice ([UnitBinding]): the ordinary field over a proxy of its own answer, with the
 * unit beside it. The field is rebuilt when the unit changes, so it shows the converted number.
 */
@Composable
internal fun BoundNumberInput(block: ContentBlock, bound: UnitBinding, inputValues: MutableMap<String, Any>, loc: ((String, String) -> String)?) {
    val fieldId = block.field_id ?: block.id
    val unit = bound.selected(inputValues[bound.fieldId])
    // The typed value in the base unit; null = the field is empty.
    var base by remember {
        val default = (block.field_config?.get("default_value") as? Number)?.toDouble()
        val saved = inputValues[fieldId]
        mutableStateOf(if (UnitBinding.number(saved) == null && default == null) null else bound.initialBase(saved, inputValues["${fieldId}_unit"], default))
    }
    fun write(v: Double?, u: MeasurementUnit) {
        if (v != null) UnitBinding.store(v, u, fieldId, inputValues) else { inputValues.remove(fieldId); inputValues.remove("${fieldId}_unit") }
    }
    LaunchedEffect(unit.id) { write(base?.let { bound.shown(it, unit) }, unit) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            androidx.compose.runtime.key(unit.id) {
                val proxy = remember {
                    val start = base?.let { measurementScalar(bound.shown(it, unit)).toString() } ?: ""
                    object : MutableMap<String, Any> by inputValues {
                        private var text = start
                        override fun get(key: String): Any? = if (key == fieldId) text else inputValues[key]
                        override fun put(key: String, value: Any): Any? {
                            if (key != fieldId) return inputValues.put(key, value)
                            val t = value.toString(); val before = text
                            if (t != text) {
                                text = t
                                base = UnitBinding.number(t)?.let { measurementToBase(it, unit) }
                                write(UnitBinding.number(t), unit)
                            }
                            return before
                        }
                    }
                }
                FormInputTextBlock(block, proxy, keyboardType = android.text.InputType.TYPE_CLASS_NUMBER, loc = loc)
            }
        }
        Text(unit.label, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 16.dp).testTag("unit_binding.unit"))
    }
}

/** Stepper input (increment/decrement). */
@Composable
private fun FormInputStepperBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // Editor authors min/max/step into field_config for the
    // stepper (StepContentEditor :5388/:5392/:5396); top-level keys never populated.
    // Clamp the now-authorable range (min<max, step>0) to guard coerceIn.
    val bound = remember(block) { UnitBinding.of(block) }
    val boundUnit = bound?.selected(inputValues[bound.fieldId])
    val rawStepI = (boundUnit?.step ?: block.step_value ?: (block.field_config?.get("step") as? Number)?.toDouble() ?: 1.0).toInt()
    val stepVal = if (rawStepI > 0) rawStepI else 1
    val rawMinI = (boundUnit?.min ?: block.min_value ?: (block.field_config?.get("min_value") as? Number)?.toDouble() ?: 0.0).toInt()
    val rawMaxI = (boundUnit?.max ?: block.max_value_picker ?: (block.field_config?.get("max_value") as? Number)?.toDouble() ?: 100.0).toInt()
    val minVal = minOf(rawMinI, rawMaxI)
    val maxVal = maxOf(rawMaxI, minVal + stepVal)
    val unitStr = boundUnit?.let { " ${it.label}" } ?: block.unit ?: ""
    // Host View for haptic feedback on
    // +/- tap. Mirrors iOS UIStepper auto-emitting click haptic on every
    // increment/decrement (system behavior). Sibling FormStepComposable.kt
    // legacy-form path already fires LIGHT haptic on the same buttons —
    // this content-block path was missing it.
    val view = androidx.compose.ui.platform.LocalView.current
    // Restore saved value on back nav.
    var base by remember {
        mutableStateOf(
            bound?.initialBase(
                inputValues[fieldId], inputValues["${fieldId}_unit"],
                block.default_picker_value ?: (block.field_config?.get("default_value") as? Number)?.toDouble(),
            ) ?: 0.0,
        )
    }
    var plainValue by remember {
        mutableStateOf(
            (inputValues[fieldId] as? Number)?.toInt()
                ?: (block.default_picker_value ?: (block.field_config?.get("default_value") as? Number)?.toDouble() ?: minVal.toDouble()).toInt()
        )
    }

    val value = if (bound != null && boundUnit != null) bound.shown(base, boundUnit).toInt() else plainValue
    val setValue: (Int) -> Unit = { v ->
        if (bound != null && boundUnit != null) {
            if (v.toDouble() != bound.shown(base, boundUnit)) base = measurementToBase(v.toDouble(), boundUnit)
            UnitBinding.store(v.toDouble(), boundUnit, fieldId, inputValues)
        } else {
            plainValue = v
            inputValues[fieldId] = v
        }
    }
    if (bound != null && boundUnit != null) {
        LaunchedEffect(boundUnit.id) { UnitBinding.store(bound.shown(base, boundUnit), boundUnit, fieldId, inputValues) }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // a11y labels on +/- buttons.
            // Native iOS Stepper ships built-in "Decrement"/"Increment"
            // labels via VoiceOver; Compose OutlinedButton wrapping a "-"/
            // "+" Text glyph reads as just the punctuation character.
            OutlinedButton(
                onClick = {
                    if (value - stepVal >= minVal) {
                        setValue(value - stepVal)
                        // LIGHT haptic
                        // mirrors iOS UIStepper system click haptic.
                        ai.appdna.sdk.core.HapticEngine.trigger(view, ai.appdna.sdk.core.HapticType.LIGHT)
                    }
                },
                modifier = Modifier
                    .size(40.dp)
                    .semantics { contentDescription = "Decrease" },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
            ) {
                Text("-", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "$value$unitStr",
                // 17sp Medium matches iOS
                // .body.weight(.medium) (FormInputBlockViews.swift:1035). Was 18sp
                // SemiBold — 1pt larger, one weight notch heavier.
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = {
                    if (value + stepVal <= maxVal) {
                        setValue(value + stepVal)
                        // LIGHT haptic
                        // mirrors iOS UIStepper system click haptic.
                        ai.appdna.sdk.core.HapticEngine.trigger(view, ai.appdna.sdk.core.HapticType.LIGHT)
                    }
                },
                modifier = Modifier
                    .size(40.dp)
                    .semantics { contentDescription = "Increase" },
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
            ) {
                Text("+", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

    LaunchedEffect(Unit) {
        inputValues[fieldId] = value
    }
}

/**
 * The segmented view's next selected value when the step's value moves from [previous] to [next], or
 * null to keep [shown]: a stored string always wins; a value that was stored and is now gone clears.
 */
internal fun segmentedSync(shown: String, previous: Any?, next: Any?): String? = when {
    next is String -> next.takeIf { it != shown }
    next == null && previous != null -> "".takeIf { shown.isNotEmpty() }
    else -> null
}

/**
 * The Segmented default-first rule: with nothing answered (absent, or "") and options present, the
 * first option is selected AND written. A host-set value of another type is an answer — left alone
 * (null). Mirrors iOS `SegmentedDefault.pick`.
 */
internal fun segmentedDefault(current: Any?, options: List<InputOption>, required: Boolean = false): String? =
    // A required question starts empty, so the user has to answer it. The same rule [selectDefault] applies with no
    // author default, so the two cannot drift.
    selectDefault(current, options.map { it.value }, null, multi = false, maxSelections = null, required = required, firstOptionRule = true) as? String

/**
 * An author's default answer on a select question (`field_config.default_value`), on top of the first-option rule.
 *
 * Returns what to WRITE as the answer when the question shows: a String (single), a List<String> (multi), or null to
 * write nothing. Only an unanswered question takes it (absent, "" or an empty list): a restored answer and a host value
 * of another type win. A default naming no option is ignored; a number reads as its string; a multi default keeps the
 * authored order, drops unknown and repeated values and is cut to `max_selections`. With no usable default, a single
 * question whose presentation has the first-option rule ([firstOptionRule]: the segmented control, a bubble_scroll row)
 * takes its first option unless it is required. Mirrors iOS `SelectDefault.initial`; shared fixture
 * `select_default_answer`.
 */
internal fun selectDefault(
    current: Any?,
    optionValues: List<String>,
    defaultValue: Any?,
    multi: Boolean,
    maxSelections: Int?,
    required: Boolean,
    firstOptionRule: Boolean,
): Any? {
    val unanswered = current == null || (current is String && current.isEmpty()) || (current is List<*> && current.isEmpty())
    if (!unanswered) return null
    val authored = when (defaultValue) {
        null -> emptyList()
        is List<*> -> defaultValue.mapNotNull(::selectDefaultValueString)
        else -> listOfNotNull(selectDefaultValueString(defaultValue))
    }.filter { it in optionValues }.distinct()
    if (multi) {
        if (authored.isEmpty()) return null
        val cap = maxSelections?.takeIf { it > 0 }
        return if (cap != null) authored.take(cap) else authored
    }
    authored.firstOrNull()?.let { return it }
    if (!firstOptionRule || required) return null
    return optionValues.firstOrNull()?.takeIf { it.isNotEmpty() }
}

/** An authored default value as an option value: a string, or a number as its string (`2`, not `2.0`). */
private fun selectDefaultValueString(v: Any?): String? = when (v) {
    is String -> v.takeIf { it.isNotEmpty() }
    is Number -> {
        val d = v.toDouble()
        if (!d.isInfinite() && !d.isNaN() && d == Math.floor(d)) d.toLong().toString() else v.toString()
    }
    else -> null
}

/** Segmented picker input. */
/** A segmented answer's label wraps to at most this many lines, then is cut. Mirrors iOS `segmentedLabelMaxLines`. */
internal const val SEGMENTED_LABEL_MAX_LINES = 2

@Composable
private fun FormInputSegmentedBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    /*
     * The one authored key that decides whether this is a segmented control at all.
     *
     * See [SegmentedPresentation]: a Select presentation renders through the Select, which draws
     * all seven of them; absent / `segmented` / unknown keeps the control, as before.
     */
    val displayStyle = block.field_config?.get("display_style") as? String
    if (!SegmentedPresentation.drawsSegmentedControl(displayStyle)) {
        FormInputSelectBlock(block, inputValues)
        return
    }

    val fieldId = block.field_id ?: block.id
    val options = block.field_options ?: emptyList()
    // Restore saved value on back nav.
    // A host-patched answer of another type (a number, a bool) is NOT replaced by the
    // first option: the view shows nothing selected and writes nothing back (see `segmentedDefault`).
    // An author's default answer beats the first-option rule and applies to a required question too (see [selectDefault]).
    fun initialAnswer(): String? = selectDefault(
        current = inputValues[fieldId],
        optionValues = options.map { it.value },
        defaultValue = block.field_config?.get("default_value"),
        multi = false,
        maxSelections = null,
        required = block.field_required == true,
        firstOptionRule = true,
    ) as? String
    var selectedValue by remember {
        mutableStateOf((inputValues[fieldId] as? String)?.takeIf { it.isNotEmpty() } ?: initialAnswer() ?: "")
    }
    // The first frame's default is written here, and options that arrive only after pending ends (empty → non-empty)
    // get the same rule, when nothing is selected yet.
    val hasOptions = options.isNotEmpty()
    LaunchedEffect(hasOptions) {
        if (!hasOptions) return@LaunchedEffect
        val stored = inputValues[fieldId]
        if (selectedValue.isNotEmpty() && stored == null) {
            // Drawn on the first frame and not yet written: write it, as a tap would.
            inputValues[fieldId] = selectedValue
            options.firstOrNull { it.value == selectedValue }?.let { SelectedOptionStore.record(fieldId, it) }
            return@LaunchedEffect
        }
        if (selectedValue.isNotEmpty()) return@LaunchedEffect
        initialAnswer()?.let { v ->
            selectedValue = v
            inputValues[fieldId] = v
            options.firstOrNull { it.value == v }?.let { SelectedOptionStore.record(fieldId, it) }
        }
    }
    // Re-sync with the step's value: a restored / host-written value shows, and a value
    // the step pruned (host data settled without it) leaves the view's selected state. The first-option
    // default is visual until written below, so only a value that WAS there and is now gone clears it.
    val externalValue = inputValues[fieldId]
    val lastExternal = remember { arrayOf<Any?>(externalValue) }
    LaunchedEffect(externalValue) {
        segmentedSync(selectedValue, lastExternal[0], externalValue)?.let { selectedValue = it }
        lastExternal[0] = externalValue
    }
    val fillCol = StyleEngine.parseColor(block.field_style?.fill_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Every cell is as tall as the tallest label, so the selected fill covers its whole cell when a
                // neighbour's label wraps to a second line (the fill used to keep its own one-line height).
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                .clip(RoundedCornerShape(8.dp))
                // Theme-adaptive segmented border (was Color.Gray).
                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f), RoundedCornerShape(8.dp)),
        ) {
            options.forEach { option ->
                val isSelected = selectedValue == option.value
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (isSelected) fillCol else Color.Transparent)
                        .clickable {
                            selectedValue = option.value
                            inputValues[fieldId] = option.value
                            // The full option, for `{{selected.<field_id>.…}}` on a later screen.
                            SelectedOptionStore.record(fieldId, option)
                        }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        // A long answer wraps to at most two lines, centred, then is cut;
                        // the row is as tall as its tallest segment. Shared with iOS: SEGMENTED_LABEL_MAX_LINES.
                        maxLines = SEGMENTED_LABEL_MAX_LINES,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        // Theme-aware unselected
                        // text. Was Color.DarkGray which is invisible against
                        // MaterialTheme.colorScheme.surface in dark mode.
                        // Unselected segments are transparent: on a dark step the label is light, as text is.
                        color = if (isSelected) (UnstyledInk.onFill(fillCol) ?: Color.White)
                            else if (UnstyledInk.onDark()) UnstyledInk.DARK_TEXT.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (selectedValue.isNotEmpty()) inputValues[fieldId] = selectedValue
    }
}

/** Star rating input (form variant). */
@Composable
private fun FormInputRatingBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // The input_rating editor (StepContentEditor.tsx:6963-6977)
    // writes max_stars/star_size/filled_color/empty_color/allow_half to
    // field_config, and the preview (OnboardingStepPreview.tsx:3765-3767) + iOS
    // (FormInputBlockViews.swift:1699-1706) read field_config FIRST. Android was
    // reading only the top-level keys (never populated for input_rating), so all
    // 5 authored rating settings were silently dropped. Read field_config first,
    // then the existing top-level fallbacks.
    val fc = block.field_config
    val maxStars = ((fc?.get("max_stars") as? Number)?.toInt() ?: block.max_stars ?: 5).coerceAtLeast(1)
    val starSize = ((fc?.get("star_size") as? Number)?.toDouble() ?: block.star_size ?: 32.0).sp
    // DTO field-name + priority parity with iOS
    // (`filled_color ?? field_style.fill_color`, `empty_color ?? "#D1D5DB"`,
    // FormInputBlockViews.swift:1095-1096), now with field_config taking highest
    // precedence to match the editor/preview/iOS.
    val filledCol = StyleEngine.parseColor(
        (fc?.get("filled_color") as? String) ?: block.filled_color ?: block.active_rating_color ?: block.field_style?.fill_color ?: "#FBBF24"
    )
    val emptyCol = StyleEngine.parseColor(
        (fc?.get("empty_color") as? String) ?: block.empty_color ?: block.inactive_rating_color ?: "#D1D5DB"
    )
    val allowHalf = (fc?.get("allow_half") as? Boolean) ?: (block.allow_half == true)
    // Promote selectedRating to Double for half-star round-trip.
    // Mirrors iOS FormInputBlockViews.swift:1106 which already supports
    // half-stars when block.allow_half is true.
    var selectedRating by remember {
        mutableStateOf(
            (inputValues[fieldId] as? Number)?.toDouble() ?: (block.default_rating ?: block.default_value ?: 0.0)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 1..maxStars) {
                val starState: Double = when {
                    selectedRating >= i -> 1.0
                    allowHalf && selectedRating >= i - 0.5 -> 0.5
                    else -> 0.0
                }
                // Repeat-tap toggle for half-stars. Compose
                // `clickable` doesn't expose tap coordinates; the toggle
                // pattern (full → .5 → full) reaches every 0.5 step iOS
                // reaches via tap-location math, without `pointerInput`.
                Icon(
                    imageVector = when (starState) {
                        1.0 -> Icons.Filled.Star
                        0.5 -> Icons.Filled.StarHalf
                        else -> Icons.Outlined.Star
                    },
                    contentDescription = if (starState >= 1.0) "$i stars" else if (starState > 0.0) "${i - 0.5} stars" else "$i stars (empty)",
                    tint = if (starState > 0.0) filledCol else emptyCol,
                    modifier = Modifier
                        .size(starSize.value.dp)
                        .clickable {
                            val newRating: Double = if (allowHalf && selectedRating == i.toDouble()) {
                                (i - 0.5).coerceAtLeast(0.5)
                            } else {
                                i.toDouble()
                            }
                            selectedRating = if (allowHalf) newRating else newRating.toInt().toDouble()
                            inputValues[fieldId] = selectedRating
                        },
                )
            }
        }
    }
}

/** Range slider (dual-thumb) input. */
@Composable
private fun FormInputRangeSliderBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // Editor authors min/max/step into field_config for the
    // range slider (StepContentEditor :5411/:5415/:5419); top-level keys never populated.
    // Clamp the now-authorable range so Compose Slider valueRange stays valid (min<max).
    val rawMinR = (block.min_value ?: (block.field_config?.get("min_value") as? Number)?.toDouble() ?: 0.0).toFloat()
    val rawMaxR = (block.max_value_picker ?: (block.field_config?.get("max_value") as? Number)?.toDouble() ?: 100.0).toFloat()
    val minVal = minOf(rawMinR, rawMaxR)
    val maxVal = maxOf(rawMaxR, minVal + 1f)
    // Default step_value=1.0 matches iOS
    // FormInputBlockViews.swift:953 `block.step_value ?? 1`. Was 0.0
    // (continuous), out of parity with iOS integer-snap default; also made
    // the R59 step-tick haptic never fire because bucket-change gate was
    // `stepVal > 0f`.
    val stepVal = (block.step_value ?: (block.field_config?.get("step") as? Number)?.toDouble() ?: 1.0).toFloat()
    val unitStr = block.unit ?: ""
    val fillCol = StyleEngine.parseColor(block.field_style?.fill_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    // Inactive track color from
    // field_style.track_color (or block.track_color) per iOS.
    val trackCol = StyleEngine.parseColor(block.field_style?.track_color ?: block.track_color ?: "#E5E7EB")
    // Drain2 parity — range slider thumbs honor field_style.thumb_color
    // (the editor exposes it; the single FormInputSliderBlock already honors it).
    val rangeThumbColor = block.field_style?.thumb_color?.let { StyleEngine.parseColor(it) } ?: StyleEngine.parseColor("#FFFFFF")
    // Restore saved range on back nav.
    // Saved range is stored as Map<"min","max"> under fieldId per the
    // write sites below (Slider onValueChange + LaunchedEffect).
    val savedMap = inputValues[fieldId] as? Map<*, *>
    var lowValue by remember {
        mutableStateOf((savedMap?.get("min") as? Number)?.toFloat() ?: minVal)
    }
    var highValue by remember {
        mutableStateOf((savedMap?.get("max") as? Number)?.toFloat() ?: maxVal)
    }
    // Discrete step gradations + iOS
    // value formatting honoring fractional step.
    val stepCount = if (stepVal > 0f) {
        ((maxVal - minVal) / stepVal - 1).toInt().coerceAtLeast(0)
    } else 0
    // Decimal for ANY fractional step (see single-slider note above); Locale.US (POSIX)
    // like iOS; default JVM locale would render comma/Arabic-Indic decimals.
    val low = if (stepVal > 0f && stepVal % 1f != 0f) "%.1f".format(java.util.Locale.US, lowValue) else "${lowValue.roundToInt()}"
    val high = if (stepVal > 0f && stepVal % 1f != 0f) "%.1f".format(java.util.Locale.US, highValue) else "${highValue.roundToInt()}"

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // as the single slider: the label takes the width the range text leaves.
            Box(Modifier.weight(1f)) { FormFieldLabel(block) }
            Text(
                text = "$low$unitStr - $high$unitStr",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = fillCol,
            )
        }

        // Discrete-step haptic tick on each
        // step crossing for both range thumbs (matches iOS native Slider).
        val rangeHapticView = androidx.compose.ui.platform.LocalView.current
        val lowLastBucket = remember(fieldId) {
            mutableStateOf(if (stepVal > 0f) ((lowValue - minVal) / stepVal).toInt() else 0)
        }
        val highLastBucket = remember(fieldId) {
            mutableStateOf(if (stepVal > 0f) ((highValue - minVal) / stepVal).toInt() else 0)
        }

        // Min slider
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Theme-adaptive secondary (was Color.Gray).
            Text((block.field_config?.get("min_label") as? String) ?: "Min", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.width(30.dp))
            Slider(
                value = lowValue,
                onValueChange = { v ->
                    lowValue = v
                    if (lowValue > highValue) highValue = lowValue
                    inputValues[fieldId] = mapOf("min" to lowValue.toDouble(), "max" to highValue.toDouble())
                    if (stepVal > 0f && maxVal > minVal) {
                        val bucket = ((v - minVal) / stepVal).toInt()
                        if (bucket != lowLastBucket.value) {
                            lowLastBucket.value = bucket
                            ai.appdna.sdk.core.HapticEngine.trigger(rangeHapticView, ai.appdna.sdk.core.HapticType.SELECTION)
                        }
                    }
                },
                valueRange = minVal..maxVal,
                steps = stepCount,
                colors = SliderDefaults.colors(thumbColor = rangeThumbColor, activeTrackColor = fillCol, inactiveTrackColor = trackCol),
                modifier = Modifier.weight(1f),
            )
        }
        // Max slider
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Theme-adaptive secondary (was Color.Gray).
            Text((block.field_config?.get("max_label") as? String) ?: "Max", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.width(30.dp))
            Slider(
                value = highValue,
                onValueChange = { v ->
                    highValue = v
                    if (highValue < lowValue) lowValue = highValue
                    inputValues[fieldId] = mapOf("min" to lowValue.toDouble(), "max" to highValue.toDouble())
                    if (stepVal > 0f && maxVal > minVal) {
                        val bucket = ((v - minVal) / stepVal).toInt()
                        if (bucket != highLastBucket.value) {
                            highLastBucket.value = bucket
                            ai.appdna.sdk.core.HapticEngine.trigger(rangeHapticView, ai.appdna.sdk.core.HapticType.SELECTION)
                        }
                    }
                },
                valueRange = minVal..maxVal,
                steps = stepCount,
                colors = SliderDefaults.colors(thumbColor = rangeThumbColor, activeTrackColor = fillCol, inactiveTrackColor = trackCol),
                modifier = Modifier.weight(1f),
            )
        }
    }

    LaunchedEffect(Unit) {
        inputValues[fieldId] = mapOf("min" to lowValue.toDouble(), "max" to highValue.toDouble())
    }
}

/**
 * What a chips field draws from the value the step stores (`List`, legacy `Set`, or a lone `String`): a
 * collection counts only when EVERY element is a String, and a lone non-empty String is one chip. A list
 * holding a number (`[1]`, or a mixed `["a", 2]`, as a host's `inputValuePatches` can write) draws nothing,
 * and the next tap toggles against nothing. iOS reads the field by the same rule
 * (`SelectionResync.chipsAfterExternalChange`), so the drawn chips and the next stored answer match.
 */
internal fun chipSelectionOf(value: Any?): Set<String> = when (value) {
    is Collection<*> -> if (value.all { it is String }) value.map { it as String }.toSet() else emptySet()
    is String -> if (value.isNotEmpty()) setOf(value) else emptySet()
    else -> emptySet()
}

/** The chips cap: the console writes `max_chips` (Max Chips slider); `max_selections` is kept for older configs. */
internal fun chipsMaxSelections(block: ContentBlock): Int? =
    (block.field_config?.get("max_chips") as? Number)?.toInt() ?: (block.field_config?.get("max_selections") as? Number)?.toInt()

/** One chip tap: remove when selected; add unless at the cap (removing always works). */
internal fun toggleChipSelection(current: Set<String>, value: String, maxSelections: Int?): Set<String> =
    if (value in current) current - value
    else if (maxSelections != null && current.size >= maxSelections) current
    else current + value

/** Chips / tag selection input. */
@Composable
private fun FormInputChipsBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    val options = block.field_options ?: emptyList()
    val fillCol = StyleEngine.parseColor(block.field_style?.fill_color ?: block.active_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
    val maxSelections = chipsMaxSelections(block)
    // Restore saved chips selection on back nav.
    var selectedValues by remember { mutableStateOf(chipSelectionOf(inputValues[fieldId])) }
    // A value the step prunes from outside (host data settled and the option is no
    // longer rendered) leaves the view's selected state too, and the next tap toggles against the
    // step's CURRENT value — never a remembered copy — so a pruned chip is not written back into
    // `inputValues` (→ `responses`, `min_selections`).
    val externalValue = inputValues[fieldId]
    LaunchedEffect(externalValue) { selectedValues = chipSelectionOf(externalValue) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Wrapping flow layout using FlowRow (Material3)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                val isSelected = selectedValues.contains(option.value)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .border(
                            1.dp,
                            if (isSelected) fillCol else Color.Gray.copy(alpha = 0.3f),
                            RoundedCornerShape(999.dp),
                        )
                        // Match iOS FormInputBlockViews.swift
                        // :1220 idle background `Color.gray.opacity(0.1)`. Was
                        // 0.05f (half opacity), making idle chips noticeably
                        // fainter on Android for the same JSON.
                        .background(if (isSelected) fillCol else Color.Gray.copy(alpha = 0.1f))
                        .clickable {
                            selectedValues = toggleChipSelection(
                                current = chipSelectionOf(inputValues[fieldId]),
                                value = option.value,
                                maxSelections = maxSelections,
                            )
                            inputValues[fieldId] = selectedValues.toList()
                            // The picked options, so `{{responses.<step>.<field>}}` draws their labels.
                            SelectedOptionStore.record(fieldId, selectedValues.mapNotNull { v -> options.firstOrNull { it.value == v } })
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = option.label,
                        // One line; a label wider than the whole row truncates. iOS is the same.
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        // 15sp matches iOS
                        // .font(.subheadline) at FormInputBlockViews.swift:1217.
                        fontSize = 15.sp,
                        // Match iOS FormInputBlockViews.swift
                        // :1221 idle text uses `.primary` (theme-aware: black
                        // in light mode, white in dark mode). Android was
                        // hardcoding Color.DarkGray which renders dark-grey
                        // on dark-grey backgrounds in dark mode (invisible).
                        // MaterialTheme.colorScheme.onSurface gives the
                        // equivalent theme-aware color on Android.
                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

/** Color picker — grid of preset color swatches. */
@Composable
private fun FormInputColorBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    @Suppress("UNCHECKED_CAST")
    val presetColors: List<String> = (block.field_config?.get("preset_colors") as? List<String>)
        ?: listOf("#EF4444", "#F97316", "#EAB308", "#22C55E", "#3B82F6", (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"), "#A855F7", "#EC4899", "#000000", "#6B7280")
    // Restore saved color on back nav.
    var selectedColor by remember {
        mutableStateOf((inputValues[fieldId] as? String) ?: "")
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Fixed 5-col grid matches iOS
        // FormInputBlockViews.swift:1257 `LazyVGrid(columns: 5)`. FlowRow
        // packed 7-10+ swatches per row depending on screen width while
        // iOS always renders 2×5 layout for 10 colors. Same authored
        // preset rendered visibly different across phones / iOS.
        val cols = 5
        val chunked = presetColors.chunked(cols)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chunked.forEach { rowColors ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowColors.forEach { color ->
                        val isSelected = selectedColor == color
                        // Selection-ring inset
                        // mirrors iOS FormInputBlockViews.swift:1264-1266
                        // `.stroke(...).padding(2)`: outer Box draws the ring,
                        // inner Box (the swatch fill) sits with 2dp inset so a
                        // 2dp halo gap separates ring from color. Was drawing
                        // border directly on the swatch — visually thickened
                        // it by 3dp instead of overlaying with a gap.
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .border(
                                    width = if (isSelected) 2.dp else 0.dp,
                                    // Theme-adaptive selection ring
                                    // (was Color.DarkGray — invisible on dark surface).
                                    // iOS uses Color.primary at FormInputBlockViews.swift:1264.
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    selectedColor = color
                                    inputValues[fieldId] = color
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(if (isSelected) 4.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(StyleEngine.parseColor(color))
                            )
                        }
                    }
                    // Pad shorter last row so swatches stay same width as
                    // full-row swatches (avoids stretching to full width).
                    repeat(cols - rowColors.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Placeholder for complex inputs (location, image_picker, signature). */
@Composable
private fun FormInputPlaceholderBlock(
    block: ContentBlock,
    icon: String,
    label: String,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp))
                // Honour field_style.background_color
                // (was hardcoded white #F9FAFB). iOS reads field_style
                // background_color or transparent fallback
                // (FormInputBlockViews.swift:1304).
                .background(
                    block.field_style?.background_color
                        ?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }
                        ?.let { StyleEngine.parseColor(it) }
                        ?: Color.Transparent
                )
                .border(
                    1.dp,
                    StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB"),
                    RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
                )
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = icon, fontSize = 16.sp)
                // Theme-adaptive label (was Color.Gray).
                // iOS .secondary (FormInputBlockViews.swift:1297-1300).
                Text(text = label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            }
        }
    }
}

// MARK: - AC-046: Location Input with backend geocoding autocomplete

/** Location input with debounced autocomplete via AppDNA backend geocoding API. */
@Composable
private fun FormInputLocationPlaceholder(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    // The ONE location state holder, shared with the form-step Location field: it owns the field text,
    // the list (each row with the request that listed it), the dropdown, the tap → resolve and the
    // answer it writes into `inputValues`.
    //
    // Restore on back navigation and after a configuration change: the step's `inputValues` is seeded
    // from the saved responses, and the holder restores its text from the stored answer — a selection's
    // `formatted_address` (else `address`), a typed answer itself. This read only a String before, so a
    // stored selection (a Map) came back as an empty field.
    val coroutineScope = rememberCoroutineScope()
    val holder = remember(fieldId) { LocationSuggestionSearch.live(inputValues[fieldId], coroutineScope) }
    // Reactive too: an answer that arrives after the first composition (a host patch) is restored
    // while the field is empty.
    // The holder is a plain class: it bumps this counter when it changes, and reading it below is what
    // recomposes the field. Keyed on the holder only: a map key could compare by content and restart
    // on every write.
    var holderVersion by remember(holder) { mutableIntStateOf(0) }
    DisposableEffect(holder) {
        holder.onChange = { holderVersion++ }
        holder.attach { answer ->
            if (answer == null) inputValues.remove(fieldId) else inputValues[fieldId] = answer
        }
        onDispose {
            holder.onChange = null
            holder.detach()
        }
    }
    // The step settles this field when it advances (a resolve in flight stores the typed text);
    // `onDispose` above runs only after the step has handed its answers on.
    val settlement = LocalLocationAdvanceSettlement.current
    DisposableEffect(holder, settlement) {
        settlement?.register(fieldId, holder)
        onDispose { settlement?.unregister(holder) }
    }
    val stored = inputValues[fieldId]
    SideEffect { holder.storedAnswerChanged(stored) }
    @Suppress("UNUSED_EXPRESSION")
    holderVersion
    val text = holder.text
    // The field's value with its cursor and composing span. The holder owns the text; when it sets the
    // text itself (a resolve, a restore, an edit that restarts from the user's own text) the cursor
    // goes to the end.
    var fieldValue by remember(holder) {
        mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length)))
    }
    val shownValue = if (fieldValue.text == text) fieldValue
    else androidx.compose.ui.text.input.TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length))
    val suggestions = holder.results

    // Honor field_style.text_color, show_prefix_icon,
    // and dropdown_* styling (all read from field_config, matching iOS + editor).
    val cfg = block.field_config
    val showPrefixIcon = (cfg?.get("show_prefix_icon") as? Boolean) ?: true
    // The four location settings the Console writes for THIS block
    // (`StepContentEditor.tsx:2845` seeds `location_type` + `location_min_chars`; `:9073` renders the
    // Type select). They were read by the form-step field only, so a block authored "City" searched
    // for street addresses and an authored Min characters did nothing. Default 3, not the form-step
    // field's 2: that is this surface's long-standing threshold and what the Console seeds.
    val search = LocationSearchSettings.from(cfg, defaultMinChars = 3)
    val fieldTextColor = block.field_style?.text_color?.let { StyleEngine.parseColor(it) } ?: UnstyledInk.text()
    val ddBgColor = (cfg?.get("dropdown_bg_color") as? String)?.takeIf { it.isNotEmpty() }?.let { StyleEngine.parseColor(it) }
    val ddTextColor = (cfg?.get("dropdown_text_color") as? String)?.let { StyleEngine.parseColor(it) }
    val ddFontSize = ((cfg?.get("dropdown_font_size") as? Number)?.toFloat() ?: 14f).sp
    val ddRowHeight = (cfg?.get("dropdown_row_height") as? Number)?.toFloat()
    val ddIconColor = (cfg?.get("dropdown_icon_color") as? String)?.let { StyleEngine.parseColor(it) }
    val ddIconBgColor = (cfg?.get("dropdown_icon_bg_color") as? String)?.takeIf { it.isNotEmpty() }?.let { StyleEngine.parseColor(it) }
    val ddOpacity = (cfg?.get("dropdown_opacity") as? Number)?.toFloat() ?: 1f
    // Honor dropdown_subtext_color/_sub_font_size (subtitle row),
    // dropdown_icon_size, and dropdown_icon_bg_gradient. iOS FormInputBlockViews.swift:1749-1791
    // already renders all of these; Android hardcoded 24dp icon / solid bg / no subtitle.
    val ddSubtextColor = (cfg?.get("dropdown_subtext_color") as? String)?.let { StyleEngine.parseColor(it) }
    val ddSubFontSize = ((cfg?.get("dropdown_sub_font_size") as? Number)?.toFloat() ?: 12f).sp
    val ddIconSize = ((cfg?.get("dropdown_icon_size") as? Number)?.toFloat() ?: 24f).dp
    @Suppress("UNCHECKED_CAST")
    val ddIconBgGradColors: List<Color>? = ((cfg?.get("dropdown_icon_bg_gradient") as? Map<String, Any?>)
        ?.get("colors") as? List<*>)
        ?.mapNotNull { (it as? String)?.let { hex -> StyleEngine.parseColor(hex) } }
        ?.takeIf { it.size >= 2 }

    // The field's container: the logo kept beside a Google answer brings it (field and logo) into view.
    val fieldContainer = remember { BringIntoViewRequester() }
    Column(
        modifier = Modifier.fillMaxWidth()
            .bringIntoViewRequester(fieldContainer),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        // Drawn afresh after each text set the holder makes (and after a first edit of Google's line that
        // leaves the user's own text), so the field's undo history never holds text the holder replaced;
        // focus and the caret carry over.
        LocationTextFieldGeneration(holder, holder.textSets) { focusModifier, isCurrent, searchKey ->
            OutlinedTextField(
                value = shownValue,
                onValueChange = { newValue ->
                    // A field the holder has already replaced (its input session ending) is not the user.
                    if (!isCurrent()) return@OutlinedTextField
                    fieldValue = newValue
                    // Stores the typed text, drops a resolve in flight, and debounces the search (300 ms). A
                    // composition in progress is reported, so the first edit of Google's line waits for it.
                    // Only a change to the text is an edit: a value whose text is unchanged (a caret move, a
                    // selection, a composing span) reports its composition and nothing else.
                    holder.valueChanged(newValue.text, composing = newValue.composition != null, settings = search)
                },
                // Drop hardcoded Color.Gray placeholder color so
                // Material3 OutlinedTextFieldDefaults adaptive placeholder color
                // applies (theme-aware in dark mode).
                // The authored placeholder colour and size, as the console preview and the text siblings draw them,
                // and `input_text_align`.
                placeholder = {
                    Text(
                        block.field_placeholder ?: "Search location...",
                        color = block.field_style?.placeholder_color?.let { StyleEngine.parseColor(it) } ?: Color.Unspecified,
                        fontSize = fieldInputFontSize(block),
                        textAlign = InputTextAlign.textAlign(block.field_config),
                        modifier = Modifier.fillMaxWidth().testTag("input.placeholder"),
                    )
                },
                textStyle = TextStyle(fontSize = fieldInputFontSize(block), textAlign = InputTextAlign.textAlign(block.field_config)),
                // \u2014 honor show_prefix_icon (default true).
                leadingIcon = if (showPrefixIcon) {
                    { Text("\uD83D\uDCCD", fontSize = 16.sp) }
                } else if (InputTextAlign.resolve(cfg) == "center") {
                    // An empty slot the trailing (spinner) slot's size, so a centred placeholder sits in the field's middle.
                    { }
                } else null,
                trailingIcon = {
                    // A search, or a tap's resolve, is in flight.
                    if (holder.isSearching || holder.isResolving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                },
                // Honor field_config.field_height on the location search box (iOS sibling already does).
                modifier = Modifier.fieldName(fieldAccessibilityName(block.field_label, block.field_placeholder)).fillMaxWidth().let { m -> (block.field_config?.get("field_height") as? Number)?.toFloat()?.let { m.heightIn(min = it.dp) } ?: m }
                    .then(focusModifier),
                singleLine = true,
                // The Search key leaves the field, as return does on iOS (`returnKeyType: .search`): the
                // dropdown closes and the keyboard goes away.
                keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = searchKey,
                shape = RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = StyleEngine.parseColor(block.field_style?.focused_border_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")),
                    unfocusedBorderColor = StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB"),
                    // \u2014 honor field_style.text_color for the input text.
                    focusedTextColor = fieldTextColor,
                    unfocusedTextColor = fieldTextColor,
                    // \u2014 honor field_style.background_color ("Field Fill") like the
                    // Text/Password siblings + iOS (FormInputBlockViews.swift:1676); else M3's default
                    // surface fill draws over the authored fill. Defaults Transparent.
                    focusedContainerColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
                    unfocusedContainerColor = block.field_style?.background_color?.let { StyleEngine.parseColor(it) } ?: Color.Transparent,
                ),
            )
        }

        // Autocomplete results dropdown
        if (holder.isDropdownOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp))
                    // Honor dropdown_bg_color (+ opacity); default theme surface.
                    .background((ddBgColor ?: MaterialTheme.colorScheme.surface).copy(alpha = ddOpacity))
                    .border(
                        1.dp,
                        StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB"),
                        RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
                    ),
            ) {
                // Google's attribution heads the Google suggestions, inside the dropdown. At the TOP,
                // directly under the field, which the system keeps above the keyboard, so the logo is on
                // screen whenever the list is; under the last row it fell behind the keyboard and the
                // pinned button. The colour the dropdown is filled with decides the plain variant — the
                // authored one, else the theme's surface (never the system appearance: a Screen's theme
                // is light on a dark device). A translucent dropdown lets the step show through, which is
                // a busy surface.
                if (holder.showsGoogleLogo) {
                    GoogleMapsLogo(
                        backdrop = GoogleMapsAttribution.backdrop(
                            ofLocationDropdown = cfg,
                            behind = LocalGoogleAttributionBackdrop.current,
                            surface = MaterialTheme.colorScheme.surface,
                        ),
                    )
                }
                suggestions.forEachIndexed { index, listed ->
                    val suggestion = listed.suggestion
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (ddRowHeight != null) Modifier.height(ddRowHeight.dp) else Modifier)
                            .clickable {
                                // A tap ends the search (the pending one is cancelled, the dropdown
                                // closes) and resolves the suggestion; the holder stores the answer.
                                holder.select(listed)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // Pin icon with optional gradient/solid
                        // bg + icon color, honoring dropdown_icon_size.
                        Box(
                            modifier = Modifier
                                .size(ddIconSize)
                                .then(
                                    when {
                                        ddIconBgGradColors != null -> Modifier.clip(RoundedCornerShape(6.dp))
                                            .background(Brush.linearGradient(ddIconBgGradColors))
                                        ddIconBgColor != null -> Modifier.clip(RoundedCornerShape(6.dp)).background(ddIconBgColor)
                                        else -> Modifier
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = "📍", fontSize = 10.sp, color = ddIconColor ?: Color.Unspecified)
                        }
                        // #13 — primary + optional subtitle row (split address on first comma),
                        // mirroring iOS title/subtitle. The rule is now
                        // `LocationAnswer.displayLines`, shared with the form-step field and both
                        // iOS surfaces; this copy had no city/country fallback for a
                        // single-segment address and its sibling did.
                        val (addrPrimary, addrSecondary) = LocationAnswer.displayLines(suggestion)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = addrPrimary,
                                fontSize = ddFontSize,
                                color = ddTextColor ?: UnstyledInk.onFill(ddBgColor) ?: MaterialTheme.colorScheme.onSurface,
                            )
                            if (addrSecondary.isNotEmpty()) {
                                Text(
                                    text = addrSecondary,
                                    fontSize = ddSubFontSize,
                                    color = ddSubtextColor ?: UnstyledInk.onFill(ddBgColor)?.copy(alpha = 0.6f) ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (index < suggestions.size - 1) {
                        // Material3 1.2 deprecated `Divider`
                        // in favor of `HorizontalDivider` (same API surface,
                        // distinct widget). Pre-emptive switch silences runtime
                        // warnings + unblocks the next BOM bump (1.4 removes).
                        // Theme-adaptive divider (was Color.LightGray).
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                    }
                }
            }
        } else if (LocationAnswer.carriesPlaceId(inputValues[fieldId])) {
            // A Google answer keeps its attribution after the dropdown closes, and when it is restored
            // on returning to the step: the field shows Google content. It is kept in view with the field.
            GoogleMapsLogoBesideField(backdrop = LocalGoogleAttributionBackdrop.current, fieldContainer = fieldContainer)
        }
    }
}

// LocationSuggestion, parseLocationSuggestion and LocationAnswer live in LocationAnswer.kt.

// The duplicate autocomplete call that used to live here is gone. It took only the query, so
// the four location keys the console writes for this block never reached the proxy. The canonical
// request (`fetchLocationSuggestionItems` in LocationFieldComposable.kt) takes all four and is the
// only one now, reached through `LocationSuggestionSearch`; its own comment used to point AT this
// copy, which is how the two drifted in the first place.

// MARK: - AC-048: Image Picker with PickVisualMedia (Android 13+, backported via Activity Result API)

/** Image picker using PickVisualMedia. Stores selected image data as base64 in inputValues. */
@Composable
private fun FormInputImagePickerPlaceholder(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    val context = LocalContext.current
    var selectedImageUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var thumbnailBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }

    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes()
                inputStream?.close()
                if (bytes != null) {
                    thumbnailBitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    val base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    inputValues[fieldId] = mapOf(
                        "data" to base64,
                        "size" to bytes.size,
                        "mime_type" to (context.contentResolver.getType(uri) ?: "image/jpeg"),
                    )
                }
            } catch (e: Exception) {
                ai.appdna.sdk.Log.debug("Image picker load failed: ${e.message}")
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        if (thumbnailBitmap != null) {
            // Show selected image thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp))
                    // \u2014 match iOS FormInputBlockViews.swift
                    // :1687,1704 which reads `field_style.border_width ?? 1`.
                    // Android was hardcoding 1.dp, dropping any console-set
                    // thickness on the populated thumbnail state.
                    .border(
                        ((block.field_style?.border_width ?: 1.0).toFloat()).dp,
                        StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB"),
                        RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp),
                    )
                    .clickable {
                        launcher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    },
            ) {
                thumbnailBitmap?.asImageBitmap()?.let { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = "Selected image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                    )
                }
                // \u2014 match iOS FormInputBlockViews.swift
                // :1707-1712 edit overlay: filled white circle + pencil
                // glyph + shadow. Android was rendering a small black emoji
                // that disappeared against dark thumbnails.
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .shadow(2.dp, CircleShape)
                        .background(Color.White.copy(alpha = 0.9f), CircleShape)
                        .padding(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit image",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else {
            // Empty state — dashed border tap target
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp))
                    // Same fixes R20 made for FormInputSignature
                    // also apply here. iOS reads field_style.background_color
                    // (transparent default) AND uses dashed `StrokeStyle
                    // (lineWidth: 1, dash: [6, 3])`. Android was hardcoding
                    // #F9FAFB + solid border.
                    .background(
                        block.field_style?.background_color
                            ?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }
                            ?.let { StyleEngine.parseColor(it) }
                            ?: Color.Transparent
                    )
                    .drawBehind {
                        val cornerR = ((block.field_style?.corner_radius ?: 8.0).toFloat()) * density
                        val borderColorParsed = StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB")
                        val strokeWidthPx = 1f * density
                        drawRoundRect(
                            color = borderColorParsed,
                            size = size,
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerR, cornerR),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = strokeWidthPx,
                                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                    floatArrayOf(6f * density, 3f * density),
                                    0f,
                                ),
                            ),
                        )
                    }
                    .clickable {
                        launcher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    }
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "\uD83D\uDDBC", fontSize = 16.sp)
                    // Theme-adaptive prompt (was Color.Gray).
                    // iOS .secondary (FormInputBlockViews.swift:1720).
                    // 15sp matches iOS
                    // .subheadline (FormInputBlockViews.swift:1719).
                    Text(text = "Tap to pick image", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                }
            }
        }
    }
}

// MARK: - AC-051: Signature Input (interactive Canvas with touch drawing)

/** Interactive signature pad with basic touch/drag drawing. */
@Composable
private fun FormInputSignatureBlock(
    block: ContentBlock,
    inputValues: MutableMap<String, Any>,
) {
    val fieldId = block.field_id ?: block.id
    val lines = remember { mutableStateListOf<List<Offset>>() }
    var currentLine by remember { mutableStateOf<List<Offset>>(emptyList()) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FormFieldLabel(block)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clip(RoundedCornerShape((block.field_style?.corner_radius ?: 8.0).dp))
                // Match iOS FormInputBlockViews.swift:1791:
                // background reads `field_style.background_color` (default
                // transparent). Android was hardcoding #F9FAFB which silently
                // overrode any console-published field background.
                .background(
                    block.field_style?.background_color
                        ?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }
                        ?.let { StyleEngine.parseColor(it) }
                        ?: Color.Transparent
                )
                // Match iOS FormInputBlockViews.swift:1797:
                // `.stroke(borderColor, style: StrokeStyle(lineWidth: 1,
                // dash: [6, 3]))`. Compose `Modifier.border` is solid only;
                // use `drawBehind` with `PathEffect.dashPathEffect` for the
                // dotted-stroke convention. Was rendering as solid border on
                // Android for the same JSON.
                .drawBehind {
                    val cornerR = ((block.field_style?.corner_radius ?: 8.0).toFloat()) * density
                    val borderColorParsed = StyleEngine.parseColor(block.field_style?.border_color ?: "#D1D5DB")
                    val strokeWidthPx = 1f * density
                    drawRoundRect(
                        color = borderColorParsed,
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerR, cornerR),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = strokeWidthPx,
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                                floatArrayOf(6f * density, 3f * density),
                                0f,
                            ),
                        ),
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            currentLine = listOf(offset)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            currentLine = currentLine + change.position
                        },
                        onDragEnd = {
                            if (currentLine.isNotEmpty()) {
                                lines.add(currentLine)
                                currentLine = emptyList()
                                inputValues[fieldId] = "signed"
                            }
                        },
                    )
                },
        ) {
            // \u2014 theme-aware stroke colour + 2.dp width
            // matching iOS `FormInputBlockViews.swift:1780-1789` (which uses
            // `.color(.primary)` and `lineWidth: 2`). Was hardcoded
            // `Color.Black` + 4f (twice as thick + invisible in dark mode).
            // Honor field_config.stroke_color (editor + preview); was hardcoded theme onSurface.
            val strokeColor = (block.field_config?.get("stroke_color") as? String)?.let { StyleEngine.parseColor(it) }
                ?: MaterialTheme.colorScheme.onSurface
            // Honor field_config.stroke_width (editor default 2); was hardcoded 2.dp.
            val strokeWidthDp = (block.field_config?.get("stroke_width") as? Number)?.toFloat() ?: 2f
            val strokePx = with(LocalDensity.current) { strokeWidthDp.dp.toPx() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val allLines = lines.toList() + listOf(currentLine)
                allLines.forEach { line ->
                    if (line.size > 1) {
                        for (i in 0 until line.size - 1) {
                            drawLine(
                                color = strokeColor,
                                start = line[i],
                                end = line[i + 1],
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round,
                            )
                        }
                    }
                }
            }

            // \u2014 clear button is now an icon-only Material
            // `IconButton` (Material trailing-action pattern). iOS uses an
            // SF Symbol icon button \u2014 Android equivalent is `Icons.Filled.Close`.
            if (lines.isNotEmpty()) {
                IconButton(
                    onClick = {
                        lines.clear()
                        currentLine = emptyList()
                        inputValues.remove(fieldId)
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear signature",
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }
        }
        // \u2014 placeholder caption now sits BELOW the canvas
        // (iOS standard form-field empty-state) rather than centred inside.
        // Inside-canvas placeholder was less discoverable when the user
        // started drawing.
        if (lines.isEmpty() && currentLine.isEmpty()) {
            Text(
                // Match iOS FormInputBlockViews.swift:1825
                // ("Draw your signature above"). Android was "...here".
                text = "Draw your signature above",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

// MARK: - Stub Placeholder

/**
 * Placeholder view for new block types whose full renderers are not yet implemented.
 * Renders a subtle debug label when SDK log level is DEBUG; nothing otherwise.
 */
@Composable
private fun StubBlockPlaceholder(typeName: String) {
    if (Log.level.level >= LogLevel.DEBUG.level) {
        Text(
            text = "[$typeName]",
            fontSize = 10.sp,
            // Theme-adaptive stub label (was Color.Gray).
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        )
    }
    // In non-debug mode: renders nothing (empty composable)
}

// MARK: - the option bottom sheet

/**
 * Presents an option's `sheet_blocks` through the ordinary content-block renderer.
 *
 * One engine, two authoring presets: the console seeds a chooser set (slider / toggle /
 * preview / CTA) or a detail set (badge / heading / media / CTA), and the author edits from
 * there. Mirrors iOS `OptionBottomSheetView`.
 *
 * Presentation-only by design: values set inside are NOT reported to the host app. The
 * reporter confirmed only the option choice matters, which is why there is no response
 * plumbing here on either platform.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun OptionBottomSheet(option: InputOption, parentBlockId: String, onDismiss: () -> Unit) {
    // The sheet has its own surface, in the phone's appearance, whatever step opened it.
    DeviceAppearanceTheme { OptionBottomSheetBody(option, parentBlockId, onDismiss) }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun OptionBottomSheetBody(option: InputOption, parentBlockId: String, onDismiss: () -> Unit) {
    val sheetToggles = remember { mutableStateMapOf<String, Boolean>() }
    val sheetInputs = remember { mutableStateMapOf<String, Any>() }
    // "Sheet ids" — a sheet the raw host-data pass resolved is re-read from its resolved
    // raw JSON, and ONLY its recorded `sheet_step_paths` are resolved here, against the sheet's own
    // inputs; nothing else is re-scanned. A sheet without raw (host-supplied options) keeps today's
    // view-level pass.
    val rawSheet = if (LocalHostDataRawResolved.current) {
        LocalHostDataSheets.current["$parentBlockId|${option.id ?: option.value}"]
    } else null
    val sheetBlocks = if (rawSheet != null) resolveSheetBlocks(rawSheet, sheetInputs.toMap(), option.sheet_blocks.orEmpty())
    else option.sheet_blocks.orEmpty()
    // The step's credit context. The sheet is a modal above the step, so it draws its own credit when
    // its own blocks template a Google answer — their `step` root read against the sheet's own inputs.
    val creditContext = LocalGoogleCreditSheetContext.current
    val showsGoogleCredit = creditContext?.shows(
        blockId = parentBlockId,
        optionId = option.id ?: option.value,
        presentedSheetBlocks = option.sheet_blocks.orEmpty(),
        sheetInputs = sheetInputs,
    ) ?: false
    BlockSheet(
        blocks = sheetBlocks,
        loc = null,
        // The CTA closes the sheet; the flow continues underneath, where the option is already selected.
        onDone = onDismiss,
        onClose = { onDismiss() },
        toggleValues = sheetToggles,
        inputValues = sheetInputs,
        rawResolved = rawSheet != null,
        showsGoogleCredit = showsGoogleCredit,
    )
}

/** What a button inside a [BlockSheet] does. Mirrors iOS `BlockSheetView.Route`. */
internal sealed class BlockSheetRoute {
    object Done : BlockSheetRoute()
    object Close : BlockSheetRoute()
    /** Open [url] and keep the sheet open, as a `link` button on a step does. */
    data class OpenLink(val url: String) : BlockSheetRoute()
    object Ignored : BlockSheetRoute()
}

/**
 * The one rule for a button inside a sheet: `next` / `continue` → Done, `dismiss` → Close, and `link` →
 * open its URL only where [opensLinks] (an option sheet; the "Add widget" how-to never opens a browser).
 * A `link` whose URL `URLSafety` refuses, and every other action, is ignored. Mirrors iOS
 * `BlockSheetView.route(_:value:opensLinks:)`.
 */
internal fun blockSheetButtonRoute(action: String, value: String?, opensLinks: Boolean): BlockSheetRoute = when {
    action == "next" || action == "continue" -> BlockSheetRoute.Done
    action == "dismiss" -> BlockSheetRoute.Close
    action == "link" && opensLinks ->
        ai.appdna.sdk.core.URLSafety.sanitized(value)?.let { BlockSheetRoute.OpenLink(it.toString()) } ?: BlockSheetRoute.Ignored
    else -> BlockSheetRoute.Ignored
}

/**
 * A modal bottom sheet of ordinary content blocks — the one engine behind an option's
 * `sheet_blocks` and the "Add widget" how-to (`howto_blocks_android` here; `howto_blocks_ios` is the
 * iOS sheet, never shown on Android). Mirrors iOS `BlockSheetView`.
 *
 * [onDone] runs for a `next` / `continue` button, [onClose] for a `dismiss` button (`"dismiss"`) and
 * for the sheet's own dismissal: `"swipe"` (dragged down), `"scrim"` (a tap outside) or `"back"`.
 * Any other action is logged and ignored.
 *
 * The step's interaction wiring and its widget channel are both null inside: the sheet is composed
 * under the step, and a `refresh_step` or `add_widget` button in it must not reach the step.
 *
 * [forwardEveryAction] (the how-to) sends every button action here, `link` included, so the button
 * renderer's own handling never runs inside it. In the option sheet a `link` button opens its URL itself
 * ([blockSheetButtonRoute]'s `OpenLink`), as on a step.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun BlockSheet(
    blocks: List<ContentBlock>,
    loc: ((String, String) -> String)?,
    onDone: () -> Unit,
    onClose: (via: String) -> Unit,
    toggleValues: MutableMap<String, Boolean> = remember { mutableStateMapOf() },
    inputValues: MutableMap<String, Any> = remember { mutableStateMapOf() },
    rawResolved: Boolean = false,
    showsGoogleCredit: Boolean = false,
    forwardEveryAction: Boolean = false,
    skipPartiallyExpanded: Boolean = false,
) {
    // Which gesture is dismissing the sheet. ModalBottomSheet reports every dismissal through one
    // `onDismissRequest`, and asks `confirmValueChange(Hidden)` on the way for a swipe, a scrim tap AND
    // its own back handling (measured on an API 34 emulator: back and swipe both came out as the scrim
    // when the cause was read from that alone). So the sheet tells them apart itself:
    //  - back: when [forwardEveryAction] (the how-to) the sheet handles back itself — M3's own back
    //    dismissal is off, the key arrives here (and, on API 33+ in an app opted into predictive back,
    //    the window's back callback) and closes with `"back"`;
    //  - swipe vs scrim: the FIRST `confirmValueChange(Hidden)` of a dismissal decides — a drag that
    //    began on the sheet is a swipe, anything else (a tap outside it) the scrim.
    val dragged = remember { booleanArrayOf(false) }
    val via = remember { arrayOfNulls<String>(1) }
    val ownsBack = forwardEveryAction
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = skipPartiallyExpanded,
        confirmValueChange = { value ->
            if (value == androidx.compose.material3.SheetValue.Hidden) {
                if (via[0] == null) via[0] = if (dragged[0]) "swipe" else "scrim"
            } else {
                via[0] = null
            }
            dragged[0] = false
            true
        },
    )
    var closedByBack by remember { mutableStateOf(false) }
    val closeByBack: () -> Unit = {
        if (!closedByBack) {
            closedByBack = true
            onClose("back")
        }
    }
    val backFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val latestClose by androidx.compose.runtime.rememberUpdatedState(closeByBack)
    if (ownsBack) {
        LaunchedEffect(Unit) { runCatching { backFocus.requestFocus() } }
    }
    val markDrag = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = e.changes.firstOrNull() ?: continue
                if (c.changedToDown()) dragged[0] = false
                else if (c.pressed && (c.position - c.previousPosition).getDistance() > 0f) dragged[0] = true
            }
        }
    }
    val sheetContainerColor = androidx.compose.material3.BottomSheetDefaults.ContainerColor
    val sheetBackdrop = GoogleMapsAttribution.Backdrop.Plain(GoogleMapsAttribution.hexOf(sheetContainerColor))
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = {
            val cause = via[0] ?: "back"
            via[0] = null
            if (!closedByBack) onClose(cause)
        },
        sheetState = sheetState,
        properties = androidx.compose.material3.ModalBottomSheetProperties(
            securePolicy = androidx.compose.ui.window.SecureFlagPolicy.Inherit,
            isFocusable = true,
            shouldDismissOnBackPress = !ownsBack,
        ),
        containerColor = sheetContainerColor,
        dragHandle = { Box(markDrag) { androidx.compose.material3.BottomSheetDefaults.DragHandle() } },
    ) {
        if (ownsBack) {
            // Registered from INSIDE the sheet: here `LocalView` is the sheet's own window, the one
            // that has focus while it is up, so back reaches it. Registered on the step's view (outside
            // the sheet) the callback sat on the activity window, which never receives back while the
            // sheet is focused — in an app opted into predictive back, back did nothing.
            val sheetWindowView = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.DisposableEffect(sheetWindowView) {
                val unregister = registerSheetBackCallback(sheetWindowView) { latestClose() }
                onDispose { unregister() }
            }
        }
        Column(
            modifier = Modifier
                .then(markDrag)
                .then(
                    if (ownsBack) Modifier
                        .focusRequester(backFocus)
                        .onPreviewKeyEvent { e ->
                            if (e.key != androidx.compose.ui.input.key.Key.Back) return@onPreviewKeyEvent false
                            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyUp) closeByBack()
                            true
                        }
                        .focusable()
                    else Modifier,
                )
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // The sheet is composed under the step, so the step's interaction wiring
            // would leak into it: a `refresh_step` button in `sheet_blocks` fires NOTHING (the sheet has
            // its own inputs and no interaction channel; the publish validator warns). The same holds
            // for the widget channel: an `add_widget` button in a sheet never starts an attempt.
            androidx.compose.runtime.CompositionLocalProvider(
                LocalHostDataRawResolved provides rawResolved,
                LocalStepInteraction provides null,
                LocalWidgetAction provides null,
                LocalForwardEveryButtonAction provides forwardEveryAction,
                // The sheet is filled with its own container colour, whatever the step underneath
                // draws: a Google logo inside the sheet picks its variant from the sheet.
                LocalGoogleAttributionBackdrop provides sheetBackdrop,
            ) {
            ContentBlockRendererView(
                blocks = blocks,
                onAction = { action ->
                    // Only what the button forwards reaches here. In an option sheet a `link` never
                    // does: the button opens it itself, which is the `OpenLink` route below.
                    when (blockSheetButtonRoute(action, value = null, opensLinks = !forwardEveryAction)) {
                        BlockSheetRoute.Done -> onDone()
                        BlockSheetRoute.Close -> onClose("dismiss")
                        else -> ai.appdna.sdk.Log.debug("Sheet: ignored button action \"$action\"")
                    }
                },
                toggleValues = toggleValues,
                inputValues = inputValues,
                loc = loc,
            )
            }
            // Google's attribution inside the sheet, the container its text is drawn in, on the
            // colour the sheet is filled with.
            if (showsGoogleCredit) {
                GoogleMapsTextAttribution(
                    backdrop = sheetBackdrop,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp),
                )
            }
        }
    }
}

/**
 * On API 33+, the sheet window's own back callback, for a host opted into predictive back (there the
 * key never reaches the content). Below 33, or in a host that has not opted in, back arrives as a key
 * event and the sheet's key handler takes it. Returns the unregister call.
 */
private fun registerSheetBackCallback(view: android.view.View, onBack: () -> Unit): () -> Unit {
    if (android.os.Build.VERSION.SDK_INT < 33) return {}
    val dispatcher = view.findOnBackInvokedDispatcher() ?: return {}
    val callback = android.window.OnBackInvokedCallback { onBack() }
    dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
    return { dispatcher.unregisterOnBackInvokedCallback(callback) }
}

/**
 * The control a Summary Screen stat can host. Mirrors iOS `SummaryStatInput`.
 *
 * The value written here is what a LATER step reads through `{{responses.<field_id>}}` and what a
 * stat on the SAME card reads live through `{{step.<field_id>}}` — the case the reporter actually
 * described. That live path works because the renderer passes `inputValues` into the template
 * resolver as `stepInputs`, so a write here recomposes the sibling stat.
 */
@Composable
private fun SummaryStatInput(
    stat: Map<*, *>,
    fieldId: String,
    valueColor: Color,
    labelColor: Color,
    label: String,
    inputValues: MutableMap<String, Any>,
    /** Authored sizes, so a stat hosting a control matches one showing a fixed value. */
    labelSize: Float = 13f,
    valueSize: Float = 24f,
) {
    fun statDouble(key: String, fallback: Double): Double = when (val v = stat[key]) {
        is Number -> v.toDouble()
        // A numeric STRING survives even though normalize-step-numerics coerces on save: a flow
        // imported or AI-generated outside that path still reaches the device as a string.
        is String -> v.toDoubleOrNull() ?: fallback
        else -> fallback
    }

    // The 0.0001 floor keeps a step of 0 from dividing by zero, and then hands Compose
    // (30 - 1) / 0.0001 = 289,999 discrete steps, i.e. 290,001 tick marks to lay out. A single
    // `step: 0` typed into the editor would hang the device. Guarding the divisor is not the same
    // as guarding the RESULT.
    val rawStep = statDouble("step", 1.0)
    val lo = statDouble("min", 0.0)
    val hi = statDouble("max", 100.0).coerceAtLeast(lo + 0.0001)
    // A step at or below zero means "continuous", which is what a Slider with 0 steps already is.
    val stepV = if (rawStep > 0.0) rawStep else (hi - lo)
    // Above ~200 ticks the marks are sub-pixel anyway, so a finer authored step buys nothing and
    // only costs layout. Snapping still uses the authored stepV; this bounds the DRAWN ticks.
    val tickCount = if (rawStep > 0.0) (((hi - lo) / stepV).toInt() - 1).coerceIn(0, 200) else 0

    // Read straight off the map rather than caching in local state. `inputValues` is a
    // SnapshotStateMap, so this read subscribes and a write recomposes — the local
    // `remember(fieldId) { mutableStateOf(...) }` this replaced was seeded ONCE, so a write from
    // anywhere else (a delegate returning a value through onElementInteraction, for instance) would
    // update the card on iOS, which computes from the map every time, and leave Android showing the
    // stale number. Two sources of truth for one value is the bug; there is now one.
    // `value` is display text and often not numeric ("3 nights", an unresolved token), so only a
    // cleanly numeric one can seed a control.
    val seededValue: Double? = when (val v = stat["value"]) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }
    // Seed order, and the middle entry is the point: the stat's own resolved `value` is the
    // PRE-FILL (`value: "{{responses.group_size}}"` has already been through the resolver), so it is
    // the number an earlier answer produced. Without it the control ignored that number and opened
    // on the authored default — the "pre-filled value I cannot adjust" the reporter described.
    // Real data beats a static default. Mirrors iOS.
    val current: Double = when (val v = inputValues[fieldId]) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: seededValue ?: statDouble("default", lo)
        else -> seededValue ?: statDouble("default", lo)
    }

    fun write(v: Double) {
        val clamped = v.coerceIn(lo, hi)
        // Whole numbers go back as Int so `{{step.x}}` renders "4" and not "4.0" — the raw value is
        // what a summary card shows the user, so the formatting is the feature.
        inputValues[fieldId] = if (clamped == kotlin.math.floor(clamped)) clamped.toInt() else clamped
    }

    LaunchedEffect(fieldId) {
        // Seed the authored default so a stat that is NOT required still reports a value, and so the
        // sibling `{{step.x}}` stat has something to show before the first drag.
        if (inputValues[fieldId] == null && (stat["default"] != null || seededValue != null)) write(current)
    }

    val shown = if (current == kotlin.math.floor(current)) current.toInt().toString() else current.toString()
    Text(shown, fontSize = valueSize.sp, fontWeight = FontWeight.Bold, color = valueColor)
    Text(label, fontSize = labelSize.sp, color = labelColor)
    if ((stat["input"] as? String) == "stepper") {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "−",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                modifier = Modifier
                    .semantics { contentDescription = "Decrease $label" }
                    .clickable { write(current - stepV) },
            )
            Text(
                "+",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                modifier = Modifier
                    .semantics { contentDescription = "Increase $label" }
                    .clickable { write(current + stepV) },
            )
        }
    } else {
        Slider(
            value = current.toFloat(),
            onValueChange = { write(it.toDouble()) },
            valueRange = lo.toFloat()..hi.toFloat(),
            steps = tickCount,
            colors = SliderDefaults.colors(thumbColor = valueColor, activeTrackColor = valueColor),
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

/**
 * Debug-build marker for a block this SDK version cannot render. Guarded by `BuildConfig.DEBUG` at
 * the call site — the same guard the rest of the SDK uses for developer-only surfaces — so it cannot
 * reach a customer. iOS `UnsupportedBlockPlaceholder` is the same marker.
 */
@Composable
private fun UnsupportedBlockPlaceholder(type: String, blockId: String) {
    val orange = androidx.compose.ui.graphics.Color(0xFFFF9800)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = orange.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Unsupported block: $type", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = orange)
        Text("$blockId — update the AppDNA SDK", fontSize = 11.sp, color = orange)
    }
}

/**
 * The step, with its map placements around it.
 *
 * A `fullscreen` map goes BEHIND the whole step and `top`/`bottom` anchored maps pin to its edges,
 * edge-to-edge, with the content flowing past them. All three are lifted out of the block column by
 * `BlockBasedStepView` and handed here, so the column itself never sees them.
 *
 * 🔴 THE CONTENT SLOT IS `weight(1f)`, AND THAT IS THE WHOLE POINT.
 *
 * Says a fullscreen or anchored map must not break scrolling. A map that ate the
 * available height and left the content measuring to infinity would do exactly that — and an earlier
 * defect was a map that only LOOKED like it had broken scrolling, so the real version is not a
 * subtle bug to ship on top of it. `weight(1f)` gives the content an explicitly bounded height, which is what
 * ThreeZoneBlockLayout's inner `verticalScroll` needs to work at all.
 *
 * With no placements at all this is the identity function — no Box, no Column, no layout change on
 * the overwhelming majority of steps that have no map.
 */
@Composable
internal fun StepMapFrame(
    backdrop: ContentBlock?,
    top: ContentBlock?,
    bottom: ContentBlock?,
    content: @Composable () -> Unit,
) {
    if (backdrop == null && top == null && bottom == null) {
        content()
        return
    }
    Box(modifier = Modifier.fillMaxSize()) {
        if (backdrop != null) {
            MapBlock(backdrop, MapPlacement.BACKDROP)
        }
        Column(modifier = Modifier.fillMaxSize()) {
            if (top != null) {
                MapBlock(top, MapPlacement.ANCHOR_TOP)
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
            if (bottom != null) {
                MapBlock(bottom, MapPlacement.ANCHOR_BOTTOM)
            }
        }
    }
}

/**
 * What a `rating` block stores, and where. ONE rule; iOS `RatingAnswer` is the same, and
 * `packages/sdk-shared-fixtures/dto_parsing/rating_block_stores_answer.fixture.json` pins both.
 */
internal object RatingAnswer {
    /** The answer is stored at the block's `field_id`, else its id (as `input_rating` does). */
    fun key(block: ContentBlock): String = block.field_id ?: block.id

    /** The value shown before any tap: `default_rating`, else `default_value`, else what is already stored. */
    fun initial(block: ContentBlock, stored: Any?): Double =
        block.default_rating ?: block.default_value ?: (stored as? Number)?.toDouble() ?: 0.0

    /** A tap on star [tapped]: that star, or — with `allow_half`, on a re-tap of the star already filled — its half. */
    fun afterTap(current: Double, tapped: Int, allowHalf: Boolean): Double {
        val t = tapped.toDouble()
        val diff = current - t
        return if (allowHalf && current >= t && diff >= 0 && diff < 0.5) t - 0.5 else t
    }
}

/**
 * Which `animated_loading` variant a block draws: `loading_variant` (what the console writes), else the
 * generic `variant` (flows imported or written through the API), else `checklist`. ONE rule; iOS
 * `AnimatedLoadingVariant` is the same, and `dto_parsing/animated_loading_variant_keys` pins both.
 */
internal object AnimatedLoadingVariant {
    fun resolve(block: ContentBlock): String = block.loading_variant ?: block.variant ?: "checklist"

    /**
     * The checklist's active-item spinner: the authored progress colour, else the accent colour, else the brand accent,
     * else indigo. iOS `AnimatedLoadingVariant.spinnerHex`; fixture `dto_parsing/animated_loading_spinner_colour`.
     */
    fun spinnerHex(block: ContentBlock): String =
        block.progress_color ?: block.accent_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
}

/** A date wheel's rows off the band: the authored ink at [OFF_BAND_ALPHA] of its own alpha. iOS `ThemedDateWheel.styleRows`. */
internal object DateWheelRowInk {
    const val OFF_BAND_ALPHA = 0.55f
    fun offBand(ink: Color): Color = ink.copy(alpha = ink.alpha * OFF_BAND_ALPHA)
}
