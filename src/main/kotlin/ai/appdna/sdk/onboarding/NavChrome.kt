package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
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
    val backDiscColor: String?,
    val backDiscSize: Double,
    val accessory: Accessory?,
    val logoUrl: String?,
    val logoHeight: Double,
) {
    data class Accessory(
        val type: String,               // step_counter | link | pill | skip
        val text: String,               // {current} / {total} substituted
        val emphasis: String?,
        val textColor: String?,
        val emphasisColor: String?,
        val fontSize: Double,
        val backgroundColor: String?,   // a pill's fill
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
                    "${a.backgroundColor?.let { "#bg=$it" } ?: ""}>${a.action}${a.actionValue?.let { "=$it" } ?: ""}"
            } ?: "-"
            val logo = logoUrl?.let { "$it@${fmt(logoHeight)}" } ?: "-"
            return listOf(placement, fmt(progressHeight), back, acc, logo).joinToString("|")
        }

    companion object {
        const val DEFAULT_PROGRESS_HEIGHT = 4.0
        const val DEFAULT_BACK_LABEL_SIZE = 17.0
        const val DEFAULT_BACK_DISC_SIZE = 40.0
        const val DEFAULT_ACCESSORY_FONT_SIZE = 14.0
        const val DEFAULT_LOGO_HEIGHT = 24.0
        const val DEFAULT_STEP_COUNTER_TEXT = "Step {current} of {total}"
        const val DEFAULT_PILL_BACKGROUND = "#F2F2F7"

        private fun nonBlank(s: String?): String? = s?.takeIf { it.isNotBlank() }
        private fun positive(v: Double?, fallback: Double): Double = if (v != null && v.isFinite() && v > 0) v else fallback

        fun resolveAccessory(raw: NavAccessory?, stepIndex: Int, totalSteps: Int): Accessory? {
            if (raw == null) return null
            val type = nonBlank(raw.type) ?: return null
            if (type !in listOf("step_counter", "link", "pill", "skip")) return null
            var text = when (type) {
                "step_counter" -> nonBlank(raw.text) ?: DEFAULT_STEP_COUNTER_TEXT
                "skip" -> nonBlank(raw.text) ?: "Skip"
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
                fontSize = positive(raw.font_size, DEFAULT_ACCESSORY_FONT_SIZE),
                backgroundColor = if (type == "pill") nonBlank(raw.background_color) ?: DEFAULT_PILL_BACKGROUND else null,
                action = action,
                actionValue = if (action == "none") null else value,
            )
        }

        fun resolve(settings: OnboardingSettings, step: OnboardingStep?, stepIndex: Int, totalSteps: Int): NavChrome {
            val p = settings.progress_placement
            val bbs = settings.back_button_style
            return NavChrome(
                placement = if (p == "nav_row" || p == "below_nav") p else "top",
                progressHeight = positive(settings.progress_height, DEFAULT_PROGRESS_HEIGHT),
                backLabel = nonBlank(bbs?.label)?.trim(),
                backLabelColor = nonBlank(bbs?.label_color),
                backLabelSize = positive(bbs?.label_size, DEFAULT_BACK_LABEL_SIZE),
                backDiscColor = nonBlank(bbs?.background_color),
                backDiscSize = positive(bbs?.background_size, DEFAULT_BACK_DISC_SIZE),
                accessory = resolveAccessory(step?.nav_accessory ?: settings.nav_accessory, stepIndex, totalSteps),
                logoUrl = nonBlank(settings.nav_logo_url),
                logoHeight = positive(settings.nav_logo_height, DEFAULT_LOGO_HEIGHT),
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
            ) { NavGlyph(glyph, color, size) }
        } else {
            NavGlyph(glyph, color, size)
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
