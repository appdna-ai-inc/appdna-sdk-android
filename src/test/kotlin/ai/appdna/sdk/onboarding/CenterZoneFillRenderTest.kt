package ai.appdna.sdk.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * `center_zone_fill`: a step with a title at the top, a group in the centre zone and a pinned button, through the REAL
 * onboarding host. On, the group is centred between the title and the button on a short and a tall phone; a group taller than
 * that space starts where it does unset, scrolls, and never runs under the button. THE CONTROL: unset, the group sits 32 under
 * the title at both heights. RED before: the key did nothing. Mirrors iOS `CenterZoneFillRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h1000dp-xhdpi")
class CenterZoneFillRenderTest {
    @get:Rule val compose = createComposeRule()
    private val shown = mutableStateOf<Pair<Int, OnboardingFlowConfig>?>(null)
    /** Counts the renders: every one draws its own words, so a frame left over from the one before cannot be measured. */
    private var run = 0
    private fun row(i: Int) = "Row $run-$i"
    private data class Gaps(val above: Float, val below: Float, val firstTop: Float)

    private fun show(height: Int, rows: Int, fill: Any?, title: Boolean = true, extra: Map<String, Any> = emptyMap(),
                     zoneKey: String = "vertical_align", lastMarginBottom: Int = 0): Gaps {
        run++
        fun text(id: String, words: String, zone: String?) = buildMap<String, Any> {
            put("id", id); put("type", "text"); put("text", words); zone?.let { put(zoneKey, it) }
            put("style", mapOf("font_size" to 20))
            if (lastMarginBottom > 0 && id == "r${rows - 1}") put("block_style", mapOf("margin_bottom" to lastMarginBottom))
        }
        val layout = buildMap<String, Any> {
            put("content_blocks", (if (title) listOf(text("t", "Title $run", null)) else emptyList()) + (0 until rows).map { text("r$it", row(it), "center") } +
                listOf(mapOf("id" to "go", "type" to "button", "text" to "Go", "action" to "next", "zone" to "bottom")))
            fill?.let { put("center_zone_fill", it) }
            putAll(extra)
        }
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false, "allow_back" to false),
            "steps" to listOf(mapOf("id" to "s", "type" to "custom", "layout" to layout)),
        ))
        compose.mainClock.autoAdvance = false
        val fresh = shown.value == null
        shown.value = height to flow
        if (fresh) compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                shown.value?.let { (h, f) -> key(f) {
                    Box(Modifier.fillMaxWidth().height(h.dp)) {
                        OnboardingFlowHost(flow = f, viewModel = OnboardingViewModel(), onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                            onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                    }
                } }
            }
        }
        // the hand-driven clock does not deliver a state write made between two frames
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(1_000)
        val first = compose.onNodeWithText(row(0), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val last = compose.onNodeWithText(row(rows - 1), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val above = if (title) first.top - compose.onNodeWithText("Title $run", useUnmergedTree = true).getUnclippedBoundsInRoot().bottom else first.top
        val g = Gaps(above.value, (compose.onNodeWithText("Go").getUnclippedBoundsInRoot().top - last.bottom).value, first.top.value)
        println("[center-fill] h=$height rows=$rows fill=$fill title=$title zone=$zoneKey margin=$lastMarginBottom $extra -> $g")
        return g
    }

    @Test fun onATallPhoneTheGroupIsCentredBetweenTheTitleAndTheButton() {
        val g = show(914, 4, true)
        assertEquals("the same space above and below", g.above, g.below, 2f)
        assertTrue("and that space is real", g.above > 150f)
    }

    @Test fun onAShortPhoneToo() {
        val g = show(667, 4, true)
        assertEquals(g.above, g.below, 2f)
        assertTrue(g.above > 60f)
    }

    @Test fun aFloatingButtonCountsAsWell() {
        val g = show(852, 4, true, extra = mapOf("bottom_zone_floats" to true))
        assertEquals(g.above, g.below, 2f)
    }

    /** The zone is the block's `zone`, or its `vertical_align`: the same group either way. */
    @Test fun aBlockPlacedByZoneIsTheSame() =
        assertEquals(show(852, 4, true).firstTop, show(852, 4, true, zoneKey = "zone").firstTop, 0.1f)

    /** A margin under the last block is part of the group, so it lifts the drawn blocks by half of it. */
    @Test fun aMarginUnderTheLastBlockLiftsTheGroupByHalfOfIt() =
        assertEquals(show(852, 4, true).firstTop - 30f, show(852, 4, true, lastMarginBottom = 60).firstTop, 1f)

    /** CONTROL: unset, false and a wrong type keep the group 32 under the title. */
    @Test fun unsetItSits32UnderTheTitleOnATallPhone() = assertEquals(32f, show(914, 4, null).above, 2f)
    @Test fun unsetItSits32UnderTheTitleOnAShortPhone() = assertEquals(32f, show(667, 4, null).above, 2f)
    @Test fun falseIsUnset() = assertEquals(32f, show(914, 4, false).above, 2f)
    @Test fun aStringIsUnset() = assertEquals(32f, show(914, 4, "yes").above, 2f)

    /** CONTROL: with nothing in the top zone the group is centred already, and the key changes nothing. */
    @Test fun withNoTopZoneTheKeyChangesNothing() {
        val off = show(852, 4, null, title = false)
        assertEquals(off.firstTop, show(852, 4, true, title = false).firstTop, 0.1f)
        assertTrue("and it is not at the top", off.firstTop > 150f)
    }

    /** A group taller than the space: it starts 32 under the title, scrolls, and its last row clears the button. */
    @Test fun aGroupTallerThanTheSpaceStartsWhereItDoesUnsetAndScrollsClearOfTheButton() {
        val g = show(667, 30, true)
        assertEquals("starts 32 under the title", 32f, g.above, 2f)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        compose.mainClock.advanceTimeBy(500)
        val last = compose.onNodeWithText(row(29), useUnmergedTree = true).getUnclippedBoundsInRoot()
        val go = compose.onNodeWithText("Go").getUnclippedBoundsInRoot()
        println("[center-fill] scrolled: last row ${last.top}..${last.bottom} button ${go.top}")
        assertTrue("the last row scrolls clear of the button", last.bottom <= go.top + 1.dp)
        assertTrue("and it did scroll to it", last.bottom > go.top - 40.dp)
    }
}
