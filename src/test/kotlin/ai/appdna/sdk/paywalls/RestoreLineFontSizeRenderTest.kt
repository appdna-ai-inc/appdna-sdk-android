package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3221: a Restore line below / above the CTA with no `restore_font_size` is drawn at 12 sp, as the console draws it
 * (`text-xs`); it was 13. RENDERED through the real `PaywallScreen`, the size read off the drawn text's layout.
 * THE CONTROL: an authored 16 draws 16, so the harness is seen to read the authored value. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class RestoreLineFontSizeRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun restoreSize(position: String, authored: Int?): Float {
        val data = mutableMapOf<String, Any>("text" to "Continue", "show_restore" to true, "restore_position" to position, "restore_text" to "Restore purchases")
        if (authored != null) data["restore_font_size"] = authored
        val doc = mapOf<String, Any>("id" to "pw_r", "name" to "r", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to listOf(mapOf("id" to "l", "type" to "legal", "data" to mapOf("text" to "Terms apply")), mapOf("id" to "c", "type" to "cta", "data" to data)),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_r", doc) ?: error("no parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val node = compose.onAllNodesWithText("Restore purchases", useUnmergedTree = true).fetchSemanticsNodes().first()
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        val size = out.first().layoutInput.style.fontSize.value
        println("[g10a2] restore $position authored=$authored: $size sp")
        return size
    }

    @Test fun belowUnsetIsTwelve() = assertEquals(12f, restoreSize("below", null), 0.01f)
    @Test fun aboveUnsetIsTwelve() = assertEquals(12f, restoreSize("above", null), 0.01f)
    @Test fun controlAnAuthoredSizeIsDrawn() = assertEquals(16f, restoreSize("below", 16), 0.01f)
}
