package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * flows10 v12 card looks (#2739–#2742) drawn by the REAL renderer (`ContentBlockRendererView`) and read back from the
 * Roborazzi frame. Every test keeps its control in the same test: the same block with nothing authored draws what it
 * always drew, so a harness that cannot see the look fails rather than passes. Synthetic data only. Mirrors iOS
 * `Flows10V12CardsRenderTests` and the console's `*-v12` tests.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class Flows10V12CardsRenderTest {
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
                    Box(Modifier.fillMaxSize().background(Color.White)) {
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
    private fun frame(): android.graphics.Bitmap {
        val path = "build/tmp/flows10-v12-cards/${shot++}.png"
        java.io.File(path).parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        return android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
    }

    private fun isMagenta(c: Int) =
        android.graphics.Color.red(c) > 220 && android.graphics.Color.green(c) < 50 && android.graphics.Color.blue(c) > 220
    private fun isCyan(c: Int) =
        android.graphics.Color.red(c) < 50 && android.graphics.Color.green(c) > 200 && android.graphics.Color.blue(c) > 200

    /** The bounding box (px) of the pixels `test` accepts, or null. */
    private fun box(f: android.graphics.Bitmap, test: (Int) -> Boolean): android.graphics.Rect? {
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until f.height) for (x in 0 until f.width) if (test(f.getPixel(x, y))) {
            l = minOf(l, x); t = minOf(t, y); r = maxOf(r, x); b = maxOf(b, y)
        }
        return if (r < 0) null else android.graphics.Rect(l, t, r, b)
    }

    private val density get() = compose.density.density

    // ── #2739 carousel peek ────────────────────────────────────────────────

    private fun page(id: String, hex: String): Map<String, Any> =
        mapOf("id" to id, "type" to "stack", "height" to 100, "block_style" to mapOf("background_color" to hex), "children" to emptyList<Any>())

    private fun carousel(fc: Map<String, Any>): Map<String, Any> = mapOf(
        "id" to "car", "type" to "carousel", "height" to 100, "field_config" to fc,
        "children" to listOf(page("p1", "#FF00FF"), page("p2", "#00FFFF"), page("p3", "#00FFFF")),
    )

    @Test
    fun aCarouselWithPeekShowsTheNextCardAtTheTrailingEdge() {
        show(blocks(carousel(emptyMap())))
        val before = frame()
        val full = box(before, ::isMagenta)
        assertNotNull("control: the first page is drawn", full)
        assertNull("control: no second page in view", box(before, ::isCyan))

        show(blocks(carousel(mapOf("peek" to 40, "spacing" to 10, "show_indicators" to false))))
        val f = frame()
        val first = box(f, ::isMagenta) ?: error("no first page")
        val next = box(f, ::isCyan) ?: error("the next page does not peek")
        assertEquals("the first page is 50dp narrower", (full!!.width() - 50 * density), first.width().toFloat(), 3 * density)
        assertEquals("the next page starts 10dp after it", 10 * density, (next.left - first.right).toFloat(), 3 * density)
        assertEquals("…and 40dp of it shows", 40 * density, (next.width()).toFloat(), 3 * density)
    }
}
