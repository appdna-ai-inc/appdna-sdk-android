// A DEVICE-WALK MENU, for a person holding the phone (the Android twin of the iOS host's WalkMenu.swift).
//
// A walk needs a dozen surfaces, and this sample has one button per surface type with ids baked into
// the code. A walk build instead carries its menu in the merged manifest (`-PappdnaWalkMenu=<base64>`,
// see build.gradle.kts): base64 of {"title", "items": [{"title", "kind", "value"}]}, where kind is one
// of flow, default_flow, placement, paywall, survey, survey_placement, screen, track, identify, reset, push, set_push_token,
// apple_on_android, sign_in_answer. Empty by default, so a stock build opens
// on the demo screen exactly as before. 🔴 This module is mirrored to the PUBLIC SDK repo: no key, id or
// URL is committed here — the values are supplied by whoever builds the walk.
package ai.appdna.sample

import android.os.Handler
import android.os.Looper
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNADeepLinkDelegate
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class WalkMenuItem(val title: String, val kind: String, val value: String)

internal object WalkMenu {
    fun parse(b64: String?): Pair<String, List<WalkMenuItem>>? = runCatching {
        if (b64.isNullOrBlank()) return null
        val json = JSONObject(String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8))
        val items = json.getJSONArray("items")
        json.optString("title", "Walk") to (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            WalkMenuItem(o.getString("title"), o.getString("kind"), o.optString("value", ""))
        }
    }.getOrNull()?.takeIf { it.second.isNotEmpty() }

    fun run(activity: ComponentActivity, item: WalkMenuItem) {
        when (item.kind) {
            "flow" -> {
                val shown = AppDNA.presentOnboarding(activity = activity, flowId = item.value)
                WalkLog.note("presentOnboarding(${item.title}) → ${if (shown) "presented" else "NOT presented (flow not found)"}")
            }
            // The flow the app shows when it names none (the console's pinned default), as a host's first launch asks.
            "default_flow" -> {
                val shown = AppDNA.presentOnboarding(activity = activity)
                WalkLog.note("presentOnboarding() → ${if (shown) "presented" else "NOT presented (no default flow)"}")
            }
            "placement" -> {
                val shown = AppDNA.presentPaywallByPlacement(activity = activity, placement = item.value)
                WalkLog.note("presentPaywall(placement=${item.value}) → ${if (shown) "presented" else "NOT presented (no paywall)"}")
            }
            "paywall" -> { AppDNA.showPaywall(id = item.value); WalkLog.note("showPaywall(${item.title})") }
            "survey" -> { AppDNA.showSurvey(id = item.value); WalkLog.note("showSurvey(${item.title})") }
            "survey_placement" -> {
                val shown = AppDNA.surveys.presentByPlacement(item.value)
                WalkLog.note("surveys.presentByPlacement(${item.value}) → ${if (shown) "presented" else "NOT presented (no survey)"}")
            }
            "screen" -> {
                AppDNA.showScreen(screenId = item.value) { r -> WalkLog.note("screen ${item.title} → $r") }
                WalkLog.note("showScreen(${item.title})")
            }
            // The screen document as published (its JSON), shown through the SDK's preview entry: the same renderer and
            // host `showScreen` uses, for a walk while `showScreen` cannot load a published screen by id.
            "screen_json" -> {
                val shown = AppDNA.previewScreen(json = item.value)
                WalkLog.note("previewScreen(${item.title}) → ${if (shown) "presented" else "NOT presented (invalid)"}")
            }
            "track" -> { AppDNA.track(event = item.value); WalkLog.note("track(${item.value})") }
            "identify" -> { AppDNA.identify(userId = item.value); WalkLog.note("identify(${item.value})") }
            "reset" -> { AppDNA.reset(); WalkLog.note("reset()") }
            "consent" -> { val on = item.value == "true"; AppDNA.setConsent(analytics = on); WalkLog.note("setConsent(analytics: $on)") }
            // "on": the walk log validates text inputs (`onValidateInput`); "off": a delegate that does not implement it.
            "validator" -> {
                val on = item.value != "off"
                AppDNA.onboarding.setDelegate(if (on) WalkLog else PlainOnboardingDelegate)
                WalkLog.note("onboarding delegate → ${if (on) "validating" else "plain (no onValidateInput)"}")
            }
            "push" -> AppDNA.push.requestPermissionFuture(activity).whenComplete { granted, _ ->
                WalkLog.note("notification permission → ${if (granted == true) "granted" else "denied"}")
            }
            // A token handed in as a host's own FirebaseMessagingService would: the SDK registers its own instead.
            "set_push_token" -> { AppDNA.setPushToken(item.value); WalkLog.note("setPushToken(${item.value.take(12)}…)") }
            // The `appleSignInOnAndroid` option is read at configure, so this stores the choice for the NEXT launch
            // (SampleApp reads it); the walk relaunches the app after tapping it.
            // how the walk host answers `onSignInRequested` — "host" takes the user to its own sign-in screen,
            // anything else declines (the SDK opens the in-flow sign-in step or ends the flow as a dismiss).
            "sign_in_answer" -> {
                WalkLog.signInAnswer = item.value
                WalkLog.note("onSignInRequested will answer ${if (item.value == "host") "true (host sign-in)" else "false (decline)"}")
            }
            "apple_on_android" -> {
                val on = item.value == "true"
                SampleConfig.setAppleSignInOnAndroid(activity, on)
                WalkLog.note("appleSignInOnAndroid → $on on the next launch")
            }
            else -> WalkLog.note("unknown walk item kind ${item.kind}")
        }
    }
}

