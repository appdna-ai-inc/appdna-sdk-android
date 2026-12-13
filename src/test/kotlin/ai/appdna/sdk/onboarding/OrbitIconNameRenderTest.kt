package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An `orbiting_icons` loader item whose `icon` is an icon NAME draws the glyph in white in its disc, by the REAL block
 * renderer; it printed the word. The disc is magenta on black and the orbit is held still. Controls: an emoji is still
 * text, a name no table maps draws nothing (as iOS), and an item with no icon is an empty disc.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h600dp-mdpi")
class OrbitIconNameRenderTest {
    @get:Rule val compose = createComposeRule()

    /** White pixels, and magenta pixels, in the frame. */
    private fun draw(name: String, icon: String?): Pair<Int, Int> {
        val item = mutableMapOf<String, Any>("label" to "", "icon_bg_color" to "#FF00FF", "icon_size" to 60, "icon_orbit_angle" to 0, "duration_ms" to 60000)
        icon?.let { item["icon"] = it }
        val list = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
            mapOf("id" to "o", "type" to "animated_loading", "loading_variant" to "orbiting_icons", "text" to "", "loading_items" to listOf(item),
                "field_config" to mapOf("size" to 260, "orbit_radius" to 100, "central_size" to 24, "central_bg_color" to "#0000FF", "ring_opacity" to 0, "orbit_duration_ms" to 0)),
        )))?.config?.content_blocks ?: error("no blocks")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme { Box(Modifier.fillMaxSize().background(Color.Black).padding(20.dp)) { ContentBlockRendererView(blocks = list, onAction = {}, toggleValues = mutableMapOf()) } }
        }
        compose.mainClock.advanceTimeBy(500)
        val path = "build/tmp/orbit-icon/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var white = 0; var magenta = 0
        for (y in 0 until b.height) for (x in 0 until b.width) {
            val p = b.getPixel(x, y); val r = (p shr 16) and 255; val g = (p shr 8) and 255; val bl = p and 255
            if (r > 235 && g > 235 && bl > 235) white++ else if (r > 235 && g < 20 && bl > 235) magenta++
        }
        println("[orbit-icon] $name white=$white magenta=$magenta")
        assertTrue("the disc is drawn ($magenta)", magenta > 500)
        return white to magenta
    }

    private fun words(w: String) = compose.onAllNodesWithText(w, useUnmergedTree = true).fetchSemanticsNodes().size

    @Test fun aNameDrawsItsGlyphNotTheWord() {
        val (white, _) = draw("sparkles", "sparkles")
        assertEquals("the word is not printed", 0, words("sparkles"))
        assertTrue("a white glyph is in the disc ($white)", white > 40)
    }

    @Test fun aDottedNameDrawsItsGlyph() {
        val (white, _) = draw("heart", "heart.fill")
        assertEquals(0, words("heart.fill"))
        assertTrue("a white glyph is in the disc ($white)", white > 40)
    }

    @Test fun aNameNoTableMapsDrawsNothing() {
        val (white, _) = draw("unknown", "no.such.symbol")
        assertEquals(0, words("no.such.symbol")); assertEquals(0, words("?"))
        assertEquals(0, white)
    }

    @Test fun control_anEmojiIsStillText() { draw("emoji", "\u2728"); assertEquals(1, words("\u2728")) }

    @Test fun control_noIconIsAnEmptyDisc() { assertEquals(0, draw("none", null).first) }
}
