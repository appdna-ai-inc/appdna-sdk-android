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
 * SPEC-569: a TITLED features list keeps the console's 16 ABOVE its title. The console draws the title as
 * `<p className="px-6 pt-4">` inside the section, then the rows `py-4` (16 between title and rows, 16 below), so the
 * title's text line starts 16 below the section's top. (Walk r10 read replika's titled list "+10.9 dp low" because the
 * console probe took the title <p>'s border box, padding included, as its text top; the real line is 5.1 HIGH on
 * Android, from the plan card above it.) RENDERED through the real `PaywallScreen`, measured from a legal line above
 * (its box bottom 8) to the title: 8 + 16. A change that drops the 16 above the title (an `edgeBox` that keeps only the
 * outer top) draws it at 8 and fails here.
 * THE CONTROL: an untitled list keeps its 16 above too (8 + 16, minus the 6 its rows draw themselves). Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class FeaturesTitledTopBoxRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun gap(features: Map<String, Any>, lower: String): Float {
        val doc = mapOf<String, Any>("id" to "pw_ft", "name" to "ft", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(mapOf("id" to "l", "type" to "legal", "data" to mapOf("text" to "Line above", "alignment" to "left")),
                mapOf("id" to "f", "type" to "features", "data" to features)),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_ft", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
        val a = compose.onNodeWithText("Line above", useUnmergedTree = true).getBoundsInRoot()
        val b = compose.onNodeWithText(lower, useUnmergedTree = true).getBoundsInRoot()
        val g = (b.top - a.bottom).value
        println("[g10a2] legal -> $lower: $g dp")
        return g
    }

    @Test fun aTitledListKeepsTheConsoles16AboveItsTitle() =
        assertEquals(8f + 16f, gap(mapOf("title" to "Included", "features" to listOf("Offline lessons")), "Included"), 1f)

    @Test fun controlAnUntitledListKeepsItsBoxAbove() =
        assertEquals(8f + 16f, gap(mapOf("features" to listOf("Offline lessons")), "Offline lessons"), 7f)
}