/** An onboarding delegate WITHOUT `onValidateInput`: a host that has not shipped the hook (walk menu `validator` off). */
internal object PlainOnboardingDelegate : ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate {
    override fun onOnboardingStepChanged(flowId: String, stepId: String, stepIndex: Int, totalSteps: Int) {
        WalkLog.note("step ${stepIndex + 1}/$totalSteps $stepId (plain delegate)")
    }
}

/** The menu's visible log and the last deep link, fed by the SDK's own observers. */
internal object WalkLog : ai.appdna.sdk.generated.AppDNALifecycleDelegate, AppDNADeepLinkDelegate,
    ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate {
    val lines = mutableStateListOf<String>()
    val deepLink = mutableStateOf<String?>(null)
    private val main = Handler(Looper.getMainLooper())
    private val clock = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val keys = listOf("flow_id", "paywall_id", "survey_id", "product_id", "placement", "step_id", "experiment_id", "variant", "error", "reason", "url", "responses", "outcome", "block_id")

    /** Read by the test validator: a real backend check fails without a network, so it gives no answer then. */
    private var connectivity: android.net.ConnectivityManager? = null

    fun install(context: android.content.Context? = null) {
        connectivity = context?.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        appContext = context?.applicationContext
        AppDNA.setLifecycleDelegate(this)
        AppDNA.deepLinks.setDelegate(this)
        AppDNA.onboarding.setDelegate(this)
    }

    fun note(line: String) {
        val stamped = "${clock.format(Date())} $line"
        main.post {
            lines.add(0, stamped)
            while (lines.size > 40) lines.removeAt(lines.size - 1)
        }
    }

    override fun onEventTracked(name: String, properties: Map<String, Any?>) {
        val detail = keys.mapNotNull { k -> properties[k]?.let { "$k=$it" } }.joinToString(" ")
        note(if (detail.isEmpty()) name else "$name $detail")
        // a walk reads the sign-in events' properties from logcat, not only from the on-screen log.
        if (name == "onboarding_sign_in_requested" || name == "onboarding_flow_dismissed") {
            android.util.Log.i("AppDNA-E2E", "AppDNA-E2E event $name $detail")
        }
    }

    /** Walk: the menu's `sign_in_answer` item; "host" answers true. */
    @Volatile var signInAnswer: String = "decline"

    /**
     * "I already have an account". A synthetic host: answering true, it shows its own sign-in screen (the deep
     * link screen, `appdnasample://sign-in`); declining, the SDK decides.
     */
    override suspend fun onSignInRequested(flowId: String, stepId: String): Boolean {
        val answer = signInAnswer == "host"
        val line = "sign-in requested flow=$flowId step=$stepId answer=$answer"
        note(line)
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E $line")
        if (answer) main.post { deepLink.value = "appdnasample://sign-in" }
        return answer
    }

    // The onboarding callbacks a walk has to READ, not infer: the step on screen (a timed advance is clocked
    // from the log), what an element handed the host (a toggle's `toggle_dark_mode` with "true"/"false"), and
    // the responses a completed flow delivered. Observe-only: every hook returns the SDK's default.
    override fun onOnboardingStepChanged(flowId: String, stepId: String, stepIndex: Int, totalSteps: Int) {
        note("step ${stepIndex + 1}/$totalSteps $stepId")
    }

    /** walk: a dismissed flow is read back, so a walk can tell "closed" from "completed". */
    override fun onOnboardingDismissed(flowId: String, atStep: Int) {
        note("onboarding dismissed flow=$flowId at_step=$atStep")
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E onboarding dismissed flow=$flowId at_step=$atStep")
    }

    /** The sign-in walk's flows: only these get the synthetic sign-in handler below. */
    private val SIGN_IN_WALK_FLOWS = setOf("sign_in_walk_flow", "social_gate_flow", "email_double_flow", "test_mode_flow", "plain_answer_flow")

    override fun onOnboardingCompleted(flowId: String, responses: Map<String, Any>) {
        note("onboarding completed responses=" + JSONObject(responses.toSortedMap()).toString())
    }

    /*
     * a synthetic sign-in handler for the sign-in walk (no real account system). `login` / `register` with the
     * password "correct-pass" signs in (`Complete`: the SDK ends onboarding and opens the button's authored link); any
     * other password is refused and the user stays. `reset_password` "sends" a reset and stays with "Check your email".
     * `social_login` stands in for the provider's own sign-in and completes with a link the host picks. The log shows
     * WHICH keys the host received and the password's length, never a value. iOS host: TrackedEventLog.swift.
     */
    override suspend fun onBeforeStepAdvance(
        flowId: String,
        fromStepId: String,
        stepIndex: Int,
        stepType: String,
        responses: Map<String, Any>,
        stepData: Map<String, Any>?,
    ): ai.appdna.sdk.onboarding.StepAdvanceResult {
        val action = stepData?.get("action") as? String ?: return ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
        // every press logs WHICH provider was tapped (a Social Login button emits `social_login` with its
        // `provider`); outside the sign-in walk flows the host answers the SDK's default, as it did.
        val line = "advance action=$action provider=${stepData["provider"] ?: "-"}"
        note(line)
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E $line")
        if (flowId !in SIGN_IN_WALK_FLOWS) return ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
        note("auth hook action=$action keys=${stepData.keys.sorted().joinToString(",")} password_len=${(stepData["password"] as? String)?.length ?: 0}")
        return when (action) {
            "login", "register" -> {
                kotlinx.coroutines.delay(500)
                if (stepData["password"] == "correct-pass") ai.appdna.sdk.onboarding.StepAdvanceResult.Complete
                else ai.appdna.sdk.onboarding.StepAdvanceResult.Block("That password is not right.")
            }
            "reset_password" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Stay("Check your email")
            // The email provider opens the app's own form on the next step: both of its actions proceed.
            "social_login" -> if (stepData["provider"] == "email") ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
            else ai.appdna.sdk.onboarding.StepAdvanceResult.CompleteWithDeepLink(
                "appdnasample://home?via=${stepData["provider"] as? String ?: "social"}",
            )
            else -> ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
        }
    }

    override suspend fun onElementInteraction(
        flowId: String,
        stepId: String,
        blockId: String,
        action: String,
        value: String?,
        inputValues: Map<String, Any>,
    ): ai.appdna.sdk.onboarding.ElementInteractionResult? {
        note("element blockId=$blockId action=$action value=${value ?: "null"}")
        return null
    }

    // A test validator for live text-input validation (synthetic rules, for a walk): a value containing "taken" is
    // refused with "Already taken"; "slow" answers after 8 s (past the 5 s default timeout); "boom" throws (no answer);
    // anything else is accepted after 0.4 s. Offline, like a real backend call, it gives no answer. The walk menu's `validator` item swaps in a delegate without this hook.
    override suspend fun onValidateInput(
        flowId: String,
        stepId: String,
        fieldId: String,
        value: String,
    ): ai.appdna.sdk.onboarding.InputValidationResult? {
        note("validate field=$fieldId value=$value")
        if ("slow" in value) {
            kotlinx.coroutines.delay(8_000)
            return ai.appdna.sdk.onboarding.InputValidationResult.Valid("Slow answer")
        }
        if ("boom" in value) throw IllegalStateException("walk validator: boom")
        if (connectivity?.activeNetwork == null && connectivity != null) {
            kotlinx.coroutines.delay(300)
            note("validate offline value=$value")
            return null
        }
        try {
            kotlinx.coroutines.delay(400)
        } catch (e: kotlinx.coroutines.CancellationException) {
            note("validate cancelled value=$value")
            throw e
        }
        return if ("taken" in value) ai.appdna.sdk.onboarding.InputValidationResult.Invalid("Already taken")
            else ai.appdna.sdk.onboarding.InputValidationResult.Valid()
    }

    /** Deep-link walks: how the link reached the host (`delegate` / `system`) and its `appdna_source`. */
    val deepLinkVia = mutableStateOf("")
    private var appContext: android.content.Context? = null

    override fun onDeepLinkReceived(url: String, params: Map<String, String>) {
        val source = params["appdna_source"] ?: "-"
        note("deep link received: $url source=$source")
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E deeplink via=delegate source=$source url=$url")
        main.post { deepLink.value = url; deepLinkVia.value = "via=delegate source=$source"; bringHostToFront() }
    }

    /** Deep-link walks: the OS handed the host a link of its own scheme (the router's fallback with no delegate). */
    fun openedBySystem(url: String) {
        note("opened by the system: $url")
        android.util.Log.i("AppDNA-E2E", "AppDNA-E2E deeplink via=system url=$url")
        main.post { deepLink.value = url; deepLinkVia.value = "via=system source=-" }
    }

    /** The host "navigates": its own screen comes over whatever AppDNA surface is up (an onboarding flow). */
    private fun bringHostToFront() {
        val ctx = appContext ?: return
        runCatching {
            ctx.startActivity(android.content.Intent(ctx, MainActivity::class.java)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }
}

@Composable
internal fun WalkMenuScreen(activity: ComponentActivity?, title: String, items: List<WalkMenuItem>) {
    val link = WalkLog.deepLink.value
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (link != null) {
            // A deep link lands on its OWN screen, so "the app opened on the linked screen, not the root"
            // is something a tester can see.
            Text("Deep link screen", style = MaterialTheme.typography.headlineMedium)
            val uri = android.net.Uri.parse(link)
            Text("${uri.host ?: ""}${uri.path ?: ""}", style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
            Text(link, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text(WalkLog.deepLinkVia.value, fontFamily = FontFamily.Monospace)
            Button(modifier = Modifier.fillMaxWidth(), onClick = { WalkLog.deepLink.value = null }) { Text("Back to the menu") }
        } else {
            // An if / else, not an early `return@Column`: leaving an inline composable lambda early on recomposition
            // unbalances Compose's group stack and crashed the app the moment a link arrived.
            Text(title, style = MaterialTheme.typography.headlineSmall)
            for (item in items) {
                Button(modifier = Modifier.fillMaxWidth(), onClick = { activity?.let { WalkMenu.run(it, item) } }) { Text(item.title) }
            }
            Text("Log (newest first)", style = MaterialTheme.typography.titleMedium)
            for (line in WalkLog.lines) Text(line, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Text("Stored onboarding responses", style = MaterialTheme.typography.titleMedium)
            Text(
                (ai.appdna.sdk.core.SessionDataStore.instance?.onboardingResponses ?: "(none stored)").toString(),
                fontFamily = FontFamily.Monospace, fontSize = 11.sp,
            )
        }
    }
}
