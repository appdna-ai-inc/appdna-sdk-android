package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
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
 * #2974: a wrapping row (`wrap: true`) of short `element_width: auto` text chips draws them side by side on one line, as
 * iOS's WrapLayout and the console do. Android gave each chip the full line, so three chips stacked as a column.
 * CONTROL: eight chips that do not fit one line wrap onto a second, so "one line" is the layout's doing and not
 * every child being forced onto one row.
 */
@RunWith(RobolectricTestRunner::class)
// real text measurement: without it Robolectric measures a word as ~1px per character, so a hugging chip reads ~1dp wide
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class WrapRowAutoChipsTest {
    @get:Rule val compose = createComposeRule()

    private fun chip(id: String, text: String) = mapOf(
        "id" to id, "type" to "text", "text" to text, "element_width" to "auto",
        "block_style" to mapOf("border_width" to 1, "border_color" to "#000000", "border_radius" to 4, "padding_left" to 5, "padding_right" to 5),
    )

    private fun show(vararg chips: Map<String, Any>) {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "content",
                "config" to mapOf(
                    "content_blocks" to listOf(
                        mapOf("id" to "r", "type" to "row", "wrap" to true, "row_child_fill" to false, "spacing" to 6, "children" to chips.toList()),
                    ),
                ),
            ),
        )!!
        compose.setContent { Box(Modifier.width(300.dp)) { OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {}) } }
        compose.waitForIdle()
    }

    private fun bounds(t: String) = compose.onNodeWithText(t).getUnclippedBoundsInRoot()

    @Test fun shortAutoChipsShareOneLine() {
        show(chip("a", "Alpha"), chip("b", "Beta"), chip("c", "Gamma"))
        val a = bounds("Alpha"); val b = bounds("Beta"); val c = bounds("Gamma")
        assertEquals("one line: equal tops ($a / $b / $c)", a.top.value, b.top.value, 0.5f)
        assertEquals(a.top.value, c.top.value, 0.5f)
        assertTrue("left to right ($a / $b / $c)", a.left < b.left && b.left < c.left)
        assertTrue("a chip hugs its word (${a.right - a.left})", (a.right - a.left).value < 150f)
        // and is as wide as its word, not collapsed: an intrinsic-width attempt drew every chip ~1dp wide
        for (r in listOf(a, b, c)) assertTrue("a chip shows its whole word on one line ($r)", (r.right - r.left).value > 20f && (r.bottom - r.top).value < 30f)
    }

    @Test fun control_chipsThatDoNotFitWrapToANewLine() {
        val words = listOf("Alpha", "Bravo", "Charlie", "Delta", "Echo", "Foxtrot", "Golf", "Hotel")
        show(*words.mapIndexed { i, w -> chip("c$i", w) }.toTypedArray())
        val bs = words.map { bounds(it) }
        val diag = bs.joinToString { "(${it.left.value.toInt()},${it.top.value.toInt()} ${(it.right - it.left).value.toInt()}x${(it.bottom - it.top).value.toInt()})" }
        // each chip keeps its word on one line (none squeezed into what is left of a line) and stays inside the row
        for (b in bs) assertTrue("one-line chips inside 300dp: $diag", (b.bottom - b.top).value < 30f && b.right.value <= 300.5f)
        assertTrue("eight one-line chips do not fit one line, so a later one starts lower: $diag", bs.last().top > bs.first().top + 4.dp)
    }
}
