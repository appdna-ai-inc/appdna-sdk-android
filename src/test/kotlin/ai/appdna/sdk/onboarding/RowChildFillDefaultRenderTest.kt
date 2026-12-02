package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2703 — RENDERED, through the real `ContentBlockRendererView`: a row of a 24 dp icon and a red label with
 * `row_child_fill` UNSET draws the label right after the icon. On the old default (every child weight(1f)) the label
 * started in the right half of the row, ~140 dp from the icon. THE CONTROL: the same row authored
 * `row_child_fill: true` still draws the label in the right half, so the measurement can see the old layout.
 * Synthetic data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class RowChildFillDefaultRenderTest {
    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun row(fill: Boolean?): ContentBlock =
        OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    buildMap<String, Any> {
                        put("id", "r"); put("type", "row")
                        if (fill != null) put("row_child_fill", fill)
                        put(
                            "children",
                            listOf(
                                mapOf("id" to "i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to "star", "color" to "#0000FF"), "icon_size" to 24),
                                mapOf("id" to "t", "type" to "text", "text" to "LABEL", "style" to mapOf("font_size" to 20, "font_weight" to 700, "color" to "#FF0000")),
                            ),
                        )
                    },
                ),
            ),
        )?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    /** The leftmost x of a red label pixel, as a fraction of the frame width. */
    private fun labelMinX(fill: Boolean?, tag: String): Double {
        val path = "build/tmp/row-child-fill/$tag.png"
        java.io.File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            CompositionLocalProvider(LocalGoogleAttributionBackdrop provides GoogleMapsAttribution.Backdrop.Plain("#FFFFFF")) {
                Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                    ContentBlockRendererView(blocks = listOf(row(fill)), onAction = {}, toggleValues = mutableMapOf())
                }
            }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var minX = Int.MAX_VALUE
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 60 && android.graphics.Color.blue(c) < 60) minX = minOf(minX, x)
        }
        assertTrue("no label pixels drawn ($tag)", minX != Int.MAX_VALUE)
        return minX.toDouble() / bmp.width
    }

    @Test
    fun `an icon and label row with row_child_fill unset draws the label beside the icon`() {
        val unset = labelMinX(null, "unset")
        val filling = labelMinX(true, "authored-true")
        println("[row-child-fill] label x fraction unset=$unset authored-true=$filling")
        assertTrue("control: an authored filling row keeps the label in the right half ($filling)", filling > 0.45)
        assertTrue("an unset icon + label row split into halves (label at $unset of the width)", unset < 0.3)
    }
}
