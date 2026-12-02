package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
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
 * The status-bar shade, drawn by the REAL onboarding host over a step whose background is a mid-blue colour (dark
 * enough to take the shade): `settings.status_bar_scrim: false` draws the authored colour at the very top of the
 * screen, as iOS does. THE CONTROL: the same step with the setting unset is darker at the top than the authored
 * colour, so this harness can see the shade, and the false case is not passing because nothing is ever drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class StatusBarScrimRenderTest {
    @get:Rule val compose = createComposeRule()

    private val authored = Color(0xFF3366CC)

    /** The pixel at the top centre of the host, with the flow's `status_bar_scrim` as given (null = unset). */
    private fun topCentre(scrim: Boolean?): Color {
        val settings = mutableMapOf<String, Any>("show_progress" to false, "allow_back" to false)
        if (scrim != null) settings["status_bar_scrim"] = scrim
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "settings" to settings,
                "steps" to listOf(
                    mapOf(
                        "id" to "s", "type" to "custom",
                        "layout" to mapOf(
                            "content_blocks" to listOf(mapOf("id" to "t", "type" to "text", "text" to "Body", "zone" to "center")),
                            "background" to mapOf("type" to "color", "color" to "#3366CC"),
                        ),
                    ),
                ),
            ),
        )
        assertEquals(scrim, flow.settings.status_bar_scrim)
        // The frame clock is driven by hand, as the flow walk does: an idle wait never settles while a step animates.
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
        // captureToImage forces a redraw and waits on a frame the hand-driven clock never produces; Roborazzi reads
        // the frame already drawn, as BannerToggleRenderTest does.
        val path = "build/tmp/status-bar-scrim/${scrim}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        return Color(bmp.getPixel(bmp.width / 2, 2))
    }

    private fun near(a: Color, b: Color) =
        kotlin.math.abs(a.red - b.red) < 0.02f && kotlin.math.abs(a.green - b.green) < 0.02f && kotlin.math.abs(a.blue - b.blue) < 0.02f

    @Test fun statusBarScrimFalseDrawsTheAuthoredColourToTheTopEdge() {
        val top = topCentre(false)
        assertTrue("the top of the screen is the authored colour, unshaded (was $top)", near(top, authored))
    }

    @Test fun control_unsetKeepsTheShadeAndThisHarnessSeesIt() {
        val top = topCentre(null)
        assertTrue("the shade darkens the top (was $top, authored $authored)", top.blue < authored.blue - 0.2f)
    }
}
