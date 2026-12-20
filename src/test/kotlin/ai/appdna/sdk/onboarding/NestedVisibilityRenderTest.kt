package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * a block inside a container follows its `visibility_condition` under placement rules 4, drawn by the REAL
 * `ContentBlockRendererView` and read back as the texts it composed.
 *
 * RED CONTROLS: the same document under rules 3 composes EVERY variant (a reader that cannot see a variant, or a renderer that
 * hides by mistake, cannot pass both), and the no-answer case composes the `when_empty` child alone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class NestedVisibilityRenderTest {
    @get:Rule val rule = createComposeRule()

    private val variable = "responses.s_pick.sign"
    private fun text(id: String, cond: Map<String, Any>) = mapOf("id" to id, "type" to "text", "text" to "Variant $id", "visibility_condition" to cond)
    private fun eq(v: String) = mapOf("type" to "when_equals", "variable" to variable, "value" to v)
    private val empty = mapOf("type" to "when_empty", "variable" to variable)

    private fun parse(container: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s_reveal", "type" to "custom", "content_blocks" to listOf(container)))
            ?.config?.content_blocks ?: error("did not parse")

    private val row get() = parse(mapOf("id" to "col", "type" to "row", "row_direction" to "vertical", "children" to listOf(
        text("a", eq("a")), text("b", eq("b")), text("c", eq("c")), text("none", empty),
    )))
    private val carousel get() = carousel(0)
    /** The same carousel with its pages rotated by [first], so each page in turn is the one on screen. */
    private fun carousel(first: Int): List<ContentBlock> {
        val pages = listOf(text("a", eq("a")), text("b", eq("b")), text("none", empty))
        return parse(mapOf("id" to "car", "type" to "carousel", "height" to 120, "children" to (pages.drop(first) + pages.take(first))))
    }

    /** The variants composed, in the order of [ids]. */
    private fun drawn(blocks: List<ContentBlock>, rules: Int, sign: String?, ids: List<String>): List<String> {
        val responses: Map<String, Any> = if (sign == null) emptyMap() else mapOf("s_pick" to mapOf("sign" to sign))
        rule.setContent {
            CompositionLocalProvider(LocalPlacementRules provides rules) {
                Box(Modifier.width(390.dp)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), responses = responses, stepId = "s_reveal")
                }
            }
        }
        rule.waitForIdle()
        return ids.filter { rule.onAllNodesWithText("Variant $it", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private val rowIds = listOf("a", "b", "c", "none")

    @Test fun rules3RowComposesEveryVariant() {
        assertEquals("rules 3 (every released SDK): every child, and this reader sees each one", rowIds, drawn(row, 3, "b", rowIds))
    }

    @Test fun rules4RowFirstAnswer() = assertEquals(listOf("a"), drawn(row, 4, "a", rowIds))
    @Test fun rules4RowMiddleAnswer() = assertEquals(listOf("b"), drawn(row, 4, "b", rowIds))
    @Test fun rules4RowLastAnswer() = assertEquals(listOf("c"), drawn(row, 4, "c", rowIds))
    @Test fun rules4RowNoAnswerComposesTheWhenEmptyChild() = assertEquals(listOf("none"), drawn(row, 4, null, rowIds))

    @Test fun rules3CarouselKeepsItsFirstPage() {
        assertEquals("rules 3: the pages are not filtered, the first child is the first page", listOf("a"), drawn(carousel, 3, "b", listOf("a", "b", "none")))
    }

    // Below rules 4 every page is drawn whatever its condition: with each page rotated to the front, that page composes, with an
    // answer that does not match it and with no answer at all (the iOS twin asserts the same pixels).
    private val pageIds = listOf("a", "b", "none")
    @Test fun rules3CarouselDrawsAnUnmatchedFirstPage() = assertEquals(listOf("a"), drawn(carousel(0), 3, "b", pageIds))
    @Test fun rules3CarouselDrawsTheSecondPageWhenFirst() = assertEquals(listOf("b"), drawn(carousel(1), 3, "a", pageIds))
    @Test fun rules3CarouselDrawsTheWhenEmptyPageDespiteAnAnswer() = assertEquals(listOf("none"), drawn(carousel(2), 3, "b", pageIds))
    @Test fun rules3CarouselDrawsAWhenEqualsPageWithNoAnswer() = assertEquals(listOf("a"), drawn(carousel(0), 3, null, pageIds))
    @Test fun noStampCarouselDrawsAnUnmatchedFirstPage() = assertEquals(listOf("b"), drawn(carousel(1), 1, "a", pageIds))

    @Test fun rules4CarouselFirstPageIsTheAnswersPage() {
        assertEquals(listOf("b"), drawn(carousel, 4, "b", listOf("a", "b", "none")))
    }
}
