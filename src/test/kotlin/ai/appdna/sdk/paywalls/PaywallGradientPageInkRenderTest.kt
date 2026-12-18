package ai.appdna.sdk.paywalls

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3501: a paywall painted with a GRADIENT, by the REAL [PaywallScreen] (which paints the gradient itself). A painted
 * page was read as unknown and unknown takes light ink, so on a pale gradient the unauthored header title and the
 * segmented price line were white on near-white. A gradient whose every stop is light is now read as its darkest stop
 * (`PaywallPageInk`), so both are dark; a gradient with a dark stop keeps light ink.
 * RED before: the pale gradient drew both in white (0 dark pixels in their frames).
 * THE CONTROLS: a white flat page draws both dark (the harness sees dark ink in these frames), and a dark gradient
 * still draws them light. iOS twin `PaywallGradientPageInkRenderTests`; rule pinned by
 * `dto_parsing/paywall_page_ink_on_gradient`. Synthetic content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PaywallGradientPageInkRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun gradient(vararg stops: String) = mapOf("type" to "gradient", "gradient" to mapOf("type" to "linear", "angle" to 180,
        "stops" to stops.mapIndexed { i, c -> mapOf("color" to c, "position" to i * 100 / (stops.size - 1)) }))

    private fun render(background: Map<String, Any>) {
        val plans = listOf(
            mapOf("id" to "m", "product_id" to "app.synthetic.month", "label" to "Monthly", "price_display" to "\$9.99", "period" to "month",
                "use_store_price" to false, "is_default" to true),
            mapOf("id" to "y", "product_id" to "app.synthetic.year", "label" to "Annual", "price_display" to "\$59.99", "period" to "year",
                "use_store_price" to false),
        )
        val cfg = PaywallConfigParser.parseSinglePaywall("pw_grad", mapOf(
            "id" to "pw_grad", "name" to "Gradient",
            "layout" to mapOf("type" to "stack", "background" to background, "sections" to listOf(
                mapOf("id" to "h", "type" to "header", "data" to mapOf("title" to "Synthetic heading")),
                mapOf("id" to "p", "type" to "plans", "config" to mapOf("plan_display_style" to "segmented_toggle", "plans" to plans)),
            )),
            "cta" to mapOf("text" to "Continue"),
        )) ?: error("paywall did not parse")
        compose.setContent { PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {}) }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    /** (dark, light) pixel counts in a node's frame, captured through Roborazzi as the segment-contents test does. */
    private fun ink(name: String, byTag: String? = null, byText: String? = null): Pair<Int, Int> {
        val path = "build/tmp/gradient-page-ink/$name-${System.nanoTime()}.png"
        java.io.File(path).parentFile?.mkdirs()
        val node = if (byTag != null) compose.onNodeWithTag(byTag, useUnmergedTree = true) else compose.onNodeWithText(byText!!, useUnmergedTree = true)
        node.captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame for $name")
        var dark = 0; var light = 0
        for (x in 0 until bmp.width) for (y in 0 until bmp.height) {
            val c = bmp.getPixel(x, y)
            val l = 0.2126 * android.graphics.Color.red(c) + 0.7152 * android.graphics.Color.green(c) + 0.0722 * android.graphics.Color.blue(c)
            if (l < 90) dark++
            if (l > 245) light++
        }
        println("[gradient-page-ink] android $name dark=$dark light=$light")
        return dark to light
    }

    private fun title(case: String) = ink("$case-title", byText = "Synthetic heading")
    private fun price(case: String) = ink("$case-price", byTag = SEGMENTED_PRICE_LINE_TAG)

    @Test fun aPaleGradientDrawsUnauthoredTextDark() {
        render(gradient("#F0FDF4", "#DCFCE7"))
        val t = title("pale"); val p = price("pale")
        assertTrue("the heading is dark ink on a pale gradient ($t)", t.first > 50)
        assertTrue("the price line is dark ink on a pale gradient ($p)", p.first > 50)
    }

    @Test fun aPaleLegacyColorsGradientDrawsUnauthoredTextDark() {
        render(mapOf("type" to "gradient", "colors" to listOf("#FFFFFF", "#F3F4F6")))
        assertTrue(price("legacy").first > 50)
    }

    @Test fun controlAWhiteFlatPageDrawsTheSameDarkInk() {
        render(mapOf("type" to "color", "value" to "#FFFFFF"))
        assertTrue("the harness sees dark ink in the heading frame", title("white").first > 50)
        assertTrue("the harness sees dark ink in the price frame", price("white").first > 50)
    }

    @Test fun controlADarkGradientKeepsLightInk() {
        render(gradient("#1E1B4B", "#4C1D95"))
        val t = title("dark"); val p = price("dark")
        assertTrue("the heading is light ink on a dark gradient ($t)", t.second > 50)
        assertTrue("the price line is light ink on a dark gradient ($p)", p.second > 50)
    }
}
