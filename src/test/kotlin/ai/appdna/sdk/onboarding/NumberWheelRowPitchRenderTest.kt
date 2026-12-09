package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
 * A vertical `wheel_picker` that authors `visible_items: 7` and a `highlight_color`, drawn by the REAL onboarding host:
 * its rows stand 34 apart, as iOS draws them (`NumberWheelRows`), and its selection band is one row tall, in the authored
 * colour. Before, each row was its text plus 8 above and below, so the 22sp selected value stood about 40 from its
 * neighbours and the band was a fixed 40. THE CONTROL: the band is visible in the frame (darker than the white step),
 * so the band-height reading is of something drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class NumberWheelRowPitchRenderTest {
    @get:Rule val compose = createComposeRule()

    private val density = 3f // xxhdpi

    private fun show(): android.graphics.Bitmap {
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "settings" to mapOf("show_progress" to false, "allow_back" to false),
                "steps" to listOf(
                    mapOf(
                        "id" to "s", "type" to "custom",
                        "layout" to mapOf(
                            "content_blocks" to listOf(
                                mapOf(
                                    "id" to "w", "type" to "wheel_picker", "field_id" to "n",
                                    "min_value" to 10, "max_value" to 40, "step_value" to 1, "default_value" to 25,
                                    "visible_items" to 7, "highlight_color" to "#000000",
                                    "style" to mapOf("color" to "#333333"), "wheel_orientation" to "vertical",
                                ),
                            ),
                            "background" to mapOf("type" to "color", "color" to "#FFFFFF"),
                        ),
                    ),
                ),
            ),
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(
                    flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                    onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val path = "build/tmp/number-wheel-rows/frame.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun centreY(text: String): Float = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.center.y

    /** Rows down the frame's left edge, inside the band's horizontal extent, darker than white: the band's height in px. */
    private fun bandRows(bmp: android.graphics.Bitmap, aroundY: Int): Int {
        val x = (bmp.width * 0.12f).toInt() // left of every value, inside the full-width band
        fun banded(y: Int) = y in 0 until bmp.height && (bmp.getPixel(x, y) and 0xFF) in 200..250
        var top = aroundY; while (banded(top - 1)) top--
        var bottom = aroundY; while (banded(bottom + 1)) bottom++
        return if (banded(aroundY)) bottom - top + 1 else 0
    }

    @Test fun rowsStand34ApartAndTheBandIsOneRowTall() {
        val bmp = show()
        val pitch = (centreY("26") - centreY("25")) / density
        val pitchUp = (centreY("25") - centreY("24")) / density
        println("[number-wheel] pitch below ${pitch}dp, above ${pitchUp}dp")
        assertEquals("a row below the selected value is 34 down (was $pitch)", 34f, pitch, 1f)
        assertEquals("a row above the selected value is 34 up (was $pitchUp)", 34f, pitchUp, 1f)
        val band = bandRows(bmp, centreY("25").toInt()) / density
        println("[number-wheel] band ${band}dp")
        assertEquals("the band is one 34 row tall (was $band)", 34f, band, 1.5f)
    }

    @Test fun control_theBandIsDrawnAndThisHarnessSeesIt() {
        val bmp = show()
        val y = centreY("25").toInt()
        val x = (bmp.width * 0.12f).toInt()
        val inBand = bmp.getPixel(x, y) and 0xFF
        val outside = bmp.getPixel(x, (y - 150 * density).toInt()) and 0xFF
        assertTrue("the band (black at the band opacity) is darker than the step ($inBand vs $outside)", inBand < outside - 10)
    }
}
