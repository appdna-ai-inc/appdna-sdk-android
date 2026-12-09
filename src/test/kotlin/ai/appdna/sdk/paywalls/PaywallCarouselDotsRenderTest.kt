package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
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
 * A `carousel_cards` plan carousel draws page dots under its cards ONLY when the author turns `show_page_dots` on
 * (owner decision: the console and the reference screens draw none). Before, Android always drew them.
 *
 * Read off a real render of `PaywallSectionView` on a white page: dark ink in the band just under the cards. THE CONTROL:
 * the same carousel authored `show_page_dots: true` does draw ink there, so the band is where the dots would be.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class PaywallCarouselDotsRenderTest {
    @get:Rule val rule = createComposeRule()
    private var shot = 0

    @Before fun record() { System.setProperty("roborazzi.test.record", "true") }
    @After fun clear() { System.clearProperty("roborazzi.test.record") }

    /** Ink pixels in the 30 dp band under the lowest card. */
    private fun inkUnderCards(dots: Boolean?): Int {
        val cfg = buildMap<String, Any> { put("plan_display_style", "carousel_cards"); put("carousel_card_layout", "name_row"); put("card_gap", 12); if (dots != null) put("show_page_dots", dots) }
        val config = PaywallConfigParser.parseSinglePaywall("pw_dots", mapOf(
            "id" to "pw_dots", "name" to "dots", "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
            "plans" to listOf(
                mapOf("id" to "a", "product_id" to "p.a", "name" to "Tier one", "price" to "$1", "is_default" to true),
                mapOf("id" to "b", "product_id" to "p.b", "name" to "Tier two", "price" to "$2"),
                mapOf("id" to "c", "product_id" to "p.c", "name" to "Tier three", "price" to "$3"),
            ),
            "sections" to listOf(mapOf("id" to "pl", "type" to "plans", "config" to cfg)),
        )) ?: error("paywall did not parse")
        val section = config.sections.first { it.type == "plans" }
        rule.setContent {
            CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
                Column(Modifier.width(345.dp).background(Color.White)) {
                    PaywallSectionView(section = section, config = config, selectedPlanId = "a", isPurchasing = false,
                        onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
                }
            }
        }
        rule.waitForIdle()
        val bottom = rule.onAllNodesWithTag(TAG_CAROUSEL_NAME_ROW, useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
        val path = "build/tmp/carousel-dots/frame-${shot++}-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        rule.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame")
        val y0 = bottom.toInt() + 4; val y1 = minOf(bmp.height, y0 + 60) // boundsInRoot is in px
        var n = 0
        for (y in y0 until y1) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y); if (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF) < 600) n++
        }
        return n
    }

    @Test fun unsetDrawsNoPageDots() {
        val n = inkUnderCards(null)
        println("[g10a2] dots unset: $n ink px under the cards")
        assertEquals("page dots drawn though show_page_dots is not authored", 0, n)
    }

    @Test fun controlAuthoredDotsAreDrawn() {
        val n = inkUnderCards(true)
        println("[g10a2] dots on: $n ink px under the cards")
        assertTrue("control: show_page_dots true drew no dots", n > 20)
    }
}
