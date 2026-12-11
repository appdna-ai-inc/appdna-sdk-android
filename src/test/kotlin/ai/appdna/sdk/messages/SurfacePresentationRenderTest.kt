package ai.appdna.sdk.messages

import ai.appdna.sdk.core.PresentedSurface
import ai.appdna.sdk.core.ResolvedSurfacePresentation
import ai.appdna.sdk.core.SurfacePresentationConfig
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the REAL [InAppMessageView] (modal) and [PresentedSurface]: a modal / paywall authored as a bottom
 * sheet sits at the bottom of the window, a card in the middle, and the backdrop takes its authored colour. Against
 * the previous renderer `presentation` was not parsed, so the CTA sat mid-screen and the backdrop was black.
 * Controls in each test. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SurfacePresentationRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun message(presentation: Map<String, Any>?): MessageConfig = MessageConfigParser.parseSingleMessage(
        mapOf(
            "name" to "synthetic", "message_type" to "modal",
            "content" to (mapOf("title" to "A synthetic title", "body" to "Body copy", "cta_text" to "Continue",
                "background_color" to "#FFFFFF", "text_color" to "#111827") + (presentation?.let { mapOf("presentation" to it) } ?: emptyMap())),
            "trigger_rules" to mapOf("event" to "e"),
        ),
    ) ?: error("message did not parse")

    private fun pixel(xDp: Float, yDp: Float): Int {
        val path = "build/tmp/surface-presentation/${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val d = compose.density.density
        return bmp.getPixel((xDp * d).toInt(), (yDp * d).toInt())
    }

    @Test fun aModalAuthoredAsASheetSitsAtTheBottomOnItsBackdrop() {
        val cfg = message(mapOf("style" to "bottom_sheet", "backdrop_color" to "#1D4ED8", "backdrop_opacity" to 1.0))
        compose.setContent { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        val cta = compose.onNodeWithText("Continue").fetchSemanticsNode().boundsInRoot
        val h = 844 * compose.density.density
        assertTrue("a sheet's CTA sits near the bottom: $cta of $h", cta.bottom > h - 160 * compose.density.density)
        val c = pixel(195f, 40f)
        assertTrue("the backdrop reads ${Integer.toHexString(c)}, want #1D4ED8", (c and 0xFF) > 180 && (c shr 16 and 0xFF) < 80)
    }

    @Test fun theClassicModalIsMidScreen() {
        val cfg = message(null)
        compose.setContent { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        val cta = compose.onNodeWithText("Continue").fetchSemanticsNode().boundsInRoot
        val h = 844 * compose.density.density
        assertTrue("control: the classic modal's CTA is mid-screen: $cta", cta.bottom < h - 180 * compose.density.density)
    }

    @Test fun aMediumSheetBoundsAPaywallShapedSurface() {
        val p = ResolvedSurfacePresentation.resolve(SurfacePresentationConfig(style = "bottom_sheet", height = "medium"), dismissible = true)
        compose.setContent {
            PresentedSurface(presentation = p, greedy = true, fill = Color.White, onDismiss = {}) {
                Box(Modifier.fillMaxSize().background(Color.Red)) { Text("Paywall marker") }
            }
        }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        val m = compose.onNodeWithText("Paywall marker").fetchSemanticsNode().boundsInRoot
        assertTrue("a medium sheet starts in the lower half: $m", m.top > 844 * compose.density.density * 0.45f)
        val top = pixel(195f, 60f)
        assertTrue("the top is backdrop, not the paywall red", (top shr 16 and 0xFF) < 150)
    }
}
