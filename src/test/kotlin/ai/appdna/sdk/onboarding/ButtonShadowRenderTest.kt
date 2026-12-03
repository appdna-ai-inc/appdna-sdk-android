package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2808 — `field_config.button_shadow_*` draws a drop shadow on a button's own shape, rendered by the REAL renderer
 * (`ContentBlockRendererView`) and read back from the frame: a red shadow on a white page under a blue button shows as
 * red pixels BELOW the button and nowhere inside it. THE CONTROL, in the same test: the same button unset draws no red
 * at all, so a harness that cannot see a shadow fails rather than passes. Also: the inactive look (dependencies unmet)
 * keeps the shadow, and a `text` button never draws one. Mirrors iOS `ButtonShadowRenderTests` and the console's
 * `button-shadow.test.tsx`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ButtonShadowRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private fun show(list: List<ContentBlock>) {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/button-shadow/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun isReddish(c: Int) = android.graphics.Color.red(c) > 200 &&
        android.graphics.Color.green(c) < 235 && android.graphics.Color.blue(c) < 235 &&
        android.graphics.Color.red(c) - android.graphics.Color.green(c) > 15
    private fun isBlue(c: Int) = android.graphics.Color.blue(c) > 180 && android.graphics.Color.red(c) < 120

    /** Red pixels, and the lowest row holding the blue face (the shadow is offset down, so it shows under it). */
    private fun measure(f: android.graphics.Bitmap): Triple<Int, Int, Int> {
        var red = 0; var redBelow = 0; var faceBottom = -1
        for (y in 0 until f.height) for (x in 0 until f.width) if (isBlue(f.getPixel(x, y))) faceBottom = y
        for (y in 0 until f.height) for (x in 0 until f.width) {
            if (isReddish(f.getPixel(x, y))) { red++; if (y > faceBottom) redBelow++ }
        }
        return Triple(red, redBelow, faceBottom)
    }

    private fun pill(variant: String, fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "b", "type" to "button", "variant" to variant, "text" to "Go on", "action" to "next",
        "bg_color" to "#2040FF", "text_color" to "#FFFFFF", "button_corner_radius" to 26, "button_height" to 52,
        "element_width" to "auto", "field_config" to fc,
    )
    private val shadow = mapOf("button_shadow_color" to "#FF0000", "button_shadow_blur" to 8, "button_shadow_y" to 8)

    @Test
    fun aShadowedPillDrawsItsShadowUnderItsOwnShape() {
        show(blocks(pill("primary", emptyMap())))
        val (control, _, controlFace) = measure(frame())
        assertTrue("harness: the blue face is visible", controlFace > 0)
        assertEquals("CONTROL: unset draws no shadow", 0, control)

        show(blocks(pill("primary", shadow)))
        val (red, below, _) = measure(frame())
        println("[button-shadow] primary: control=$control red=$red below=$below")
        assertTrue("a shadow is drawn ($red red px)", red > 200)
        assertTrue("most of it shows below the face (offset y 8): $below of $red", below * 2 > red)
    }

    @Test
    fun theInactiveLookKeepsTheShadow() {
        val q = mapOf("id" to "q", "type" to "input_text", "field_id" to "q", "field_label" to "Q")
        val gated = shadow + mapOf(
            "cta_dependencies" to listOf(mapOf("block_id" to "q", "condition" to "answered")),
            "cta_disabled_bg_color" to "#2040FF", "cta_disabled_text_color" to "#FFFFFF",
        )
        show(blocks(q, pill("primary", gated)))
        val (red, _, _) = measure(frame())
        println("[button-shadow] inactive: red=$red")
        assertTrue("the inactive pill keeps its shadow ($red red px)", red > 200)
    }

    @Test
    fun aTextButtonNeverDrawsOne() {
        show(blocks(pill("text", shadow) + mapOf("text_color" to "#2040FF")))
        val (red, _, _) = measure(frame())
        assertEquals("a text button has no shape to shadow", 0, red)
    }
}
