package ai.appdna.sdk.core

import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.OnboardingFlowHost
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A background gradient draws each colour at its stop's authored percentage, on an onboarding step (through the real flow
 * host) and on a styled container. The colours used to be spread evenly. The gradient below is red to 30 % and blue from
 * there, so 20 % is red and 45 % is blue; an even spread makes 45 % a blend.
 * NEGATIVE CONTROL: `BackgroundGradient.locations` returning the even spread fails the renders and the table.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class BackgroundGradientStopsTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val stops = listOf("#FF0000" to 0, "#FF0000" to 30, "#0000FF" to 30, "#0000FF" to 100)

    private fun rednessAt(name: String, content: @Composable () -> Unit): (Double) -> Int {
        compose.setContent { content() }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val path = "build/tmp/background-gradient/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = BitmapFactory.decodeFile(path) ?: error("no frame")
        return { fy -> bmp.getPixel((0.02 * (bmp.width - 1)).toInt(), (fy * (bmp.height - 1)).toInt()).let { AColor.red(it) - AColor.blue(it) } }
    }

    private fun assertHardEdgeAt30(r: (Double) -> Int) {
        println("[background-gradient] at20=${r(0.2)} at28=${r(0.28)} at32=${r(0.32)} at45=${r(0.45)}")
        assertTrue("red up to 30 %: ${r(0.28)}", r(0.2) > 240 && r(0.28) > 240)
        assertTrue("blue from 30 %: ${r(0.32)}", r(0.32) < -240 && r(0.45) < -240)
    }

    @Test
    fun `an onboarding step's gradient draws its middle stops where they are authored`() {
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "id" to "f", "name" to "f", "version" to 1,
                "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false, "status_bar_scrim" to false,
                    "background" to mapOf(
                        "type" to "gradient",
                        "gradient" to mapOf("type" to "linear", "angle" to 180, "stops" to stops.map { mapOf("color" to it.first, "position" to it.second) }),
                    ),
                ),
                "steps" to listOf(
                    mapOf(
                        "id" to "a", "type" to "content",
                        "content_blocks" to listOf(mapOf("id" to "b", "type" to "button", "text" to "Go", "action" to "next", "zone" to "bottom")),
                    ),
                ),
            ),
        )
        assertHardEdgeAt30(
            rednessAt("step") {
                OnboardingFlowHost(
                    flow = flow, viewModel = null, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            },
        )
    }

    @Test
    fun `a styled container's gradient draws its middle stops where they are authored`() {
        val style = ElementStyleConfig(
            background = BackgroundStyleConfig(
                type = "gradient",
                gradient = GradientConfig(type = "linear", angle = 180.0, stops = stops.map { GradientStopConfig(it.first, it.second.toDouble()) }),
            ),
        )
        assertHardEdgeAt30(rednessAt("container") { Box(with(StyleEngine) { Modifier.fillMaxSize().applyContainerStyle(style) }) })
    }

    /** The same table as the iOS SDK's `gradientLocations`. */
    @Test
    fun `where each stop lands`() {
        fun at(vararg p: Double?) = BackgroundGradient.locations(p.map { it ?: BackgroundGradient.UNSET }).map { Math.round(it * 1000) / 1000.0 }
        assertEquals(listOf(0.0, 0.62, 0.62, 1.0), at(0.0, 62.0, 62.0, 100.0))
        assertEquals("no positions: the even spread", listOf(0.0, 0.5, 1.0), at(null, null, null))
        assertEquals("never below the stop before it", listOf(0.0, 0.8, 0.8), at(0.0, 80.0, 40.0))
        assertEquals("a 0-1 list is fractions", listOf(0.0, 1.0), at(0.0, 1.0))
    }
}
