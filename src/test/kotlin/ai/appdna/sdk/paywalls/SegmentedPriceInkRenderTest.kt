package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A `segmented_toggle` draws the selected plan's price on the PAGE, under the control. It was white whatever the page,
 * so a light page showed no price. Pixels of the area under the control (no plan carries a badge), synthetic plans.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SegmentedPriceInkRenderTest {
    private data class Ink(val dark: Int, val light: Int, val red: Int, val blue: Int, val controlInk: Int)

    /**
     * [plansInSection] puts the plans where the console publishes them, in the section's own `config.plans` (the lesson of an earlier price fix:
     * a fix that reads only the root `plans` reaches no real paywall); otherwise they are the legacy root `plans`.
     */
    private fun ink(page: String, planColor: String? = null, styleColor: String? = null, plansInSection: Boolean = false): Ink {
        val plan = mapOf("id" to "p_month", "label" to "Monthly", "price_display" to "$9.99", "period" to "month",
            "is_default" to true) + (planColor?.let { mapOf("price_color" to it) } ?: emptyMap())
        val plans = listOf(plan, mapOf("id" to "p_year", "label" to "Annual", "price_display" to "$49.99", "period" to "year"))
        val section = (if (plansInSection) mapOf("id" to "s", "type" to "plans", "config" to mapOf("plan_display_style" to "segmented_toggle", "plans" to plans))
            else mapOf("id" to "s", "type" to "plans", "data" to mapOf("plan_display_style" to "segmented_toggle"))) +
            (styleColor?.let { mapOf("style" to mapOf("elements" to mapOf("price" to mapOf("text_style" to mapOf("color" to it))))) } ?: emptyMap())
        val config = PaywallConfigParser.parseSinglePaywall("pw", mapOf(
            "id" to "pw", "name" to "seg",
            "layout" to mapOf("type" to "stack", "background" to mapOf("type" to "color", "value" to page), "sections" to listOf(section)),
        ) + (if (plansInSection) emptyMap() else mapOf("plans" to plans))) ?: error("did not parse")
        val f = File("build/tmp/segmented-price/${page.drop(1)}-$planColor-$styleColor-$plansInSection.png")
        f.parentFile.mkdirs(); f.delete()
        captureRoboImage(f.path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Column(Modifier.fillMaxWidth().background(Color(android.graphics.Color.parseColor(page))).padding(16.dp)) {
                PaywallSectionView(section = config.sections.first(), config = config, selectedPlanId = "p_month", isPurchasing = false,
                    onPlanSelect = {}, onCTATap = {}, onRestore = {}, loc = { _, fallback -> fallback })
            }
        }
        val img = android.graphics.BitmapFactory.decodeFile(f.path) ?: error("no frame")
        var dark = 0; var light = 0; var red = 0; var blue = 0; var control = 0
        val split = (img.height * 0.62).toInt()
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val c = img.getPixel(x, y); val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255
            val lum = 0.2126 * r + 0.7152 * g + 0.0722 * b
            if (y < split) { if (lum < 115) control++ ; continue }
            if (r > 200 && g < 60 && b < 60) red++
            if (b > 200 && r < 60 && g < 60) blue++
            if (lum < 115) dark++
            if (lum > 190) light++
        }
        return Ink(dark, light, red, blue, control).also { println("SEGPRICE page=$page plan=$planColor style=$styleColor split=$split/${img.height} $it") }
    }

    @Test fun `a light page draws the price in dark ink`() {
        val i = ink("#FFFFFF")
        assertTrue("the price must be legible on white, $i", i.dark > 150)
        assertTrue("control: the harness sees the plan name above, $i", i.controlInk > 100)
    }

    @Test fun `a dark page draws the price in light ink`() {
        val i = ink("#111827"); assertTrue("$i", i.light > 150)
    }

    @Test fun `an authored price style colour wins on a light page`() {
        val i = ink("#FFFFFF", styleColor = "#FF0000"); assertTrue("$i", i.red > 100); assertEquals("$i", 0, i.blue)
    }

    @Test fun `the published shape, plans in the section's config, draws the price in dark ink on a light page`() {
        val i = ink("#FFFFFF", plansInSection = true)
        assertTrue("the price must be legible on white, $i", i.dark > 150)
        assertTrue("control: the harness sees the plan names above, so the section's own plans were drawn, $i", i.controlInk > 100)
    }
}
