package ai.appdna.sdk.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * flows10 — the month calendar's arrows / greyed future days and the toggle's label style, through the REAL step
 * parser and the REAL flow host. The shared fixtures pin the resolution; this pins that the host draws and operates
 * it: the arrows change the month, a greyed day takes no tap, a live day stores an ISO date. With
 * `APPDNA_CHROME_SHOTS` set, each test writes a PNG there for looking at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class CalendarToggleLookRenderTest {

    @get:Rule
    val compose = createComposeRule()

    private val completed = mutableListOf<Map<String, Any>?>()

    private fun host(blocks: List<Map<String, Any>>) {
        val flow = OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "id" to "f", "name" to "f", "version" to 1,
                "settings" to mapOf("show_progress" to false, "dismiss_allowed" to false),
                "steps" to listOf(
                    mapOf("id" to "s1", "type" to "content", "content_blocks" to blocks + listOf(
                        mapOf("id" to "cta", "type" to "button", "text" to "Continue", "action" to "next"),
                    )),
                    mapOf("id" to "s2", "type" to "content", "content_blocks" to listOf(mapOf("id" to "h", "type" to "heading", "text" to "Done"))),
                ),
            ),
        )
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                OnboardingFlowHost(
                    flow = flow, viewModel = null, delegate = null,
                    onStepViewed = { _, _ -> }, onStepCompleted = { _, _, data -> completed.add(data) }, onStepSkipped = { _, _ -> },
                    onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
                )
            }
        }
        compose.waitForIdle()
    }

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun shot(name: String) {
        val dir = System.getenv("APPDNA_CHROME_SHOTS")?.let { File(it) } ?: return
        dir.mkdirs()
        System.setProperty("roborazzi.test.record", "true")
        compose.onRoot().captureRoboImage(File(dir, "$name.png").path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private val calendar = mapOf<String, Any>(
        "id" to "cal", "type" to "calendar_month", "field_id" to "last_start",
        "active_color" to "#0E7490",
        "field_config" to mapOf(
            "month_label" to "August 2025", "days_in_month" to 31, "start_offset" to 5, "today" to 21,
            "show_nav_arrows" to true, "disable_future" to true,
            "day_color" to "#1F1F1F", "weekday_color" to "#9A9A9A", "month_label_color" to "#111111",
        ),
    )

    @Test
    fun `the arrows change the month, the forward arrow stops at today's month, a greyed day takes no tap`() {
        host(listOf(calendar))
        assertTrue(exists("August 2025"))
        shot("calendar-01-light-arrows")
        // Forward is disabled at today's month.
        compose.onNode(hasContentDescription("Next month")).performClick()
        compose.waitForIdle()
        assertTrue("› must not move past today's month", exists("August 2025"))
        compose.onNode(hasContentDescription("Previous month")).performClick()
        compose.waitForIdle()
        assertTrue("‹ moved back a month", exists("July 2025"))
        compose.onNode(hasContentDescription("Next month")).performClick()
        compose.waitForIdle()
        assertTrue(exists("August 2025"))
        // 25 is after today (21): greyed, no selection. 20 is live: picked.
        compose.onNode(hasText("25")).performClick()
        compose.onNode(hasText("20")).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Continue")).performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        assertEquals("the live day is stored as an ISO date", "2025-08-20", completed.lastOrNull()?.get("last_start"))
    }

    @Test
    fun `a calendar with none of the new keys keeps its shipped centred heading and no arrows`() {
        host(listOf(mapOf("id" to "cal", "type" to "calendar_month", "field_id" to "d", "field_config" to mapOf("month_label" to "June 2026"))))
        assertTrue(exists("June 2026"))
        assertFalse(compose.onAllNodes(hasContentDescription("Next month")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun `the toggle label draws its authored weight and size`() {
        host(listOf(mapOf(
            "id" to "t", "type" to "input_toggle", "field_id" to "remind", "field_label" to "Remind me",
            "field_style" to mapOf("label_font_size" to 17, "label_font_weight" to "bold", "label_color" to "#1F1F1F"),
        )))
        assertTrue(exists("Remind me"))
        val layout = compose.onNode(hasText("Remind me")).fetchSemanticsNode().config
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        layout[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val style = results.first().layoutInput.style
        assertEquals(androidx.compose.ui.text.font.FontWeight.Bold, style.fontWeight)
        assertEquals(17f, style.fontSize.value, 0.01f)
        assertEquals(Color(0xFF1F1F1F), style.color)
        assertTrue(SemanticsProperties.Text in layout)
        shot("toggle-01-bold-label")
    }
}
