package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
 * Every paywall header keeps 40dp above its title, below another section too: published paywalls were authored against it.
 * CONTROLS: an authored `top_inset` of 0 is honoured, and the first header is where it was (40, or its own `top_inset`).
 * Real `PaywallScreen`; distances between the two titles, so nothing else on the page is in the measure. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class HeaderTopInsetRenderTest {
    @get:Rule val compose = createComposeRule()
    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private class Drawn(val first: Float, val gap: Float)

    private fun draw(second: Map<String, Any> = emptyMap(), first: Map<String, Any> = emptyMap()): Drawn {
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "layout" to mapOf("type" to "stack"),
            "sections" to listOf(
                mapOf("id" to "h1", "type" to "header", "config" to mapOf("title" to "First title") + first),
                mapOf("id" to "h2", "type" to "header", "config" to mapOf("title" to "Second title") + second),
            ), "cta" to mapOf("text" to "Continue"))) ?: error("paywall did not parse")
        val st = current
        if (st == null) {
            val state = androidx.compose.runtime.mutableStateOf<PaywallConfig?>(config); current = state
            compose.setContent { state.value?.let { c -> androidx.compose.runtime.key(c) { PaywallScreen(config = c, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } } }
        } else st.value = config
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val a = compose.onNodeWithText("First title", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val b = compose.onNodeWithText("Second title", useUnmergedTree = true).getUnclippedBoundsInRoot()
        return Drawn(a.top.value, b.top.value - a.bottom.value)
    }

    @Test fun `a second header keeps 40 above its title`() = assertEquals(40f, draw().gap - draw(mapOf("top_inset" to 0)).gap, 0.6f)

    @Test fun `control - an authored inset on the second header is honoured`() =
        assertEquals(25f, draw(mapOf("top_inset" to 25)).gap - draw(mapOf("top_inset" to 0)).gap, 0.6f)

    @Test fun `control - the first header is unchanged`() {
        val unset = draw().first
        assertEquals("unset is 40", draw(first = mapOf("top_inset" to 40)).first, unset, 0.6f)
        assertEquals("0 lifts it 40", 40f, unset - draw(first = mapOf("top_inset" to 0)).first, 0.6f)
    }
}
