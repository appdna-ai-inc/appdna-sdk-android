package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
 * An onboarding image block whose picture has not arrived, RENDERED through the real block renderer on a red page:
 * while it loads it is a subtle grey tint of the page across the block's whole size (the shimmer's base), with no
 * spinner; once the load has failed it is the page itself (nothing drawn), still the block's height. RED before: a
 * flat 20% grey box with a white spinner while loading, and the same box kept for good after a failure. CONTROL: the
 * harness reads the red page around the block.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ImageLoadingBlockRenderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun anUnloadedImageBlockIsATintOrNothingAtItsOwnSizeNeverABox() {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf("id" to "img", "type" to "image", "image_url" to "http://127.0.0.1:9/never.png", "height" to 140),
            )),
        )!!
        val blocks = step.config!!.content_blocks!!
        compose.setContent {
            Box(Modifier.background(Color.Red).width(345.dp)) {
                ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf())
            }
        }
        compose.waitForIdle()
        val h = compose.onRoot().getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
        val px = compose.onRoot().captureToImage().toPixelMap()
        var base = 0; var band = 0; var red = 0; var spinner = 0; var oldBox = 0
        for (y in 0 until px.height) for (x in 0 until px.width) {
            val c = px[x, y]; val r = (c.red * 255).toInt(); val g = (c.green * 255).toInt(); val b = (c.blue * 255).toInt()
            when {
                r > 250 && g < 3 && b < 3 -> red++
                g > 60 -> spinner++
                r in 238..252 && g in 5..16 && b in 5..16 -> base++
                r in 218..238 && g in 22..32 && b in 22..32 -> oldBox++
                r in 218..245 && g in 16..45 && b in 16..45 -> band++
            }
        }
        val total = px.width * px.height
        println("[image-loading] h=$h total=$total base=$base band=$band red=$red spinner=$spinner oldBox=$oldBox")
        assertEquals("the block keeps its authored height", 140f, h, 1.5f)
        assertEquals("no spinner is drawn", 0, spinner)
        val shimmer = (base + band).toFloat() / total
        val clear = red.toFloat() / total
        assertTrue("loading: a tint across the block (was $shimmer), or failed: the page itself (was $clear)",
            (shimmer > 0.9f && base > band) || clear > 0.98f)
    }
}
