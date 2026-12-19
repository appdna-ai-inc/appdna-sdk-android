package ai.appdna.sdk

import android.app.Activity
import android.content.Context
import ai.appdna.sdk.config.ExperimentManager
import ai.appdna.sdk.config.FeatureFlagManager
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.deeplinks.DeferredDeepLink
import ai.appdna.sdk.deeplinks.DeferredDeepLinkManager
import ai.appdna.sdk.feedback.SurveyConfig
import ai.appdna.sdk.events.EventQueue
import ai.appdna.sdk.events.EventSchema
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.feedback.SurveyManager
import ai.appdna.sdk.integrations.PushTokenManager
import ai.appdna.sdk.integrations.RevenueCatBridge
import ai.appdna.sdk.network.ApiClient
import ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate
import ai.appdna.sdk.onboarding.OnboardingFlowManager
import ai.appdna.sdk.paywalls.AppDNAPaywallDelegate
import ai.appdna.sdk.paywalls.PaywallContext
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.storage.LocalStorage
import ai.appdna.sdk.webentitlements.WebEntitlement
import ai.appdna.sdk.webentitlements.WebEntitlementManager
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.*
import org.json.JSONObject
import androidx.compose.runtime.Composable

/**
 * Main entry point for the AppDNA Android SDK.
 * All public methods are thread-safe.
 */
object AppDNA {

    /** SDK version string. */
    const val sdkVersion = "1.0.70"

    /**
     * Brand-threading — the app's brand accent hex (from `/settings/brand`,
     * served via Firestore `config/brand`). When set, SDK render defaults use it
     * instead of the hardcoded #6366F1 brand indigo for accent/link/badge/selected
     * colors. Per-element authored colors still take precedence. nil until brand loads.
     */
    @Volatile
    @JvmStatic
    var brandAccentHex: String? = null
        internal set

    /**
     * The app's time zone (an IANA id), set in the console's app settings: every date, time and date-and-time answer is
     * picked, stored and drawn in it, and a date picker's "today" is its today. Null until the brand config loads and
     * for an app that has none: UTC is used then.
     */
    @Volatile
    internal var appTimeZoneId: String? = null

    /**
     * Brand-threading — resolved Compose Color for the brand accent,
     * falling back to the #6366F1 brand indigo when no brand is configured/loaded.
     * Replaces hardcoded `Color(0xFF6366F1)` at SDK render-default sites.
     */
    @JvmStatic
    fun brandAccentColor(): androidx.compose.ui.graphics.Color {
        brandAccentHex?.let {
            try {
                return ai.appdna.sdk.core.StyleEngine.parseColor(it)
            } catch (_: Throwable) {}
        }
        return androidx.compose.ui.graphics.Color(0xFF6366F1)
    }

    /**
     * Most recent throwable raised during configure/bootstrap
     * (e.g. missing `google-services-appdna.json`, malformed bundle config).
     *
     * Hosts can read this to detect a degraded init state — for example, to
     * decide whether remote config is reliable in a feature-flag check.
     * Pairs with `delegate?.onInitDegraded(reason)` which fires once whenever
     * the value transitions from null → non-null.
     */
    @Volatile
    var lastInitError: Throwable? = null
        @JvmStatic get
        internal set

    /**
     * Small-icon resource id used for AppDNA push notifications.
     * Hosts SHOULD set this via [Configuration.AppDNAOptions.notificationIcon] —
     * surfaced here as a top-level read for [AppDNAMessagingService] /
     * [RichPushHandler]. `0` means "use manifest meta-data, then app icon".
     */
    @Volatile
    var notificationIcon: Int = 0
        @JvmStatic get
        private set

    /**
     * Degraded-init callback for the active [AppDNAInitDelegate].
     * Fires from [reportInitDegraded] when bootstrap detects a recoverable but
     * worth-noting failure (Firebase config missing, etc.).
     */
    @Volatile
    private var initDelegate: AppDNAInitDelegate? = null

    /**
     * Host-registered lifecycle delegate. Fires
     * [ai.appdna.sdk.generated.AppDNALifecycleDelegate.onSdkRuntimeLocked] /
     * `onSdkRuntimeUnlocked` on bootstrap-driven lock-state transitions.
     * Hosts use this to surface a custom "service unavailable" banner and
     * trigger an event-queue retry on unlock.
     */
    @Volatile
    private var lifecycleDelegate: ai.appdna.sdk.generated.AppDNALifecycleDelegate? = null

    /** Register/clear the lifecycle delegate. */
    @JvmStatic
    fun setLifecycleDelegate(delegate: ai.appdna.sdk.generated.AppDNALifecycleDelegate?) {
        lifecycleDelegate = delegate
    }

    /**
     * Read access for the SDK's own reporters, and a Kotlin-idiomatic setter.
     *
     * `setLifecycleDelegate` is the Java-facing entry and stays; `ConfigurationIssueReporter` needs
     * to READ the delegate, which was private with no accessor at all.
     */
    @JvmStatic
    var lifecycleDelegateOrNull: ai.appdna.sdk.generated.AppDNALifecycleDelegate?
        get() = lifecycleDelegate
        set(value) { lifecycleDelegate = value }

    /**
     * Hand every tracked event to the host's observer, if it set one.
     *
     * 🔴 The `runCatching` is the contract, not caution. `onEventTracked` is an OBSERVER: a host
     * that throws must not be able to affect whether analytics are sent — and this is called AFTER
     * the event is already in the queue, so there is nothing left to affect. iOS gets the same
     * guarantee from a protocol method that is not `throws`; Kotlin has no checked exceptions, so
     * it is explicit here.
     *
     * Internal to the SDK; the delegate and its method are public.
     */
    @JvmStatic
    internal fun notifyEventTracked(name: String, properties: Map<String, Any>) {
        val delegate = lifecycleDelegate ?: return
        runCatching { delegate.onEventTracked(name, properties) }
            .onFailure { Log.warning { "onEventTracked threw: ${it.message}" } }
    }

    /**
     * Current backend-driven SDK lock state. `null` when active;
     * a non-null `Pair(reason, lockedAtIso)` means the SDK is in locked
     * mode and UI render paths (paywall_trigger, messages, surveys) should
     * pause. Set by the bootstrap success path; cleared by the next
     * bootstrap that returns without runtime_lock.
     */
    @Volatile
    var runtimeLock: Pair<String, String>? = null
        @JvmStatic get
        private set

