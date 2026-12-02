package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A `minimal` testimonial through the real `PaywallScreen`: the quote, then "— name" on its own line under it, as iOS
 * and the console draw it. The name used to be appended to the quote's own text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class MinimalTestimonialAuthorLineTest {
    @get:Rule val compose = createComposeRule()

    private val quote = "A short synthetic quote about the app."

    private fun render(layout: String) {
        val config = PaywallConfigParser.parseSinglePaywall(
            "pw_t",
            mapOf(
                "id" to "pw_t", "name" to "t",
                "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to listOf(mapOf("id" to "q", "type" to "testimonial", "data" to mapOf(
                    "quote" to quote, "author_name" to "Sample_12", "layout" to layout,
                ))),
                "cta" to mapOf("text" to "Continue"),
            ),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = config, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.waitForIdle()
    }

    @Test fun `the quote is drawn on its own, without the name appended`() {
        render("minimal")
        assertEquals(1, compose.onAllNodes(hasText(quote)).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodes(hasText("Sample_12", substring = true).and(hasText(quote, substring = true))).fetchSemanticsNodes().size)
    }

    @Test fun `the name is its own line, under the quote`() {
        render("minimal")
        val q = compose.onAllNodes(hasText(quote)).fetchSemanticsNodes().single().boundsInRoot
        val a = compose.onAllNodes(hasTestTag(TESTIMONIAL_MINIMAL_AUTHOR_TAG)).fetchSemanticsNodes().single()
        assertEquals(listOf("— Sample_12"), a.config[androidx.compose.ui.semantics.SemanticsProperties.Text].map { it.text })
        assertTrue("author top ${a.boundsInRoot.top} must sit below the quote bottom ${q.bottom}", a.boundsInRoot.top >= q.bottom)
    }

    /** Control: the harness sees a separate author node on a layout that has always drawn one. */
    @Test fun `the control - the quote layout draws the name as its own node`() {
        render("quote")
        assertEquals(1, compose.onAllNodes(hasText("Sample_12")).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodes(hasText(quote)).fetchSemanticsNodes().size)
    }
}
