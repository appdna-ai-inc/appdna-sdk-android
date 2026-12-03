package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2788 — a month calendar's type, drawn by the REAL `ContentBlockRendererView`: the authored weekday labels, a › after
 * the month heading and larger day numerals. THE CONTROL, in the same test: the same calendar unset draws S M T, no ›
 * and the 15sp numerals it shipped with — which is all the old renderer could draw, so the authored half is red on it.
 * Mirrors iOS `CalendarMonthLookRenderTests`. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class CalendarMonthLookRenderTest {
    @get:Rule val compose = createComposeRule()

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false

    private fun show(fc: Map<String, Any>) {
        current.value = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "content_blocks" to listOf(
                    mapOf(
                        "id" to "c", "type" to "calendar_month", "field_id" to "c", "active_color" to "#0A7A8A",
                        "field_config" to mapOf(
                            "month_label" to "August 2025", "days_in_month" to 31, "start_offset" to 5,
                            "show_nav_arrows" to true, "day_color" to "#111111",
                        ) + fc,
                    ),
                ),
            ),
        )?.config?.content_blocks ?: error("blocks did not parse")
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun count(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size
    /**
     * The numeral's laid-out WIDTH. Not its height: a Text inherits the theme's line height (Material 3 `bodyLarge`, 24sp),
     * so a 15sp and a 22sp numeral both lay out about 24dp tall although the glyph is drawn larger. A single numeral's
     * width is its advance at its font size, so it grows with `day_font_size` and nothing else.
     */
    private fun dayWidth(): Float = compose.onAllNodesWithText("3", useUnmergedTree = true)[0].getUnclippedBoundsInRoot().let { (it.right - it.left).value }

    @Test fun aCalendarDrawsItsAuthoredType() {
        show(emptyMap())
        assertEquals("CONTROL: unset draws no SUN", 0, count("SUN"))
        assertEquals("CONTROL: unset draws no › after the heading", 0, compose.onAllNodesWithTag("calendar-month-chevron", useUnmergedTree = true).fetchSemanticsNodes().size)
        val unsetDay = dayWidth()

        show(mapOf("weekday_format" to "short_upper", "day_font_size" to 22, "month_label_chevron" to true, "month_label_font_weight" to 600))
        assertEquals("short_upper draws SUN once", 1, count("SUN"))
        assertEquals("and SAT", 1, count("SAT"))
        assertEquals("the › after the heading", 1, compose.onAllNodesWithTag("calendar-month-chevron", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue("22sp numerals are wider than 15sp ones (${dayWidth()} vs $unsetDay)", dayWidth() > unsetDay * 1.2f)
        assertTrue("the heading still reads", count("August 2025") >= 1)
    }
}
