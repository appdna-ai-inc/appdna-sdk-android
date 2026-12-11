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

/** `author_style` styles the author on the `minimal` testimonial (the dash line and the pill), under the `author_name` element. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class TestimonialMinimalAuthorRenderTest {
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

    private val author = mapOf("author_style" to mapOf("color" to "#B00020", "font_size" to 18))
    private fun name(cfg: Map<String, Any>, st: Map<String, Any>? = null, text: String = "— A. Reader") =
        style(text, mapOf("id" to "t", "type" to "testimonial", "style" to st, "config" to mapOf("layout" to "minimal", "quote" to "It works.", "author_name" to "A. Reader") + cfg))

    @Test fun `the dash line`() = name(author).let { assertEquals(18.sp, it.fontSize); assertEquals(Color(0xFFB00020), it.color) }
    @Test fun `the pill`() = assertEquals(18.sp, name(author + ("author_bg_color" to "#EEEEEE"), text = "A. Reader").fontSize)

    @Test fun `control - the element wins`() = assertEquals(15.sp, name(author, element("author_name", mapOf("font_size" to 15))).fontSize)
    @Test fun `control - unset`() = assertEquals(12.sp, name(emptyMap()).fontSize)
}
