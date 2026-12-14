package ai.appdna.sdk.onboarding

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Where a block step's content starts below the chrome, through the REAL flow host and the REAL `settings.placement_rules`
 * parse, under every rule. A flow published under rules 1 (or before the stamp) or 2 keeps the 20dp this SDK always drew
 * above the zone's own 16; rules 3 starts at the 16, as iOS (`ThreeZoneStepLayout`, `.padding(.top, 16)`) and the console
 * do. RED without the change: rules 3 reads 36 too. The pinned button and the layouts with their own picture stay put
 * under every rule. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class StepContentTopRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** [rules] null = no stamp. [chrome]: `none`, `back` (the second step, with its back row) or `skip` (a Skip link). */
    private fun host(rules: Any?, chrome: String = "none", variant: String? = null, zone: String? = null) {
        val settings = buildMap<String, Any> {
            put("show_progress", false); put("dismiss_allowed", false); put("allow_back", true)
            rules?.let { put("placement_rules", it) }
            if (chrome == "skip") put("nav_accessory", mapOf("type" to "skip", "text" to "Skip", "font_size" to 16, "action" to "skip"))
        }
        val flow = OnboardingConfigParser.parseFlowForTest("f", mapOf(
            "id" to "f", "name" to "f", "version" to 1, "settings" to settings,
            "steps" to listOf("a", "b").map {
                mapOf("id" to it, "type" to "content", "layout" to mapOf("layout_variant" to variant, "content_blocks" to listOf(
                    mapOf("id" to "h$it", "type" to "heading", "text" to "Heading $it", "zone" to (zone ?: "top")),
                    mapOf("id" to "n$it", "type" to "button", "text" to "Go $it", "action" to "next", "zone" to "bottom"),
                )).filterValues { v -> v != null })
            },
        ))
        compose.setContent {
            // the stamp reaches the host as `OnboardingActivity` gives it: read off the parsed flow's settings
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) { CompositionLocalProvider(LocalPlacementRules provides PlacementRules.of(flow.settings.placement_rules)) {
                OnboardingFlowHost(
                    flow = flow, viewModel = null, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            } }
        }
        settle()
        if (chrome == "back") { compose.onNode(hasText("Go a")).performClick(); settle() }
    }

    private fun settle() { compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }

    private fun top(text: String): Float =
        compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top /
            compose.activity.resources.displayMetrics.density

    private fun check(rules: Any?, chrome: String, expected: Float) {
        host(rules, chrome)
        val t = top(if (chrome == "back") "Heading b" else "Heading a")
        println("[content-top] rules=$rules chrome=$chrome -> $t")
        assertEquals("rules $rules, $chrome", expected, t, 0.5f)
    }

    // 48 is the nav row; 16 the zone's own; 20 what rules 1 and 2 keep.
    @Test fun `no stamp, no row`() = check(null, "none", 36f)
    @Test fun `rules 1, no row`() = check(1, "none", 36f)
    @Test fun `rules 2, no row`() = check(2, "none", 36f)
    @Test fun `rules 3, no row`() = check(3, "none", 16f)
    @Test fun `rules 1, under the back row`() = check(1, "back", 48f + 36f)
    @Test fun `rules 2, under the back row`() = check(2, "back", 48f + 36f)
    @Test fun `rules 3, under the back row`() = check(3, "back", 48f + 16f)
    @Test fun `rules 2, under a Skip row`() = check(2, "skip", 48f + 36f)
    @Test fun `rules 3, under a Skip row`() = check(3, "skip", 48f + 16f)
    /** A later rule this SDK does not know yet is drawn as the newest it does know. */
    @Test fun `rules 4 draws as rules 3`() = check(4, "none", 16f)

    private fun variantTop(rules: Int, variant: String): Float { host(rules, variant = variant); return top("Heading a").also { println("[content-top] rules=$rules $variant -> $it") } }
    @Test fun `image_fullscreen keeps its place under rules 2`() = assertEquals(36f, variantTop(2, "image_fullscreen"), 0.5f)
    @Test fun `image_fullscreen rises under rules 3`() = assertEquals(16f, variantTop(3, "image_fullscreen"), 0.5f)
    // a picture 240 high, 16 under it: 20 + 240 + 16 + 16
    @Test fun `image_top keeps its place under rules 2`() = assertEquals(292f, variantTop(2, "image_top"), 1f)
    @Test fun `image_top keeps its place under rules 3`() = assertEquals(292f, variantTop(3, "image_top"), 1f)

    private fun pinnedGap(rules: Int): Float {
        host(rules)
        val d = compose.activity.resources.displayMetrics.density
        val b = compose.onNode(androidx.compose.ui.test.hasTestTag("appdna_block_na"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return (compose.activity.findViewById<ViewGroup>(android.R.id.content).height - b.bottom) / d
    }
    @Test fun `the pinned button stays put under rules 2`() = assertEquals(20f, pinnedGap(2), 1f)
    @Test fun `the pinned button stays put under rules 3`() = assertEquals(20f, pinnedGap(3), 1f)

    /** A group centred on a step with nothing above it: the space above it loses the 20, so it rises by half of that. */
    private fun centred(rules: Int): Float { host(rules, zone = "center"); return top("Heading a").also { println("[content-top] rules=$rules centred -> $it") } }
    @Test fun `a centred step under rules 2`() = assertEquals(CENTRED_2, centred(2), 1f)
    @Test fun `a centred step rises by 10 under rules 3`() = assertEquals(CENTRED_2 - 10f, centred(3), 1f)
    private companion object { const val CENTRED_2 = 359.5f }
}
