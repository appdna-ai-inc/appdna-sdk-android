package ai.appdna.sdk.paywalls

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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
import java.io.File

/**
 * The FIRST frame of a paywall: the composition and layout before any recomposition (the test clock never ticks unless a
 * case advances it), which is what the phone paints first. Authored timing stays authored: a delayed close, an entry
 * animation, a consent-gated CTA and a paywall with no plans are the controls. Through the real `PaywallScreen`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallFirstFrameTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val plan = { id: String, label: String, def: Boolean -> mapOf("id" to id, "product_id" to "app.synthetic.$id", "label" to label, "price_display" to "\$9.99", "use_store_price" to false, "is_default" to def) }
    private val header = mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Pitch"))
    private fun plans(secondIsDefault: Boolean = true) = mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to listOf(plan("m", "Monthly", false), plan("y", "Annual", secondIsDefault))))
    private fun cta(data: Map<String, Any> = emptyMap()) = mapOf("id" to "c", "type" to "cta", "data" to data)

    private fun parse(sections: List<Map<String, Any>>, extra: Map<String, Any> = emptyMap()): PaywallConfig = PaywallConfigParser.parseSinglePaywall("pw_ff", mapOf<String, Any>(
        "id" to "pw_ff", "name" to "First frame", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
        "layout" to mapOf("type" to "stack"), "sections" to sections, "cta" to mapOf("text" to "Continue", "bg_color" to "#FF00FF")) + extra) ?: error("paywall did not parse")

    private fun show(cfg: PaywallConfig) {
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
    }

    private fun standard(extra: Map<String, Any> = emptyMap(), ctaData: Map<String, Any> = emptyMap()) = show(parse(listOf(header, plans(), cta(ctaData)), extra))
    // the CTA's label carries the selected plan's name ("Continue · Annual"), so match its start.
    private fun ctaNode() = compose.onNode(hasClickAction() and hasText("Continue", substring = true))
    private fun close() = compose.onNodeWithContentDescription("Close paywall", useUnmergedTree = true)
    // a plan card, not the CTA (whose label also names the selected plan).
    private fun planNode(label: String) = compose.onNode(hasClickAction() and !hasText("Continue", substring = true) and
        (hasText(label, substring = true) or hasAnyDescendant(hasText(label))))

    @Test fun `the default plan is selected`() { standard(); planNode("Annual").assertIsSelected() }

    @Test fun `with no authored default the first plan is selected`() { show(parse(listOf(header, plans(false), cta()))); planNode("Monthly").assertIsSelected() }

    @Test fun `the CTA is enabled`() { standard(); ctaNode().assertIsEnabled() }

    @Test fun `the close control is there`() { standard(); close().assertExists() }

    @Test fun `control - after the first frames they are all there`() {
        standard(); compose.mainClock.advanceTimeBy(1_000)
        planNode("Annual").assertIsSelected(); ctaNode().assertIsEnabled(); close().assertExists()
    }

    @Test fun `a text link close is there`() {
        standard(mapOf("dismiss" to mapOf("type" to "text_link", "text" to "Not now")))
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS).assertExists()
    }

    @Test fun `the back button is there`() {
        standard(mapOf("dismiss" to mapOf("back" to mapOf("enabled" to true, "style" to "text_link", "text" to "Go back"))))
        compose.onNodeWithText("Go back", useUnmergedTree = true).assertExists()
    }

    @Test fun `control - an authored close delay still hides the close until it elapses`() {
        standard(mapOf("dismiss" to mapOf("type" to "x_button", "delay_seconds" to 3)))
        close().assertDoesNotExist()
        compose.mainClock.advanceTimeBy(2_500); close().assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_000); close().assertExists()
    }

    @Test fun `control - a force-choice paywall has no close`() {
        standard(mapOf("dismiss" to mapOf("allowed" to false)))
        close().assertDoesNotExist()
        compose.mainClock.advanceTimeBy(5_000); close().assertDoesNotExist()
    }

    @Test fun `control - a delayed back button still waits`() {
        standard(mapOf("dismiss" to mapOf("back" to mapOf("enabled" to true, "style" to "text_link", "text" to "Go back", "delay_seconds" to 3))))
        val back = { compose.onNodeWithText("Go back", useUnmergedTree = true) }
        compose.mainClock.advanceTimeBy(2_500); back().assertDoesNotExist()
        compose.mainClock.advanceTimeBy(1_000); back().assertExists()
    }

    @Test fun `control - an unticked consent line still gates the CTA`() {
        standard(ctaData = mapOf("consent_text" to "I agree to the terms"))
        ctaNode().assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(1_000)
        planNode("Annual").assertIsSelected(); ctaNode().assertIsNotEnabled()
    }

    @Test fun `control - with no plans the CTA stays disabled and nothing is selected`() {
        show(parse(listOf(header, cta())))
        ctaNode().assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(1_000); ctaNode().assertIsNotEnabled()
        compose.onAllNodes(isSelected()).also { assertEquals(0, it.fetchSemanticsNodes().size) }
    }

    /** Pixels of the CTA's own magenta (a disabled or faded CTA draws none). */
    private fun magenta(name: String): Int {
        val path = "build/tmp/paywall-first-frame/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val b = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        var n = 0
        for (y in 0 until b.height step 2) for (x in 0 until b.width step 2) if (b.getPixel(x, y) == 0xFFFF00FF.toInt()) n++
        return n
    }

    @Test fun `the first frame draws the CTA at full strength`() { standard(); assertTrue("solid CTA pixels", magenta("plain") > 500) }

    @Test fun `control - an authored entry animation still runs`() {
        standard(mapOf("animation" to mapOf("entry_animation" to "fade_in", "entry_duration_ms" to 400)))
        assertEquals("the first frame of the fade has no solid CTA", 0, magenta("fade-0"))
        compose.mainClock.advanceTimeBy(2_000)
        assertTrue("the fade ends on the solid CTA", magenta("fade-end") > 500)
    }

    /** A 40dp status bar that arrives after the first composition, as the window delivers it; no recomposition follows. */
    private fun showUnderStatusBar(cfg: PaywallConfig) {
        compose.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(compose.activity.window, false) }
        show(cfg)
        compose.runOnUiThread {
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 40, 0, 0))
                .setVisible(WindowInsetsCompat.Type.statusBars(), true).build()
            // To the ComposeView itself: under Robolectric a dispatch to the decor view never reaches Compose (measured:
            // status bar 0 in composition), while this one does (40).
            ViewCompat.dispatchApplyWindowInsets(compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0), insets)
        }
    }

    private fun image(look: Map<String, Any> = emptyMap()) = mapOf("id" to "i", "type" to "image", "config" to (mapOf("image_url" to "https://example.invalid/hero.png", "height" to 200) + look))
    private fun hero() = compose.onNodeWithTag(PaywallImageTopBleed.HERO_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test fun `the body starts below the status bar`() {
        showUnderStatusBar(parse(listOf(image(), plans(), cta())))
        assertEquals("the status bar + the page's 24dp padding + the image section's 16dp box", 80f, hero().top.value, 1f)
    }

    @Test fun `control - and is still there once it recomposes`() {
        showUnderStatusBar(parse(listOf(image(), plans(), cta())))
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(80f, hero().top.value, 1f)
    }

    @Test fun `a bleed_top hero reaches up under the status bar`() {
        showUnderStatusBar(parse(listOf(image(mapOf("bleed" to true, "bleed_top" to true)), plans(), cta())))
        val b = hero()
        assertEquals(0f, b.top.value, 1f)
        assertEquals("200 + the page's 24dp padding + the 40dp bar", 264f, (b.bottom - b.top).value, 1f)
    }

    @Test fun `control - and is still there once it recomposes, bleed_top`() {
        showUnderStatusBar(parse(listOf(image(mapOf("bleed" to true, "bleed_top" to true)), plans(), cta())))
        compose.mainClock.advanceTimeBy(1_000)
        assertEquals(264f, hero().let { it.bottom - it.top }.value, 1f)
    }

    @Test fun `the room kept for the close control counts the status bar`() {
        showUnderStatusBar(parse(listOf(plans(), cta())))
        // Full screen the body already starts below the bar (its top padding), so the reserve's BOTTOM is where the bar
        // shows: the 40dp bar + the reserve, on the first frame as after it settles.
        val first = compose.onNodeWithTag(PAYWALL_CLOSE_RESERVE_TAG).getUnclippedBoundsInRoot().bottom.value
        compose.mainClock.advanceTimeBy(1_000)
        val settled = compose.onNodeWithTag(PAYWALL_CLOSE_RESERVE_TAG).getUnclippedBoundsInRoot().bottom.value
        assertTrue("control: the settled reserve ends below the 40dp bar + its own room ($settled)", settled > 80f)
        assertEquals(settled, first, 1f)
    }

    @Test fun `a recreation keeps the plan the user picked`() {
        val cfg = parse(listOf(header, plans(), cta()))
        val tester = StateRestorationTester(compose)
        tester.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        planNode("Annual").assertIsSelected()
        planNode("Monthly").performClick()
        compose.mainClock.advanceTimeBy(500)
        planNode("Monthly").assertIsSelected()
        tester.emulateSavedInstanceStateRestore()
        compose.mainClock.advanceTimeBy(1_000)
        planNode("Monthly").assertIsSelected()
    }
}
