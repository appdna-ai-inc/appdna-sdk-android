package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A nav-row `icon` accessory's `button_size` (circle diameter) and `border_width` (ring weight), through the REAL
 * onboarding host, read back as pixels: the magenta ring's width and its stroke on the centre row. RED before: the host
 * always drew a 32dp circle with a 1.5dp ring, so an authored 22 / 3 measured as the default. THE CONTROL (same test):
 * unset draws the shipped 32 / 1.5.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class NavIconButtonSizeRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0

    /** (ring width in dp, stroke on the centre row in dp) */
    private fun ring(extra: Map<String, Any>): Pair<Float, Float> {
        val acc = mutableMapOf<String, Any>("type" to "icon", "text" to " ", "border_color" to "#FF00FF").apply { putAll(extra) }
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to true, "nav_accessory" to acc),
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to mapOf(
                "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "H"))))),
        ))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                Box(Modifier.fillMaxWidth().height(804.dp)) {
                    OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                        onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val path = "build/tmp/nav-icon-size/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        fun magenta(x: Int, y: Int): Boolean {
            val p = bmp.getPixel(x, y)
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            return r > 160 && g < 110 && b > 160
        }
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in 0 until minOf(400, bmp.height)) for (x in 0 until bmp.width) if (magenta(x, y)) {
            minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y)
        }
        assertTrue("a magenta ring is drawn in the nav row", maxX >= 0)
        val cy = (minY + maxY) / 2
        var run = 0; var x = minX
        while (x <= maxX && magenta(x, cy)) { run++; x++ }
        return Pair((maxX - minX + 1) / 2f, run / 2f) // xhdpi: 2 px per dp
    }

    @Test fun anAuthoredCircleSizeAndRingWeightAreDrawn() {
        val (w, stroke) = ring(mapOf("button_size" to 22, "border_width" to 3))
        println("[nav-icon-size] authored width=${w}dp stroke=${stroke}dp")
        assertEquals("an authored 22dp circle", 22f, w, 1.5f)
        assertEquals("an authored 3dp ring", 3f, stroke, 1f)
    }

    @Test fun theControlUnsetIsTheShipped32And15() {
        val (w, stroke) = ring(emptyMap())
        println("[nav-icon-size] unset width=${w}dp stroke=${stroke}dp")
        assertEquals("CONTROL: unset is the shipped 32dp circle", 32f, w, 1.5f)
        assertEquals("CONTROL: unset is the shipped 1.5dp ring", 1.5f, stroke, 1f)
    }

    @Test fun theResolverClampsAndIgnoresAStringSize() {
        val clamped = NavChrome.resolveAccessory(NavAccessory(type = "icon", button_size = 200.0, border_width = 0.1), 0, 1)
        assertEquals(64.0, clamped?.buttonSize ?: 0.0, 0.0)
        assertEquals(0.5, clamped?.borderWidth ?: 0.0, 0.0)
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("nav_accessory" to mapOf("type" to "icon", "button_size" to "22")),
            "steps" to listOf(mapOf("id" to "s", "type" to "custom")),
        ))
        assertNull(flow.settings.nav_accessory?.button_size)
    }
}
