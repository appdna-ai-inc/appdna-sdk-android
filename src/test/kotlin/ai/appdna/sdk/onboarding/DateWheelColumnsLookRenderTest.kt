package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2737 — `field_config.wheel_column_order` fixes the order of a date wheel's columns and `wheel_month_format: "full"`
 * names the months in full. RED before: the columns always took the locale's order (en-US: month, day, year) and the
 * month drum always drew the short names. THE CONTROL: unset still draws month first, with "Jan" and no "January".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class DateWheelColumnsLookRenderTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(fc: Map<String, Any> = emptyMap()) {
        val block = ContentBlock(
            id = "wheel", type = "date_wheel_picker", field_id = "at", picker_mode = "date", default_date_value = "2000-01-01",
            field_config = mapOf<String, Any>("picker_variant" to "wheel") + fc,
        )
        compose.setContent { DateWheelPickerBlock(block, mutableMapOf()) }
        compose.mainClock.advanceTimeBy(500)
    }

    private fun left(tag: String) = compose.onNodeWithTag(tag).getBoundsInRoot().left

    @Test fun dayFirstWithFullMonthNames() {
        show(mapOf("wheel_column_order" to "dmy", "wheel_month_format" to "full"))
        val day = left("date_wheel.day"); val month = left("date_wheel.month"); val year = left("date_wheel.year")
        assertTrue("day $day < month $month < year $year", day < month && month < year)
        compose.onAllNodesWithText("January").assertCountEquals(1)
        compose.onAllNodesWithText("Jan").assertCountEquals(0)
    }

    @Test fun yearFirst() {
        show(mapOf("wheel_column_order" to "ymd"))
        val day = left("date_wheel.day"); val month = left("date_wheel.month"); val year = left("date_wheel.year")
        assertTrue("year $year < month $month < day $day", year < month && month < day)
    }

    @Test fun theControlUnsetKeepsTheLocaleOrderAndShortNames() {
        show()
        val day = left("date_wheel.day"); val month = left("date_wheel.month"); val year = left("date_wheel.year")
        assertTrue("month $month < day $day < year $year", month < day && day < year)
        compose.onAllNodesWithText("Jan").assertCountEquals(1)
        compose.onAllNodesWithText("January").assertCountEquals(0)
    }
}
