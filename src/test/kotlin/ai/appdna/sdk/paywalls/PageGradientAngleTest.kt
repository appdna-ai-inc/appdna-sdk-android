package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
import java.io.File

/**
 * a paywall page gradient follows CSS angles, as the console draws it: 180° runs top → bottom, 90° left → right.
 * It used the maths convention, so 180° ran RIGHT → LEFT. The page below is red at its first stop and blue at its last,
 * with nothing drawn over the corners that are sampled.
 * NEGATIVE CONTROL: restoring the `cos`/`sin` mapping in `pageGradientFractions` fails both render cases (the 180° page
 * comes out red on the right, the 90° page red at the bottom).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PageGradientAngleTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val twoStops = listOf("#FF0000" to 0, "#0000FF" to 100)

    private fun paywall(angle: Int, stops: List<Pair<String, Int>> = twoStops): PaywallConfig = PaywallConfigParser.parseSinglePaywall(
        "pw_angle",
        mapOf(
            "id" to "pw_angle", "name" to "Synthetic angle paywall",
            "layout" to mapOf("type" to "stack", "background" to mapOf(
                "type" to "gradient",
                "gradient" to mapOf("type" to "linear", "angle" to angle, "stops" to stops.map { mapOf("color" to it.first, "position" to it.second) }),
            )),
            "sections" to emptyList<Any>(),
            "plans" to emptyList<Any>(),
        ),
    ) ?: error("paywall did not parse")

    /** Red minus blue at a point given as fractions of the frame: > 0 is the first stop's side. */
    private fun redness(angle: Int): (Double, Double) -> Int {
        val pixel = frame("a$angle", paywall(angle))
        return { fx, fy -> pixel(fx, fy).let { android.graphics.Color.red(it) - android.graphics.Color.blue(it) } }
    }

    /** The drawn page's colour at a point given as fractions of the frame. */
    private fun frame(name: String, config: PaywallConfig): (Double, Double) -> Int {
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/page-gradient-angle/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        return { fx, fy -> bmp.getPixel((fx * (bmp.width - 1)).toInt(), (fy * (bmp.height - 1)).toInt()) }
    }

    @Test
    fun `180 degrees runs from the top to the bottom`() {
        val r = redness(180)
        println("[page-gradient] 180 top=${r(0.02, 0.15)} bottom=${r(0.02, 0.85)} left=${r(0.1, 0.5)} right=${r(0.9, 0.5)}")
        assertTrue("the first stop (red) is at the top: ${r(0.02, 0.15)}", r(0.02, 0.15) > 100)
        assertTrue("the last stop (blue) is at the bottom: ${r(0.02, 0.85)}", r(0.02, 0.85) < -100)
        assertTrue("left and right of one row match: ${r(0.1, 0.5)} vs ${r(0.9, 0.5)}", kotlin.math.abs(r(0.1, 0.5) - r(0.9, 0.5)) < 40)
    }

    @Test
    fun `90 degrees runs from the left to the right`() {
        val r = redness(90)
        println("[page-gradient] 90 left=${r(0.1, 0.5)} right=${r(0.9, 0.5)} top=${r(0.02, 0.15)} bottom=${r(0.02, 0.85)}")
        assertTrue("the first stop (red) is on the left: ${r(0.1, 0.5)}", r(0.1, 0.5) > 100)
        assertTrue("the last stop (blue) is on the right: ${r(0.9, 0.5)}", r(0.9, 0.5) < -100)
    }

    /** A hard edge at 40 %, then a third colour: positions are percentages. NEGATIVE CONTROL: `position` read as a fraction. */
    @Test
    fun `a stop between the ends is drawn where it is authored`() {
        val at = frame("stops", paywall(180, listOf("#FF0000" to 0, "#FF0000" to 40, "#00FF00" to 40, "#0000FF" to 100)))
        fun hex(fy: Double) = String.format("#%06X", at(0.02, fy) and 0xFFFFFF)
        println("[page-gradient] stops 35%=${hex(0.35)} 45%=${hex(0.45)} 95%=${hex(0.95)}")
        assertEquals("above the edge: the first colour", "#FF0000", hex(0.35))
        val below = at(0.02, 0.45)
        assertTrue("just under the edge: green, not red: ${hex(0.45)}", android.graphics.Color.green(below) > 200 && android.graphics.Color.red(below) < 20)
        val foot = at(0.02, 0.95)
        assertTrue("near the foot: the last colour: ${hex(0.95)}", android.graphics.Color.blue(foot) > 200 && android.graphics.Color.red(foot) < 20)
    }

    @Test
    fun `the fractions are the CSS ones`() {
        assertEquals(listOf(0.5f, 0f, 0.5f, 1f), pageGradientFractions(180.0).map { Math.round(it * 1000) / 1000f })
        assertEquals(listOf(0f, 0.5f, 1f, 0.5f), pageGradientFractions(90.0).map { Math.round(it * 1000) / 1000f })
        assertEquals(listOf(0.5f, 1f, 0.5f, 0f), pageGradientFractions(0.0).map { Math.round(it * 1000) / 1000f })
    }
}
