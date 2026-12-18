package ai.appdna.sdk.core

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A lucide or material name no table knows draws a tinted question mark in a circle, as iOS draws `questionmark.circle`
 * and the console `HelpCircle`, not a plain "?" in the default ink. A known name and an emoji-mapped name are unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnknownIconPlaceholderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun `an unknown lucide name draws the placeholder, not a question-mark character`() {
        compose.setContent { IconView(IconReference(library = "lucide", name = "no-such-icon-name", color = "#00A000"), defaultSize = 24f) }
        compose.onAllNodesWithTag("icon_unknown_placeholder").assertCountEquals(1)
        compose.onAllNodesWithText("?").assertCountEquals(0)
    }

    @Test fun `an unknown material name draws the placeholder too`() {
        compose.setContent { IconView(IconReference(library = "material", name = "no_such_icon_name", color = "#00A000"), defaultSize = 24f) }
        compose.onAllNodesWithTag("icon_unknown_placeholder").assertCountEquals(1)
        compose.onAllNodesWithText("?").assertCountEquals(0)
    }

    @Test fun `CONTROL a known name draws its icon, no placeholder`() {
        compose.setContent { IconView(IconReference(library = "lucide", name = "check", color = "#00A000"), defaultSize = 24f) }
        compose.onAllNodesWithTag("icon_unknown_placeholder").assertCountEquals(0)
    }
}
