package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2614 — the date wheel draws what iOS `ThemedDateWheel` draws:
 *  - unpadded days ("5", not "05");
 *  - a 12-hour time wheel (`time_format` "12h") is 12, 1 … 11 with an AM/PM drum; "24h" is 00–23 with none;
 *  - a date-and-time wheel puts its date wheel ABOVE its time wheel (iOS VStack), not in one row.
 * RED before the fix: days were "%02d", the hour drum was always 00–23 with no AM/PM, and date-and-time was one Row.
 * THE CONTROLS: a 24-hour wheel still shows "13" and no "PM"; a date wheel still shows its month.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelIosParityTest {
    @get:Rule
    val compose = createComposeRule()

    private val inputs = mutableMapOf<String, Any>()
    private fun show(mode: String, default: String? = null, fc: Map<String, Any> = emptyMap()) {
        val block = ContentBlock(
            id = "wheel", type = "date_wheel_picker", field_id = "at", picker_mode = mode, default_date_value = default,
            field_config = mapOf<String, Any>("picker_variant" to "wheel") + fc,
        )
        compose.setContent { DateWheelPickerBlock(block, inputs) }
        compose.mainClock.advanceTimeBy(500)
    }

    @Test fun daysAreUnpadded() {
        show("date", "2000-06-05")
        compose.onAllNodesWithText("5").assertCountEquals(1)
        compose.onAllNodesWithText("05").assertCountEquals(0)
        compose.onAllNodesWithText("Jun").assertCountEquals(1) // control: the month drum is there
    }

    @Test fun twelveHourWheelHasAnAmPmDrum() {
        show("time", fc = mapOf("time_format" to "12h"))
        compose.onAllNodesWithText("PM").assertCountEquals(1)
        compose.onAllNodesWithText("13").assertCountEquals(0)
        compose.onNodeWithTag("date_wheel.meridiem").assertExists()
        // Picking AM keeps 12 on the face and moves to the morning: 00:00.
        compose.onNodeWithText("AM").performClick()
        compose.waitForIdle()
        assertTrue("stored ${inputs["at"]}", (inputs["at"] as String).startsWith("00:00"))
    }

    @Test fun theControlTwentyFourHourWheelHasNoAmPm() {
        show("time", fc = mapOf("time_format" to "24h"))
        compose.onAllNodesWithText("13").assertCountEquals(1)
        compose.onAllNodesWithText("PM").assertCountEquals(0)
    }

    @Test fun dateAndTimeStacksTheTimeWheelUnderTheDateWheel() {
        show("datetime", "2000-06-05", fc = mapOf("time_format" to "24h"))
        val month = compose.onNodeWithTag("date_wheel.month").getBoundsInRoot()
        val hour = compose.onNodeWithTag("date_wheel.hour").getBoundsInRoot()
        assertTrue("hour drum top ${hour.top} must be at or below the month drum bottom ${month.bottom}", hour.top >= month.bottom)
    }

    /**
     * flows10 — every column's seeded row sits on the band, so the columns line up with each other. RED before: rows
     * were sized by their text (35-41dp against a 40dp band), so the seeded rows sat a few dp apart across columns.
     */
    @Test fun seededRowsLineUpOnTheBand() {
        show("date", "1995-02-18", fc = mapOf("time_format" to "24h"))
        fun centreY(text: String, tag: String) =
            compose.onNode(hasText(text) and hasAnyAncestor(hasTestTag(tag))).getBoundsInRoot().let { (it.top + it.bottom) / 2 }
        val wheel = compose.onNodeWithTag("date_wheel.year").getBoundsInRoot()
        val wheelCentre = (wheel.top + wheel.bottom) / 2
        for ((text, tag) in listOf("Feb" to "date_wheel.month", "18" to "date_wheel.day", "1995" to "date_wheel.year")) {
            val y = centreY(text, tag)
            assertTrue("$text centre $y vs wheel centre $wheelCentre", kotlin.math.abs((y - wheelCentre).value) <= 1f)
        }
    }

    @Test fun helpersMatchIos() {
        assertEquals("5", DateWheelModel.dayLabel(5))
        assertEquals(listOf("12", "1", "2"), DateWheelModel.hourLabels(false).take(3))
        assertEquals("13", DateWheelModel.hourLabels(true)[13])
        assertTrue(DateWheelModel.is24Hour("24h", deviceIs24 = false))
        assertFalse(DateWheelModel.is24Hour("12h", deviceIs24 = true))
        assertTrue(DateWheelModel.is24Hour(null, deviceIs24 = true))
        assertEquals(13, DateWheelModel.hourAt(1, currentHour = 15, is24 = false))
        assertEquals(1, DateWheelModel.hourIndex(13, is24 = false))
        assertEquals(3, DateWheelModel.withMeridiem(15, pm = false))
        assertTrue(DateWheelModel.stacksTimeUnderDate("datetime"))
        assertFalse(DateWheelModel.stacksTimeUnderDate("time"))
    }
}
