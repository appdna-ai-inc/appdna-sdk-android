package ai.appdna.sdk

import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallScreen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A paywall section container that names `border.radius` and no `corner_radius` is drawn rounded, as the console
 * preview draws it, ONLY when the document carries `render_revision` 1 or later. Without one (every paywall published
 * before the console wrote it) it stays square, exactly as before.
 *
 * Read from real frames of the production `PaywallScreen`: the red container's bounding box, and whether its top-left
 * corner pixel is red. A rounded corner leaves that pixel to the white page; a square one paints it red.
 * THE CONTROL, in the same test: revision 1 with `corner_radius: 0` authored draws a square red corner, so the harness
 * can see one. Mirrors iOS `PaywallContainerBorderRadiusRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallContainerBorderRadiusRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }
    @After fun clearCapture() { System.clearProperty("roborazzi.test.record") }

    private var shot = 0

    private fun paywall(revision: Any?, container: Map<String, Any>) = PaywallConfigParser.parseSinglePaywall(
        "pw_container_radius",
        buildMap {
            put("id", "pw_container_radius"); put("name", "Container radius")
            if (revision != null) put("render_revision", revision)
            put("layout", mapOf(
                "type" to "stack",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(
                    mapOf("id" to "h", "type" to "header", "config" to mapOf("title" to "Corners")),
                    mapOf(
                        "id" to "f", "type" to "features",
                        "config" to mapOf("features" to listOf("One feature", "Another feature", "A third feature")),
                        "style" to mapOf("container" to container),
                    ),
                ),
            ))
        },
    ) ?: error("paywall did not parse")

    private val redRounded = mapOf("background" to mapOf("type" to "color", "color" to "#FF0000"), "border" to mapOf("radius" to 24))
    private val current = mutableStateOf(paywall(null, redRounded))

    /** The red container's top-left corner: (is that pixel red, the box's width in px). xhdpi: 2 px per dp. */
    private fun redCorner(): Pair<Boolean, Int> {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/paywall-container-radius/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val img = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        fun red(x: Int, y: Int): Boolean {
            val p = img.getPixel(x, y)
            return ((p shr 16) and 0xFF) > 200 && ((p shr 8) and 0xFF) < 70 && (p and 0xFF) < 70
        }
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = -1
        for (y in 0 until img.height) for (x in 0 until img.width) if (red(x, y)) {
            if (x < minX) minX = x; if (y < minY) minY = y; if (x > maxX) maxX = x
        }
        assertTrue("the red container was drawn ($path)", maxX >= 0)
        return red(minX, minY) to (maxX - minX + 1)
    }

    @Test fun `border radius rounds a section container only under render revision 1`() {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                PaywallScreen(config = current.value, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
            }
        }
        val (unrevisedSquare, width) = redCorner()

        current.value = paywall(1, redRounded)
        val (revisedSquare, _) = redCorner()

        current.value = paywall(1, redRounded + ("corner_radius" to 0))
        val (explicitZeroSquare, _) = redCorner()

        current.value = paywall("1", redRounded)
        val (stringRevisionSquare, _) = redCorner()

        println("[paywall-container-radius] width=${width}px unrevisedSquare=$unrevisedSquare revisedSquare=$revisedSquare explicitZeroSquare=$explicitZeroSquare stringRevisionSquare=$stringRevisionSquare")
        assertTrue("CONTROL: corner_radius 0 authored draws a square red corner (the harness can see one)", explicitZeroSquare)
        assertTrue("a document with no render_revision draws the container square, as before", unrevisedSquare)
        assertTrue("a render_revision that is not a number is none: square, as before", stringRevisionSquare)
        assertFalse("render_revision 1 rounds the container to its border.radius, as the preview draws it", revisedSquare)
    }
}
