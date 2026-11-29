package ai.appdna.sdk.onboarding

import ai.appdna.sdk.core.SurfaceMeasure
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A step's body can always be scrolled clear of its pinned bottom zone (#2396, found on iOS).
 *
 * The iOS defect lived in one band: a body taller than the space above the pinned zone by LESS than
 * the zone's own height drew its last block under the CTA, with nothing left to scroll. This draws the
 * REAL `ThreeZoneBlockLayout` at phone size with a heading, a spacer of height `H` and a last text
 * block, and a pinned CTA (plus, in the second sweep, two text links). `H` is swept across that band.
 * Each sample is swiped to the end the way a finger does, and the last block must end at or above the
 * CTA's top.
 *
 * CONTROL: in at least one sample the last block starts UNDER the zone before the swipe and the swipe
 * moves it out — a harness whose body never overflowed, or whose swipe did nothing, cannot pass.
 * RED CONTROL (run by hand, not kept): `bottomZoneReserve` returning 0 for a measured zone leaves the last
 * block under the CTA after every swipe (810dp against 807dp, 700dp against 679dp, and further), and both
 * sweeps fail.
 *
 * All content is synthetic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-mdpi")
class PinnedZoneScrollReserveRenderTest {

    @get:Rule val compose = createComposeRule()

    private val lastText = "Final synthetic line of the body"
    private val ctaText = "Pinned synthetic action"
    private val shown = mutableStateOf<Pair<Int, List<ContentBlock>>?>(null)
    private var started = false

    private fun blocks(spacer: Double, links: Boolean): List<ContentBlock> = listOfNotNull(
        ContentBlock(id = "h", type = "heading", text = "A synthetic result heading"),
        ContentBlock(id = "gap", type = "spacer", spacer_height = spacer),
        ContentBlock(id = "last", type = "text", text = "$lastText. It runs over a few lines so the block is a realistic height."),
        ContentBlock(id = "cta", type = "button", text = ctaText, action = "next", zone = "bottom"),
        if (links) ContentBlock(id = "l1", type = "button", text = "Synthetic link one", action = "none", zone = "bottom", variant = "text") else null,
        if (links) ContentBlock(id = "l2", type = "button", text = "Synthetic link two", action = "none", zone = "bottom", variant = "text") else null,
    )

    private fun show(b: List<ContentBlock>) {
        shown.value = ((shown.value?.first ?: 0) + 1) to b
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    val (version, current) = shown.value ?: return@MaterialTheme
                    Box(Modifier.size(412.dp, 915.dp)) {
                        key(version) {
                            SurfaceMeasure {
                                ThreeZoneBlockLayout(
                                    blocks = current, onAction = {}, toggleValues = mutableMapOf(),
                                    inputValues = mutableMapOf(), loc = null, currentStepIndex = 0, totalSteps = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun bounds(text: String): DpRect =
        compose.onAllNodesWithText(text, substring = true).onFirst().getUnclippedBoundsInRoot()

    private fun swipeToEnd() {
        repeat(4) {
            compose.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
            compose.mainClock.advanceTimeBy(1_000)
            compose.waitForIdle()
        }
    }

    private fun sweep(links: Boolean, spacers: IntProgression) {
        val bad = mutableListOf<String>()
        var movedOut = 0
        for (h in spacers) {
            show(blocks(h.toDouble(), links))
            val before = bounds(lastText)
            val ctaTop = bounds(ctaText).top
            val scrollable = compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().isNotEmpty()
            if (scrollable) swipeToEnd()
            val after = bounds(lastText)
            println("[2396] links=$links H=$h scrollable=$scrollable before=${before.bottom} after=${after.bottom} ctaTop=$ctaTop")
            if (before.bottom > ctaTop && after.bottom <= ctaTop + 0.5.dp) movedOut++
            if (after.bottom > ctaTop + 0.5.dp) bad += "H=$h: last block ends at ${after.bottom}, the pinned zone starts at $ctaTop"
        }
        assertTrue("the body's last block is under the pinned zone at the end of its scroll:\n" + bad.joinToString("\n"), bad.isEmpty())
        assertTrue("CONTROL: no sample started under the zone and was swiped clear of it, so the sweep proves nothing", movedOut > 0)
    }

    @Test
    fun `the last block scrolls clear of a pinned CTA`() = sweep(links = false, spacers = 640..900 step 20)

    @Test
    fun `the last block scrolls clear of a pinned CTA and two links`() = sweep(links = true, spacers = 560..860 step 30)
}