    /**
     * Register a delegate that receives [AppDNAInitDelegate.onInitDegraded]
     * callbacks when the SDK detects a recoverable init failure.
     */
    @JvmStatic
    fun setInitDelegate(delegate: AppDNAInitDelegate?) {
        initDelegate = delegate
        // If we already entered a degraded state before the delegate registered,
        // surface it once so late-binding hosts don't miss the signal.
        val pending = lastInitError
        if (pending != null && delegate != null) {
            try {
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    runCatching { delegate.onInitDegraded(pending) }
                }
            } catch (_: Throwable) { /* best-effort */ }
        }
    }

    // MARK: - Subsystem init isolation

    /**
     * Names of subsystems to fail on purpose. Test-only, and the exact seam iOS uses
     * (`AppDNA.swift:233`): proving the isolation holds requires INJECTING a failure into the real
     * `configure()`, and a reporting path that is never exercised is not isolation.
     */
    @Volatile
    internal var subsystemInitFailures: Set<String> = emptySet()

    /**
     * Build one subsystem in isolation. A subsystem that fails to start is reported as degraded and
     * left null; the event pipeline — wired earlier in [configure] — keeps running either way, and
     * so do `isConfigured`, `sdk_initialized`, and every `onReady` callback.
     *
     * 🔴 Android used to construct all five bare. A `PaywallManager` that threw took the HOST's
     * `Application.onCreate()` down with it, left `isConfiguring` latched true so no later
     * `configure()` could ever recover, and cost the app its analytics for the whole process.
     * Analytics is the floor guarantee here, exactly as it is on iOS.
     */
    internal fun <T> initSubsystem(name: String, make: () -> T): T? {
        return try {
            if (name in subsystemInitFailures) {
                throw AppDNAInitError.SubsystemFailed(name, "injected failure")
            }
            make()
        } catch (e: Throwable) {
            reportInitDegraded(
                AppDNAInitError.SubsystemFailed(name, e.message ?: e::class.java.simpleName)
            )
            null
        }
    }

    /**
     * Record a non-fatal init error and notify the delegate.
     * Stored in [lastInitError] so hosts can read it any time after configure().
     */
    internal fun reportInitDegraded(error: Throwable) {
        lastInitError = error
        val delegate = initDelegate ?: return
        try {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching { delegate.onInitDegraded(error) }
                    .onFailure { Log.warning("AppDNAInitDelegate.onInitDegraded threw: ${it.message}") }
            }
        } catch (e: Throwable) {
            Log.warning("Init delegate fan-out failed: ${e.message}")
        }
    }

    // Module namespaces (v1.0)
    /** Push notification module. */
    @JvmStatic val push = PushModule()
    /** Billing module. */
    @JvmStatic val billing = BillingModule()

    // Top-level delegate properties.
    // Mirrors iOS `AppDNA.pushDelegate`, `AppDNA.billingDelegate`,
    // `AppDNA.screenDelegate` so hosts copying iOS samples
    // (`AppDNA.screenDelegate = self`) compile on Android. Each property
    // proxies to the corresponding `module.setDelegate(...)`. Reads return
    // the most recently set value.

    private var _pushDelegate: AppDNAPushDelegate? = null
    /** Top-level proxy for `push.setDelegate(...)`. */
    @JvmStatic
    var pushDelegate: AppDNAPushDelegate?
        get() = _pushDelegate
        set(value) { _pushDelegate = value; push.setDelegate(value) }

    /**
     * Top-level proxy for `billing.setDelegate(...)`: reads
     * the module's storage; the setter delivers queued purchases (`setDelegate(value, true)`).
     */
    @JvmStatic
    var billingDelegate: AppDNABillingDelegate?
        get() = billing.billingListener
        set(value) { billing.setDelegate(value, deliversPurchases = true) }

    private var _screenDelegate: ai.appdna.sdk.screens.AppDNAScreenDelegate? = null
    /** Top-level proxy for `ScreenManager.shared.setDelegate(...)`. */
    @JvmStatic
    var screenDelegate: ai.appdna.sdk.screens.AppDNAScreenDelegate?
        get() = _screenDelegate
        set(value) { _screenDelegate = value; ai.appdna.sdk.screens.ScreenManager.shared.setDelegate(value) }

    private var _asyncOnScreenAction: (suspend (String, Map<String, Any?>) -> Boolean)? = null
    /**
     * Top-level proxy for `ScreenManager.shared.asyncOnScreenAction`.
     * Set by a cross-platform wrapper (the Flutter plugin) so the async
     * `onScreenAction` wrapper-veto is consulted alongside the sync delegate
     * veto. Null for native hosts → synchronous action dispatch unchanged.
     */
    @JvmStatic
    var asyncOnScreenAction: (suspend (String, Map<String, Any?>) -> Boolean)?
        get() = _asyncOnScreenAction
        set(value) { _asyncOnScreenAction = value; ai.appdna.sdk.screens.ScreenManager.shared.asyncOnScreenAction = value }

    // Top-level config-update broadcast.
    // Mirrors iOS `AppDNA.configUpdated = Notification.Name(...)`. RN/Flutter
    // wrappers + RemoteConfigModule observers collect on this Flow to react
    // to remote config refreshes. Replay=0 + extraBufferCapacity=1 so a
    // burst of refreshes coalesces without backpressure on the emitter.
    private val _configUpdated = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(
        replay = 0,
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST,
    )
    /** Hot Flow that emits Unit on every successful remote-config refresh. */
    @JvmStatic
    val configUpdated: kotlinx.coroutines.flow.SharedFlow<Unit> = _configUpdated

    /** Internal — invoked by [ai.appdna.sdk.config.RemoteConfigManager.notifyChangeListeners]. */
    internal fun notifyConfigUpdated() {
        _configUpdated.tryEmit(Unit)
    }

    /** Onboarding module. */
    @JvmStatic val onboarding = ai.appdna.sdk.OnboardingModule()
    /** Paywall module. */
    @JvmStatic val paywall = ai.appdna.sdk.PaywallModule()
    /** Remote config module. */
    @JvmStatic val remoteConfig = ai.appdna.sdk.RemoteConfigModule()
    /** Feature flags module. */
    @JvmStatic val features = ai.appdna.sdk.FeaturesModule()
    /** In-app messages module. */
    @JvmStatic val inAppMessages = InAppMessagesModule()
    /** Surveys module. */
    @JvmStatic val surveys = ai.appdna.sdk.SurveysModule()
    /** Deep links module. */
    @JvmStatic val deepLinks = DeepLinksModule()
    /** Experiments module. */
    @JvmStatic val experiments = ai.appdna.sdk.ExperimentsModule()

    // MARK: - Custom View Registry

    /**
     * Registry of developer-provided Composable factories keyed by `view_key`.
     * Used by the `custom_view` content block to render developer escape-hatch views.
     */
    @JvmStatic
    val registeredCustomViews: MutableMap<String, @Composable (Map<String, Any>) -> Unit> = mutableMapOf()

    /**
     * Register a custom Composable factory for use in onboarding content blocks.
     * @param key The `view_key` value from the block config.
     * @param factory A composable factory that receives the block's custom config map.
     */
    @JvmStatic
    fun registerCustomView(key: String, factory: @Composable (Map<String, Any>) -> Unit) {
        registeredCustomViews[key] = factory
    }

    // MARK: - Map View Registry

    /**
     * Host-provided interactive map Composables, keyed by the map block's `map_view_key`
     * (or `"default"` when the block names none).
     */
    @JvmStatic
    val registeredMapViews: MutableMap<String, @Composable (Map<String, Any>) -> Unit> = mutableMapOf()

    /**
     * Register an interactive map for the `map` content block.
     *
     * 🔴 The factory RECEIVES THE AUTHORED CONFIG — stops, route styling, mode, zoom — which is the
     * whole reason this exists rather than pointing hosts at [registerCustomView]. With an opaque
     * view the growth team can place a map and change nothing about it without an app release; here
     * they keep control of the content and the developer supplies only the canvas.
     *
     * Registering nothing is a supported state, not a failure: the block falls back to a static map
     * image, which needs no native dependency and no key in the binary.
     *
     * @param key matches the block's `map_view_key`; use `"default"` for every map block.
     * @param factory builds the view from the block's resolved config.
     */
    @JvmStatic
    fun registerMapView(key: String = "default", factory: @Composable (Map<String, Any>) -> Unit) {
        registeredMapViews[key] = factory
    }

    /**
     * The Mapbox access token the `map` block's static images are fetched with.
     *
     * Normally the customer sets this once in the console and it arrives on every bootstrap — no
     * host code at all. Setting it here overrides that, for hosts who would rather keep the token
     * out of a network response and in their own binary.
     *
     * 🔴 It is always the CUSTOMER's token, never ours. Mapbox's terms forbid us proxying or
     * caching the imagery, so the device fetches it directly and the request bills to whoever owns
     * the token. A host token set here wins over the bootstrap value forever — an
     * explicit choice beats a remote default.
     */
    @JvmStatic
    var mapboxToken: String?
        get() = hostMapboxToken
            ?: remoteMapboxToken
            ?: appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE)
                ?.getString(MAPBOX_TOKEN_KEY, null)
        set(value) { hostMapboxToken = value }

    private var hostMapboxToken: String? = null
    private var remoteMapboxToken: String? = null
    private const val MAPBOX_TOKEN_PREFS = "appdna_map"
    private const val MAPBOX_TOKEN_KEY = "mapbox_token"

    /**
     * Cached across launches so the very first onboarding of a cold, offline start still draws a
     * map rather than the fallback text. Bootstrap has not answered yet at that point.
     */
    /**
     * The customer's Google Maps key, delivered exactly like the Mapbox token.
     *
     * 🔴 Always the CUSTOMER's key, never ours: Google bills per static request and per interactive
     * session, so the device must fetch directly and the request must bill to whoever owns the key.
     * A host key set here wins over the bootstrap value forever — an explicit choice beats a remote
     * default, matching `mapboxToken`.
     *
     * Server-delivered rather than host-set is what lets a Flutter or React Native app use Google
     * maps with no extra wiring: the wrapper never has to expose a setter for it.
     */
    @JvmStatic
    var googleMapsApiKey: String?
        get() = hostGoogleKey
            ?: remoteGoogleKey
            ?: appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE)
                ?.getString(GOOGLE_KEY_KEY, null)
        set(value) { hostGoogleKey = value }

    private var hostGoogleKey: String? = null
    private var remoteGoogleKey: String? = null
    private const val GOOGLE_KEY_KEY = "google_maps_api_key"

    internal fun applyRemoteGoogleMapsKey(key: String?) {
        remoteGoogleKey = key
        val prefs = appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE) ?: return
        if (!key.isNullOrEmpty()) prefs.edit().putString(GOOGLE_KEY_KEY, key).apply()
        else prefs.edit().remove(GOOGLE_KEY_KEY).apply()
    }

    /**
     * The app's map engine (`mapbox` | `google`), delivered with the keys it selects
     * between.
     *
     * 🔴 App-level, and that is a correction. The provider began as a per-block field, which let an
     * author choose an engine their app had no key for and get a silent placeholder on device. It
     * is set once in the console beside the credentials (Settings → Apps → Maps) and arrives here
     * the same way they do. A block that still names a provider wins, so flows published before
     * this keep rendering unchanged.
     *
     * Cached in prefs for the same reason the tokens are: the FIRST render after a cold launch
     * happens before the bootstrap round-trip returns, and a map that flips engine a second later
     * is worse than one that starts on the engine it ended on.
     */
    @JvmStatic
    var mapProvider: String?
        get() = hostMapProvider
            ?: remoteMapProvider
            ?: appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE)
                ?.getString(MAP_PROVIDER_KEY, null)
        set(value) { hostMapProvider = value }

    private var hostMapProvider: String? = null
    private var remoteMapProvider: String? = null
    private const val MAP_PROVIDER_KEY = "map_provider"

    internal fun applyRemoteMapProvider(provider: String?) {
        remoteMapProvider = provider
        val prefs = appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE) ?: return
        if (!provider.isNullOrEmpty()) prefs.edit().putString(MAP_PROVIDER_KEY, provider).apply()
        else prefs.edit().remove(MAP_PROVIDER_KEY).apply()
    }

    internal fun applyRemoteMapboxToken(token: String?) {
        remoteMapboxToken = token
        val prefs = appContext?.getSharedPreferences(MAPBOX_TOKEN_PREFS, Context.MODE_PRIVATE) ?: return
        if (!token.isNullOrEmpty()) prefs.edit().putString(MAPBOX_TOKEN_KEY, token).apply()
        else prefs.edit().remove(MAPBOX_TOKEN_KEY).apply()
    }

    /** Current config bundle version reported in events. */
    @JvmStatic var currentBundleVersion: Int = 0
        internal set

    /** The configured SDK-wrapper framework tag (native|flutter|
     * react_native); tagged on every event's device context. Defaults to "native". */
    @JvmStatic
    val framework: String get() = options.framework

    /**
     * The WRAPPER's own version (e.g. the npm package's `1.0.7`), injected by
     * the bridge and tagged on every event's device context as `framework_version`.
     *
     * `device.sdk_version` is always this NATIVE core's version, so before this field existed an RN
     * app was indistinguishable from a native one in the warehouse on every version column — every
     * `react_native` row in `raw.sdk_events` carried the core's version, never the wrapper's. The
     * value reached `options.frameworkVersion` and was then read by exactly one thing, `diagnose()`,
     * which prints to the developer's own console and never leaves the device.
     *
     * Null for a native host (there is no wrapper to name), and the envelope omits it in that case.
     */
    @JvmStatic
    val frameworkVersion: String?
        get() = if (options.framework == "native") null else options.frameworkVersion?.takeIf { it.isNotBlank() }

    /**
     * Firestore instance used by the SDK.
     * Uses a secondary Firebase app ("appdna") if google-services-appdna.json is found in assets,
     * otherwise falls back to the default Firebase app's Firestore instance.
     */
    internal var firestoreDB: FirebaseFirestore? = null
        private set

    // Internal managers
    private var apiKey: String? = null
    private var environment: Environment = Environment.PRODUCTION

    /** The base every request uses; set once in `configure`. */
    @Volatile internal var resolvedBaseUrl: String = Environment.PRODUCTION.baseUrl
        private set
    // `internal`, not `private`: the unit tests are a friend module, and the wrapper-attribution
    // fields (`framework`, `frameworkVersion`) are only observable through a configured options
    // object. They were untestable while this was private — which is why no test ever covered the
    // envelope's `framework` tag either. Still invisible to SDK consumers.
    internal var options: AppDNAOptions = AppDNAOptions()

    /**
     * Retained so the Adapty bridge (and its delegate) outlive
     * [initBillingModuleIfNeeded]. Null unless `billingProvider` is [BillingProvider.Adapty].
     */
    @Volatile
    internal var adaptyBridge: ai.appdna.sdk.integrations.AdaptyBridge? = null

    private var apiClient: ApiClient? = null
    private var identityManager: IdentityManager? = null
    // @Volatile so track()'s double-checked-locking fast path (below) sees the configure() publish; the
    // reserve-pre-init-seq-block + publish happen together under preInitLock.
    @Volatile private var eventTracker: EventTracker? = null
    private val preInitLock = Any()
    private var eventQueue: EventQueue? = null

    /**
     * The runtime settings in force ([ai.appdna.sdk.events.RuntimeSettings]): resolved at configure, re-resolved
     * when a bootstrap answer is applied.
     */
    @Volatile private var runtimeSettings: ai.appdna.sdk.events.RuntimeSettings.Resolved? = null

    /** Test readers: the runtime settings in force and the current event queue. */
    internal val runtimeSettingsForTest: ai.appdna.sdk.events.RuntimeSettings.Resolved? get() = runtimeSettings
    internal val eventQueueForTest: EventQueue? get() = eventQueue
    internal val remoteConfigManagerForTest: RemoteConfigManager? get() = remoteConfigManager
    private var remoteConfigManager: RemoteConfigManager? = null
    private var featureFlagManager: FeatureFlagManager? = null
    private var experimentManager: ExperimentManager? = null
    private var pushTokenManager: PushTokenManager? = null
    private var revenueCatBridge: RevenueCatBridge? = null
    /**
     * 🔴 `internal`, NOT `private` — SO A TEST CAN REACH THE PATH WHERE THE RETURN VALUE IS DECIDED.
     *
     * `presentPaywall` returns `hasPaywall(id)`: false for a typo'd id, so a wrapper's promise no longer
     * resolves "shown" when nothing was. But every test of that Boolean either called `PaywallManager`
     * directly, or called the facade on an UNCONFIGURED SDK — which returns early at the null-manager
     * guard and never reaches `val known` at all.
     *
     * So the line that computes the answer was untested, and `val known = true` passed the whole suite:
     * a typo'd paywall id would report success again, and nothing would catch it. The test could not
     * fail, because it could not get to the code.
     */
    internal var paywallManager: PaywallManager? = null
    private var onboardingFlowManager: OnboardingFlowManager? = null
    private var surveyManager: SurveyManager? = null
    private var webEntitlementManager: WebEntitlementManager? = null
    /** Every tracked event's route to in-app message and survey triggers. Built with the tracker. */
    @Volatile
    private var triggerDispatcher: ai.appdna.sdk.events.TriggerDispatcher? = null
    // SessionManager + MessageManager wired in configure().
    // Snapshot of the active message catalog kept alongside the manager so the
    // configProvider lambda has a stable read path when triggers evaluate.
    @Volatile
    internal var messageManager: ai.appdna.sdk.messages.MessageManager? = null
    /** Test seam: runs between building the MessageManager and publishing it (a host thread's call landing there). */
    @Volatile
    internal var beforeMessageManagerPublishForTesting: (() -> Unit)? = null
    internal var sessionManager: ai.appdna.sdk.core.SessionManager? = null
    @Volatile
    private var activeMessages: Map<String, ai.appdna.sdk.messages.MessageConfig> = emptyMap()
    // Journey-triggered pending-messages listener.
    private var pendingMessageListener: ai.appdna.sdk.messages.PendingMessageListener? = null
    private var deferredDeepLinkManager: DeferredDeepLinkManager? = null
    // Scale Layer 1 components
    private var eventDatabase: ai.appdna.sdk.storage.EventDatabase? = null
    private var connectivityMonitor: ai.appdna.sdk.network.ConnectivityMonitor? = null
    /** The SDK's connectivity monitor once configured (an onboarding step watches it for live validation). */
    internal val connectivity: ai.appdna.sdk.network.ConnectivityMonitor? get() = connectivityMonitor
    private var appContext: Context? = null

    // ── the analytics-consent signal ─────────────────────────────────────────────────────
    /** The sender of the current configure; null before `configure()` and after `shutdown()`. */
    private var consentSender: ai.appdna.sdk.consent.ConsentSignalSender? = null
    /** Row 0: a `setConsent` made while no sender exists, held until `configure()` writes it. */
    private var heldConsent: Boolean? = null
    private var consentRowZeroCall = false
    /** Test clock seam (process-static: the reset keeps it). Null in production. */
    @Volatile private var consentClockDispatcher: kotlinx.coroutines.CoroutineDispatcher? = null
    @Volatile private var consentClockNow: (() -> Long)? = null

    /** When the app was first installed on this device (epoch ms), or null when it cannot be read. */
    internal fun installEpochMs(): Long? =
        ai.appdna.sdk.config.ExperimentEligibilityContext.current(appContext, emptyMap()).installEpochMs
    private var bootstrapOrgId: String? = null
    private var bootstrapAppId: String? = null

    /**
     * Internal accessor used by manager classes (e.g. ScreenManager) that
     * need to launch host Activities from outside an Activity context.
     * Returns null when the SDK has not yet been configured.
     *
     * Required by ScreenHostActivity
     * launch path so `AppDNA.showScreen(id)` can present a real Activity
     * even when the caller didn't supply one (matches iOS where
     * `AppDNA.showScreen` reads the application's key window itself).
     */
    @JvmStatic
    fun getApplicationContext(): Context? = appContext

    // Captured to enable
    // `unregisterActivityLifecycleCallbacks` from shutdown().
    private var navigationInterceptorCallbacks:
        ai.appdna.sdk.screens.NavigationInterceptorActivityCallbacks? = null

    private var isConfigured = false
    // `isConfiguring` flips true
    // synchronously inside the `configure()` guard (before the bootstrap
    // coroutine launches) so concurrent / early second `configure(...)`
    // calls don't double-construct EventTracker/EventQueue, double-register
    // NavigationInterceptorActivityCallbacks, double-fetch FCM token, or
    // launch `performBootstrap` twice. `isConfigured` keeps its post-
    // bootstrap semantic for the `onReady` callback gate.
    @Volatile
    private var isConfiguring = false
    // `scope` must be reassignable so
    // `configure()` after `shutdown()` lands on a live CoroutineScope.
    // Previously `val scope` + `scope.cancel()` in shutdown() left the
    // SDK silently unready on re-configure (performBootstrap would skip).
    private var scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val readyCallbacks = mutableListOf<() -> Unit>()

    /**
     * Monotonic configure generation, bumped under `synchronized(this)` by every accepted `configure()`
     * AND by every `shutdown()`. `performBootstrap` carries the value it was launched with and drops its
     * result once the epoch has moved on — iOS `configureEpoch` (AppDNA.swift), same rule.
     *
     * Cancelling `scope` in `shutdown()` is not enough on its own: the bootstrap body has no suspension
     * point after the network call, so a `shutdown()` that lands once the response is in (a runtime-lock
     * delegate that shuts the SDK down, Firestore fetch, bundle load) used to run on to `isConfigured =
     * true` on a shut-down SDK — which then refused every later `configure()` as "called multiple
     * times". Across `shutdown(); configure()` the same late bootstrap marked the NEW configure ready
     * (and fired its `onReady`) before the new bootstrap had answered.
     */
    private var configureEpoch = 0

    /** True while [epoch] is still the live configure (no `shutdown()` / later `configure()` since). */
    private fun isCurrentConfigure(epoch: Int): Boolean = synchronized(this) { configureEpoch == epoch }

    /** Test-only: bootstrap results applied (ready) and dropped as stale. Each bootstrap ends in one. */
    private val bootstrapsApplied = java.util.concurrent.atomic.AtomicInteger(0)
    private val bootstrapsDropped = java.util.concurrent.atomic.AtomicInteger(0)
    internal fun bootstrapOutcomesForTest(): Pair<Int, Int> = bootstrapsApplied.get() to bootstrapsDropped.get()
    internal fun isReadyForTest(): Boolean = synchronized(this) { isConfigured }

    /**
     * Whether the SDK has finished configuring — the same condition [onReady] fires on, readable
     * synchronously.
     *
     * ⚠️ This is "the bootstrap has settled and the managers are wired", NOT "the remote config has
     * arrived". The remote fetch is STARTED by configure and not awaited, so a flow that exists
     * only server-side can still be absent just after this turns true; `remoteConfig.onChanged` is
     * what fires for fetched values. What it does guarantee is that any BUNDLED config has been
     * loaded, because that happens before this flips.
     *
     * 🔴 This exists because a host could not tell two very different answers apart.
     * `present()` returns `false` both when a flow does not exist and when the SDK simply has not
     * loaded its config yet, and on a COLD FIRST LAUNCH that second window is long: measured at
     * ~20-25s on a Pixel-class emulator, because `configure` reaches `loadConfigBundle()` only
     * after a cold Firebase init and a bootstrap round trip (plus up to three retries on a bad
     * network). On every later launch the cached config is already on disk and the window closes
     * before a user can reach a button, which is why this only ever looks like a first-launch bug.
     *
     * A host with a button a user can press during that window should check this and retry, rather
     * than treat `false` as "that flow is gone".
     */
    @JvmStatic
    val isReady: Boolean get() = synchronized(this) { isConfigured }
    internal fun bootstrapOrgIdForTest(): String? = synchronized(this) { bootstrapOrgId }

    private fun dropStaleBootstrap(epoch: Int) {
        Log.info("Bootstrap result for configure #$epoch, since shut down or replaced — dropped")
        bootstrapsDropped.incrementAndGet()
    }

    // Pre-init event buffer. Calls to track() that arrive before
    // configure() finishes wiring the EventTracker land here. Drained on first
    // setEventQueue call (after configure completes constructing the EventQueue).
    // Cap = 200; on overflow we log + drop the OLDEST so the most recent action
    // (e.g. a deep-link tap that triggered the configure call) survives.
    private const val PRE_INIT_BUFFER_CAP = 200
    // Last tap handled by handlePushTap / push.handleTapData — its `delivery_id ?: push_id`, persisted
    // to dedup re-delivery across Activity re-creation / process death (PushIdempotency).
    internal const val KEY_LAST_HANDLED_PUSH_TAP = "appdna.last_handled_push_tap_id"
    // The last [PushIdempotency.TAP_CAP] handled taps (a JSON array, oldest first) — one key was not
    // enough: tap A, tap B, process death, the Activity restored with intent A re-fired A. The
    // single key above is still read, for a tap handled by an older SDK version.
    internal const val KEY_HANDLED_PUSH_TAPS = "appdna.handled_push_tap_ids"
    // Pre-init overflow drops can't touch the persisted DroppedEventsCounter yet
    // (no app Context before configure()), so accrue them in memory and fold into the durable counter
    // once configure() initializes it.
    private val preInitDroppedCount = java.util.concurrent.atomic.AtomicInteger(0)
    private data class PreInitEvent(val name: String, val properties: Map<String, Any>?)
    private val preInitBuffer = java.util.concurrent.LinkedBlockingQueue<PreInitEvent>(PRE_INIT_BUFFER_CAP)

    // Most recent screen name observed by NavigationInterceptor
    // / ScreenManager / Compose hosts. Surfaced into every event envelope as
    // `context.screen` for zero-code attribution. Updated through
    // [notifyScreenAppeared] (already public) so no extra API required.
    @Volatile private var lastScreenName: String? = null

    // MARK: - Public API: Initialization

    /**
     * Configure the SDK. Call once at Application.onCreate().
     */
    @JvmStatic
    fun configure(
        context: Context,
        apiKey: String,
        environment: Environment = Environment.PRODUCTION,
        options: AppDNAOptions = AppDNAOptions()
    ) {
        synchronized(this) {
            // Guard against BOTH
            // post-bootstrap (`isConfigured`) and in-flight (`isConfiguring`)
            // re-entrancy. Without the in-flight guard, a second configure()
            // call before bootstrap completes would double-construct managers
            // and double-register lifecycle callbacks.
            if (isConfigured || isConfiguring) {
                Log.warning("AppDNA.configure() called multiple times — ignoring")
                return
            }
            isConfiguring = true
            configureEpoch += 1
            val epoch = configureEpoch

            this.apiKey = apiKey
            this.environment = environment
            this.options = options
            Log.level = options.logLevel
            // reported on sdk_initialized / session_start; set before the first session starts.
            ai.appdna.sdk.billing.BillingSetupReport.requestedProvider = options.billingProvider.type
            // Pin host-supplied icon for AppDNAMessagingService
            // / RichPushHandler. `0` keeps fallback resolution active.
            this.notificationIcon = options.notificationIcon

            Log.info("Configuring AppDNA SDK v$sdkVersion (${environment.name})")

            // Validate API key format
            if (!apiKey.startsWith("adn_live_") && !apiKey.startsWith("adn_test_")) {
                Log.error("API key format invalid. Keys must start with 'adn_live_' (production) or 'adn_test_' (sandbox). Got: ${apiKey.take(10)}...")
            }

            // Firebase asset I/O (loadSecondaryFirebaseOptions
            // reads google-services-appdna.json and parses JSON) is moved off
            // the configure-thread (Main on Application.onCreate()) into the
            // bootstrap coroutine on Dispatchers.IO. Until bootstrap finishes
            // `firestoreDB` stays null — every consumer already null-checks it
            // (`firestoreDB?.collection(...)`), so the lazy init is safe.

            this.appContext = context.applicationContext
            // Init the monotonic seq counter BEFORE draining the pre-init buffer,
            // so drained + post-configure events all draw from the persisted (restart-surviving) counter.
            ai.appdna.sdk.events.ClientSeqCounter.init(context)
            // Init the durable dropped-events counter. The pre-init overflow fold is
            // deferred to the atomic publish block below (under preInitLock) so overflow drops that occur
            // DURING configure() — before eventTracker is published — are captured, not lost.
            ai.appdna.sdk.events.DroppedEventsCounter.init(context)
            // the install's attribution survives relaunch (setAttribution before configure persists now).
            ai.appdna.sdk.core.AttributionTargeting.attach(context)
            // the previous launch's segment membership answer, for segment-targeted messages before the network answers.
            ai.appdna.sdk.core.SegmentMembership.attach(context)
            val appContext = this.appContext ?: run {
                Log.error("AppDNA not initialized — call configure() with valid context")
                return
            }
            val appVersion = try {
                appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "0.0.0"
            } catch (_: Exception) { "0.0.0" }

            // 1. Initialize storage
            val storage = LocalStorage(appContext)

            // Initialize cross-module session data store
            ai.appdna.sdk.core.SessionDataStore.initialize(appContext)

            // Custom-font loader: lets any element render a hosted .ttf/.otf font URL.
            ai.appdna.sdk.core.FontLoader.init(appContext)

            // 2. Initialize identity
            val identityMgr = IdentityManager(storage)
            this.identityManager = identityMgr

            // 3. Initialize networking
            // Resolved ONCE: the test-only override (debuggable + SANDBOX), else
            // the environment's base. Every URL the SDK builds reads `resolvedBaseUrl`.
            resolvedBaseUrl = try {
                val info = appContext.packageManager.getApplicationInfo(
                    appContext.packageName, android.content.pm.PackageManager.GET_META_DATA,
                )
                ai.appdna.sdk.network.resolveBaseUrl(info, info.metaData, environment)
            } catch (_: Exception) {
                environment.baseUrl
            }
            val client = ApiClient(apiKey, resolvedBaseUrl)
            this.apiClient = client

            // Consent-signal row 0 → row 3. A `setConsent` made before a sender existed is written now, BEFORE the
            // tracker reads consent below, and the sender built here treats it as a setConsent (row 1) would.
            heldConsent?.let { ai.appdna.sdk.storage.ConsentStore.setDecision(appContext, it) }
            heldConsent = null
            val consentRowZero = consentRowZeroCall
            consentRowZeroCall = false
            ai.appdna.sdk.consent.ConsentTestLatch.pass("configure_hold")
            val consentSignal = ai.appdna.sdk.consent.ConsentSignalSender(
                baseDispatcher = consentClockDispatcher ?: Dispatchers.Default,
                nowMs = consentClockNow ?: { System.currentTimeMillis() },
                persistence = ai.appdna.sdk.consent.PrefsConsentSignalPersistence(appContext),
                post = { body -> client.postConsentOnce(ai.appdna.sdk.consent.ConsentSignalSender.PATH, body) },
                handoff = { ev -> consentHandoff(ev) },
            )
            consentSender = consentSignal
            identityMgr.currentIdentity.let { id ->
                consentSignal.configure(
                    ai.appdna.sdk.consent.ConsentSyncTable.Triple(
                        id.anonId, id.userId,
                        ai.appdna.sdk.storage.ConsentStore.effectiveConsent(appContext, options.requireConsent),
                    ),
                    consentRowZero,
                )
            }

            // 4. Initialize event system
            // Tag every emitted event with the active SDK
            // environment ("production" / "sandbox") so ingest can route
            // test-key traffic to the sandbox dataset.
            val envTag = environment.name.lowercase()
            val tracker = EventTracker(identityMgr, appVersion, envTag)
            // Trigger routing exists from the tracker's first event (the pre-init drain and the session
            // start are tracked before the message and survey managers exist): those events are held by
            // the dispatcher and evaluated once the managers attach (below) and the config is ready.
            val triggers = ai.appdna.sdk.events.TriggerDispatcher()
            this.triggerDispatcher = triggers
            tracker.triggerSink = { e, props -> triggers.record(e, props) }
            // Resolve consent from the PERSISTED decision before
            // anything can be tracked — including the pre-init buffer drain and `sdk_initialized`.
            // A denied user used to be silently re-opted-in on every cold start.
            tracker.setInitialConsent(
                ai.appdna.sdk.storage.ConsentStore.effectiveConsent(appContext, options.requireConsent)
            )
            // NB: eventTracker is published LATER, atomically with the pre-init seq reservation.

            // Initialize EventDatabase (SQLite) and ConnectivityMonitor
            val eventDb = ai.appdna.sdk.storage.EventDatabase(appContext)
            eventDb.migrateFromSharedPreferences(storage) // One-time migration
            this.eventDatabase = eventDb

            val connMonitor = ai.appdna.sdk.network.ConnectivityMonitor(appContext)
            this.connectivityMonitor = connMonitor

            // Pass the application context + a background scheduler
            // so EventQueue can register a ProcessLifecycleOwner observer and hand
            // off remaining events to WorkManager when the app is backgrounded.
            // The base this configure resolved, not the property at call time: the queue's final flush
            // schedules through this after `shutdown()`, when a later `configure()` may have changed it.
            val workerBaseUrl = resolvedBaseUrl
            val bgScheduler = object : ai.appdna.sdk.events.BackgroundUploadScheduler {
                override fun scheduleIfNeeded() {
                    try {
                        ai.appdna.sdk.background.EventUploadWorker.scheduleIfNeeded(
                            appContext, apiKey, workerBaseUrl, eventDb
                        )
                    } catch (e: Throwable) {
                        Log.warning("Background upload schedule failed: ${e.message}")
                    }
                }
            }

            // Runtime settings before any bootstrap: the host's values, else the built-in defaults.
            val initialRuntime = ai.appdna.sdk.events.RuntimeSettings.resolveAll(options, null)
            runtimeSettings = initialRuntime
            val eq = EventQueue(
                apiClient = client,
                eventDatabase = eventDb,
                connectivityMonitor = connMonitor,
                batchSizeCap = initialRuntime.batchSizeCap,
                flushInterval = initialRuntime.flushInterval,
                context = appContext,
                backgroundUploadScheduler = bgScheduler
            )
            this.eventQueue = eq
            tracker.setEventQueue(eq)

            // Drain the pre-init buffer, RESERVE a contiguous
            // client_seq block for those events, AND publish eventTracker — all ATOMICALLY under
            // preInitLock. This closes the window: a concurrent track() (which takes the same lock on its
            // slow path) either buffered BEFORE (→ included in `drained`) or, once eventTracker is visible,
            // mints a seq AFTER the reserved block. It can NEVER mint DURING the reserve and land below an
            // earlier pre-init event. (Android can't stamp pre-configure — no Context/prefs before
            // configure(); iOS stamps at facade track() time instead.)
            val drained = ArrayList<PreInitEvent>()
            val reserved: LongArray
            synchronized(preInitLock) {
                preInitBuffer.drainTo(drained)
                reserved = LongArray(drained.size) { ai.appdna.sdk.events.ClientSeqCounter.next() }
                // Fold ALL pre-init overflow drops now, still under the lock — every
                // overflow increment happened in track()'s buffer path under this same lock, so this
                // captures the ones accrued DURING configure() (the early fold missed them).
                ai.appdna.sdk.events.DroppedEventsCounter.increment(preInitDroppedCount.getAndSet(0))
                this.eventTracker = tracker // publish LAST, holding the lock — post-configure mints now follow the block
            }
            if (drained.isNotEmpty()) {
                Log.info { "Draining ${drained.size} pre-init buffered event(s) into tracker" }
                for ((i, entry) in drained.withIndex()) {
                    tracker.track(entry.name, entry.properties, reserved[i])
                }
            }

            // Wire the screen-name source so every event
            // envelope can pick up `context.screen` for zero-code attribution.
            // The latest screen is tracked via [updateCurrentScreen] which
            // NavigationInterceptor + ScreenManager call as the user navigates
            // (wired in a follow-up item; field stays null safely until then).
            tracker.setScreenProvider { lastScreenName }

            // Wire push-id provider so subsequent events fold
            // the most-recent push_id into `context.push_id` for attribution
            // (rolling 30-minute window managed by PushSessionContext).
            tracker.setPushIdProvider {
                ai.appdna.sdk.integrations.PushSessionContext.currentPushId(appContext)
            }

            // 5. Initialize push token manager (v0.4: backend registration)
            this.pushTokenManager = PushTokenManager(context, storage, tracker, client) {
                val id = identityManager?.currentIdentity
                id?.anonId to id?.userId
            }
            push.manager = this.pushTokenManager
            // Links an SDK surface routes from here (a push that launched the app) wait a short grace for the
            // host's deep-link delegate before they fall back to the OS, which opens them with this context.
            deepLinks.appContext = context.applicationContext
            deepLinks.configuredAt = System.currentTimeMillis()

            // The FCM token is fetched by the bootstrap, right after the SDK's own "appdna" FirebaseApp
            // exists (see performBootstrap). Fetching it here ran before that app was created, so the
            // request fell back to the host's default app: no token at all when the host has no
            // Firebase of its own, or a token from the host's project, which AppDNA cannot deliver to.

            // Drain any FCM token buffered
            // by `onNewPushToken()` calls that fired before `configure()`.
            val pending = pendingPushTokenBeforeConfigure
            if (pending != null) {
                pendingPushTokenBeforeConfigure = null
                try {
                    this.pushTokenManager?.onNewToken(pending)
                    Log.info("Drained pre-configure FCM push token buffer")
                } catch (e: Throwable) {
                    Log.warning("Replaying pre-configure FCM token failed: ${e.message}")
                }
            }

            // 6. Initialize config managers (Firestore)
            val remoteCfg = RemoteConfigManager(
                firestorePath = null, // Set after bootstrap
                storage = storage,
                configTTL = initialRuntime.configTTL
            )
            // Wire EventTracker so RemoteConfigManager.fetchConfigs()
            // can emit a `config_fetched` event after each successful refresh.
            remoteCfg.eventTracker = tracker
            this.remoteConfigManager = remoteCfg

            this.featureFlagManager = FeatureFlagManager(remoteCfg)
            // `onChanged` callbacks the host registered before configure (or before a
            // shutdown → configure) attach now, before the first fetch can fire a change.
            remoteConfig.attach(remoteCfg)
            featureFlagManager?.let { features.attach(it) }

            val expManager = ExperimentManager(
                remoteConfigManager = remoteCfg,
                identityManager = identityMgr,
                eventTracker = tracker,
                // Targeting reads the app version and first-install time from the package info.
                eligibilityContext = { traits ->
                    ai.appdna.sdk.config.ExperimentEligibilityContext.current(appContext, traits)
                },
            )
            this.experimentManager = expManager

            // Every event envelope now carries
            // `context.experiment_exposures` so BigQuery ETL can attribute
            // conversions to the variant the user was bucketed into.
            tracker.setExperimentExposureProvider {
                // getExposures() now returns named ExposureEntry
                // values; map to the EventTracker's ExperimentExposure wire shape.
                expManager.getExposures().map { entry ->
                    ai.appdna.sdk.events.ExperimentExposure(entry.experimentId, entry.variant)
                }
            }

            // Paywall & onboarding managers.
            // Surface managers receive the ExperimentManager so
            // they can consult it for a running experiment targeting the surface+
            // entity being presented (treatment → render variant payload; control/
            // none → render the active entity through the normal path).
            //
            // Each of the five is built in ISOLATION, under the same names iOS
            // uses. A constructor that throws leaves its own manager null and is reported through
            // `onInitDegraded`; it does NOT abort configure(), which would cost the host every
            // remaining subsystem, `isConfigured`, `sdk_initialized`, and every `onReady` callback.
            this.paywallManager = initSubsystem("paywall") {
                PaywallManager(
                    remoteConfigManager = remoteCfg,
                    eventTracker = tracker,
                    experimentManager = expManager
                )
            }

            this.onboardingFlowManager = initSubsystem("onboarding") {
                OnboardingFlowManager(
                    remoteConfigManager = remoteCfg,
                    eventTracker = tracker,
                    experimentManager = expManager
                )
            }

            // v0.3 managers
            this.surveyManager = initSubsystem("surveys") {
                SurveyManager(appContext, tracker, client, expManager, holdTriggers = { triggers.holdForThankYou(it) })
            }
            this.webEntitlementManager = initSubsystem("web_entitlements") {
                WebEntitlementManager(tracker, appContext)
            }
            // Per-user journey message listener.
            this.pendingMessageListener = initSubsystem("in_app_messages") {
                ai.appdna.sdk.messages.PendingMessageListener(tracker, appContext)
            }

            // Wire survey config updates from RemoteConfigManager to SurveyManager
            remoteCfg.surveyUpdateHandler = { rawSurveys ->
                val parsed = rawSurveys.mapNotNull { (key, data) ->
                    SurveyConfig.fromMap(data)?.let { key to it }
                }.toMap()
                surveyManager?.updateConfigs(parsed)
            }

            // SessionManager — observes ProcessLifecycle to emit
            // session_start / session_end / app_open / app_close with 30-min idle rotation.
            this.sessionManager = initSubsystem("sessions") {
                ai.appdna.sdk.core.SessionDataStore.instance?.let { sds ->
                    ai.appdna.sdk.core.SessionManager(appContext, tracker, sds).also { it.start() }
                }
            }

            // MessageManager — trigger evaluator + frequency tracker
            // + presentation queue + delegate veto. Renderer separate (InAppMessageRenderer)
            // per architectural split.
            this.messageManager = initSubsystem("in_app_messages") {
                ai.appdna.sdk.core.SessionDataStore.instance?.let { _ ->
                    ai.appdna.sdk.messages.MessageManager(
                        context = appContext,
                    // Read live
                    // from RemoteConfigManager so Firestore-published
                    // in-app messages reach the manager. Previous
                    // configProvider returned the dead `activeMessages`
                    // field which was never written. Now reads
                    // remoteConfigManager.getActiveMessages() each call
                    // (also picks up updates after Firestore re-fetch).
                        configProvider = { remoteConfigManager?.getActiveMessages() ?: activeMessages },
                        // Experiment-aware presentation.
                        experimentManager = expManager,
                    )
                }
            }.also { beforeMessageManagerPublishForTesting?.invoke() }
            // Published first, THEN given the host's delegate / veto: a `setDelegate` on another thread
            // between the two either sees this manager or is read by `applyTo` (both synchronized on the
            // module). Applied before publishing, a delegate set in that window reached neither.
            this.messageManager?.let { inAppMessages.applyTo(it) }

            // Trigger evaluation, message then survey (iOS order). The managers exist now; the config is
            // ready at once when an earlier launch's config is cached on disk, else when the first fetch
            // reaches the server. Until both, the events tracked so far (the session start, the
            // cold-launch `app_open`, the pre-init drain) are held, in order.
            triggers.attach { surface, e, props ->
                when (surface) {
                    ai.appdna.sdk.events.TriggerDispatcher.Surface.MESSAGE ->
                        messageManager?.onEvent(e, props ?: emptyMap())
                    ai.appdna.sdk.events.TriggerDispatcher.Surface.SURVEY ->
                        surveyManager?.onEvent(e, props)
                    // Screen triggers. Nothing called them before, so no screen ever auto-presented.
                    ai.appdna.sdk.events.TriggerDispatcher.Surface.SCREEN ->
                        ai.appdna.sdk.screens.ScreenManager.shared.evaluateTriggers(e, props)
                }
            }
            remoteCfg.onFetchSucceeded = {
                triggers.markConfigReady()
                // Segment-targeted messages need the user's membership; asked once the published messages are known.
                requestSegmentMembership(segmentIdsOfActiveMessages())
            }
            if (remoteCfg.hadDiskCache) triggers.markConfigReady()

            // NavigationInterceptor — observes Activity resume to
            // fire registered hooks. Compose-only screens use AppDNA.notifyScreenAppeared(...).
            // Capture the callback
            // instance so shutdown() can `unregisterActivityLifecycleCallbacks`
            // and a subsequent configure() doesn't double-register (which
            // would fire screen events twice).
            val navCallbacks = ai.appdna.sdk.screens.NavigationInterceptorActivityCallbacks(
                ai.appdna.sdk.screens.NavigationInterceptor.shared
            )
            navigationInterceptorCallbacks = navCallbacks
            (appContext as? android.app.Application)?.registerActivityLifecycleCallbacks(navCallbacks)
            // Which Activity presents each SDK surface (a controller purchase's provider UI stays visible).
            ai.appdna.sdk.billing.ProviderUiCover.install(appContext as? android.app.Application)

            // Initialise the
            // SectionRegistry. iOS fills `SectionRegistry.shared` when it is first touched
            // (`makeFilled`). Without this every SDUI screen renders
            // NOTHING because AppDNAScreenSlot dispatches through an empty
            // registry. Module wrappers (paywall/onboarding/survey/messages)
            // are registered via the registerModuleSections() extension.
            try {
                ai.appdna.sdk.screens.SectionRegistry.registerBuiltInSections()
                ai.appdna.sdk.screens.sections.registerAllModuleSections()
            } catch (e: Throwable) {
                Log.warning("SectionRegistry init failed: ${e.message}")
            }

            // Schedule periodic 15-minute remote-config refresh
            // via WorkManager. Idempotent — safe across configure() races.
            try {
                ai.appdna.sdk.background.ConfigRefreshWorker.schedule(appContext)
            } catch (e: Throwable) {
                Log.warning("ConfigRefreshWorker.schedule failed: ${e.message}")
            }

            // 7. Bootstrap (fetch orgId/appId, then Firestore configs)
            scope.launch {
                performBootstrap(client, remoteCfg, tracker, epoch)
            }
        }
    }

    // MARK: - Public API: Identity

    /**
     * The anonymous id AppDNA keys this install's events by before (and after) [identify].
     *
     * Give it to your mobile measurement partner as its customer user id **before the MMP's own start call**, so the
     * MMP's install postback carries it and AppDNA can join the install to this person (AppsFlyer `setCustomerUserId`,
     * Adjust global callback parameter `appdna_user_id`, Singular `setCustomUserId`).
     *
     * Stable for the life of the install: it survives app restarts, [identify] and [reset], and changes only when the
     * app's data is cleared or it is installed again. `null` until [configure] has been called (the id lives in the
     * SDK's storage, which needs the application context); call it right after [configure].
     */
    @JvmStatic
    fun getAnonymousId(): String? = identityManager?.currentIdentity?.anonId

    /**
     * Hand AppDNA the install's attribution from your mobile measurement partner's on-device callback (AppsFlyer
     * `onConversionDataSuccess`, Adjust's attribution callback, Singular's attribution / deferred deep link handler),
     * so onboarding flows, paywalls, experiments and messages can target it at once, before any server postback.
     *
     * Standard fields (snake_case or camelCase): `network` (or `source` / `media_source`), `channel`, `campaign`,
     * `campaign_id`, `adset`, `adset_id`, `ad`, `ad_id`, `creative`, `keyword`, `placement`, `site_id`, `is_organic`,
     * `attribution_type`, `install_country`, `mmp`. Put the MMP's own parameters (`af_sub1`, `deep_link_value`, …)
     * under `raw`; any other top-level key is kept under `raw` too. Audience rules read them as
     * `attribution.<field>` and `attribution.param.<key>`.
     *
     * Stored on the device (it survives restarts and [reset]: it describes the install, not the user) and sent as the
     * `attribution_set` event. A server postback from the MMP takes precedence over it in analytics. Calling it again
     * replaces the stored attribution. Safe to call before [configure] (persisted once configure runs).
     */
    @JvmStatic
    fun setAttribution(attribution: Map<String, Any?>) {
        val stored = ai.appdna.sdk.core.AttributionTargeting.store(attribution)
        @Suppress("UNCHECKED_CAST")
        track("attribution_set", stored.filterValues { it != null } as Map<String, Any>)
    }

    /**
     * Calls back `true` once attribution is stored (at once if [setAttribution] was already called, on this or an
     * earlier launch), or `false` after [timeoutMs] (default 1500) when none arrived, so the first onboarding or paywall
     * can wait briefly for the MMP before falling back to the default. Present inside the callback. A wait that runs
     * out is remembered: a later launch with still no attribution answers `false` at once. Call it after [configure].
     * The callback runs on the main thread.
     */
    @JvmStatic
    @JvmOverloads
    fun waitForAttribution(timeoutMs: Long = 1500L, callback: (Boolean) -> Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        ai.appdna.sdk.core.AttributionTargeting.whenReady(
            timeoutMs,
            schedule = { ms, fire -> main.postDelayed(fire, ms) },
        ) { arrived ->
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) callback(arrived)
            else main.post { callback(arrived) }
        }
    }

    /** The shared fixture `identity/anonymous_id_*` drives [getAnonymousId] over an identity it builds. */
    internal fun setIdentityManagerForTest(manager: IdentityManager?) { identityManager = manager }

    /**
     * Link the anonymous device to a known user.
     */
    @JvmStatic
    @JvmOverloads
    fun identify(userId: String, traits: Map<String, Any>? = null) {
        // Only JSON values and the SDK's own LocationData (sent as its answer map) leave the device; any
        // other value is dropped with a warning naming its key, never sent as null ([IdentifyTraits]).
        @Suppress("NAME_SHADOWING")
        val traits = ai.appdna.sdk.core.IdentifyTraits.sanitize(traits)
        // Capture pre-identify ids so the backend alias call + identify event
        // can include the previous values (iOS parity, AppDNA.swift:185-216).
        val previousAnonId = identityManager?.currentIdentity?.anonId
        val previousUserId = identityManager?.currentIdentity?.userId

        // Cross-account-leak defence — anchor the device's "first
        // identifier" the first time anyone identifies. Untagged
        // historical purchases (e.g. SDK-driven onboarding-paywall
        // purchases that fired BEFORE the host identified anyone) are
        // scoped to this anchor so a later user-switch can't inherit
        // them. Idempotent — a later identify(B) does NOT change the
        // anchor; that user gets `DenyUntaggedOtherUser` for untagged
        // purchases. Mirrors iOS AppDNA.swift behaviour. See
        // EntitlementOwnerFilter for the full decision matrix.
        //
        // Recorded BEFORE the inner identityManager.identify(...) call
        // so that any downstream observer that immediately reads
        // `firstIdentifiedToken()` sees the anchor populated. The
        // resolver's recordFirstIdentifiedUserIdIfNeeded is
        // `@Synchronized`, so concurrent identify() calls from
        // different threads will agree on a single "first" winner.
        ai.appdna.sdk.billing.AppAccountTokenResolver.recordFirstIdentifiedUserIdIfNeeded(userId)

        // Identity changed → clear the device-global subscription snapshot, or the new user's first
        // reconcile diffs their (user-filtered) entitlements against the PREVIOUS user's snapshot and
        // fabricates a phantom subscription_canceled/_renewal_failed. A fresh baseline emits nothing.
        if (previousUserId != userId) {
            appContext?.let {
                ai.appdna.sdk.billing.NativeBillingManager.clearPersistedSnapshot(ai.appdna.sdk.storage.LocalStorage(it))
            }
        }

        identityManager?.identify(userId, traits)
        // a user change while analytics is declined re-signals with the new user (rows 1 / 2).
        if (previousUserId != userId) notifyConsentUserChanged()
        // Segment membership is per user: the new user's is asked for (the old answer no longer applies to them).
        if (previousUserId != userId) requestSegmentMembership(segmentIdsOfActiveMessages())
        // The push token's server row now names this user.
        pushTokenManager?.reregister()

        // "Clearing": identify to a DIFFERENT non-null user runs
        // stop → clear → start (anonymous → first user is exempt). The switch and the re-point happen
        // under the SDK lock; the cache's clear() fans onEntitlementsChanged([]) out AFTER it.
        val billingMgr = billing.manager
        billingOnIdentitySwitch(userId, previousUserId)

        // Emit local `identify` event so the existing client
        // pipeline (BigQuery alias resolution + experiment exposure ledger)
        // sees the user-id transition immediately.
        track(
            IDENTIFY_EVENT,
            buildIdentifyProps(
                userId = userId,
                previousAnonId = previousAnonId,
                previousUserId = previousUserId,
                traits = traits,
            ),
        )

        // Fire-and-forget POST to /api/v1/sdk/identify so the
        // backend can stitch anon → user identities even if the user never
        // emits another event. Retries on 5xx/network are handled inside
        // ApiClient.post() (called by postFireAndForget).
        // Align body to iOS
        // AppDNA.swift:206-210 (`anon_id`, `user_id`, optional `traits`
        // only). The previous code added `device_id` which iOS never
        // emits, breaking backend canonical-shape parity.
        try {
            val body = JSONObject()
            body.put("anon_id", previousAnonId ?: "")
            body.put("user_id", userId)
            if (traits != null) body.put("traits", JSONObject(traits))
            apiClient?.postFireAndForget("/api/v1/sdk/identify", body.toString())
        } catch (e: Exception) {
            Log.warning { "Failed to post identify alias: ${e.message}" }
        }

        // Start web entitlement observer for this user (v0.3)
        val orgId = bootstrapOrgId
        val appId = bootstrapAppId
        if (orgId != null && appId != null) {
            webEntitlementManager?.startObserving(orgId, appId, userId)
            // Journey in-app messages: the anon id stays listened on (a journey that enrolled this device
            // anonymously keeps delivering there), and the user id joins it.
            followPendingMessages()
            // Re-point the Firestore entitlement listener at the new user (owning only).
            if (previousUserId != userId) {
                synchronized(this@AppDNA) {
                    billingMgr?.takeIf { it.ownsTransactions }?.entitlementCache?.startObserving(orgId, appId, userId)
                }
            }
        }

        // Silently refresh the entitlement cache so the
        // next paywall_trigger entitlement gate reflects the
        // identified user's current Play Billing subscriptions, not the
        // prior anonymous user's empty entitlements. Fire-and-forget on
        // the SDK's lifecycle-bound `scope` (cancelled on shutdown);
        // identify is not blocked on completion. Errors are swallowed
        // inside refreshEntitlementCache. Mirrors iOS AppDNA.identify.
        //
        // The refresh runs PurchaseCompletion (it may report an unreported purchase), then
        // Trigger (iii) — the drain after identify — delivers purchases queued for this user.
        scope.launch { billingAfterIdentify(userId, previousUserId) }
    }

    /**
     * The billing half of [identify], part 1 — run synchronously inside it: identify to a DIFFERENT
     * non-null user runs stop → clear (anonymous → first user is exempt, "Clearing") and drops
     * the in-memory reported-since-identity list. `internal` so the fixture drivers run THIS code
     * rather than a copy of it.
     */
    internal fun billingOnIdentitySwitch(userId: String, previousUserId: String?) {
        if (previousUserId == null || previousUserId == userId) return
        val billingMgr = billing.manager
        synchronized(this@AppDNA) { billingMgr?.entitlementCache?.stopObserving() }
        billingMgr?.entitlementCache?.clear()
        appContext?.let { ai.appdna.sdk.billing.EntitlementCache.clearPersisted(it) }
        billingMgr?.completion?.noteIdentityCleared()
    }

    /**
     * The billing half of [identify], part 2 — launched after it: record the identified user (the
     * owner-token set), the silent refresh (`PurchaseCompletion` IDENTIFY_REFRESH), then drain trigger
     * (iii). `internal` for the fixture drivers.
     */
    internal suspend fun billingAfterIdentify(userId: String, previousUserId: String?) {
        val mgr = billing.manager
        if (mgr == null) {
            billing.refreshEntitlementCache()
            return
        }
        mgr.completion.noteIdentified(userId, previousUserId)
        mgr.refreshEntitlementCache(anonymousToFirstUser = previousUserId == null)
        mgr.triggerDrain()
    }

    /**
     * The billing half of [reset] ("Clearing"): stop → clear the entitlement cache (memory and
     * disk). Queued purchase deliveries of other identities are kept, never delivered across
     * identities. `internal` for the fixture drivers.
     */
    internal fun billingOnReset() {
        billing.manager?.let { m ->
            m.entitlementCache.stopObserving()
            m.entitlementCache.clear()
            m.completion.noteIdentityCleared()
        }
        appContext?.let { ai.appdna.sdk.billing.EntitlementCache.clearPersisted(it) }
    }

    /**
     * Get current user traits (for audience evaluation).
     */
    fun getUserTraits(): Map<String, Any> {
        return identityManager?.currentIdentity?.traits ?: emptyMap()
    }

    /** The key the segment membership answer is kept under for the current user (identified user, else anon id). */
    internal fun segmentUserKey(): String? = identityManager?.currentIdentity?.let {
        ai.appdna.sdk.core.SegmentMembership.userKey(it.anonId, it.userId)
    }

    /**
     * Ask AppDNA which of [ids] the current user is in, unless a fresh answer for this user already covers them (one
     * request at a time, off the main thread). Segment-targeted in-app messages are gated on the answer.
     */
    internal fun requestSegmentMembership(ids: Set<String>) {
        if (ids.isEmpty()) return
        val client = apiClient ?: return
        val identity = identityManager?.currentIdentity ?: return
        val ttlMs = (remoteConfigManager?.currentConfigTTL ?: 300L) * 1000L
        scope.launch {
            runCatching {
                ai.appdna.sdk.core.SegmentMembership.refresh(ids, identity.anonId, identity.userId, ttlMs) { path, body ->
                    client.postForResult(path, body).let { it.status to it.body }
                }
            }.onFailure { Log.debug("[Segments] membership refresh failed: ${it.message}") }
        }
    }

    /** The segment ids the published in-app messages target. */
    private fun segmentIdsOfActiveMessages(): Set<String> =
        (remoteConfigManager?.getActiveMessages() ?: activeMessages).values.flatMap { it.audience?.ids ?: emptySet() }.toSet()

    /**
     * Points the journey in-app message listener at the ids a journey delivers to: the anon id, and the user
     * id when identified ([ai.appdna.sdk.messages.PendingMessageListener.listenIds]). Needs the bootstrap's org and app.
     */
    private fun followPendingMessages() {
        val orgId = bootstrapOrgId ?: return
        val appId = bootstrapAppId ?: return
        val identity = identityManager?.currentIdentity ?: return
        pendingMessageListener?.follow(orgId, appId, identity.anonId, identity.userId)
    }

    /**
     * Clear user identity (keeps anonymous ID).
     *
     * Resets the host-supplied user identity, experiment exposures, the
     * in-app message session, the survey session, the web-entitlement
     * observer, and the journey-triggered pending-message listener.
     * **Does NOT clear the device's first-identifier anchor used by
     * the cross-account-entitlement-leak defence** (see
     * `EntitlementOwnerFilter`) — that anchor is intentionally durable
     * for the lifetime of the app installation. App uninstall, or
     * Settings → Apps → Clear data, is the only path that wipes it.
     * This makes `reset()` safe to call as the host's "sign-out" hook
     * without re-opening the leak surface for a subsequent user signing
     * in on the same device.
     */
    @JvmStatic
    fun reset() {
        val userBeforeReset = identityManager?.currentIdentity?.userId
        identityManager?.reset()
        // The signed-out user's segment membership must never gate the next person's messages.
        ai.appdna.sdk.core.SegmentMembership.clear()
        requestSegmentMembership(segmentIdsOfActiveMessages())
        // the user became null; while analytics is declined that is re-signalled.
        if (userBeforeReset != null) notifyConsentUserChanged()
        // The push token's server row no longer names the signed-out user.
        pushTokenManager?.reregister()
        experimentManager?.resetExposures()
        surveyManager?.resetSession()
        webEntitlementManager?.stopObserving()
        // The signed-out user's deliveries are no longer listened on; the anon id's still are.
        followPendingMessages()
        // Clear in-session message frequency counters + queue.
        messageManager?.resetSession()
        // The subscription snapshot is device-global; identity is not. Clear it on sign-out so the next
        // user's first reconcile does not diff their entitlements against this user's snapshot and
        // fabricate a phantom subscription_canceled/_renewal_failed. Mirrors iOS.
        appContext?.let {
            ai.appdna.sdk.billing.NativeBillingManager.clearPersistedSnapshot(ai.appdna.sdk.storage.LocalStorage(it))
        }
        // "Clearing": stop → clear the entitlement cache (memory and disk). Queued
        // purchase deliveries of other identities are kept, never delivered across.
        billingOnReset()

        // 🔴 USER A'S ONBOARDING ANSWERS SURVIVED THE SIGN-OUT AND RENDERED INTO USER B'S PAYWALL.
        //
        // `SessionDataStore` is a PERSISTED process-global (SharedPreferences here, UserDefaults on iOS)
        // holding three buckets: onboarding responses, computed data, session data. `reset()` cleared
        // identity, exposures, message and survey session — and never touched it. Neither did
        // `shutdown()`. `clearAll()` existed on both platforms with ZERO callers.
        //
        // So after A signed out and B signed in on the same device, B could read A's onboarding answers
        // and structured location back via `getOnboardingResponses()` / `session.get(key)` /
        // `getLocationData(fieldId)`. And worse than the read: `TemplateEngine.buildContext()` feeds all
        // three buckets into the `{{…}}` namespace, so A's answers RENDERED INTO B's paywall, onboarding
        // and in-app-message copy. It survived app restarts. All four SDKs.
        //
        // `reset()` IS the sign-out boundary. `shutdown()` deliberately does NOT do this — it is a
        // lifecycle stop, not a user change.
        ai.appdna.sdk.core.SessionDataStore.instance?.clearAll()

        // Cross-account-leak defence — DELIBERATELY do NOT call
        // `AppAccountTokenResolver.clearFirstIdentifiedUserId()` here.
        // The anchor is a security boundary: clearing it on sign-out
        // would let the next `identify(B)` become the new first-
        // identifier and inherit any untagged purchase on the device
        // (the exact reproducer surfaced). The anchor's natural
        // lifecycle is the app installation; uninstall / clear-data
        // wipes SharedPreferences, which is the correct invalidation
        // event. Mirrors iOS AppDNA.swift reset() behaviour.
        Log.info("Identity reset (session data cleared)")
    }

    // MARK: - Public API: Events

    /**
     * Track a custom event.
     */
    @JvmStatic
    @JvmOverloads
    /**
     * Internal emit that skips survey/message
     * re-evaluation. Mirrors iOS `eventTracker.track(...)` direct path used
     * by MessageManager.swift:136/152/174 to avoid re-entrant trigger
     * recursion. Public `AppDNA.track()` still drives survey + message
     * triggers as documented.
     */
    internal fun trackInternal(event: String, properties: Map<String, Any>? = null) {
        eventTracker?.track(event, properties)
    }

    /**
     * Test-only observation seam, mirroring iOS `EventTracker.eventSink`.
     *
     * Everything the billing layer emits goes through the STATIC `AppDNA.track(...)`, whose tracker is
     * only ever published by `configure()` (which needs a network bootstrap). A unit test therefore
     * could not see a single billing event — which is exactly how Android shipped a purchase chain
     * that emitted `purchase_started` and `purchase_completed` TWICE per purchase without one test
     * noticing. Installing a real EventTracker (backed by a real EventQueue + EventDatabase) lets a
     * test read back the envelopes the SDK actually produced. Nil/unused in production.
     */
    internal fun installEventTrackerForTest(tracker: EventTracker?) {
        eventTracker = tracker
    }

    /**
     * Test-only seam, alongside [installEventTrackerForTest]. The Activity-presenting surfaces
     * (screens, flows) launch from [appContext], which only `configure()` (network bootstrap) sets —
     * so a unit test could not reach the presentation path at all, which is how `showFlow()` shipped
     * rendering literally nothing. Nil/unused in production.
     */
    internal fun installApplicationContextForTest(context: Context?) {
        appContext = context
    }

    fun track(event: String, properties: Map<String, Any>? = null) {
        trackImpl(event, properties, internalBilling = false)
    }

    /**
     * Report that the current user is a paying user this month.
     *
     * The paying-user meter can only see what the SDK sells. A host that bills outside our paywall
     * (a server-side subscription, a web checkout, a seat sold by a salesperson) meters at zero
     * without this, however much the customer actually pays.
     *
     * 🔴 NO USER-ID PARAMETER. The identity attached is the one the SDK already holds, from
     * `identify()` or the anonymous id. An API accepting an arbitrary id would let a host inflate
     * or deflate its own bill, and nothing downstream could tell an honest assertion from an
     * invented one.
     *
     * **Call it whenever the user is in a paid state — do not try to track the transition.** The
     * meter counts distinct users per month, so calling this on every launch costs nothing and
     * misses nothing, whereas detecting "became paid" is a thing hosts get wrong.
     *
     * `productId`, `priceCents` and `currency` are analytics only. MTPU is a COUNT; they never
     * affect the bill.
     *
     * A no-op before `configure()`: an assertion made before the SDK knows which app it belongs to
     * cannot be attributed to one, and a silently buffered bill is worse than a missed one.
     */
    @JvmStatic
    @JvmOverloads
    fun reportPayingUser(productId: String? = null, priceCents: Int? = null, currency: String? = null) {
        if (eventTracker == null) {
            Log.debug("reportPayingUser ignored: SDK not configured yet")
            return
        }
        val props = mutableMapOf<String, Any>("source" to "host")
        productId?.let { props["product_id"] = it }
        priceCents?.let { props["price"] = it / 100.0 }
        currency?.let { props["currency"] = it }
        track("paying_user_reported", props)
    }

    /**
     * Every INTERNAL billing emit (NativeBillingManager, the RevenueCat / Adapty
     * bridges, BillingModule). Adds `emitted_by: "sdk"` so the analytics dedupe can tell an SDK device
     * row from a host-tracked one; the public [track] strips that marker from host events.
     */
    internal fun trackBillingEvent(event: String, properties: Map<String, Any>? = null) {
        trackImpl(event, ai.appdna.sdk.billing.BillingEventProps.marked(properties), internalBilling = true)
    }

    /** Whether `configure()` has published the event tracker (purchase_failed only when one exists). */
    internal fun hasEventTracker(): Boolean = eventTracker != null

    /**
     * The body of [track]: keeps the pre-init buffer and the message / survey triggers. For a host call
     * (`internalBilling = false`) the reserved keys `emitted_by` and `_appdna_origin` are stripped FIRST,
     * before the pre-init buffer decision, so a buffered event is stripped too.
     */
    private fun trackImpl(event: String, rawProperties: Map<String, Any>?, internalBilling: Boolean) {
        val properties = if (internalBilling || rawProperties == null) rawProperties
        else if (rawProperties.containsKey(ai.appdna.sdk.billing.BillingEventProps.EMITTED_BY) ||
            rawProperties.containsKey(ai.appdna.sdk.billing.BillingEventProps.APPDNA_ORIGIN)
        ) {
            rawProperties - ai.appdna.sdk.billing.BillingEventProps.EMITTED_BY - ai.appdna.sdk.billing.BillingEventProps.APPDNA_ORIGIN
        } else rawProperties
        // Double-checked locking. Fast path (post-configure) reads the @Volatile
        // eventTracker with no lock. If null, take preInitLock (which configure() holds while it reserves
        // the pre-init seq block + publishes eventTracker) and RE-CHECK: still null → buffer (pre-configure);
        // set → fall through to mint a seq AFTER configure's reserved block (no inversion, no lost event).
        var tracker = eventTracker
        if (tracker == null) {
            synchronized(preInitLock) {
                tracker = eventTracker
                if (tracker == null) {
                    // Pre-init buffer. Cap = 200; on overflow drop the OLDEST.
                    val entry = PreInitEvent(event, properties)
                    if (!preInitBuffer.offer(entry)) {
                        preInitBuffer.poll()
                        preInitDroppedCount.incrementAndGet() // Count the overflow drop
                        if (!preInitBuffer.offer(entry)) {
                            Log.warning { "Pre-init event buffer full; dropping '$event'" }
                        } else {
                            Log.warning { "Pre-init event buffer full; dropping oldest" }
                        }
                    }
                    return
                }
            }
        }
        // Trigger evaluation (in-app messages, then surveys) happens inside the tracker, which hands every
        // event — this one and every one the SDK tracks itself — to the `TriggerDispatcher`. Evaluating here
        // as well would evaluate a host event twice.
        tracker!!.track(event, properties)
    }

    /**
     * Notify the SDK that a Compose-only screen has appeared
     * (Activity-based screens fire automatically via the lifecycle callback
     * registered in `configure()`). Hosts should call this from
     * `LaunchedEffect(Unit)` of any composable that represents a navigable
     * destination if they want it to participate in NavigationInterceptor hooks.
     */
    fun notifyScreenAppeared(screenName: String) {
        // Snapshot the latest screen so subsequent events
        // include `context.screen` even when the host hasn't wired any
        // NavigationInterceptor hooks (zero-code attribution path).
        lastScreenName = screenName
        ai.appdna.sdk.screens.NavigationInterceptor.shared.notifyScreenAppeared(screenName)
    }

    /**
     * Force flush all queued events immediately.
     */
    @JvmStatic
    fun flush() {
        eventQueue?.flush()
    }

    // MARK: - Public API: Remote Config

    /**
     * Get a remote config value by key.
     */
    fun getRemoteConfig(key: String): Any? {
        return remoteConfigManager?.getConfig(key)
    }

    /**
     * Force an immediate config refresh, bypassing the cache TTL.
     */
    @JvmStatic
    fun forceRefreshConfig() {
        remoteConfigManager?.forceRefresh()
    }

    /**
     * Check if a feature flag is enabled.
     */
    fun isFeatureEnabled(flag: String): Boolean {
        return featureFlagManager?.isEnabled(flag) ?: false
    }

    // MARK: - Public API: Experiments

    /**
     * Get the variant assignment for an experiment: the variant ID set in the Console, or `null` when the user is
     * not in the experiment — it is not running (or not in the config yet), does not target Android, a targeting
     * rule excludes the user, or the user is outside the traffic allocation (or the SDK is not configured).
     * The `experiment_exposure` event is tracked automatically on the first assignment of each experiment, once
     * until `reset()` or the next app launch (exposures are kept in memory; a new session does not reset them).
     * A `null` answer tracks nothing.
     */
    @JvmStatic
    fun getExperimentVariant(experimentId: String): String? {
        // ExperimentManager.getVariant now returns String?
        // matching iOS. No `.id` deref needed.
        return experimentManager?.getVariant(experimentId)
    }

    /**
     * Check if the user is in a specific variant.
     */
    @JvmStatic
    fun isInVariant(experimentId: String, variantId: String): Boolean {
        return experimentManager?.isInVariant(experimentId, variantId) ?: false
    }

    /**
     * Get a specific config value from the assigned variant's payload.
     */
    @JvmStatic
    fun getExperimentConfig(experimentId: String, key: String): Any? {
        return experimentManager?.getExperimentConfig(experimentId, key)
    }

    // MARK: - Public API: Paywalls

    /**
     * Present a paywall by ID from the given Activity.
     * Fetches the paywall config from remote config and presents the paywall UI.
     *
     * @param activity The Activity to present from.
     * @param id The paywall ID (matching Firestore config).
     * @param context Optional paywall context (placement, experiment, variant).
     * @param listener Optional listener for paywall lifecycle events.
     * @return `false` when NOTHING will be presented — the SDK is runtime-locked, was never
     *   configured, or no paywall with this id exists in the published config. `presentOnboarding`
     *   and `showScreen` have always reported this; this returned `Unit`, so every wrapper resolved
     *   its promise SUCCESSFULLY on a typo'd id and told the host a paywall it never saw was shown.
     */
    @JvmStatic
    @JvmOverloads
    fun presentPaywall(
        activity: Activity,
        id: String,
        context: PaywallContext? = null,
        listener: AppDNAPaywallDelegate? = null
    ): Boolean {
        // Refuse to present any paywall while the SDK is in
        // backend-locked mode. A purchase here would be wasted UX (the
        // receipt-validate route would 401 and no entitlement would land).
        if (runtimeLock != null) {
            Log.warning("AppDNA.presentPaywall(id=$id) skipped — SDK in runtime-locked mode")
            return false
        }
        val manager = paywallManager ?: run {
            Log.warning("Cannot present paywall — SDK not configured")
            return false
        }
        // Read BEFORE presenting: `present` still runs on the unknown-id path, because its not-found
        // branch is what fires `onPaywallPurchaseFailed` and a native host relies on that callback.
        val known = manager.hasPaywall(id)
        manager.present(
            activity = activity,
            id = id,
            context = context,
            // A wrapper (React Native / Flutter) has no Kotlin delegate object to pass — its delegate
            // lives in JS/Dart behind `AppDNA.paywall.setDelegate(...)`. Without this fallback the
            // paywall RENDERS PERFECTLY and every callback is dead, and PaywallManager's
            // `onPromoCodeSubmit = if (listener != null) {...} else null` drops promo codes into the
            // no-delegate fallback that accepts ANY non-blank code. iOS has always fallen back
            // (AppDNA.swift:607/632).
            listener = resolvePaywallListener(listener)
        )
        return known
    }

    /**
     * Facade overload for placement-based
     * paywall presentation. Mirrors iOS `AppDNA.presentPaywall(placement:from:context:delegate:)`
     * which selects the best paywall by audience rules + priority. The
     * underlying selection algorithm lives in
     * [ai.appdna.sdk.paywalls.PaywallManager.presentByPlacement] —
     * this is a thin wrapper so hosts don't have to reach through
     * `AppDNA.paywalls.manager?.presentByPlacement(...)`.
     *
     * @return `false` when no paywall matched the placement, the SDK is locked, or it was never
     *   configured. See [presentPaywall].
     */
    @JvmStatic
    @JvmOverloads
    fun presentPaywallByPlacement(
        activity: Activity,
        placement: String,
        context: PaywallContext? = null,
        listener: AppDNAPaywallDelegate? = null,
    ): Boolean {
        // Same lock check as the id-based variant above.
        if (runtimeLock != null) {
            Log.warning("AppDNA.presentPaywallByPlacement(placement=$placement) skipped — SDK in runtime-locked mode")
            return false
        }
        val manager = paywallManager ?: run {
            Log.warning("Cannot present paywall by placement — SDK not configured")
            return false
        }
        val known = manager.hasPaywallForPlacement(placement)
        manager.presentByPlacement(
            activity = activity,
            placement = placement,
            context = context,
            listener = resolvePaywallListener(listener)
        )
        return known
    }

    // MARK: - Public API: Onboarding (v0.2)

    /**
     * Present an onboarding flow by ID. Returns false if config is unavailable.
     * If flowId is null, the active flow from remote config is used.
     *
     * @param activity The Activity to present from.
     * @param flowId Optional flow ID. If null, the active flow is used.
     * @param listener Optional listener for onboarding lifecycle events.
     * @return true if the flow was presented, false if config was not found.
     */
    /**
     * The fallback, in one named place so it is testable and so a reader can see the guarantee.
     *
     * A caller that omits the delegate gets the one the host registered. Every WRAPPER omits it —
     * React Native and Flutter have no Kotlin delegate object to hand over, because theirs lives in
     * JS/Dart behind `setDelegate`.
     */
    @JvmStatic
    internal fun resolveOnboardingListener(explicit: AppDNAOnboardingDelegate?): AppDNAOnboardingDelegate? =
        explicit ?: onboarding.listener

    /**
     * Rebuild an onboarding flow the OS killed while it was in the background, for the activity
     * Android restores in the new process. Uses the delegate registered through
     * `AppDNA.onboarding.setDelegate`, read when each callback fires — the one passed to
     * `presentOnboarding` died with the old process. Null when the flow cannot be resolved (yet).
     *
     * Reads the manager built in [configure], not the `onboarding.manager` facade wired at the end of
     * the bootstrap: the cached config is loaded when the manager is built, so a flow resumes as soon
     * as the host's Application.onCreate has configured the SDK, without waiting on the network.
     */
    internal fun onboardingResumePayload(
        activity: Activity,
        flowId: String,
        renderedTreatment: Boolean,
        startTime: Long,
    ): ai.appdna.sdk.onboarding.OnboardingActivity.LaunchPayload? =
        onboardingFlowManager?.resumePayload(
            activity = activity,
            flowId = flowId,
            renderedTreatment = renderedTreatment,
            startTime = startTime,
            listener = { resolveOnboardingListener(null) },
        )

    /**
     * Whether [configure] has been called in this process (and not undone by [shutdown]): either the
     * SDK is ready, or its bootstrap is still running. A flow restored after process death waits for
     * [onReady] only when this is true — otherwise nothing in the process is going to configure the
     * SDK before the user is looking at the restored screen.
     */
    internal val isConfigureStarted: Boolean get() = synchronized(this) { isConfigured || isConfiguring }

    /** Test seam: take what [track] buffered before configure() (names and properties), emptying it. */
    internal fun drainPreInitBufferForTest(): List<Pair<String, Map<String, Any>?>> {
        val out = ArrayList<PreInitEvent>()
        synchronized(preInitLock) { preInitBuffer.drainTo(out) }
        return out.map { it.name to it.properties }
    }

    /**
     * the served paywall's / survey's `content_version` / `content_source_id`, for the
     * process-death paths that lost the config they presented. Empty when the config is not loaded.
     */
    internal fun servedPaywallContentStamp(paywallId: String): Map<String, Any> =
        remoteConfigManager?.getPaywallConfig(paywallId)?.contentStamp.orEmpty()

    internal fun servedSurveyContentStamp(surveyId: String): Map<String, Any> =
        surveyManager?.servedContentStamp(surveyId).orEmpty()

    /** End a flow that could not be resumed after process death as dismissed: event and delegate. */
    internal fun reportOnboardingResumeAbandoned(flowId: String, lastStepId: String, lastStepIndex: Int) {
        val listener = resolveOnboardingListener(null)
        val manager = onboardingFlowManager
        if (manager != null) {
            manager.reportResumeAbandoned(flowId, lastStepId, lastStepIndex, listener)
        } else {
            track("onboarding_flow_dismissed", mapOf(
                "flow_id" to flowId,
                "last_step_id" to lastStepId,
                "last_step_index" to lastStepIndex,
            ) + remoteConfigManager?.getOnboardingFlow(flowId)?.contentStamp.orEmpty())
            listener?.onOnboardingDismissed(flowId = flowId, atStep = lastStepIndex)
        }
    }

    /**
     * Test seam: install an onboarding manager as [configure] would, and set whether the SDK reports
     * itself ready — draining [onReady] callbacks on the main looper when it turns ready, as the
     * bootstrap does — or, with [configuring], that configure() has been called and is still
     * bootstrapping. `installOnboardingForTest(null, false)` puts all three back.
     */
    internal fun installOnboardingForTest(manager: OnboardingFlowManager?, ready: Boolean, configuring: Boolean = false) {
        val callbacks = synchronized(this) {
            onboardingFlowManager = manager
            onboarding.manager = manager
            isConfigured = ready
            isConfiguring = configuring && !ready
            if (ready) ArrayList(readyCallbacks).also { readyCallbacks.clear() } else { readyCallbacks.clear(); emptyList() }
        }
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        for (cb in callbacks) main.post(cb)
    }

    /** @see resolveOnboardingListener */
    @JvmStatic
    internal fun resolvePaywallListener(explicit: AppDNAPaywallDelegate?): AppDNAPaywallDelegate? =
        explicit ?: paywall.listener

    /**
     * Present the onboarding flow answering a placement name, for this user. Several flows may share a
     * name: higher audience priority first, then a targeted flow before a catch-all, then lowest id.
     *
     * @return `false` when no flow answers the name, or the SDK is not ready.
     */
    @JvmStatic
    @JvmOverloads
    fun presentOnboardingByPlacement(
        activity: Activity,
        placement: String,
        listener: AppDNAOnboardingDelegate? = null,
    ): Boolean {
        val manager = onboardingFlowManager
        if (manager == null) {
            Log.warning("Onboarding placement $placement was NOT looked up: the SDK is still configuring. Wait for onReady and present again.")
            return false
        }
        val flowId = manager.flowIdForPlacement(placement)
        if (flowId == null) {
            Log.warning("No onboarding flow found for placement: $placement")
            return false
        }
        return presentOnboarding(activity, flowId, resolveOnboardingListener(listener))
    }

    @JvmStatic
    @JvmOverloads
    fun presentOnboarding(
        activity: Activity,
        flowId: String? = null,
        listener: AppDNAOnboardingDelegate? = null
    ): Boolean {
        // 🔴 A caller that omits the listener MUST still get the one the host registered via
        // `AppDNA.onboarding.setDelegate(...)`. iOS has always done this (AppDNA.swift:660); Android
        // did not, and it was invisible because the flow RENDERS PERFECTLY with a null delegate:
        //
        //   - every lifecycle callback (started/stepChanged/completed/dismissed) went nowhere;
        //   - the veto seam (onBeforeStepAdvance / onBeforeStepRender / onElementInteraction) never
        //     fired, because the renderer holds THIS reference;
        //   - and the auth gate checks a DIFFERENT reference (`onboarding.listener`, which IS set), so
        //     it saw a delegate, passed, and asked no one — an `email_login` / `verify_otp` step
        //     ADVANCED PAST THE CREDENTIAL STEP with nobody authenticating the user.
        //
        // Every wrapper hits this: React Native and Flutter have no Kotlin delegate object to hand
        // over, because their delegate lives in JS/Dart behind setDelegate.
        @Suppress("NAME_SHADOWING")
        val listener = resolveOnboardingListener(listener)
        // Match iOS AppDNA.swift:386-394 thread-safety:
        // iOS uses `Thread.isMainThread` + `DispatchQueue.main.sync` to
        // marshal off-thread callers. Android was running the entire
        // present path (analytics track, delegate.onOnboardingStarted,
        // mutation of OnboardingActivity.pendingLaunchPayload static
        // var) on whatever thread the caller used — typical hosts call
        // from FCM `onMessageReceived` workers / retention webhook
        // callbacks / coroutine launches → race on the static payload +
        // delegates expect main-thread invocation. Marshal to the main
        // looper synchronously (mirrors iOS `.sync` semantics).
        val mainLooper = android.os.Looper.getMainLooper()
        if (android.os.Looper.myLooper() != mainLooper) {
            var result = false
            val latch = java.util.concurrent.CountDownLatch(1)
            android.os.Handler(mainLooper).post {
                result = presentOnMain(activity, flowId, listener)
                latch.countDown()
            }
            // Bounded wait so a stuck main thread can't permanently block
            // the caller. 5s is generous — if the main thread isn't
            // available, present would have failed anyway.
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
            return result
        }
        return presentOnMain(activity, flowId, listener)
    }

    private fun presentOnMain(
        activity: Activity,
        flowId: String?,
        listener: AppDNAOnboardingDelegate?,
    ): Boolean {
        // 🔴 A caller that passes no listener MUST still get the one the host registered via
        // `AppDNA.onboarding.setDelegate(...)`. iOS has always done this (`AppDNA.swift:660`,
        // `delegate ?? AppDNA.onboarding.delegate`); Android did not, and the consequence was
        // invisible because the surface still RENDERS perfectly with a null delegate:
        //
        //   - every lifecycle callback (started / stepChanged / completed / dismissed) went nowhere;
        //   - the veto seam (onBeforeStepAdvance / onBeforeStepRender / onElementInteraction) never
        //     fired at all, because the renderer holds THIS reference;
        //   - and worst, the auth gate at OnboardingActivity checks a DIFFERENT reference
        //     (`AppDNA.onboarding.listener`, which IS set), so it saw a delegate, passed, and never
        //     asked anyone — so an `email_login` / `verify_otp` step ADVANCED PAST THE CREDENTIAL
        //     STEP with nobody authenticating the user.
        //
        // Every wrapper (React Native, Flutter) hits this path, because a wrapper has no Kotlin
        // delegate object to hand over — its delegate lives in JS/Dart behind `setDelegate`.
        return onboardingFlowManager?.present(
            activity = activity,
            flowId = flowId,
            listener = listener
        ) ?: run {
            // Name the remedy, not just the state. This fires when the manager does not
            // exist yet (very early in configure); `OnboardingFlowManager.present` covers the
            // later window where the manager IS wired but no config has loaded. iOS was SILENT on
            // this branch until a device run caught it — 17 of 20 calls logging nothing at all.
            Log.warning(
                "Onboarding flow ${flowId ?: "active"} was NOT looked up: the SDK is still " +
                    "configuring. This is not a missing flow — wait for AppDNA.onReady() (or " +
                    "check AppDNA.isReady) and present again.",
            )
            false
        }
    }

    // MARK: - Public API: Server-Driven Screens

    /** Show a server-driven screen by ID. */
    fun showScreen(screenId: String, callback: ((ai.appdna.sdk.screens.ScreenResult) -> Unit)? = null) {
        ai.appdna.sdk.screens.ScreenManager.shared.showScreen(screenId, callback)
    }

    /**
     * Preview a server-driven screen from a raw JSON
     * payload (no remote-config fetch). Mirrors iOS `AppDNA.previewScreen(json:)`.
     * Used by the console live-preview pipe + integration tests. Returns
     * `true` if the JSON parsed and a screen was presented, `false` otherwise.
     */
    fun previewScreen(json: String): Boolean {
        return ai.appdna.sdk.screens.ScreenManager.shared.previewScreen(json) != null
    }

    /**
     * The applied (fetched + parsed) onboarding config version, for the
     * structural parity harness's readiness poll. The host app surfaces this into a hidden
     * `testTag("adn.appliedConfigVersion")` label the harness polls until it equals the
     * just-published version. Debug only — R8 elides in release builds.
     */
    fun debugAppliedConfigVersion(flowId: String? = null): Int? {
        if (!ai.appdna.sdk.BuildConfig.DEBUG) return null
        return remoteConfigManager?.debugAppliedOnboardingVersion(flowId)
    }

    /**
     * Fetch the structured [ai.appdna.sdk.onboarding.LocationData]
     * captured by the named onboarding form field. Mirrors iOS `AppDNA.getLocationData(fieldId:)`.
     *
     * Built tolerantly from whatever the field stored: a selected suggestion
     * gives the full object; a typed-but-not-selected answer gives `{formatted_address, raw_query}`
     * with null coordinates (it used to return null); a partial or legacy `{address, …}` answer gives
     * the fields it has. Returns `null` when the field is unanswered, empty, or not a location.
     */
    fun getLocationData(fieldId: String): ai.appdna.sdk.onboarding.LocationData? {
        val responses = ai.appdna.sdk.core.SessionDataStore.instance?.onboardingResponses
            ?: return null
        for ((_, stepData) in responses) {
            if (!stepData.containsKey(fieldId)) continue
            ai.appdna.sdk.onboarding.locationDataFromAnswer(stepData[fieldId])?.let { return it }
        }
        return null
    }

    /**
     * Schedule (or re-schedule) all SDK-owned background
     * tasks. Hosts can call this to opt into the periodic config refresh
     * job before [configure] returns, or after the host's WorkManager has
     * finished initialising.  Idempotent — WorkManager dedupes by
     * unique-name.  Mirrors iOS `AppDNA.registerBackgroundTasks()`.
     */
    fun registerBackgroundTasks() {
        try {
            appContext?.let { ai.appdna.sdk.background.ConfigRefreshWorker.schedule(it) }
        } catch (e: Throwable) {
            Log.warning("registerBackgroundTasks: schedule failed: ${e.message}")
        }
    }

    /**
     * Record that a host veto timed out and fell back to its default.
     *
     * The counter is `internal` to this module, and the only code that can observe a veto timing out
     * lives in a wrapper — the SDK itself awaits a veto forever. So the counter shipped with a reader
     * (`diagnose()`) and no writer, and `veto.timeouts_observed` read 0 no matter what. This is the
     * writer.
     */
    @JvmStatic
    fun recordVetoTimeout() {
        ai.appdna.sdk.core.VetoTimeoutCounter.increment()
    }

    /**
     * Debug snapshot of the SDK's bootstrap state. Returns
     * a multi-line human-readable string covering: configured flag, env
     * (production / sandbox), api base url, identity (anon_id + user_id),
     * org/app ids, sdk version, current bundle version, consent status.
     * Mirrors iOS `AppDNA.diagnose()`. Safe to call before configure() —
     * unset fields surface as `<unset>`.
     */
    fun diagnose(): String {
        val identity = identityManager?.currentIdentity
        val sb = StringBuilder()
        sb.appendLine("=== AppDNA SDK diagnose ===")
        sb.appendLine("configured: $isConfigured")
        sb.appendLine("environment: ${environment.name.lowercase()}")
        sb.appendLine("base_url: $resolvedBaseUrl")
        sb.appendLine("api_key: ${if (apiKey.isNullOrBlank()) "<unset>" else "${apiKey?.take(8)}…"}")
        val fw = options.framework
        val reportVersion = if (fw != "native" && !options.frameworkVersion.isNullOrBlank()) options.frameworkVersion else sdkVersion
        sb.appendLine("sdk_version: $reportVersion")
        if (fw != "native") sb.appendLine("platform: $fw wrapper (native core v$sdkVersion)")
        sb.appendLine("bundle_version: $currentBundleVersion")
        sb.appendLine("anon_id: ${identity?.anonId ?: "<unset>"}")
        sb.appendLine("user_id: ${identity?.userId ?: "<unset>"}")
        sb.appendLine("org_id: ${bootstrapOrgId ?: "<unset>"}")
        sb.appendLine("app_id: ${bootstrapAppId ?: "<unset>"}")
        sb.appendLine("consent.analytics: ${eventTracker?.isConsentGranted ?: true}")
        // PN rows 14 + 16: the settings whose effect is invisible until something goes
        // wrong — a silently opted-out user, and a veto that timed out into its default.
        val consentDecision = appContext?.let { ai.appdna.sdk.storage.ConsentStore.decision(it) }
        sb.appendLine(
            "consent.persisted: ${consentDecision?.toString() ?: "no decision yet"} " +
                "(requireConsent=${options.requireConsent})"
        )
        sb.appendLine("veto.timeout_seconds: ${vetoTimeoutForDiagnose(options)}")
        sb.appendLine("veto.timeouts_observed: ${ai.appdna.sdk.core.VetoTimeoutCounter.count}")
        sb.appendLine("init.last_error: ${lastInitError?.message ?: "<none>"}")
        sb.appendLine("=== end ===")
        return sb.toString()
    }

    /**
     * Show a server-driven multi-screen flow by ID. Mirrors iOS
     * `AppDNA.showFlow(_:completion:)` at AppDNA.swift:406. Forwards to
     * `ScreenManager.shared.showFlow(...)`. Surfaced as
     * `@JvmStatic` + `@JvmOverloads` so Java callers can call
     * `AppDNA.showFlow("welcome")` without supplying a null callback.
     */
    @JvmStatic
    @JvmOverloads
    fun showFlow(flowId: String, callback: ((ai.appdna.sdk.screens.FlowResult) -> Unit)? = null) {
        ai.appdna.sdk.screens.ScreenManager.shared.showFlow(flowId, callback)
    }

    /** Dismiss the currently presented server-driven screen or flow. */
    @JvmStatic
    fun dismissScreen() {
        ai.appdna.sdk.screens.ScreenManager.shared.dismissScreen()
    }

    /** Enable navigation interception for server-driven screens. */
    @JvmStatic
    @JvmOverloads
    fun enableNavigationInterception(forScreens: List<String>? = null) {
        ai.appdna.sdk.screens.ScreenManager.shared.enableNavigationInterception(forScreens)
    }

    /** Disable navigation interception. */
    fun disableNavigationInterception() {
        ai.appdna.sdk.screens.ScreenManager.shared.disableNavigationInterception()
    }

    /** Check if analytics consent is granted. */
    fun isConsentGranted(): Boolean {
        return eventTracker?.isConsentGranted ?: true
    }

    /**
     * Shorthand to show a paywall by ID (used by SDUI screen action routing).
     *
     * Resolves the most-recently-resumed Activity (tracked by
     * [NavigationInterceptorActivityCallbacks]) and routes through
     * [presentPaywall]. Mirrors iOS `AppDNA.showPaywall(_:)` which
     * presents from the top-most view controller.
     */
    @JvmStatic
    fun showPaywall(id: String) {
        val activity = topActivityRef?.get()
        if (activity == null) {
            Log.warning("showPaywall($id): no resumed Activity available; paywall not presented")
            return
        }
        presentPaywall(activity = activity, id = id)
    }

    /**
     * Top-most resumed Activity, tracked via the lifecycle callback registered
     * in [configure]. Used by [showPaywall] (and any future shorthands) to
     * route SDUI actions that lack an explicit Activity context.
     */
    @Volatile
    private var topActivityRef: java.lang.ref.WeakReference<Activity>? = null

    internal fun setTopActivity(activity: Activity?) {
        topActivityRef = activity?.let { java.lang.ref.WeakReference(it) }
    }

    /** Shorthand to show a survey by ID (used by screen action routing). */
    @JvmStatic
    fun showSurvey(id: String) {
        surveyManager?.present(surveyId = id)
    }

    // MARK: - Public API: Push Token + Push Tracking (v0.4)

    /**
     * Set the FCM push token. Call from FirebaseMessagingService.onNewToken().
     * This registers the token with the backend for direct push delivery.
     */
    @JvmStatic
    fun setPushToken(token: String) {
        pushTokenManager?.setPushToken(token)
    }

    /**
     * Report push permission status.
     */
    @JvmStatic
    fun setPushPermission(granted: Boolean) {
        pushTokenManager?.setPushPermission(granted)
    }

    /**
     * Track that a push notification was delivered.
     * Call from FirebaseMessagingService.onMessageReceived().
     */
    fun trackPushDelivered(pushId: String) {
        pushTokenManager?.trackDelivered(pushId)
    }

    /**
     * Track that a push notification was tapped.
     * Call from the tap intent handler.
     */
    fun trackPushTapped(pushId: String, action: String? = null) {
        pushTokenManager?.trackTapped(pushId, action)
    }

    /**
     * The tap intents the PREVIOUS SDK version (Android 1.0.53 and earlier) put on its notifications,
     * which predate the `appdna` marker. A notification still in the tray when the app updates keeps
     * that intent, and without this it was ignored after the upgrade. Matched by the EXACT extra key
     * set, which only that SDK produced — it wrote every key with `putExtra` even when the value was
     * null, on a bare `getLaunchIntentForPackage` intent with no other extras:
     *   - the body tap: `push_id`, `action_type`, `action_value`, `screen_id`, `deep_link`;
     *   - a button tap: `push_id`, `action_id`, `action_type`, `action_value`.
     * It used to match any intent that merely CONTAINED `push_id`, `action_type` and `action_value`, so a
     * host's own notification with those common extra names was tracked and routed as an AppDNA tap.
     */
    internal fun isLegacyTapIntent(extras: android.os.Bundle): Boolean = legacyTapKeys(extras) != null

    /** The legacy key set [extras] matches exactly, or null. */
    private fun legacyTapKeys(extras: android.os.Bundle): Set<String>? {
        if (extras.containsKey("appdna")) return null
        val keys = extras.keySet()
        return LEGACY_TAP_KEY_SETS.firstOrNull { it == keys }
    }

    private val LEGACY_TAP_KEY_SETS = listOf(
        setOf("push_id", "action_type", "action_value", "screen_id", "deep_link"),
        setOf("push_id", "action_id", "action_type", "action_value"),
    )

    /**
     * Single entry point hosts call from
     * `Activity.onCreate(savedInstanceState)` / `onNewIntent(intent)` to:
     *   1. Track `push_tapped` (carries push_id, delivery_id + action_id),
     *   2. Fire [AppDNAPushDelegate.onPushTapped] with a typed [PushPayload],
     *   3. Auto-route the tap without requiring host code — the tapped button's action, then the
     *      notification's `action`, flat `action_type` / `action_value`, `screen_id`, `deep_link`
     *      (the same ladder as [PushModule.handleTapData]).
     *
     * Safe to call with any intent: — it does nothing and returns `false` unless the
     * intent carries the AppDNA marker extra (`appdna = "1"`), so a host's own notification taps are
     * never tracked or routed. One exception: the tap intent of a notification the previous SDK version
     * posted (no marker; see [isLegacyTapIntent]) is routed and fires `onPushTapped`; it is tracked only
     * when it carries a `push_id`.
     *
     * 🔴 DEDUP RE-DELIVERY. On Activity re-creation (rotation, "don't keep activities", process-death
     * restore) `onCreate` re-runs `handlePushTap(getIntent())` with the SAME intent. Two guards: the tap
     * is keyed on `delivery_id ?: push_id` in a persisted key shared with [PushModule.handleTapData]
     * (a second copy of the same tap tracks once and returns `true`), and a handled intent has its
     * `appdna` / `push_id` / `delivery_id` extras removed, so re-running the SAME intent object — even
     * after a later tap replaced the persisted key — does nothing and returns `false`.
     *
     * @return `true` if the intent was an AppDNA push tap (handled now, or a copy of one handled earlier).
     */
    @JvmStatic
    fun handlePushTap(intent: android.content.Intent?): Boolean {
        if (intent == null) return false
        val extras = intent.extras ?: return false
        val data = stringExtras(extras)
        // A button tap: the typed text of a `text_reply` button reaches
        // `onPushTapped` as `data["reply_text"]`, and the notification is removed (a button tap does
        // not auto-cancel it). Only for AppDNA pushes.
        if (push.isAppDNAMessage(data) || isLegacyTapIntent(extras)) {
            data.remove(ai.appdna.sdk.integrations.PushNotificationActions.EXTRA_NOTIFICATION_ID)
            ai.appdna.sdk.integrations.PushNotificationActions.replyText(intent)?.let {
                data[ai.appdna.sdk.integrations.PushNotificationActions.REPLY_DATA_KEY] = it
            }
            ai.appdna.sdk.integrations.PushNotificationActions.cancelFor(push.context, intent)
        }
        val legacyKeys = legacyTapKeys(extras)
        val legacy = legacyKeys != null
        val handled = if (legacy) push.handleLegacyTap(data, data["action_id"]) else push.handleTap(data, data["action_id"])
        if (handled && legacyKeys != null) {
            // The legacy signature is what made it a tap: remove it too, or a re-created Activity
            // routes it again (an unkeyed legacy tap has no persisted dedup key).
            legacyKeys.forEach { intent.removeExtra(it) }
        }
        if (handled) {
            // Make the intent INERT. The persisted dedup key holds only the LAST tap, so after
            // tap A, then tap B through `onNewIntent` without `setIntent`, a re-created Activity re-runs
            // `handlePushTap(A)` against key B — and A would be tracked and routed again. Without the
            // marker the re-run is not an AppDNA tap at all.
            intent.removeExtra("appdna")
            intent.removeExtra("push_id")
            intent.removeExtra("delivery_id")
        }
        return handled
    }

    /**
     * Whether [handlePushTap] answers `true` for [intent]: it carries the AppDNA marker (`appdna = "1"`)
     * and a `delivery_id` or `push_id`, or it is the tap intent of a notification the previous SDK version
     * posted (see [isLegacyTapIntent]). Only reads the intent — tracks, routes and changes nothing — and
     * works before `configure` and after `shutdown`. The Flutter plugin answers Dart's
     * `AppDNAPush.handlePushTap()` with it while the tap still waits for the SDK to be ready.
     */
    @JvmStatic
    fun isPushTapIntent(intent: android.content.Intent?): Boolean {
        val extras = intent?.extras ?: return false
        if (isLegacyTapIntent(extras)) return true
        val data = stringExtras(extras)
        if (!push.isAppDNAMessage(data)) return false
        return !(data["delivery_id"]?.takeIf { it.isNotBlank() } ?: data["push_id"]).isNullOrBlank()
    }

    /**
     * Every string extra: the SDK's notification copies the payload keys, and an FCM
     * background-notification tap carries every data key as an extra.
     */
    private fun stringExtras(extras: android.os.Bundle): HashMap<String, String> {
        val data = HashMap<String, String>()
        for (k in extras.keySet()) {
            @Suppress("DEPRECATION")
            (extras.get(k) as? String)?.let { data[k] = it }
        }
        return data
    }

    // Pre-configure FCM token buffer.
    // FirebaseMessagingService can fire onNewToken before the host calls
    // `AppDNA.configure(...)`. Mirrors iOS PushTokenManager.pendingTokenBeforeConfigure.
    @Volatile private var pendingPushTokenBeforeConfigure: String? = null

    /**
     * Called when FCM token refreshes. Re-registers with backend.
     *
     * When called BEFORE [configure],
     * buffer the token in [pendingPushTokenBeforeConfigure] and replay it
     * inside `configure()` once `pushTokenManager` is wired. Without this,
     * apps that registered FCM at boot dropped tokens silently.
     */
    @JvmStatic
    fun onNewPushToken(token: String) {
        val mgr = pushTokenManager
        if (mgr != null) {
            mgr.onNewToken(token)
        } else {
            pendingPushTokenBeforeConfigure = token
        }
    }

    // MARK: - Public API: Session Data

    /**
     * Store a key-value pair in the cross-module session data store.
     * Available to all modules via `{{session.key}}` template variables.
     */
    @JvmStatic
    fun setSessionData(key: String, value: Any) {
        ai.appdna.sdk.core.SessionDataStore.instance?.setSessionData(key, value)
    }

    /**
     * Retrieve a session data value by key.
     */
    @JvmStatic
    fun getSessionData(key: String): Any? {
        return ai.appdna.sdk.core.SessionDataStore.instance?.getSessionData(key)
    }

    /**
     * Clear all app-defined session data.
     */
    @JvmStatic
    fun clearSessionData() {
        ai.appdna.sdk.core.SessionDataStore.instance?.clearSessionData()
    }

    // MARK: - Public API: Privacy

    /**
     * Set analytics consent. When false, events are silently dropped.
     */
    fun setConsent(analytics: Boolean) {
        synchronized(this) {
            // Persist FIRST. A crash before the write would lose a
            // revocation, and the next launch would re-enable analytics for a user who opted out.
            appContext?.let { ai.appdna.sdk.storage.ConsentStore.setDecision(it, analytics) }
            eventTracker?.setConsent(analytics)
            val sender = consentSender
            if (sender == null) {
                // Consent-signal row 0: no sender yet (before `configure()`, or after `shutdown()`). The decision is
                // held — under the same monitor `configure()` reads it under — and applied when the SDK configures.
                // (Before this, a call before `configure()` was silently dropped: there was no context to write to.)
                heldConsent = analytics
                consentRowZeroCall = true
            } else {
                consentEffective()?.let { sender.setConsent(it) }
            }
        }
        Log.info("Consent updated: analytics=$analytics")
    }

    /** E: the device's anon id, its user id or null, and `decision ?: !requireConsent`. */
    private fun consentEffective(): ai.appdna.sdk.consent.ConsentSyncTable.Triple? {
        val ctx = appContext ?: return null
        val id = identityManager?.currentIdentity ?: return null
        return ai.appdna.sdk.consent.ConsentSyncTable.Triple(
            id.anonId, id.userId, ai.appdna.sdk.storage.ConsentStore.effectiveConsent(ctx, options.requireConsent),
        )
    }

    private fun notifyConsentUserChanged() {
        synchronized(this) {
            val sender = consentSender ?: return
            consentEffective()?.let { sender.userChanged(it) }
        }
    }

    /** A public consent call that reached an ended sender is re-run on the current one, or held as row 0. */
    private fun consentHandoff(ev: ai.appdna.sdk.consent.ConsentSyncTable.Event) {
        synchronized(this) {
            val sender = consentSender
            if (sender == null) {
                if (ev is ai.appdna.sdk.consent.ConsentSyncTable.Event.SetConsent) consentRowZeroCall = true
                return
            }
            val e = consentEffective() ?: return
            if (ev is ai.appdna.sdk.consent.ConsentSyncTable.Event.UserChanged) sender.userChanged(e) else sender.setConsent(e)
        }
    }

    // MARK: - Public API: Log Level

    /**
     * Set the SDK log level at runtime.
     * Valid values: "none", "error", "warning", "info", "debug".
     */
    @JvmStatic
    fun setLogLevel(level: String) {
        val logLevel = when (level.lowercase()) {
            "none" -> LogLevel.NONE
            "error" -> LogLevel.ERROR
            "warning" -> LogLevel.WARNING
            "info" -> LogLevel.INFO
            "debug" -> LogLevel.DEBUG
            else -> {
                Log.warning("Unknown log level '$level' — defaulting to INFO")
                LogLevel.INFO
            }
        }
        Log.level = logLevel
        Log.info("Log level set to ${logLevel.name}")
    }

    /**
     * Phase C — strict-typed LogLevel overload.
     * Mirrors iOS `setLogLevel(_ level: LogLevel)` (typed enum, no
     * stringly-typed fallback). Java callers can use either overload
     * (`AppDNA.setLogLevel("debug")` or `AppDNA.setLogLevel(LogLevel.DEBUG)`).
     */
    @JvmStatic
    fun setLogLevel(level: LogLevel) {
        Log.level = level
        Log.info("Log level set to ${level.name}")
    }

    /**
     * Phase C — app-level forced theme override.
     * Mirrors iOS `AppDNA.setForcedTheme(_ theme: ForcedTheme?)` (TBD).
     * When set, the SDK's renderers prefer this theme over the system
     * pref. Pass null to clear the override and resume system-pref behavior.
     */
    @Volatile
    private var _forcedTheme: ForcedTheme? = null

    /** Read the currently-set forced theme. Null means "follow system". */
    @JvmStatic
    fun getForcedTheme(): ForcedTheme? = _forcedTheme

    /** Set or clear the SDK-wide forced theme override. */
    @JvmStatic
    fun setForcedTheme(theme: ForcedTheme?) {
        _forcedTheme = theme
        Log.info("Forced theme set to ${theme?.name ?: "null (follow system)"}")
    }

    // MARK: - Public API: Web Entitlements (v0.3)

    /**
     * Get the current web subscription entitlement.
     */
    val webEntitlement: WebEntitlement?
        get() = webEntitlementManager?.currentEntitlement

    /**
     * Register a listener for web entitlement changes.
     */
    fun onWebEntitlementChanged(listener: (WebEntitlement?) -> Unit) {
        webEntitlementManager?.addChangeListener(listener)
    }

    /**
     * Detach a listener registered with [onWebEntitlementChanged]. Removal is by reference identity —
     * keep the lambda in a `val`. Without this a wrapper could not clean up on reload, and every
     * reload left another live module attached to the singleton.
     */
    fun removeWebEntitlementListener(listener: (WebEntitlement?) -> Unit) {
        webEntitlementManager?.removeChangeListener(listener)
    }

    // MARK: - Public API: Deferred Deep Links (v0.3)

    /**
     * Check for a deferred deep link on first launch.
     * Call after configure() and onReady.
     */
    fun checkDeferredDeepLink(callback: (DeferredDeepLink?) -> Unit) {
        deferredDeepLinkManager?.checkDeferredDeepLink(callback) ?: callback(null)
    }

    /**
     * The veto wait `diagnose()` reports: [AppDNAOptions.vetoTimeoutSeconds] as given (0.5 → "0.5",
     * 8.0 → "8"), else the whole-second [AppDNAOptions.vetoTimeout].
     */
    internal fun vetoTimeoutForDiagnose(options: AppDNAOptions): String {
        val exact = options.vetoTimeoutSeconds?.takeIf { it > 0 && it.isFinite() } ?: return options.vetoTimeout.toString()
        return if (exact == kotlin.math.floor(exact) && exact < Long.MAX_VALUE) exact.toLong().toString() else exact.toString()
    }

    // MARK: - Public API: Ready callback

    /**
     * Register a callback that fires once the bootstrap has succeeded or failed and the modules are ready
     * (at once if that has already happened). The cached and bundled config are applied first; the remote
     * config fetch is started but not awaited — observe remote config changes for fresh values.
     */
    fun onReady(callback: () -> Unit) {
        // Always invoke `callback` on the main
        // thread, matching iOS AppDNA.swift:733-741 + :1098-1102 which
        // wraps with `DispatchQueue.main.async`. Was running inline on the
        // synchronized(this) thread (which could be Main if called from
        // Activity.onCreate, but a worker/coroutine context kept the
        // callback on a background thread — host code touching findViewById
        // / Compose recomposition / ViewModel mutation in `onReady` would
        // throw or violate main-thread contract).
        synchronized(this) {
            if (isConfigured) {
                android.os.Handler(android.os.Looper.getMainLooper()).post(callback)
            } else {
                readyCallbacks.add(callback)
            }
        }
    }

    // MARK: - Internal accessors (used by onboarding hooks)

    /**
     * Returns the configured environment's base URL so internal
     * Composables (e.g. the location autocomplete renderer) can issue
     * sandbox-vs-production-aware backend requests without hard-coding hosts.
     *
     * Returns Production base URL when called before [configure] (defensive fallback).
     */
    internal fun getApiBaseUrl(): String = resolvedBaseUrl

    /**
     * Internal accessor for the SDK API key, used by ad-hoc HTTP calls
     * inside renderers that don't go through [ApiClient] (e.g. the geocode autocomplete).
     * Null before [configure] runs.
     */
    internal fun getApiKey(): String? = apiKey

    /** The environment [configure] was called with. Production before that. */
    internal fun configuredEnvironment(): Environment = environment

    /**
     * The Option Set store's client. Mirrors iOS `AppDNA.optionSetClient`.
     * Null before [configure] runs, which the store treats as "no refresh possible" rather than an
     * error, so the fallback ladder still renders.
     */
    internal val optionSetClient: ApiClient? get() = apiClient

    internal fun getCurrentUserId(): String? {
        return identityManager?.currentIdentity?.userId
            ?: identityManager?.currentIdentity?.anonId
    }

    internal fun getCurrentAppId(): String? {
        return bootstrapAppId
    }

    internal fun getRemoteConfigFlag(key: String): String? {
        return remoteConfigManager?.getConfig(key) as? String
    }

    /** Internal reference to identity for TemplateEngine. */
    internal fun getIdentityRef(): DeviceIdentity? {
        return identityManager?.currentIdentity
    }

    // MARK: - Internal bootstrap

    private suspend fun performBootstrap(
        client: ApiClient,
        remoteCfg: RemoteConfigManager,
        tracker: EventTracker,
        epoch: Int,
    ) {
        // Firebase asset I/O moved off the configure-thread.
        // Reads google-services-appdna.json from assets + parses JSON; we run
        // it here on Dispatchers.IO before any Firestore consumer needs it.
        // Also adds GCM sender ID so the secondary
        // FirebaseApp can do FCM (otherwise PushTokenManager.registerToken
        // returns nothing because the SDK FirebaseApp has no project number).
        initSecondaryFirebaseAppIfNeeded()

        // Proactively fetch the FCM token now that the "appdna" FirebaseApp exists, instead of waiting
        // for a token-rotation event (which can take hours or days). Mirrors iOS
        // PushTokenManager.configure(). Not in configure(): there it raced the app's creation above.
        if (isCurrentConfigure(epoch)) {
            try {
                pushTokenManager?.registerToken()
            } catch (e: Throwable) {
                Log.warning("PushTokenManager.registerToken() failed during bootstrap: ${e.message}")
            }
        }

        // Instantiate NativeBillingManager and bind to
        // BillingModule.manager so AppDNA.billing.purchase() / restore() /
        // getProducts() / getEntitlements() all work. Was never set,
        // resulting in silent no-ops every time the host called billing.
        // A `shutdown(); configure()` before this coroutine got here must not build billing from the OLD
        // configure's tracker and client into the new one.
        if (!isCurrentConfigure(epoch)) return dropStaleBootstrap(epoch)
        initBillingModuleIfNeeded(tracker, client)

        // Retry the cold-start bootstrap on transient 5xx/network blips (iOS parity),
        // instead of degrading to cached config on the first failure.
        val answer = client.getWithRetryResult("/api/v1/sdk/bootstrap")
        val result = (answer as? ApiClient.GetResult.Ok)?.json
        // 401 / 403: the server refused the key — retrying the bootstrap cannot help.
        val keyRefused = answer is ApiClient.GetResult.Failed &&
            BootstrapRecovery.outcomeForFailure(answer.status, answer.retryAfterSeconds) == BootstrapRecovery.Outcome.Stop
        // 🔴 A BOOTSTRAP THAT OUTLIVES ITS CONFIGURE IS DROPPED — see [configureEpoch]. Checked here so
        // none of the side effects below run, and again under the lock at every write (authoritative).
        if (!isCurrentConfigure(epoch)) return dropStaleBootstrap(epoch)
        val bootstrapFailed: Boolean
        if (result != null) {
            when (applyBootstrapAnswer(result, remoteCfg, tracker, epoch)) {
                BootstrapApply.APPLIED -> bootstrapFailed = false
                BootstrapApply.STALE -> return dropStaleBootstrap(epoch)
                BootstrapApply.INVALID -> bootstrapFailed = true
            }
        } else {
            Log.warning("Bootstrap failed — using cached config")
            bootstrapFailed = true
        }
        if (bootstrapFailed) {
            // A failed bootstrap IS the degraded state (iOS `AppDNAInitError.bootstrapFailed`): the host is
            // told through `onInitDegraded` / `lastInitError`, and the SDK keeps retrying it (below).
            reportInitDegraded(AppDNAInitError.BootstrapFailed(
                if (result == null) "no answer (offline, unreachable, timed out or rejected)" else "malformed answer"
            ))
        }

        // Wire module namespaces (v1.0)
        synchronized(this@AppDNA) {
            if (configureEpoch != epoch) return dropStaleBootstrap(epoch)
            onboarding.manager = onboardingFlowManager
            paywall.manager = paywallManager
            remoteConfig.manager = remoteConfigManager
            features.manager = featureFlagManager
            surveys.manager = surveyManager
            experiments.manager = experimentManager
        }

        // Load bundled config (v1.0 offline-first)
        loadConfigBundle()

        // Mark ready
        synchronized(this@AppDNA) {
            if (configureEpoch != epoch) return dropStaleBootstrap(epoch)
            isConfigured = true
            bootstrapsApplied.incrementAndGet()
            // Release the in-flight
            // configure-guard so future shutdown-then-configure cycles can
            // re-arm it. Together with `scope` reassign in shutdown() this
            // makes the SDK fully re-initializable.
            isConfiguring = false
            tracker.track("sdk_initialized", ai.appdna.sdk.billing.BillingSetupReport.properties())
            Log.info("SDK ready")

            val callbacks = ArrayList(readyCallbacks)
            readyCallbacks.clear()
            // Bootstrap drain runs on
            // Dispatchers.IO. Force `cb()` onto Main matching iOS
            // AppDNA.swift:1098-1102 `DispatchQueue.main.async { cb() }`.
            // Hosts touching findViewById / Compose / ViewModel in onReady
            // would otherwise crash on the cold path.
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            for (cb in callbacks) {
                main.post(cb)
            }
        }

        if (bootstrapFailed) {
            if (keyRefused) Log.warning("Bootstrap not retried — the server refused the API key")
            else {
                // A 429's Retry-After holds back the first retry too (not only the retries' own).
                val initial = (answer as? ApiClient.GetResult.Failed)
                    ?.let { BootstrapRecovery.outcomeForFailure(it.status, it.retryAfterSeconds) }
                startBootstrapRecovery(client, remoteCfg, tracker, epoch, initial)
            }
        }
    }

    /** How applying a bootstrap answer ended. */
    private enum class BootstrapApply { APPLIED, STALE, INVALID }

    /**
     * Apply a successful bootstrap answer: map keys, runtime lock, org / app ids, the Firestore path and the
     * remote config fetch, the deferred deep-link manager, and the Firestore listeners of an identified
     * user. The first bootstrap and a later recovery ([startBootstrapRecovery]) go through this one path,
     * so a recovered session is the session a first-time success would have built. It does NOT mark the SDK
     * ready, fire `onReady` or track `sdk_initialized`: the caller does that once per configure.
     */
    private fun applyBootstrapAnswer(
        result: JSONObject,
        remoteCfg: RemoteConfigManager,
        tracker: EventTracker,
        epoch: Int,
    ): BootstrapApply {
        try {
            val orgId = result.optString("orgId", "").ifEmpty { throw IllegalArgumentException("Missing orgId") }
            val appId = result.optString("appId", "").ifEmpty { throw IllegalArgumentException("Missing appId") }
            val firestorePath = result.optString("firestorePath", "").ifEmpty { throw IllegalArgumentException("Missing firestorePath") }

            Log.info("Bootstrap successful: orgId=$orgId, appId=$appId")

            // Reconcile runtime lock state. Fire delegate
            // callbacks ONLY on state transitions (idle <-> locked), not
            // on every bootstrap. Repeated bootstraps in the same state
            // are a no-op for the delegate.
            val newLock: Pair<String, String>? = result.optJSONObject("runtime_lock")?.let { lockObj ->
                val reason = lockObj.optString("reason", "")
                val lockedAt = lockObj.optString("locked_at", "")
                if (reason.isNotEmpty() && lockedAt.isNotEmpty()) Pair(reason, lockedAt) else null
            }
            // The customer's own Mapbox token, absent when they have not set one up.
            applyRemoteMapboxToken(
                result.optJSONObject("settings")?.optString("mapboxToken", "")?.ifEmpty { null },
            )
            // Same path, same ownership rules, for the Google provider.
            applyRemoteGoogleMapsKey(
                result.optJSONObject("settings")?.optString("googleMapsApiKey", "")?.ifEmpty { null },
            )
            // The engine those two keys select between, same delivery path.
            applyRemoteMapProvider(
                result.optJSONObject("settings")?.optString("mapProvider", "")?.ifEmpty { null },
            )

            val previousLock = runtimeLock
            runtimeLock = newLock
            if (previousLock == null && newLock != null) {
                Log.warning("AppDNA runtime locked by backend (reason=${newLock.first}, locked_at=${newLock.second}) — pausing paywall/message/survey presentation")
                lifecycleDelegate?.onSdkRuntimeLocked(newLock.first, newLock.second)
            } else if (previousLock != null && newLock == null) {
                Log.info("AppDNA runtime lock cleared — restoring normal SDK behaviour")
                lifecycleDelegate?.onSdkRuntimeUnlocked()
            }

            synchronized(this@AppDNA) {
                if (configureEpoch != epoch) return BootstrapApply.STALE
                bootstrapOrgId = orgId
                bootstrapAppId = appId

                // Propagate the Firestore tenant scope into RemoteConfigManager.
                // Without this assignment, fetchConfigs() always falls through
                // to "No Firestore path available — serving cached config only"
                // because the manager was constructed with a null path.
                // Runtime settings: host option > this answer's `settings` (if positive) > default.
                applyRuntimeSettings(result.optJSONObject("settings"), remoteCfg)

                remoteCfg.setFirestorePath(firestorePath)

                // v0.3: Create deferred deep link manager
                appContext?.let { ctx ->
                    deferredDeepLinkManager = DeferredDeepLinkManager(ctx, orgId, appId, tracker)
                }

                // Start web entitlement observer if user is already identified
                // Journey in-app messages are listened for from configure, on the anon id (and the user id
                // when one is already identified). They used to start only for an identified user, so a journey's
                // in-app step to an anonymous user was marked sent and never shown.
                followPendingMessages()
                identityManager?.currentIdentity?.userId?.let { userId ->
                    webEntitlementManager?.startObserving(orgId, appId, userId)
                    // The Firestore entitlement listener — it never ran before, because
                    // billing init sees no orgId. The user id is re-read under this lock; only when
                    // the SDK owns transactions (the doc is written by AppDNA's own verification).
                    billing.manager?.takeIf { it.ownsTransactions }?.entitlementCache
                        ?.startObserving(orgId, appId, userId)
                }
            }

            // Fetch Firestore configs
            remoteCfg.fetchConfigs()
            return BootstrapApply.APPLIED
        } catch (e: Exception) {
            Log.error("Bootstrap parse error: ${e.message}")
            return BootstrapApply.INVALID
        }
    }

    /**
     * Resolve the runtime settings against a bootstrap answer's `settings` ([ai.appdna.sdk.events.RuntimeSettings]:
     * host option > bootstrap value > default; a non-positive bootstrap value is ignored) and apply them: the
     * event queue's batch cap and flush timer, and the config manager's TTL. Under the AppDNA lock, before the
     * config fetch, so the first TTL timer already uses the resolved TTL.
     */
    private fun applyRuntimeSettings(settings: JSONObject?, remoteCfg: RemoteConfigManager) {
        val resolved = ai.appdna.sdk.events.RuntimeSettings.resolveAll(
            options, ai.appdna.sdk.events.RuntimeSettings.Bootstrap.from(settings),
        )
        runtimeSettings = resolved
        eventQueue?.applyRuntimeSettings(resolved.batchSizeCap, resolved.flushInterval)
        remoteCfg.setConfigTTL(resolved.configTTL)
    }

    /** Test reader: the event queue the last `shutdown()` ended (its final upload attempt may still run). */
    @Volatile internal var lastShutdownEventQueueForTest: EventQueue? = null

    /** The retry loop of this configure's failed bootstrap; stopped by `shutdown()`. */
    private var bootstrapRecovery: BootstrapRecovery? = null

    /** Test seam: the backoff the next [BootstrapRecovery] uses (null: the default schedule). */
    @Volatile internal var bootstrapRetryBackoffForTest: ((Int) -> Long)? = null
    /** Test seam: whether the next [BootstrapRecovery] sees a network (null: the connectivity monitor). */
    @Volatile internal var bootstrapRetryOnlineForTest: (() -> Boolean)? = null
    /** Test reader: bootstrap recoveries applied since the process started. */
    private val bootstrapsRecovered = java.util.concurrent.atomic.AtomicInteger(0)
    internal fun bootstrapsRecoveredForTest(): Int = bootstrapsRecovered.get()
    internal fun bootstrapRecoveryForTest(): BootstrapRecovery? = synchronized(this) { bootstrapRecovery }

    /**
     * The bootstrap of configure [epoch] failed: keep trying it ([BootstrapRecovery] — when the network comes
     * back, on foreground, and after a bounded backoff). The first answer that applies is applied exactly as a
     * first-time success ([applyBootstrapAnswer]); the SDK is already ready, so `onReady` does not fire again
     * and `sdk_initialized` is not tracked again. `lastInitError` returns to null if the failed bootstrap is
     * still what it holds. An attempt for a configure that has ended (`shutdown()`, a later `configure()`)
     * applies nothing and ends the loop.
     */
    private fun startBootstrapRecovery(
        client: ApiClient,
        remoteCfg: RemoteConfigManager,
        tracker: EventTracker,
        epoch: Int,
        initial: BootstrapRecovery.Outcome? = null,
    ) {
        val monitor = connectivityMonitor
        val online = bootstrapRetryOnlineForTest ?: { monitor?.isConnected ?: true }
        val backoff = bootstrapRetryBackoffForTest ?: BootstrapRecovery::defaultBackoffMs
        val recovery = BootstrapRecovery(isOnline = online, backoffMs = backoff)
        synchronized(this) {
            if (configureEpoch != epoch) return
            bootstrapRecovery?.stop()
            bootstrapRecovery = recovery
        }
        val regained: () -> Unit = { recovery.trigger() }
        monitor?.onConnectivityRegained = regained
        // However the loop ends (applied, refused, out of attempts, stopped), it stops listening.
        recovery.onEnded = { if (monitor != null && monitor.onConnectivityRegained === regained) monitor.onConnectivityRegained = null }
        recovery.start(scope, initial) {
            if (!isCurrentConfigure(epoch)) return@start BootstrapRecovery.Outcome.Done
            val got = try { client.getWithRetryResult("/api/v1/sdk/bootstrap") } catch (e: Exception) {
                Log.debug("Bootstrap retry failed: ${e.message}"); ApiClient.GetResult.Failed(null)
            }
            if (!isCurrentConfigure(epoch)) return@start BootstrapRecovery.Outcome.Done
            // 401 / 403 end the retries; a 429's Retry-After holds the next one back.
            if (got is ApiClient.GetResult.Failed) return@start BootstrapRecovery.outcomeForFailure(got.status, got.retryAfterSeconds)
            val answer = (got as ApiClient.GetResult.Ok).json ?: return@start BootstrapRecovery.Outcome.Retry
            when (applyBootstrapAnswer(answer, remoteCfg, tracker, epoch)) {
                BootstrapApply.STALE -> BootstrapRecovery.Outcome.Done
                BootstrapApply.INVALID -> BootstrapRecovery.Outcome.Retry
                BootstrapApply.APPLIED -> {
                    synchronized(this@AppDNA) {
                        if (lastInitError is AppDNAInitError.BootstrapFailed) lastInitError = null
                        if (bootstrapRecovery === recovery) bootstrapRecovery = null
                    }
                    recovery.stop()
                    bootstrapsRecovered.incrementAndGet()
                    Log.info("Bootstrap recovered — Firestore config and listeners are live")
                    BootstrapRecovery.Outcome.Done
                }
            }
        }
        recovery.observeForeground()
    }

    // MARK: - Config Bundle (v1.0 offline-first)

    /**
     * Load config from bundle embedded in app assets.
     * Priority: remote (already fetched) > cached > bundled.
     */
    @Suppress("UNCHECKED_CAST")
    private fun loadConfigBundle() {
        try {
            val ctx = appContext ?: return
            val inputStream = ctx.assets.open("appdna-config.json")
            val json = inputStream.bufferedReader().use { it.readText() }
            val config = JSONObject(json)
            val bundleVersion = config.optInt("bundle_version", 0)
            currentBundleVersion = bundleVersion

            // Feed bundled config to RemoteConfigManager — only fills empty caches
            // Convert JSONObject to Map recursively so parse methods work
            val map = jsonObjectToMap(config)
            remoteConfigManager?.loadBundledConfig(map)
            Log.info("Loaded bundled config (version $bundleVersion)")
            // A bundled config is a config the SDK serves: held trigger events are evaluated against it now
            // rather than waiting for a fetch an offline first launch may never make.
            triggerDispatcher?.markConfigReady()
        } catch (_: Exception) {
            Log.debug("No bundled config found at appdna-config.json — using remote/cached only")
        }
    }

    /**
     * Load FirebaseOptions from google-services-appdna.json in app assets.
     * Returns null if the file is not found or cannot be parsed.
     */
    /** Recursively convert JSONObject to Map<String, Any> for parse methods. */
    internal fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val map = mutableMapOf<String, Any>()
        for (key in obj.keys()) {
            val value = obj.get(key)
            when (value) {
                JSONObject.NULL -> {} // Skip null values
                is JSONObject -> map[key] = jsonObjectToMap(value)
                is org.json.JSONArray -> map[key] = jsonArrayToList(value)
                else -> map[key] = value
            }
        }
        return map
    }

    private fun jsonArrayToList(arr: org.json.JSONArray): List<Any> {
        val list = mutableListOf<Any>()
        for (i in 0 until arr.length()) {
            val value = arr.get(i)
            when (value) {
                JSONObject.NULL -> {} // Skip null values
                is JSONObject -> list.add(jsonObjectToMap(value))
                is org.json.JSONArray -> list.add(jsonArrayToList(value))
                else -> list.add(value)
            }
        }
        return list
    }

    private fun loadSecondaryFirebaseOptions(context: Context): FirebaseOptions? {
        return try {
            val inputStream = context.assets.open("google-services-appdna.json")
            val json = inputStream.bufferedReader().use { it.readText() }
            val config = JSONObject(json)

            // google-services.json format has project_info and client arrays
            val projectInfo = config.optJSONObject("project_info") ?: return null
            val projectId = projectInfo.optString("project_id", "").ifEmpty { return null }
            val storageBucket = projectInfo.optString("storage_bucket", "$projectId.appspot.com")
            // (part 2) — pull `project_number` so we can populate
            // `setGcmSenderId` on the secondary FirebaseApp. Without this, FCM
            // (`FirebaseMessaging.getInstance(secondaryApp).token`) returns an
            // error because the secondary app has no sender ID.
            val gcmSenderId = projectInfo.optString("project_number", "").ifEmpty { null }

            // Find the first client entry
            val clients = config.optJSONArray("client") ?: return null
            if (clients.length() == 0) return null
            val client = clients.optJSONObject(0) ?: return null

            val clientInfo = client.optJSONObject("client_info") ?: return null
            val mobileSdkAppId = clientInfo.optString("mobilesdk_app_id", "").ifEmpty { return null }

            // API key from api_key array
            val apiKeys = client.optJSONArray("api_key")
            val apiKey = if (apiKeys != null && apiKeys.length() > 0) {
                apiKeys.optJSONObject(0)?.optString("current_key", null)
            } else null

            val builder = FirebaseOptions.Builder()
                .setProjectId(projectId)
                .setApplicationId(mobileSdkAppId)
                .setStorageBucket(storageBucket)

            if (apiKey != null) {
                builder.setApiKey(apiKey)
            }
            if (gcmSenderId != null) {
                builder.setGcmSenderId(gcmSenderId)
            }

            builder.build()
        } catch (_: Exception) {
            null
        }
    }

    // Firebase asset I/O moved off the configure-thread.
    private fun initSecondaryFirebaseAppIfNeeded() {
        val context = appContext ?: return
        if (firestoreDB != null) return  // already initialized
        val secondaryOptions = loadSecondaryFirebaseOptions(context)
        synchronized(this@AppDNA) {
            if (secondaryOptions != null) {
                val existingApp = try { FirebaseApp.getInstance("appdna") } catch (_: Exception) { null }
                if (existingApp == null) {
                    FirebaseApp.initializeApp(context, secondaryOptions, "appdna")
                }
                val secondaryApp = try { FirebaseApp.getInstance("appdna") } catch (_: Exception) { null }
                if (secondaryApp != null) {
                    firestoreDB = FirebaseFirestore.getInstance(secondaryApp)
                    Log.info("Firebase: Using secondary app 'appdna' (google-services-appdna.json)")
                } else {
                    val msg = "Firebase: google-services-appdna.json found but failed to create secondary app. Check the JSON content."
                    Log.error(msg)
                    // Surface degraded init state to host.
                    reportInitDegraded(IllegalStateException(msg))
                }
            } else if (FirebaseApp.getApps(context).isEmpty()) {
                val msg = "Firebase: No configuration found. Download google-services-appdna.json from Console -> Settings -> SDK and add it to your app/src/main/assets/ directory. See: https://docs.appdna.ai/sdks/android/installation#firebase-configuration"
                Log.error(msg)
                reportInitDegraded(IllegalStateException(msg))
            } else {
                val msg = "Firebase: Your app already has Firebase configured (its own project), but google-services-appdna.json was NOT found. AppDNA needs its own Firebase config. Download it from Console -> Settings -> SDK and add to app/src/main/assets/. Remote config will NOT work without this file."
                Log.error(msg)
                reportInitDegraded(IllegalStateException(msg))
            }
        }
    }

    // Instantiate NativeBillingManager and bind to BillingModule.
    private fun initBillingModuleIfNeeded(
        tracker: ai.appdna.sdk.events.EventTracker,
        client: ai.appdna.sdk.network.ApiClient,
    ) {
        if (billing.manager != null) return
        val ctx = appContext ?: return

        // Honor the configured provider.
        val provider = options.billingProvider
        // The policy is assigned BEFORE the `none` early return, so the
        // PaywallManager never reads an unassigned policy. For every provider with a manager it is
        // assigned TOGETHER with `billing.manager` (manager first, then the policy, under one lock), so a
        // purchase or a paywall tap in between sees `NotConfigured` ("not configured yet", `unknown`) —
        // never a configured policy with no manager (`providerNotAvailable`).
        val policy = ai.appdna.sdk.billing.BillingOwnership.policy(provider)
        if (provider is BillingProvider.None) {
            billing.ownershipPolicy = policy
            Log.info("BillingModule: billingProvider = none — billing disabled")
            return
        }

        val storage = LocalStorage(ctx)
        try {
            // The verifier declares the owner from the policy, never from a host string.
            val verifier = ai.appdna.sdk.billing.ReceiptVerifier(
                client,
                billingOwner = ai.appdna.sdk.billing.BillingOwnership.billingOwner(provider),
            )
            val cache = ai.appdna.sdk.billing.EntitlementCache(ctx)
            val mgr = ai.appdna.sdk.billing.NativeBillingManager(
                context = ctx,
                receiptVerifier = verifier,
                entitlementCache = cache,
                storage = storage,
                // /4: RevenueCat and Adapty never verify, acknowledge or consume;
                // RevenueCat's device lifecycle events stop (Q2), Adapty keeps them.
                ownsTransactions = policy.ownsTransactions,
                emitsLifecycleEvents = policy.emitsLifecycleEvents,
                providerName = provider.type,
            )
            mgr.initialize()
            synchronized(this@AppDNA) {
                billing.manager = mgr
                billing.ownershipPolicy = policy
            }
            // The Firestore entitlement listener starts in the bootstrap-success block (orgId is not known
            // yet here: this is why it never ran), and only when the SDK owns transactions.

            when (provider) {
                is BillingProvider.Adapty -> {
                    val bridge = ai.appdna.sdk.integrations.AdaptyBridge()
                    bridge.configure(provider.apiKey)
                    adaptyBridge = bridge
                }
                is BillingProvider.RevenueCat ->
                    Log.info("BillingModule: billingProvider = revenueCat — purchases and restores are made by RevenueCat in the host app; the SDK reads entitlements only")
                else -> Unit
            }

            // Trigger (iv): the queue and the identity are loaded — a drain is no longer a
            // no-op, and a delivering delegate set before configure gets its queued purchases now.
            mgr.completion.drainReady = true
            if (billing.deliveringDelegate() != null) mgr.triggerDrain()

            Log.info("BillingModule: NativeBillingManager initialized (provider=${provider.type}, ownsTransactions=${policy.ownsTransactions})")
        } catch (e: Exception) {
            Log.error("BillingModule init failed: ${e.message}")
            // Billing unavailable → no purchase, no restore: the providerNotAvailable path.
            billing.ownershipPolicy = ai.appdna.sdk.billing.BillingOwnership.none
            // Billing is not analytics. A failed billing init is a
            // degraded SDK, not a dead one — events keep flowing.
            reportInitDegraded(e)
        }
    }

    /**
     * Internal accessor for bridges that need the application context but
     * aren't passed it directly (e.g. `RevenueCatBridge.configure`).
     */
    internal fun appContextForBridges(): Context? = appContext

    /**
     * Which subsystems `configure()` actually brought up. The isolation test reads
     * it to assert that a failing subsystem takes ONLY itself down: the ones after it in
     * `configure()` still exist, and so does the event pipeline.
     */
    internal fun subsystemsUp(): Map<String, Boolean> = mapOf(
        "paywall" to (paywallManager != null),
        "onboarding" to (onboardingFlowManager != null),
        "surveys" to (surveyManager != null),
        "web_entitlements" to (webEntitlementManager != null),
        "in_app_messages" to (messageManager != null),
        "sessions" to (sessionManager != null),
        "events" to (eventTracker != null),
    )

    /**
     * Shut down the SDK and release resources. Call from Application.onTerminate().
     *
     * Release ALL native handles + cancel ALL coroutine
     * scopes. Previous implementation cancelled `scope` but leaked
     * `nativeBillingManager`'s BillingClient connection, the event SQLite
     * handle, the survey/messages/push manager scopes, and the periodic
     * config-refresh worker.
     */
    fun shutdown() = shutdownInternal(flush = true)

    private fun shutdownInternal(flush: Boolean) {
        synchronized(this) {
            // First, before anything below can throw: this ends the current configure's generation, so a
            // bootstrap still running for it is stale from here on (see [configureEpoch]).
            configureEpoch += 1
            // Consent-signal row 11: end the consent sender's epoch. Its retry is cancelled; a request in flight is
            // abandoned (its late completion meets the fence). The slot and the unknown mark are persisted, so the
            // next configure re-sends.
            consentSender?.end()
            consentSender = null
            // A failed bootstrap's retry loop belongs to the configure that just ended.
            bootstrapRecovery?.stop()
            bootstrapRecovery = null
            // The queue's final upload attempt owns the event database from here: when it has finished it
            // schedules the WorkManager upload for what is left and closes the database (EventQueue.shutdown).
            // `flush = false` is the test reset (process death): the queue is dropped unflushed.
            val queueOwnsDatabase = flush && eventQueue != null
            if (flush) eventQueue?.shutdown()
            // Schedule background upload for remaining events — here only when there is no queue
            // (a configure that failed before building it); otherwise the queue does it after its attempt.
            val ctx = appContext
            val key = apiKey
            val db = eventDatabase
            if (flush && !queueOwnsDatabase && ctx != null && key != null && db != null) {
                // 🔴 This was UNGUARDED, while the identical call in `configure()`
                // (the `bgScheduler` lambda) is wrapped. `WorkManager.getInstance()` THROWS
                // `IllegalStateException` in any app that disables `WorkManagerInitializer` — a
                // supported, documented configuration — so `AppDNA.shutdown()` threw into the host,
                // and returned before resetting `isConfigured`/`isConfiguring`. The SDK was then
                // wedged: the re-entrancy guard rejected every subsequent `configure()`.
                try {
                    ai.appdna.sdk.background.EventUploadWorker.scheduleIfNeeded(
                        ctx, key, resolvedBaseUrl, db
                    )
                } catch (e: Throwable) {
                    Log.warning("Background upload schedule on shutdown failed: ${e.message}")
                }
            }
            connectivityMonitor?.shutdown()
            webEntitlementManager?.stopObserving()
            pendingMessageListener?.stopObserving()

            // Cancel periodic config-refresh worker.
            try {
                if (ctx != null) ai.appdna.sdk.background.ConfigRefreshWorker.cancel(ctx)
            } catch (_: Throwable) { /* WorkManager may not be initialized */ }

            // Cancel the paywall scope BEFORE destroying billing. `destroy()` resolves
            // a purchase in flight as `Failed("shutdown")`; called off Main, that resumption can run on Main
            // before a later `paywallManager.shutdown()` cancels the paywall's purchase coroutine, and the
            // paywall then reports `onPaywallPurchaseFailed` for a purchase that was only cancelled.
            // Cancelling first means the paywall caller is gone (its `invokeOnCancellation` clears the
            // purchase scope) when `destroy()` runs, so `Failed("shutdown")` reaches nobody. Safe: the
            // paywall shutdown only cancels its own scope, and nothing below depends on it being alive.
            try { paywallManager?.shutdown() } catch (_: Throwable) {}

            // Release the native billing handles. The wrapper
            // [BillingModule] does NOT itself own a BillingClient — its scope
            // is independent of the underlying [NativeBillingManager], so we
            // cancel both.
            try {
                billing.manager?.destroy()
            } catch (e: Throwable) {
                Log.warning("NativeBillingManager.destroy threw: ${e.message}")
            } finally {
                // Must null the handle, not just destroy it. `initBillingModuleIfNeeded`
                // early-returns on a non-null manager, so leaving a destroyed instance
                // here makes a later configure() skip re-init — killing billing and
                // entitlements for the rest of the process.
                billing.manager = null
            }
            try {
                billing.shutdown()
            } catch (e: Throwable) {
                Log.warning("BillingModule.shutdown threw: ${e.message}")
            }

            // Cancel survey/push token scopes so background
            // coroutines stop emitting events after shutdown.
            try { surveyManager?.shutdown() } catch (_: Throwable) {}
            try { pushTokenManager?.shutdown() } catch (_: Throwable) {}

            // Cancel paywall + deferred
            // deep-link scopes so they don't outlive shutdown. (The paywall scope is cancelled above,
            // before billing is destroyed.)
            try { deferredDeepLinkManager?.shutdown() } catch (_: Throwable) {}

            // Release the
            // ProcessLifecycleOwner observer SessionManager registers in
            // its constructor (SessionManager.kt:117). Without this the
            // observer survives shutdown because ProcessLifecycleOwner is
            // a process-scoped singleton holding a strong ref. iOS ARC
            // handles this via `sessionManager = nil`; Android needs the
            // explicit `lifecycle.removeObserver(...)` call inside stop().
            try { sessionManager?.stop() } catch (_: Throwable) {}

            // Drain MessageManager's
            // mainHandler so a `delay_seconds`-postponed Dialog
            // presentation can't fire on a stale Activity ref after the
            // SDK has been told to shut down.
            try { messageManager?.shutdown() } catch (_: Throwable) {}

            // Cancel the configTTL refresh timer, or it fires against a
            // torn-down Firestore handle after shutdown.
            try { remoteConfigManager?.shutdown() } catch (_: Throwable) {}

            // Close the SQLite handle. EventDatabase extends
            // SQLiteOpenHelper, so close() releases the underlying db file
            // without losing pending rows (they live on disk until uploaded).
            // Not while the queue's final upload attempt may still use it: that attempt closes it when done.
            if (!queueOwnsDatabase) {
                try { eventDatabase?.close() } catch (_: Throwable) {}
            }

            scope.cancel()

            // Null out manager + cache
            // refs so a subsequent `configure()` doesn't leak the prior
            // EventTracker/SessionManager/etc. iOS does the equivalent via
            // ARC (`shared.eventTracker = nil` etc. at AppDNA.swift:1126).
            lastShutdownEventQueueForTest = eventQueue
            eventQueue = null
            eventTracker?.triggerSink = null
            eventTracker = null
            triggerDispatcher?.detach()
            triggerDispatcher = null
            eventDatabase = null
            connectivityMonitor = null
            apiClient = null
            identityManager = null
            sessionManager = null
            pushTokenManager = null
            paywallManager = null
            onboardingFlowManager = null
            surveyManager = null
            messageManager = null
            remoteConfigManager = null
            featureFlagManager = null
            experimentManager = null
            webEntitlementManager = null
            pendingMessageListener = null
            deferredDeepLinkManager = null
            firestoreDB = null
            bootstrapOrgId = null
            bootstrapAppId = null
            apiKey = null
            adaptyBridge = null

            // The PUBLIC module facades (`AppDNA.onboarding`/`paywall`/`remoteConfig`/
            // `features`/`surveys`/`experiments`/`push`) hold their OWN strong `.manager` ref, assigned
            // in configure(). Nulling the private `*Manager` fields above does NOT clear these, so after
            // shutdown `AppDNA.surveys.present(id)` / `remoteConfig.get()` / `features.isEnabled()` /
            // `experiments.getVariant()` still ran against a torn-down instance and kept EventTracker/
            // ApiClient/Firestore pinned. iOS holds these `weak`, so nilling `shared.*` makes the facades
            // inert automatically; Android must clear them explicitly, exactly like `billing.manager` above.
            onboarding.manager = null
            paywall.manager = null
            remoteConfig.manager = null
            features.manager = null
            surveys.manager = null
            experiments.manager = null
            push.manager = null

            // These three are OBJECT-scoped statics, so nulling the managers
            // above leaves them holding the previous run's values. A re-configure()d SDK then renders
            // with a stale brand color, attributes its first events to the old screen, and can present
            // a message from a config that is no longer live.
            brandAccentHex = null
            appTimeZoneId = null
            lastScreenName = null
            activeMessages = emptyMap()
            lastInitError = null

            // Release the registered
            // NavigationInterceptor lifecycle callbacks so a re-`configure()`
            // doesn't double-fire screen events. Mirrors iOS dealloc.
            try {
                val ctx = appContext
                val cbs = navigationInterceptorCallbacks
                if (ctx != null && cbs != null) {
                    (ctx as? android.app.Application)?.unregisterActivityLifecycleCallbacks(cbs)
                }
            } catch (_: Throwable) {}
            navigationInterceptorCallbacks = null

            // Drop pending Activity
            // launch slots so SDK shutdown doesn't leak ScreenConfig /
            // PaywallConfig / SurveyConfig + closure captures forever.
            try { ai.appdna.sdk.screens.ScreenHostActivity.clearActiveLaunches() } catch (_: Throwable) {}
            try { ai.appdna.sdk.paywalls.PaywallActivity.clearActiveLaunches() } catch (_: Throwable) {}
            try { ai.appdna.sdk.feedback.SurveyActivity.clearActiveLaunches() } catch (_: Throwable) {}
            // Drop pending OnboardingActivity
            // launch payload too. Was leaking OnboardingFlowConfig + delegate
            // + EventTracker + 5 lambda closures across shutdown→configure;
            // also a race where presentOnboarding()+shutdown() before
            // ActivityManager dispatched onCreate left activity launching
            // with stale (nulled-queue) EventTracker.
            try { ai.appdna.sdk.onboarding.OnboardingActivity.clearActiveLaunches() } catch (_: Throwable) {}

            // Drop the pre-configure
            // FCM token buffer too so a re-configure() doesn't replay a stale
            // token that the host already discarded.
            pendingPushTokenBeforeConfigure = null

            appContext = null

            // Reassign `scope` so a
            // future `configure()` lands on a live CoroutineScope. Without
            // this, the second performBootstrap{} dispatches onto the
            // cancelled scope and never fires.
            scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

            isConfigured = false
            isConfiguring = false
            Log.info("SDK shut down")
        }
    }

    // ── consent-signal test hooks (internal, test-only; never public API — test-only) ─────────
    // `@JvmName` keeps the JVM names un-mangled so the RN and Flutter plugin tests reach them by reflection;
    // `@RestrictTo(LIBRARY_GROUP)` makes lint flag any host call.

    /** The test reset: process death in a process that does not die. Row 11 for the consent sender, no flush. */
    @JvmName("resetForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun resetForTesting() {
        synchronized(this) {
            heldConsent = null
            consentRowZeroCall = false
            ai.appdna.sdk.consent.ConsentTestLatch.clear()
            ai.appdna.sdk.consent.ConsentSignalSender.STALE_ARRIVALS.set(0)
        }
        shutdownInternal(flush = false)
    }

    /** The clock seam: the consent sender's dispatcher and time source. Process-static; null clears it. */
    @JvmName("installConsentClockForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun installConsentClockForTesting(dispatcher: kotlinx.coroutines.CoroutineDispatcher?, nowMs: (() -> Long)?) {
        consentClockDispatcher = dispatcher
        consentClockNow = nowMs
    }

    /**
     * Seeds a consent case's `setup` (JSON) into the real stores: `anon_id`, `persisted_user_id`, `ack_state`,
     * `dropped_state`, `stored_decision`. Only while unconfigured.
     */
    @JvmName("seedConsentFixtureForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun seedConsentFixtureForTesting(context: Context, setupJson: String) {
        check(consentSender == null) { "seed only while unconfigured" }
        val setup = JSONObject(setupJson)
        val storage = LocalStorage(context)
        val consentPrefs = context.getSharedPreferences(
            ai.appdna.sdk.consent.PrefsConsentSignalPersistence.PREFS_NAME, Context.MODE_PRIVATE,
        )
        consentPrefs.edit().clear().commit()
        storage.remove("consent_ack_record")
        setup.optString("anon_id").takeIf { it.isNotEmpty() }?.let { storage.setStringNow("anon_id", it) }
        if (setup.has("persisted_user_id")) {
            if (setup.isNull("persisted_user_id")) storage.remove("user_id")
            else storage.setStringNow("user_id", setup.getString("persisted_user_id"))
        }
        if (setup.has("stored_decision") && !setup.isNull("stored_decision")) {
            ai.appdna.sdk.storage.ConsentStore.setDecision(context, setup.getBoolean("stored_decision"))
        }
        val ack = setup.optJSONObject("ack_state")
        val record = JSONObject()
            .put("ack", when {
                ack == null -> "none"
                ack.optBoolean("unknown", false) -> "unknown"
                else -> ack
            })
            .put("dropped", setup.optJSONObject("dropped_state") ?: JSONObject.NULL)
        storage.setStringNow("consent_ack_record", record.toString())
    }

    /** Waits until no consent request is on the wire; returns the completions not yet run, or -1 on timeout. */
    @JvmName("awaitConsentSenderIdleForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun awaitConsentSenderIdleForTesting(timeoutMs: Long): Int =
        synchronized(this) { consentSender }?.awaitIdle(timeoutMs) ?: 0

    /** The sender's next retry deadline on the seam's clock, or null. */
    @JvmName("nextConsentDeadlineForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun nextConsentDeadlineForTesting(): Long? = synchronized(this) { consentSender }?.nextDeadline()

    /** Holds the next pass through `point` (`io_return`, `check_act`, `configure_hold`) for `holdMs`, once. */
    @JvmName("setConsentLatchForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun setConsentLatchForTesting(point: String, holdMs: Long) =
        ai.appdna.sdk.consent.ConsentTestLatch.arm(point, holdMs)

    @JvmName("awaitConsentLatchEngagedForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun awaitConsentLatchEngagedForTesting(timeoutMs: Long): Boolean =
        ai.appdna.sdk.consent.ConsentTestLatch.awaitEngaged(timeoutMs)

    /** Completions, retry fires and evaluations that arrived at an ended sender (counted at the fence). */
    @JvmName("staleConsentArrivalsForTesting")
    @androidx.annotation.VisibleForTesting
    @androidx.annotation.RestrictTo(androidx.annotation.RestrictTo.Scope.LIBRARY_GROUP)
    internal fun staleConsentArrivalsForTesting(): Int = ai.appdna.sdk.consent.ConsentSignalSender.STALE_ARRIVALS.get()
}

/**
 * The canonical name of the identity-transition event. A constant rather than a literal at the
 * single call site because the cross-platform behavioral fixtures assert this name — a rename must
 * break the fixture, not slip through.
 */
internal const val IDENTIFY_EVENT = "identify"

/**
 * The `identify` event's property shape, lifted out of [AppDNA.identify].
 *
 * WHY: the property NAMES are the contract (BigQuery alias resolution reads them, and the shared
 * fixtures pin them cross-platform), but they were built inline inside a function that first needs a
 * configured SDK — network, Firestore, billing — so nothing could assert the shape without booting
 * all of it. Verbatim move; `identify()` still emits it. Mirrors iOS AppDNA.swift:386-395.
 */
internal fun buildIdentifyProps(
    userId: String,
    previousAnonId: String?,
    previousUserId: String?,
    traits: Map<String, Any>?,
): Map<String, Any> {
    val props = mutableMapOf<String, Any>(
        "user_id" to userId,
        "anon_id" to (previousAnonId ?: ""),
    )
    if (previousUserId != null && previousUserId != userId) {
        props["previous_user_id"] = previousUserId
    }
    if (traits != null) {
        // JSON values and LocationData (as its answer map) only; the public identify already sanitised
        // and logged, so this is silent and a no-op for it ([ai.appdna.sdk.core.IdentifyTraits]).
        props["traits"] = ai.appdna.sdk.core.IdentifyTraits.sanitize(traits, log = false) ?: traits
    }
    return props
}
