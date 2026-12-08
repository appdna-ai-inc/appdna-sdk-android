package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.core.IconReference
import ai.appdna.sdk.core.iconVector
import ai.appdna.sdk.paywalls.countPixels
import ai.appdna.sdk.paywalls.roboBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2983: an onboarding icon block naming a Lucide glyph draws it as the onboarding console does: an OUTLINE (Lucide's own
 * look, and the source screen's), except the silhouettes the console fills (`lucide-solid.ts`). Android drew the FILLED
 * Material twin of every name, so a lock, an eye or a pencil was a solid black shape.
 *
 * Rendered through the real `OnboardingStepView` (which provides the rule) and compared by ink with the two Material
 * glyphs drawn alongside at the same size: the step's lock matches the outlined lock, not the filled one. CONTROLS: a
 * solid name (heart) still matches the FILLED heart, so the rule is not "outline everything"; the two references differ
 * by far more than the tolerance, so the harness can tell them apart; and outside an onboarding step (no provider) the
 * resolver keeps the filled glyph, so paywalls and messages are unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class LucideOutlineIconRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun ink(tag: String) =
        compose.onNodeWithTag(tag).roboBitmap("lucide-outline").countPixels { r, g, b -> r < 100 && g < 100 && b < 100 }

    /** Ink of the step's icon, the filled reference and the outlined reference, all at 96dp. */
    private fun measure(name: String, filled: ImageVector, outlined: ImageVector): Triple<Int, Int, Int> {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "content",
                "config" to mapOf(
                    "content_blocks" to listOf(
                        mapOf("id" to "i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to name, "color" to "#000000"), "icon_size" to 96),
                    ),
                ),
            ),
        )!!
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                Box(Modifier.size(393.dp, 300.dp).background(Color.White).testTag("step")) {
                    OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {})
                }
                Box(Modifier.background(Color.White).testTag("filled")) { Icon(filled, null, Modifier.size(96.dp), tint = Color.Black) }
                Box(Modifier.background(Color.White).testTag("outlined")) { Icon(outlined, null, Modifier.size(96.dp), tint = Color.Black) }
            }
        }
        compose.waitForIdle()
        return Triple(ink("step"), ink("filled"), ink("outlined"))
    }

    private fun near(a: Int, b: Int) = kotlin.math.abs(a - b) <= maxOf(40, b / 10)

    @Test fun lucideLockInAStepDrawsAnOutline() {
        val (step, filled, outlined) = measure("lock", Icons.Filled.Lock, Icons.Outlined.Lock)
        assertTrue("the references differ (filled $filled, outlined $outlined)", filled > outlined * 3 / 2)
        // Lucide's own lock (thin strokes): far less ink than the filled lock, about an outline's worth
        assertTrue("the step's lock is an outline (step $step, outlined $outlined, filled $filled)", step < filled * 2 / 3 && step > outlined / 3)
    }

    // #2983 follow-up: a step draws Lucide's OWN glyph (lucide-react paths, as the console and iOS), not Material's twin.
    // The vector drawn is `Lucide.eye` (red with the change reverted: `Outlined.Visibility`). CONTROL on the pixels: the
    // eye is drawn and its pupil is a ring (centre empty), so the step really drew an outline eye.
    @Test fun lucideEyeHasARingPupil() {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "i", "type" to "icon", "icon_ref" to mapOf("library" to "lucide", "name" to "eye", "color" to "#000000"), "icon_size" to 96),
            ))),
        )!!
        compose.setContent {
            Box(Modifier.size(393.dp, 300.dp).background(Color.White).testTag("step")) {
                OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {})
            }
        }
        compose.waitForIdle()
        val bmp = compose.onNodeWithTag("step").roboBitmap("lucide-outline")
        // the glyph's bounding box of dark pixels, then its centre
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y)
            if (((p shr 16) and 0xFF) < 100 && ((p shr 8) and 0xFF) < 100 && (p and 0xFF) < 100) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y }
        }
        assertTrue("the eye is drawn", r > l && b > t)
        val c = bmp.getPixel((l + r) / 2, (t + b) / 2)
        assertTrue("the pupil's centre is empty, a ring (was ${Integer.toHexString(c)})", ((c shr 16) and 0xFF) > 200)
        assertEquals("Lucide.eye", iconVector(IconReference("lucide", "eye"), lucideOutlineRule = true)?.name)
    }

    @Test fun control_aSolidNameKeepsTheFilledGlyph() {
        val (step, filled, outlined) = measure("heart", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder)
        assertTrue("the references differ (filled $filled, outlined $outlined)", filled > outlined * 3 / 2)
        assertTrue("the step's heart is the filled one (step $step, filled $filled, outlined $outlined)", near(step, filled))
    }

    // centr-06: the password field's reveal eye is the OUTLINE eye, as iOS (`eye`) and the console draw it. Same ink
    // comparison, with the eye drawn at 40dp (`reveal_icon_size`) beside both references.
    @Test fun passwordRevealEyeIsTheOutlinedEye() {
        val step = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "content", "config" to mapOf("content_blocks" to listOf(
                mapOf("id" to "p", "type" to "input_password", "field_id" to "p", "field_placeholder" to " ",
                    "field_config" to mapOf("reveal_icon_size" to 40, "reveal_icon_color" to "#000000")),
            ))),
        )!!
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                // bounded, so the step (which fills what it is given) leaves room on screen for the two references
                Box(Modifier.size(393.dp, 200.dp).background(Color.White).testTag("field")) {
                    OnboardingStepView(step = step, effectiveConfig = step.config, onNext = {}, onSkip = {})
                }
                Box(Modifier.background(Color.White).testTag("filled")) { Icon(Icons.Filled.Visibility, null, Modifier.size(40.dp), tint = Color.Black) }
                Box(Modifier.background(Color.White).testTag("outlined")) { Icon(Icons.Outlined.Visibility, null, Modifier.size(40.dp), tint = Color.Black) }
            }
        }
        compose.waitForIdle()
        // an unmerged node cannot be captured on its own: capture the step's box and count inside the eye's bounds.
        val b = compose.onNode(androidx.compose.ui.test.hasContentDescription("Show password"), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val box = compose.onNodeWithTag("field").fetchSemanticsNode().boundsInRoot
        val shot = compose.onNodeWithTag("field").roboBitmap("lucide-outline")
        val eye = android.graphics.Bitmap.createBitmap(shot, (b.left - box.left).toInt(), (b.top - box.top).toInt(), b.width.toInt(), b.height.toInt())
            .countPixels { r, g, bl -> r < 100 && g < 100 && bl < 100 }
        val filled = ink("filled"); val outlined = ink("outlined")
        assertTrue("the references differ (filled $filled, outlined $outlined)", filled > outlined * 5 / 4)
        assertTrue("the eye is the outlined one (eye $eye, outlined $outlined, filled $filled)", near(eye, outlined))
    }

    // #3131: lucide `bar-chart-2` is three thin bars (the design, the console's outline); Material's BarChart is solid
    // rectangles whether filled or outlined, so a step draws Lucide's own strokes: far less ink than the solid bars.
    // CONTROL: `bar-chart` (heavy bars in its source screens, the console's LUCIDE_BARS) stays Material's solid bars.
    @Test fun barChart2DrawsThinBarsAndBarChartStaysSolid() {
        val (thin, filled, _) = measure("bar-chart-2", Icons.Filled.BarChart, Icons.Outlined.BarChart)
        // three 2-unit strokes at 96dp carry ~60% of the solid bars' ink (measured 11706 vs 19584); solid = 100%
        assertTrue("thin strokes, not solid bars (step $thin, solid $filled)", thin < filled * 3 / 4)
        assertEquals("Lucide.bar-chart-2", iconVector(IconReference("lucide", "bar-chart-2"), lucideOutlineRule = true)?.name)
        assertTrue("but drawn (step $thin)", thin > filled / 10)
        assertSame(Icons.Filled.BarChart, iconVector(IconReference("lucide", "bar-chart"), lucideOutlineRule = true))
    }

    @Test fun control_outsideAnOnboardingStepTheFilledGlyphIsKept() {
        assertSame(Icons.Filled.Lock, iconVector(IconReference("lucide", "lock")))
        assertEquals("Lucide.lock", iconVector(IconReference("lucide", "lock"), lucideOutlineRule = true)?.name)
        assertSame(Icons.Filled.Favorite, iconVector(IconReference("lucide", "heart"), lucideOutlineRule = true))
        // the switch glyphs, not Material `tune` (a sliders glyph)
        assertEquals("Lucide.toggle-left", iconVector(IconReference("lucide", "toggle-left"), lucideOutlineRule = true)?.name)
        assertEquals("Filled.ToggleOn", iconVector(IconReference("lucide", "toggle-right"))?.name)
    }
}
