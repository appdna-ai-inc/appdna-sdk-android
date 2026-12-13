package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A text style's `text_decoration` on an onboarding heading, through the REAL parser and step view: an underline and a strike
 * each add red pixels to the same red heading. THE CONTROL, in the same test: the plain heading. iOS
 * `PaywallPreviewedKeysRenderTests.testAnOnboardingHeadingIsUnderlined`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class OnboardingTextDecorationRenderTest {
    @get:Rule val compose = createComposeRule()
    private val shown = androidx.compose.runtime.mutableStateOf<String?>(null)

    private fun red(decoration: String?): Int {
        shown.value = decoration
        compose.waitForIdle()
        val path = "build/tmp/onboarding-decoration/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        return (0 until b.height).sumOf { y -> (0 until b.width).count { x -> b.getPixel(x, y).let { c -> ((c shr 16) and 0xFF) > 200 && ((c shr 8) and 0xFF) < 100 && (c and 0xFF) < 100 } } }
    }

    @Test fun anUnderlineAndAStrikeAreDrawnOnAHeading() {
        compose.setContent {
            val d = shown.value
            val style = mapOf("font_size" to 24, "color" to "#FF0000") + (d?.let { mapOf("text_decoration" to it) } ?: emptyMap())
            val step = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to
                listOf(mapOf("id" to "h", "type" to "heading", "text" to "nnnnnnnnnn", "style" to style)))))!!
            androidx.compose.runtime.key(d) { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) }
        }
        val plain = red(null)
        val under = red("underline")
        val strike = red("line-through")
        println("[decoration] plain=$plain underline=$under strike=$strike")
        assertTrue("CONTROL: the heading drew ($plain)", plain > 200)
        assertTrue("underline", under > plain + 200)
        assertTrue("line-through", strike > plain + 100)
    }
}
