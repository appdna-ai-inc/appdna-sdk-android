package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2730 — RENDERED through the real PaywallScreen: `layout_type: centered` centres every features row in the section,
 * so a short row starts further right than a long one and each row's middle is the screen's middle (390dp wide, so 195).
 * THE CONTROL: unset, the rows share one leading edge. Red on the parent: `centered` was read as the list, so the two
 * rows' leading edges were equal and the centred column was never drawn. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class FeaturesCenteredRenderTest {
    @get:Rule val compose = createComposeRule()

    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private fun show(cfg: Map<String, Any?>) {
        val items = listOf("Short", "A much longer feature row").map { mapOf("title" to it, "icon" to "check") }
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_feat_c",
            mapOf(
                "id" to "pw_feat_c", "name" to "Features",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "f", "type" to "features", "config" to (mapOf("items" to items) + cfg))),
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

    private fun bounds(text: String) = compose.onNodeWithText(text, substring = false, useUnmergedTree = true).getUnclippedBoundsInRoot()

    @Test
    fun centeredCentresEveryRow() {
        show(mapOf("layout_type" to "centered"))
        compose.onAllNodesWithTag(FEATURES_CENTERED_TAG, useUnmergedTree = true).assertCountEquals(1)
        val short = bounds("Short")
        val long = bounds("A much longer feature row")
        assertTrue("the short row starts further right: ${short.left} vs ${long.left}", short.left.value > long.left.value + 30f)
        // The row is icon (18) + 12 gap + text, centred: the text's middle sits ~15dp right of the screen's middle.
        val shortMid = (short.left.value + short.right.value) / 2f
        val longMid = (long.left.value + long.right.value) / 2f
        assertEquals("both rows share one middle", shortMid, longMid, 2f)
        assertEquals("that middle is the screen's (plus half the icon and gap)", 195f + 15f, shortMid, 6f)
    }

    @Test
    fun controlTheListSharesOneLeadingEdge() {
        show(emptyMap())
        compose.onAllNodesWithTag(FEATURES_CENTERED_TAG, useUnmergedTree = true).assertCountEquals(0)
        assertEquals("unset: one leading edge", bounds("A much longer feature row").left.value, bounds("Short").left.value, 1f)
    }
}
