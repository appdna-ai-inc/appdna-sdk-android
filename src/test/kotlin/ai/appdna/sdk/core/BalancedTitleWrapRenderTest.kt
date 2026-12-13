package ai.appdna.sdk.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.messages.InAppMessageView
import ai.appdna.sdk.messages.MessageConfigParser
import ai.appdna.sdk.onboarding.ContentBlockRendererView
import ai.appdna.sdk.onboarding.GoogleMapsAttribution
import ai.appdna.sdk.onboarding.LocalGoogleAttributionBackdrop
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the real renderers: a two-line title the greedy wrap leaves with one word alone on its second
 * line comes out balanced with `text_wrap: "balance"`, on the onboarding heading (`field_config.text_wrap`) and on a
 * modal message title (`content.text_wrap`). Each line's width is read off the real TextLayoutResult.
 *
 * THE CONTROL: the test first searches for a width at which the GREEDY title is two lines with a last line under 40% of
 * the first. If no width gives that orphan, it fails as a harness failure instead of passing on a title that never
 * wrapped. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class BalancedTitleWrapRenderTest {
    @get:Rule val compose = createComposeRule()

    private val title = "Take control of every dollar"

    private var width by mutableStateOf(640.dp)
    private var balanced by mutableStateOf(false)
    private var titleSize by mutableStateOf(28)

    private fun layout(): TextLayoutResult {
        compose.waitForIdle()
        val node = compose.onAllNodesWithText(title, useUnmergedTree = true).fetchSemanticsNodes().first()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first()
    }

    private fun TextLayoutResult.lineWidth(i: Int) = getLineRight(i) - getLineLeft(i)

    /** Finds the greedy orphan by width, else (a surface that caps its width) by the title size, then balances it. */
    private fun assertBalances(label: String) {
        var found = false
        var w = 640
        while (w >= 160 && !found) {
            width = w.dp
            balanced = false
            val greedy = layout()
            if (greedy.lineCount == 2 && greedy.lineWidth(1) < greedy.lineWidth(0) * 0.4f) found = true else w -= 6
        }
        // A modal message caps its own width and keeps its title clear of the close control, so a wider host changes
        // nothing there (measured: the same two even lines from 380 dp up). Its title size moves the break instead.
        var size = 40
        if (!found) { width = 380.dp; while (size >= 16 && !found) {
            titleSize = size
            balanced = false
            val greedy = layout()
            if (greedy.lineCount == 2 && greedy.lineWidth(1) < greedy.lineWidth(0) * 0.4f) found = true else size -= 1
        } }
        if (!found) fail("harness: no width (160-640 dp) or title size (16-40) gave the $label a greedy orphan, so the control cannot be shown")
        val greedy = layout()
        balanced = true
        val even = layout()
        println("[balanced-wrap] $label width=${w}dp greedy=${greedy.lineWidth(0)}/${greedy.lineWidth(1)} balanced=${even.lineWidth(0)}/${even.lineWidth(1)}")
        assertTrue("control: the greedy $label leaves one word alone", greedy.lineWidth(1) < greedy.lineWidth(0) * 0.4f)
        assertEquals("the balanced $label keeps two lines", 2, even.lineCount)
        assertTrue("the balanced $label's last line is close to its first", even.lineWidth(1) >= even.lineWidth(0) * 0.6f)
    }

    @Test fun `an onboarding heading balances its two lines`() {
        compose.setContent {
            val fc: Map<String, Any> = if (balanced) mapOf("text_wrap" to "balance") else emptyMap()
            val step = mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
                "id" to "h", "type" to "heading", "level" to 1, "text" to title, "field_config" to fc,
                "style" to mapOf("font_size" to 28, "font_weight" to 700, "color" to "#000000", "alignment" to "center"),
            )))
            val block = OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
            MaterialTheme(colorScheme = lightColorScheme()) {
                CompositionLocalProvider(LocalGoogleAttributionBackdrop provides GoogleMapsAttribution.Backdrop.Plain("#FFFFFF")) {
                    Box(Modifier.width(width).background(Color.White)) {
                        ContentBlockRendererView(blocks = listOf(block), onAction = {}, toggleValues = mutableMapOf())
                    }
                }
            }
        }
        assertBalances("heading")
    }

    @Test fun `a modal message title balances its two lines`() {
        compose.setContent {
            val content = mutableMapOf<String, Any>("title" to title, "title_font_size" to titleSize, "background_color" to "#FFFFFF",
                "text_color" to "#000000", "dismiss_allowed" to false)
            if (balanced) content["text_wrap"] = "balance"
            val cfg = MessageConfigParser.parseSingleMessage(mapOf("name" to "m", "message_type" to "modal", "content" to content,
                "trigger_rules" to mapOf("event" to "e"))) ?: error("message did not parse")
            Box(Modifier.width(width)) { InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false) }
        }
        assertBalances("message title")
    }
}
