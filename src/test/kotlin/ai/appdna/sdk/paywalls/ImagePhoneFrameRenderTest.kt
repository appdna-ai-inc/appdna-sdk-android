package ai.appdna.sdk.paywalls

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2731 — RENDERED through the real PaywallScreen: `image_frame: "phone"` draws the image inside a device 80% of the
 * column wide (390dp screen, 20dp padding each side: a 350dp column, so a 280dp device), the device taller than the
 * section by its corner radius (cut at the section's foot), a pill at its top, the bezel in `image_frame_color`.
 * THE CONTROL: unset draws no device. Red on the parent: the image arm never read `image_frame`, so no device drew.
 * The image URL does not load under Robolectric, so the screen is the placeholder; the frame is what is measured.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class ImagePhoneFrameRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun show(cfg: Map<String, Any?>) {
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_frame",
            mapOf(
                "id" to "pw_frame", "name" to "Frame",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "i", "type" to "image",
                    "config" to (mapOf("image_url" to "https://example.invalid/shot.png", "height" to 300) + cfg))),
                "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
    }

    @Test
    fun phoneFrameDrawsTheDeviceCutAtTheFoot() {
        show(mapOf("image_frame" to "phone", "image_frame_color" to "#FF00AA"))
        val device = compose.onNodeWithTag(PaywallPhoneFrame.DEVICE_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertEquals("80% of a 350dp column", 280f, (device.right - device.left).value, 1f)
        // radius round(280 × 0.15) = 42: the device runs 42dp past the 300dp section and is cut there.
        assertEquals("taller than the section by its corner radius", 342f, (device.bottom - device.top).value, 1f)
        compose.onAllNodesWithTag(PaywallPhoneFrame.PILL_TAG, useUnmergedTree = true).assertCountEquals(1)
        val px = compose.onNodeWithTag(PaywallPhoneFrame.DEVICE_TAG, useUnmergedTree = true).captureToImage().toPixelMap()
        var bezel = 0
        for (y in 0 until px.height) for (x in 0 until px.width) {
            val c = px[x, y]
            if (c.red > 0.9f && c.green < 0.15f && c.blue > 0.55f && c.blue < 0.8f) bezel++
        }
        assertTrue("the bezel draws in image_frame_color ($bezel px)", bezel > 500)
    }

    @Test
    fun controlUnsetDrawsNoDevice() {
        show(emptyMap())
        compose.onAllNodesWithTag(PaywallPhoneFrame.DEVICE_TAG, useUnmergedTree = true).assertCountEquals(0)
    }
}
