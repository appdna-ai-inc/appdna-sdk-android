package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `nav_divider` draws a hairline across the full width at the foot of the chrome column, through the REAL
 * onboarding host, in no height of its own. RED before: the host drew no line under the chrome whatever was authored, so
 * no magenta row existed. THE CONTROL: unset draws no magenta row (the heading tops printed by both tests match: the line is
 * drawn over the column's foot and takes no height).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class NavDividerRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0

    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/nav-divider/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private class Frame(val lineRows: List<Int>, val headingTopPx: Float, val width: Int)

    private fun render(divider: Map<String, Any>?, stepDivider: Map<String, Any>? = null): Frame {
        val settings = mutableMapOf<String, Any>("show_progress" to false, "dismiss_allowed" to true)
        divider?.let { settings["nav_divider"] = it }
        val layout = mutableMapOf<String, Any>(
            "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "A title", "style" to mapOf("font_size" to 30))),
        )
        stepDivider?.let { layout["nav_divider"] = it }
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to settings,
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to layout)),
        ))
        // The frame clock is driven by hand (an idle wait never settles while a step animates); the frame is read with
        // Roborazzi, as StatusBarScrimRenderTest does: captureToImage waits on a redraw the hand-driven clock never produces.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                Box(Modifier.fillMaxWidth().height(804.dp)) {
                    OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                        onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val bmp = frame()
        fun magenta(x: Int, y: Int): Boolean {
            val p = bmp.getPixel(x, y)
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            return r > 220 && g < 40 && b > 220
        }
        // A row is the line when it is magenta at both edges and the middle: full width, not a glyph.
        val rows = (0 until minOf(400, bmp.height)).filter { y -> magenta(2, y) && magenta(bmp.width / 2, y) && magenta(bmp.width - 3, y) }
        val top = compose.onNodeWithText("A title", useUnmergedTree = true).getUnclippedBoundsInRoot().top.value * 2f // xhdpi
        return Frame(rows, top, bmp.width)
    }

    @Test fun theLineRunsFullWidthAtTheChromeFootInNoHeight() {
        val with = render(mapOf("color" to "#FF00FF", "thickness" to 2))
        println("[nav-divider] rows=${with.lineRows} headingTop=${with.headingTopPx}px width=${with.width}")
        assertTrue("a full-width magenta line is drawn under the chrome", with.lineRows.isNotEmpty())
        assertTrue("2dp at xhdpi is ~4 rows (${with.lineRows.size})", with.lineRows.size in 3..5)
        assertTrue("the line sits at the chrome's foot, above the heading", with.lineRows.last() < with.headingTopPx)
        // The nav row (the ✕) is 48dp: the line is at its foot, not over the status area.
        assertTrue("the line is under the nav row (${with.lineRows.first()}px)", with.lineRows.first() >= 80)
    }

    @Test fun aStepHidesTheFlowsLine() {
        val hidden = render(mapOf("color" to "#FF00FF"), stepDivider = mapOf("hidden" to true))
        assertTrue("hidden on the step draws no line", hidden.lineRows.isEmpty())
    }

    @Test fun theControlUnsetDrawsNoLine() {
        val without = render(null)
        println("[nav-divider] unset: rows=${without.lineRows} headingTop=${without.headingTopPx}px")
        assertTrue("unset draws no magenta row", without.lineRows.isEmpty())
        assertNull(without.lineRows.firstOrNull())
    }
}
