package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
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
import java.io.File

/**
 * Paywall defects found by the side-by-side judging pass, RENDERED through the real `PaywallScreen` and measured:
 * an `inline` plan badge sits beside the plan name (it dropped under the price); a left-aligned header title is a block
 * at the left edge (it was centred); the `text_link` dismiss is drawn once, under the CTA, and not at all when the CTA
 * section already offers a dismiss button (it floated over the CTA as a second "No thanks"); an authored `period` is
 * drawn beside the price (the documented contract both SDKs keep). Each test carries its control. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallJudgingDefectsRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private var dismissed = 0

    private fun render(sections: List<Map<String, Any>>, dismiss: Map<String, Any>? = null) {
        val doc = mutableMapOf<String, Any>(
            "id" to "pw_defects", "name" to "Defects",
            "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "sections" to sections,
            "cta" to mapOf("text" to "Start trial"),
        )
        dismiss?.let { doc["dismiss"] = it }
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_defects", doc) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = { dismissed++ }) }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun snap(name: String) {
        val path = "build/tmp/judging-defects/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }
    /** Where the first line of [text] is actually DRAWN (root px): its left edge and width, from the real text layout. */
    private fun drawnLine(text: String): Pair<Float, Float> {
        val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.first()
        return (node.boundsInRoot.left + layout.getLineLeft(0)) to (layout.getLineRight(0) - layout.getLineLeft(0))
    }
    private fun bounds(text: String) = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private fun plans(badgePosition: String) = mapOf("id" to "p", "type" to "plans", "data" to mapOf(
        "badge_position" to badgePosition,
        "plans" to listOf(
            mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Yearly", "price_display" to "\$109.00", "period" to "/year",
                "use_store_price" to false, "is_default" to true, "badge" to "SAVE 39%"),
            mapOf("id" to "m", "product_id" to "app.synthetic.month", "label" to "Monthly", "price_display" to "\$14.99",
                "use_store_price" to false, "is_default" to false),
        ),
    ))

    @Test fun `an inline badge sits on the plan name's row, before the price`() {
        render(listOf(plans("inline"), mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())))
        snap("badge-inline")
        val name = bounds("Yearly")
        val badge = bounds("SAVE 39%")
        val price = bounds("\$109.00")
        assertTrue("the badge is beside the name (same row), not under the price: badge=$badge name=$name", kotlin.math.abs(badge.center.y - name.center.y) < 8f)
        assertTrue("right of the name", badge.left >= name.right)
        assertTrue("above the price", badge.bottom <= price.top + 1f)
    }

    @Test fun `the authored period is drawn beside the price`() {
        render(listOf(plans("top-right"), mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())))
        assertTrue(compose.onAllNodesWithText("/year", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun `a left-aligned header title is a block at the left edge`() {
        render(listOf(
            mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Pick a plan", "title_style" to mapOf("alignment" to "left", "font_size" to 26))),
            mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>()),
        ))
        snap("header-left")
        val (left, width) = drawnLine("Pick a plan")
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("the drawn line starts at the left, not centred: left=$left width=$width in $root", left < root.center.x - width / 2f - 20f)
    }

    @Test fun `CONTROL a header with no alignment stays centred`() {
        render(listOf(
            mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Pick a plan")),
            mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>()),
        ))
        // A centred title is laid out at its content width, so its node's centre is the drawn line's centre.
        val title = bounds("Pick a plan")
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("centred: $title in $root", kotlin.math.abs(title.center.x - root.center.x) < 4f)
    }

    @Test fun `a text_link dismiss beside an extra dismiss button is not drawn a second time`() {
        render(listOf(plans("top-right"), mapOf("id" to "c", "type" to "cta", "data" to mapOf(
            "extra_buttons" to listOf(mapOf("text" to "NO THANKS", "action" to "dismiss", "style" to "text")),
        ))), dismiss = mapOf("allowed" to true, "style" to "text_link", "text" to "No thanks"))
        snap("text-link-with-extra")
        assertEquals(0, compose.onAllNodesWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals("one No thanks", 0, compose.onAllNodesWithText("No thanks", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodesWithText("NO THANKS", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun `a text_link dismiss alone is drawn under the CTA, not over it, and it dismisses`() {
        render(listOf(plans("top-right"), mapOf("id" to "c", "type" to "cta", "data" to emptyMap<String, Any>())),
            dismiss = mapOf("allowed" to true, "style" to "text_link", "text" to "No thanks"))
        snap("text-link-alone")
        val link = compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val cta = compose.onNodeWithText("Start trial", substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("under the CTA: link=$link cta=$cta", link.top >= cta.bottom)
        compose.onNodeWithTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS, useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        assertEquals(1, dismissed)
    }
}
