package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An image section's `style.container` padding is room around the picture, as the console draws it; the picture keeps its
 * height, and so does a spacer. Measured through the real `PaywallScreen`: the picture by its Alt Text, the room by where
 * the next section's text starts. RED before: the padding was inside the fixed height, so 27 tall with 16 + 13 drew nothing.
 * THE CONTROLS: no container (the section's own 16 + 16) and a horizontal-only padding.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-mdpi")
class ImageSectionPaddingRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(section: Map<String, Any>, container: Map<String, Any>?) {
        val s = section.toMutableMap()
        if (container != null) s["style"] = mapOf("container" to container)
        val doc = mapOf<String, Any>("id" to "pw_img", "name" to "img", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16, "padding" to 20),
            "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Synthetic offer")), s,
                mapOf("id" to "l", "type" to "legal", "data" to mapOf("text" to "Next section"))),
            "plans" to emptyList<Any>(), "dismiss" to mapOf("allowed" to false))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_img", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
    }

    private val image = mapOf<String, Any>("id" to "i", "type" to "image", "data" to mapOf("image_url" to "https://example.com/stars.png", "height" to 27, "corner_radius" to 0, "alt" to "Rated 5 stars"))

    private fun SemanticsNodeInteraction.box() = getUnclippedBoundsInRoot()
    private fun picture() = compose.onNodeWithContentDescription("Rated 5 stars", useUnmergedTree = true).box()
    private fun nextTop() = compose.onNodeWithText("Next section", substring = true, useUnmergedTree = true).box().top.value

    private fun check(container: Map<String, Any>?, below: Float, side: Float) {
        render(image, container)
        val p = picture()
        println("[img-pad] $container -> $p next ${nextTop()}")
        assertEquals("the picture keeps its height", 27f, (p.bottom - p.top).value, 0.6f)
        assertEquals("its side", side, p.left.value, 0.6f)
        assertEquals("the room under it, and the next section's own 8", below + 8f, nextTop() - p.bottom.value, 1.1f)
    }

    @Test fun control_noContainer() = check(null, 16f, 20f)
    @Test fun control_sidesOnly() = check(mapOf("padding" to mapOf("left" to 10, "right" to 10)), 16f, 30f)
    @Test fun aSmallPictureWithPaddingIsStillDrawn() = check(mapOf("padding" to mapOf("top" to 16, "bottom" to 13)), 13f, 20f)
    @Test fun aSideLeftUnsetKeepsTheSectionsOwnRoom() = check(mapOf("padding" to mapOf("bottom" to 6)), 6f, 20f)

    @Test fun aSpacerKeepsItsHeight() {
        render(mapOf("id" to "s", "type" to "spacer", "data" to mapOf("height" to 30)), mapOf("padding" to mapOf("top" to 10, "bottom" to 5)))
        val title = compose.onNodeWithText("Synthetic offer", substring = true, useUnmergedTree = true).box()
        println("[img-pad] spacer title $title next ${nextTop()}")
        assertEquals("the header's 16, the spacer's 30 with 10 + 5 around it, and the next section's own 8", 69f, nextTop() - title.bottom.value, 1.1f)
    }
}
