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
 * #2702 — RENDERED through the real PaywallScreen: a features section's `feature_columns` lays its rich items out in
 * a grid (four items in two columns = two grid rows, the second item beside the first), and `feature_gap` is the gap
 * between rows (20 vs 4 moves the second row down 16dp). THE CONTROLS: without `feature_columns` there is no grid
 * row and the second item sits under the first; the default gap is the 12dp the rows always had. Red on the parent:
 * the features arm read neither key, so the grid count was 0 and both gaps drew the same. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class FeaturesLayoutRenderTest {
    @get:Rule val compose = createComposeRule()

    // setContent may run once per test: later shows swap the paywall through state.
    private var current: androidx.compose.runtime.MutableState<PaywallConfig?>? = null

    private fun show(cfg: Map<String, Any?>) {
        val items = listOf("Alpha row", "Beta row", "Gamma row", "Delta row").map { mapOf("title" to it, "icon" to "check") }
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_feat",
            mapOf(
                "id" to "pw_feat", "name" to "Features",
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

    private fun top(text: String) = compose.onNodeWithText(text, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot().top.value
    private fun left(text: String) = compose.onNodeWithText(text, substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot().left.value

    @Test
    fun twoColumnsLayTheItemsOutInAGrid() {
        show(mapOf("feature_columns" to 2))
        compose.onAllNodesWithTag("paywall.features.grid_row", useUnmergedTree = true).assertCountEquals(2)
        assertEquals("the second item sits beside the first", top("Alpha"), top("Beta"), 1f)
        assertTrue("the second item is to the right: ${left("Beta")} vs ${left("Alpha")}", left("Beta") > left("Alpha") + 60f)
    }

    @Test
    fun controlOneColumnStacksTheItems() {
        show(emptyMap())
        compose.onAllNodesWithTag("paywall.features.grid_row", useUnmergedTree = true).assertCountEquals(0)
        assertTrue("the second item is under the first", top("Beta") > top("Alpha") + 10f)
    }

    @Test
    fun theGapIsTheSpaceBetweenRows() {
        show(mapOf("feature_gap" to 4))
        val tight = top("Beta") - top("Alpha")
        show(mapOf("feature_gap" to 20))
        val wide = top("Beta") - top("Alpha")
        assertEquals("20 vs 4 is 16dp more per row", 16f, wide - tight, 1f)
        show(emptyMap())
        val def = top("Beta") - top("Alpha")
        assertEquals("control: the default is 12 (8dp more than 4)", 8f, def - tight, 1f)
    }
}
