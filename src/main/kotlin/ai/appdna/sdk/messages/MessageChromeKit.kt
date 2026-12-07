package ai.appdna.sdk.messages

import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.core.SurfaceChrome
import ai.appdna.sdk.core.SurfaceChromeTokens
import ai.appdna.sdk.core.resolveIcon
import ai.appdna.sdk.generated.RenderDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Test tags the message render tests read. */
object MessageChromeTags {
    const val CTA = "appdna_message_cta"
    const val CLOSE = "appdna_message_close"
    const val CLOSE_DISC = "appdna_message_close_disc"
    const val SECONDARY = "appdna_message_secondary"
    const val DISMISS_TEXT = "appdna_message_dismiss_text"
    const val HERO = "appdna_message_hero"
    /** The scrolling hero + copy of a modal or full-screen message; the buttons sit outside it, pinned. */
    const val COPY_AREA = "appdna_message_copy_area"
}

/** An opaque Compose colour → `#RRGGBB` (for [SurfaceChrome.resolve], which reads CSS-order hex). */
internal fun Color.toRgbHex(): String {
    fun ch(v: Float) = (v * 255f).roundToInt().coerceIn(0, 255)
    return "#%02X%02X%02X".format(ch(red), ch(green), ch(blue))
}

/**
 * the message's chrome tokens from its own background / ink (authored, else the seeded
 * MaterialTheme surface / onSurface the message actually draws on) and its button colour as the accent.
 */
@Composable
internal fun messageChrome(content: MessageContent): SurfaceChromeTokens {
    val bg = content.background_color ?: MaterialTheme.colorScheme.surface.toRgbHex()
    val ink = content.text_color ?: MaterialTheme.colorScheme.onSurface.toRgbHex()
    return remember(bg, ink, content.button_color, content.cta_height) {
        SurfaceChrome.resolve(background = bg, text = ink, accent = content.button_color, ctaHeight = content.cta_height)
    }
}

/**
 * The ✕: a 44dp target holding a 30dp disc (`closeDisc`, or black@40% over a hero) and a 14dp glyph
 * (the ink; white over a hero). `close_button_style: plain` drops the disc — the glyph keeps its 44dp
 * target. Was a 16dp grey glyph in a 32dp box with no visible affordance.
 */
@Composable
internal fun MessageCloseButton(
    content: MessageContent,
    tokens: SurfaceChromeTokens,
    overHero: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    discSize: Int = RenderDefaults.surfaceCloseDisc,
    glyphSize: Int = RenderDefaults.surfaceCloseGlyph,
) {
    val plain = content.resolvedCloseButtonStyle == "plain"
    val ink = content.text_color?.let { SurfaceChrome.parseHex(it) }?.let { Color(it[0], it[1], it[2]) }
        ?: MaterialTheme.colorScheme.onSurface
    val glyph = if (overHero) Color.White else ink
    val disc = if (overHero) Color.Black.copy(alpha = 0.4f) else SurfaceChrome.color(tokens.closeDisc)
    Box(
        modifier = modifier
            .size(tokens.closeTarget.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription }
            .testTag(MessageChromeTags.CLOSE),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(discSize.dp)
                .clip(CircleShape)
                .then(if (plain) Modifier else Modifier.background(disc).testTag(MessageChromeTags.CLOSE_DISC)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = glyph,
                modifier = Modifier.size(glyphSize.dp),
            )
        }
    }
}

/**
 * The primary CTA: `ctaHeight` tall (52dp default, `cta_height` 44…72), `button_corner_radius`
 * (default 14), 17sp semibold label.
 */
@Composable
internal fun MessagePrimaryCta(
    content: MessageContent,
    tokens: SurfaceChromeTokens,
    text: String,
    buttonColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelColor = content.button_text_color?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) } ?: Color.White
    val shape = RoundedCornerShape((content.button_corner_radius ?: RenderDefaults.surfaceCtaRadius).dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.ctaHeight.dp)
            .clip(shape)
            .background(buttonColor)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp)
            .testTag(MessageChromeTags.CTA),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        val ctaIcon = resolveIcon(content.cta_icon)
        if (ctaIcon != null) {
            IconView(ref = ctaIcon, defaultSize = 18f)
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text,
            color = labelColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = RenderDefaults.surfaceCtaFontSize.sp,
            maxLines = 2,
        )
    }
}

/**
 * `secondary_cta_text` / `dismiss_text`: a quiet INK-2 text link under the CTA (no fill), with a
 * 44dp-tall target.
 */
@Composable
internal fun MessageQuietLink(
    text: String,
    tokens: SurfaceChromeTokens,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
    icon: Any? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp)
            .semantics { role = Role.Button }
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val resolved = resolveIcon(icon)
        if (resolved != null) {
            IconView(ref = resolved, defaultSize = 14f)
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text, color = SurfaceChrome.color(tokens.ink2), fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}
