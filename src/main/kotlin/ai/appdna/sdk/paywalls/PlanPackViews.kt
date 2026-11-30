package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Test tags the #2431 render tests read. */
object PlanPackTags {
    const val QUANTITY = "appdna_plan_pack_quantity"
    const val UNIT = "appdna_plan_pack_unit"
    const val PER_UNIT = "appdna_plan_pack_per_unit"
}

/**
 * #2431 — a pack's count, large, over its unit ("15" / "boosts"); the unit falls back to the plan's name.
 * iOS parity: `PlanCard.packHeader`.
 */
@Composable
fun PlanPackHeader(quantity: Int, unit: String, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = quantity.toString(),
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            color = color,
            modifier = Modifier.testTag(PlanPackTags.QUANTITY),
        )
        Text(
            text = unit,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (color == Color.Unspecified) color else color.copy(alpha = 0.8f),
            modifier = Modifier.testTag(PlanPackTags.UNIT),
        )
    }
}

/** #2431 — the per-unit line ("$0.67 each") under a pack's price. iOS parity: `PlanCard` per-unit `Text`. */
@Composable
fun PlanPerUnitLine(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = if (color == Color.Unspecified) Color.Gray else color.copy(alpha = 0.7f),
        modifier = Modifier.testTag(PlanPackTags.PER_UNIT),
    )
}
