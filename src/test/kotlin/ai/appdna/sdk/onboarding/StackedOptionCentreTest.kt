package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2516 — a stacked select option with an authored `option_height` centres its label in the card, as iOS and the
 * console do. Before, the min-height sat on the Card only and the Row inside was as tall as its text, so the label and
 * radio hugged the card's TOP (every generated question on the api34 walk of 2026-11-30). Measured through the real
 * `ContentBlockRendererView`: the title's centre must sit on the card's centre. The control is an option with NO
 * option_height, whose card hugs its content, so both centres agree there by construction — the harness can see a
 * centred option, and the 64dp case is what proves the fix.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class StackedOptionCentreTest {
    @get:Rule val rule = createComposeRule()

    private fun select(optionHeight: Int?): ContentBlock =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "question", "content_blocks" to listOf(buildMap<String, Any> {
            put("id", "sel"); put("type", "input_select"); put("field_id", "pick")
            put("field_config", buildMap<String, Any> { put("display_style", "stacked"); if (optionHeight != null) put("option_height", optionHeight) })
            put("field_options", listOf(mapOf("id" to "a", "label" to "Gut instinct"), mapOf("id" to "b", "label" to "Logic & data")))
        })))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    /** (card centre − title centre) in dp, and the card's height. */
    private fun offset(optionHeight: Int?): Pair<Dp, Dp> {
        rule.setContent { ContentBlockRendererView(blocks = listOf(select(optionHeight)), onAction = {}, toggleValues = mutableMapOf()) }
        val card = rule.onNodeWithTag("option.0.row.bg", useUnmergedTree = true).getBoundsInRoot()
        val title = rule.onNodeWithTag("option.0.title", useUnmergedTree = true).getBoundsInRoot()
        val cardMid = (card.top + card.bottom) / 2
        val titleMid = (title.top + title.bottom) / 2
        return (cardMid - titleMid) to (card.bottom - card.top)
    }

    @Test
    fun `a 64dp option centres its label in the card`() {
        val (off, h) = offset(64)
        println("[2516] option_height=64 card=$h centre offset=$off")
        assertTrue("the card did not take option_height: $h", h >= 63.dp)
        assertTrue("the label is not centred in a 64dp card (offset $off)", off.value in -1.5f..1.5f)
    }

    @Test
    fun `control - an option with no option_height is centred by construction`() {
        val (off, h) = offset(null)
        println("[2516] option_height=none card=$h centre offset=$off")
        assertTrue("control: a content-sized card's label is centred (offset $off)", off.value in -1.5f..1.5f)
    }
}
