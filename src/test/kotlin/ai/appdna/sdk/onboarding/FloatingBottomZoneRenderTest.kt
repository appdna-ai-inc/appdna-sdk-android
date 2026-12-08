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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * `bottom_zone_floats` floats the bottom zone (a narrow right-aligned CTA) over the scrolling content, through the
 * REAL onboarding host: blue rows are drawn in the CTA's band beside it, the last row still scrolls clear of the CTA, and
 * `bottom_zone_fade` draws a fade above it. RED before: the scroll ended above the zone whatever was authored, so the CTA's
 * band held no row pixels and there was no fade. THE CONTROL: unset, the band beside the CTA is empty (the scroll ends
 * above it) and no fade is drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class FloatingBottomZoneRenderTest {
    @get:Rule val compose = createComposeRule()
    private var shot = 0

    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/floating-zone/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    private fun show(layoutExtra: Map<String, Any>) {
        val rows = (0 until 30).map { i -> mapOf("id" to "r$i", "type" to "text", "text" to "Row $i", "style" to mapOf("font_size" to 28, "color" to "#0000FF")) }
        val button = mapOf("id" to "go", "type" to "button", "text" to "Go", "action" to "next", "zone" to "bottom",
            "element_width" to "auto", "horizontal_align" to "right")
        val layout = mutableMapOf<String, Any>("content_blocks" to rows + listOf(button))
        layout.putAll(layoutExtra)
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false),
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
    }

    /**
     * How far down the step's rows are DRAWN: the lowest clipped bottom (boundsInRoot is clipped by the scroll viewport)
     * of any row that is on screen, against the CTA's top. Floating, rows are drawn under the CTA; unset, the viewport
     * stops above it.
     */
    private fun lowestDrawnRowBottom(): Float = (0 until 30).mapNotNull { i ->
        compose.onAllNodesWithText("Row $i", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?.takeIf { it.height > 0f }?.bottom
    }.maxOrNull() ?: 0f

    private fun ctaTop(): Float = compose.onNodeWithText("Go", useUnmergedTree = true).getUnclippedBoundsInRoot().top.value

    @Test fun theContentRunsUnderAFloatingCtaAndTheLastRowStillScrollsClear() {
        show(mapOf("bottom_zone_floats" to true))
        val drawn = lowestDrawnRowBottom() / 2f   // px (xhdpi) -> dp
        println("[floating-zone] floats: lowest drawn row bottom=${drawn}dp cta top=${ctaTop()}dp")
        assertTrue("rows are drawn under the CTA (${drawn} > ${ctaTop()} + 10)", drawn > ctaTop() + 10f)
        // Scroll the step to its END (performScrollTo would stop as soon as the row is inside the viewport, which now
        // runs on under the CTA): the reserve inside the scroll is what lets the last row clear the CTA.
        compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollBy))
            .onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.mainClock.advanceTimeBy(500)
        val last = compose.onNodeWithText("Row 29", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val cta = compose.onNodeWithText("Go", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[floating-zone] scrolled: last row bottom=${last.bottom} cta top=${cta.top}")
        assertTrue("the last row scrolls clear of the CTA (${last.bottom} <= ${cta.top})", last.bottom.value <= cta.top.value + 1f)
        compose.onAllNodesWithTag(BOTTOM_ZONE_FADE_TAG).assertCountEquals(0)
    }

    @Test fun aFadeIsDrawnAboveAFloatingCta() {
        show(mapOf("bottom_zone_floats" to true, "bottom_zone_fade" to mapOf("color" to "#FF00FF", "height" to 80)))
        compose.onAllNodesWithTag(BOTTOM_ZONE_FADE_TAG).assertCountEquals(1)
        val cta = compose.onNodeWithText("Go", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val bmp = frame()
        val y = ((cta.top.value - 6) * 2).toInt()
        val p = bmp.getPixel(2, y)
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        println("[floating-zone] fade pixel just above the CTA at x=2: r=$r g=$g b=$b")
        assertTrue("the fade tints the edge above the CTA towards magenta (g=$g)", r > 200 && b > 200 && g < 200)
    }

    @Test fun theControlUnsetEndsTheContentAboveTheCta() {
        show(mapOf("bottom_zone_fade" to mapOf("color" to "#FF00FF")))
        val drawn = lowestDrawnRowBottom() / 2f
        println("[floating-zone] unset: lowest drawn row bottom=${drawn}dp cta top=${ctaTop()}dp")
        assertTrue("unset: no row is drawn under the CTA (${drawn} <= ${ctaTop()} + 1)", drawn <= ctaTop() + 1f)
        compose.onAllNodesWithTag(BOTTOM_ZONE_FADE_TAG).assertCountEquals(0)
    }
}
