// sample/example app.
//
// Single Activity demo grid that exercises every SDK surface a host app
// is likely to integrate. Each button is a one-liner against the static
// AppDNA API so the sample doubles as living API documentation.
package ai.appdna.sample

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ai.appdna.sdk.AppDNA

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // A device-walk build opens on its menu (`-PappdnaWalkMenu`, see WalkMenu.kt). Its observers go in
        // BEFORE the launching intent is handled, so a deep link that cold-starts the app is seen.
        val walk = WalkMenu.parse(SampleConfig.walkMenu(this))
        if (walk != null) WalkLog.install(applicationContext)
        if (walk != null) applyDeepLinkDelegateMode(intent)

        // Deep-link and push-tap handoff on cold start. The intent that launched the activity may carry
        // a deep-link URI from the OS launcher, or the data of a tapped background push.
        intent?.let { handleDeepLinkIntent(it) }
        intent?.let { consentWalkIfAsked(it); forwardedDisplayIfAsked(it); deferredLinkWalkIfAsked(it); postPushIfAsked(it) }

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (walk != null) WalkMenuScreen(this, walk.first, walk.second) else DemoScreen()
                }
            }
        }
    }

    /*
     * LOG THE STORED LOCATION ANSWER, so a device walk can assert what was PERSISTED
     * rather than what the dropdown drew.
     *
     * A suggestion row proves the provider answered. It says nothing about whether the structured
     * answer reached the store in the shape both SDKs decode, which is the half most likely to
     * bite: a wrong assumption about a provider's response shape looks exactly like "no results".
     *
     * `onResume` is the moment, because that is when an onboarding flow has been dismissed and the
     * answer has been persisted (`setOnboardingResponses` writes incrementally on step advance).
     * The field id comes from the launching intent, so the sample carries no probe-specific id:
     *
     *     adb shell am start -n ai.appdna.sample/.MainActivity \
     *       --es appdnaLocationField probe963_loc_all
     */
    override fun onResume() {
        super.onResume()
        val fieldId = intent?.getStringExtra("appdnaLocationField") ?: return
        // The RAW stored responses, so a walk reads every key persisted (`mapbox_id` included)
        // whatever `LocationData` version the sample is built against.
        android.util.Log.i(
            "AppDNA-E2E",
            "AppDNA-E2E responses " + (ai.appdna.sdk.core.SessionDataStore.instance?.onboardingResponses ?: "(none)"),
        )
        val d = AppDNA.getLocationData(fieldId)
        if (d == null) {
            android.util.Log.i("AppDNA-E2E", "AppDNA-E2E location field=$fieldId UNANSWERED")
            return
        }
        val parts = mutableListOf("field=$fieldId")
        d.formatted_address.takeIf { it.isNotBlank() }?.let { parts += "addr=$it" }
        d.city?.takeIf { it.isNotBlank() }?.let { parts += "city=$it" }
        d.country?.takeIf { it.isNotBlank() }?.let { parts += "country=$it" }
        d.country_code?.takeIf { it.isNotBlank() }?.let { parts += "cc=$it" }
        d.latitude?.let { parts += "lat=$it" }
        d.longitude?.let { parts += "lng=$it" }
        d.timezone?.takeIf { it.isNotBlank() }?.let { parts += "tz=$it" }
        d.timezone_offset?.let { parts += "tzoff=$it" }
        d.raw_query?.takeIf { it.isNotBlank() }?.let { parts += "typed=$it" }
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E location " + parts.joinToString(" | "))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Warm-start deep links and push taps arrive here; forward to the SDK.
        handleDeepLinkIntent(intent)
        consentWalkIfAsked(intent)
        forwardedDisplayIfAsked(intent)
        postPushIfAsked(intent)
    }

    /*
     * A DELIVERY-CONFIRMATION WALK for an app that runs its own messaging service (this sample's
     * SampleMessagingService, which forwards with AppDNA.push.handleMessage): turn the display opt-in on or off.
     *
     *     adb shell am start -n ai.appdna.sample/.MainActivity --es appdnaSdkDisplaysForwarded true
     */
    private fun forwardedDisplayIfAsked(intent: Intent) {
        val value = intent.getStringExtra("appdnaSdkDisplaysForwarded") ?: return
        AppDNA.push.setSdkDisplaysForwardedMessages(value == "true")
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E sdk-displays-forwarded=${value == "true"}")
    }

    /*
     * SPEC-561 PUSH WALK without FCM: hand the SDK a push's data, as a messaging service does, so the SDK draws a REAL
     * notification whose tap is the real PendingIntent (`handlePushTap`). The walk then taps it from the shade, warm,
     * or after `am kill` (cold). Synthetic values only.
     *
     *     adb shell am start -n ai.appdna.sample/.MainActivity --es appdnaPostPush p1 --es appdnaPostPushLink appdnasample://inbox
     */
    private fun postPushIfAsked(intent: Intent) {
        val id = intent.getStringExtra("appdnaPostPush") ?: return
        val link = intent.getStringExtra("appdnaPostPushLink") ?: return
        val data = mapOf(
            "appdna" to "1",
            "push_id" to id,
            "title" to "Deep link walk $id",
            "body" to "Tap to open the inbox",
            "action" to org.json.JSONObject(mapOf("type" to "deep_link", "value" to link)).toString(),
        )
        AppDNA.push.setSdkDisplaysForwardedMessages(true)
        val handled = AppDNA.push.handleMessageData(data)
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E posted push $id handled=$handled")
    }

    /*
     * A DEFERRED-LINK WALK: put text on the clipboard, forget the first-launch flag, and run the first-launch
     * deferred-link check, logging what the clip's description says and what the check answered.
     *
     *     adb shell am start -n ai.appdna.sample/.MainActivity --es appdnaDdlClip 'https://links.example.com/?appdna_visitor=v1'
     *
     * The check runs 2s after the SDK is ready, so the system has had time to classify the clip.
     */
    private fun deferredLinkWalkIfAsked(intent: Intent) {
        val clip = intent.getStringExtra("appdnaDdlClip") ?: return
        val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        cm.setPrimaryClip(android.content.ClipData.newPlainText("walk", clip))
        getSharedPreferences("ai.appdna.sdk", MODE_PRIVATE).edit()
            .remove("ai.appdna.sdk.first_launch_completed").remove("ai.appdna.sdk.ddl_failed_attempts").commit()
        AppDNA.onReady {
            android.os.Handler(mainLooper).postDelayed({
                val d = cm.primaryClipDescription
                val cls = if (android.os.Build.VERSION.SDK_INT >= 31 && d != null) {
                    "status=${d.classificationStatus} url=${runCatching { d.getConfidenceScore(android.view.textclassifier.TextClassifier.TYPE_URL) }.getOrNull()}"
                } else "pre-S"
                android.util.Log.i("AppDNA-E2E", "AppDNA-E2E ddl clip classification $cls")
                AppDNA.checkDeferredDeepLink { link ->
                    val text = link?.let { "deferred link -> ${it.screen} visitor=${it.visitorId}" } ?: "deferred link -> none"
                    android.util.Log.i("AppDNA-E2E", "AppDNA-E2E $text")
                    runOnUiThread { android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show() }
                }
            }, 2000)
        }
    }

    /*
     * A CONSENT WALK: identify and set the analytics decision the way a host app calls them, from the
     * launching intent, then log the identity the SDK holds so a walk can find the consent signal it sent.
     *
     *     adb shell am start -n ai.appdna.sample/.MainActivity --es appdnaIdentify user-1 --es appdnaConsent false
     *
     * Either extra may be given alone. Nothing happens without them.
     */
    private fun consentWalkIfAsked(intent: Intent) {
        val user = intent.getStringExtra("appdnaIdentify")
        val consent = intent.getStringExtra("appdnaConsent")
        if (user == null && consent == null) return
        user?.let { AppDNA.identify(it) }
        consent?.let { AppDNA.setConsent(it == "true") }
        val d = AppDNA.diagnose()
        val anon = Regex("anon_id: (\\S+)").find(d)?.groupValues?.get(1) ?: "unknown"
        val uid = Regex("user_id: (\\S+)").find(d)?.groupValues?.get(1) ?: "unknown"
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E consent-walk anon_id=$anon user_id=$uid consent=${consent ?: "(unchanged)"}")
    }

    /*
     * SPEC-561 walks: WHEN the host sets its deep-link delegate. `--es appdnaDeepLinkDelegate now` (default) keeps
     * the walk's delegate; `none` removes it (the SDK's system fallback is what reaches the app); `late:<seconds>`
     * sets it that long after launch (a cold-start link must be held for it). Persisted, so a later launch that
     * carries only a push's extras keeps the mode.
     */
    private fun applyDeepLinkDelegateMode(intent: Intent?) {
        val prefs = getSharedPreferences("sample_walk", MODE_PRIVATE)
        intent?.getStringExtra("appdnaDeepLinkDelegate")?.let { prefs.edit().putString("dl_mode", it).apply() }
        // `--es appdnaPaywallDelegate none|now`: whether the host sets a paywall delegate (read at the NEXT configure,
        // i.e. after a force-stop, because SampleApp sets it there). `now` (default) keeps it; `none` clears it here too.
        intent?.getStringExtra("appdnaPaywallDelegate")?.let { prefs.edit().putString("pw_mode", it).commit() }
        val pwMode = prefs.getString("pw_mode", "now") ?: "now"
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E paywall delegate mode $pwMode")
        if (pwMode == "none") AppDNA.paywall.setDelegate(null)
        val mode = prefs.getString("dl_mode", "now") ?: "now"
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E deep-link delegate mode $mode")
        when {
            mode == "none" -> AppDNA.deepLinks.setDelegate(null)
            mode.startsWith("late:") -> {
                AppDNA.deepLinks.setDelegate(null)
                val ms = ((mode.removePrefix("late:").toDoubleOrNull() ?: 1.5) * 1000).toLong()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    android.util.Log.i("AppDNA-E2E", "AppDNA-E2E deep-link delegate set late (${ms}ms)")
                    AppDNA.deepLinks.setDelegate(WalkLog)
                }, ms)
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent) {
        // A tap on a notification FCM displayed while the app was in the background launches this
        // activity with the push's data as extras. The SDK tracks the tap (`push_tapped`), calls
        // `onPushTapped`, and opens the push's deep link — so it is handled here first, in onCreate AND
        // onNewIntent, as the push integration guide says. Any other intent returns false.
        if (AppDNA.handlePushTap(intent)) return
        intent.data?.toString()?.let { url ->
            // SPEC-561 walks: mirrored, so a walk sees the SDK's system fallback reach the app.
            if (WalkMenu.parse(SampleConfig.walkMenu(this)) != null) WalkLog.openedBySystem(url)
            AppDNA.deepLinks.handleURL(url)
        }
    }
}

