package ai.appdna.sdk.paywalls

import ai.appdna.sdk.messages.InAppMessageView
import ai.appdna.sdk.messages.MessageConfigParser
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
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
 * #2430 — RENDERED through the REAL [PaywallScreen] and the REAL [InAppMessageView]: a paywall social_proof section
 * with sub_type award draws two awards, each between two laurel branches in the authored laurel colour (counted in
 * pixels); stats draw their numbers; a message's social_proof content block draws a press-logo row as wordmarks.
 * Controls: the same award paywall with a black laurel colour has no magenta pixels (the harness can tell), and an
 * app_rating section draws no social-proof row. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialProofVariantsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun paywall(data: Map<String, Any>): PaywallConfig = PaywallConfigParser.parseSinglePaywall(
        "pw_sp",
        mapOf(
            "id" to "pw_sp", "name" to "SP",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "sec_sp", "type" to "social_proof", "data" to data)),
            "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
        ),
    ) ?: error("paywall did not parse")

    private val awards = mapOf(
        "sub_type" to "award",
        "proof_items" to listOf(mapOf("title" to "Synthetic Award", "subtitle" to "Featured"), mapOf("title" to "Second Prize", "subtitle" to "2026")),
    )

    private fun magentaPixels(config: PaywallConfig, name: String): Int {
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
        val path = "build/tmp/social-proof/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var n = 0
        for (y in 0 until bmp.height * 55 / 100) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            if (android.graphics.Color.red(c) > 180 && android.graphics.Color.green(c) < 110 && android.graphics.Color.blue(c) > 180) n++
        }
        return n
    }

    @Test fun anAwardSectionDrawsTwoAwardsBetweenLaurelsInTheLaurelColour() {
        val n = magentaPixels(paywall(awards + mapOf("accent_color" to "#FF00FF")), "award-magenta")
        compose.onAllNodesWithTag("social_proof.award_item", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("social_proof.award", useUnmergedTree = true).assertIsDisplayed()
        // Four branches × six leaves: well over a few hundred pixels at xhdpi.
        assertTrue("laurels drawn in the laurel colour: $n magenta px", n > 300)
    }

    @Test fun controlTheSameAwardsInBlackHaveNoMagenta() {
        val n = magentaPixels(paywall(awards + mapOf("accent_color" to "#000000")), "award-black")
        assertEquals(0, n)
    }

    @Test fun aStatsSectionDrawsItsNumbersAndLabels() {
        compose.setContent {
            PaywallScreen(config = paywall(mapOf("sub_type" to "stats", "proof_items" to listOf(
                mapOf("title" to "10M+", "subtitle" to "users"), mapOf("title" to "4.8", "subtitle" to "rating"), mapOf("subtitle" to "dropped"),
            ))), onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
        }
        compose.waitForIdle()
        compose.onAllNodesWithTag("social_proof.stat_item", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithTag("social_proof.stats", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun controlAnAppRatingSectionDrawsNoVariantRow() {
        compose.setContent {
            PaywallScreen(config = paywall(mapOf("sub_type" to "app_rating", "rating" to 4.5, "text" to "Loved by readers")), onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
        }
        compose.waitForIdle()
        compose.onNodeWithText("Loved by readers").assertExists()
        compose.onAllNodesWithTag("social_proof.award", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("social_proof.stats", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun aMessageContentBlockDrawsAPressLogoRow() {
        val cfg = MessageConfigParser.parseSingleMessage(
            mapOf(
                "name" to "synthetic", "message_type" to "modal",
                "content" to mapOf(
                    "title" to "A synthetic title", "cta_text" to "Main action", "background_color" to "#FFFFFF", "text_color" to "#111827",
                    "content_blocks" to listOf(mapOf(
                        "id" to "sp", "type" to "social_proof", "text" to "As featured in",
                        "field_config" to mapOf("sub_type" to "logos", "proof_items" to listOf(mapOf("title" to "Daily Ledger"), mapOf("title" to "Tech Weekly"))),
                    )),
                ),
                "trigger_rules" to mapOf("event" to "e"),
            ),
        ) ?: error("message did not parse")
        compose.setContent { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onAllNodesWithTag("social_proof.logo_item", useUnmergedTree = true).assertCountEquals(2)
        compose.onNodeWithText("AS FEATURED IN").assertExists()
        compose.onNodeWithText("A synthetic title").assertIsDisplayed()
    }
}
