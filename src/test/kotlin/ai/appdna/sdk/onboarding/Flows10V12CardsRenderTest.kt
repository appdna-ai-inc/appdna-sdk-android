package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 v12 card looks (#2739–#2742) drawn by the REAL renderer (`ContentBlockRendererView`) and read back from the
 * Roborazzi frame. Every test keeps its control in the same test: the same block with nothing authored draws what it
 * always drew, so a harness that cannot see the look fails rather than passes. Synthetic data only. Mirrors iOS
 * `Flows10V12CardsRenderTests` and the console's `*-v12` tests.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class Flows10V12CardsRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private fun show(list: List<ContentBlock>) {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/flows10-v12-cards/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun isMagenta(c: Int) =
        android.graphics.Color.red(c) > 220 && android.graphics.Color.green(c) < 50 && android.graphics.Color.blue(c) > 220
    private fun isCyan(c: Int) =
        android.graphics.Color.red(c) < 50 && android.graphics.Color.green(c) > 200 && android.graphics.Color.blue(c) > 200

    /** The bounding box (px) of the pixels `test` accepts, or null. */
    private fun box(f: android.graphics.Bitmap, test: (Int) -> Boolean): android.graphics.Rect? {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until f.height) for (x in 0 until f.width) if (test(f.getPixel(x, y))) {
            l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); b = maxOf(b, y)
        }
        return if (r < 0) null else android.graphics.Rect(l, t, r, b)
    }

    private val density get() = compose.density.density

    // ── #2739 carousel peek ────────────────────────────────────────────────

    private fun page(id: String, hex: String): Map<String, Any> =
        mapOf("id" to id, "type" to "stack", "height" to 100, "element_width" to "100%", "block_style" to mapOf("background_color" to hex), "children" to emptyList<Any>())

    private fun carousel(fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "car", "type" to "carousel", "height" to 100, "field_config" to fc,
        "children" to listOf(page("p1", "#FF00FF"), page("p2", "#00FFFF"), page("p3", "#00FFFF")),
    )

    @Test
    fun aCarouselWithPeekShowsTheNextCardAtTheTrailingEdge() {
        show(blocks(carousel(emptyMap())))
        val before = frame()
        val full = box(before, ::isMagenta)
        assertNotNull("control: the first page is drawn", full)
        assertNull("control: no second page in view", box(before, ::isCyan))

        show(blocks(carousel(mapOf("peek" to 40, "spacing" to 10, "show_indicators" to false))))
        val f = frame()
        val first = box(f, ::isMagenta) ?: error("no first page")
        val next = box(f, ::isCyan) ?: error("the next page does not peek")
        assertEquals("the first page is 50dp narrower", (full!!.width() - 50 * density), first.width().toFloat(), 3 * density)
        assertEquals("the next page starts 10dp after it", 10 * density, (next.left - first.right).toFloat(), 3 * density)
        assertEquals("…and 40dp of it shows", 40 * density, (next.width()).toFloat(), 3 * density)
    }

    // ── #2740 timeline cards ───────────────────────────────────────────────

    private fun timeline(fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "tl", "type" to "timeline", "completed_color" to "#00FFFF", "line_color" to "#000000", "field_config" to fc,
        "timeline_items" to listOf(
            mapOf("id" to "a", "title" to "First", "status" to "completed"),
            mapOf("id" to "b", "title" to "Second", "status" to "current", "icon" to "★"),
            mapOf("id" to "c", "title" to "Third", "status" to "upcoming"),
        ),
    )

    @Test
    fun aTimelineWithItemCardsDrawsCardsJoinedByAConnector() {
        show(blocks(timeline(emptyMap())))
        assertEquals("control: no cards", 0, compose.onAllNodesWithTag("timeline_card_0", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertNull("control: nothing magenta", box(frame(), ::isMagenta))

        show(blocks(timeline(mapOf("item_card_color" to "#FF00FF", "current_card_border_color" to "#000000", "line_width" to 6))))
        val c0 = compose.onNodeWithTag("timeline_card_0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val c1 = compose.onNodeWithTag("timeline_card_1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val line = compose.onNodeWithTag("timeline_connector_0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the connector is 6dp wide", 6f, (line.right - line.left).value, 0.6f)
        assertEquals("…and fills the 20dp gap between the cards", (c1.top - c0.bottom).value, (line.bottom - line.top).value, 0.6f)
        assertEquals("…under the disc centre", 28f, ((line.left + line.right).value / 2f) - c0.left.value, 0.6f)
        val f = frame()
        val cx = ((line.left + line.right).value / 2f * density).toInt()
        val cy = ((line.top + line.bottom).value / 2f * density).toInt()
        assertTrue("the connector below a completed item is the completed colour", isCyan(f.getPixel(cx, cy)))
        val cardMid = ((c0.top + c0.bottom).value / 2f * density).toInt()
        assertTrue("the card is filled", isMagenta(f.getPixel((c0.right.value * density).toInt() - 20, cardMid)))
    }

    // ── #2741 stack_align ──────────────────────────────────────────────────

    private fun card(place: String?): Map<String, Any> = mapOf(
        "id" to "card", "type" to "stack", "height" to 150, "alignment" to "top_left",
        "children" to listOf(
            mapOf(
                "id" to "cap", "type" to "text", "text" to "M",
                "block_style" to mapOf("background_color" to "#FF00FF", "padding_top" to 10, "padding_bottom" to 10, "padding_left" to 10, "padding_right" to 10),
                "field_config" to (if (place != null) mapOf("stack_align" to place) else emptyMap<String, Any>()),
            ),
        ),
    )

    @Test
    fun aStackChildWithStackAlignSitsWhereItSaysNotWhereTheStackAligns() {
        show(blocks(card(null)))
        val top = box(frame(), ::isMagenta) ?: error("control: the layer is drawn")
        show(blocks(card("bottom_right")))
        val br = box(frame(), ::isMagenta) ?: error("no placed layer")
        val h = top.height()
        assertEquals("bottom_right: at the stack's bottom", (150 * density - h), (br.top - top.top).toFloat(), 4 * density)
        show(blocks(card("center")))
        val c = box(frame(), ::isMagenta) ?: error("no centred layer")
        assertEquals("center: half way down", (150 * density - h) / 2f, (c.top - top.top).toFloat(), 4 * density)
    }

    // ── #2742 rotation + stack offsets ─────────────────────────────────────

    private fun tile(fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "tile", "type" to "stack", "height" to 100, "element_width" to "200px",
        "block_style" to mapOf("background_color" to "#FF00FF"), "field_config" to fc, "children" to emptyList<Any>(),
    )

    @Test
    fun aRotatedBlockIsDrawnTurnedWithoutMovingItsNeighbours() {
        show(blocks(mapOf("id" to "sp", "type" to "spacer", "spacer_height" to 120), tile(emptyMap())))
        val upright = box(frame(), ::isMagenta) ?: error("control: the tile is drawn")
        assertEquals("control: upright, 100dp tall", 100 * density, upright.height().toFloat(), 3 * density)

        show(blocks(mapOf("id" to "sp", "type" to "spacer", "spacer_height" to 120), tile(mapOf("rotation" to 20))))
        val turned = box(frame(), ::isMagenta) ?: error("no turned tile")
        assertTrue("turned 20°, its drawn box is taller than 100dp", turned.height() > 140 * density)
        assertEquals("…about its centre", upright.exactCenterY(), turned.exactCenterY(), 3 * density)
    }

    private fun layered(fc: Map<String, Any>): List<Map<String, Any>> = listOf(
        mapOf("id" to "sp", "type" to "spacer", "spacer_height" to 120),
        mapOf(
            "id" to "st", "type" to "stack", "height" to 100, "alignment" to "top_left",
            "children" to listOf(
                mapOf(
                    "id" to "face", "type" to "text", "text" to "M", "field_config" to fc,
                    "block_style" to mapOf("background_color" to "#FF00FF", "padding_top" to 10, "padding_bottom" to 10, "padding_left" to 10, "padding_right" to 10),
                ),
            ),
        ),
    )

    @Test
    fun aStackLayerWithAnOffsetReachesPastTheStacksEdge() {
        show(blocks(*layered(emptyMap()).toTypedArray()))
        val placed = box(frame(), ::isMagenta) ?: error("control: the layer is drawn")
        show(blocks(*layered(mapOf("stack_offset_x" to 30, "stack_offset_y" to -40)).toTypedArray()))
        val nudged = box(frame(), ::isMagenta) ?: error("no nudged layer")
        assertEquals("40dp up, above the stack's top edge and unclipped", -40 * density, (nudged.top - placed.top).toFloat(), 3 * density)
        assertEquals("…the whole layer drawn", placed.height().toFloat(), nudged.height().toFloat(), 3 * density)
        assertEquals("30dp right", 30 * density, (nudged.left - placed.left).toFloat(), 3 * density)
    }
}
