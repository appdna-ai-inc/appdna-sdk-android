package ai.appdna.sdk.paywalls

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * A plans section's `more_plans_label`: the section starts COLLAPSED to one plan, drawn as a plain summary (its name
 * and description, no card), under a centred text link that reveals every plan in the section's own layout. Absent or
 * blank: every plan drawn, as before. The same rules as iOS `PaywallMorePlans` and the console's `more-plans.ts`,
 * pinned by the shared fixture `dto_parsing/paywall_more_plans`.
 */
object PaywallMorePlans {
    const val LINK_TAG = "appdna_paywall_more_plans_link"
    const val SUMMARY_TAG = "appdna_paywall_more_plans_summary"

    /** The link's label, or null (no collapse). */
    fun label(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }

    /** The plan the collapsed section shows: the selected one, else the default, else the first. */
    fun summaryId(plans: List<Pair<String, Boolean>>, selectedId: String?): String? {
        if (selectedId != null && plans.any { it.first == selectedId }) return selectedId
        return plans.firstOrNull { it.second }?.first ?: plans.firstOrNull()?.first
    }

    /**
     * The plan layout the section draws (#2844, owner decision 3 Dec: one tap on the link shows the plans the author put
     * in the section, the same on iOS and Android). A `single_hero` layout shows one plan, so behind the link it would
     * hide the rest again; with a label it draws as `vertical_stack`. Every other layout is drawn as authored.
     */
    fun shownStyle(style: String, label: String?): String =
        if (label != null && style.trim().lowercase() == "single_hero") "vertical_stack" else style

    /** The plan ids drawn: all of them unless the section is collapsed and not yet revealed. */
    fun visibleIds(plans: List<Pair<String, Boolean>>, label: String?, revealed: Boolean, selectedId: String?): List<String> {
        if (label == null || revealed) return plans.map { it.first }
        return listOfNotNull(summaryId(plans, selectedId))
    }
}

/**
 * The `single_hero` plans layout (#2887): the hero card is the `is_default` plan, else the first; every other plan waits
 * behind the layout's "More options" toggle. The same rule as iOS `PaywallSingleHero` and the console preview, pinned by
 * the shared fixture `dto_parsing/paywall_more_plans` (its fourth field).
 */
object PaywallSingleHero {
    const val TOGGLE_TAG = "appdna_paywall_single_hero_toggle"

    fun heroIndex(defaults: List<Boolean>): Int = defaults.indexOfFirst { it }.takeIf { it >= 0 } ?: 0
}

/**
 * The collapsed plans section: the link, then the one plan as a plain summary. The summary IS the selected plan (or
 * the one the paywall selects on appear), so it is what the CTA buys and is not itself a control; the link reveals
 * every plan to choose from.
 */
@Composable
internal fun PaywallMorePlansCollapsed(
    label: String,
    plan: PaywallPlan?,
    planIndex: Int,
    ink: Color,
    loc: (String, String) -> String,
    onReveal: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = loc("plans.more_plans_label", label),
            color = ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onReveal)
                .padding(vertical = 8.dp)
                .testTag(PaywallMorePlans.LINK_TAG),
        )
        if (plan != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selected = true }
                    .testTag(PaywallMorePlans.SUMMARY_TAG),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(loc("plan.$planIndex.name", plan.displayName), color = ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                plan.description?.takeIf { it.isNotBlank() }?.let {
                    Text(loc("plan.$planIndex.description", it), color = ink.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
