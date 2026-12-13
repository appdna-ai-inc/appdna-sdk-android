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
 * #2914: AN UNAUTHORED TRIAL LINE READS AT AA ON A LIGHT CARD. The real Compose plans section, read back as pixels, with
 * a light orange accent (#FF8800, 2.4:1 on white), in the layouts that draw the line in the trial colour: the unset
 * default on white, a dark-page control that holds before and after, and an authored colour being drawn. The shared
 * fixture `dto_parsing/plan_offer_colours` pins the resolver. Synthetic plans.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanTrialDefaultContrastRenderTest {

    private fun config(style: String, trialColor: String?, page: String): PaywallConfig {
        val plans = listOf(
            mapOf("product_id" to "p_annual", "label" to "Annual", "price_display" to "$39.99/year",
                "is_default" to false, "trial" to mapOf("duration_days" to 7, "label" to "7-day free trial"), "sort_order" to 0),
            mapOf("product_id" to "p_monthly", "label" to "Monthly", "price_display" to "$6.99/month",
                "is_default" to true, "sort_order" to 1),
        )
        val data = buildMap<String, Any> {
            put("plans", plans)
            put("plan_display_style", style)
            put("selected_border_color", "#1E40AF") // the selection must not be drawn in the accent being counted
            if (trialColor != null) put("trial_text_color", trialColor)
        }
        val doc = mapOf(
            "id" to "pw_trial_contrast",
            "name" to "Trial contrast",
            "background" to mapOf("type" to "color", "value" to page),
            "sections" to listOf(mapOf("id" to "sec_plans", "type" to "plans", "data" to data)),
            "plans" to plans,
            "cta" to mapOf("text" to "Go", "style" to mapOf("bg_color" to "#FF8800")),
        )
        return PaywallConfigParser.parseSinglePaywall("pw_trial_contrast", doc) ?: error("paywall did not parse")
    }

    private fun render(config: PaywallConfig, selectedIndex: Int, name: String): ByteArray {
        val section = config.sections.first { it.type == "plans" }
        val path = "build/tmp/plan-trial-contrast/$name.png"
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

    /** Pixels within a few levels of [hex] in a rendered frame. */
    private fun ink(png: ByteArray, hex: Int): Int {
        val b = android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size) ?: error("the frame did not decode")
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        fun near(c: Int, shift: Int) = kotlin.math.abs(((c shr shift) and 0xFF) - ((hex shr shift) and 0xFF)) <= 10
        return px.count { near(it, 16) && near(it, 8) && near(it, 0) }
    }

    private val accent = 0xFF8800

    /** The accent darkened for the card each layout draws: #E7E8E9 for a card, the white page for a clear row. */
    private fun darkened(style: String) = if (style == "radio_list") "#B35F00" else "#9E5400"

    private fun assertReadableDefault(style: String) {
        val hex = darkened(style)
        val unset = render(config(style, null, "#FFFFFF"), 1, "${style}_unset")
        assertTrue("[$style] unset on white must not draw the 2.4:1 accent: ${ink(unset, accent)}px", ink(unset, accent) < 5)
        val n = ink(unset, hex.removePrefix("#").toInt(16))
        assertTrue("[$style] unset on white must draw $hex: ${n}px", n > 20)
    }

    /** CONTROL, true before and after: on a dark page the unset line is the accent and the counter sees it. */
    private fun assertDarkControl(style: String) {
        val dark = render(config(style, null, "#111827"), 1, "${style}_dark")
        assertTrue("[$style] dark control: ${ink(dark, accent)}px", ink(dark, accent) > 20)
    }

    private fun assertAuthoredDrawn(style: String) {
        val authored = render(config(style, "#7C3C70", "#FFFFFF"), 1, "${style}_authored")
        assertTrue("[$style] trial_text_color must be drawn: ${ink(authored, 0x7C3C70)}px", ink(authored, 0x7C3C70) > 20)
    }

    @Test fun `unset reads on white - vertical_stack`() = assertReadableDefault("vertical_stack")
    @Test fun `unset reads on white - radio_list`() = assertReadableDefault("radio_list")
    @Test fun `unset reads on white - grid, the shared card`() = assertReadableDefault("grid")
    @Test fun `control dark page - vertical_stack`() = assertDarkControl("vertical_stack")
    @Test fun `control dark page - radio_list`() = assertDarkControl("radio_list")
    @Test fun `control dark page - grid`() = assertDarkControl("grid")
    @Test fun `authored colour drawn - vertical_stack`() = assertAuthoredDrawn("vertical_stack")
    @Test fun `authored colour drawn - radio_list`() = assertAuthoredDrawn("radio_list")
    @Test fun `authored colour drawn - grid`() = assertAuthoredDrawn("grid")
}
