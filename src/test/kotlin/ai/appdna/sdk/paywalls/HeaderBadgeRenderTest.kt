package ai.appdna.sdk.paywalls

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2732 — RENDERED through the real PaywallScreen: a header's `badge_text` draws a filled pill above the title at the
 * authored edge (`top_right`: its right edge at the column's, 370dp on a 390dp screen; `badge_gap` 40 between it and
 * the title), or after the title on its line (`inline`). THE CONTROL: no `badge_text`, no badge. Red on the parent: the
 * header arm read no badge key, so no badge node drew. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class HeaderBadgeRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun show(cfg: Map<String, Any?>) {
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_badge",
            mapOf(
                "id" to "pw_badge", "name" to "Badge",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "dismiss" to mapOf("allowed" to true, "style" to "text_link"),
                "sections" to listOf(mapOf("id" to "h", "type" to "header", "config" to (mapOf("title" to "Short title") + cfg))),
                "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
    }

    private fun badge() = compose.onNodeWithTag(PaywallHeaderBadge.TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()
    private fun title() = compose.onNodeWithText("Short title", useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun topRightSitsAboveTheTitleAtTheRightEdge() {
        show(mapOf("badge_text" to "PRO", "badge_position" to "top_right", "badge_bg_color" to "#FF00AA", "badge_gap" to 40))
        val b = badge()
        val t = title()
        assertEquals("the badge's right edge is the column's", 370f, b.right.value, 2f)
        assertEquals("badge_gap 40 between the badge and the title", 40f, (t.top - b.bottom).value, 2f)
        val px = compose.onNodeWithTag(PaywallHeaderBadge.TAG, useUnmergedTree = true).captureToImage().toPixelMap()
        var fill = 0
        for (y in 0 until px.height) for (x in 0 until px.width) {
            val c = px[x, y]
            if (c.red > 0.9f && c.green < 0.15f && c.blue > 0.55f && c.blue < 0.8f) fill++
        }
        assertTrue("the pill is filled with badge_bg_color ($fill px)", fill > 100)
    }

    @Test
    fun inlineSitsAfterTheTitleOnItsLine() {
        show(mapOf("badge_text" to "PRO", "badge_position" to "inline"))
        val b = badge()
        val t = title()
        assertTrue("after the title: ${b.left} vs ${t.right}", b.left.value >= t.right.value)
        assertEquals("on the title's line", (t.top + t.bottom).value / 2f, (b.top + b.bottom).value / 2f, 3f)
    }

    @Test
    fun controlNoBadgeTextNoBadge() {
        show(emptyMap())
        compose.onAllNodesWithTag(PaywallHeaderBadge.TAG, useUnmergedTree = true).assertCountEquals(0)
    }
}
