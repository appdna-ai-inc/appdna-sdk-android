package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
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
 * #2720 — `field_config.link_underline: false` draws a rich_text / agreement link with NO underline, through the REAL
 * renderer (`ContentBlockRendererView`), read back from the Roborazzi frame. A link drawn in pure red: its underline is
 * one horizontal red run spanning the whole label, which no row of glyph pixels comes near, so the longest red run in
 * any row tells the two apart. THE CONTROL, in the same test: the same block with the key unset draws the underline,
 * so a harness that cannot see an underline fails instead of passing. Mirrors iOS `LinkUnderlineRenderTests`.
 * Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class LinkUnderlineRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun blocks(vararg raw: Map<String, Any>): List<ContentBlock> =
        OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to raw.toList()),
        )?.config?.content_blocks ?: error("blocks did not parse")

    private val current = androidx.compose.runtime.mutableStateOf<List<ContentBlock>>(emptyList())
    private var started = false
    private fun show(list: List<ContentBlock>) {
        current.value = list
        if (!started) {
            started = true
            compose.setContent {
                MaterialTheme(colorScheme = lightColorScheme()) {
                    Box(Modifier.fillMaxSize().background(Color.White).padding(24.dp)) {
                        androidx.compose.runtime.key(current.value) {
                            ContentBlockRendererView(blocks = current.value, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private var shot = 0
    /** The longest run of red pixels in any one row of the frame. */
    private fun longestRedRun(): Int {
        val path = "build/tmp/link-underline/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        val f = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var best = 0
        for (y in 0 until f.height) {
            var run = 0
            for (x in 0 until f.width) {
                val c = f.getPixel(x, y)
                val red = android.graphics.Color.red(c) > 200 && android.graphics.Color.green(c) < 90 && android.graphics.Color.blue(c) < 90
                run = if (red) run + 1 else 0
                if (run > best) best = run
            }
        }
        return best
    }

    private val label = "[Terms of Use and Privacy](https://example.com/terms)"

    private fun richText(fc: Map<String, Any>) = mapOf(
        "id" to "rt", "type" to "rich_text", "markdown_content" to "See the $label",
        "link_color" to "#FF0000", "base_style" to mapOf("font_size" to 20, "color" to "#000000"), "field_config" to fc,
    )

    private fun agreement(fc: Map<String, Any>) = mapOf(
        "id" to "ag", "type" to "agreement", "field_id" to "ok",
        "field_config" to fc + mapOf("agreement_text" to "I accept the $label", "link_color" to "#FF0000", "text_color" to "#000000"),
    )

    @Test fun `rich_text - link_underline false draws no underline, unset draws one`() {
        show(blocks(richText(emptyMap())))
        val underlined = longestRedRun()
        show(blocks(richText(mapOf("link_underline" to false))))
        val plain = longestRedRun()
        println("[link-underline] rich_text unset=${underlined}px false=${plain}px")
        assertTrue("CONTROL: unset draws the underline as one long red run ($underlined px)", underlined >= 120)
        assertTrue("false draws no underline: the longest red run is a glyph's ($plain px vs $underlined)", plain * 3 < underlined)
    }

    @Test fun `agreement - link_underline false draws no underline, unset draws one`() {
        show(blocks(agreement(emptyMap())))
        val underlined = longestRedRun()
        show(blocks(agreement(mapOf("link_underline" to false))))
        val plain = longestRedRun()
        println("[link-underline] agreement unset=${underlined}px false=${plain}px")
        assertTrue("CONTROL: unset draws the underline as one long red run ($underlined px)", underlined >= 120)
        assertTrue("false draws no underline: the longest red run is a glyph's ($plain px vs $underlined)", plain * 3 < underlined)
    }

    @Test fun `paywall legal - link_underline false drops the underline from the drawn string`() {
        val on = ai.appdna.sdk.paywalls.buildAnnotatedStringWithLinks("See the $label", Color.Red)
        val off = ai.appdna.sdk.paywalls.buildAnnotatedStringWithLinks("See the $label", Color.Red, linkUnderline = false)
        val u = androidx.compose.ui.text.style.TextDecoration.Underline
        assertTrue("CONTROL: unset underlines the link", on.spanStyles.any { it.item.textDecoration?.contains(u) == true })
        assertTrue("false underlines nothing", off.spanStyles.none { it.item.textDecoration?.contains(u) == true })
        assertTrue("false keeps the link colour", off.spanStyles.any { it.item.color == Color.Red })
    }
}
