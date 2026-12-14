package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.core.StyleEngine

/**
 * flows10 — THE ONBOARDING HOST'S TOP CHROME, resolved once: where the progress bar sits, how thick it is, the
 * back control's label and disc, the nav row's trailing accessory and its centred logo.
 *
 * Every key is optional and its absence resolves to the chrome that shipped before it existed (the bar above the
 * nav row at 4dp, a bare glyph, nothing else), so no published flow moves. Mirrors iOS `NavChrome`
 * (NavChrome.swift) and the console's `resolveNavChrome` (src/lib/onboarding/nav-chrome.ts); the shared fixture
 * `dto_parsing/onboarding_nav_chrome` holds the three to one answer.
 */
internal data class NavChrome(
    val placement: String,              // top | nav_row | below_nav
    val progressHeight: Double,
    val backLabel: String?,
    val backLabelColor: String?,
    val backLabelSize: Double,
    /** The back glyph's authored colour (a step's own over the flow's); null = the host's ink for the step. */
    val backIconColor: String? = null,
    /** The back control is drawn on a step with nothing to go back to, and closes the flow there. */
    val backOnFirst: Boolean = false,
    val backDiscColor: String?,
    val backDiscSize: Double,
    /** The back arrow's / chevron's line thickness (`icon_stroke_width`); null draws it as before. */
    val backStroke: Double? = null,
    /** The back arrow's / chevron's width (`icon_width`); null draws it as wide as it is high. */
    val backWidth: Double? = null,
    val accessory: Accessory?,
    val logoUrl: String?,
    val logoHeight: Double,
    /** a title centred in the nav row (it takes the logo's place when both are set). */
    val title: Title? = null,
    /** the step's own fill of the continuous bar (0–1, `progress_override`), over (index + 1) / total. */
    val progressFraction: Double? = null,
    /** the lighter strip inside the continuous bar's fill; null = none. */
    val progressHighlight: Highlight? = null,
    /** The bar's distance from the screen's left and right edge (`progress_inset_left` / `_right`); null = the rule's own places. */
    val progressEnds: ProgressEnds? = null,
) {
    /** [height] tall, [top] below the fill's top edge, starting and ending [side] inside the fill (all in dp). */
    data class Highlight(val color: String, val height: Double, val top: Double, val side: Double)
    data class ProgressEnds(val left: Double, val right: Double)
    data class Title(val text: String, val color: String?, val fontSize: Double, val fontWeight: String)

    data class Accessory(
        val type: String,               // step_counter | link | pill | skip
        val text: String,               // {current} / {total} substituted
        val emphasis: String?,
        val textColor: String?,
        val emphasisColor: String?,
        val fontSize: Double,
        val backgroundColor: String?,   // a pill's fill, or an icon button's disc
        val borderColor: String? = null, // an icon button's ring
        val buttonSize: Double? = null,  // an icon button's authored circle diameter (16–64); null = DEFAULT_ICON_BUTTON_SIZE
        val borderWidth: Double? = null, // an icon button's authored ring weight (0.5–6); null = DEFAULT_ICON_RING_WIDTH
        val action: String,             // next | skip | link | go_to_step | dismiss | none
        val actionValue: String?,
    )

    /** The one-line summary the shared fixture compares across the three renderers. */
    val summary: String
        get() {
            fun fmt(n: Double): String =
                if (n == kotlin.math.floor(n)) n.toLong().toString() else (Math.round(n * 100) / 100.0).toString()
            val back = "${backLabel?.let { "$it@${fmt(backLabelSize)}" } ?: "-"}/${backDiscColor?.let { "$it@${fmt(backDiscSize)}" } ?: "-"}"
            val acc = accessory?.let { a ->
                "${a.type}:${a.text}${a.emphasis?.let { "+$it" } ?: ""}@${fmt(a.fontSize)}" +
                    "${a.backgroundColor?.let { "#bg=$it" } ?: ""}${a.borderColor?.let { "#ring=$it" } ?: ""}" +
                    "${a.buttonSize?.let { "#box=${fmt(it)}" } ?: ""}${a.borderWidth?.let { "#rw=${fmt(it)}" } ?: ""}>${a.action}${a.actionValue?.let { "=$it" } ?: ""}"
            } ?: "-"
            val logo = logoUrl?.let { "$it@${fmt(logoHeight)}" } ?: "-"
            val t = title?.let { "${it.text}@${fmt(it.fontSize)}/${it.fontWeight}${it.color?.let { c -> "/c=$c" } ?: ""}" } ?: "-"
            return listOf(placement, fmt(progressHeight), back, acc, logo, t, "ink:${backIconColor ?: "-"},${backLabelColor ?: "-"}").joinToString("|") + (if (backOnFirst) "|first" else "") +
                (progressFraction?.let { "|progress=${fmt(it)}" } ?: "") +
                (progressHighlight?.let { "|hl=${it.color}@${fmt(it.height)}/${fmt(it.top)}/${fmt(it.side)}" } ?: "") +
                (progressEnds?.let { "|ends=${fmt(it.left)}/${fmt(it.right)}" } ?: "")
        }

    companion object {
        const val DEFAULT_PROGRESS_HEIGHT = 4.0
        const val DEFAULT_BACK_LABEL_SIZE = 17.0
        const val DEFAULT_BACK_DISC_SIZE = 40.0
        const val DEFAULT_ACCESSORY_FONT_SIZE = 14.0
        const val DEFAULT_LOGO_HEIGHT = 24.0
        const val DEFAULT_STEP_COUNTER_TEXT = "Step {current} of {total}"
        const val DEFAULT_PILL_BACKGROUND = "#F2F2F7"
        const val DEFAULT_ICON_GLYPH = "\u22EF"
        const val DEFAULT_ICON_SIZE = 18.0
        /** an `icon` button's circle and ring when none is authored (what the host always drew). */
        const val DEFAULT_ICON_BUTTON_SIZE = 32.0
        const val DEFAULT_ICON_RING_WIDTH = 1.5
        const val DEFAULT_TITLE_SIZE = 17.0
        const val DEFAULT_TITLE_WEIGHT = "semibold"

        private fun nonBlank(s: String?): String? = s?.takeIf { it.isNotBlank() }
        private fun positive(v: Double?, fallback: Double): Double = if (v != null && v.isFinite() && v > 0) v else fallback

        fun resolveAccessory(raw: NavAccessory?, stepIndex: Int, totalSteps: Int): Accessory? {
            if (raw == null) return null
            val type = nonBlank(raw.type) ?: return null
            if (type !in listOf("step_counter", "link", "pill", "skip", "icon")) return null
            var text = when (type) {
                "step_counter" -> nonBlank(raw.text) ?: DEFAULT_STEP_COUNTER_TEXT
                "skip" -> nonBlank(raw.text) ?: "Skip"
                "icon" -> nonBlank(raw.text) ?: DEFAULT_ICON_GLYPH
                else -> raw.text ?: ""
            }
            text = text.replace("{current}", (stepIndex + 1).toString())
                .replace("{total}", maxOf(totalSteps, 1).toString())
            val emphasis = if (type == "link") nonBlank(raw.emphasis_text) else null
            if (type == "link" && text.isBlank() && emphasis == null) return null
            if (type == "pill" && text.isBlank()) return null
            val authored = nonBlank(raw.action)
            var action = when {
                type == "step_counter" -> "none"
                authored != null && authored in listOf("next", "skip", "link", "go_to_step", "dismiss") -> authored
                type == "skip" -> "skip"
                else -> "none"
            }
            val value = nonBlank(raw.action_value)
            // An action that needs a target and has none does nothing, rather than guessing one.
            if ((action == "link" || action == "go_to_step") && value == null) action = "none"
            return Accessory(
                type = type,
                text = text,
                emphasis = emphasis,
                textColor = nonBlank(raw.text_color),
                emphasisColor = nonBlank(raw.emphasis_color),
                fontSize = positive(raw.font_size, if (type == "icon") DEFAULT_ICON_SIZE else DEFAULT_ACCESSORY_FONT_SIZE),
                backgroundColor = when (type) {
                    "pill" -> nonBlank(raw.background_color) ?: DEFAULT_PILL_BACKGROUND
                    "icon" -> nonBlank(raw.background_color)
                    else -> null
                },
                borderColor = if (type == "icon") nonBlank(raw.border_color) else null,
                // A JSON number only (a string is null), clamped; icon buttons only.
                buttonSize = if (type == "icon") raw.button_size?.coerceIn(16.0, 64.0) else null,
                borderWidth = if (type == "icon") raw.border_width?.coerceIn(0.5, 6.0) else null,
                action = action,
                actionValue = if (action == "none") null else value,
            )
        }

        /** Unset or out-of-range sizes take the default (a quarter and a fifth of the bar); the strip never leaves the bar. */
        fun resolveHighlight(settings: OnboardingSettings, barHeight: Double): Highlight? {
            val color = nonBlank(settings.progress_highlight_color) ?: return null
            val height = minOf(positive(settings.progress_highlight_height, barHeight / 4), barHeight)
            val top = settings.progress_highlight_top?.takeIf { it.isFinite() && it >= 0 } ?: (barHeight / 5)
            return Highlight(color, height, minOf(top, barHeight - height), barHeight / 2)
        }

        /** The authored ends of the bar: each 0 to 160 (anything else is unset), one alone counting for both sides. */
        fun resolveEnds(settings: OnboardingSettings): ProgressEnds? {
            fun side(v: Double?): Double? = v?.takeIf { it.isFinite() && it in 0.0..160.0 }
            val l = side(settings.progress_inset_left); val r = side(settings.progress_inset_right)
            return if (l == null && r == null) null else ProgressEnds(l ?: r!!, r ?: l!!)
        }

        fun resolve(settings: OnboardingSettings, step: OnboardingStep?, stepIndex: Int, totalSteps: Int): NavChrome {
            val p = settings.progress_placement
            // A step's own `back_button_style` overrides the flow's key by key.
            val own = step?.back_button_style
            val fb = settings.back_button_style
            val bbs = BackButtonStyle(
                icon_size = own?.icon_size ?: fb?.icon_size, icon_color = own?.icon_color ?: fb?.icon_color,
                position = own?.position ?: fb?.position, icon = own?.icon ?: fb?.icon,
                close_on_first = own?.close_on_first ?: fb?.close_on_first, label = own?.label ?: fb?.label,
                label_color = own?.label_color ?: fb?.label_color, label_size = own?.label_size ?: fb?.label_size,
                background_color = own?.background_color ?: fb?.background_color,
                background_size = own?.background_size ?: fb?.background_size,
                show_on_first = own?.show_on_first ?: fb?.show_on_first,
                icon_stroke_width = own?.icon_stroke_width ?: fb?.icon_stroke_width,
                icon_width = own?.icon_width ?: fb?.icon_width,
            )
            return NavChrome(
                placement = if (p == "nav_row" || p == "below_nav") p else "top",
                progressHeight = positive(settings.progress_height, DEFAULT_PROGRESS_HEIGHT),
                progressHighlight = resolveHighlight(settings, positive(settings.progress_height, DEFAULT_PROGRESS_HEIGHT)),
                progressEnds = resolveEnds(settings),
                backLabel = nonBlank(bbs.label)?.trim(),
                backLabelColor = nonBlank(bbs.label_color),
                backLabelSize = positive(bbs.label_size, DEFAULT_BACK_LABEL_SIZE),
                backIconColor = nonBlank(bbs.icon_color),
                backOnFirst = bbs.show_on_first == true,
                backDiscColor = nonBlank(bbs.background_color),
                backDiscSize = positive(bbs.background_size, DEFAULT_BACK_DISC_SIZE),
                backStroke = NavBackGlyph.stroke(bbs.icon_stroke_width),
                backWidth = NavBackGlyph.width(bbs.icon_width),
                accessory = resolveAccessory(step?.nav_accessory ?: settings.nav_accessory, stepIndex, totalSteps),
                logoUrl = if (step?.hide_nav_logo == true) null else nonBlank(settings.nav_logo_url),
                logoHeight = positive(settings.nav_logo_height, DEFAULT_LOGO_HEIGHT),
                title = resolveTitle(step?.nav_title ?: settings.nav_title, stepIndex, totalSteps),
                progressFraction = resolveProgressOverride(step?.progress_override),
            )
        }

        /** a step's `progress_override`: a finite number clamped to 0–1; null (absent or not a number) = no override. */
        fun resolveProgressOverride(raw: Double?): Double? = raw?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0)

        /** 400 and below → regular, 500 → medium, 600 → semibold, 700 and above → bold. */
        fun titleWeightOfNumber(n: Int): String = when {
            n >= 700 -> "bold"
            n >= 600 -> "semibold"
            n >= 500 -> "medium"
            else -> "regular"
        }

        /** a blank text draws no title, so a step can hide the flow's with `{ "text": "" }`. */
        fun resolveTitle(raw: NavTitle?, stepIndex: Int, totalSteps: Int): Title? {
            val text = nonBlank(raw?.text) ?: return null
            val w = nonBlank(raw?.font_weight)?.let { v ->
                v.toIntOrNull()?.let { titleWeightOfNumber(it) } ?: v.takeIf { it in listOf("regular", "medium", "semibold", "bold") }
            }
            return Title(
                text = text.replace("{current}", (stepIndex + 1).toString()).replace("{total}", maxOf(totalSteps, 1).toString()),
                color = nonBlank(raw?.color),
                fontSize = positive(raw?.font_size, DEFAULT_TITLE_SIZE),
                fontWeight = w ?: DEFAULT_TITLE_WEIGHT,
            )
        }
    }
}

