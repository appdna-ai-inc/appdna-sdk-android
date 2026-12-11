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

/** A plan's subtitle takes its own size and colour, and the plans section's `description` element under them, on a stacked card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanSubtitleStyleRenderTest {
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

    private fun sub(plan: Map<String, Any> = emptyMap(), st: Map<String, Any>? = null, display: String? = "vertical_stack") = style("Billed once a year",
        mapOf("id" to "p", "type" to "plans", "style" to st, "config" to mapOf("plan_display_style" to display, "show_plan_subtitles" to true, "plans" to listOf(
            mapOf<String, Any>("id" to "y", "product_id" to "app.synthetic.y", "label" to "Annual", "price_display" to "\$9", "use_store_price" to false, "description" to "Billed once a year", "is_default" to true) + plan))))

    @Test fun `subtitle_font_size`() = assertEquals(17.sp, sub(mapOf("subtitle_font_size" to 17)).fontSize)
    @Test fun `subtitle_color`() = assertEquals(Color(0xFFB00020), sub(mapOf("subtitle_color" to "#B00020")).color)
    @Test fun `the description element weight`() = assertEquals(FontWeight(600), sub(st = element("description", mapOf("font_weight" to 600))).fontWeight)
    @Test fun `the plan's own size wins over the element`() = assertEquals(17.sp, sub(mapOf("subtitle_font_size" to 17), element("description", mapOf("font_size" to 11))).fontSize)

    @Test fun `control - unset`() = assertEquals(12.sp, sub().fontSize)
    @Test fun `control - another layout already reads the size`() = assertEquals(17.sp, sub(mapOf("subtitle_font_size" to 17), display = "horizontal_scroll").fontSize)
}
