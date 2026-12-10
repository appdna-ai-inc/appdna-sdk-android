package ai.appdna.sdk.paywalls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A features row's type is authorable in the list, `centered` and string rows: `item_font_size`, `item_font_weight`, and the
 * `item_text` element (which wins over `item`). The item keys win over the element, as the console draws. Unset keeps 16.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class FeaturesRowTypeRenderTest {
    @get:Rule val compose = createComposeRule()

    /** The laid-out style of the text on screen, through the real PaywallScreen on a white page. */
    private fun style(text: String, vararg sections: Map<String, Any?>): TextStyle {
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF")),
            "sections" to sections.map { s -> s.filterValues { it != null } }, "cta" to mapOf("text" to "Continue"))) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val out = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out.first().layoutInput.style
    }

    private fun element(key: String, style: Map<String, Any>) = mapOf("elements" to mapOf(key to mapOf("text_style" to style)))

    private val rows = mapOf("items" to listOf(mapOf("text" to "First row")))
    private fun row(cfg: Map<String, Any>, st: Map<String, Any>? = null, base: Map<String, Any> = rows) =
        style("First row", mapOf("id" to "f", "type" to "features", "style" to st, "config" to base + cfg))

    @Test fun `item_font_size list`() = assertEquals(21.sp, row(mapOf("item_font_size" to 21)).fontSize)
    @Test fun `item_font_size centered`() = assertEquals(21.sp, row(mapOf("item_font_size" to 21, "layout_type" to "centered")).fontSize)
    @Test fun `item_font_size strings`() = assertEquals(21.sp, row(mapOf("item_font_size" to 21), base = mapOf("features" to listOf("First row"))).fontSize)
    @Test fun `item_font_weight list`() = assertEquals(FontWeight.SemiBold, row(mapOf("item_font_weight" to "semibold")).fontWeight)
    @Test fun `item_font_weight centered`() = assertEquals(FontWeight.Bold, row(mapOf("item_font_weight" to "bold", "layout_type" to "centered")).fontWeight)
    @Test fun `the item_text element`() = row(emptyMap(), element("item_text", mapOf("font_size" to 19, "color" to "#B00020"))).let { assertEquals(19.sp, it.fontSize); assertEquals(Color(0xFFB00020), it.color) }
    @Test fun `item_text wins over item`() = assertEquals(19.sp, row(emptyMap(), mapOf("elements" to mapOf("item_text" to mapOf("text_style" to mapOf("font_size" to 19)), "item" to mapOf("text_style" to mapOf("font_size" to 11))))).fontSize)
    @Test fun `the item keys win over the element`() = assertEquals(21.sp, row(mapOf("item_font_size" to 21), element("item", mapOf("font_size" to 19))).fontSize)

    @Test fun `control - the item element alone`() = assertEquals(19.sp, row(emptyMap(), element("item", mapOf("font_size" to 19))).fontSize)
    @Test fun `control - unset list`() = row(emptyMap()).let { assertEquals(16.sp, it.fontSize); assertEquals(true, it.fontWeight == null || it.fontWeight == FontWeight.Normal) }
    @Test fun `control - unset centered`() = row(mapOf("layout_type" to "centered")).let { assertEquals(16.sp, it.fontSize); assertEquals(true, it.fontWeight == null || it.fontWeight == FontWeight.Normal) }
    @Test fun `control - chips already read the size`() = assertEquals(21.sp, row(mapOf("item_font_size" to 21, "layout_type" to "chips"), base = mapOf("features" to listOf("First row"))).fontSize)
}
