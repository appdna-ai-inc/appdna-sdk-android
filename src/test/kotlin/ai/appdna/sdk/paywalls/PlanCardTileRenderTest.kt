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
 * A plan CARD nobody coloured is drawn as iOS `PlanCard` draws it: selected = the brand accent at 10% over the page,
 * unselected = white at 10% over the page with a 1pt grey-30% edge. The real Compose plans section, read back as pixels.
 * It was the page's ink at 16% (selected, #D9DADC on white) and 10% (unselected, #E8E9EB), and the shared card drew no
 * unselected edge. Controls, true before and after: an authored `selected_bg_color` is drawn and seen; on a dark page
 * the unselected card is white at 10% both ways. Synthetic plans, default accent #6366F1.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class PlanCardTileRenderTest {

    private fun config(style: String, selectedBg: String?, page: String): PaywallConfig {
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
            if (selectedBg != null) put("selected_bg_color", selectedBg)
        }
        val doc = mapOf(
            "id" to "pw_card_tile",
            "name" to "Card tile",
            "background" to mapOf("type" to "color", "value" to page),
            "sections" to listOf(mapOf("id" to "sec_plans", "type" to "plans", "data" to data)),
            "plans" to plans,
            "cta" to mapOf("text" to "Go", "style" to mapOf("bg_color" to "#FF8800")),
        )
        return PaywallConfigParser.parseSinglePaywall("pw_card_tile", doc) ?: error("paywall did not parse")
    }

    private fun render(config: PaywallConfig, selectedIndex: Int, name: String): ByteArray {
        val section = config.sections.first { it.type == "plans" }
        val path = "build/tmp/plan-card-tile/$name.png"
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
        fun near(c: Int, shift: Int) = kotlin.math.abs(((c shr shift) and 0xFF) - ((hex shr shift) and 0xFF)) <= 2
        return px.count { near(it, 16) && near(it, 8) && near(it, 0) }
    }

    private fun frame(style: String, page: String) = render(config(style, null, page), 1, "${style}_${page.drop(1)}")

    private fun assertLightPage(style: String) {
        val f = frame(style, "#FFFFFF")
        assertTrue("[$style] selected: the accent at 10% (#EFF0FE): ${ink(f, 0xEFF0FE)}px", ink(f, 0xEFF0FE) > 2_000)
        assertTrue("[$style] selected: not the ink at 16% (#D9DADC): ${ink(f, 0xD9DADC)}px", ink(f, 0xD9DADC) < 500)
        assertTrue("[$style] unselected: not the ink at 10% (#E8E9EB): ${ink(f, 0xE8E9EB)}px", ink(f, 0xE8E9EB) < 500)
        assertTrue("[$style] unselected: iOS's grey-30% edge (#DDDDDF): ${ink(f, 0xDDDDDF)}px", ink(f, 0xDDDDDF) > 300)
    }

    private fun assertDarkPage(style: String) {
        val f = frame(style, "#111827")
        assertTrue("[$style dark] selected: the accent at 10% (#19203B): ${ink(f, 0x19203B)}px", ink(f, 0x19203B) > 2_000)
        assertTrue("[$style dark] unselected: white at 10% (#292F3D): ${ink(f, 0x292F3D)}px", ink(f, 0x292F3D) > 2_000)
    }

    private fun assertAuthored(style: String) {
        val frame = render(config(style, "#E4EDEA", "#FFFFFF"), 1, "${style}_authored")
        assertTrue("[$style] authored control: ${ink(frame, 0xE4EDEA)}px", ink(frame, 0xE4EDEA) > 2_000)
    }

    @Test fun `light page - vertical_stack`() = assertLightPage("vertical_stack")
    @Test fun `light page - grid`() = assertLightPage("grid")
    @Test fun `dark page - vertical_stack`() = assertDarkPage("vertical_stack")
    @Test fun `dark page - grid`() = assertDarkPage("grid")
    @Test fun `control authored - vertical_stack`() = assertAuthored("vertical_stack")
    @Test fun `control authored - grid`() = assertAuthored("grid")
}
