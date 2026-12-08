package ai.appdna.sdk.core

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * #2986: the onboarding switch, drawn as iOS draws it and the console previews it: a FILLED pill track (the off colour
 * when off, the on colour when on) with a full-height white knob that slides across. Material 3's `Switch` draws its
 * off state as an outlined ring with a small grey thumb inside, which no source screen or console preview shows.
 *
 * Geometry is iOS's (51 x 31 capsule, knob 27, 2 inset, `FormInputBlockViews.swift` input_toggle), and the source
 * screens are iOS. Presentational only: the caller's row owns `toggleable` and the Switch role, as before.
 */
object PillSwitchMetrics {
    val TRACK_WIDTH = 51.dp
    val TRACK_HEIGHT = 31.dp
    val KNOB = 27.dp
    val INSET = 2.dp
    /** the off track when nothing is authored: iOS `FormInputToggleBlockView`'s #E5E5EA. */
    val DEFAULT_OFF = Color(0xFFE5E5EA)
    const val TAG = "appdna-pill-switch"
}

@Composable
fun PillSwitch(
    checked: Boolean,
    onColor: Color,
    modifier: Modifier = Modifier,
    offColor: Color = PillSwitchMetrics.DEFAULT_OFF,
    thumbColor: Color = Color.White,
) {
    val track by animateColorAsState(if (checked) onColor else offColor, label = "pillSwitchTrack")
    val knobX by animateDpAsState(
        if (checked) PillSwitchMetrics.TRACK_WIDTH - PillSwitchMetrics.KNOB - PillSwitchMetrics.INSET else PillSwitchMetrics.INSET,
        label = "pillSwitchKnob",
    )
    Box(
        modifier = modifier
            .testTag(PillSwitchMetrics.TAG)
            .size(PillSwitchMetrics.TRACK_WIDTH, PillSwitchMetrics.TRACK_HEIGHT)
            .background(track, RoundedCornerShape(PillSwitchMetrics.TRACK_HEIGHT / 2)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = knobX)
                .size(PillSwitchMetrics.KNOB)
                .shadow(2.dp, CircleShape)
                .background(thumbColor, CircleShape),
        )
    }
}
