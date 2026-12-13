package ai.appdna.sdk.paywalls

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.isSpecified
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A `carousel_cards` / `name_row` plan card draws its two texts on the console's lines. The console draws
 * the name `lineHeight: 1.15` (26 -> 29.9; 1.5 once the section styles its `label` without a `line_height`) and the description on the page's inherited 1.5 (13 -> 19.5). Android drew
 * the name on the font's natural line and the description on Material's 24sp body line (walk r10: the card 3.6 dp
 * off the console and every section under it with it). RENDERED through the real `PaywallScreen`:
 * - the description is a THREE-line text, measured as the distance between its 2nd and 3rd line tops (a one-line
 *   Text's box ignores the line height under Robolectric, so its bounds prove nothing);
 * - the name is one line by design (`maxLines = 1`), so its line height is read back from the style the DRAWN
 *   layout received, in px per sp (mdpi).
 * THE CONTROL: the two texts are found and drawn, at the authored size (26), so the harness can see them. Synthetic copy.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-mdpi")
class NameRowPlanCardPitchRenderTest {
    @get:Rule val compose = createComposeRule()

    private val description = "Billed once a year\nCancel any time\nAll features"

    private val styledLabel = mapOf("font_size" to 26, "font_weight" to 700)

    private fun render(labelStyle: Map<String, Any>? = styledLabel, cardPadding: Int? = null, oneLine: Boolean = false) {
        val plans = listOf(
            mapOf("id" to "a", "product_id" to "app.synthetic.annual", "label" to "Tierone", "price_display" to "\$59.99",
                "use_store_price" to false, "is_default" to true, "description" to (if (oneLine) "Billed yearly" else description)),
            mapOf("id" to "b", "product_id" to "app.synthetic.monthly", "label" to "Tiertwo", "price_display" to "\$9.99",
                "use_store_price" to false, "is_default" to false, "description" to "One line"),
        )
        val doc = mapOf<String, Any>("id" to "pw_nr", "name" to "nr", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "layout" to mapOf("type" to "stack", "spacing" to 16),
            "sections" to listOf(mapOf("id" to "p", "type" to "plans",
                "data" to mapOf("plans" to plans, "plan_display_style" to "carousel_cards", "carousel_card_layout" to "name_row", "card_width" to 270)
                    + (if (cardPadding != null) mapOf("card_padding" to cardPadding) else emptyMap()),
                "style" to (if (labelStyle != null) mapOf("elements" to mapOf("label" to mapOf("text_style" to labelStyle))) else emptyMap<String, Any>()))),
            "cta" to mapOf("text" to "Continue"))
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_nr", doc) ?: error("no parse")
        compose.mainClock.autoAdvance = false
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_500)
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val node = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
        val out = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out)
        return out.firstOrNull() ?: error("no text layout for '$text'")
    }

    @Test fun theDescriptionIsOnTheInheritedLine() {
        render()
        val l = layoutOf(description)
        assertEquals(3, l.lineCount)
        val pitch = l.getLineTop(2) - l.getLineTop(1)
        println("[nr] description pitch $pitch")
        assertEquals("13 x 1.5", 19.5f, pitch, 1f)
    }

    private fun nameLine(): Float {
        val style = layoutOf("Tierone").layoutInput.style
        val size = style.fontSize.value
        assertTrue("the name's line height is set", style.lineHeight.isSpecified)
        return if (style.lineHeight.isEm) style.lineHeight.value * size else style.lineHeight.value
    }

    /**
     * The console spreads the section's `label` text style over the name's own `lineHeight: 1.15`; a style without
     * `line_height` carries it as undefined, so the name inherits the page's 1.5. RED before: 1.15 whatever was styled.
     */
    @Test fun aStyledLabelWithoutLineHeightTakesThePagesLine() {
        render()
        assertEquals("26 x 1.5", 39f, nameLine(), 0.5f)
    }

    @Test fun anUnstyledLabelKeepsTheNamesOwnLine() {
        render(labelStyle = null)
        // unstyled, the name is the default 26 on its own 1.15
        assertEquals("26 x 1.15", 29.9f, nameLine(), 0.5f)
    }

    @Test fun anAuthoredLineHeightWins() {
        render(labelStyle = styledLabel + ("line_height" to 1.2))
        assertEquals("26 x 1.2", 31.2f, nameLine(), 0.5f)
    }

    /**
     * The card is the console's border box: 2 + card_padding + name line + 6 + description line + card_padding + 2.
     * Styled label: 2 + 12 + 39 + 6 + 19.5 + 12 + 2 = 92.5; unstyled: 2 + 12 + 29.9 + 6 + 19.5 + 12 + 2 = 83.4.
     * RED before: the border drew inside the padding and the name on 1.15 for both (79.4).
     */
    @Test fun theCardIsTheConsolesBorderBox() {
        render(cardPadding = 12, oneLine = true)
        val styled = compose.onAllNodesWithTag(TAG_CAROUSEL_NAME_ROW, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
        println("[nr] styled card $styled")
        assertEquals("styled: 92.5", 92.5f, styled, 1.5f)
    }

    @Test fun theUnstyledCardIsTheConsolesBorderBox() {
        render(labelStyle = null, cardPadding = 12, oneLine = true)
        val plain = compose.onAllNodesWithTag(TAG_CAROUSEL_NAME_ROW, useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().let { (it.bottom - it.top).value }
        println("[nr] plain card $plain")
        assertEquals("unstyled: 83.4", 83.4f, plain, 1.5f)
    }

    @Test fun controlTheNameDrawsAtItsAuthoredSize() {
        render()
        assertEquals(26f, layoutOf("Tierone").layoutInput.style.fontSize.value, 0.01f)
        assertEquals(1, layoutOf("Tierone").lineCount)
    }
}
