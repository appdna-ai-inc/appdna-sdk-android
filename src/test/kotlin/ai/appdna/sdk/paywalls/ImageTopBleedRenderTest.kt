package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * RENDERED through the real PaywallScreen: an image section with `bleed_top: true` as the FIRST body section
 * starts at the top edge (the status bar's inset and the page's 24dp top padding taken back) and grows by that much, so
 * its foot stays where it was. THE CONTROL: unset, the image starts 24dp down (below the status bar, which Robolectric
 * reports as 0dp) and is its authored 300dp tall; its foot is the same 324dp. Red on the parent: `bleed_top` was not
 * read, so both renders started at 24dp. The section's container carries a test tag through its style id.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class ImageTopBleedRenderTest {
    @get:Rule val compose = createComposeRule()

    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private fun show(cfg: Map<String, Any?>) {
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_hero",
            mapOf(
                "id" to "pw_hero", "name" to "Hero",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(
                    mapOf("id" to "hero", "type" to "image",
                        "config" to (mapOf("image_url" to "https://example.invalid/hero.png", "height" to 300, "bleed" to true, "alt" to "Hero art") + cfg)),
                    mapOf("id" to "h", "type" to "header", "config" to mapOf("title" to "Below the hero")),
                ),
                "cta" to mapOf("text" to "Continue", "bg_color" to "#222222"),
            ),
        ) ?: error("paywall did not parse")
        val st = current
        if (st == null) {
            val state = androidx.compose.runtime.mutableStateOf<PaywallConfig?>(config)
            current = state
            compose.setContent {
                state.value?.let { c ->
                    androidx.compose.runtime.key(c) { PaywallScreen(config = c, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
                }
            }
        } else {
            st.value = config
        }
        compose.waitForIdle()
    }

    private fun hero() = compose.onNodeWithTag(PaywallImageTopBleed.HERO_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun bleedTopRunsTheHeroToTheTopEdge() {
        show(mapOf("bleed_top" to true))
        val b = hero()
        assertEquals("the hero starts at the top edge", 0f, b.top.value, 1f)
        assertEquals("and grows by the 24dp padding it took back", 324f, (b.bottom - b.top).value, 1f)
        show(emptyMap())
        val c = hero()
        assertEquals("control: below the page's top padding", 24f, c.top.value, 1f)
        assertEquals("control: its authored height", 300f, (c.bottom - c.top).value, 1f)
        assertEquals("the foot stays where it was", c.bottom.value, b.bottom.value, 1f)
    }

    /** CONTROL on its own: unset, the hero sits below the page's 24dp top padding at its authored 300dp. */
    @Test
    fun controlUnsetHeroStartsBelowThePagePadding() {
        show(emptyMap())
        val c = hero()
        assertEquals("unset: below the page's top padding", 24f, c.top.value, 1f)
        assertEquals("unset: its authored height", 300f, (c.bottom - c.top).value, 1f)
    }
}
