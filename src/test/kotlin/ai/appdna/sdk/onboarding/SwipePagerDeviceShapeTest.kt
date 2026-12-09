package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A swipe pager in the shape a rebuilt intro publishes (synthetic copy, same block structure): every page an image,
 * a spacer, a heading, a text and a page indicator pinned to the bottom zone, `swipe_advances` at the step ROOT; hosted
 * the way the app hosts it (with the view model), and swiped the way the device walk swipes it: from 80% to 20% of
 * the width at 45% of the height, over 250 ms. THE CONTROL: a step without the flag does not move on the same swipe.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class SwipePagerDeviceShapeTest {
    @get:Rule val compose = createComposeRule()

    private fun page(id: String, title: String, index: Int, swipe: Boolean): Map<String, Any> = mapOf(
        "id" to id, "type" to "custom", "name" to "Page $index", "analytics_name" to "", "skip_allowed" to false,
        "swipe_advances" to swipe,
        "layout" to mapOf(
            "background" to mapOf("type" to "color", "color" to "#FFFFFF"),
            "content_blocks" to listOf(
                mapOf("id" to "i", "type" to "image", "image_url" to "https://example.invalid/page$index.png", "height" to 300, "image_fit" to "contain"),
                mapOf("id" to "sp", "type" to "spacer", "spacer_height" to 60),
                mapOf("id" to "h", "type" to "heading", "text" to title),
                mapOf("id" to "t", "type" to "text", "text" to "A line of body copy under the heading."),
                mapOf(
                    "id" to "d", "type" to "page_indicator", "zone" to "bottom", "vertical_align" to "bottom",
                    "dot_count" to 4, "active_index" to index, "active_color" to "#5BBFF2", "inactive_color" to "#D6D6D6",
                    "dot_size" to 7, "dot_spacing" to 8, "alignment" to "center",
                ),
            ),
        ),
    )

    private fun flow(swipe: Boolean) = OnboardingConfigParser.parseFlowForTest(
        "f",
        mapOf(
            "id" to "f", "name" to "f", "version" to 1,
            "settings" to mapOf("show_progress" to false, "allow_back" to true, "dismiss_allowed" to false,
                "progress_skip_label" to "Skip"),
            "steps" to listOf(page("p1", "Page one title", 0, swipe), page("p2", "Page two title", 1, swipe), page("p3", "Page three title", 2, swipe)),
        ),
    )

    private fun host(swipe: Boolean) {
        val vm = OnboardingViewModel()
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(
                    flow = flow(swipe), viewModel = vm, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun deviceSwipeLeft() {
        compose.onRoot().performTouchInput {
            swipe(start = Offset(width * 0.8f, height * 0.45f), end = Offset(width * 0.2f, height * 0.45f), durationMillis = 250)
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    @Test fun theDeviceSwipeAdvancesAPagerPageOfThePublishedShape() {
        host(swipe = true)
        assertTrue(exists("Page one title"))
        deviceSwipeLeft()
        assertTrue("the device swipe advanced", exists("Page two title"))
    }

    @Test fun controlAPageWithoutTheFlagDoesNotMove() {
        host(swipe = false)
        deviceSwipeLeft()
        assertTrue(exists("Page one title"))
    }
}
