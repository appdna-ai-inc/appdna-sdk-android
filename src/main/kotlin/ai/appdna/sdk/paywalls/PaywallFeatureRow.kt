package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.TextStyleConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A paywall features row's type (every layout but chips): the `item_text` element's text style, else the `item` element's,
 * with the section's `item_font_size`, `item_text_color` and `item_font_weight` on top, field by field. iOS
 * `FeatureList.itemTextStyle`; fixture `dto_parsing/paywall_feature_row_style`.
 */
internal object PaywallFeatureRow {
    private val WEIGHTS = mapOf("normal" to 400, "medium" to 500, "semibold" to 600, "bold" to 700)

    fun weight(raw: String?): Int? = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { WEIGHTS[it] ?: 400 }

    fun textStyle(section: PaywallSection): TextStyleConfig? {
        val element = section.style?.elements?.get("item_text")?.text_style ?: section.style?.elements?.get("item")?.text_style
        val size = section.data?.item_font_size?.takeIf { it.isFinite() && it > 0 }?.toDouble()
        val color = section.data?.item_text_color?.takeIf { it.isNotBlank() }
        val weight = weight(section.looks?.item_font_weight)
        if (size == null && color == null && weight == null) return element
        val base = element ?: TextStyleConfig()
        return base.copy(font_size = size ?: base.font_size, color = color ?: base.color, font_weight = weight ?: base.font_weight)
    }

    /** The features icon, on its authored circle when `icon_bg_color` is set; the bare icon otherwise. */
    @Composable
    fun IconOnCircle(looks: PaywallSectionLooks?, modifier: Modifier, icon: @Composable (Modifier) -> Unit) {
        val bg = looks?.icon_bg_color?.takeIf { it.isNotBlank() } ?: return icon(modifier)
        val fill = StyleEngine.parseColor(bg)
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size((looks.icon_bg_size ?: 32f).coerceAtLeast(0f).dp)
                .background(fill.copy(alpha = fill.alpha * (looks.icon_bg_opacity ?: 0.15f).coerceIn(0f, 1f)), CircleShape),
        ) { icon(Modifier) }
    }
}
