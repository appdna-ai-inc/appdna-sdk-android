package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Colour keys of the purchase elements, read off the PIXELS of the real `PaywallScreen`: the consent box, its words and its
 * link, the footer note's chip and the disc timeline's subtitles. Every case has its control: the same paywall without the
 * key draws none of that colour, so a key that is decoded and never drawn fails. iOS: `PaywallColourKeysRenderTests`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallColourKeysRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val green = "#00B050"

    private fun render(cta: Map<String, Any>, extra: List<Map<String, Any>> = emptyList()) {
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_colours", mapOf(
            "id" to "pw_colours", "name" to "Colour keys", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(
                mapOf("id" to "y", "product_id" to "app.synthetic.annual", "label" to "Annual", "price_display" to "\$0.00", "use_store_price" to false, "is_default" to true),
            )))) + extra + listOf(mapOf("id" to "c", "type" to "cta", "data" to cta)),
            "cta" to mapOf("text" to "Start trial"),
        )) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    /** How many pixels of the whole paywall are exactly (±6 a channel) [green]: solid fills and the cores of glyphs. */
    private fun greenPixels(name: String): Int {
        val path = "build/tmp/colour-keys/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if ((p shr 16 and 0xFF) <= 6 && kotlin.math.abs((p shr 8 and 0xFF) - 0xB0) <= 6 && kotlin.math.abs((p and 0xFF) - 0x50) <= 6) n++
        }
        return n.also { println("[colour-keys] $name green=$it") }
    }
    private fun tick() {
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_CONSENT_BOX, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
    }

    private val words = "I agree to the terms of renewal and billing"
    private val linked = "I agree to the [terms of renewal](https://example.com/terms)"

    @Test fun `consent_checkbox_color fills the ticked box`() {
        render(mapOf("consent_text" to words, "consent_checkbox_color" to green))
        assertEquals("an unticked box is not filled", 0, greenPixels("box-unticked"))
        tick()
        // 22 x 22 dp at 2x is 1936 px, less the rounded corners and the tick.
        assertTrue("the ticked box is the authored colour", greenPixels("box-ticked") > 1_000)
    }
    @Test fun `CONTROL without consent_checkbox_color the ticked box is not that colour`() {
        render(mapOf("consent_text" to words)); tick()
        assertEquals(0, greenPixels("box-unset"))
    }

    @Test fun `consent_text_color draws the consent words`() {
        render(mapOf("consent_text" to words, "consent_text_color" to green))
        assertTrue(greenPixels("text") > 150)
    }
    @Test fun `CONTROL without consent_text_color the words are not that colour`() {
        render(mapOf("consent_text" to words))
        assertEquals(0, greenPixels("text-unset"))
    }

    @Test fun `consent_link_color draws the link, and only the link`() {
        render(mapOf("consent_text" to linked, "consent_link_color" to green))
        assertTrue(greenPixels("link") > 60)
    }
    @Test fun `CONTROL consent_link_color on words with no link colours nothing`() {
        render(mapOf("consent_text" to words, "consent_link_color" to green))
        assertEquals(0, greenPixels("link-none"))
    }
    @Test fun `CONTROL without consent_link_color the link is not that colour`() {
        render(mapOf("consent_text" to linked))
        assertEquals(0, greenPixels("link-unset"))
    }

    @Test fun `footer_note_bg_color fills the note's chip`() {
        render(mapOf("footer_note_text" to "No payment due now", "footer_note_bg_color" to green))
        assertTrue(greenPixels("note") > 3_000)
    }
    @Test fun `CONTROL without footer_note_bg_color the chip is not that colour`() {
        render(mapOf("footer_note_text" to "No payment due now"))
        assertEquals(0, greenPixels("note-unset"))
    }

    private fun timeline(extra: Map<String, Any>) = listOf(mapOf("id" to "t", "type" to "timeline", "data" to mapOf(
        "marker_style" to "icon_disc", "items" to listOf(
            mapOf("title" to "Today", "subtitle" to "Full access to every plan", "icon" to "lock", "icon_bg_color" to "#F97316"),
            mapOf("title" to "Day 14", "subtitle" to "You are charged", "icon" to "star", "icon_bg_color" to "#8B5CF6"),
        )) + extra))
    @Test fun `subtitle_text_color draws the disc timeline's subtitles`() {
        render(emptyMap(), timeline(mapOf("subtitle_text_color" to green)))
        assertTrue(greenPixels("timeline-subtitle") > 100)
    }
    @Test fun `CONTROL without subtitle_text_color they are not that colour`() {
        render(emptyMap(), timeline(emptyMap()))
        assertEquals(0, greenPixels("timeline-subtitle-unset"))
    }
}
