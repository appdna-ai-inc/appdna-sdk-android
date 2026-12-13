package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A stacked row's child keeps its authored `element_width`, with or without a `horizontal_align`, centred in the row, as
 * iOS and the console draw it. The shape is a sheet's drag handle: a short horizontal row with a fill. Read off the pixels.
 * NEGATIVE CONTROL: requiring `horizontal_align == null` for the constrained width draws the aligned handle 300 wide.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class VerticalRowChildWidthRenderTest {
    @get:Rule val rule = createComposeRule()

    @Before fun record() { System.setProperty("roborazzi.test.record", "true") }

    /** The red child's left edge and width, in dp, inside a 300-wide row. */
    private fun child(width: Any?, align: String?, rules: Int = 2): Pair<Int, Int> {
        val handle = mutableMapOf<String, Any>(
            "id" to "h", "type" to "row", "row_direction" to "horizontal",
            "field_config" to mapOf("bg_color" to "#FF0000"),
            "children" to listOf(mapOf("id" to "hs", "type" to "spacer", "spacer_height" to 20)),
        )
        width?.let { handle["element_width"] = it }
        align?.let { handle["horizontal_align"] = it }
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
                "id" to "sheet", "type" to "row", "row_direction" to "vertical", "spacing" to 0, "children" to listOf(handle),
            ))),
        )
        val blocks = step?.config?.content_blocks ?: error("did not parse")
        rule.setContent {
            CompositionLocalProvider(LocalPlacementRules provides rules) {
                Box(Modifier.width(300.dp).background(Color.White)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        rule.waitForIdle()
        val path = "build/tmp/row-child-width/${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        rule.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val red = (0 until bmp.width).filter { x -> (0 until bmp.height).any { y -> val p = bmp.getPixel(x, y); (p shr 16 and 0xFF) > 200 && (p and 0xFF) < 60 } }
        check(red.isNotEmpty()) { "the child was not drawn" }
        return (red.first() / 2 to (red.last() - red.first() + 1) / 2).also { println("[row-child] width=$width align=$align rules=$rules -> $it") }
    }

    @Test fun `an aligned child keeps its points width, centred`() = assertEquals(132 to 36, child(36, "center"))

    @Test fun `an aligned child keeps its percentage width, centred`() = assertEquals(75 to 150, child("50%", "center"))

    @Test fun `an unaligned child keeps its width, as before`() = assertEquals(132 to 36, child(36, null))

    @Test fun `a child with no width still fills the row`() = assertEquals(0 to 300, child(null, "center"))

    @Test fun `a flow on the older placement rules is unchanged`() = assertEquals(0 to 300, child(36, "center", rules = 1))
}
