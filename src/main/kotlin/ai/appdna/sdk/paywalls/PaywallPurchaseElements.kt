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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Three paywall elements around the purchase: the consent checkbox that gates the CTA, the CTA's second line, and
 * the timeline's icon-disc look. The decisions live here so the renderer's arms and the shared fixture
 * `dto_parsing/paywall_purchase_elements` read one rule. Mirrors iOS `PaywallPurchaseElements.swift` and the console
 * preview. Absent keys draw exactly what was drawn before.
 */
internal object PaywallPurchaseElements {
    const val DEFAULT_CONSENT_FONT_SIZE = 13f
    const val DEFAULT_SUBTITLE_FONT_SIZE = 12f
    const val DEFAULT_DISC_SIZE = 32f
    const val DEFAULT_CONNECTOR_WIDTH = 4f

    /** Test tags the render tests read. */
    const val TAG_CONSENT_BOX = "appdna_paywall_consent_box"
    const val TAG_CONSENT_TEXT = "appdna_paywall_consent_text"
    const val TAG_CTA_SUBTITLE = "appdna_paywall_cta_subtitle"
    const val TAG_TIMELINE_DISC = "appdna_paywall_timeline_disc"

    private fun nonBlank(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }

    /** The consent line, or null for no checkbox. */
    fun consentText(cfg: PaywallSectionData?): String? = nonBlank(cfg?.consent_text)

    /** Whether the CTA can be tapped: nothing in flight, a plan to buy, and the consent ticked when there is one. */
    fun ctaEnabled(isPurchasing: Boolean, hasPlan: Boolean, consentRequired: Boolean, consentGiven: Boolean): Boolean =
        !isPurchasing && hasPlan && (!consentRequired || consentGiven)

    /** The CTA's second line, or null for a one-line button. */
    fun ctaSubtitle(cfg: PaywallSectionData?): String? = nonBlank(cfg?.cta_subtitle)

    fun ctaSubtitleFontSize(cfg: PaywallSectionData?): Float = (cfg?.cta_subtitle_font_size ?: DEFAULT_SUBTITLE_FONT_SIZE).coerceIn(8f, 24f)

    fun consentFontSize(cfg: PaywallSectionData?): Float = (cfg?.consent_font_size ?: DEFAULT_CONSENT_FONT_SIZE).coerceIn(9f, 20f)

    fun isIconDisc(cfg: PaywallSectionData?): Boolean = cfg?.marker_style?.trim()?.lowercase() == "icon_disc"

    fun discSize(cfg: PaywallSectionData?): Float = (cfg?.disc_size ?: DEFAULT_DISC_SIZE).coerceIn(16f, 72f)

    fun connectorWidth(cfg: PaywallSectionData?): Float = (cfg?.connector_width ?: DEFAULT_CONNECTOR_WIDTH).coerceIn(1f, 16f)

    /** The solid connector colour: `line_color`, else the console's `connector_color`; null = the page's ink. */
    fun connectorHex(cfg: PaywallSectionData?): String? = nonBlank(cfg?.line_color) ?: nonBlank(cfg?.connector_color)

    /** The connector's gradient stops (colour, 0..1), top to bottom, when two or more are coloured; else null. */
    fun connectorStops(cfg: PaywallSectionData?): List<Pair<String, Double>>? {
        val stops = cfg?.connector_gradient?.stops.orEmpty().mapNotNull { s ->
            val c = nonBlank(s.color) ?: return@mapNotNull null
            c to ((s.position ?: 0.0) / 100.0).coerceIn(0.0, 1.0)
        }
        return stops.takeIf { it.size >= 2 }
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
) {
    val ink = cfg?.consent_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        ?: PaywallTextDefaults.readable(pageHex)
    val boxHex = cfg?.consent_checkbox_color?.takeIf { it.isNotBlank() } ?: accentHex
    val box = StyleEngine.parseColor(boxHex)
    val linkColor = cfg?.consent_link_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: box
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
                .size(22.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) box else Color.Transparent)
                .border(1.5.dp, if (checked) box else ink.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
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
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        androidx.compose.foundation.text.ClickableText(
            text = annotated,
            style = TextStyle(color = ink, fontSize = PaywallPurchaseElements.consentFontSize(cfg).sp, textAlign = TextAlign.Start),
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
internal fun PaywallCtaSubtitle(text: String, color: Color, fontSize: Float) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize.sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.testTag(PaywallPurchaseElements.TAG_CTA_SUBTITLE),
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
) {
    val disc = PaywallPurchaseElements.discSize(cfg)
    val width = PaywallPurchaseElements.connectorWidth(cfg)
    val showLine = cfg?.show_line ?: true
    val gap = if (cfg?.compact == true) 10.dp else 18.dp
    val ink = PaywallTextDefaults.readable(pageHex)
    val titleColor = cfg?.title_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) } ?: ink
    val subtitleColor = cfg?.subtitle_text_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
        ?: ink.copy(alpha = 0.7f)
    val titleSize = cfg?.title_font_size ?: 16f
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
                            .background(StyleEngine.parseColor(PaywallPurchaseElements.discFillHex(item, cfg))),
                    ) {
                        ai.appdna.sdk.core.NamedIcon.reference(item.icon, PaywallPurchaseElements.discIconHex(item), disc * 0.5f)?.let { ref ->
                            ai.appdna.sdk.core.IconView(ref = ref, defaultSize = disc * 0.5f)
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
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = ((disc - titleSize * 1.25f) / 2f).coerceAtLeast(0f).dp)
                        .padding(bottom = if (isLast) 0.dp else gap),
                ) {
                    item.title?.takeIf { it.isNotEmpty() }?.let {
                        Text(
                            text = loc("timeline.$index.title", it),
                            color = titleColor,
                            fontSize = titleSize.sp,
                            fontWeight = resolveWeight(cfg?.title_font_weight, FontWeight.SemiBold),
                        )
                    }
                    item.subtitle?.takeIf { it.isNotEmpty() }?.let {
                        Text(text = loc("timeline.$index.subtitle", it), color = subtitleColor, fontSize = 14.sp)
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
