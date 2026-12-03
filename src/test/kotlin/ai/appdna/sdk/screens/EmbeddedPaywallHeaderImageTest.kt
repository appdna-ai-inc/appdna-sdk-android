package ai.appdna.sdk.screens

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2818 — a Screen that embeds a `paywall_header` draws the header's image, as iOS's embedded header does
 * (`PaywallSectionWrapperImpl` -> `HeaderSection`). Drawn through the REAL `SectionRegistry.Render` from a screen
 * decoded by the REAL `ScreenConfig.fromMap`, and found by the header image's Alt Text — the node TalkBack reads.
 * CONTROL: the harness sees the header (its title is a text node), and a header without an image has no image node.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class EmbeddedPaywallHeaderImageTest {
    @get:Rule val compose = createComposeRule()

    @Before fun registry() { SectionRegistry.registerBuiltInSections(); ai.appdna.sdk.screens.sections.registerAllModuleSections() } // what AppDNA.configure does

    private val title = "A synthetic headline"

    private fun show(data: Map<String, Any?>) {
        val section = ScreenConfig.fromMap(mapOf(
            "id" to "scr_hdr",
            "sections" to listOf(mapOf("id" to "s1", "type" to "paywall_header", "data" to (mapOf("title" to title) + data))),
        )).sections.first()
        compose.setContent { SectionRegistry.Render(section, SectionContext(screenId = "scr_hdr", onAction = {})) }
        compose.mainClock.advanceTimeBy(500)
    }

    private fun imageNodes() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        .fetchSemanticsNodes().filter { it.config[SemanticsProperties.Role] == Role.Image }

    @Test
    fun `an embedded header draws its image, read by its alt text`() {
        show(mapOf("image_url" to "https://cdn.example.com/p/tier.png", "alt" to "PRO"))
        val nodes = compose.onAllNodesWithContentDescription("PRO").fetchSemanticsNodes()
        assertEquals(1, nodes.size)
        assertEquals(Role.Image, nodes.single().config[SemanticsProperties.Role])
        assertEquals(1, compose.onAllNodesWithText(title).fetchSemanticsNodes().size) // CONTROL: the header is there
    }

    @Test
    fun `control - a header without an image has no image node`() {
        show(emptyMap())
        assertEquals(0, imageNodes().size)
        assertEquals(1, compose.onAllNodesWithText(title).fetchSemanticsNodes().size)
    }

    @Test
    fun `a blank alt makes the embedded header image decorative`() {
        show(mapOf("image_url" to "https://cdn.example.com/p/tier.png", "alt" to "  "))
        assertEquals(0, imageNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("PRO").fetchSemanticsNodes().size)
    }
}
