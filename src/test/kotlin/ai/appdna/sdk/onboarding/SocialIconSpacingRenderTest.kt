package ai.appdna.sdk.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A `social_login` provider's own `icon_spacing`, drawn by the REAL renderer through the REAL parse: the space between
 * the Google mark and its label and between the envelope and its label is the authored one (red before: a fixed 8 dp).
 * CONTROL: unset keeps 8. Synthetic data only. Mirrors the console `social-icon-spacing.test.tsx`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialIconSpacingRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(spacing: Any?) {
        fun p(type: String, label: String, extra: Map<String, Any>) = (mapOf<String, Any>("type" to type, "label" to label, "enabled" to true) + extra)
            .let { if (spacing != null) it + ("icon_spacing" to spacing) else it }
        val blocks = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf("id" to "sl", "type" to "social_login", "button_style" to "outlined", "providers" to listOf(
                    p("google", "Google label", mapOf("bg_color" to "#FFFFFF")), p("email", "Email label", mapOf("show_icon" to true)),
                )),
            )),
        )?.config?.content_blocks ?: error("blocks did not parse")
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf())
                }
            }
        }
        compose.waitForIdle()
    }

    private fun gap(markTag: String, label: String): Float {
        val mark = compose.onNodeWithTag(markTag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val text = compose.onNodeWithText(label, useUnmergedTree = true).getUnclippedBoundsInRoot()
        return (text.left - mark.right).value
    }

    @Test fun authoredSpacingSeparatesGlyphAndLabel() {
        render(20)
        val g = gap("social_login_google_mark", "Google label")
        val e = gap("social_login_email_mark", "Email label")
        // The envelope's trailing space is padding outside its 20dp box, so its laid-out bounds end at the box.
        assertTrue("google mark to label 20dp: $g", kotlin.math.abs(g - 20f) < 1f)
        assertTrue("envelope to label 20dp: $e", kotlin.math.abs(e - 20f) < 1f)
    }

    @Test fun controlUnsetKeepsEight() {
        render(null)
        val g = gap("social_login_google_mark", "Google label")
        val e = gap("social_login_email_mark", "Email label")
        assertTrue("google mark to label 8dp: $g", kotlin.math.abs(g - 8f) < 1f)
        assertTrue("envelope to label 8dp: $e", kotlin.math.abs(e - 8f) < 1f)
    }
}
