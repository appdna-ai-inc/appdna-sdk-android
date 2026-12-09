package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * An onboarding image block whose picture has not arrived, through the real block renderer: it draws the image-loading
 * stand-in (the shimmer's fill while loading, or nothing once the load has failed) at the block's authored height, and
 * never a spinner. RED before: a flat tinted box with a CircularProgressIndicator while loading, the box kept after a
 * failure, and no stand-in at all. Read from the semantics tree, not pixels: an indeterminate spinner (the old look)
 * never lets a capture settle. Animations are removed here so the stand-in is the static fill (its pixels are asserted
 * in ImageLoadingLookRenderTest). CONTROL: the step's text under the image is laid out below the block.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ImageLoadingBlockRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun removeAnimations() {
        val cr = ApplicationProvider.getApplicationContext<android.content.Context>().contentResolver
        android.provider.Settings.Global.putFloat(cr, android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 0f)
    }

    @Test fun anUnloadedImageBlockIsTheStandInAtItsOwnSizeNeverASpinner() {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf("id" to "img", "type" to "image", "image_url" to "http://127.0.0.1:9/never.png", "height" to 140),
                mapOf("id" to "t", "type" to "text", "text" to "Under the picture"),
            )),
        )!!
        val blocks = step.config!!.content_blocks!!
        compose.setContent {
            Box(Modifier.background(Color.Red).width(345.dp)) {
                ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf())
            }
        }
        compose.waitForIdle()
        val standIn = SemanticsMatcher("an image-loading stand-in") {
            val tag = it.config.getOrElse(SemanticsProperties.TestTag) { "" }
            tag == "image_loading.static" || tag == "image_loading.shimmer" || tag == "image_loading.clear"
        }
        val nodes = compose.onAllNodes(standIn, useUnmergedTree = true).fetchSemanticsNodes()
        val spinners = compose.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        val text = compose.onNode(androidx.compose.ui.test.hasText("Under the picture"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("[image-loading] standIns=${nodes.map { it.config.getOrElse(SemanticsProperties.TestTag) { "" } + " " + it.size }} spinners=${spinners.size} textTop=${text.top}")
        assertEquals("no spinner is drawn", 0, spinners.size)
        assertEquals("exactly one stand-in is drawn", 1, nodes.size)
        val tag = nodes[0].config[SemanticsProperties.TestTag]
        assertTrue("loading with animations removed is the static fill, a failed load is clear (was $tag)",
            tag == "image_loading.static" || tag == "image_loading.clear")
        val b = compose.onNode(standIn, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the stand-in is the block's authored height", 140f, (b.bottom - b.top).value, 1.5f)
        assertTrue("control: the text is laid out below the block (${text.top})", text.top.value >= 139f)
    }
}
