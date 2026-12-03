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
import org.junit.Assert.assertFalse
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
 * REAL Compose plans section draws, in each layout that draws a savings line:
 *
 *     unset      no savings_text_color
 *     expected   savings_text_color #166534, the ladder's answer on a white page with the default indigo accent
 *     shipped    savings_text_color #22C55E, what every layout drew before
 *
 * unset == expected: the default drawn is the readable one. unset != shipped: the harness can SEE the old green, so
 * the first comparison is not two blank frames agreeing. On a dark page the default stays #22C55E (nothing that read
 * before moves). Synthetic plans.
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

    /** The Annual plan carries the savings line; [selectedIndex] picks which plan is selected while it is drawn. */
    private fun assertReadableDefault(style: String, selectedIndex: Int) {
        val unset = render(config(style, null, "#FFFFFF"), selectedIndex, "${style}_unset")
        val expected = render(config(style, "#166534", "#FFFFFF"), selectedIndex, "${style}_expected")
        val shipped = render(config(style, "#22C55E", "#FFFFFF"), selectedIndex, "${style}_shipped")
        assertFalse("[$style] negative control: the harness must SEE the old #22C55E as different", expected.contentEquals(shipped))
        assertFalse("[$style] the unauthored savings line must not be the 2.3:1 #22C55E on a white page", unset.contentEquals(shipped))
        assertTrue("[$style] the unauthored savings line must be the readable #166534, to the pixel", unset.contentEquals(expected))
    }

    @Test fun `vertical_stack - an unselected plan's savings line reads on a white page`() = assertReadableDefault("vertical_stack", 1)

    @Test fun `radio_list - an unselected plan's savings line reads on a white page`() = assertReadableDefault("radio_list", 1)

    @Test fun `grid (the shared card) - an unselected plan's savings line reads on a white page`() = assertReadableDefault("grid", 1)

    /** The accordion draws the savings line only in the expanded (selected) plan. */
    @Test fun `accordion - the expanded plan's savings line reads on a white page`() = assertReadableDefault("accordion", 0)

    @Test
    fun `on a dark page the unauthored savings line stays #22C55E`() {
        val unset = render(config("vertical_stack", null, "#111827"), 1, "dark_unset")
        val green = render(config("vertical_stack", "#22C55E", "#111827"), 1, "dark_green")
        val dark = render(config("vertical_stack", "#166534", "#111827"), 1, "dark_darkgreen")
        assertFalse("negative control", green.contentEquals(dark))
        assertTrue("a dark card keeps the #22C55E that already read there", unset.contentEquals(green))
    }
}
