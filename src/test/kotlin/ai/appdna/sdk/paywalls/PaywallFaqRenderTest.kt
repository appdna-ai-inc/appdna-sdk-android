package ai.appdna.sdk.paywalls

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2433 — RENDERED through the real [PaywallScreen]: a `faq` section draws its questions, `expand_first` opens the first
 * answer, and TAPPING a question toggles its answer (operated, Rule 24). Control: a paywall without the section draws
 * no question rows. Synthetic content; frames under build/tmp/paywall-faq/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallFaqRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun paywall(withFaq: Boolean): PaywallConfig {
        val sections = mutableListOf<Map<String, Any>>(mapOf("id" to "h", "type" to "header", "config" to mapOf("title" to "Go Pro")))
        if (withFaq) sections += mapOf("id" to "f", "type" to "faq", "config" to mapOf(
            "title" to "Questions", "expand_first" to true,
            "faq_items" to listOf(
                mapOf("question" to "Can I cancel anytime?", "answer" to "Yes, from your store settings."),
                mapOf("question" to "When am I charged?", "answer" to "When the free trial ends."),
                mapOf("question" to "   ", "answer" to "dropped"),
            ),
        ))
        return PaywallConfigParser.parseSinglePaywall("pw_faq", mapOf(
            "id" to "pw_faq", "name" to "FAQ",
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to "#FFFFFF"), "sections" to sections),
        ))!!
    }

    private fun show(withFaq: Boolean) {
        val cfg = paywall(withFaq)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
            }
        }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    private fun snap(name: String) {
        val path = "build/tmp/paywall-faq/$name.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    @Test fun theFaqOpensTheFirstAnswerAndATapTogglesEachRow() {
        show(true)
        snap("faq-open")
        assertEquals("two questions (the blank one is dropped)", 2, compose.onAllNodesWithTag(PaywallFaqTags.QUESTION).fetchSemanticsNodes().size)
        compose.onNodeWithText("Questions").assertExists()
        compose.onNodeWithText("Yes, from your store settings.").assertExists()
        assertEquals(0, compose.onAllNodesWithText("When the free trial ends.").fetchSemanticsNodes().size)

        compose.onNodeWithText("When am I charged?").performClick(); compose.mainClock.advanceTimeBy(600); compose.waitForIdle()
        compose.onNodeWithText("When the free trial ends.").assertExists()
        val q = compose.onNodeWithText("When am I charged?").fetchSemanticsNode().boundsInRoot
        val a = compose.onNodeWithText("When the free trial ends.").fetchSemanticsNode().boundsInRoot
        assertTrue("the answer $a sits under its question $q", a.top >= q.bottom - 1)
        snap("faq-second-open")

        compose.onNodeWithText("Can I cancel anytime?").performClick(); compose.mainClock.advanceTimeBy(600); compose.waitForIdle()
        assertEquals("a second tap closes the first", 0, compose.onAllNodesWithText("Yes, from your store settings.").fetchSemanticsNodes().size)
    }

    @Test fun controlWithoutTheSectionNoQuestionRows() {
        show(false)
        assertEquals(0, compose.onAllNodesWithTag(PaywallFaqTags.QUESTION).fetchSemanticsNodes().size)
        compose.onNodeWithText("Go Pro").assertExists()
    }
}
