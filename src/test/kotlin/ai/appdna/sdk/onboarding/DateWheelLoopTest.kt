package ai.appdna.sdk.onboarding

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import ai.appdna.sdk.AppDNA
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The real time wheel's hour and minute drums loop, as the system time wheel's do: at 00:00 and at 12:00 there are rows
 * ABOVE the band (23 above 00, 59 above 00), and a drag past the first row wraps round to the last.
 * The day and month drums loop too (owner decision): at 1 January 31 and December sit above the band.
 * THE CONTROL: the year drum, which stays finite, shows nothing above its first year through the same reader, so a pass
 * is not a reader that finds rows above every band.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelLoopTest {
    @get:Rule
    val compose = createComposeRule()

    private val inputs = mutableMapOf<String, Any>()
    private var savedZone: String? = null

    @Before fun save() { savedZone = AppDNA.appTimeZoneId; AppDNA.appTimeZoneId = null }
    @After fun restore() { AppDNA.appTimeZoneId = savedZone }

    private fun show(mode: String, default: String? = null, timeFormat: String = "24h") {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = mode,
            default_date_value = default, wheel_height = 200.0, field_config = mapOf("picker_variant" to "wheel", "time_format" to timeFormat))
        compose.setContent { DateWheelPickerBlock(block, inputs) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun band(name: String): String =
        compose.onNodeWithTag("date_wheel.$name").fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    /** The labels drawn inside the column above its band, nearest the band last. */
    private fun above(name: String): List<String> {
        val column = compose.onNodeWithTag("date_wheel.$name").fetchSemanticsNode().boundsInRoot
        val centre = column.center.y
        return compose.onAllNodes(hasAnyAncestor(hasTestTag("date_wheel.$name"))).fetchSemanticsNodes()
            .mapNotNull { node ->
                val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: return@mapNotNull null
                val b = node.boundsInRoot
                // Inside the wheel, and wholly above the row in the band.
                if (b.bottom <= column.top || b.top >= column.bottom || b.center.y >= centre - b.height / 2) null else b.center.y to text
            }
            .sortedBy { it.first }
            .map { it.second }
    }

    @Test fun atMidnightTheHourAndMinuteHaveRowsAboveTheBand() {
        show("datetime", "2025-06-15")
        assertEquals("00", band("hour"))
        assertEquals("00", band("minute"))
        assertTrue("23 sits above 00 in the hour drum: ${above("hour")}", above("hour").lastOrNull() == "23")
        assertTrue("59 sits above 00 in the minute drum: ${above("minute")}", above("minute").lastOrNull() == "59")
    }

    @Test fun anUnsetTimeWheelOpensAtNoonWithRowsAboveBothBands() {
        show("time")
        assertEquals("12", band("hour"))
        assertEquals("00", band("minute"))
        assertEquals("11", above("hour").lastOrNull())
        assertEquals("59", above("minute").lastOrNull())
    }

    /** A 12-hour wheel's hour drum loops inside its half: 11 above 12. */
    @Test fun aTwelveHourWheelAtNoonHasElevenAboveTwelve() {
        show("time", timeFormat = "12h")
        assertEquals("12", band("hour"))
        assertEquals("11", above("hour").lastOrNull())
        assertEquals("59", above("minute").lastOrNull())
    }

    /** A drag down from 00 carries the minute drum past its first row onto 59, 58 … and stores that minute. */
    @Test fun aDragDownFromZeroWrapsToTheLastMinutes() {
        show("datetime", "2025-06-15")
        compose.onNode(hasScrollAction() and hasAnyAncestor(hasTestTag("date_wheel.minute")))
            .performTouchInput { swipeDown(startY = top + 10f, endY = bottom - 10f, durationMillis = 600) }
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        val minute = band("minute").toInt()
        assertTrue("the drum wrapped to the end of the hour, not stuck at 00: $minute", minute in 40..59)
        assertEquals(String.format(java.util.Locale.US, "2025-06-15T00:%02d:00Z", minute), inputs["born"])
        // At rest it recentred: there are still rows above the band.
        assertTrue("rows above the band after the drag: ${above("minute")}", above("minute").isNotEmpty())
    }

    /** A tap on the row above the band (59, above 00) stores it, and the drum glides it in. */
    @Test fun aTappedRowAboveZeroIsStored() {
        show("datetime", "2025-06-15")
        compose.onNode(hasText("59") and hasAnyAncestor(hasTestTag("date_wheel.minute"))).performClick()
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        assertEquals("59", band("minute"))
        assertEquals("2025-06-15T00:59:00Z", inputs["born"])
        assertEquals("58", above("minute").lastOrNull())
    }

    /** The day and month drums loop as well (as the console and the system date wheel draw them): 31 sits above 1, December above January. */
    @Test fun atTheFirstOfJanuaryTheDayAndMonthHaveRowsAboveTheBand() {
        show("date", "2000-01-01")
        assertEquals("Jan", band("month"))
        assertEquals("1", band("day"))
        assertEquals("December sits above January: ${above("month")}", "Dec", above("month").lastOrNull())
        assertEquals("31 sits above 1: ${above("day")}", "31", above("day").lastOrNull())
    }

    /** A tap on the 31 above the 1 stores the 31st, and the drum glides it in with rows still above it. */
    @Test fun aTappedDayAboveTheFirstIsStored() {
        show("date", "2000-01-01")
        compose.onNode(hasText("31") and hasAnyAncestor(hasTestTag("date_wheel.day"))).performClick()
        compose.mainClock.advanceTimeBy(3000)
        compose.waitForIdle()
        assertEquals("31", band("day"))
        assertEquals("2000-01-31", inputs["born"])
        assertEquals("30", above("day").lastOrNull())
    }

    /** THE CONTROL: the year drum stays finite, so at its first year the same reader finds nothing above the band. */
    @Test fun theControlTheYearDrumStaysFinite() {
        val block = ContentBlock(id = "wheel", type = "date_wheel_picker", field_id = "born", picker_mode = "date",
            default_date_value = "2000-01-15", min_date = "2000-01-01", max_date = "2010-12-31", wheel_height = 200.0,
            field_config = mapOf("picker_variant" to "wheel"))
        compose.setContent { DateWheelPickerBlock(block, inputs) }
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertEquals("2000", band("year"))
        assertTrue("nothing above the first year: ${above("year")}", above("year").isEmpty())
    }
}
