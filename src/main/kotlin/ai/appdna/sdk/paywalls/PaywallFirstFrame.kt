package ai.appdna.sdk.paywalls

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight

/**
 * What a paywall's FIRST frame shows (#2923). The plan and the close control used to be set by an effect, which runs after
 * that frame: it was painted with no plan selected, the CTA disabled and no close. iOS sets both in `onAppear`, before it
 * paints.
 */
internal object PaywallFirstFrame {
    /** The plan the paywall opens with: the authored default, else the first (the plans section's list, else the root's). */
    fun defaultPlanId(config: PaywallConfig): String? {
        val section = config.sections.firstOrNull { it.type == "plans" }?.data?.plans.orEmpty()
        // The authored rank, which both platforms decoded and neither read.
        val plans = PaywallPlanOrder.sorted(section.ifEmpty { config.plans.orEmpty() })
        return plans.firstOrNull { it.is_default == true }?.id ?: plans.firstOrNull()?.id
    }

    /** `allowed: false` with no delay: a force-choice paywall, whose close control never shows. */
    fun neverDismissable(dismiss: PaywallDismiss?): Boolean = dismiss?.allowed == false && (dismiss.delay_seconds ?: 0) <= 0

    /** The close control is there from the first frame unless it is never shown, or an authored delay reveals it later. */
    fun showsDismiss(dismiss: PaywallDismiss?): Boolean = !neverDismissable(dismiss) && (dismiss?.delay_seconds ?: 0) <= 0

    /** The same for the Back button, on its own delay. */
    fun showsBack(dismiss: PaywallDismiss?): Boolean =
        dismiss?.back?.enabled == true && (dismiss.back.delay_seconds ?: 0) <= 0
}

/**
 * The status bar's height plus [extra], as a top padding read at LAYOUT. The window's insets arrive after the first
 * composition and before the first layout: read in composition they are 0 on the first frame, which then draws under the bar.
 */
@Composable
internal fun statusBarTopPadding(extra: Dp): PaddingValues =
    WindowInsets.statusBars.only(WindowInsetsSides.Top).add(WindowInsets(top = extra)).asPaddingValues()

/**
 * A height of [base] plus [inset]'s top, read at layout (see [statusBarTopPadding]); never below 0. With [asMaximum] it is
 * a maximum (the content's own height up to it), as `heightIn(max =)`; otherwise the exact height.
 */
internal fun Modifier.heightWithTopInset(base: Dp, inset: WindowInsets, asMaximum: Boolean = false): Modifier = layout { measurable, constraints ->
    val h = constraints.constrainHeight((base.roundToPx() + inset.getTop(this)).coerceAtLeast(0))
    val placeable = measurable.measure(if (asMaximum) constraints.copy(minHeight = 0, maxHeight = h) else constraints.copy(minHeight = h, maxHeight = h))
    val height = if (asMaximum) placeable.height else h
    layout(placeable.width, height) { placeable.placeRelative(0, 0) }
}
