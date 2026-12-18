package ai.appdna.sdk.paywalls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * #2795 (owner, 17 Dec: "draw the check ourselves"): a paywall features list's check, drawn as a stroked path at the
 * section's authored `icon_weight` (`thin` / `regular` / `bold`). A Material icon is a filled shape with no weight, so
 * the weight could not reach this platform through the icon table. The path is the console's own check (lucide
 * `check`: the polyline 20,6 -> 9,17 -> 4,12 in a 24-unit box, round caps and joins), so all three surfaces draw one
 * shape; the weight is the stroke in that box: thin 1.25, regular 2 (the console's default stroke), bold 3. An unset
 * or unknown weight, or an icon that is not a check, keeps today's glyph. iOS `PaywallCheckWeight`; console
 * `paywall-check-weight.ts`; fixture `dto_parsing/paywall_check_weight`.
 */
internal object PaywallCheckWeight {
    /** The stroke width in the 24-unit box, or null (draw today's glyph). */
    fun strokeWidth(raw: String?): Float? = when (raw?.trim()?.lowercase()) {
        "thin" -> 1.25f
        "regular" -> 2f
        "bold" -> 3f
        else -> null
    }

    /** Whether a feature item's `icon` names the check (`check`, the console's name, or `checkmark`, the SF name). */
    fun isCheck(icon: String?): Boolean = icon?.trim()?.lowercase().let { it == "check" || it == "checkmark" }

    /** The width a feature item's check is drawn with: a stroke when it is a check and a weight is authored, else null. */
    fun resolve(icon: String?, weight: String?): Float? = if (isCheck(icon)) strokeWidth(weight) else null
}

/** The check, [sizeDp] square, stroked [weight] (in the 24-unit box) in [color]. */
@Composable
internal fun PaywallCheckGlyph(weight: Float, sizeDp: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(sizeDp.dp).testTag("paywall.features.check_glyph")) {
        val s = size.width / 24f
        val p = Path().apply {
            moveTo(20f * s, 6f * s)
            lineTo(9f * s, 17f * s)
            lineTo(4f * s, 12f * s)
        }
        drawPath(p, color, style = Stroke(width = weight * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
