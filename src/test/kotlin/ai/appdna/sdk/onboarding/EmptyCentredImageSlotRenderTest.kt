package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A generated step's image slot is EMPTY while it is reviewed: an `image` block with `image_url: ""`, a height, and
 * `horizontal_align: center`. The console preview drew it as a narrow pill (fixed there); the device must draw NO slot at
 * all, so a step published before its slot is filled shows no grey box.
 *
 * Measured on the REAL renderer: the space between a text above and a text below the slot. CONTROL in the same test: the
 * same block with a URL takes its authored 200 dp, so this harness can see a drawn image.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class EmptyCentredImageSlotRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private fun gap(imageUrl: String): Dp {
        val image = mapOf(
            "id" to "hero", "type" to "image", "image_url" to imageUrl, "height" to 200, "corner_radius" to 24,
            "horizontal_align" to "center",
            "block_style" to mapOf("padding_top" to 24, "padding_left" to 24, "padding_right" to 24, "margin_bottom" to 24),
        )
        val blocks = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf("id" to "a", "type" to "text", "text" to "Above the slot"),
                    image,
                    mapOf("id" to "b", "type" to "text", "text" to "Below the slot"),
                ),
            ),
        )?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(1_000)
        val above = compose.onNodeWithText("Above the slot").getUnclippedBoundsInRoot()
        val below = compose.onNodeWithText("Below the slot").getUnclippedBoundsInRoot()
        return below.top - above.bottom
    }

    @Test
    fun `an empty centred image slot draws no box on the device`() {
        val g = gap("")
        println("empty slot gap = $g")
        assertTrue("an empty slot must not take its 200 dp height (gap $g)", g < Dp(100f))
    }

    @Test
    fun `control - the same slot with a picture takes its authored height`() {
        val g = gap("https://cdn.example.invalid/synthetic-hero.png")
        println("filled slot gap = $g")
        assertTrue("control: a filled slot is drawn at >= 200 dp (gap $g)", g >= Dp(200f))
    }

    private fun render(blocks: List<Map<String, Any>>) {
        val parsed = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to blocks))
            ?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = parsed, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(1_000)
    }

    /** What the preview must match: a FILLED image with a height, no width and `horizontal_align: center`. */
    @Test
    fun `measure - a filled centred image with no width`() {
        render(listOf(mapOf("id" to "hero", "type" to "image", "image_url" to "https://cdn.example.invalid/synthetic-hero.png",
            "alt" to "Synthetic hero", "height" to 200, "horizontal_align" to "center")))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val img = compose.onNodeWithContentDescription("Synthetic hero", useUnmergedTree = true).getUnclippedBoundsInRoot()
        println("MEASURE filled-centred-image width=${img.right - img.left} root=${root.right - root.left} left=${img.left}")
    }

    /** What the preview must match: a stacked option list with `horizontal_align: left` and no width (G11 question steps). */
    @Test
    fun `measure - a left-aligned stacked option list with no width`() {
        render(listOf(mapOf("id" to "sel", "type" to "input_select", "field_id" to "debt", "multi_select" to true,
            "field_options" to listOf(mapOf("id" to "a", "label" to "Credit card"), mapOf("id" to "b", "label" to "Buy now pay later")),
            "field_config" to mapOf("display_style" to "stacked", "option_height" to 56),
            "horizontal_align" to "left", "block_style" to mapOf("padding_left" to 24, "padding_right" to 24))))
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        for (label in listOf("Credit card", "Buy now pay later")) {
            val merged = compose.onNodeWithText(label).getUnclippedBoundsInRoot()
            println("MEASURE option '$label' merged-node width=${merged.right - merged.left} left=${merged.left} root=${root.right - root.left}")
        }
    }
}
