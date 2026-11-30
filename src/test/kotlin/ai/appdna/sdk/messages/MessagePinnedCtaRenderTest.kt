package ai.appdna.sdk.messages

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the REAL [InAppMessageView]: a modal or full-screen message taller than the room scrolls its hero
 * and copy, and its CTA stays pinned on screen, where a tap still runs the CTA. A message that fits is laid out as
 * before (nothing to scroll). Against the previous renderer the copy area does not exist and a tall message pushes
 * the CTA below the screen's edge, so every "tall" test fails there; the "fits" tests are the controls. Synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MessagePinnedCtaRenderTest {
    @get:Rule val compose = createComposeRule()

    private val longBody = (1..60).joinToString(" ") { "Sentence $it of a long synthetic body that wraps over many lines." }

    private fun message(type: String, body: String, presentation: Map<String, Any>? = null): MessageConfig {
        val content = mutableMapOf<String, Any>(
            "title" to "A synthetic title", "body" to body, "cta_text" to "Continue",
            "dismiss_text" to "Not now", "background_color" to "#FFFFFF", "text_color" to "#111827",
        )
        if (presentation != null) content["presentation"] = presentation
        return MessageConfigParser.parseSingleMessage(
            mapOf("name" to "synthetic", "message_type" to type, "content" to content, "trigger_rules" to mapOf("event" to "e")),
        ) ?: error("message did not parse")
    }

    private var ctaTaps = 0

    private fun render(cfg: MessageConfig) {
        compose.setContent { InAppMessageView(config = cfg, onCTATap = { ctaTaps++ }, onDismiss = {}, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
    }

    private fun rootHeight() = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
    private fun ctaBounds() = compose.onNodeWithText("Continue").fetchSemanticsNode().boundsInRoot
    private fun titleTop() = compose.onNodeWithText("A synthetic title").fetchSemanticsNode().boundsInRoot.top
    private fun scrollRange(): Float =
        compose.onNodeWithTag(MessageChromeTags.COPY_AREA).fetchSemanticsNode().config
            .getOrElse(SemanticsProperties.VerticalScrollAxisRange) { null }?.maxValue?.invoke() ?: 0f

    /** A tall message: the CTA is on screen, the copy scrolls under it, and the CTA does not move while it does. */
    private fun assertPinnedAndScrolls() {
        val h = rootHeight()
        val before = ctaBounds()
        assertTrue("the CTA is on screen (bottom ${before.bottom} of $h)", before.bottom <= h && before.top >= 0f)
        assertTrue("the copy has somewhere to scroll", scrollRange() > 0f)
        val titleBefore = titleTop()
        compose.onNodeWithTag(MessageChromeTags.COPY_AREA).performTouchInput { swipeUp() }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        assertTrue("the copy scrolled up", titleTop() < titleBefore)
        assertEquals("the CTA stayed where it was", before.top, ctaBounds().top, 0.5f)
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()
        assertEquals("a tap on the pinned CTA runs it", 1, ctaTaps)
    }

    @Test fun aTallFullscreenMessageScrollsAndPinsItsCta() {
        render(message("fullscreen", longBody))
        assertPinnedAndScrolls()
    }

    @Test fun aTallModalMessageScrollsAndPinsItsCta() {
        render(message("modal", longBody))
        assertPinnedAndScrolls()
    }

    @Test fun aTallBottomSheetMessageScrollsAndPinsItsCta() {
        render(message("modal", longBody, presentation = mapOf("style" to "bottom_sheet", "height" to "fit")))
        assertPinnedAndScrolls()
    }

    @Test fun aTallCentredCardMessageScrollsAndPinsItsCta() {
        render(message("modal", longBody, presentation = mapOf("style" to "centered_card", "height" to "medium")))
        assertPinnedAndScrolls()
    }

    // ── controls: a message that fits is laid out as before ──

    @Test fun aShortModalStillHugsItsContentCentred() {
        render(message("modal", "A short body."))
        val h = rootHeight()
        val cta = ctaBounds()
        assertEquals("nothing to scroll", 0f, scrollRange(), 0.5f)
        // The card is centred and only as tall as its content, so its CTA sits well above the screen's foot.
        assertTrue("the card hugs its content (CTA bottom ${cta.bottom} of $h)", cta.bottom < h * 0.75f)
        assertTrue("the title sits below the top quarter", titleTop() > h * 0.25f)
    }

    @Test fun aShortFullscreenStillCentresItsCopyAndAnchorsTheCta() {
        render(message("fullscreen", "A short body."))
        val h = rootHeight()
        assertEquals("nothing to scroll", 0f, scrollRange(), 0.5f)
        assertTrue("the CTA is anchored near the foot", ctaBounds().bottom > h * 0.8f)
        assertTrue("the copy is centred, not at the top", titleTop() > h * 0.25f)
    }
}
