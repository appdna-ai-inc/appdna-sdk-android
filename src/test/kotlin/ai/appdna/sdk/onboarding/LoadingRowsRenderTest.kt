package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 #2609 — the animated_loading progress_rows variant, RENDERED through the real [ContentBlockRendererView]:
 * held at 30% overall, two equal rows read "60%" and "0%" under their labels, and no checklist is drawn. Then RUN on
 * the clock: after the whole duration both rows read "100%" (the second filled after the first). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LoadingRowsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun render(extra: Map<String, Any>) {
        val block = mapOf<String, Any>("id" to "ld", "type" to "animated_loading", "loading_variant" to "progress_rows",
            "loading_items" to listOf(mapOf("label" to "Preparing part one", "duration_ms" to 1000), mapOf("label" to "Preparing part two", "duration_ms" to 1000))) + extra
        val step = mapOf<String, Any>("type" to "custom", "name" to "t", "config" to mapOf<String, Any>("content_blocks" to listOf(block)))
        val blocks = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks ?: error("no blocks")
        compose.setContent {
            MaterialTheme {
                Column(Modifier.fillMaxWidth().padding(24.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                }
            }
        }
    }

    @Test fun heldAt30PercentTheFirstRowIsAt60AndTheSecondWaits() {
        render(mapOf("progress_value" to 30))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/tmp/loading-rows/held.png", roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        compose.onAllNodesWithTag("animated_loading.row", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("60%").fetchSemanticsNode()
        compose.onNodeWithText("0%").fetchSemanticsNode()
        compose.onNodeWithText("Preparing part two").fetchSemanticsNode()
    }

    @Test fun onTheClockTheRowsFillOneAfterAnother() {
        compose.mainClock.autoAdvance = false
        render(emptyMap())
        compose.mainClock.advanceTimeBy(1100)
        compose.onNodeWithText("100%").fetchSemanticsNode() // the first row is done
        compose.mainClock.advanceTimeBy(1200)
        compose.onAllNodesWithText("100%").assertCountEquals(2)
    }
}
