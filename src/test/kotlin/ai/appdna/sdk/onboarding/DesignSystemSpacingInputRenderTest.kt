package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.SurfaceMeasure
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2753 — the design system's spacing and input tokens, RENDERED through the real step layout and block renderer.
 *
 * Spacing: the REAL `ThreeZoneBlockLayout` with two text blocks. With `settings.content_padding` / `block_spacing`
 * provided (as `OnboardingActivity` provides them from the flow), the first text starts at the authored inset and the
 * gap between the two is the authored gap. CONTROL: with nothing provided the same layout draws the responsive inset
 * (max(24, 412 x 0.08) = 32.96) and the 12dp gap that shipped, so a pass is the tokens reaching the layout.
 *
 * Input: a text input whose `field_style.background_color` is pure red and whose `field_style.dark.background_color`
 * is pure blue, drawn by `ContentBlockRendererView` in light and in night mode. Light draws red and no blue; dark draws
 * blue and no red. CONTROL: the light frame is the same block, so a harness that cannot see the fill fails the first
 * assertion. All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-mdpi")
class DesignSystemSpacingInputRenderTest {
    @get:Rule val compose = createComposeRule()

    private val first = "Alpha synthetic line"
    private val second = "Beta synthetic line"

    private fun layout(contentPadding: Double?, blockSpacing: Double?): Pair<Float, Float> {
        val blocks = listOf(
            ContentBlock(id = "a", type = "text", text = first),
            ContentBlock(id = "b", type = "text", text = second),
        )
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                CompositionLocalProvider(
                    LocalStepContentPadding provides contentPadding,
                    LocalZoneBlockSpacing provides blockSpacing,
                ) {
                    Box(Modifier.size(412.dp, 915.dp)) {
                        SurfaceMeasure {
                            ThreeZoneBlockLayout(
                                blocks = blocks, onAction = {}, toggleValues = mutableMapOf(),
                                inputValues = mutableMapOf(), loc = null, currentStepIndex = 0, totalSteps = 1,
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val a = compose.onNodeWithText(first, substring = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText(second, substring = true).getUnclippedBoundsInRoot()
        return a.left.value to (b.top - a.bottom).value
    }

    @Test fun unsetSpacingKeepsTheResponsiveInsetAndTheTwelveGap() {
        val (left, gap) = layout(null, null)
        assertEquals("unset inset = max(24, 412 x 0.08)", 32.96f, left, 0.6f)
        assertEquals("unset gap = 12", 12f, gap, 0.6f)
    }

    @Test fun authoredSpacingIsTheInsetAndTheGap() {
        val (left, gap) = layout(10.0, 40.0)
        assertEquals("authored content_padding", 10f, left, 0.6f)
        assertEquals("authored block_spacing", 40f, gap, 0.6f)
    }

    private fun inputFrame(night: Boolean, name: String): android.graphics.Bitmap {
        RuntimeEnvironment.setQualifiers(if (night) "+night" else "+notnight")
        val block = ContentBlock(
            id = "email", type = "input_email", field_id = "email", field_placeholder = "you@example.com",
            field_style = FormFieldBlockStyle(
                background_color = "#FF0000",
                dark = FormFieldBlockStyleDark(background_color = "#0000FF"),
            ),
        )
        compose.setContent {
            Box(Modifier.fillMaxWidth().background(Color.White)) {
                ContentBlockRendererView(blocks = listOf(block), onAction = {}, toggleValues = mutableMapOf())
            }
        }
        compose.waitForIdle()
        val path = "build/tmp/ds-spacing-input/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun count(bmp: android.graphics.Bitmap, r: Int, g: Int, b: Int): Int {
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if (kotlin.math.abs(android.graphics.Color.red(c) - r) < 12 &&
                kotlin.math.abs(android.graphics.Color.green(c) - g) < 12 &&
                kotlin.math.abs(android.graphics.Color.blue(c) - b) < 12) n++
        }
        return n
    }

    @Test fun lightDrawsTheLightFill() {
        val f = inputFrame(night = false, name = "light")
        assertTrue("light: the authored light fill is drawn", count(f, 255, 0, 0) > 500)
        assertEquals("light: the dark fill is not drawn", 0, count(f, 0, 0, 255))
    }

    @Test fun darkDrawsTheDarkFill() {
        val f = inputFrame(night = true, name = "dark")
        assertTrue("dark: the authored dark fill is drawn", count(f, 0, 0, 255) > 500)
        assertEquals("dark: the light fill is not drawn", 0, count(f, 255, 0, 0))
    }
}
