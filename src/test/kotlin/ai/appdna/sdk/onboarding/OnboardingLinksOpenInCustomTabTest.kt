package ai.appdna.sdk.onboarding

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import androidx.activity.ComponentActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsService
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * An onboarding `link` button opens its URL in a Custom Tab when the device has a Custom Tabs provider, and in a
 * plain VIEW intent when it has none. Renders the shipping renderer, taps the button, and reads the intent the
 * activity started.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingLinksOpenInCustomTabTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun render(url: String = "https://example.com/guide") {
        val blocks = OnboardingConfigParser.parseStepForTest(
            mapOf(
                "id" to "s", "type" to "custom",
                "config" to mapOf("content_blocks" to listOf(
                    mapOf("id" to "l", "type" to "button", "text" to "Open the guide", "action" to "link", "action_value" to url),
                )),
            ),
        )!!.config.content_blocks!!.toList()
        compose.setContent { ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf(), inputValues = mutableMapOf()) }
        compose.waitForIdle()
    }

    /** Registers a browser that offers the Custom Tabs service, as Chrome does. */
    private fun installCustomTabsProvider() {
        val pm = shadowOf(compose.activity.packageManager)
        val pkg = "com.example.browser"
        pm.addActivityIfNotPresent(ComponentName(pkg, "$pkg.Main"))
        pm.addIntentFilterForActivity(ComponentName(pkg, "$pkg.Main"), IntentFilter(Intent.ACTION_VIEW).apply { addCategory(Intent.CATEGORY_BROWSABLE); addDataScheme("http") })
        val service = ResolveInfo().apply { serviceInfo = ServiceInfo().apply { packageName = pkg; name = "$pkg.CustomTabs" } }
        pm.addResolveInfoForIntent(Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION).setPackage(pkg), service)
    }

    @Test fun `a link button opens a Custom Tab when the device has a provider`() {
        installCustomTabsProvider()
        render()
        compose.onNodeWithText("Open the guide").performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertNotNull("the tap opened something", started)
        assertEquals("https://example.com/guide", started.dataString)
        assertTrue("a Custom Tab carries the session extra", started.hasExtra(CustomTabsIntent.EXTRA_SESSION))
        assertEquals("com.example.browser", started.`package`)
    }

    @Test fun `with no Custom Tabs provider it falls back to a plain VIEW`() {
        render()
        compose.onNodeWithText("Open the guide").performClick()
        compose.waitForIdle()
        val started = shadowOf(compose.activity).nextStartedActivity
        assertNotNull(started)
        assertEquals(Intent.ACTION_VIEW, started.action)
        assertFalse(started.hasExtra(CustomTabsIntent.EXTRA_SESSION))
    }

    /** The host app declares `hostapp://` on its own activity, as a real app does in its manifest. */
    private fun declareHostScheme() {
        val pm = shadowOf(compose.activity.packageManager)
        val host = ComponentName(compose.activity.packageName, ComponentActivity::class.java.name)
        pm.addActivityIfNotPresent(host)
        pm.addIntentFilterForActivity(host, IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT); addCategory(Intent.CATEGORY_BROWSABLE); addDataScheme("hostapp")
        })
    }

    /**
     * #2758 + SPEC-561: a link to a screen in the HOST app is not a web page. With a Custom Tabs provider installed it
     * used to be pinned to the browser package (`setPackage(provider)`), so the host never received it. With no
     * deep-link delegate it must be a plain VIEW with no browser package, which the system resolves to the host.
     */
    @Test fun `with no deep-link delegate a host-scheme link opens the app, not the browser, even with a Custom Tabs provider`() {
        installCustomTabsProvider()
        declareHostScheme()
        ai.appdna.sdk.AppDNA.deepLinks.setDelegate(null)
        ai.appdna.sdk.AppDNA.deepLinks.configuredAt = null
        ai.appdna.sdk.AppDNA.deepLinks.appContext = compose.activity
        try {
            render("hostapp://settings?tab=account")
            compose.onNodeWithText("Open the guide").performClick()
            compose.waitForIdle()
            val started = shadowOf(compose.activity).nextStartedActivity
            assertNotNull("the tap opened something", started)
            assertEquals("hostapp://settings?tab=account", started.dataString)
            assertEquals(Intent.ACTION_VIEW, started.action)
            assertFalse("not a Custom Tab", started.hasExtra(CustomTabsIntent.EXTRA_SESSION))
            assertEquals("not pinned to the browser", null, started.`package`)
        } finally {
            ai.appdna.sdk.AppDNA.deepLinks.appContext = null
        }
    }

    /** SPEC-561 D1: with a deep-link delegate, the host gets the link (with `appdna_source`), and nothing is started. */
    @Test fun `with a deep-link delegate a host-scheme link reaches the delegate with its source`() {
        installCustomTabsProvider()
        val got = mutableListOf<Pair<String, Map<String, String>>>()
        ai.appdna.sdk.AppDNA.deepLinks.track = { _, _ -> }
        ai.appdna.sdk.AppDNA.deepLinks.setDelegate(object : ai.appdna.sdk.AppDNADeepLinkDelegate {
            override fun onDeepLinkReceived(url: String, params: Map<String, String>) { got += url to params }
        })
        try {
            render("hostapp://settings?tab=account")
            compose.onNodeWithText("Open the guide").performClick()
            compose.waitForIdle()
            assertEquals(listOf("hostapp://settings?tab=account"), got.map { it.first })
            assertEquals("onboarding", got.single().second["appdna_source"])
            assertEquals(null, shadowOf(compose.activity).nextStartedActivity)
        } finally {
            ai.appdna.sdk.AppDNA.deepLinks.setDelegate(null)
            ai.appdna.sdk.AppDNA.deepLinks.track = { name, props -> ai.appdna.sdk.AppDNA.track(name, props) }
        }
    }
}
