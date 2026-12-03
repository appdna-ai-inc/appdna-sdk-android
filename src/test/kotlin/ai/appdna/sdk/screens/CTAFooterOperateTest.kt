package ai.appdna.sdk.screens

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2768: OPERATES a server-driven screen's CTA footer (`cta_footer` and `sticky_footer`) through the REAL
 * `SectionRegistry.Render`, the call the screen host makes. Each authored button is found by its text and clicked,
 * and the action the section hands to the screen is read back. `dto_parsing/screen_cta_footer_*` pins what the model
 * resolves; this is whether a click on the drawn button does it. A primary "open a screen in your app" button must
 * hand `SectionAction.DeepLink` to the screen, which routes it through the SPEC-561 router
 * (`AppDNA.deepLinks.route(url, "screen")`). Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CTAFooterOperateTest {
    @get:Rule val compose = createComposeRule()

    @Before
    fun registry() { SectionRegistry.registerBuiltInSections() } // what AppDNA.configure does

    private fun section(type: String) = ScreenConfig.fromMap(mapOf(
        "id" to "scr_cta",
        "sections" to listOf(mapOf(
            "id" to "s1", "type" to type,
            "data" to mapOf(
                "primary_button" to mapOf("text" to "Open settings", "action" to "deep_link", "action_value" to "exampleapp://settings"),
                "secondary_button" to mapOf("text" to "Later", "action" to "dismiss"),
            ),
        )),
    )).sections.first()

    private fun operate(type: String) {
        val seen = mutableListOf<SectionAction>()
        val s = section(type)
        compose.setContent { SectionRegistry.Render(s, SectionContext(screenId = "scr_cta", onAction = { seen += it })) }
        compose.waitForIdle()
        // CONTROL: both authored buttons are drawn (an empty tree would make the clicks below vacuous).
        compose.onAllNodesWithText("Open settings").assertCountEquals(1)
        compose.onAllNodesWithText("Later").assertCountEquals(1)
        assertEquals("[$type] nothing fires before a click", emptyList<SectionAction>(), seen)

        compose.onNodeWithText("Open settings").performClick(); compose.waitForIdle()
        assertEquals("[$type] the primary opens the host screen", listOf<SectionAction>(SectionAction.DeepLink("exampleapp://settings")), seen)

        compose.onNodeWithText("Later").performClick(); compose.waitForIdle()
        assertEquals("[$type] the secondary closes", listOf(SectionAction.DeepLink("exampleapp://settings"), SectionAction.Dismiss), seen)
    }

    @Test fun `clicking a cta_footer's buttons hands their actions to the screen`() = operate("cta_footer")

    @Test fun `clicking a sticky_footer's buttons hands their actions to the screen`() = operate("sticky_footer")
}
