package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getBoundsInRoot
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3227: a styled `row` whose background reaches past its bottom (`background_bleed_bottom`) moves only the
 * BACKGROUND, so its children stay where they were. That is the contract on iOS (`RowContainerChrome`), on the
 * console (`block-bleed.ts`) and on Android's multi-buttons. A bottom-zone panel bled to the edge used to drop its
 * buttons into the gesture inset by the bleed amount.
 *
 * The same row is drawn twice, side by side, 120dp above the bottom of a white surface: on the left with a 40dp bottom
 * bleed, on the right with none. The buttons must have the same bottom. In the same frame, the left background must
 * reach 40dp further down; that is the control showing the bleed was applied.
 *
 * RED: without the give-back padding in `RowBlock`, the left button sits 40dp lower than the right one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RowBleedGiveBackRenderTest {
    @get:Rule val compose = createComposeRule()

    private val fill = 0xFF2040A0.toInt()

    private fun panel(label: String, bleed: Map<String, Any>): ContentBlock =
        OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "panel", "type" to "row", "row_direction" to "vertical", "spacing" to 10,
                        "field_config" to mapOf("bg_color" to "#2040A0", "row_padding" to 12) + bleed,
                        "children" to listOf(
                            mapOf("id" to "t", "type" to "text", "text" to "Line $label"),
                            mapOf("id" to "b", "type" to "button", "text" to label, "action" to "next", "button_height" to 48),
                        ),
                    ),
                ),
            ),
        )?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    @Test
    fun aBottomBleedMovesOnlyTheBackground() {
        val bled = panel("Bled", mapOf("background_bleed_bottom" to 40))
        val plain = panel("Plain", emptyMap())
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Row(Modifier.fillMaxSize().background(Color.White)) {
                    for (b in listOf(bled, plain)) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                                ContentBlockRendererView(blocks = listOf(b), onAction = {}, toggleValues = mutableMapOf())
                            }
                            Spacer(Modifier.height(120.dp))
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val bledBottom = compose.onNodeWithText("Bled", useUnmergedTree = true).getBoundsInRoot().bottom.value
        val plainBottom = compose.onNodeWithText("Plain", useUnmergedTree = true).getBoundsInRoot().bottom.value
        println("[row-bleed] bled button-text bottom=$bledBottom plain=$plainBottom")
        assertEquals("the bled row's button stays where the plain one is", plainBottom, bledBottom, 0.6f)

        // Control, same frame: the bleed WAS applied. 30dp below the plain panel's foot is fill on the left, white on the right.
        val path = "build/row-bleed/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val y = bmp.height - (120 - 30) * 2 // xhdpi: 2 px per dp
        val left = bmp.getPixel(bmp.width / 4, y)
        val right = bmp.getPixel(bmp.width * 3 / 4, y)
        println("[row-bleed] 30dp below the slot: left=${Integer.toHexString(left)} right=${Integer.toHexString(right)}")
        assertEquals("the left background reaches into the 40dp", fill, left)
        assertTrue("the right one does not", right != fill)
    }
}
