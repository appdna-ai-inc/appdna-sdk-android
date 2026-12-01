package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 — the animated_loading linear variant's big percentage headline, RENDERED through the real
 * [ContentBlockRendererView]: with `loading_order: [percent, message, bar]` and a held `progress_value` of 18 the
 * headline reads "18%" at the authored size, ABOVE the bold message, which is above the bar. Control: the same block
 * without "percent" in its order draws no headline (absent key = today's look). Synthetic copy only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LoadingPercentRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(fc: Map<String, Any>) {
        val block = mapOf<String, Any>(
            "id" to "ld", "type" to "animated_loading", "loading_variant" to "linear", "progress_value" to 18,
            "loading_text" to "Preparing your plan", "loading_text_size" to 28, "loading_text_color" to "#111111",
            "progress_color" to "#6366F1", "field_config" to fc,
        )
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun thePercentHeadlineSitsAboveTheTitleAtItsSize() {
        render(mapOf("loading_order" to listOf("percent", "message", "bar"), "percent_font_size" to 56, "loading_text_weight" to 700))
        compose.onRoot().captureRoboImage("build/tmp/loading-percent/headline.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.onAllNodesWithTag("animated_loading.percent", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithText("18%").fetchSemanticsNode()
        val pct = compose.onNodeWithTag("animated_loading.percent", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("Preparing your plan").getUnclippedBoundsInRoot()
        assertTrue("headline above the title: ${pct.bottom} vs ${title.top}", pct.bottom <= title.top)
        // A 56sp line is well over 56dp tall at fontScale 1; a 14sp default caption would be ~20dp.
        assertTrue("headline drawn at its size: ${pct.bottom - pct.top}", (pct.bottom - pct.top).value >= 56f)
    }

    @Test fun controlWithoutPercentInTheOrderThereIsNoHeadline() {
        render(mapOf("loading_order" to listOf("message", "bar")))
        compose.onAllNodesWithTag("animated_loading.percent", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithText("Preparing your plan").fetchSemanticsNode()
    }
}
