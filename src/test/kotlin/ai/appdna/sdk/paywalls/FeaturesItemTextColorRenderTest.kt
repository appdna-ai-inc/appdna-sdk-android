package ai.appdna.sdk.paywalls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A paywall features section's `item_text_color` colours its rows in EVERY layout (the list, `centered`, a grid, plain
 * strings, chips) and wins over the `item` element's colour; unset keeps each one's own colour. Read off the laid-out text
 * through the real `PaywallScreen`, white page. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class FeaturesItemTextColorRenderTest {
    @get:Rule val compose = createComposeRule()
    private val items = mapOf("items" to listOf(mapOf("text" to "First row", "subtitle" to "Under it"), mapOf("text" to "Second row")))
    private val strings = mapOf("features" to listOf("First row", "Second row"))
    private val authored = Color(0xFFB00020)
    private val set = mapOf("item_text_color" to "#B00020")
    private val ink = Color(0xFF111827)

    private fun element(key: String, style: Map<String, Any>) = mapOf("elements" to mapOf(key to mapOf("text_style" to style)))

    private fun rowColor(cfg: Map<String, Any>, style: Map<String, Any> = emptyMap(), row: String = "First row"): Color {
        val config = PaywallConfigParser.parseSinglePaywall("pw_f", mapOf("id" to "pw_f", "name" to "F",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF")),
            "sections" to listOf(mapOf("id" to "f", "type" to "features", "style" to style, "config" to cfg)),
            "cta" to mapOf("text" to "Continue"))) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
        val out = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(row, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out.first().layoutInput.style.color
    }

    @Test fun `the list`() = assertEquals(authored, rowColor(items + set))
    @Test fun `the list, its second row`() = assertEquals(authored, rowColor(items + set, row = "Second row"))
    @Test fun `plain string rows`() = assertEquals(authored, rowColor(strings + set))
    @Test fun `the centered layout`() = assertEquals(authored, rowColor(items + set + ("layout_type" to "centered")))
    @Test fun `the grid`() = assertEquals(authored, rowColor(items + set + ("feature_columns" to 2)))
    @Test fun `it wins over the item element's colour`() = assertEquals(authored, rowColor(items + set, element("item", mapOf("color" to "#00AA00"))))

    @Test fun `control - chips already read it`() = assertEquals(authored, rowColor(strings + set + ("layout_type" to "chips")))
    @Test fun `control - unset list`() = assertEquals(ink, rowColor(items))
    @Test fun `control - blank is unset`() = assertEquals(ink, rowColor(items + ("item_text_color" to "")))
    @Test fun `control - unset plain strings`() = assertEquals(ink, rowColor(strings))
    @Test fun `control - unset centered`() = assertEquals(ink, rowColor(items + ("layout_type" to "centered")))
    @Test fun `control - unset grid`() = assertEquals(ink, rowColor(items + ("feature_columns" to 2)))
    @Test fun `control - the item element's colour alone`() = assertEquals(Color(0xFF00AA00), rowColor(items, element("item", mapOf("color" to "#00AA00"))))
    @Test fun `control - the subtitle keeps its own ink`() = assertEquals(ink.copy(alpha = 0.7f), rowColor(items + set, row = "Under it"))
}
