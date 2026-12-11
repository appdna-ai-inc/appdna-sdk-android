package ai.appdna.sdk.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [ImageLoadingShimmer] drawn on a red page with its band pinned mid-sweep (`sweepAt`; an infinite animation never lets
 * the capture settle): the shimmer draws a lighter band over its base fill; with Reduce Motion it is the base fill alone,
 * the pinned band ignored. CONTROL: the base fill is read in both.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ImageLoadingLookRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun counts(reduceMotion: Boolean): Pair<Int, Int> {
        compose.setContent {
            Box(Modifier.background(Color.Red)) {
                ImageLoadingShimmer(Modifier.width(300.dp).height(100.dp), reduceMotion = reduceMotion, sweepAt = 0.5f)
            }
        }
        compose.waitForIdle()
        // Roborazzi's capture, written to a scratch file and read back (captureToImage never settles under Robolectric
        // here). The task type is set on the call only: no JVM-wide record property is set or leaked.
        val path = "build/tmp/image-loading/shimmer-$reduceMotion.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var base = 0; var band = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y); val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            if (r in 238..252 && g in 5..16 && b in 5..16) base++
            if (r in 218..240 && g in 18..45 && b in 18..45) band++
        }
        println("[image-shimmer] reduceMotion=$reduceMotion base=$base band=$band")
        return base to band
    }

    @Test fun theShimmerDrawsALighterBand() {
        val (base, band) = counts(reduceMotion = false)
        assertTrue("control: the base fill is drawn ($base)", base > 1000)
        assertTrue("a lighter band sweeps the block ($band)", band > 1000)
    }

    @Test fun reduceMotionDrawsTheBaseFillOnly() {
        val (base, band) = counts(reduceMotion = true)
        assertTrue("control: the base fill is drawn ($base)", base > 20000)
        assertEquals("no band under Reduce Motion", 0, band)
    }
}
