package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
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
 * #2781 — a step's own `progress_override` draws the continuous bar that full, through the REAL parser and the REAL flow
 * host, read back from the frame: the fill is red and the track green, so the share of red in the bar is how full it is
 * drawn. THE CONTROL, in the same test: the same first step of three without the key draws a third of the bar, so a
 * harness that cannot see the fill fails rather than passes. The shared fixture `onboarding_nav_chrome` pins the
 * resolution; this pins that the host draws it. Mirrors iOS `ProgressOverrideRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ProgressOverrideHostTest {
    @get:Rule val compose = createComposeRule()

    private val override = androidx.compose.runtime.mutableStateOf<Double?>(null)

    private fun flow(first: Double?): OnboardingFlowConfig {
        fun step(id: String, extra: Map<String, Any> = emptyMap()): Map<String, Any> = mapOf(
            "id" to id, "type" to "content",
            "content_blocks" to listOf(mapOf("id" to "h_$id", "type" to "heading", "text" to "Screen $id")),
        ) + extra
        return OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "id" to "f", "name" to "f", "version" to 1,
                "settings" to mapOf(
                    "show_progress" to true, "progress_style" to "continuous_bar", "progress_height" to 8,
                    "progress_color" to "#FF0000", "progress_track_color" to "#00FF00",
                ),
                "steps" to listOf(
                    step("a", if (first != null) mapOf("layout" to mapOf("progress_override" to first)) else emptyMap()),
                    step("b"), step("c"),
                ),
            ),
        )
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/progress-override/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    /** Red (fill) and green (track) pixels drawn. */
    private fun counts(f: android.graphics.Bitmap): Pair<Int, Int> {
        var red = 0; var green = 0
        for (y in 0 until f.height) for (x in 0 until f.width) {
            val c = f.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            if (r > 200 && g < 60 && b < 60) red++
            if (g > 200 && r < 60 && b < 60) green++
        }
        return red to green
    }

    @Test
    fun aStepWithAFullOverrideDrawsAFullBar() {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                androidx.compose.runtime.key(override.value) {
                    OnboardingFlowHost(
                        flow = flow(override.value), viewModel = null, delegate = null,
                        onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                        onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                    )
                }
            }
        }
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasText("Screen a")).fetchSemanticsNodes().isNotEmpty())
        val (r0, g0) = counts(frame())
        val control = r0.toDouble() / (r0 + g0)
        assertTrue("harness: the bar is visible ($r0 red, $g0 green)", r0 + g0 > 500)

        override.value = 1.0
        compose.waitForIdle()
        val (r1, g1) = counts(frame())
        val full = r1.toDouble() / (r1 + g1)

        override.value = 0.5
        compose.waitForIdle()
        val (r2, g2) = counts(frame())
        val half = r2.toDouble() / (r2 + g2)
        println("[progress-override] control=$control full=$full half=$half")
        assertEquals("CONTROL: step 1 of 3 draws a third of the bar", 1.0 / 3, control, 0.06)
        assertTrue("progress_override 1 draws the whole bar ($full)", full > 0.97)
        assertEquals("progress_override 0.5 draws half of it", 0.5, half, 0.06)
    }
}
