package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Test tags the grouped-list render tests read. */
/**
 * A grouped plan list's selected-check colour for an authored `selected_border_color` [border]: the border, unless it
 * is the card's own fill (an author hiding the border), when the check would vanish into the card; then
 * `selected_text_color`, else the card's readable ink. iOS `GroupedPlanListView.checkHex`.
 */
internal fun groupedCheckHex(border: String, selectedText: String?, fillHex: String, inkHex: String): String {
    val b = border.trim()
    if (!b.equals(fillHex.trim(), ignoreCase = true)) return b
    return selectedText?.trim()?.takeIf { it.isNotEmpty() } ?: inkHex
}

object GroupedPlanListTags {
    const val LIST = "paywall.plans.grouped_list"
    const val ROW = "paywall.plans.grouped_row"
    const val ROW_SELECTED = "paywall.plans.grouped_row_selected"
    const val DIVIDER = "paywall.plans.grouped_divider"
    const val CIRCLE = "paywall.plans.grouped_circle"
    const val CIRCLE_LEADING = "paywall.plans.grouped_circle_leading"
}

/**
 * `plan_display_style: grouped_list`: every plan a row inside ONE card, hairline dividers between rows. Label
 * (or a pack's count + unit) and subtitle on the left, the price (and a pack's per-unit line) on the right, a check on
 * the selected row, which is tinted with the selection colour. iOS `GroupedPlanListView`; the console preview draws
 * the same.
 */
@Composable
internal fun GroupedPlanList(
    plans: List<PaywallPlan>,
    selectedPlanId: String?,
    onSelect: (String) -> Unit,
    loc: (String, String) -> String,
    cardFill: Color,
    ink: Color,
    accent: Color,
    hairline: Color,
    radius: Dp,
    pad: Dp,
    badge: @Composable (String) -> Unit,
    /** `price_layout: trailing_stacked`: the period on its own line under the price. */
    trailingStacked: Boolean = false,
    /** `radio_position`: `leading` puts the circle before the row's text, `none` draws none; else after its price. */
    radioPosition: String = "trailing",
    /** `radio_color` / `radio_unselected_color`; null = the accent / the faded ink, as before. */
    radioSelected: Color? = null,
    radioUnselected: Color? = null,
    /** the drawn indicator (`radio_style` / `radio_unselected_style` / `radio_size`); null = the icon circle. */
    indicator: PaywallPlanIndicator? = null,
    /** The drawn check's ink: readable on the selected colour. */
    indicatorCheckInk: Color = Color.White,
    /** `row_style: price_first`: the price as the row title, the label under it, nothing at the right but the indicator. */
    rowStyle: String? = null,
    /** `selection_indicator: check`: a bare check on the selected row, nothing on the others. */
    selectionIndicator: String? = null,
) {
    val radioLeading = radioPosition == "leading"
    val (priceFirst, check) = PaywallVariantLooks.planRow(rowStyle, selectionIndicator)
    val shape = RoundedCornerShape(radius)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(GroupedPlanListTags.LIST)
            .clip(shape)
            .background(cardFill, shape)
            .border(1.dp, hairline, shape),
    ) {
        plans.forEachIndexed { index, plan ->
            if (index > 0) {
                Spacer(
                    Modifier.padding(start = pad).fillMaxWidth().height(0.5.dp).background(hairline)
                        .testTag(GroupedPlanListTags.DIVIDER),
                )
            }
            val selected = plan.id == selectedPlanId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(if (selected) GroupedPlanListTags.ROW_SELECTED else GroupedPlanListTags.ROW)
                    .semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = selected }
                    .clickable { onSelect(plan.id) }
                    .background(if (selected) accent.copy(alpha = 0.08f) else Color.Transparent)
                    .padding(horizontal = pad, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val circle: @Composable () -> Unit = {
                    if (indicator != null) {
                        PlanIndicator(indicator, selected, radioSelected ?: accent, radioUnselected ?: ink.copy(alpha = 0.25f), indicatorCheckInk,
                            Modifier.testTag(if (radioLeading) GroupedPlanListTags.CIRCLE_LEADING else GroupedPlanListTags.CIRCLE))
                    } else
                    Icon(
                        imageVector = if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) (radioSelected ?: accent) else (radioUnselected ?: ink.copy(alpha = 0.25f)),
                        modifier = Modifier.size(22.dp).testTag(if (radioLeading) GroupedPlanListTags.CIRCLE_LEADING else GroupedPlanListTags.CIRCLE),
                    )
                }
                if (radioLeading && !check && !priceFirst) {
                    circle()
                    Spacer(Modifier.width(12.dp))
                }
                if (priceFirst) {
                    Column(modifier = Modifier.weight(1f).testTag(PaywallVariantLooks.PRICE_FIRST_ROW_TAG)) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(loc("plan.$index.price", plan.displayPrice), color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            plan.displayPeriod?.takeIf { it.isNotBlank() }?.let { Text(it, color = ink.copy(alpha = 0.65f), fontSize = 12.sp) }
                            PaywallPlanBadge.text(plan.badge)?.let { badge(loc("plan.$index.badge", it)) }
                        }
                        Text(loc("plan.$index.name", plan.displayName), color = ink.copy(alpha = 0.65f), fontSize = 13.sp)
                        plan.description?.takeIf { it.isNotBlank() }?.let { Text(loc("plan.$index.description", it), color = ink.copy(alpha = 0.65f), fontSize = 13.sp) }
                    }
                } else {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val name = plan.packQuantity?.let { q -> "$q ${plan.unit_label?.takeIf { it.isNotBlank() } ?: plan.displayName}" }
                            ?: loc("plan.$index.name", plan.displayName)
                        Text(name, color = ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        PaywallPlanBadge.text(plan.badge)?.let { badge(loc("plan.$index.badge", it)) }
                    }
                    val sub = plan.description?.takeIf { it.isNotBlank() }?.let { loc("plan.$index.description", it) }
                        ?: plan.trialLabel?.takeIf { it.isNotBlank() }?.let { loc("plan.$index.trial", it) }
                    sub?.let { Text(it, color = ink.copy(alpha = 0.65f), fontSize = 13.sp) }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    if (trailingStacked) {
                        Text(loc("plan.$index.price", plan.displayPrice), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                            Text(loc("plan.$index.period", it), color = ink.copy(alpha = 0.65f), fontSize = 12.sp)
                        }
                    } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(loc("plan.$index.price", plan.displayPrice), color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = ink.copy(alpha = 0.65f), fontSize = 12.sp)
                        }
                    }
                    }
                    PlanPack.perUnitLine(plan.perUnitPrice, plan.per_unit_format)?.let {
                        Text(it, color = ink.copy(alpha = 0.65f), fontSize = 12.sp)
                    }
                }
                }
                if (check) {
                    Spacer(Modifier.width(12.dp))
                    // a bare check on the selected row; the others keep its room so rows do not shift.
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp).alpha(if (selected) 1f else 0f)
                            .then(if (selected) Modifier.testTag(PaywallVariantLooks.CHECK_INDICATOR_TAG) else Modifier),
                    )
                } else if (if (priceFirst) radioPosition != "none" else radioPosition == "trailing") {
                    // a price-first row has no leading text column to put a circle before, so its circle is at the end
                    // unless `radio_position: none` (iOS `GroupedPlanListView` same).
                    Spacer(Modifier.width(12.dp))
                    circle()
                }
            }
        }
    }
}
