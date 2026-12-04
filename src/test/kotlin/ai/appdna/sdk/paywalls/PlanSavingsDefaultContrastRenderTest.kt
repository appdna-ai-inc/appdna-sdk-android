package ai.appdna.sdk.paywalls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * #2913: AN UNAUTHORED SAVINGS LINE READS AT AA ON ITS CARD. Rendered, and compared.
 *
 * `#22C55E` is 2.3:1 on white. A plans section with no `savings_text_color`, on a white page, drew an unselected
 * plan's "Save 53%" in it. The shared fixture `dto_parsing/plan_offer_colours` pins the resolver; this pins what the
 * REAL Compose plans section draws, read back as pixels, in three independent groups: the unset default on white, a
 * dark-page control that holds before and after the change, and an authored colour being drawn. Synthetic plans.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanSavingsDefaultContrastRenderTest {

    private fun config(style: String, savingsColor: String?, page: String): PaywallConfig {
        val plans = listOf(
            mapOf("product_id" to "p_annual", "label" to "Annual", "price_display" to "$39.99/year",
                "is_default" to false, "savings_text" to "Save 53%", "sort_order" to 0),
            mapOf("product_id" to "p_monthly", "label" to "Monthly", "price_display" to "$6.99/month",
                "is_default" to true, "sort_order" to 1),
        )
        val data = buildMap<String, Any> {
            put("plans", plans)
            put("show_savings", true)
            put("plan_display_style", style)
            if (savingsColor != null) put("savings_text_color", savingsColor)
        }
        val doc = mapOf(
            "id" to "pw_savings_contrast",
            "name" to "Savings contrast",
            "background" to mapOf("type" to "color", "value" to page),
            "sections" to listOf(mapOf("id" to "sec_plans", "type" to "plans", "data" to data)),
            "plans" to plans,
        )
        return PaywallConfigParser.parseSinglePaywall("pw_savings_contrast", doc) ?: error("paywall did not parse")
    }

    private fun render(config: PaywallConfig, selectedIndex: Int, name: String): ByteArray {
        val section = config.sections.first { it.type == "plans" }
        val path = "build/tmp/plan-savings-contrast/$name.png"
        File(path).parentFile?.mkdirs()
        val page = config.pageBackgroundHex()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            CompositionLocalProvider(LocalPaywallPageHex provides page) {
                Column(modifier = Modifier.fillMaxWidth().background(page?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) } ?: Color.White).padding(16.dp)) {
                    PaywallSectionView(
                        section = section,
                        config = config,
                        selectedPlanId = section.data?.plans?.get(selectedIndex)?.id,
                        isPurchasing = false,
                        onPlanSelect = {},
                        onCTATap = {},
                        onRestore = {},
                        loc = { _, fallback -> fallback },
                    )
                }
            }
        }
        val f = File(path)
        check(f.exists()) { "no frame was written to $path" }
        return f.readBytes()
    }

    @Before
    fun enableCapture() {
        System.setProperty("roborazzi.test.record", "true")
    }

    /** Pixels within [tol] levels of [hex] in a rendered frame. */
    private fun ink(png: ByteArray, hex: Int, tol: Int = 10): Int {
        val b = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size) ?: error("the frame did not decode")
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        fun near(c: Int, shift: Int) = kotlin.math.abs(((c shr shift) and 0xFF) - ((hex shr shift) and 0xFF)) <= tol
        return px.count { near(it, 16) && near(it, 8) && near(it, 0) }
    }

    private val shippedGreen = 0x22C55E
    private val readableGreen = 0x166534

    /** The unset default alone, whatever an authored colour does. [selectedIndex]: the plan selected (0 carries the line). */
    private fun assertReadableDefault(style: String, selectedIndex: Int) {
        val unset = render(config(style, null, "#FFFFFF"), selectedIndex, "${style}_unset")
        assertTrue("[$style] unset on white must not draw the 2.3:1 #22C55E: ${ink(unset, shippedGreen)}px", ink(unset, shippedGreen) < 5)
        assertTrue("[$style] unset on white must draw #166534: ${ink(unset, readableGreen)}px", ink(unset, readableGreen) > 20)
    }

    /**
     * CONTROL, true before and after the change: on a dark page the unset line IS #22C55E and the counter sees it, so
     * "no #22C55E on white" is not a line that was never drawn or a counter that sees nothing.
     */
    private fun assertDarkControl(style: String, selectedIndex: Int) {
        val dark = render(config(style, null, "#111827"), selectedIndex, "${style}_dark")
        assertTrue("[$style] dark control: ${ink(dark, shippedGreen)}px", ink(dark, shippedGreen) > 20)
        // Exact: an antialiased #22C55E edge over a dark page passes within 10 levels of #166534 (29px on radio_list, 0 exact).
        assertTrue("[$style] dark control: ${ink(dark, readableGreen, 0)}px exact", ink(dark, readableGreen, 0) < 5)
    }

    /** A separate defect: an authored colour is drawn (vertical_stack and accordion ignored it). */
    private fun assertAuthoredHonoured(style: String, selectedIndex: Int) {
        val authored = render(config(style, "#7C3C70", "#FFFFFF"), selectedIndex, "${style}_authored")
        assertTrue("[$style] savings_text_color must be drawn: ${ink(authored, 0x7C3C70)}px", ink(authored, 0x7C3C70) > 20)
    }

    @Test fun `unset reads on white - vertical_stack`() = assertReadableDefault("vertical_stack", 1)
    @Test fun `unset reads on white - radio_list`() = assertReadableDefault("radio_list", 1)
    @Test fun `unset reads on white - grid, the shared card`() = assertReadableDefault("grid", 1)

    // The accordion draws the savings line only in the expanded (selected) plan.
    @Test fun `unset reads on white - accordion`() = assertReadableDefault("accordion", 0)

    @Test fun `control dark page - vertical_stack`() = assertDarkControl("vertical_stack", 1)
    @Test fun `control dark page - radio_list`() = assertDarkControl("radio_list", 1)
    @Test fun `control dark page - grid`() = assertDarkControl("grid", 1)
    @Test fun `control dark page - accordion`() = assertDarkControl("accordion", 0)

    @Test fun `authored colour drawn - vertical_stack`() = assertAuthoredHonoured("vertical_stack", 1)
    @Test fun `authored colour drawn - radio_list`() = assertAuthoredHonoured("radio_list", 1)
    @Test fun `authored colour drawn - grid`() = assertAuthoredHonoured("grid", 1)
    @Test fun `authored colour drawn - accordion`() = assertAuthoredHonoured("accordion", 0)
}
