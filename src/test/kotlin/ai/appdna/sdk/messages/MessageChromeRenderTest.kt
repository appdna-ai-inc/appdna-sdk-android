package ai.appdna.sdk.messages

import ai.appdna.sdk.core.SurfaceChrome
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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

/**
 * SPEC-551 (#2415) — RENDERED through the REAL [InAppMessageView]: the CTA is the token height, the ✕ is a
 * 44dp target with a visible disc, the modal ✕ overlays the card's corner (no empty band above the title),
 * and the secondary action is a quiet text link.
 *
 * Nodes are found by TEXT and content description only (no new test tag), so this file runs against the
 * pre-SPEC-551 renderer too — which is how each assertion was shown to go red.
 *
 * THE CONTROL (Rule 25): `close_button_style: plain` draws NO disc, and the same sampler then reads the
 * card's own background — so the disc assertion cannot pass by sampling a glyph or the wrong place.
 * Synthetic message.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MessageChromeRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val bg = "#FFFFFF"
    private val ink = "#111827"

    private fun message(type: String, extra: Map<String, Any> = emptyMap()): MessageConfig =
        MessageConfigParser.parseSingleMessage(
            mapOf(
                "name" to "synthetic",
                "message_type" to type,
                "content" to (mapOf(
                    "title" to "A synthetic title",
                    "body" to "A line of body copy",
                    "cta_text" to "Continue",
                    "secondary_cta_text" to "Maybe later",
                    "background_color" to bg,
                    "text_color" to ink,
                    "button_color" to "#1D4ED8",
                ) + extra),
                "trigger_rules" to mapOf("event" to "e"),
            ),
        ) ?: error("message did not parse")

    private var shown by mutableStateOf<MessageConfig?>(null)
    private var composed = false
    private var dismissed = 0
    private var tapped = 0

    private fun show(config: MessageConfig) {
        if (!composed) {
            composed = true
            compose.setContent {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    shown?.let { cfg -> key(cfg) { InAppMessageView(config = cfg, onCTATap = { tapped++ }, onDismiss = { dismissed++ }, isDark = false) } }
                }
            }
        }
        shown = config
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private var shot = 0
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/message-chrome/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun px(dp: Float) = with(compose.density) { dp * density }
    private fun closeBounds(): Rect = compose.onNodeWithContentDescription("Close message").fetchSemanticsNode().boundsInRoot
    private fun hex(c: Int) = String.format("#%06X", c and 0xFFFFFF)
    private fun near(c: Int, want: String, tol: Int = 8): Boolean {
        val w = SurfaceChrome.parseHex(want)!!
        return kotlin.math.abs(android.graphics.Color.red(c) - w[0]) <= tol &&
            kotlin.math.abs(android.graphics.Color.green(c) - w[1]) <= tol &&
            kotlin.math.abs(android.graphics.Color.blue(c) - w[2]) <= tol
    }

    @Test
    fun modalCtaIsFiftyTwoDpAndCloseIsAFortyFourDpTargetWithADisc() {
        show(message("modal"))
        val cta = compose.onNodeWithText("Continue").fetchSemanticsNode().boundsInRoot
        assertTrue("modal CTA under 52dp: ${cta.height / px(1f)}dp", cta.height >= px(52f) - 1)
        val x = closeBounds()
        assertTrue("close target under 44dp: ${x.width / px(1f)}x${x.height / px(1f)}dp", x.width >= px(44f) - 1 && x.height >= px(44f) - 1)

        // The disc: 11dp left of the ✕'s centre is inside the 30dp disc and outside the 14dp glyph.
        val tokens = SurfaceChrome.resolve(background = bg, text = ink, accent = "#1D4ED8")
        val disc = frame().getPixel((x.center.x - px(11f)).toInt(), x.center.y.toInt())
        assertTrue("no visible disc behind the ✕: ${hex(disc)} (want closeDisc ${tokens.closeDisc})", near(disc, tokens.closeDisc, 4))

        // CONTROL: plain drops the disc, and the same point reads the card background.
        show(message("modal", mapOf("close_button_style" to "plain")))
        val x2 = closeBounds()
        val plain = frame().getPixel((x2.center.x - px(11f)).toInt(), x2.center.y.toInt())
        assertTrue("control: a plain ✕ should leave the card background ($bg), read ${hex(plain)}", near(plain, bg, 2))
        assertTrue("control: the disc and plain reads must differ", !near(disc, bg, 2))
    }

    @Test
    fun modalCloseOverlaysTheCornerWithNoEmptyBandAboveTheTitle() {
        show(message("modal"))
        val x = closeBounds()
        // Unmerged: the card is clickable (no click-through), so the MERGED node carrying the title is the whole card.
        val title = compose.onNodeWithText("A synthetic title", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "an empty band sits above the title: title top ${title.top / px(1f)}dp, ✕ bottom ${x.bottom / px(1f)}dp",
            title.top < x.bottom,
        )
        assertTrue(
            "the ✕ overlaps the title: title ${title.left / px(1f)}..${title.right / px(1f)}dp, ✕ from ${x.left / px(1f)}dp",
            title.right <= x.left + 1 || title.top >= x.bottom,
        )
    }

    @Test
    fun secondaryIsAQuietLinkAndEveryControlActs() {
        show(message("modal"))
        val sec = compose.onNodeWithText("Maybe later").fetchSemanticsNode().boundsInRoot
        val f = frame()
        // No fill behind the link: just left of the text inside its target is the card background.
        val behind = f.getPixel((sec.left + px(2f)).toInt(), (sec.top + px(2f)).toInt())
        assertTrue("the secondary action has a fill: ${hex(behind)}", near(behind, bg, 2))
        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText("Maybe later").performClick()
        compose.onNodeWithContentDescription("Close message").performClick()
        compose.waitForIdle()
        assertEquals("CTA tap", 1, tapped)
        assertEquals("secondary + ✕ dismiss", 2, dismissed)
    }

    @Test
    fun fullscreenCtaIsTheAuthoredHeightClampedAndBannerCloseIsFortyFourDp() {
        show(message("fullscreen", mapOf("cta_height" to 60)))
        val cta = compose.onNodeWithText("Continue").fetchSemanticsNode().boundsInRoot
        assertTrue("fullscreen CTA is not the authored 60dp: ${cta.height / px(1f)}dp", kotlin.math.abs(cta.height - px(60f)) <= 2)
        val x = closeBounds()
        assertTrue("fullscreen close under 44dp", x.width >= px(44f) - 1)

        show(message("banner"))
        val b = closeBounds()
        assertTrue("banner close under 44dp: ${b.width / px(1f)}dp", b.width >= px(44f) - 1 && b.height >= px(44f) - 1)
    }
}
