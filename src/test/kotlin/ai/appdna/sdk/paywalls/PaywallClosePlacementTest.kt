package ai.appdna.sdk.paywalls

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * `dismiss.inset_top`, `inset_side` and `tile_size`, through the REAL parser and paywall, read off pixels: the rounded
 * square backing is drawn at its authored 34dp (it was the button's 48dp touch target), at its authored distance from the
 * top and the side, and a tap just outside it still closes. The Back button takes the same keys. THE CONTROL: unset, the
 * disc sits 16 in from both edges at twice the glyph. mdpi, so a dp is a pixel; there is no status bar in the test.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallClosePlacementTest {
    @get:Rule val compose = createComposeRule()
    private var closed = 0

    private fun show(dismiss: Map<String, Any>): android.graphics.Bitmap {
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf(
            "id" to "pw", "name" to "p", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "dismiss" to mapOf("style" to "x_button", "color" to "#FF00FF", "glyph_bg_color" to "#FF00FF") + dismiss,
            "sections" to listOf(mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "T"))),
            "cta" to mapOf("text" to "Continue"),
        )) ?: error("paywall did not parse")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = { closed++ })
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        val path = "build/tmp/paywall-close-place/${System.nanoTime()}.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
    }

    /** The box of every pixel of [rgb] in the top 160dp: left, top, width, height. */
    private fun box(b: android.graphics.Bitmap, rgb: Int = 0xFF00FF): List<Int> {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var m = -1
        for (y in 0 until 160) for (x in 0 until b.width) if (b.getPixel(x, y) and 0xFFFFFF == rgb) {
            l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); m = maxOf(m, y)
        }
        return listOf(l, t, r - l + 1, m - t + 1)
    }

    @Test fun aSmallTileIsDrawnAtItsSizeAndPlaceAndKeepsItsTapArea() {
        val b = show(mapOf("glyph_background" to "rounded_square", "glyph_corner_radius" to 0, "size" to 12,
            "tile_size" to 34, "inset_top" to 2, "inset_side" to 20))
        val drawn = box(b)
        println("[close-place] tile=$drawn of ${b.width}")
        assertEquals(listOf(390 - 20 - 34, 2, 34, 34), drawn)
        // 4dp left of the tile and 4dp below it: inside the 48dp touch area (7dp past the tile on each side).
        compose.onRoot().performTouchInput { down(Offset(390f - 20 - 34 - 4, 2f + 34 + 4)); up() }
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals("a tap beside the small tile still closes", 1, closed)
    }

    @Test fun theBackButtonTakesTheSameKeys() {
        val b = show(mapOf("position" to "top_right", "color" to "#00FF00", "glyph_bg_color" to "#00FF00",
            "back" to mapOf("enabled" to true, "style" to "arrow", "color" to "#FF00FF", "size" to 40, "tile_size" to 40, "inset_top" to 0, "inset_side" to 0)))
        // The disc is translucent black over white: its leftmost grey pixel is the box's edge.
        val y = 20
        val first = (0 until 60).first { b.getPixel(it, y) and 0xFFFFFF != 0xFFFFFF }
        println("[close-place] back disc starts at x=$first")
        assertEquals("the Back box starts at the screen's edge", 0f, first.toFloat(), 1f)
    }

    @Test fun theControlUnsetKeepsTheShippedPlace() {
        val drawn = box(show(emptyMap()))
        println("[close-place] unset=$drawn")
        assertEquals(390 - 16 - 32f, drawn[0].toFloat(), 1f)
        assertEquals(16f, drawn[1].toFloat(), 1f)
        assertEquals(32f, drawn[2].toFloat(), 1f)
    }
}
