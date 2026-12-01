package ai.appdna.sdk.core

import ai.appdna.sdk.paywalls.PaywallConfig
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallScreen
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * flows10 — the social_proof `avatars` variant, RENDERED: up to five round photos overlapping (44dp each by default,
 * overlap round(size × 12 / 44)), a 2dp ring in the ring colour (counted in pixels), the caption BELOW the row in
 * sentence case; `avatar_size` resizes; through the REAL PaywallScreen the section draws its photos too. Controls:
 * the same row without a ring colour has no magenta (the harness can tell), and an item with no photo is not drawn.
 * Synthetic content only; the photos do not load in Robolectric (the placeholder disc is drawn), which is enough for
 * geometry and the ring.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialProofAvatarsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private val items = listOf(
        mapOf("title" to "Member A", "image_url" to "https://cdn.example.com/p1.jpg"),
        mapOf("title" to "no photo"),
        mapOf("title" to "Member B", "image_url" to "https://cdn.example.com/p2.jpg"),
        mapOf("title" to "Member C", "image_url" to "https://cdn.example.com/p3.jpg"),
    )

    private fun row(size: Any? = null, ring: String? = null) {
        val resolved = SocialProofVariants.resolve("avatars", items)!!
        compose.setContent {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(Color.White)) {
                SocialProofVariantRow(resolved, "Joined by many people", Color(0xFF111111), null, null,
                    avatarSizeValue = size, ringHex = ring)
            }
        }
        compose.waitForIdle()
    }

    private fun magenta(name: String): Int {
        val path = "build/tmp/social-proof/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 110 && android.graphics.Color.blue(c) > 180) n++
        }
        return n
    }

    @Test fun threePhotosOverlapAt44WithTheCaptionBelow() {
        row()
        val nodes = compose.onAllNodesWithTag("social_proof.avatar_item", useUnmergedTree = true)
        nodes.assertCountEquals(3) // the item without a photo is not drawn
        val a = nodes[0].getUnclippedBoundsInRoot()
        val b = nodes[1].getUnclippedBoundsInRoot()
        assertEquals(44f, (a.right - a.left).value, 0.5f)
        assertEquals(44f, (a.bottom - a.top).value, 0.5f)
        assertEquals(32f, (b.left - a.left).value, 0.5f) // 44 − 12 overlap
        val cap = compose.onNodeWithTag("social_proof.avatar_caption", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("caption below the row: ${cap.top} vs ${a.bottom}", cap.top >= a.bottom)
    }

    @Test fun avatarSizeResizesAndTheOverlapScales() {
        row(size = 64)
        val nodes = compose.onAllNodesWithTag("social_proof.avatar_item", useUnmergedTree = true)
        val a = nodes[0].getUnclippedBoundsInRoot()
        val b = nodes[1].getUnclippedBoundsInRoot()
        assertEquals(64f, (a.right - a.left).value, 0.5f)
        assertEquals(47f, (b.left - a.left).value, 0.5f) // 64 − round(64 × 12 / 44) = 64 − 17
    }

    @Test fun theRingIsDrawnInTheRingColour() {
        row(ring = "#FF00FF")
        val n = magenta("avatars-ring-magenta")
        // Three 2dp rings at 44dp, xhdpi: ~3 × π × 88 × 4 px, minus the overlaps.
        assertTrue("ring drawn in the ring colour: $n magenta px", n > 1500)
    }

    @Test fun controlWithoutARingColourThereIsNoMagenta() {
        row()
        assertEquals(0, magenta("avatars-ring-default"))
    }

    @Test fun aPaywallAvatarsSectionDrawsItsPhotos() {
        val config: PaywallConfig = PaywallConfigParser.parseSinglePaywall(
            "pw_av",
            mapOf(
                "id" to "pw_av", "name" to "AV",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "sec_av", "type" to "social_proof", "data" to mapOf("sub_type" to "avatars", "text" to "Joined by many people", "proof_items" to items))),
                "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
        compose.onAllNodesWithTag("social_proof.avatar_item", useUnmergedTree = true).assertCountEquals(3)
        compose.onNodeWithTag("social_proof.avatar_caption", useUnmergedTree = true).fetchSemanticsNode()
    }

    // DEFECTS calai-14 — an award of "4.8 ★★★★★" over "100K+ store ratings" wrapped onto four lines inside the laurel
    // (96dp wide, 24sp theme line heights). Red before the fix: the item was ~100dp tall.
    @Test fun anAwardTitleAndSubtitleStayWithinTheLaurel() {
        val resolved = SocialProofVariants.resolve("award", listOf(mapOf("title" to "4.8 ★★★★★", "subtitle" to "100K+ store ratings")))!!
        compose.setContent {
            androidx.compose.material3.MaterialTheme {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(Color.White)) {
                    SocialProofVariantRow(resolved, null, Color(0xFF111111), "#D08A4E", "#111111")
                }
            }
        }
        compose.waitForIdle()
        val item = compose.onNodeWithTag("social_proof.award_item", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("the award is no taller than its 44dp laurels: ${item.bottom - item.top}", (item.bottom - item.top).value <= 46f)
    }
}
