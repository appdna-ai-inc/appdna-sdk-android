package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #3148: a `circular_gauge` (ring) given less height than its size drew as an ELLIPSE on Android (190 x 155 dp on a
 * device, G11 run 4 screen 5): `element_height: "220"` with 24 + 32 dp of margins inside it left the ring's
 * `Modifier.size(200)` shrunk on one axis only. Measured on the REAL renderer: the ring's own box.
 * CONTROL: with room to spare the ring is its authored 200 dp square (the harness measures the ring).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CircularGaugeShapeRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private fun ring(extra: Map<String, Any>): Pair<Dp, Dp> {
        val gauge = mapOf("id" to "g", "type" to "circular_gauge", "gauge_value" to 80, "max_value" to 100, "bar_color" to "#1E6B4E",
            "horizontal_align" to "center") + extra
        val blocks = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(gauge)))
            ?.config?.content_blocks ?: error("step did not parse")
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.mainClock.advanceTimeBy(2_000)
        val b = compose.onNodeWithTag("appdna_circular_gauge_ring", useUnmergedTree = true).getUnclippedBoundsInRoot()
        return (b.right - b.left) to (b.bottom - b.top)
    }

    @Test
    fun `a ring with less height than its size stays a circle`() {
        val (w, h) = ring(mapOf("element_height" to "220", "block_style" to mapOf("margin_top" to 24, "margin_bottom" to 32)))
        println("MEASURE constrained ring w=$w h=$h")
        assertTrue("the ring must be square (w $w, h $h)", (w - h).value.let { kotlin.math.abs(it) } < 1f)
    }

    @Test
    fun `control - with room the ring is its authored 200 dp`() {
        val (w, h) = ring(emptyMap())
        println("MEASURE free ring w=$w h=$h")
        assertTrue("control: 200 dp square (w $w, h $h)", kotlin.math.abs(w.value - 200f) < 1f && kotlin.math.abs(h.value - 200f) < 1f)
    }
}
