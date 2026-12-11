package ai.appdna.sdk.messages

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the REAL [InAppMessageView]: a modal and a fullscreen message draw their `content_blocks` (a
 * heading, a check list, a legal line and two buttons side by side) under the title and body, and each block button
 * does what its action says — `next` runs the message's CTA, `dismiss` closes it, an unknown action does nothing.
 * Against the previous renderer `content_blocks` was not parsed, so none of these nodes existed. The control: a
 * message without blocks draws its title and CTA, so a harness that drew nothing could not pass. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MessageContentBlocksRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun message(type: String, blocks: List<Map<String, Any>>?): MessageConfig = MessageConfigParser.parseSingleMessage(
        mapOf(
            "name" to "synthetic", "message_type" to type,
            "content" to (mapOf("title" to "A synthetic title", "body" to "Body copy", "cta_text" to "Main action",
                "background_color" to "#FFFFFF", "text_color" to "#111827") + (blocks?.let { mapOf("content_blocks" to it) } ?: emptyMap())),
            "trigger_rules" to mapOf("event" to "e"),
        ),
    ) ?: error("message did not parse")

    private val blocks = listOf(
        mapOf("id" to "h", "type" to "heading", "text" to "Everything included", "level" to 2),
        mapOf("id" to "l", "type" to "list", "list_style" to "check", "items" to listOf("First benefit row", "Second benefit row")),
        mapOf("id" to "bad", "type" to 7),
        mapOf("id" to "r", "type" to "row", "children" to listOf(
            mapOf("id" to "b1", "type" to "button", "text" to "Not now", "action" to "dismiss", "variant" to "outline"),
            mapOf("id" to "b2", "type" to "button", "text" to "Upgrade now", "action" to "next", "variant" to "primary"),
        )),
        mapOf("id" to "odd", "type" to "button", "text" to "Odd action", "action" to "request_permission"),
        mapOf("id" to "legal", "type" to "text", "text" to "Cancel anytime in settings."),
    )

    private fun draw(type: String, b: List<Map<String, Any>>?, onCta: () -> Unit, onDismiss: () -> Unit) {
        val cfg = message(type, b)
        compose.setContent { InAppMessageView(config = cfg, onCTATap = onCta, onDismiss = onDismiss, isDark = false) }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
    }

    @Test fun aModalDrawsItsBlocksAndEachButtonDoesItsAction() {
        var cta = 0; var dismiss = 0
        draw("modal", blocks, { cta++ }, { dismiss++ })
        for (t in listOf("Everything included", "First benefit row", "Second benefit row", "Not now", "Upgrade now", "Cancel anytime in settings.")) {
            compose.onNodeWithText(t, substring = true).assertExists(t)
        }
        compose.onNodeWithText("Upgrade now").performClick(); compose.waitForIdle()
        assertEquals("next = the message's CTA", 1 to 0, cta to dismiss)
        compose.onNodeWithText("Not now").performClick(); compose.waitForIdle()
        assertEquals("dismiss = close", 1 to 1, cta to dismiss)
        compose.onNodeWithText("Odd action").performClick(); compose.waitForIdle()
        assertEquals("an unknown action does nothing", 1 to 1, cta to dismiss)
    }

    @Test fun aFullscreenMessageDrawsItsBlocks() {
        var cta = 0
        draw("fullscreen", blocks, { cta++ }, {})
        compose.onNodeWithText("Everything included").assertExists()
        compose.onNodeWithText("Upgrade now").performClick(); compose.waitForIdle()
        assertEquals(1, cta)
    }

    @Test fun controlAMessageWithoutBlocksDrawsItsTitleAndCta() {
        var cta = 0
        draw("modal", null, { cta++ }, {})
        compose.onNodeWithText("A synthetic title").assertIsDisplayed()
        compose.onNodeWithText("Everything included").assertDoesNotExist()
        compose.onNodeWithText("Main action").performClick(); compose.waitForIdle()
        assertEquals(1, cta)
    }

    /** A badge sits centred under the centred title, as on iOS (it drew against the card's leading edge). */
    @Test fun aBadgeBlockIsCentredLikeTheTitle() {
        draw("modal", listOf(mapOf("id" to "b", "type" to "badge", "badge_text" to "NEW")), {}, {})
        val badge = compose.onNodeWithText("NEW").fetchSemanticsNode().boundsInRoot
        val title = compose.onNodeWithText("A synthetic title").fetchSemanticsNode().boundsInRoot
        val off = kotlin.math.abs(badge.center.x - title.center.x)
        org.junit.Assert.assertTrue("badge centre ${badge.center.x} vs title centre ${title.center.x}", off < 8f)
    }
}
