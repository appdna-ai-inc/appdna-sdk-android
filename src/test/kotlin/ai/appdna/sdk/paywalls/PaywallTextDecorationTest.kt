package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.StyleEngine
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A paywall text element's authored `text_decoration` reaches the drawn style, as the console draws it: an underlined,
 * bold Restore link (`style.elements.restore_text.text_style`) was drawn bold and NOT underlined, because the SDK's text
 * style had no such field. Read through the real paywall parser and the shared `StyleEngine.applyTextStyle` every text
 * element is drawn with. THE CONTROL: the same element with no decoration keeps the base style's (none).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PaywallTextDecorationTest {
    private fun restoreStyle(decoration: String?): TextStyle {
        val ts = buildMap<String, Any> { put("font_size", 13); put("font_weight", 700); if (decoration != null) put("text_decoration", decoration) }
        val config = PaywallConfigParser.parseSinglePaywall("pw_td", mapOf(
            "id" to "pw_td", "name" to "td", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "cta", "type" to "cta", "config" to mapOf("show_restore" to true, "restore_text" to "Restore purchase"),
                "style" to mapOf("elements" to mapOf("restore_text" to mapOf("text_style" to ts))))),
        )) ?: error("paywall did not parse")
        val element = config.sections.first { it.type == "cta" }.style?.elements?.get("restore_text")?.text_style
        return StyleEngine.applyTextStyle(TextStyle(), element)
    }

    @Test fun anUnderlinedRestoreLinkIsUnderlined() {
        val s = restoreStyle("underline")
        println("[g10a2] restore decoration=${s.textDecoration} weight=${s.fontWeight}")
        assertEquals(TextDecoration.Underline, s.textDecoration)
    }

    @Test fun lineThroughAndBothAreDrawn() {
        assertEquals(TextDecoration.LineThrough, restoreStyle("line-through").textDecoration)
        val both = restoreStyle("underline line-through").textDecoration
        assertTrue("both decorations: $both", both?.contains(TextDecoration.Underline) == true && both.contains(TextDecoration.LineThrough))
    }

    @Test fun controlNoDecorationKeepsTheBase() {
        val s = restoreStyle(null)
        println("[g10a2] control decoration=${s.textDecoration}")
        assertTrue("control: an undecorated element drew a decoration (${s.textDecoration})", s.textDecoration == null || s.textDecoration == TextDecoration.None)
    }
}
