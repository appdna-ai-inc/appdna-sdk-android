package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A features list's gap is BETWEEN its rows only, as iOS's stack spaces them: whatever the gap, the first row starts and the
 * last row ends where they do with none. Each row padded half the gap on both sides, so the default 12 put 6dp above the
 * first row and below the last. CONTROL: the distance between rows still grows by exactly the gap. Real PaywallScreen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class FeaturesOuterGapRenderTest {
    @get:Rule val compose = createComposeRule()
    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private class Drawn(val first: Float, val pitch: Float, val below: Float)

    private fun draw(cfg: Map<String, Any>): Drawn {
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf("id" to "pw", "name" to "P",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "layout" to mapOf("type" to "stack"),
            "sections" to listOf(
                mapOf("id" to "h", "type" to "header", "config" to mapOf("title" to "A title")),
                mapOf("id" to "f", "type" to "features", "config" to cfg),
                // the reference below the list: an image box (an image without a URL draws no box; this one never loads here).
                mapOf("id" to "i", "type" to "image", "config" to mapOf("height" to 100, "image_url" to "https://example.invalid/ref.png")),
            ), "cta" to mapOf("text" to "Continue"))) ?: error("paywall did not parse")
        val st = current
        if (st == null) {
            val state = androidx.compose.runtime.mutableStateOf<PaywallConfig?>(config); current = state
            compose.setContent { state.value?.let { c -> androidx.compose.runtime.key(c) { PaywallScreen(config = c, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) } } }
        } else st.value = config
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        fun row(t: String) = compose.onNodeWithText(t, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val image = compose.onNodeWithTag(PaywallImageTopBleed.HERO_TAG, useUnmergedTree = true).getUnclippedBoundsInRoot()
        return Drawn(row("First row").top.value - row("A title").bottom.value, row("Second row").top.value - row("First row").top.value,
            image.top.value - row("Second row").bottom.value)
    }

    private fun check(base: Map<String, Any>) {
        val none = draw(base + ("feature_gap" to 0)); val some = draw(base + ("feature_gap" to 20)); val unset = draw(base)
        assertEquals("above the first row", none.first, some.first, 0.6f)
        assertEquals("below the last row", none.below, some.below, 0.6f)
        assertEquals("above the first row, default gap", none.first, unset.first, 0.6f)
        assertEquals("below the last row, default gap", none.below, unset.below, 0.6f)
    }

    private val rich = mapOf("items" to listOf(mapOf("text" to "First row"), mapOf("text" to "Second row")))

    @Test fun `list`() = check(rich)
    @Test fun `centered`() = check(rich + ("layout_type" to "centered"))
    @Test fun `plain strings`() = check(mapOf("features" to listOf("First row", "Second row")))

    @Test fun `control - the gap between rows is the gap`() {
        val none = draw(rich + ("feature_gap" to 0)); val some = draw(rich + ("feature_gap" to 20)); val unset = draw(rich)
        assertEquals(20f, some.pitch - none.pitch, 0.6f)
        assertEquals(12f, unset.pitch - none.pitch, 0.6f)
    }
}
