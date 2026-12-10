package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A paywall `spacer` is the whole gap between the sections around it, as the console draws it: no `layout.spacing`
 * below it, nor below the (non-header) section above it. RENDERED through the real `PaywallScreen`: the space between
 * two legal lines around a 30 spacer is 30. THE CONTROL: with no spacer the same two lines are `layout.spacing` (16)
 * apart, so the measurement is seen to read the stack's own gap. Shared fixture `paywall_spacer_spacing`. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class PaywallSpacerSpacingRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun gap(withSpacer: Boolean): Float {
        val legal = { id: String, text: String -> mapOf("id" to id, "type" to "legal", "data" to mapOf("text" to text, "alignment" to "left")) }
        val sections = listOfNotNull(legal("a", "First line above"), if (withSpacer) mapOf("id" to "sp", "type" to "spacer", "data" to mapOf("height" to 30)) else null,
            legal("b", "Second line below"))
        val doc = mapOf<String, Any>("id" to "pw_sp", "name" to "spacer", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16), "sections" to sections, "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_sp", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val a = compose.onNodeWithText("First line above", useUnmergedTree = true).getBoundsInRoot()
        val b = compose.onNodeWithText("Second line below", useUnmergedTree = true).getBoundsInRoot()
        val g = (b.top - a.bottom).value
        println("[g10a2] spacer=$withSpacer: ${g} dp between the lines")
        return g
    }

    @Test fun aSpacerIsTheWholeGap() = assertEquals(30f, gap(withSpacer = true), 1f)

    @Test fun controlWithoutASpacerTheStackSpacingSeparatesThem() = assertEquals(16f, gap(withSpacer = false), 1f)
}
