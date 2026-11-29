package ai.appdna.sdk

import ai.appdna.sdk.feedback.SurveyConfig
import ai.appdna.sdk.messages.MessageConfigParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SPEC-551 (#2415): the new survey-theme and message-content fields parse; old configs parse unchanged. */
class SurfaceChromeParsingTest {
    private fun survey(theme: Map<String, Any>?): SurveyConfig = SurveyConfig.fromMap(
        mapOf(
            "name" to "p", "survey_type" to "custom",
            "questions" to listOf(mapOf("id" to "q1", "type" to "free_text", "text" to "Q")),
            "trigger_rules" to mapOf("event" to "e"),
            "appearance" to (mapOf<String, Any>("presentation" to "modal") + (theme?.let { mapOf("theme" to it) } ?: emptyMap())),
        ),
    )!!

    private val fields = mapOf(
        "option_stroke_color" to "#112233", "option_stroke_width" to 2, "option_selected_color" to "#445566",
        "progress_track_color" to "#778899", "progress_fill_color" to "#AABBCC", "required_marker" to "dot", "cta_height" to 60,
    )

    @Test fun flatSurveyThemeFieldsParse() {
        val t = survey(fields + mapOf("background_color" to "#FFFFFF")).appearance.resolveTheme(false)!!
        assertEquals("#112233", t.optionStrokeColor)
        assertEquals(2.0, t.optionStrokeWidth!!, 0.0)
        assertEquals("#445566", t.optionSelectedColor)
        assertEquals("#778899", t.progressTrackColor)
        assertEquals("#AABBCC", t.progressFillColor)
        assertEquals("dot", t.resolvedRequiredMarker)
        assertEquals(60.0, t.ctaHeight!!, 0.0)
    }

    @Test fun lightDarkSurveyThemeMergesTheNewFields() {
        val c = survey(mapOf("light" to fields, "dark" to mapOf("option_stroke_color" to "#000001", "required_marker" to "label")))
        val dark = c.appearance.resolveTheme(true)!!
        assertEquals("#000001", dark.optionStrokeColor)
        assertEquals("label", dark.resolvedRequiredMarker)
        assertEquals("#445566", dark.optionSelectedColor) // falls back to light
        assertEquals("#112233", c.appearance.resolveTheme(false)!!.optionStrokeColor)
    }

    @Test fun unknownRequiredMarkerIsNoneAndAnOldThemeParsesUnchanged() {
        assertEquals("none", survey(mapOf("required_marker" to "asterisk")).appearance.resolveTheme(false)!!.resolvedRequiredMarker)
        val old = survey(mapOf("background_color" to "#FFFFFF", "accent_color" to "#6366F1")).appearance.resolveTheme(false)!!
        assertNull(old.optionStrokeColor); assertNull(old.ctaHeight); assertNull(old.requiredMarker)
        assertEquals("none", old.resolvedRequiredMarker)
        assertEquals("#6366F1", old.accentColor)
    }

    private fun msg(content: Map<String, Any>) = MessageConfigParser.parseSingleMessage(
        mapOf("name" to "m", "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
    )!!.content

    @Test fun messageCtaHeightAndCloseStyleParse() {
        val c = msg(mapOf("title" to "t", "cta_height" to 56, "close_button_style" to "plain"))
        assertEquals(56.0, c.cta_height!!, 0.0)
        assertEquals("plain", c.resolvedCloseButtonStyle)
        assertEquals("disc", msg(mapOf("title" to "t", "close_button_style" to "ring")).resolvedCloseButtonStyle)
        val old = msg(mapOf("title" to "t", "cta_text" to "Go"))
        assertNull(old.cta_height); assertEquals("disc", old.resolvedCloseButtonStyle); assertEquals("Go", old.cta_text)
    }
}
