package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A NEGATIVE `block_style` margin draws as iOS draws it (`BlockStyleModifier`: `.padding(edge, margin)` with any sign):
 * a negative top pulls the block up by that much (over the block before it), and a negative bottom pulls the next block
 * up by that much. Mixed signs (one side negative, another positive) render instead of throwing.
 *
 * Android used Compose `Modifier.padding`, which rejects a negative value: the renderer skipped the margin unless a side
 * was positive (so an all-negative margin was dropped) and then passed the negative side in (so a mixed one threw).
 *
 * Six columns side by side in ONE composition, each a real `ContentBlockRendererView`; tops are measured from each
 * block's own text node, relative to the same block in the column with no margin.
 * CONTROL: a positive margin moves the next block down by exactly that much, so a harness that ignored block_style
 * could not pass.
 *
 * All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1000dp-h844dp-mdpi")
class BlockMarginSignRenderTest {

    @get:Rule val compose = createComposeRule()

    /** Column name → (first block's style, second block's style). */
    private val columns = linkedMapOf(
        "none" to (null to null),
        "positive" to (BlockStyle(margin_bottom = 8.0) to null),
        "negTop" to (BlockStyle(margin_top = -12.0) to null),
        "mixed" to (BlockStyle(margin_top = -12.0, margin_bottom = 8.0) to null),
        "allNeg" to (BlockStyle(margin_top = -12.0, margin_bottom = -4.0) to null),
        "overlap" to (null to BlockStyle(margin_top = -30.0)),
    )

    private data class Tops(val aTop: Float, val aBottom: Float, val bTop: Float)

    private fun measure(): Map<String, Tops> {
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Row(Modifier.padding(top = 60.dp), verticalAlignment = Alignment.Top) {
                    for ((name, styles) in columns) {
                        Box(Modifier.width(160.dp)) {
                            ContentBlockRendererView(
                                blocks = listOf(
                                    ContentBlock(id = "${name}_a", type = "text", text = "First $name", block_style = styles.first),
                                    ContentBlock(id = "${name}_b", type = "text", text = "Next $name", block_style = styles.second),
                                ),
                                onAction = {}, toggleValues = mutableMapOf(),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return columns.keys.associateWith { name ->
            val a = compose.onNodeWithText("First $name").getUnclippedBoundsInRoot()
            val b = compose.onNodeWithText("Next $name").getUnclippedBoundsInRoot()
            Tops(a.top.value, a.bottom.value, b.top.value)
        }
    }

    @Test
    fun `negative block margins draw as on iOS, and mixed signs render`() {
        val t = measure()
        println("[margin-sign] $t")
        val none = t.getValue("none")
        fun d(name: String) = t.getValue(name).let { (it.aTop - none.aTop) to (it.bTop - none.bTop) }
        assertEquals("control: margin_bottom 8 moves the next block down 8", 8f, d("positive").second, 0.5f)
        assertEquals("negative top lifts the block 12", -12f, d("negTop").first, 0.5f)
        assertEquals("...and the block after it 12", -12f, d("negTop").second, 0.5f)
        assertEquals("mixed: the block lifted 12", -12f, d("mixed").first, 0.5f)
        assertEquals("mixed: the next block -12 + 8", -4f, d("mixed").second, 0.5f)
        assertEquals("all negative: the block lifted 12", -12f, d("allNeg").first, 0.5f)
        assertEquals("all negative: the next block -12 - 4", -16f, d("allNeg").second, 0.5f)
        val ov = t.getValue("overlap")
        assertEquals("a second block with margin_top -30 rides up 30", -30f, ov.bTop - none.bTop, 0.5f)
        assertTrue("...over the block before it (${ov.bTop} < ${ov.aBottom})", ov.bTop < ov.aBottom)
    }
}
