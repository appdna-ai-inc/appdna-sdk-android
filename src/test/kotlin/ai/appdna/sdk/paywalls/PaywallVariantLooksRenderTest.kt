package ai.appdna.sdk.paywalls

import ai.appdna.sdk.feedback.SurveyConfig
import ai.appdna.sdk.feedback.SurveyQuestionImageStyle
import ai.appdna.sdk.feedback.SurveyScreen
import androidx.compose.ui.geometry.Rect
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
import java.io.File

/**
 * RENDERED through the real `PaywallScreen` / `SurveyScreen` and OPERATED: a title in the row of the back / close
 * controls, a price-first grouped row with a check only on the selected row (the check follows a tap), the rating's
 * star colour with the caption under the stars, a testimonial with the avatar left of a left-aligned quote, and a survey
 * question's image as a 40dp circle. The rules are pinned by the shared fixtures `paywall_variant_looks` and
 * `survey_question_image_style`. Each test carries its control. Synthetic content. Frames under build/tmp/variant-looks/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallVariantLooksRenderTest {
    @get:Rule val compose = createComposeRule()

    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    private fun plan(id: String, label: String, price: String, default: Boolean) = mapOf<String, Any>(
        "id" to id, "product_id" to "app.synthetic.$id", "label" to label, "price_display" to price,
        "use_store_price" to false, "is_default" to default,
    )
    private val plans = listOf(plan("small", "500 credits", "\$10.00", false), plan("large", "2,000 credits", "\$25.00", true))

    private fun paywall(sections: List<Map<String, Any>>, dismiss: Map<String, Any> = mapOf("allowed" to true, "style" to "x_button"), name: String) {
        val cfg = PaywallConfigParser.parseSinglePaywall(
            "pw_var",
            mapOf("id" to "pw_var", "name" to "Variants", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                "sections" to sections, "cta" to mapOf("text" to "Continue"), "dismiss" to dismiss),
        ) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        val path = "build/tmp/variant-looks/$name.png"
        File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
    }

    private fun tagged(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
    private fun bounds(text: String): Rect = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
    private fun shown(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    // ── nav-row title ──
    @Test fun `a nav-row title sits on the close control's row and the body starts below it`() {
        paywall(listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans, "plan_display_style" to "grouped_list"))),
            mapOf("allowed" to true, "style" to "back_button", "position" to "top_left", "nav_title" to mapOf("text" to "Buy more credits", "font_weight" to "semibold")), "nav")
        val title = tagged(PaywallVariantLooks.NAV_TITLE_TAG)
        assertEquals("one nav-row title", 1, title.size)
        val t = title.first().boundsInRoot
        val close = compose.onAllNodesWithText("‹", useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        assertTrue("title ($t) is on the close control's row ($close)", kotlin.math.abs(t.center.y - close.center.y) < 8f)
        assertTrue("title is centred (${t.center.x} of 780)", kotlin.math.abs(t.center.x - 390f) < 12f)
        assertTrue("the first plan starts below the title row", bounds("500 credits").top > t.bottom)
    }

    @Test fun `CONTROL a blank nav title draws nothing`() {
        paywall(listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans))),
            mapOf("allowed" to true, "style" to "x_button", "nav_title" to mapOf("text" to "   ")), "nav-blank")
        assertEquals(0, tagged(PaywallVariantLooks.NAV_TITLE_TAG).size)
    }

    // ── price-first rows + check ──
    @Test fun `a price-first row leads with the price, only the selected row has the check, and it follows a tap`() {
        paywall(listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans, "plan_display_style" to "grouped_list",
            "row_style" to "price_first", "selection_indicator" to "check"))), name = "price-first")
        assertEquals(2, tagged(PaywallVariantLooks.PRICE_FIRST_ROW_TAG).size)
        val price = bounds("\$10.00"); val label = bounds("500 credits")
        assertTrue("the price ($price) is above the label ($label)", price.bottom <= label.top + 1f)
        assertTrue("same column: the price is not at the right", kotlin.math.abs(price.left - label.left) < 4f)
        assertEquals("one check, on the selected row", 1, tagged(PaywallVariantLooks.CHECK_INDICATOR_TAG).size)
        assertTrue(tagged(PaywallVariantLooks.CHECK_INDICATOR_TAG).first().boundsInRoot.center.y > bounds("\$10.00").bottom)
        compose.onNodeWithText("500 credits", useUnmergedTree = true).performClick()
        compose.mainClock.advanceTimeBy(300); compose.waitForIdle()
        val check = tagged(PaywallVariantLooks.CHECK_INDICATOR_TAG)
        assertEquals(1, check.size)
        assertTrue("the check moved to the tapped row", kotlin.math.abs(check.first().boundsInRoot.center.y - bounds("500 credits").center.y) < 40f)
    }

    @Test fun `CONTROL a standard grouped row keeps the price at the right and the radio`() {
        paywall(listOf(mapOf("id" to "p", "type" to "plans", "data" to mapOf("plans" to plans, "plan_display_style" to "grouped_list"))), name = "standard-row")
        assertEquals(0, tagged(PaywallVariantLooks.PRICE_FIRST_ROW_TAG).size)
        assertEquals(0, tagged(PaywallVariantLooks.CHECK_INDICATOR_TAG).size)
        assertTrue(bounds("\$10.00").left > bounds("500 credits").right)
    }

    // ── rating ──
    private fun starPixel(name: String): Int {
        val star = tagged(PaywallVariantLooks.STARS_TAG).first().boundsInRoot
        val frame = android.graphics.BitmapFactory.decodeFile("build/tmp/variant-looks/$name.png") ?: error("no frame")
        // the first star's centre
        return frame.getPixel((star.left + 20f).toInt(), star.center.y.toInt())
    }

    @Test fun `the rating draws its stars in star_color with the caption below them`() {
        paywall(listOf(mapOf("id" to "s", "type" to "social_proof", "data" to mapOf("sub_type" to "app_rating", "rating" to 5.0,
            "text" to "Loved by readers", "star_color" to "#111111", "caption_position" to "below"))), name = "rating")
        val stars = tagged(PaywallVariantLooks.STARS_TAG).first().boundsInRoot
        assertTrue("the caption is under the stars", bounds("Loved by readers").top >= stars.bottom - 1f)
        val px = starPixel("rating")
        assertTrue("a #111111 star (got ${Integer.toHexString(px)})", android.graphics.Color.red(px) < 60 && android.graphics.Color.green(px) < 60)
    }

    @Test fun `CONTROL the default rating is gold with the caption above`() {
        paywall(listOf(mapOf("id" to "s", "type" to "social_proof", "data" to mapOf("sub_type" to "app_rating", "rating" to 5.0, "text" to "Loved by readers"))), name = "rating-default")
        val stars = tagged(PaywallVariantLooks.STARS_TAG).first().boundsInRoot
        assertTrue("the caption is above the stars", bounds("Loved by readers").bottom <= stars.top + 1f)
        val px = starPixel("rating-default")
        assertTrue("a gold star (got ${Integer.toHexString(px)})", android.graphics.Color.red(px) > 200 && android.graphics.Color.blue(px) < 100)
    }

    // ── testimonial ──
    @Test fun `an avatar_leading testimonial puts the 40dp avatar left of a left-aligned quote`() {
        paywall(listOf(mapOf("id" to "t", "type" to "testimonial", "data" to mapOf("layout" to "avatar_leading",
            "quote" to "A synthetic quote that wraps onto a second line in the card.", "author_name" to "A. Reviewer"))), name = "testimonial")
        val avatar = tagged(PaywallVariantLooks.AVATAR_LEADING_TAG)
        assertEquals(1, avatar.size)
        val a = avatar.first().boundsInRoot
        val q = bounds("A synthetic quote that wraps onto a second line in the card.")
        assertEquals("40dp avatar = 80px", 80f, a.width, 2f)
        assertTrue("the avatar ($a) is left of the quote ($q)", a.right <= q.left)
        assertTrue("the author is under the quote", bounds("— A. Reviewer").top >= q.bottom - 1f)
    }

    @Test fun `CONTROL a card testimonial has no leading avatar`() {
        paywall(listOf(mapOf("id" to "t", "type" to "testimonial", "data" to mapOf("layout" to "card", "quote" to "A synthetic quote.", "author_name" to "A. Reviewer"))), name = "testimonial-card")
        assertEquals(0, tagged(PaywallVariantLooks.AVATAR_LEADING_TAG).size)
    }

    // ── survey avatar ──
    private fun survey(style: String?) {
        val q = mutableMapOf<String, Any>("id" to "q1", "type" to "yes_no", "text" to "Was it easy?", "required" to true,
            "image_url" to "https://cdn.example.com/synthetic/a.png")
        if (style != null) q["image_style"] = style
        val config = SurveyConfig.fromMap(mapOf("name" to "Probe", "survey_type" to "custom", "questions" to listOf(q),
            "trigger_rules" to mapOf("event" to "e", "frequency" to "once"),
            "appearance" to mapOf("presentation" to "fullscreen", "dismiss_allowed" to true, "show_progress" to false)))!!
        compose.setContent { SurveyScreen(config = config, onComplete = {}, onDismiss = {}, onQuestionAnswered = { _, _, _ -> }, isDark = false) }
        compose.mainClock.advanceTimeBy(2000); compose.waitForIdle()
    }

    @Test fun `a survey avatar image is a 40dp circle at the leading edge above the question`() {
        survey("avatar")
        val av = tagged(SurveyQuestionImageStyle.AVATAR_TAG)
        assertEquals(1, av.size)
        val a = av.first().boundsInRoot
        val title = bounds("Was it easy?")
        assertEquals("40dp = 80px", 80f, a.width, 2f)
        assertTrue("above the question", a.bottom <= title.top + 1f)
        assertTrue("at the leading edge: $a vs title $title", a.left <= title.left + 4f)
    }

    @Test fun `CONTROL the default survey image is the banner`() {
        survey(null)
        assertEquals(0, tagged(SurveyQuestionImageStyle.AVATAR_TAG).size)
        assertTrue(shown("Was it easy?"))
    }
}