/** The back control's face: the glyph (optionally inside a filled disc) and an optional label beside it. */
@Composable
internal fun NavBackFace(chrome: NavChrome, glyph: String, color: Color, size: TextUnit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val disc = chrome.backDiscColor
        if (disc != null) {
            Box(
                modifier = Modifier
                    .size(chrome.backDiscSize.dp)
                    .clip(CircleShape)
                    .background(StyleEngine.parseColor(disc)),
                contentAlignment = Alignment.Center,
            ) { NavGlyph(glyph, color, size, chrome.backStroke, chrome.backWidth) }
        } else {
            NavGlyph(glyph, color, size, chrome.backStroke, chrome.backWidth)
        }
        chrome.backLabel?.let { label ->
            Text(
                text = label,
                fontSize = chrome.backLabelSize.sp,
                color = chrome.backLabelColor?.let { StyleEngine.parseColor(it) } ?: color,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * The nav row's trailing accessory. [plainInk] is the unstyled text colour on this step's backdrop; [accent] is
 * the brand / progress colour an emphasised run and Skip default to.
 */
@Composable
internal fun NavAccessoryFace(accessory: NavChrome.Accessory, plainInk: Color, accent: Color, modifier: Modifier = Modifier) {
    val size = accessory.fontSize.sp
    val textColor = accessory.textColor?.let { StyleEngine.parseColor(it) }
    when (accessory.type) {
        "pill" -> Text(
            text = accessory.text,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            color = textColor ?: Color(0xFF111827),
            maxLines = 1,
            softWrap = false,
            modifier = modifier
                .padding(end = 8.dp)
                .clip(CircleShape)
                .background(StyleEngine.parseColor(accessory.backgroundColor ?: NavChrome.DEFAULT_PILL_BACKGROUND))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        "icon" -> Box(
            modifier = modifier
                .padding(end = 8.dp)
                .size((accessory.buttonSize ?: NavChrome.DEFAULT_ICON_BUTTON_SIZE).dp)
                .clip(CircleShape)
                .background(accessory.backgroundColor?.let { StyleEngine.parseColor(it) } ?: Color.Transparent)
                .then(accessory.borderColor?.let {
                    Modifier.border((accessory.borderWidth ?: NavChrome.DEFAULT_ICON_RING_WIDTH).dp, StyleEngine.parseColor(it), CircleShape)
                } ?: Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(accessory.text, fontSize = size, fontWeight = FontWeight.SemiBold, color = textColor ?: plainInk, maxLines = 1, softWrap = false)
        }
        "skip" -> Text(
            text = accessory.text,
            fontSize = size,
            fontWeight = FontWeight.Medium,
            color = textColor ?: accent,
            maxLines = 1,
            softWrap = false,
            modifier = modifier.padding(end = 8.dp),
        )
        else -> {
            val emphasisColor = accessory.emphasisColor?.let { StyleEngine.parseColor(it) } ?: accent
            val annotated = buildAnnotatedString {
                withStyle(SpanStyle(color = textColor ?: plainInk)) { append(accessory.text) }
                accessory.emphasis?.let { e ->
                    withStyle(SpanStyle(color = emphasisColor, fontWeight = FontWeight.SemiBold)) {
                        append(if (accessory.text.isEmpty()) e else " $e")
                    }
                }
            }
            Text(text = annotated, fontSize = size, maxLines = 1, softWrap = false, modifier = modifier.padding(end = 8.dp))
        }
    }
}

/** The logo centred in the nav row. */
@Composable
internal fun NavLogo(url: String, height: Double, modifier: Modifier = Modifier) {
    ai.appdna.sdk.core.NetworkImage(
        url = url,
        modifier = modifier.height(height.dp).widthIn(max = 160.dp).defaultMinSize(minWidth = 1.dp),
        contentScale = ContentScale.Fit,
        placeholderColor = Color.Transparent,
        contentDescription = null,
    )
}

/** the title centred in the nav row. */
@Composable
internal fun NavTitleText(title: NavChrome.Title, fallbackColor: Color, modifier: Modifier = Modifier) {
    // Resolved as a step's own text is (`{{responses.name | friend}}`, the fallback after `|` when unanswered).
    val text = if (title.text.contains("{{")) {
        ai.appdna.sdk.core.TemplateEngine.interpolate(
            title.text, ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.ONBOARDING),
        )
    } else title.text
    Text(
        text = text,
        fontSize = title.fontSize.sp,
        fontWeight = when (title.fontWeight) {
            "regular" -> FontWeight.Normal
            "medium" -> FontWeight.Medium
            "bold" -> FontWeight.Bold
            else -> FontWeight.SemiBold
        },
        color = title.color?.let { StyleEngine.parseColor(it) } ?: fallbackColor,
        maxLines = 1,
        softWrap = false,
        modifier = modifier.widthIn(max = 240.dp),
    )
}

/**
 * HOW THE HOST PRESENTS A STEP beyond its content: a horizontal-swipe pager, a page sheet
 * and a header band. Twin of iOS `StepPresentation` and the console's `resolveStepPresentation`
 * (src/lib/onboarding/step-presentation.ts); shared fixture `dto_parsing/onboarding_step_presentation`. Every key
 * unset presents the step as it shipped.
 */
internal data class StepPresentation(
    val swipeAdvances: Boolean,
    val pageSheet: Sheet?,
    val headerBand: Band?,
    /** `content_on_nav_row`: the step's content starts at the top of the chrome rows, which are drawn over it. */
    val contentOnNavRow: Boolean = false,
    /** a hairline at the foot of the chrome column (a step's own `nav_divider`, else the flow's). */
    val navDivider: NavLine? = null,
    /** the bottom zone floats over the scrolling content (which runs on under it), and the fade behind it. */
    val bottomZoneFloats: Boolean = false,
    /** the centre zone is centred in the space between the top zone and the bottom zone (unset: 32 under the top zone). */
    val centerZoneFill: Boolean = false,
    /** the step's background picture is pinned to the top at the screen's width (`background.image_pin_top`). */
    val picturePinnedTop: Boolean = false,
    val bottomZoneFade: Fade? = null,
    /** the bottom zone's top edge (a step's own `bottom_zone_edge`, else the flow's): null draws nothing. */
    val bottomZoneEdge: ZoneEdge? = null,
) {
    /** [line] along the edge, [shade] above it, [fill] from the edge down; the first block sits [topPadding] below. */
    data class ZoneEdge(val line: NavLine?, val shade: Fade?, val fill: String?, val topPadding: Double)
    data class NavLine(val color: String, val thickness: Double)
    data class Fade(val color: String, val height: Double)
    data class Sheet(val backdropColor: String, val topInset: Double, val cornerRadius: Double, val peek: Boolean, val peekColor: String?)
    data class Band(val color: String, val bottomPadding: Double)

    val summary: String
        get() {
            fun fmt(n: Double): String = if (n == kotlin.math.floor(n)) n.toLong().toString() else n.toString()
            val s = pageSheet?.let { "${it.backdropColor}@${fmt(it.topInset)}/r${fmt(it.cornerRadius)}/peek:${if (it.peek) it.peekColor ?: "default" else "off"}" } ?: "-"
            val b = headerBand?.let { "${it.color}@${fmt(it.bottomPadding)}" } ?: "-"
            val d = navDivider?.let { "|navdiv:${it.color}@${fmt(it.thickness)}" } ?: ""
            val fl = if (bottomZoneFloats) "|float" + (bottomZoneFade?.let { ":${it.color}@${fmt(it.height)}" } ?: "") else ""
            val e = bottomZoneEdge?.let { z ->
                "|edge:${z.line?.let { "${it.color}@${fmt(it.thickness)}" } ?: "-"}/${z.shade?.let { "${it.color}@${fmt(it.height)}" } ?: "-"}/${z.fill ?: "-"}/pad:${fmt(z.topPadding)}"
            } ?: ""
            return "swipe:${if (swipeAdvances) 1 else 0}|sheet:$s|band:$b${if (contentOnNavRow) "|onnav" else ""}$d$fl$e${if (centerZoneFill) "|centerfill" else ""}${if (picturePinnedTop) "|pictop" else ""}"
        }

    companion object {
        const val DEFAULT_BACKDROP = "#F2F2F7"
        const val DEFAULT_TOP_INSET = 12.0
        const val DEFAULT_CORNER_RADIUS = 12.0
        const val DEFAULT_BAND_PADDING = 12.0
        const val DEFAULT_DIVIDER_THICKNESS = 1.0
        const val MIN_DIVIDER_THICKNESS = 0.25
        const val MAX_DIVIDER_THICKNESS = 8.0
        const val DEFAULT_FADE_HEIGHT = 48.0
        const val MAX_FADE_HEIGHT = 300.0
        const val DEFAULT_SHADE_HEIGHT = 96.0
        const val MAX_SHADE_HEIGHT = 200.0
        const val DEFAULT_EDGE_PADDING = 12.0
        const val MAX_EDGE_PADDING = 80.0
        /** A swipe must travel this far (dp), mostly sideways, to count. */
        const val SWIPE_MIN_DISTANCE = 60.0
        const val SWIPE_DOMINANCE = 1.5

        private fun nonBlank(s: String?): String? = s?.takeIf { it.isNotBlank() }
        private fun nonNegative(v: Double?, fallback: Double): Double = if (v != null && v.isFinite() && v >= 0) v else fallback

        private fun inRange(v: Double?, min: Double, max: Double, fallback: Double): Double =
            if (v != null && v.isFinite() && v in min..max) v else fallback

        /** Any one of the three colours turns the edge on; `hidden` or no colour draws nothing and adds no gap. */
        fun zoneEdge(settings: OnboardingSettings, step: OnboardingStep?): ZoneEdge? {
            val e = step?.bottom_zone_edge ?: settings.bottom_zone_edge ?: return null
            if (e.hidden == true) return null
            val line = nonBlank(e.line_color)?.let {
                NavLine(it, inRange(e.line_thickness, MIN_DIVIDER_THICKNESS, MAX_DIVIDER_THICKNESS, DEFAULT_DIVIDER_THICKNESS))
            }
            val shade = nonBlank(e.shade_color)?.let { Fade(it, inRange(e.shade_height, 1.0, MAX_SHADE_HEIGHT, DEFAULT_SHADE_HEIGHT)) }
            val fill = nonBlank(e.fill_color)
            if (line == null && shade == null && fill == null) return null
            return ZoneEdge(line, shade, fill, inRange(e.top_padding, 0.0, MAX_EDGE_PADDING, DEFAULT_EDGE_PADDING))
        }

        fun resolve(settings: OnboardingSettings, step: OnboardingStep?): StepPresentation {
            val sheet = step?.page_sheet
            val band = step?.header_band ?: settings.header_band
            val bandColor = if (band?.hidden == true) null else nonBlank(band?.color)
            val floats = step?.bottom_zone_floats == true
            val divider = step?.nav_divider ?: settings.nav_divider
            val dividerColor = if (divider?.hidden == true) null else nonBlank(divider?.color)
            val dividerThickness = divider?.thickness?.takeIf { it.isFinite() && it in MIN_DIVIDER_THICKNESS..MAX_DIVIDER_THICKNESS }
                ?: DEFAULT_DIVIDER_THICKNESS
            return StepPresentation(
                swipeAdvances = step?.swipe_advances == true,
                pageSheet = sheet?.let {
                    Sheet(
                        backdropColor = nonBlank(it.backdrop_color) ?: DEFAULT_BACKDROP,
                        topInset = nonNegative(it.top_inset, DEFAULT_TOP_INSET),
                        cornerRadius = nonNegative(it.corner_radius, DEFAULT_CORNER_RADIUS),
                        peek = it.peek != false,
                        peekColor = nonBlank(it.peek_color),
                    )
                },
                headerBand = bandColor?.let { Band(it, nonNegative(band?.bottom_padding, DEFAULT_BAND_PADDING)) },
                contentOnNavRow = step?.content_on_nav_row == true,
                navDivider = dividerColor?.let { NavLine(it, dividerThickness) },
                bottomZoneFloats = floats,
                centerZoneFill = step?.center_zone_fill == true,
                picturePinnedTop = step?.config?.background?.let { it.type == "image" && it.image_pin_top == true } == true,
                bottomZoneEdge = zoneEdge(settings, step),
                bottomZoneFade = if (floats) nonBlank(step?.bottom_zone_fade?.color)?.let { c ->
                    Fade(c, step?.bottom_zone_fade?.height?.takeIf { it.isFinite() && it in 0.0..MAX_FADE_HEIGHT } ?: DEFAULT_FADE_HEIGHT)
                } else null,
            )
        }

        /**
         * What a finished drag does on a swipe step: "next" (leading edge), "back" (trailing edge, when there is a
         * step to go back to), else null. Mostly-vertical and short drags never count. dx/dy in dp.
         */
        fun swipeDecision(dx: Double, dy: Double, swipeAdvances: Boolean, canGoBack: Boolean): String? {
            if (!swipeAdvances) return null
            if (kotlin.math.abs(dx) < SWIPE_MIN_DISTANCE || kotlin.math.abs(dx) < SWIPE_DOMINANCE * kotlin.math.abs(dy)) return null
            if (dx < 0) return "next"
            return if (canGoBack) "back" else null
        }
    }
}

/**
 * A page indicator dot's width: the active one `active_dot_width` (else `dot_size`), every other one
 * `inactive_dot_width` (else `dot_size`). A non-positive width is unset. Twin of iOS `PageDotWidth` and the console's
 * `pageDotWidth`; shared fixture `dto_parsing/page_indicator_widths`.
 */
/**
 * How far the flow's progress indicator is inset from each side of the screen: 16 for every drawn style
 * (dots, segmented, continuous; unset = continuous), as iOS pads `progressBar` (`.padding(.horizontal)`) and the
 * console wraps it in `px-4`. The continuous bar ran edge to edge on Android. Fixture `progress_bar_inset`.
 */
internal object ProgressBarInset {
    const val HORIZONTAL = 16.0

    /** Beside a bar drawn in the nav row under rules 3 (`PlacementRules.navRowEnds`), whatever its style: the console's 8. */
    const val IN_NAV_ROW = 8.0

    fun horizontal(style: String?, inNavRow: Boolean): Double = if (inNavRow) IN_NAV_ROW else horizontal(style)

    fun horizontal(style: String?): Double = when (style?.lowercase()) {
        "none", "fraction" -> 0.0
        else -> HORIZONTAL
    }
}

internal object PageDotWidth {
    fun width(isActive: Boolean, dotSize: Double, activeWidth: Double?, inactiveWidth: Double?): Double {
        val w = if (isActive) activeWidth else inactiveWidth
        return if (w != null && w.isFinite() && w > 0) w else dotSize
    }
}

/**
 * the presented step's [StepPresentation], for the three-zone layout inside it (a floating bottom zone and its
 * fade). Provided by the host around each step; null (a step drawn on its own) keeps the zone ending the content.
 */
internal val LocalStepPresentation = androidx.compose.runtime.staticCompositionLocalOf<StepPresentation?> { null }

/**
 * A control at either end of the nav row: it takes 44dp of the row, as on iOS and in the console, while its touch target
 * stays Material's 48dp, centred on it. A wider control (a labelled Back) keeps its own width. [ends] false (a flow published
 * before rules 3): the 48dp it always took.
 */
internal fun Modifier.navRowSlot(ends: Boolean): Modifier = if (!ends) this else layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val touch = 48.dp.roundToPx()
    val width = if (placeable.width <= touch) minOf(placeable.width, NAV_ROW_SLOT_DP.dp.roundToPx()) else placeable.width
    layout(width, placeable.height) { placeable.place((width - placeable.width) / 2, 0) }
}

internal const val NAV_ROW_SLOT_DP = 44

/**
 * The shade on the pinned area's edge: a soft glow, not a band. Half an ellipse centred on the middle of the edge, [WIDTH] screen widths
 * to each side and the authored height up, strongest in the middle and eased out to nothing; under the edge it runs out within
 * [below], so the content and the pinned area meet without a step. iOS `ZoneGlow`, console `zoneGlow` same.
 */
internal object ZoneGlow {
    const val WIDTH = 1.2f
    /** (1 - r) ^ 1.5 at even steps out from the middle: how much of the colour is left. */
    val STOPS = listOf(0f to 1f, 0.2f to 0.72f, 0.4f to 0.465f, 0.6f to 0.253f, 0.8f to 0.089f, 1f to 0f)
    /** How far the glow runs on under the edge (dp). */
    fun below(height: Double): Double = minOf(height / 4, 24.0)
}
