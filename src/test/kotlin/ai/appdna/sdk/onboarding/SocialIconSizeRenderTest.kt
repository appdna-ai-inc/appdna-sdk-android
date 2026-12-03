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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #2870 — a `social_login` provider's own `icon_size`, drawn by the REAL renderer through the REAL parse: the Google mark
 * and the email envelope come out at the authored size (red before: fixed 18 / 20 dp). CONTROL: unset keeps 18 / 20.
 * Synthetic data only. Mirrors the console `social-icon-size.test.tsx`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialIconSizeRenderTest {
    @get:Rule val compose = createComposeRule()

    private fun render(size: Any?) {
        fun p(type: String, extra: Map<String, Any>) = (mapOf<String, Any>("type" to type, "label" to "Continue", "enabled" to true) + extra)
            .let { if (size != null) it + ("icon_size" to size) else it }
        val blocks = OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(
                mapOf("id" to "sl", "type" to "social_login", "button_style" to "outlined", "providers" to listOf(
                    p("google", mapOf("bg_color" to "#FFFFFF")), p("email", mapOf("show_icon" to true)),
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

    private fun side(tag: String): Float = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        .let { (it.bottom - it.top).value }

    @Test fun authoredIconSizeIsDrawn() {
        render(28)
        assertTrue("google mark 28dp: ${side("social_login_google_mark")}", kotlin.math.abs(side("social_login_google_mark") - 28f) < 1f)
        assertTrue("envelope 28dp: ${side("social_login_email_mark")}", kotlin.math.abs(side("social_login_email_mark") - 28f) < 1f)
    }

    @Test fun controlUnsetKeepsTodaysSizes() {
        render(null)
        assertTrue("google mark 18dp: ${side("social_login_google_mark")}", kotlin.math.abs(side("social_login_google_mark") - 18f) < 1f)
        assertTrue("envelope 20dp: ${side("social_login_email_mark")}", kotlin.math.abs(side("social_login_email_mark") - 20f) < 1f)
    }
}
