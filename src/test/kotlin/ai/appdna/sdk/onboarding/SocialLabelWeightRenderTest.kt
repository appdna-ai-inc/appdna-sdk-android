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
 * #2825 — a `social_login` provider's own `font_weight`, drawn by the REAL renderer and read back as ink: the same
 * magenta "Continue with Email" label at a lighter weight lays down fewer magenta pixels, at a heavier one more. The
 * CONTROL in the same test: unset draws exactly what an explicit 600 draws (the SemiBold it always was), so a harness that
 * could not see the label, or a parse that dropped the key, fails rather than passes. Synthetic data only. Mirrors iOS
 * `SocialLabelWeightRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialLabelWeightRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(weight: Any?): List<ContentBlock> {
        val p = mutableMapOf<String, Any>("type" to "email", "label" to "Continue with Email", "enabled" to true, "text_color" to "#FF00FF")
        if (weight != null) p["font_weight"] = weight
        return OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf("id" to "sl", "type" to "social_login", "button_style" to "outlined", "providers" to listOf(p)),
            )),
        )?.config?.content_blocks ?: error("blocks did not parse")
    }

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private var shot = 0

    /** Magenta pixels in the frame after drawing the label at [weight]. */
    private fun ink(weight: Any?): Int {
        current.value = blocks(weight)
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
        val path = "build/tmp/social-label-weight/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val f = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var n = 0
        for (y in 0 until f.height) for (x in 0 until f.width) {
            val c = f.getPixel(x, y)
            if (android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) > 200) n++
        }
        return n
    }

    @Test
    fun theLabelIsDrawnAtTheProvidersOwnWeight() {
        val unset = ink(null)
        assertTrue("harness: the magenta label is visible ($unset px)", unset > 200)
        val six = ink(600)
        assertEquals("control: unset draws the SemiBold an explicit 600 draws", six, unset)
        val light = ink(300)
        val heavy = ink("800")
        println("[social-label-weight] light=$light unset=$unset heavy=$heavy")
        assertTrue("300 lays down less ink than the default ($light vs $unset)", light < unset * 0.92)
        assertTrue("800 (a numeric string) lays down more ink than the default ($heavy vs $unset)", heavy > unset * 1.08)
    }
}
