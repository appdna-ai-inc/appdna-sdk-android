package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
 * flows10 v9n looks drawn by the REAL renderer (`ContentBlockRendererView`) and read back from the Roborazzi frame.
 * Every test keeps a control in the same test: the same block with nothing authored draws what it always drew, so a
 * harness that cannot see the colour under test fails rather than passes. Synthetic data only. Mirrors iOS
 * `Flows10V9nRenderTests` and the console's `flows10-v9n-looks.test.tsx`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class Flows10V9nRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    /** One `setContent` per test (Compose allows no second); later calls swap the blocks the same tree draws. */
    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private fun show(list: List<ContentBlock>, values: MutableMap<String, Any> = mutableMapOf()) {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = values)
                        }
                    }
                }
            }
        }
        // With the clock paused (`autoAdvance = false`) a swap of [current] is only recomposed on the next frame, and
        // waitForIdle does not produce one: without this the second `show` measured the FIRST blocks again.
        if (!compose.mainClock.autoAdvance) compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/flows10-v9n/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun isMagenta(c: Int) =
        android.graphics.Color.red(c) > 220 && android.graphics.Color.green(c) < 50 && android.graphics.Color.blue(c) > 220

    private fun countMagenta(f: android.graphics.Bitmap): Int {
        var n = 0
        for (y in 0 until f.height step 2) for (x in 0 until f.width step 2) if (isMagenta(f.getPixel(x, y))) n++
        return n
    }

    // ── radio_unselected_fill_color ────────────────────────────────────────

    private fun select(extra: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "s", "type" to "input_select", "field_id" to "kit",
        "field_config" to (mapOf<String, Any>("display_style" to "stacked") + extra),
        "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a")),
    )

    @Test
    fun anUnselectedRadioIsASolidDiscInTheAuthoredColour() {
        show(blocks(select(emptyMap())))
        assertEquals("control: no disc", 0, compose.onAllNodesWithTag("select_indicator_disc", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("control: nothing magenta", 0, countMagenta(frame()))

        show(blocks(select(mapOf("radio_unselected_fill_color" to "#FF00FF"))))
        val disc = compose.onNodeWithTag("select_indicator_disc", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("the disc is 22dp", 22f, (disc.right - disc.left).value, 0.6f)
        val f = frame()
        val d = compose.density.density
        val cx = ((disc.left + disc.right).value / 2f * d).toInt()
        val cy = ((disc.top + disc.bottom).value / 2f * d).toInt()
        assertTrue("the disc centre is filled, not a ring", isMagenta(f.getPixel(cx, cy)))
        assertTrue("…and a solid area of it", countMagenta(f) > 50)
    }

    // ── input_text_align ───────────────────────────────────────────────────

    /** The horizontal span (px) of the magenta pixels in the frame. */
    private fun magentaSpan(f: android.graphics.Bitmap): IntRange? {
        var lo = Int.MAX_VALUE
        var hi = -1
        for (y in 0 until f.height step 2) for (x in 0 until f.width) {
            if (isMagenta(f.getPixel(x, y))) { lo = minOf(lo, x); hi = maxOf(hi, x) }
        }
        return if (hi < 0) null else lo..hi
    }

    private fun field(type: String, extra: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "f", "type" to type, "field_id" to "town", "field_placeholder" to "Town",
        "field_style" to mapOf("placeholder_color" to "#FF00FF", "font_size" to 20),
        "field_config" to (mapOf<String, Any>("show_prefix_icon" to false) + extra),
    )

    @Test
    fun aCentredLocationPlaceholderSitsInTheMiddleOfTheField() {
        show(blocks(field("input_location", emptyMap())))
        val f0 = frame()
        val control = magentaSpan(f0) ?: error("harness: the magenta placeholder is visible")
        val mid = f0.width / 2
        assertTrue("control: the placeholder starts at the field's leading side", control.last < mid)

        show(blocks(field("input_location", mapOf("input_text_align" to "center"))))
        val centred = magentaSpan(frame()) ?: error("the placeholder is drawn")
        val centre = (centred.first + centred.last) / 2
        assertTrue("centred: its middle is the frame's middle (got $centre, want ~$mid)", kotlin.math.abs(centre - mid) < 12)
    }

    @Test
    fun aRightAlignedTextPlaceholderEndsAtTheTrailingSide() {
        show(blocks(field("input_text", emptyMap())))
        val f0 = frame()
        val control = magentaSpan(f0) ?: error("harness: the magenta placeholder is visible")
        show(blocks(field("input_text", mapOf("input_text_align" to "right"))))
        val right = magentaSpan(frame()) ?: error("the placeholder is drawn")
        assertTrue("right-aligned moves it to the trailing half (control ${control}, got $right)", right.first > f0.width / 2)
    }

    // ── orbiting_icons: still orbit + progress line ────────────────────────

    private fun orbit(extra: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "o", "type" to "animated_loading", "loading_variant" to "orbiting_icons", "text" to "",
        "auto_advance" to false, "total_duration_ms" to 60000, "progress_color" to "#00FF00",
        "loading_items" to listOf(mapOf("label" to "Working", "icon_bg_color" to "#FF00FF", "icon_size" to 40, "icon_orbit_angle" to 0, "duration_ms" to 60000)),
        "field_config" to (mapOf<String, Any>("size" to 260, "orbit_radius" to 100, "central_size" to 24, "central_bg_color" to "#0000FF", "ring_color" to "#E5E7EB") + extra),
    )

    private fun isBlue(c: Int) =
        android.graphics.Color.blue(c) > 220 && android.graphics.Color.red(c) < 40 && android.graphics.Color.green(c) < 40

    /** Centre (px) of the pixels matching [m]. */
    private fun centre(f: android.graphics.Bitmap, m: (Int) -> Boolean): Pair<Float, Float>? {
        var sx = 0L; var sy = 0L; var n = 0
        for (y in 0 until f.height step 2) for (x in 0 until f.width step 2) if (m(f.getPixel(x, y))) { sx += x; sy += y; n++ }
        return if (n == 0) null else (sx.toFloat() / n) to (sy.toFloat() / n)
    }

    @Test
    fun aZeroDurationOrbitKeepsItsIconAtTheAuthoredAngle() {
        compose.mainClock.autoAdvance = false
        show(blocks(orbit(emptyMap())))
        compose.mainClock.advanceTimeBy(1500) // a quarter of the default 6000ms turn
        val f0 = frame()
        val hub0 = centre(f0) { isBlue(it) } ?: error("harness: the blue hub is visible")
        val icon0 = centre(f0) { isMagenta(it) } ?: error("harness: the magenta icon is visible")
        assertTrue("control: the default orbit has turned the icon off its 0° spot (dy ${icon0.second - hub0.second})",
            kotlin.math.abs(icon0.second - hub0.second) > 60)

        show(blocks(orbit(mapOf("orbit_duration_ms" to 0))))
        compose.mainClock.advanceTimeBy(1500)
        val f = frame()
        val hub = centre(f) { isBlue(it) } ?: error("the hub is drawn")
        val icon = centre(f) { isMagenta(it) } ?: error("the icon is drawn")
        assertEquals("still: level with the hub", hub.second, icon.second, 8f)
        assertTrue("still: to the hub's right, at 0°", icon.first - hub.first > 150)
    }

    @Test
    fun aProgressLineIsDrawnAboveTheOrbitOnlyWhenAsked() {
        compose.mainClock.autoAdvance = false
        show(blocks(orbit(emptyMap())))
        assertEquals("control: no line", 0, compose.onAllNodesWithTag("orbit_progress_line", useUnmergedTree = true).fetchSemanticsNodes().size)
        show(blocks(orbit(mapOf("show_progress_line" to true, "orbit_duration_ms" to 0))))
        val line = compose.onNodeWithTag("orbit_progress_line", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("2dp tall", 2f, (line.bottom - line.top).value, 0.6f)
        assertEquals("the loader's width (390 - 2×24)", 342f, (line.right - line.left).value, 1f)
        val hub = compose.onAllNodesWithTag("orbit_progress_line", useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(1, hub)
    }

    // ── #2830 orbiting_icons: the line-to-orbit gap (progress_line_gap) ──────

    /** The hub's centre (blue) minus the line's top, in dp, with an invisible ring (ring_opacity 0) and a yellow icon. */
    private fun lineToHub(extra: Map<String, Any>): Float {
        compose.mainClock.autoAdvance = false
        show(blocks(mapOf(
            "id" to "o", "type" to "animated_loading", "loading_variant" to "orbiting_icons", "text" to "",
            "auto_advance" to false, "total_duration_ms" to 60000, "progress_color" to "#00FF00",
            "loading_items" to listOf(mapOf("label" to "Working", "icon_bg_color" to "#FFFF00", "icon_size" to 30, "icon_orbit_angle" to 0, "duration_ms" to 60000)),
            "field_config" to (mapOf<String, Any>("size" to 200, "orbit_radius" to 80, "central_size" to 24, "central_bg_color" to "#0000FF",
                "ring_color" to "#FF00FF", "ring_opacity" to 0, "show_progress_line" to true, "orbit_duration_ms" to 0) + extra),
        )))
        val line = compose.onNodeWithTag("orbit_progress_line", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val f = frame()
        val hub = centre(f) { isBlue(it) } ?: error("harness: the blue hub is visible")
        val density = f.width / 390f
        return hub.second / density - line.top.value
    }

    // One look per test: this harness does not redraw a swapped orbit loader reliably (aProgressLineIsDrawnAboveTheOrbit…
    // finds no line after a swap), so the control and the gap are separate tests with absolute positions.
    @Test
    fun progressLineGapControlKeepsTheDefault20() {
        // 2dp line + 20dp spacing + half the 200dp box.
        assertEquals("control: the default 20dp gap", 122f, lineToHub(emptyMap()), 3f)
    }

    @Test
    fun progressLineGapMovesTheOrbitAwayFromTheLine() {
        // 2dp line + 58dp gap + half the 200dp box: 38dp further than the control.
        assertEquals("the gap adds 38dp between the line and the orbit", 160f, lineToHub(mapOf("progress_line_gap" to 58)), 3f)
    }

    // ── social_login: an envelope on the email provider ───────────────────

    private fun social(email: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "sl", "type" to "social_login", "button_style" to "outlined",
        "providers" to listOf(mapOf("type" to "email", "label" to "Continue with Email", "enabled" to true, "text_color" to "#FF00FF") + email),
    )

    @Test
    fun theEmailProviderDrawsAnEnvelopeOnlyWhenAsked() {
        show(blocks(social(emptyMap())))
        assertEquals("control: no envelope", 0, compose.onAllNodesWithTag("social_login_email_mark", useUnmergedTree = true).fetchSemanticsNodes().size)
        show(blocks(social(mapOf("show_icon" to true))))
        val mark = compose.onNodeWithTag("social_login_email_mark", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("a 20dp envelope", 20f, (mark.right - mark.left).value, 0.6f)
        val label = compose.onNodeWithText("Continue with Email", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("…before the label", mark.right <= label.left)
        val f = frame()
        val d = compose.density.density
        var tinted = 0
        for (y in (mark.top.value * d).toInt() until (mark.bottom.value * d).toInt()) {
            for (x in (mark.left.value * d).toInt() until (mark.right.value * d).toInt()) if (isMagenta(f.getPixel(x, y))) tinted++
        }
        assertTrue("…drawn in the label's colour ($tinted px)", tinted > 20)
    }

    // ── cta_unmet_display: hidden until a pick ────────────────────────────

    private fun gated(extra: Map<String, Any>): Array<Map<String, Any>> = arrayOf(
        mapOf(
            "id" to "s", "type" to "input_select", "field_id" to "kit",
            "field_config" to mapOf("display_style" to "stacked", "selection_indicator" to "none"),
            "field_options" to listOf(mapOf("id" to "a", "label" to "Alpha", "value" to "a")),
        ),
        mapOf(
            "id" to "go", "type" to "button", "text" to "Continue", "bg_color" to "#FF00FF", "text_color" to "#FFFFFF",
            "field_config" to (mapOf<String, Any>("cta_dependencies" to listOf(mapOf("block_id" to "s", "condition" to "answered"))) + extra),
        ),
    )

    @Test
    fun aHiddenUntilMetButtonIsNotDrawnUntilThePickThenIs() {
        val values = androidx.compose.runtime.mutableStateMapOf<String, Any>()
        show(blocks(*gated(emptyMap())), values)
        compose.onNodeWithTag("cta-inactive", useUnmergedTree = true).assertExists()
        assertTrue("control: the inactive button is drawn (faded magenta)", countMagentaish(frame()) > 200)
        assertEquals("control: not hidden", 0, compose.onAllNodesWithTag("cta-hidden", useUnmergedTree = true).fetchSemanticsNodes().size)

        show(blocks(*gated(mapOf("cta_unmet_display" to "hidden"))), values)
        compose.onNodeWithTag("cta-hidden", useUnmergedTree = true).assertExists()
        assertEquals("hidden: nothing of the button is drawn", 0, countMagentaish(frame()))

        compose.onNodeWithText("Alpha", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("picked: no longer hidden", 0, compose.onAllNodesWithTag("cta-hidden", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("picked: the button is drawn", countMagenta(frame()) > 200)
    }

    // ── cta_disabled_text_color: the inactive label's ink ─────────────────

    @Test
    fun anInactiveButtonDrawsItsLabelInTheDisabledInkUntilThePick() {
        // A grey disabled fill and a white label; the disabled ink is magenta so it is the only magenta on screen.
        val grey = mapOf<String, Any>("cta_disabled_bg_color" to "#808080")
        val values = androidx.compose.runtime.mutableStateMapOf<String, Any>()
        show(blocks(*gated(grey).map { if (it["id"] == "go") it + ("bg_color" to "#202020") else it }.toTypedArray()), values)
        assertEquals("control: unset, the label keeps its own (white) colour", 0, countMagenta(frame()))

        show(blocks(*gated(grey + ("cta_disabled_text_color" to "#FF00FF")).map { if (it["id"] == "go") it + ("bg_color" to "#202020") else it }.toTypedArray()), values)
        compose.onNodeWithTag("cta-inactive", useUnmergedTree = true).assertExists()
        val inked = countMagenta(frame())
        assertTrue("inactive: the label is drawn in the disabled ink ($inked px)", inked > 20)

        compose.onNodeWithText("Alpha", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals("picked: active again, the label is back in its own colour", 0, countMagenta(frame()))
    }

    /** Any pixel with a magenta cast, faded or not (the inactive look is the fill at reduced alpha over white). */
    private fun countMagentaish(f: android.graphics.Bitmap): Int {
        var n = 0
        for (y in 0 until f.height step 2) for (x in 0 until f.width step 2) {
            val c = f.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val b = android.graphics.Color.blue(c)
            if (r - g > 40 && b - g > 40) n++
        }
        return n
    }

    // ── social_login provider_layout: icon_row ─────────────────────────────

    private fun socialRow(fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "sr", "type" to "social_login", "button_style" to "filled", "spacing" to 16, "field_config" to fc,
        "providers" to listOf(
            mapOf("type" to "facebook", "label" to "Facebook", "enabled" to true, "bg_color" to "#FF00FF"),
            mapOf("type" to "google", "label" to "Google", "enabled" to true, "bg_color" to "#FF00FF"),
        ),
    )

    @Test
    fun anIconRowDrawsRoundIconOnlyButtonsSideBySide() {
        show(blocks(socialRow(emptyMap())))
        assertEquals("control: no icon row", 0, compose.onAllNodesWithTag("social_login_icon_row", useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNodeWithText("Google", useUnmergedTree = true).assertExists()

        show(blocks(socialRow(mapOf("provider_layout" to "icon_row", "icon_button_size" to 48))))
        val a = compose.onNodeWithTag("social_login_icon_button_0", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithTag("social_login_icon_button_1", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("48dp across", 48f, (a.right - a.left).value, 0.6f)
        assertEquals("48dp tall", 48f, (a.bottom - a.top).value, 0.6f)
        assertEquals("side by side, spacing 16 apart", 16f, (b.left - a.right).value, 0.6f)
        assertEquals("same row", a.top.value, b.top.value, 0.6f)
        val mid = (a.left.value + b.right.value) / 2f
        assertEquals("centred in the 342dp content width (24dp inset)", 24f + 171f, mid, 1f)
        assertEquals("no label drawn", 0, compose.onAllNodesWithText("Google", useUnmergedTree = true).fetchSemanticsNodes().size)
        // Round: the frame's corner pixel of the button is not the fill.
        val f = frame()
        val d = compose.density.density
        assertTrue("the circle's corner is outside it", !isMagenta(f.getPixel(((a.left.value + 2) * d).toInt(), ((a.top.value + 2) * d).toInt())))
        assertTrue("…and its edge-middle inside it", isMagenta(f.getPixel(((a.left.value + 3) * d).toInt(), (((a.top + a.bottom).value / 2f) * d).toInt())))
    }

    /** flows10 v10 — `show_reveal_toggle: false` draws no show / hide eye on a password field; CONTROL: unset draws it. */
    @Test fun aPasswordFieldWithTheRevealToggleOffDrawsNoEye() {
        fun pw(fc: Map<String, Any>) = blocks(mapOf("id" to "pw", "type" to "input_password", "field_id" to "pw",
            "field_placeholder" to "A synthetic placeholder", "field_config" to fc))
        show(pw(emptyMap()))
        compose.waitForIdle()
        assertEquals("CONTROL: unset draws the eye", 1,
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Show password"), useUnmergedTree = true).fetchSemanticsNodes().size)
        show(pw(mapOf("show_reveal_toggle" to false)))
        compose.waitForIdle()
        assertEquals("false draws no eye", 0,
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Show password"), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("the field itself is still drawn", compose.onAllNodesWithText("A synthetic placeholder", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** #2822 — `reveal_icon_color` / `reveal_icon_size` tint and size the eye; CONTROL: unset draws the 24dp eye, no magenta. */
    @Test fun aPasswordEyeTakesItsAuthoredColourAndSize() {
        fun pw(fc: Map<String, Any>) = blocks(mapOf("id" to "pw", "type" to "input_password", "field_id" to "pw",
            "field_placeholder" to "A synthetic placeholder", "field_config" to fc))
        fun eye() = compose.onNode(androidx.compose.ui.test.hasContentDescription("Show password"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        fun magentaIn(b: androidx.compose.ui.unit.DpRect): Int {
            val f = frame(); val d = compose.density.density; var n = 0
            for (x in (b.left.value * d).toInt() until (b.right.value * d).toInt()) for (y in (b.top.value * d).toInt() until (b.bottom.value * d).toInt())
                if (x in 0 until f.width && y in 0 until f.height && isMagenta(f.getPixel(x, y))) n++
            return n
        }
        show(pw(emptyMap())); compose.waitForIdle()
        val unset = eye()
        assertEquals("CONTROL: unset is the 24dp icon", 24f, (unset.right - unset.left).value, 0.6f)
        assertEquals("CONTROL: unset draws no magenta", 0, magentaIn(unset))
        show(pw(mapOf("reveal_icon_color" to "#FF00FF", "reveal_icon_size" to 32))); compose.waitForIdle()
        val authored = eye()
        assertEquals("authored 32dp", 32f, (authored.right - authored.left).value, 0.6f)
        assertTrue("the eye is drawn in the authored colour", magentaIn(authored) > 20)
    }
}

