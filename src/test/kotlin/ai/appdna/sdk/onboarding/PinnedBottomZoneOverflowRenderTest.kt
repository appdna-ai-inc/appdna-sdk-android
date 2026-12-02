package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A page-sheet step with a tall hero spacer, then copy, then a CTA pinned in the bottom zone; and a page-sheet step with
 * no bottom zone whose last row is a row of tiles. Both are drawn by the REAL onboarding host.
 *
 * In a window as tall as a phone's drawable area, the copy sits wholly above the pinned CTA. In a shorter window, the
 * copy that does not fit is clipped at the CTA's top edge (the scroll viewport ends there) and scrolls into view above
 * it, never under it. The tile row scrolls fully into view. THE CONTROL: in the shorter window the copy really does
 * overflow before scrolling, so the scroll assertions are not passing on a step that always fitted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h960dp-xxhdpi")
class PinnedBottomZoneOverflowRenderTest {
    @get:Rule val compose = createComposeRule()

    private val sheet = mapOf("backdrop_color" to "#FEB800", "top_inset" to 44, "corner_radius" to 12, "peek" to true, "peek_color" to "#F0A800")

    private fun resultStep() = mapOf(
        "id" to "result", "type" to "custom",
        "layout" to mapOf(
            "content_blocks" to listOf(
                mapOf("id" to "hero", "type" to "spacer", "spacer_height" to 470),
                mapOf("id" to "k", "type" to "text", "text" to "Your result is...", "style" to mapOf("font_size" to 17, "alignment" to "center")),
                mapOf("id" to "h", "type" to "heading", "text" to "A Two Word Title", "style" to mapOf("font_size" to 32, "font_weight" to 700, "alignment" to "center")),
                mapOf("id" to "t", "type" to "text", "text" to "One sentence of body copy that wraps onto a second line of text here.",
                    "style" to mapOf("font_size" to 15, "alignment" to "center")),
                mapOf("id" to "go", "type" to "button", "text" to "Continue", "action" to "next", "variant" to "primary",
                    "bg_color" to "#0F6CF2", "text_color" to "#FFFFFF", "button_corner_radius" to 28, "button_height" to 56, "zone" to "bottom"),
            ),
            "page_sheet" to sheet,
            "background" to mapOf("type" to "color", "color" to "#FFFDFE"),
        ),
    )

    private fun tilesStep() = mapOf(
        "id" to "tiles", "type" to "custom",
        "layout" to mapOf(
            "content_blocks" to listOf(
                mapOf("id" to "img", "type" to "spacer", "spacer_height" to 470),
                mapOf("id" to "h", "type" to "heading", "text" to "A heading", "style" to mapOf("font_size" to 30, "font_weight" to 700)),
                mapOf("id" to "t", "type" to "text", "text" to "Two lines of body copy that wrap across the width of the sheet.", "style" to mapOf("font_size" to 17)),
                mapOf("id" to "go", "type" to "button", "text" to "Begin", "action" to "next", "variant" to "primary", "button_height" to 56),
                mapOf("id" to "why", "type" to "heading", "text" to "Why this", "style" to mapOf("font_size" to 20, "font_weight" to 700)),
                mapOf(
                    "id" to "row", "type" to "row", "row_direction" to "horizontal", "spacing" to 10, "row_child_fill" to true,
                    "stack_children" to (1..3).map { i ->
                        mapOf("id" to "tile$i", "type" to "row", "row_direction" to "vertical", "align_items" to "center",
                            "block_style" to mapOf("background_color" to "#F7F2EF", "border_radius" to 18, "padding_top" to 14, "padding_bottom" to 14),
                            "stack_children" to listOf(mapOf("id" to "tile${i}_t", "type" to "text", "text" to "Tile $i")))
                    },
                ),
            ),
            "page_sheet" to sheet,
            "background" to mapOf("type" to "color", "color" to "#FFFDFE"),
        ),
    )

    private fun show(step: Map<String, Any>, windowHeight: Dp) {
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf("settings" to mapOf("show_progress" to false), "steps" to listOf(step)))
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                Box(Modifier.fillMaxWidth().height(windowHeight)) {
                    OnboardingFlowHost(flow = flow, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                        onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun body() = compose.onNodeWithText("One sentence of body copy", substring = true, useUnmergedTree = true)
    private fun cta() = compose.onNodeWithTag("appdna_block_go", useUnmergedTree = true)

    /** 852dp phone − 24dp status bar − 24dp gesture bar: the window an edge-to-edge host draws in on a 393×852 phone. */
    @Test fun atPhoneHeightTheCopySitsWhollyAboveThePinnedCta() {
        show(resultStep(), 804.dp)
        val b = body().getUnclippedBoundsInRoot()
        val c = cta().getUnclippedBoundsInRoot()
        println("[pinned-zone] phone: body bottom=${b.bottom} cta top=${c.top} root=${compose.onRoot().getUnclippedBoundsInRoot().bottom}")
        assertTrue("the body ends above the CTA (body ${b.bottom}, CTA ${c.top})", b.bottom <= c.top)
    }

    @Test fun inAShorterWindowTheCopyScrollsAboveThePinnedCtaNotUnderIt() {
        show(resultStep(), 700.dp)
        val before = body().getUnclippedBoundsInRoot()
        val c = cta().getUnclippedBoundsInRoot()
        assertTrue("control: the copy overflows the viewport before scrolling (body ${before.bottom}, CTA ${c.top})", before.bottom > c.top)
        body().performScrollTo()
        compose.waitForIdle()
        val after = body().getUnclippedBoundsInRoot()
        println("[pinned-zone] short: body bottom before=${before.bottom} after=${after.bottom} cta top=${c.top}")
        assertTrue("scrolled, the body ends above the CTA (body ${after.bottom}, CTA ${c.top})", after.bottom <= c.top + 0.5.dp)
    }

    @Test fun theLastTileRowScrollsFullyIntoViewWithNoBottomZone() {
        show(tilesStep(), 700.dp)
        val tile = compose.onNodeWithText("Tile 3", useUnmergedTree = true)
        val before = tile.getUnclippedBoundsInRoot()
        tile.performScrollTo()
        compose.waitForIdle()
        val after = tile.getUnclippedBoundsInRoot()
        println("[pinned-zone] tiles: bottom before=${before.bottom} after=${after.bottom} window=700")
        assertTrue("control: the tile row starts below the window (${before.bottom})", before.bottom > 700.dp)
        assertTrue("scrolled, the tile row ends inside the window (${after.bottom})", after.bottom <= 700.dp)
    }
}
