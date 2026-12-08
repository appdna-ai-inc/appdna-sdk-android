package ai.appdna.sdk.onboarding

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNAOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * #3137 — the Apple provider of a `social_login` block, through the REAL `ContentBlockRendererView`.
 *
 * Android drew no Apple button, ever. It draws one now when the host sets
 * `AppDNAOptions.appleSignInOnAndroid` (its app runs Apple's web sign-in), and still hides it when the host
 * does not. In both states the providers after Apple keep the localisation index iOS gives them.
 *
 * THE CONTROLS: the Google button beside it is found in both states (the harness can see a provider), and
 * the Apple button is found when the option is on (the harness can see Apple when it is there).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialLoginAppleOnAndroidTest {

    @get:Rule
    val compose = createComposeRule()

    @After
    fun resetOptions() { AppDNA.options = AppDNAOptions() }

    private fun block(): ContentBlock =
        OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "sl", "type" to "social_login",
            "providers" to listOf(
                mapOf("type" to "apple", "enabled" to true),
                mapOf("type" to "google", "enabled" to true),
                mapOf("type" to "email", "enabled" to true),
            ),
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")

    private fun configure(appleOnAndroid: Boolean) {
        AppDNA.options = AppDNAOptions().apply { appleSignInOnAndroid = appleOnAndroid }
    }

    /** Renders the block; returns the actions emitted and the localisation keys asked for. */
    private fun render(actions: MutableList<String>, keys: MutableList<String>) {
        compose.setContent {
            ContentBlockRendererView(
                blocks = listOf(block()),
                onAction = { actions += it },
                toggleValues = mutableMapOf(),
                // Echo the key back as the label, so the button that asks for `provider.1` is FOUND by it.
                loc = { key, fallback -> keys += key; if (key.startsWith("block.sl.provider.")) key else fallback },
            )
        }
        compose.waitForIdle()
    }

    @Test
    fun `without the option the Apple button is hidden and Google keeps index 1`() {
        configure(false)
        val actions = mutableListOf<String>(); val keys = mutableListOf<String>()
        render(actions, keys)
        // Control: a provider IS visible to this harness.
        compose.onAllNodesWithText("block.sl.provider.1").assertCountEquals(1)
        compose.onAllNodesWithText("block.sl.provider.0").assertCountEquals(0)
        compose.onAllNodesWithTag("social_login_apple_mark").assertCountEquals(0)
        assertFalse("the hidden Apple button asked for a label: $keys", keys.contains("block.sl.provider.0"))
        assertTrue("Email keeps index 2: $keys", keys.contains("block.sl.provider.2"))
    }

    @Test
    fun `with the option the Apple button is drawn with the Apple mark and a tap emits social_login apple`() {
        configure(true)
        val actions = mutableListOf<String>(); val keys = mutableListOf<String>()
        render(actions, keys)
        compose.onAllNodesWithText("block.sl.provider.0").assertCountEquals(1)
        compose.onAllNodesWithTag("social_login_apple_mark", useUnmergedTree = true).assertCountEquals(1)
        // The providers after Apple keep their index, as without the option and as on iOS.
        compose.onAllNodesWithText("block.sl.provider.1").assertCountEquals(1)
        assertTrue("Email keeps index 2: $keys", keys.contains("block.sl.provider.2"))

        compose.onNodeWithText("block.sl.provider.0").performClick()
        compose.waitForIdle()
        assertEquals(listOf("social_login:apple"), actions)
    }

    @Test
    fun `the default label is Continue with Apple`() {
        configure(true)
        compose.setContent { ContentBlockRendererView(blocks = listOf(block()), onAction = {}, toggleValues = mutableMapOf()) }
        compose.onAllNodesWithText("Continue with Apple").assertCountEquals(1)
    }

    @Test
    fun `the default option is off`() {
        assertFalse(AppDNAOptions().appleSignInOnAndroid)
    }
}

/**
 * The Apple button's PIXELS (#3137): with the option on it draws a black button with the Apple mark and adds no
 * red (the emoji (the glyph this code carried before, never seen because the button was never drawn); with it off,
 * no black button. THE CONTROL: the Google button's blue fill is drawn in both frames.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class SocialLoginAppleOnAndroidPixelTest {

    @After
    fun resetOptions() { AppDNA.options = AppDNAOptions() }

    private data class Px(val black: Int, val red: Int, val googleBlue: Int)

    private fun frame(appleOnAndroid: Boolean): Px {
        AppDNA.options = AppDNAOptions().apply { appleSignInOnAndroid = appleOnAndroid }
        val b = OnboardingConfigParser.parseStepForTest(mapOf("id" to "s", "type" to "custom", "content_blocks" to listOf(mapOf(
            "id" to "sl", "type" to "social_login",
            "providers" to listOf(mapOf("type" to "apple", "enabled" to true), mapOf("type" to "google", "enabled" to true)),
        ))))?.config?.content_blocks?.firstOrNull() ?: error("block did not parse")
        val path = "build/tmp/social-apple/apple-$appleOnAndroid.png"
        java.io.File(path).parentFile?.mkdirs()
        captureRoboImage(path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record)) {
            Box(Modifier.fillMaxWidth().background(Color.White).padding(16.dp)) {
                ContentBlockRendererView(blocks = listOf(b), onAction = {}, toggleValues = mutableMapOf())
            }
        }
        val bmp = android.graphics.BitmapFactory.decodeFile(path) ?: error("no frame at $path")
        var black = 0; var red = 0; var blue = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            val r = android.graphics.Color.red(c); val g = android.graphics.Color.green(c); val bl = android.graphics.Color.blue(c)
            if (r < 12 && g < 12 && bl < 12) black++
            if (r > 180 && g < 90 && bl < 90) red++
            if (kotlin.math.abs(r - 0x42) <= 6 && kotlin.math.abs(g - 0x85) <= 6 && kotlin.math.abs(bl - 0xF4) <= 6) blue++
        }
        return Px(black, red, blue)
    }

    @Test
    fun `the Apple button draws only with the option, with no red emoji`() {
        val off = frame(false)
        val on = frame(true)
        println("[social-apple] off=$off on=$on")
        assertTrue("control: the Google fill draws in both frames ($off / $on)", off.googleBlue > 2000 && on.googleBlue > 2000)
        assertTrue("with the option off a black Apple button drew (${off.black})", off.black < 200)
        assertTrue("with the option on no black Apple button drew (${on.black})", on.black > 2000)
        // The Google mark has a red arm, so red pixels exist in both frames; the Apple button must add none.
        assertEquals("the Apple button drew a red glyph (the emoji)", off.red, on.red)
    }
}