@Composable
private fun DemoScreen() {
    // presentOnboarding requires an Activity (Compose-launched flow needs to
    // run on top of a host activity). LocalContext gives us the MainActivity.
    val activity = androidx.compose.ui.platform.LocalContext.current as? ComponentActivity
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("AppDNA SDK Sample", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))

        // ── Onboarding / Paywall / Survey ───────────────────────────────
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                // Replace "demo_onboarding" with a flow id from your console.
                activity?.let {
                    AppDNA.presentOnboarding(activity = it, flowId = "demo_onboarding")
                }
            },
        ) { Text("Present Onboarding") }

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                // A build-time paywall id wins (`-PappdnaSamplePaywallId`, see SampleConfig); otherwise
                // replace "demo_paywall" with a paywall id from your console.
                val fromBuild = activity?.let { SampleConfig.paywallId(it) }
                if (fromBuild != null) AppDNA.showPaywall(id = fromBuild) else AppDNA.showPaywall(id = "demo_paywall")
            },
        ) { Text("Show Paywall") }

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                // Replace "demo_survey" with a survey id from your console.
                AppDNA.showSurvey(id = "demo_survey")
            },
        ) { Text("Show Survey") }

        Spacer(Modifier.height(16.dp))

        // ── Identity / Events / Session ─────────────────────────────────
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                AppDNA.identify(
                    userId = "demo_user_123",
                    traits = mapOf(
                        "plan" to "pro",
                        "signup_source" to "sample_app",
                    ),
                )
            },
        ) { Text("Identify Demo User") }

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                AppDNA.track(
                    event = "sample_button_tapped",
                    properties = mapOf(
                        "screen" to "demo",
                        "value" to 42,
                    ),
                )
            },
        ) { Text("Track Custom Event") }

        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                // SessionData is available to dynamic-content templating in
                // onboarding/paywalls/messages without re-identifying the user.
                AppDNA.setSessionData(key = "current_screen", value = "demo")
                AppDNA.setSessionData(key = "experiment_arm", value = "B")
            },
        ) { Text("Set Session Data") }
    }
}
