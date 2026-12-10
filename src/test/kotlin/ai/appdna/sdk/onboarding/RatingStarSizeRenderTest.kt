package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A rating block's star fills its `star_size` box, as the console draws it (a 24-unit star from 2 to 22 with a 2-unit
 * stroke: ink across ~92-100% of the box). The Material star drawn before sits inside its own 2-unit margin, so its ink
 * spanned ~83% of the box and a row of `star_size` 22 stars read visibly smaller and further apart than the console's.
 *
 * Read off a real render of `ContentBlockRendererView`: the red ink of the first star, measured against that star's own
 * box. THE CONTROL: an unrated block draws its stars in the empty colour only, so no red ink is found there, which shows
 * the measurement reads the star's colour and not something else on the page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class RatingStarSizeRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0

    private fun rating(stars: Int): ContentBlock =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "r", "type" to "rating", "max_stars" to 5, "default_rating" to stars, "star_size" to 40,
            "filled_color" to "#FF0000", "empty_color" to "#0000FF",
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    /** (red ink width, red ink height, box width) of star 1, in px. */
    private fun measure(stars: Int): Triple<Int, Int, Int> {
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White)) {
                ContentBlockRendererView(blocks = listOf(rating(stars)), onAction = {}, toggleValues = mutableMapOf())
            }
        }
        compose.waitForIdle()
        val b = compose.onNodeWithContentDescription("Star 1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val path = "build/tmp/rating-star/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val px = 2f // xhdpi
        val x0 = (b.left.value * px).toInt() - 4; val x1 = (b.right.value * px).toInt() + 4
        val y0 = (b.top.value * px).toInt() - 4; val y1 = (b.bottom.value * px).toInt() + 4
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in maxOf(0, y0) until minOf(bmp.height, y1)) for (x in maxOf(0, x0) until minOf(bmp.width, x1)) {
            val p = bmp.getPixel(x, y); val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val bl = p and 0xFF
            if (r > 200 && g < 90 && bl < 90) { minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y) }
        }
        val w = if (maxX < 0) 0 else maxX - minX + 1; val h = if (maxY < 0) 0 else maxY - minY + 1
        return Triple(w, h, ((b.right - b.left).value * px).toInt())
    }

    @Test
    fun `a filled star spans its star_size box as the console's does`() {
        val (w, h, box) = measure(5)
        println("[g10a2] star ink ${w}x$h in a ${box}px box (${100 * w / box}% wide)")
        assertEquals("the star's box is not star_size", 80, box)
        assertTrue("the star ink is only ${w}px of an ${box}px box (console ~92%+)", w >= (box * 0.9f).toInt())
        assertTrue("the star ink is only ${h}px tall in an ${box}px box", h >= (box * 0.85f).toInt())
    }

    @Test
    fun `control - an unrated block draws no filled-colour ink`() {
        val (w, _, box) = measure(0)
        println("[g10a2] control: unrated star red ink width $w in a ${box}px box")
        assertEquals("control: an empty star drew the filled colour", 0, w)
    }
}
