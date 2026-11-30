package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2433 — RENDERED through the real `ContentBlockRendererView`: a `comparison_table` block draws the paywall's table
 * from its `field_config` (headers, feature rows, cells in their columns). Control: with no columns nothing is drawn,
 * as for the paywall section. Synthetic content; frames under build/tmp/comparison-block/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ComparisonTableBlockRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun show(fc: Map<String, Any>) {
        val b = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "ct", "type" to "comparison_table", "field_config" to fc,
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                    ContentBlockRendererView(blocks = listOf(b), onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    @Test fun theTableDrawsItsHeadersRowsAndColumns() {
        show(mapOf(
            "table_columns" to listOf(mapOf("label" to "Free"), mapOf("label" to "Premium", "highlighted" to true)),
            "rows" to listOf(mapOf("feature" to "Unlimited plans", "values" to listOf("cross", "check")), mapOf("feature" to "Offline", "values" to listOf("check", "Pro only"))),
        ))
        val path = "build/tmp/comparison-block/table.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val free = compose.onNodeWithText("Free").fetchSemanticsNode().boundsInRoot
        val pro = compose.onNodeWithText("Premium").fetchSemanticsNode().boundsInRoot
        val feature = compose.onNodeWithText("Unlimited plans").fetchSemanticsNode().boundsInRoot
        val textCell = compose.onNodeWithText("Pro only").fetchSemanticsNode().boundsInRoot
        assertTrue("Premium $pro right of Free $free", pro.left > free.right)
        assertTrue("the feature $feature is under the headers", feature.top > free.bottom)
        assertTrue("a text cell $textCell sits in the Premium column $pro", textCell.center.x > pro.left && textCell.center.x < pro.right)
    }

    @Test fun controlWithoutColumnsNothingIsDrawn() {
        show(mapOf("rows" to listOf(mapOf("feature" to "Orphan row", "values" to listOf("check")))))
        assertEquals(0, compose.onAllNodesWithText("Orphan row").fetchSemanticsNodes().size)
    }
}
