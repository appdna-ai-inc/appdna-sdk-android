package ai.appdna.sdk.onboarding

import ai.appdna.sdk.paywalls.roboBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3109: a radial `circular_gauge` ring is `stroke_width * 2` DP thick, as the console draws it (CSS px) and the padding
 * around the same ring already assumed. It was drawn in PIXELS: on this xxhdpi (3 px/dp) harness a `stroke_width 4` ring
 * was 8 px (2.7dp) instead of 24 px (8dp).
 *
 * Measured on the row through the ring's centre: the red track band on the left is the ring's thickness. CONTROL: the
 * same gauge at `stroke_width 2` is half as thick, so the measurement follows the authored width and is not a constant.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class RadialGaugeStrokeDpRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun thicknessPx(strokeWidth: Int, variant: String = "radial"): Int {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "content",
                "config" to mapOf(
                    "content_blocks" to listOf(
                        mapOf(
                            "id" to "g", "type" to "circular_gauge", "gauge_variant" to variant, "gauge_value" to 0,
                            "height" to (if (variant == "speedometer") 240 else 120), "stroke_width" to strokeWidth, "track_color" to "#FF0000", "bar_color" to "#0000FF",
                            "animate" to false,
                        ),
                    ),
                ),
            ),
        )!!
        compose.setContent {
            Box(Modifier.background(Color.White).testTag("root")) {
                OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {})
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        val bmp = compose.onNodeWithTag("root").roboBitmap("radial-gauge")
        fun red(x: Int, y: Int) = bmp.getPixel(x, y).let { ((it shr 16) and 0xFF) > 200 && ((it shr 8) and 0xFF) < 80 && (it and 0xFF) < 80 }
        var top = -1; var bottom = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (red(x, y)) { if (top < 0) top = y; bottom = y; break }
        assertTrue("the ring is drawn at all", top >= 0)
        // the ring's 9 o'clock point: the row through the leftmost red pixel (a full ring's middle row; the
        // speedometer's 220-degree arc passes through it too).
        var minX = Int.MAX_VALUE; val rows = mutableListOf<Int>()
        for (y in top..bottom) for (x in 0 until bmp.width) if (red(x, y)) { if (x < minX) { minX = x; rows.clear() }; if (x == minX) rows.add(y); break }
        val mid = rows[rows.size / 2]
        val first = (0 until bmp.width).first { red(it, mid) }
        var run = 0
        while (first + run < bmp.width && red(first + run, mid)) run++
        return run
    }

    @Test fun radialRingIsStrokeWidthTimesTwoDp() {
        val px = thicknessPx(4)
        assertTrue("8dp = 24px thick (was $px px)", px in 20..28)
    }

    // #3121: the speedometer variant had the same px-for-dp stroke.
    @Test fun speedometerArcIsStrokeWidthDp() {
        val px = thicknessPx(8, "speedometer")
        assertTrue("8dp = 24px thick (was $px px)", px in 20..28)
    }

    @Test fun control_thicknessFollowsTheAuthoredWidth() {
        val px = thicknessPx(2)
        assertTrue("4dp = 12px thick (was $px px)", px in 9..15)
    }
}
