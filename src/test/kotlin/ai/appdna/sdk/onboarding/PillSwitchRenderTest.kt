package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.PillSwitchMetrics
import ai.appdna.sdk.paywalls.roboBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2986: an onboarding switch (`toggle` block and `input_toggle`) is a filled pill with a full-height white knob, as iOS
 * (`FormInputBlockViews.swift`, 51 x 31, knob 27) and the console draw it. Material 3 drew its OFF state as an outlined
 * ring with a small grey thumb, which no source screen shows.
 *
 * Read off the switch's own pixels, through the real `OnboardingStepView`: OFF, the knob's centre (15.5dp from the left)
 * is WHITE (Material's off thumb is a 16dp grey disc there) and the far end of the track is the off grey; ON, the left
 * end of the track is the authored on colour and the knob sits at the right. CONTROL: the on colour, a saturated teal,
 * is seen by this harness, so "white" and "grey" are not passing on a blank capture.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class PillSwitchRenderTest {
    @get:Rule val compose = createComposeRule()
    private val teal = Color(0xFF00809D)

    private fun switchPixels(block: Map<String, Any>): android.graphics.Bitmap {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(block))),
        )!!
        compose.setContent {
            Box(Modifier.background(Color.White)) {
                OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {})
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        // the row that carries the Switch role (label + switch): found the same way before and after the fix, so the
        // red run fails on the pixels, not on a missing tag. The switch is the row's right end.
        return compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).roboBitmap("pill-switch")
    }

    /** colour at xDp from the switch's left edge (the row's right end minus 51dp), at the row's vertical centre. */
    private fun at(bmp: android.graphics.Bitmap, xDp: Float): Color {
        val pxPerDp = 3f // xxhdpi
        val left = bmp.width - PillSwitchMetrics.TRACK_WIDTH.value * pxPerDp
        return Color(bmp.getPixel((left + xDp * pxPerDp).toInt().coerceIn(0, bmp.width - 1), bmp.height / 2))
    }

    private fun near(a: Color, b: Color, tol: Float = 0.06f) =
        kotlin.math.abs(a.red - b.red) < tol && kotlin.math.abs(a.green - b.green) < tol && kotlin.math.abs(a.blue - b.blue) < tol

    private val toggleOff = mapOf(
        "id" to "t", "type" to "toggle", "toggle_label" to "Option", "toggle_default" to false,
        "field_config" to mapOf("toggle_on_color" to "#00809D"),
    )

    @Test fun toggleBlockOff_isAFilledGreyPillWithAWhiteKnob() {
        val bmp = switchPixels(toggleOff)
        val knob = at(bmp, 15.5f); val track = at(bmp, 42f)
        assertTrue("the knob is white (was $knob)", near(knob, Color.White))
        assertTrue("the far track is the off grey #E5E5EA (was $track)", near(track, PillSwitchMetrics.DEFAULT_OFF))
    }

    @Test fun inputToggleOff_isAFilledGreyPillWithAWhiteKnob() {
        val bmp = switchPixels(mapOf(
            "id" to "p", "type" to "input_toggle", "field_id" to "p", "field_label" to "Option",
            "field_config" to mapOf("default_value" to false), "field_style" to mapOf("toggle_on_color" to "#00809D"),
        ))
        assertTrue("the knob is white (was ${at(bmp, 15.5f)})", near(at(bmp, 15.5f), Color.White))
        // a FULL-height knob reaches 4.5dp from the left (it spans 2-29); Material's 16dp off thumb leaves track there
        assertTrue("the knob is full height, white at 4.5dp (was ${at(bmp, 4.5f)})", near(at(bmp, 4.5f), Color.White))
        assertTrue("the far track is the off grey (was ${at(bmp, 42f)})", near(at(bmp, 42f), PillSwitchMetrics.DEFAULT_OFF))
    }

    @Test fun control_toggleBlockOn_showsTheOnColourAndTheKnobAtTheRight() {
        val bmp = switchPixels(toggleOff + ("toggle_default" to true))
        assertTrue("the left track is the on colour (was ${at(bmp, 8f)})", near(at(bmp, 8f), teal))
        assertTrue("the knob is at the right (was ${at(bmp, 35.5f)})", near(at(bmp, 35.5f), Color.White))
    }
}
