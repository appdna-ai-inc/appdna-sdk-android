package ai.appdna.sdk

import ai.appdna.sdk.core.SystemPageDark
import ai.appdna.sdk.messages.MessageDarkDefault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The system-page rule in dark: a button fill it moves to the dark ink gets a label that reads on it, authored or not.
 * An unset label is drawn in the renderer's default white, so the label drawn is `text_color ?: "#FFFFFF"`.
 * Synthetic content only. The shared fixture `dto_parsing/system_page_dark_button_label` drives the same rule through
 * the real parsers.
 */
class SystemPageDarkLabelTest {
    @Suppress("UNCHECKED_CAST")
    private fun dark(o: Any?): Map<String, Any?> = ((o as Map<String, Any?>)["dark"] as? Map<String, Any?>) ?: emptyMap()
    private fun drawn(o: Map<String, Any?>, label: String = "text_color"): String =
        (dark(o)[label] ?: o[label] ?: "#FFFFFF") as String
    private fun fill(o: Map<String, Any?>, key: String = "bg_color"): String = (dark(o)[key] ?: o[key]) as String

    @Suppress("UNCHECKED_CAST")
    @Test fun `a black paywall CTA and CTA section with no label each get a readable label`() {
        val doc = mapOf<String, Any>(
            "cta" to mapOf("text" to "Go", "style" to mapOf("bg_color" to "#000000")),
            "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "c", "type" to "cta", "config" to mapOf("cta_bg_color" to "#0A0A0A")))),
        )
        val out = SystemPageDark.paywall(doc)
        val style = (out["cta"] as Map<String, Any?>)["style"] as Map<String, Any?>
        assertEquals("#F5F5F7", fill(style))
        assertTrue(MessageDarkDefault.contrast(drawn(style), fill(style)) >= 3.0)
        val cfg = (((out["layout"] as Map<String, Any?>)["sections"] as List<*>)[0] as Map<String, Any?>)["config"] as Map<String, Any?>
        assertTrue(MessageDarkDefault.contrast(drawn(cfg, "cta_text_color"), fill(cfg, "cta_bg_color")) >= 3.0)
        assertNull("light is unchanged", style["text_color"])
    }

    @Suppress("UNCHECKED_CAST")
    @Test fun `onboarding buttons, a Typography-only label and a multi-buttons child each read and an outline gets no label`() {
        val blocks = listOf(
            mapOf("id" to "a", "type" to "button", "bg_color" to "#000000"),
            mapOf("id" to "b", "type" to "button", "bg_color" to "#000000", "style" to mapOf("color" to "#FFFFFF")),
            mapOf("id" to "m", "type" to "multi_buttons", "children" to listOf(mapOf("id" to "c", "type" to "button", "bg_color" to "#000000"))),
            mapOf("id" to "o", "type" to "button", "variant" to "outline", "bg_color" to "#000000"),
        )
        val flow = mapOf<String, Any>("settings" to emptyMap<String, Any>(), "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to mapOf("content_blocks" to blocks))))
        val out = SystemPageDark.flow(flow)
        val walked = (((out["steps"] as List<*>)[0] as Map<String, Any?>)["layout"] as Map<String, Any?>)["content_blocks"] as List<Map<String, Any?>>
        val child = (walked[2]["children"] as List<Map<String, Any?>>)[0]
        for (x in listOf(walked[0], walked[1], child)) assertTrue(MessageDarkDefault.contrast(drawn(x), fill(x)) >= 3.0)
        assertEquals(mapOf("bg_color" to "#F5F5F7"), dark(walked[3]))
    }

    @Suppress("UNCHECKED_CAST")
    @Test fun `an author's own dark label wins and a readable fill is left alone`() {
        val doc = mapOf<String, Any>("cta" to mapOf("style" to mapOf("bg_color" to "#000000", "dark" to mapOf("text_color" to "#222222"))))
        val style = ((SystemPageDark.paywall(doc)["cta"] as Map<String, Any?>)["style"]) as Map<String, Any?>
        assertEquals(mapOf("bg_color" to "#F5F5F7", "text_color" to "#222222"), dark(style))
        val blue = mapOf<String, Any>("cta" to mapOf("style" to mapOf("bg_color" to "#2F5BD3")))
        assertEquals(emptyMap<String, Any?>(), dark((SystemPageDark.paywall(blue)["cta"] as Map<String, Any?>)["style"]))
    }
}
