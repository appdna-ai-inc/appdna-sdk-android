package ai.appdna.sdk.paywalls

import ai.appdna.sdk.core.authoredImageSemantics
import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.Log
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Divider
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import ai.appdna.sdk.core.entryAnimation
import ai.appdna.sdk.core.sectionStagger
import ai.appdna.sdk.core.ctaAnimation
import ai.appdna.sdk.core.planSelectionAnimation
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.onboarding.chunkyBottomEdge
import ai.appdna.sdk.onboarding.buttonDropShadow
import ai.appdna.sdk.core.StyleEngine.applyContainerStyle
import ai.appdna.sdk.core.LocalizationEngine
import ai.appdna.sdk.core.dismissAnimation
import ai.appdna.sdk.core.LottieBlock
import ai.appdna.sdk.core.LottieBlockView
import ai.appdna.sdk.core.RiveBlock
import ai.appdna.sdk.core.RiveBlockView
import ai.appdna.sdk.core.VideoBlock as CoreVideoBlock
import ai.appdna.sdk.core.VideoBlockView as CoreVideoBlockView
import ai.appdna.sdk.core.ConfettiOverlay
import ai.appdna.sdk.core.HapticEngine
import ai.appdna.sdk.core.HapticType
import ai.appdna.sdk.core.IconView
import ai.appdna.sdk.core.IconReference
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import ai.appdna.sdk.onboarding.blockMargin
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.launch
// Accessibility string resources (Close / Restore /
// Purchase). Hosts can override these via their own `strings.xml`.
import ai.appdna.sdk.R

/** The plan card's selection circle, for tests that check where it sits. */
internal const val PLAN_SELECTION_CIRCLE_TAG = "paywall.plan.selection_circle"
internal const val PLAN_SELECTION_CIRCLE_LEADING_TAG = "paywall.plan.selection_circle.leading"
internal const val PLAN_BADGE_TRAILING_TAG = "paywall.plan.badge_trailing"
/** the spacer that keeps a first non-header section clear of the close control. */
internal const val PAYWALL_CLOSE_RESERVE_TAG = "paywall.close_reserve"
/** the column of a `layout_type: centered` features list. */
internal const val FEATURES_CENTERED_TAG = "paywall.features.centered"

/**
 * Activity to render paywall UI using Jetpack Compose.
 * Follows the same pattern as SurveyActivity.
 */
class PaywallActivity : ComponentActivity() {

    /*
     * A debuggable host measures its own main-thread stalls while this surface is in front.
     *
     * A customer's logcat carried `wm_failed_to_pause` for `PaywallActivity` at the moment an
     * onboarding map step ended, and nothing of ours said what was running. A release build pays
     * nothing: `MainThreadStall.start` returns immediately when the host is not debuggable.
     */
    override fun onResume() {
        super.onResume()
        ai.appdna.sdk.core.MainThreadStall.start(this, "PaywallActivity")
    }

    override fun onPause() {
        ai.appdna.sdk.core.MainThreadStall.stop()
        super.onPause()
    }


    // Instance-level snapshot
    // of the dismiss callback so `onDestroy` can fire it as a backstop when
    // the OS / user kills the Activity outside the regular dismissal paths
    // (task swipe in recents, low-memory kill, finish() from elsewhere).
    // Without this, an onboarding-presented paywall that's force-killed
    // never routes its `on_dismiss_target`, leaving the host onboarding
    // flow stuck in mid-state on next resume.
    private var snapshotOnDismiss: ((DismissReason) -> Unit)? = null
    private var dispatchedDismiss: Boolean = false
    // 3 P1 fix — instance-stored
    // launch token so cleanup/onBackPressed/onDestroy can pull THIS
    // Activity's slots from the per-launch registry, not whatever was
    // last written to the static companion-object slots.
    private var launchToken: String? = null
    private var instanceConfig: PaywallConfig? = null
    private var instancePaywallId: String? = null
    // When this Activity became visible, to gate delayed-dismiss
    // (`dismiss.delay_seconds`) back-press the same way the on-screen X is gated.
    private var presentedAtMs: Long = 0L

    /**
     * Host-controlled opt-out for SDK auto-dismiss on
     * restore success. Hosts that want to keep the paywall visible after
     * restore (e.g. show a "Restored! Tap X when ready" overlay) flip
     * this flag inside their `onPaywallRestoreCompleted` delegate body
     * before returning. When true, [dismissAfterRestore] short-circuits.
     * Mirrors iOS PaywallDismissGuard.skipSDKAutoDismiss.
     */
    internal var skipSDKAutoDismiss: Boolean = false

    /**
     * Auto-dismiss on restore success. Called from
     * [PaywallManager.handleRestore] AFTER the delegate's
     * `onPaywallRestoreCompleted(productIds)` fires with non-empty products.
     * No-ops if the user already dismissed (`dispatchedDismiss`) or if the
     * host requested to keep the paywall up ([skipSDKAutoDismiss]).
     *
     * Also no-op when the Activity is
     * mid-lifecycle (`isFinishing` or `isChangingConfigurations`). If the
     * user rotates the device during a restore call, the BillingClient
     * coroutine continuation lands here on the OLD Activity instance via
     * the WeakReference registry. Calling `finish()` + firing
     * `snapshotOnDismiss` on a config-changing Activity races with the
     * new Activity's onCreate and corrupts dismiss routing. Bridge state
     * (`didPurchase=true`) survives in OnboardingActivity, so when the
     * recreated PaywallActivity comes up and the user taps X, the
     * dismiss-time routing still lands on `on_success_target` correctly.
     */
    internal fun dismissAfterRestore() {
        if (dispatchedDismiss) return
        if (skipSDKAutoDismiss) return
        if (isFinishing || isChangingConfigurations) return
        dispatchedDismiss = true
        // Surface the dismiss reason on the captured `onDismiss` slot so
        // the onboarding bridge / host can route via `on_success_target`
        // (Fix 1B already flipped didPurchase=true via the bridge so this
        // path lands on the same outcome as a real purchase).
        // Emit RESTORE_SUCCESS ("restore_success") instead
        // of PURCHASED so dashboards filtering MTPU vs restore can segment
        // correctly. Matches iOS PaywallManager.swift:411 dismiss_reason.
        snapshotOnDismiss?.invoke(DismissReason.RESTORE_SUCCESS)
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge so the full-bleed paywall background paints UNDER
        // the system bars like iOS .ignoresSafeArea(). IDENTICAL to OnboardingActivity:
        // the demo app's Theme.Translucent.NoTitleBar sets FLAG_TRANSLUCENT_STATUS/
        // NAVIGATION, which forces an opaque/scrim bar background and makes
        // statusBarColor=transparent a NO-OP — the bars stayed PURE BLACK top + bottom
        // (the "black gaps"). enableEdgeToEdge() lays the window out edge-to-edge with
        // explicit TRANSPARENT SystemBarStyle scrims (the no-arg form installs a dark
        // nav scrim); then clearing the translucent flags + DRAWS_SYSTEM_BAR_BACKGROUNDS
        // lets the gradient paint under the bars. (Manual setDecorFitsSystemWindows +
        // statusBarColor alone did NOT work here — same lesson as the onboarding screens.)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.clearFlags(
            android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                android.view.WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION,
        )
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        val paywallId = intent.getStringExtra(EXTRA_PAYWALL_ID) ?: run {
            finish()
            return
        }
        // 3 — read THIS Activity's
        // launch slot via the per-call UUID extra. Concurrent launches
        // each get their own slot; no clobber.
        //
        // 4 — PEEK (not remove) so the
        // slot survives Activity recreation (rotation, dark-mode toggle,
        // font-scale, locale, multi-window resize). Removal happens in
        // onDestroy only when `isFinishing && !isChangingConfigurations`
        // — i.e. real dismissal, not config-change recreate. Without
        // this, a rotation mid-paywall would call onCreate again, find
        // no slot, finish(), and the user's purchase context vanishes.
        val token = intent.getStringExtra(EXTRA_LAUNCH_TOKEN)
        val slots = token?.let { activeLaunches[it] } ?: run {
            // Process-death recovery.
            // If we're being recreated by the OS (`savedInstanceState != null`)
            // but the static `activeLaunches` map is empty, the SDK process was
            // killed since the original launch and our in-memory callbacks are
            // gone. Fire the global PaywallDelegate so analytics + onPaywallDismissed
            // fires (with `reason=process_death`) instead of finishing silently.
            if (savedInstanceState != null) {
                try {
                    // Emit canonical
                    // `paywall_close` event (matches iOS PaywallManager.swift:104
                    // + Android PaywallManager.kt:136) instead of the
                    // dashboard-divergent `paywall_dismissed` name.
                    // Use `dismiss_reason` key
                    // matching iOS PaywallManager.swift:120-124 + happy-path
                    // PaywallManager.kt:139. Was `reason` — divergent from
                    // every other paywall_close row, BigQuery `dismiss_reason`
                    // column would be NULL for process-death rows.
                    AppDNA.track("paywall_close", mapOf(
                        "paywall_id" to paywallId,
                        "dismiss_reason" to "process_death",
                    ) + AppDNA.servedPaywallContentStamp(paywallId))
                    AppDNA.paywall.listener?.onPaywallDismissed(paywallId)
                } catch (e: Throwable) {
                    Log.warning { "Process-death recovery delegate fire failed: ${e.message}" }
                }
            }
            finish()
            return
        }
        launchToken = token
        val config = slots.config
        instanceConfig = config
        instancePaywallId = paywallId
        presentedAtMs = System.currentTimeMillis()
        // Register this Activity so PaywallManager can
        // call dismissAfterRestore() on it after a successful restore.
        activePaywallInstances[paywallId] = java.lang.ref.WeakReference(this)

        val onAppear = slots.onAppear
        val onDismiss = slots.onDismiss
        val onPlanSelected = slots.onPlanSelected
        val onPlanSelectedFrom = slots.onPlanSelectedFrom
        val onPromoCodeSubmit = slots.onPromoCodeSubmit
        // Restore lifecycle hook (delegate-fired by PaywallManager)
        val onRestoreCb = slots.onRestore
        val onActionCb = slots.onAction

        // Capture onDismiss
        // on the instance so onDestroy can fire it when the regular paths
        // (Compose onDismiss, onBackPressed) didn't run.
        snapshotOnDismiss = onDismiss

        // Notify appearance
        onAppear?.invoke()

        setContent {
            // Read system dark-mode pref so the renderer can
            // pick `dark` overrides from paywall content blocks. Mirrors the
            // SurveyActivity pattern landed by Phase D for surveys.
            val isDark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (isDark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                // PROVIDED, not passed: one more parameter on PaywallScreen made ART
                // reject the class outright (see LocalPaywallAction).
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalPaywallAction provides { action -> onActionCb?.invoke(action) },
                ) {
                // A paywall authored as a bottom sheet or a centred card draws over the app (this activity is
                // translucent) on its own backdrop; a backdrop tap or a swipe down closes it like the close button.
                val presentation = ai.appdna.sdk.core.ResolvedSurfacePresentation.resolve(
                    config.layout.presentation, dismissible = config.dismiss?.allowed ?: true)
                ai.appdna.sdk.core.PresentedSurface(
                    presentation = presentation,
                    greedy = true,
                    fill = config.layout.background?.color?.let { StyleEngine.parseColor(it) } ?: Color.White,
                    onDismiss = {
                        if (!dispatchedDismiss) {
                            dispatchedDismiss = true
                            onDismiss?.invoke(DismissReason.TAPPED_OUTSIDE)
                            cleanup()
                        }
                    },
                ) {
                PaywallScreen(
                    config = config,
                    onPlanSelected = { plan, metadata ->
                        // The purchase starts from THIS Activity, the paywall on screen (see LaunchSlots).
                        if (onPlanSelectedFrom != null) onPlanSelectedFrom(this@PaywallActivity, plan, metadata)
                        else onPlanSelected?.invoke(plan, metadata)
                    },
                    onRestore = {
                        // Forward restore taps to the
                        // PaywallManager-supplied lifecycle callback.
                        onRestoreCb?.invoke()
                    },
                    onDismiss = { reason ->
                        dispatchedDismiss = true
                        onDismiss?.invoke(reason)
                        cleanup()
                    },
                    onPromoCodeSubmit = onPromoCodeSubmit,
                    isDark = isDark,
                )
                }
                }
            }
        }
    }

    private fun cleanup() {
        // 3 — slot was already removed
        // from activeLaunches in onCreate; no companion-object cleanup
        // required. instanceConfig is dropped by Activity destruction.
        instanceConfig = null
        finish()
    }

    override fun onBackPressed() {
        // Force-choice paywalls: when `dismiss.allowed == false`,
        // intercept the system back so the user can't dismiss without selecting
        // a plan or restoring. Mirrors iOS `Paywalls/PaywallRenderer.swift` which
        // wraps the paywall in `.interactiveDismissDisabled(!allowed)`.
        // 3 — read THIS Activity's
        // dismiss policy from instanceConfig, NOT a global slot.
        // `delay_seconds` reveals dismiss after N seconds even when
        // allowed=false (winback). Back is blocked only while the paywall is NOT
        // yet dismissable: a true force-choice (allowed=false AND no delay) blocks
        // forever; a delayed-dismiss blocks until its delay elapses, then allows back.
        val dismiss = instanceConfig?.dismiss
        val allowed = dismiss?.allowed ?: true
        val delaySeconds = dismiss?.delay_seconds ?: 0
        val elapsedSeconds = (System.currentTimeMillis() - presentedAtMs) / 1000
        val dismissableNow = allowed || (delaySeconds > 0 && elapsedSeconds >= delaySeconds)
        if (!dismissableNow) {
            return
        }
        dispatchedDismiss = true
        @Suppress("DEPRECATION")
        super.onBackPressed()
        snapshotOnDismiss?.invoke(DismissReason.DISMISSED)
        cleanup()
    }

    override fun onDestroy() {
        // Backstop for
        // dismissal paths that don't go through `onBackPressed` or the
        // Compose `onDismiss` callback (OS kill, task-recents swipe,
        // external `finish()`). Without this an onboarding-presented
        // paywall force-killed mid-display never routes
        // `on_dismiss_target`, stranding the onboarding flow.
        if (isFinishing && !dispatchedDismiss) {
            val cb = snapshotOnDismiss
            snapshotOnDismiss = null
            cb?.invoke(DismissReason.DISMISSED)
        }
        // 4 — GC the launch slot ONLY
        // on real dismissal (`isFinishing && !isChangingConfigurations`).
        // Config-change recreates (rotation, dark-mode, locale, font
        // scale) MUST keep the slot so the recreated Activity's
        // onCreate can read it. Without this guard, rotating the device
        // during a paywall would lose all pending callbacks +
        // PaywallConfig and `finish()` the recreated instance.
        if (isFinishing && !isChangingConfigurations) {
            launchToken?.let { activeLaunches.remove(it) }
            // Clear our weak ref entry so a stale
            // reference can't be returned to PaywallManager after the
            // Activity is gone.
            instancePaywallId?.let { id ->
                val ref = activePaywallInstances[id]
                if (ref?.get() === this) activePaywallInstances.remove(id)
            }
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PAYWALL_ID = "paywall_id"
        private const val EXTRA_LAUNCH_TOKEN = "paywall_launch_token"

        // 3 P1 fix — per-launch slot
        // registry. Replaces the old single-set companion-object vars
        // (pendingConfig / pendingOnDismiss / etc.) which were CLOBBERED
        // when two `PaywallManager.present()` calls happened in quick
        // succession (e.g. journey trigger + host-initiated). Two rapid
        // launches both wrote to the same slots; the FIRST Activity's
        // onCreate then read SECOND launch's payload, rendering the wrong
        // paywall and firing the wrong host listeners. iOS UIKit's
        // `present(_:animated:)` no-ops a duplicate present on the same
        // parent VC; Android's `startActivity` stacks → exposed this race.
        //
        // Now: each `launch()` mints a UUID, stores its payload in this
        // map under the UUID, passes the UUID via Intent.putExtra. Each
        // Activity reads its OWN payload in onCreate via the UUID extra
        // and removes its slot. Concurrent launches each have their own
        // payload — no clobber. Mirrors how iOS captures delegate refs
        // in per-call SwiftUI sheet closures.
        internal data class LaunchSlots(
            val config: PaywallConfig,
            val onAppear: (() -> Unit)? = null,
            val onDismiss: ((DismissReason) -> Unit)? = null,
            val onPlanSelected: ((PaywallPlan, Map<String, Any>) -> Unit)? = null,
            val onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)? = null,
            val onRestore: (() -> Unit)? = null,
            /**
             * A plan tap, with THIS paywall's own Activity. Wins over [onPlanSelected] when set.
             *
             * The purchase must start from the surface the user is looking at. It used to start from the
             * Activity that PRESENTED the paywall, which sits underneath it: Play's own sheet is a separate
             * activity and still came to the front, but a provider that attaches its UI to the Activity it is
             * given (RevenueCat's Test Store dialog, through a host purchase controller) drew it UNDER the
             * paywall, and the CTA stayed on "Processing..." until the user backed out of the paywall.
             */
            val onPlanSelectedFrom: ((Activity, PaywallPlan, Map<String, Any>) -> Unit)? = null,
            /**
             * What the USER DID, reported separately from what it achieved.
             *
             * `CTA_TAPPED` used to be emitted by `PaywallManager.onPlanSelected`, which is reached
             * only once the renderer's `plan != null` guard has passed. So a tap that could not
             * proceed told the host nothing, and "the SDK never heard it" and "the store refused"
             * were the same silence.
             *
             * One slot for the whole `PaywallAction` set rather than one per case: the renderer
             * decides WHICH action happened, and a per-case slot would have to be threaded through
             * `PaywallSectionView` five times over.
             */
            val onAction: ((PaywallAction) -> Unit)? = null,
        )
        private val activeLaunches = java.util.concurrent.ConcurrentHashMap<String, LaunchSlots>()

        // Per-paywallId registry of live PaywallActivity
        // instances. Used by [PaywallManager.handleRestore] to call
        // [PaywallActivity.dismissAfterRestore] when restore succeeds with
        // non-empty productIds. Stored as WeakReference so a leaked entry
        // never holds the Activity beyond its real lifecycle.
        //
        // In practice only one paywall presents at a time per paywallId;
        // a second present overwrites the prior weak ref, and the prior
        // Activity (if still alive) is dismissed by its own onDestroy
        // path. Mirrors iOS PaywallManager's per-presentation closure
        // capture of viewController.
        private val activePaywallInstances =
            java.util.concurrent.ConcurrentHashMap<String, java.lang.ref.WeakReference<PaywallActivity>>()

        /**
         * Look up the currently-live PaywallActivity for
         * the given paywallId so [PaywallManager.handleRestore] can call
         * [dismissAfterRestore] from a non-Activity coroutine context.
         * Returns null if no Activity is registered or the WeakReference
         * has been cleared by GC.
         */
        @JvmStatic
        internal fun activeInstance(paywallId: String): PaywallActivity? =
            activePaywallInstances[paywallId]?.get()

        /** the paywall is still on screen: a live, not-finishing activity for [paywallId]. */
        @JvmStatic
        internal fun isStillShowing(paywallId: String): Boolean =
            activePaywallInstances[paywallId]?.get()?.let { !it.isFinishing && !it.isDestroyed } ?: false

        /**
         * Finish ALL live paywall activities
         * (one per paywallId in normal use). Called from
         * [PaywallManager.handlePostPurchaseFailure] when
         * `on_failure.action == "dismiss"` so the paywall actually closes
         * after a card-decline, mirroring iOS PaywallManager.swift:322-324
         * `viewController.dismiss(animated:true)`.
         */
        @JvmStatic
        internal fun dismissCurrent(suppressDismissCallback: Boolean = false) {
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            activePaywallInstances.values.forEach { ref ->
                ref.get()?.let { activity ->
                    handler.post {
                        if (!activity.isFinishing) {
                            // When the CALLER already handles the dismiss notification (the
                            // post-purchase success branches fire onPaywallDismissed / onPostPurchase*
                            // themselves, matching iOS which does NOT re-route on_dismiss or emit
                            // paywall_close after a purchase), mark the dismiss as dispatched so the
                            // onDestroy backstop (which fires the onDismiss lambda → paywall_close +
                            // onPaywallDismissed) does NOT double-fire.
                            if (suppressDismissCallback) activity.dispatchedDismiss = true
                            activity.finish()
                        }
                    }
                }
            }
        }

        // Read-only accessor for `onBackPressed` to consult the active
        // paywall's `dismiss.allowed` field. Returns null if the Activity
        // already consumed and removed its slot, in which case the back
        // press should fall through to system default (allowed).
        internal fun slotsForToken(token: String?): LaunchSlots? =
            token?.let { activeLaunches[it] }

        /**
         * Clear all in-flight slot
         * captures. Called from `AppDNA.shutdown()`.
         */
        @JvmStatic
        internal fun clearActiveLaunches() {
            activeLaunches.clear()
        }

        @JvmStatic
        fun launch(
            context: Context,
            paywallId: String,
            config: PaywallConfig,
            paywallContext: PaywallContext? = null,
            onAppear: (() -> Unit)? = null,
            onDismiss: ((DismissReason) -> Unit)? = null,
            onPlanSelected: ((PaywallPlan, Map<String, Any>) -> Unit)? = null,
            onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)? = null,
            onRestore: (() -> Unit)? = null,
            onAction: ((PaywallAction) -> Unit)? = null,
            onPlanSelectedFrom: ((Activity, PaywallPlan, Map<String, Any>) -> Unit)? = null,
        ) {
            val token = java.util.UUID.randomUUID().toString()
            activeLaunches[token] = LaunchSlots(
                // Every `{{savings_percent}}` filled on the way in, whatever the caller did first. The
                // manager fills it after the store lookup and that pass is idempotent (a filled text has no
                // token left); a caller that launches the activity directly used to reach the text engine
                // with the token still in it, which dropped it and drew "Save" with no figure.
                config = config.applyingSavings(),
                onAppear = onAppear,
                onDismiss = onDismiss,
                onPlanSelected = onPlanSelected,
                onPromoCodeSubmit = onPromoCodeSubmit,
                onRestore = onRestore,
                onAction = onAction,
                onPlanSelectedFrom = onPlanSelectedFrom,
            )
            val intent = Intent(context, PaywallActivity::class.java).apply {
                putExtra(EXTRA_PAYWALL_ID, paywallId)
                putExtra(EXTRA_LAUNCH_TOKEN, token)
                // In the presenting Activity's task. Always adding NEW_TASK put the paywall in a task of its own when
                // the host's Activity has its own `taskAffinity` (Flutter's template sets `""`), and Android then
                // keeps touches from passing to a window of an Activity in another task: a purchase controller's
                // provider dialog on the host's Activity could be seen but not tapped.
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            // 4 — startActivity can
            // throw (ActivityNotFoundException, SecurityException, or
            // background-launch denial on Android 12+). Without
            // try/catch, the slot would be orphaned forever — leaking
            // a PaywallConfig + 5 closures per failed launch. On throw,
            // remove the slot AND fire onDismiss so the host's pending
            // paywall context (e.g. an onboarding flow waiting for the
            // paywall outcome) doesn't strand.
            try {
                context.startActivity(intent)
            } catch (t: Throwable) {
                activeLaunches.remove(token)
                onDismiss?.invoke(DismissReason.DISMISSED)
                throw t
            }
        }

        /**
         * Broadcast post-purchase success overlay (confetti +
         * lottie) into a live PaywallActivity composition. Mirrors iOS's
         * `NotificationCenter.default.post(.paywallPurchaseSuccess, ...)`.
         */
        @Volatile internal var postPurchaseOverlay: PostPurchaseOverlayState? = null

        /**
         * Bumped by [PaywallManager] when a paywall purchase ends without success
         * (a failure, a user cancel, a pending approval, or the purchase coroutine cancelled — e.g.
         * `shutdown()` with the paywall on screen) — and, since an earlier fix, after a success with no `on_success`
         * config, where the paywall stays up for the host to close. A live paywall re-enables its CTA (`isPurchasing =
         * false`) when it sees the value change. Before this, only a drained `retry` / `show_error`
         * overlay reset it, so a failure with no `on_failure` config — or a cancelled purchase — left the
         * CTA spinning and disabled for good.
         */
        internal val purchaseEndedSignal = java.util.concurrent.atomic.AtomicLong(0L)

        @JvmStatic
        internal fun signalPurchaseEnded() {
            purchaseEndedSignal.incrementAndGet()
        }

        /**
         * A purchase SUCCEEDED and an authored `particle_effect` should now celebrate it.
         *
         * 🔴 ITS OWN SIGNAL, and the four `on_success` branches are why. The effect used to start on
         * the CTA TAP (with no trigger check at all here), so a user who cancelled or was declined
         * watched a congratulatory animation and nothing ever stopped it. Riding on the overlay
         * payload instead would have covered only `show_message`, because that is the sole branch
         * that sets one — and `dismiss`, `deep_link` and `next_step` are exactly the branches where
         * a celebration during `delay_ms` is the point. Mirrors iOS `.paywallPurchaseCelebrate`.
         */
        internal val purchaseCelebrateSignal = java.util.concurrent.atomic.AtomicLong(0L)

        @JvmStatic
        internal fun signalPurchaseCelebrate() {
            purchaseCelebrateSignal.incrementAndGet()
        }
    }
}

/**
 * Payload for the post-purchase success overlay (confetti +
 * lottie animation rendered atop the paywall after a successful purchase).
 */
internal data class PostPurchaseOverlayState(
    val message: String? = null,
    val confetti: Boolean = false,
    val lottieUrl: String? = null,
    /**
     * Failure overlay
     * retry CTA. Mirrors iOS PaywallManager.swift:309-313 which posts
     * `paywallPurchaseFailure` notification with `retry_text` /
     * `action`. PaywallRenderer.swift:351-353 renders a labelled retry
     * button when `action == "retry"`. Android failure overlay
     * previously dropped both fields — this surface re-introduces them.
     */
    val retryText: String? = null,
    val action: String? = null,
    val allowDismiss: Boolean = true,
)

/**
 * A failed purchase is a BOTTOM BANNER, the same presentation iOS draws
 * (`PaywallRenderer.swift`, "Post-purchase error banner").
 *
 * It used to be a centred card over a full-screen scrim, so one authored `post_purchase.on_failure`
 * looked like two different products: Android dimmed the whole paywall and put the plan rows and the
 * CTA behind the scrim; iOS left them visible, so a retry is one tap on the button that buys. The
 * owner chose the banner (2026-10-24).
 *
 * Geometry and styling mirror iOS exactly, because the point is that the two stop differing:
 *  - no scrim — only the banner itself is hit-testable, the rest of the paywall stays reachable;
 *  - full width less 16 each side, 20 inner padding, radius 16, red at 0.9 (`Color.red`, #FF3B30);
 *  - 15sp white centred text (iOS `.subheadline`), a translucent-white retry pill (radius 8, 24×10);
 *  - 16 above the MEASURED pinned group, `max(80, pinnedZoneHeight + 16)`. The caller passes the
 *    group's height plus the `footer_padding` below it — the same quantity iOS measures. That height
 *    already CONTAINS the navigation-bar inset (the CTA column pads itself for it), so the banner adds
 *    no inset of its own; only the 80 floor is lifted above the bar, as iOS's floor sits above the
 *    home indicator. Adding `navigationBarsPadding()` here counted the inset twice — a ~40dp gap
 *    on the api34 emulator where iOS leaves 16;
 *  - tapping the banner dismisses it, as on iOS: a tap aimed at a CTA it overlaps recovers.
 */
@Composable
internal fun PurchaseFailureBanner(
    message: String,
    retryText: String?,
    pinnedZoneHeight: Dp,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    val visible = remember { androidx.compose.animation.core.MutableTransitionState(false).apply { targetState = true } }
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.animation.AnimatedVisibility(
            visibleState = visible,
            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
        ) {
            Column(
                modifier = Modifier
                    .padding(bottom = maxOf(80.dp + navInset, pinnedZoneHeight + 16.dp))
                    .padding(horizontal = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFFF3B30).copy(alpha = 0.9f))
                    .clickable { onDismiss() }
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(text = message, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center)
                if (retryText != null) {
                    Text(
                        text = retryText,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable { onRetry() }
                            .padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

// Parity: maps a console font-weight string (normal | medium | semibold | bold) to a Compose
// FontWeight. Mirrors iOS resolveCTAFontWeight semantics.
//
// The fallback is a PARAMETER because the countdown needs two of them: its label has
// always drawn SemiBold and its digits Bold, so one shared default would have changed the pixels
// of every countdown already in the field.
/**
 * the page gradient's ends as fractions of the page (from x, from y, to x, to y) for a CSS angle, the convention
 * the console draws (`linear-gradient(<angle>deg, …)`) and `StyleEngine` uses: 0° runs bottom → top, 90° left → right,
 * 180° top → bottom. This used the maths convention (`cos`, `sin`), which turned every page gradient 90°: the default
 * 180° ran right → left. Same formula as iOS `PaywallRenderer.pageGradientPoints`.
 */
internal fun pageGradientFractions(angleDegrees: Double): List<Float> {
    val rads = angleDegrees * Math.PI / 180.0
    val dx = kotlin.math.sin(rads)
    val dy = -kotlin.math.cos(rads)
    return listOf((0.5 - dx / 2).toFloat(), (0.5 - dy / 2).toFloat(), (0.5 + dx / 2).toFloat(), (0.5 + dy / 2).toFloat())
}

/**
 * A page gradient stop's place along the gradient, 0..1. The console writes `position` as a percentage and iOS divides by
 * 100; read as a fraction, every stop past the first clamped to the end, so only the first two colours were drawn.
 */
internal fun pageGradientStopFraction(position: Double?): Float = ((position ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()

fun resolveWeight(w: String?, fallback: FontWeight): FontWeight = when (w?.lowercase()) {
    "normal", "regular" -> FontWeight.Normal
    "medium" -> FontWeight.Medium
    "bold" -> FontWeight.Bold
    "semibold" -> FontWeight.SemiBold
    else -> fallback
}

/** The paywall CTA label's weight: the authored `cta_font_weight`, else bold (700), as the console preview draws an unstyled CTA (owner). */
fun resolveCtaWeight(w: String?): FontWeight = resolveWeight(w, FontWeight.Bold)

/** The paywall's own accent: its CTA's authored colour ([PaywallAccent.ctaHex]), else the brand accent. */
@Composable
private fun paywallAccent(config: PaywallConfig): Color =
    PaywallAccent.ctaHex(config)?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()

@Composable
fun PaywallScreen(
    config: PaywallConfig,
    onPlanSelected: (PaywallPlan, Map<String, Any>) -> Unit,
    onRestore: () -> Unit,
    onDismiss: (DismissReason) -> Unit,
    // Callback for promo code validation. Returns true if code is valid, false otherwise.
    onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)? = null,
    // System dark-mode pref. Renderers/blocks may apply
    // `dark` overrides from console-designed paywall content based on this.
    isDark: Boolean = false,
) {
    // A paywall with no authored background paints the system's; every default ink reads THAT page.
    val systemPage = MaterialTheme.colorScheme.background
    // in dark appearance the paywall's dark variant (its `dark` maps merged in), else the config itself.
    @Suppress("NAME_SHADOWING")
    val config = remember(config, systemPage, isDark) {
        config.resolved(isDark).withSystemPage(String.format("#%06X", systemPage.toArgb() and 0xFFFFFF))
    }
    // The status and navigation bar icons contrast with the page the paywall draws, not the phone's theme (the onboarding
    // rule, `systemBarsUseDarkIcons`): a light paywall in a dark phone keeps dark icons, and the reverse.
    PaywallSystemBarIcons(config)
    // Out-of-band, because one more PARAMETER on this composable made ART reject it
    // (see LocalPaywallAction).
    val onAction = LocalPaywallAction.current
    // Saveable: a recreation the activity does not handle (a theme change) keeps the user's pick.
    // Initial state, not an effect's: the first frame has the default plan and the close control (`PaywallFirstFrame`).
    var selectedPlanId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(PaywallFirstFrame.defaultPlanId(config)) }
    var showDismiss by remember { mutableStateOf(PaywallFirstFrame.showsDismiss(config.dismiss)) }
    // The Back button has its OWN delay, so it cannot ride on `showDismiss`.
    var showBack by remember { mutableStateOf(PaywallFirstFrame.showsBack(config.dismiss)) }
    var isPurchasing by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(0f) }
    var showConfetti by remember { mutableStateOf(false) }
    // Hoisted toggle states for inclusion in purchase metadata
    val toggleStates = remember { mutableStateMapOf<String, Boolean>() }
    // Promo state hoisted out of PaywallPromoInputSection
    // so CTA tap handlers can fold the validated code into the purchase
    // metadata. Mirrors iOS `PaywallRenderer.swift:2160-2167`.
    var promoCode by remember { mutableStateOf("") }
    var promoState by remember { mutableStateOf("idle") } // idle | loading | success | error
    // Post-purchase success overlay state. Drained from the
    // companion-object slot every recomposition so PaywallManager.handle
    // PostPurchaseSuccess can fire confetti + lottie atop the paywall while
    // the dismiss timer counts down.
    var postPurchaseOverlay by remember { mutableStateOf<PostPurchaseOverlayState?>(null) }
    val coroutineScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        // The purchase-ended signal as of this composition; a later bump re-enables
        // the CTA (see [PaywallActivity.signalPurchaseEnded]).
        var seenPurchaseEnded = PaywallActivity.purchaseEndedSignal.get()
        // The celebrate signal, read the same way as the ended one.
        var seenCelebrate = PaywallActivity.purchaseCelebrateSignal.get()
        // Poll the companion-object slot for new overlay payloads. Cheap
        // (one variable read per frame) — and we only enter this loop while
        // the paywall composition is alive.
        while (true) {
            val purchaseEnded = PaywallActivity.purchaseEndedSignal.get()
            if (purchaseEnded != seenPurchaseEnded) {
                seenPurchaseEnded = purchaseEnded
                isPurchasing = false
            }
            val celebrate = PaywallActivity.purchaseCelebrateSignal.get()
            if (celebrate != seenCelebrate) {
                seenCelebrate = celebrate
                // The authored trigger is honoured HERE, which it never was at the tap: an effect
                // authored `on_appear` used to fire on the CTA tap too.
                if (config.particle_effect?.trigger == "on_purchase") showConfetti = true
            }
            val pending = PaywallActivity.postPurchaseOverlay
            /*
             * Take ANY pending payload. The slot is cleared below on every take, so there is
             * nothing to de-duplicate, and comparing it to what is on screen was a bug: the state is
             * a data class, so a second IDENTICAL failure (the same card declined twice) compared
             * equal, was never taken, and sat in the slot. Tapping the banner away then left the slot
             * full, and the next poll put the banner straight back — measured on the api34 emulator.
             */
            if (pending != null) {
                postPurchaseOverlay = pending
                PaywallActivity.postPurchaseOverlay = null
                // A drained failure overlay (retry / show_error) means the purchase
                // did NOT complete — re-enable the CTA so the user isn't stuck behind
                // a permanently-disabled button. iOS resets in its failure observer;
                // success overlays use other actions and are left untouched.
                if (pending.action == "retry" || pending.action == "show_error") {
                    isPurchasing = false
                }
                // Auto-dismiss after 4s when the overlay has no Retry CTA
                // — without this, an error overlay shown via show_error
                // (no retry) with allowDismiss=false leaves the user
                // stranded behind a dim backdrop with no escape. When
                // action=="retry" the overlay stays up; user must pick
                // Retry vs tap-to-dismiss. Mirrors iOS PaywallRenderer
                // `.paywallPurchaseFailure` observer auto-dismiss.
                if (pending.action != "retry") {
                    val target = pending
                    coroutineScope.launch {
                        kotlinx.coroutines.delay(4000)
                        if (postPurchaseOverlay === target) {
                            postPurchaseOverlay = null
                        }
                    }
                }
            }
            kotlinx.coroutines.delay(100)
        }
    }
    val currentView = LocalView.current

    fun triggerDismiss(reason: DismissReason = DismissReason.DISMISSED) {
        if (config.animation?.dismiss_animation != null) {
            isDismissing = true
            coroutineScope.launch {
                kotlinx.coroutines.delay(350)
                onDismiss(reason)
            }
        } else {
            onDismiss(reason)
        }
    }

    // Initialize toggle defaults + reveal a delayed close control. The default plan is initial state.
    LaunchedEffect(Unit) {
        // Initialize toggle defaults from config
        config.sections.filter { it.type == "toggle" }.forEach { section ->
            val key = section.data?.label ?: "toggle_${section.type}"
            if (section.data?.default_value != null) {
                toggleStates[key] = section.data.default_value
            }
        }

        // QA-R18 — honour `config.dismiss.allowed = false` on the
        // VISIBLE dismiss control, not just the system back button. Was
        // setting `showDismiss = true` unconditionally regardless of the
        // authored `allowed` flag, so a paywall configured as force-choice
        // (Winback / hard-paywall) STILL rendered an X / Skip / swipe-down
        // handle — defeating the whole point of `allowed: false`. The
        // onBackPressed gate at line ~265 caught back-press attempts but
        // the user could still tap the on-screen control to dismiss.
        //
        // iOS PaywallRenderer.swift gates `dismissControl` rendering on
        // `config.dismiss?.allowed != false` at the view level; mirror
        // that here.
        // A `delay_seconds > 0` means "REVEAL the dismiss control after N seconds"
        // and MUST win even when `allowed == false` — that's the WINBACK pattern
        // (force engagement for N seconds, THEN let the user leave). Previously
        // `allowed == false` hid the X unconditionally and ignored delay_seconds, so a
        // winback authored as {allowed:false, delay_seconds:10} could NEVER be dismissed.
        // Only a paywall that is BOTH disallowed AND has no delayed reveal is a true
        // hard force-choice. Mirrors iOS PaywallRenderer.swift dismiss gating.
        val delay = config.dismiss?.delay_seconds ?: 0
        if (PaywallFirstFrame.neverDismissable(config.dismiss)) {
            showDismiss = false
            return@LaunchedEffect
        }
        if (delay > 0) {
            kotlinx.coroutines.delay(delay * 1000L)
        }
        showDismiss = true
    }

    // The Back button reveals on its own schedule. Deliberately NOT gated on
    // `dismiss.allowed`: that flag is about the close affordance on a force-choice paywall, and an
    // author who switched Back on has said what they want.
    LaunchedEffect(config.dismiss?.back?.enabled, config.dismiss?.back?.delay_seconds) {
        val back = config.dismiss?.back
        if (back?.enabled != true) {
            showBack = false
            return@LaunchedEffect
        }
        val backDelay = back.delay_seconds ?: 0
        if (backDelay > 0) {
            kotlinx.coroutines.delay(backDelay * 1000L)
        }
        showBack = true
    }

    // Localization helper: Template variable interpolation
    val consentState = remember { mutableStateOf(false) }
    /** True while the CTA section carries a consent line that is not yet ticked: every purchase path waits. */
    val consentPending = PaywallPurchaseElements.consentText(config.sections.firstOrNull { it.type == "cta" }?.data) != null &&
        !consentState.value
    val templateContext = ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.OTHER)
    fun loc(key: String, fallback: String): String {
        val localized = LocalizationEngine.resolve(key, config.localizations, config.default_locale, fallback)
        // `{{plan.*}}` from the SELECTED plan first: the template engine reads an unknown namespace as remote
        // config. Resolved like `effectivePlans()` below (the plans section, else the root list) — iOS `selectedPlan`.
        val planText = if (PaywallPlanTokens.hasToken(localized)) {
            val plans = config.sections.firstOrNull { it.type == "plans" }?.data?.plans?.takeIf { it.isNotEmpty() }
                ?: config.plans.orEmpty()
            PaywallPlanTokens.fill(localized, plans.firstOrNull { it.id == selectedPlanId })
        } else localized
        return ai.appdna.sdk.core.TemplateEngine.interpolate(planText, templateContext)
    }

    // The CTA section's consent checkbox, one state for every place the CTA is drawn (iOS `consentGiven`).
    CompositionLocalProvider(LocalPaywallConsent provides consentState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .dismissAnimation(config.animation?.dismiss_animation, isDismissing)
            .entryAnimation(config.animation?.entry_animation, config.animation?.entry_duration_ms)
            .then(
                if ((config.dismiss?.type ?: "x_button") == "swipe_down") {
                    Modifier.offset(y = dragOffset.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dragOffset > 150) {
                                        triggerDismiss()
                                    } else {
                                        dragOffset = 0f
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (dragOffset + dragAmount > 0) {
                                        dragOffset += dragAmount
                                    }
                                }
                            )
                        }
                } else Modifier
            )
    ) {
        // Background
        PaywallBackground(config.background)

        // Extract sticky_footer section
        val stickyFooterSection = config.sections.firstOrNull { it.type == "sticky_footer" }

        // `effectivePlans` helper. Mirrors iOS
        // `PaywallRenderer.swift:511-512` resolution:
        //   sectionPlans = config.sections.first(where: { type == "plans" })?.data?.plans
        //   effectivePlans = sectionPlans.isEmpty ? (config.plans ?? []) : sectionPlans
        // Without this, any paywall authored at the document root (no plans
        // section, just top-level `plans: []`) renders with no plans on
        // Android — even though parser landed top-level `config.plans`
        // support already. Also resolves selection by id.
        fun effectivePlans(): List<PaywallPlan> {
            val sectionPlans = config.sections
                .firstOrNull { it.type == "plans" }
                ?.data?.plans
                ?: emptyList<PaywallPlan>()
            // The authored rank, which both platforms decoded and neither read.
            return PaywallPlanOrder.sorted(if (sectionPlans.isEmpty()) (config.plans ?: emptyList()) else sectionPlans)
        }

        /*
         * ONE "the CTA buys the selected plan", iOS's `handleCTATap()`. There were three copies
         * (the pinned CTA, a CTA section in the body or bottom zone, the sticky footer) and fixes kept
         * landing in one of them: one fix moved the celebration off the tap in the pinned copy only, so
         * the other two still started it on the tap. And the failure banner's retry was a
         * FOURTH, cut-down copy — no in-progress state, so the CTA stayed tappable mid-purchase, and an
         * empty metadata map, so a validated promo code and the toggles were dropped from the retry.
         * The retry now runs this too: retrying IS tapping the CTA again, as on iOS.
         */
        fun purchaseSelectedPlan() {
            // The tap, reported before the guard decides whether it can become a purchase.
            onAction(PaywallAction.CTA_TAPPED)
            // A consent line on the CTA section gates EVERY purchase path (sticky footer, an extra "purchase" button).
            if (consentPending) return
            val plan = effectivePlans().firstOrNull { p -> p.id == selectedPlanId } ?: return
            isPurchasing = true
            HapticEngine.triggerIfEnabled(currentView, config.haptic?.triggers?.on_button_tap, config.haptic)
            // No celebration here: it starts from PaywallActivity.signalPurchaseCelebrate()
            // once the purchase has actually succeeded, and it honours `trigger` there.
            val md = toggleStates.toMutableMap<String, Any>()
            if (promoState == "success" && promoCode.isNotBlank()) md["promo_code"] = promoCode
            onPlanSelected(plan, md.toMap())
        }
        // CTA text resolution chain is now
        // inlined at the CTA section render site (PaywallActivity.kt:~1497)
        // because that site lives inside PaywallSectionView, a separate
        // @Composable scope from PaywallScreen. The helper that previously
        // lived here was dead code.

        // The pinned-zone cap's state, declared HERE because the viewport is measured on
        // the Column below and Kotlin cannot see a variable declared after the lambda that reads it.
        var pinnedHeightPx by remember { mutableStateOf(0) }
        // A sheet or a card is not under the status bar; a full-screen paywall is.
        val fullscreenPresentation = ai.appdna.sdk.core.ResolvedSurfacePresentation.resolve(
            config.layout.presentation, dismissible = config.dismiss?.allowed ?: true,
        ).isFullscreen
        // the first body section is a `bleed_top` hero: the body starts at the top edge, under the status bar.
        val heroBleedsTop = PaywallImageTopBleed.applies(
            config.sections.firstOrNull { it.type != "cta" && it.type != "sticky_footer" && it.zone != "bottom" },
        )
        var viewportHeightPx by remember { mutableStateOf(0) }
        // How far the pinned group has degraded ([PaywallBottomZone.nextLevel]); latched upwards.
        var bottomZoneLevel by remember { mutableStateOf(0) }

        /*
         * The paywall lays out in the surface column (`min(width, 560)`, centred), and on a
         * wide window (regular width, ≥ 720dp, wider than tall) a paywall with a pitch before its
         * plans splits: the pitch (header, features, testimonials, images…) in a leading pane, the
         * plans and the pinned call to action in the trailing pane. The rule is shared with iOS and
         * the console (`surface_layout` fixture). The trailing pane is the same composition in both
         * modes, so the selected plan, a typed promo code and the scroll survive a fold or unfold.
         */
        val surfacePartition = ai.appdna.sdk.core.SurfaceLayout.paywallSplit(
            config.sections.map { it.type to it.zone },
        )
        val pitchSections: Set<PaywallSection> = surfacePartition.pitch.map { config.sections[it] }.toSet()
        ai.appdna.sdk.core.SurfaceMeasure(modifier = Modifier.fillMaxSize()) { _ ->
        ai.appdna.sdk.core.SurfacePanes(
            splits = surfacePartition.splits,
            lead = {
                PaywallPitchPane(
                    sections = config.sections.filter { it in pitchSections },
                    config = config,
                    headerCloseInset = PaywallHeaderInset.resolve(config.dismiss).dp,
                    loc = ::loc,
                    toggleStates = toggleStates,
                    onDismiss = { triggerDismiss() },
                    onRestore = onRestore,
                    selectedPlanId = selectedPlanId,
                    onPromoCodeSubmit = onPromoCodeSubmit,
                    promoCode = promoCode,
                    promoState = promoState,
                    onPromoCodeChange = { promoCode = it },
                    onPromoStateChange = { promoState = it },
                )
            },
        ) { paywallSplit ->
        // Content in a Column with scrollable area + sticky footer
        Column(
            modifier = Modifier
                .fillMaxSize()
                // Split: the trailing pane starts below the close control, which sits over its top
                // corner, so the first plan's badge is never under the ✕ (the pitch pane's header
                // already reserves it). The control sits below the status bar, and draws its 48dp
                // minimum touch target, so both are counted, plus an 8dp gap.
                // Read at layout (`statusBarTopPadding`), so the first frame is already below the bar.
                .padding(
                    if (paywallSplit && PaywallHeaderInset.closeControlBottom(config.dismiss) > 0) {
                        statusBarTopPadding(PaywallHeaderInset.closeControlBottom(config.dismiss).dp + 8.dp)
                    } else if (fullscreenPresentation && !(heroBleedsTop && !paywallSplit)) {
                        // Full screen, the content starts BELOW the status bar, as iOS's safe area
                        // does. The window is edge to edge so the BACKGROUND paints under the bar; the
                        // sections did too, so a hero image or a header drew under the clock.
                        // unless the first section is a `bleed_top` hero, which reaches up under it.
                        statusBarTopPadding(0.dp)
                    } else PaddingValues(0.dp),
                )
                // The viewport the pinned-zone cap is measured against. It has to be
                // measured in THIS scope: the state the cap reads lives here, and the root Box
                // further down the file is a different composable that cannot see it.
                .onSizeChanged { viewportHeightPx = it.height },
        ) {
            // Convert eager `Column.verticalScroll` to
            // `LazyColumn` with stable keys so the recompose-window only
            // touches sections that scrolled into view + plan/feature
            // sub-lists don't fully reconstruct when a single section
            // re-emits. iOS uses `ScrollView { LazyVStack }` for the same
            // reason (PaywallRenderer.swift:38-67).
            val staggerDelay = config.animation?.section_stagger_delay_ms ?: 0
            // Filter `sticky_footer`
            // (rendered separately below) so it doesn't render twice.
            // Mirrors iOS PaywallRenderer.swift:38-67,119 partition.
            //
            // `legal` sections that
            // appear AFTER the cta in the sections array are pinned beneath
            // the CTA inside the safeAreaInset.bottom, NOT scrolled away with
            // body content. Mirrors iOS PaywallRenderer.swift:54-67 + 213-222
            // `pinnedFooterLegalSections` partition. Authors who want a
            // permanently-visible ToS/Privacy footer place a `legal` section
            // after their `cta` section.
            val ctaIndex = config.sections.indexOfFirst { it.type == "cta" }
            val pinnedLegalSections: List<PaywallSection> = if (ctaIndex >= 0) {
                config.sections
                    .drop(ctaIndex + 1)
                    .filter { it.type == "legal" }
            } else emptyList()
            // Use referential identity for the pin-out check — section.id is
            // nullable so id-based filtering would mis-partition unidentified
            // legal sections.
            val pinnedLegalSet: Set<PaywallSection> = pinnedLegalSections.toSet()
            // Exclude the CTA section from the scroll body so it
            // can be PINNED to the bottom zone (iOS safeAreaInset(.bottom),
            // PaywallRenderer.swift:141-230) instead of floating mid-screen.
            /*
             * 🔴 A PAYWALL WITH A TOP-LEVEL `cta` AND NO `cta` SECTION HAD NO BUY BUTTON.
             *
             * iOS has carried a fallback for this since the renderer was written —
             * `PaywallRenderer.swift`'s `} else if let cta = config.cta {` draws a pinned button
             * from the document-root `cta` when the layout holds no `cta` section. Android looked
             * for the SECTION and stopped, so those paywalls rendered every other section and
             * then simply ended: the plans were selectable and nothing could buy them.
             *
             * Measured on dev: 5 of 42 ACTIVE paywalls are authored that way, and one of them is
             * what a device walk opened. It is the surface that takes the money, so this is the
             * worst shape the divergence Rule 8 exists for can take.
             *
             * A SYNTHESISED SECTION, not a second button. The `"cta"` arm of `PaywallSectionView`
             * already resolves the label, colours and radius from `config.cta` when the section's
             * own data is silent, so handing it an empty `cta` section reuses the renderer the
             * authored path uses rather than re-implementing it beside it — a copy could only
             * drift, and would drift on the one screen nobody can afford to have drift.
             */
            val ctaSection = when {
                ctaIndex >= 0 -> config.sections[ctaIndex]
                config.cta != null && stickyFooterSection == null ->
                    // `cta_text` carries iOS's own default for this path — its root fallback reads
                    // `cta.text ?? "Continue"` while the SECTION path defaults to "Subscribe", and
                    // the two would otherwise disagree on a root cta authored with no text. It
                    // sits BELOW `config.cta.text` in the arm's resolution chain, so an authored
                    // label still wins.
                    PaywallSection(
                        type = "cta",
                        id = "__root_cta__",
                        data = PaywallSectionData(cta_text = "Continue"),
                    )
                else -> null
            }

            /*
             * ANY section can be pinned to the bottom zone, not only the CTA.
             *
             * > Owner, 2026-10-16: "don't you think this whole section should be tied to low zone
             * > not to top to look better in therms of UI/UX?" — about the plan tiles.
             *
             * Before this, the plans scrolled while the button that buys them stayed put, so a
             * generated paywall left a gap where they had been and pushed the choice off screen
             * on a short device. A section authored `zone: "bottom"` now joins the pinned group,
             * in the order it was authored, ABOVE the CTA — which is the reading order a user
             * expects: choose, then confirm.
             *
             * 🔴 CAPPED, because pinning everything is the same bug the other way round. A pinned
             * group taller than PINNED_ZONE_MAX_FRACTION of the screen would leave a sliver to
             * scroll in, so past that only the CTA (and the legal beneath it) stay pinned and the
             * rest goes back to the body. The CTA is never unpinned: reaching it is the whole
             * point of the zone.
             */

            /*
             * The cap this comment has been describing. `PINNED_ZONE_MAX_FRACTION` was named
             * here and existed in no file; `PaywallBottomZone` is it, measured rather than guessed.
             *
             * 🔴 LATCHED, because the decision feeds back into what it measures. Unpinning shrinks
             * the pinned group below the threshold, which would re-pin it, which would exceed the
             * threshold again — a paywall oscillating once per frame. The first full measurement
             * decides, and the decision holds for this presentation.
             */
            val nextBottomZoneLevel = PaywallBottomZone.nextLevel(
                bottomZoneLevel, pinnedHeightPx.toDouble(), viewportHeightPx.toDouble(),
            )
            if (nextBottomZoneLevel != bottomZoneLevel) bottomZoneLevel = nextBottomZoneLevel
            // What is no longer pinned goes back to the body, in its authored position.
            val bottomZoneSections = PaywallBottomZone.pinnedIndices(
                config.sections.map { it.type }, config.sections.map { it.zone }, bottomZoneLevel,
            ).map { config.sections[it] }
            val scrollableSections = config.sections.filter {
                it.type != "sticky_footer" && it.type != "cta" && it !in pinnedLegalSet &&
                    it !in bottomZoneSections &&
                    // Split: the pitch is drawn in the leading pane instead.
                    !(paywallSplit && it in pitchSections)
            }

            /*
             * The dismiss control's footprint, computed ONCE and handed to the header.
             *
             * The SAME resolution the overlay uses (`dismissType`, PaywallActivity.kt:1220) and the
             * same gate (`neverDismissable`, :685), so the inset and the control can never disagree
             * about whether there is a button up there. A delayed reveal reserves from the START,
             * or the title reflows the moment the button appears. `text_link` sits at the bottom
             * and `swipe_down` is a capsule at the top CENTRE, so neither steals width from a
             * centred title.
             *
             * The arithmetic matches the control: `.padding(16.dp).size((glyphSize * 2).dp)`.
             */
            // Through `PaywallHeaderInset`, the one function the shared fixture drives on
            // both platforms. It was inline on each side and pinned by a source gate, which cannot
            // tell you the two agree: they did not, because iOS reserved space for a `swipe`
            // dismiss and this side did not.
            val headerCloseInset = PaywallHeaderInset.resolve(config.dismiss).dp
            // collapse_on_scroll wiring.
            // Mirrors iOS PaywallScrollOffsetPrefKey-driven collapse: as user
            // scrolls, sections marked collapse_on_scroll==true fade their
            // alpha + slightly translate up. We hoist a LazyListState here
            // and derive a SINGLE global scroll offset that all marked
            // sections share — see globalCollapseRatio below.
            val lazyListState = androidx.compose.foundation.lazy.rememberLazyListState()
            // 1 HIGH-1 — collapse_on_scroll
            // is GLOBAL on iOS, not per-section. iOS PaywallRenderer.swift:
            // 120-128 derives `collapseProgress = min(max(scrollOffset/50, 0), 1)`
            // from a single page-level PaywallScrollOffsetPrefKey, then ALL
            // sections marked collapse_on_scroll==true fade together as soon
            // as the user scrolls past 50px. Per-section logic (each section
            // waiting until it's the first visible item before fading) breaks
            // multi-section collapse layouts: a `collapse_on_scroll` banner
            // at index 0 + a `collapse_on_scroll` testimonial at index 5
            // would fade independently on Android instead of together.
            //
            // Approximation: any scroll past the first item (i.e.
            // firstVisibleItemIndex > 0) means user has progressed past 50px.
            // Otherwise use the offset within the first item. Same 50px
            // hard-collapse distance as iOS.
            val globalCollapseRatio by androidx.compose.runtime.remember {
                androidx.compose.runtime.derivedStateOf {
                    val first = lazyListState.firstVisibleItemIndex
                    val offset = lazyListState.firstVisibleItemScrollOffset
                    val pxScrolled: Float =
                        if (first > 0) Float.POSITIVE_INFINITY
                        else offset.toFloat()
                    (pxScrolled / 50f).coerceIn(0f, 1f)
                }
            }
            // The page colour the body fades into above the pinned group (null for an image or a gradient page).
            // An authored panel behind the pinned group (`pinned_panel_color` on the cta section); it replaces the fade.
            val pinnedPanel = PaywallPurchaseElements.pinnedPanel(ctaSection?.data)
            // an authored fade into the pinned group (its colour behind the group, a fade above it).
            val pinnedFade = PaywallPurchaseElements.pinnedFade(ctaSection?.data, ctaSection?.looks)
            val bodyFadeColor = if (pinnedPanel != null || pinnedFade != null) null
                else config.pageBackgroundHex()?.let { runCatching { parseHexColor(it) }.getOrNull() }
            // `pinned_overlays_body`: the body runs on under the pinned group instead of ending at its top edge (the
            // default here, on iOS and in the console). The list is laid out the group's height taller, down under it,
            // with that much room after its last row so the row can still scroll clear; the group (drawn after it) sits
            // on top, on its backdrop (`pinnedOverlayBackdrop`).
            val overlaysBody = PaywallPurchaseElements.pinnedOverlaysBody(ctaSection?.looks)
            val overlayBackdrop = PaywallPurchaseElements.pinnedOverlayBackdrop(ctaSection?.data, ctaSection?.looks, config.pageBackgroundHex())
            // `pinnedHeightPx` is measured inside the group's own padding: the footer gap and an authored panel's top inset
            // are part of the group too.
            val underPinnedPx = if (overlaysBody && pinnedHeightPx > 0) pinnedHeightPx + with(androidx.compose.ui.platform.LocalDensity.current) {
                ((config.layout.footer_padding ?: 8f) + (if (pinnedPanel != null) PaywallPurchaseElements.pinnedPanelTopInset(ctaSection?.data) else 0f)).dp.roundToPx()
            } else 0
            val underPinnedDp = with(androidx.compose.ui.platform.LocalDensity.current) { underPinnedPx.toDp() }
            // How much body (dp) is still below the visible area, for the overflow scroll cue (`PaywallScrollCue`).
            val cueDensity = androidx.compose.ui.platform.LocalDensity.current
            val showsScrollCue by remember {
                derivedStateOf {
                    val info = lazyListState.layoutInfo
                    val last = info.visibleItemsInfo.lastOrNull()
                    val remainingPx = when {
                        last == null -> 0f
                        last.index < info.totalItemsCount - 1 -> Float.POSITIVE_INFINITY
                        else -> (last.offset + last.size - info.viewportEndOffset).toFloat()
                    }
                    PaywallScrollCue.enabled(config.layout.scroll_cue) && PaywallScrollCue.visible((remainingPx / cueDensity.density).toDouble())
                }
            }
            Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    // `pinned_overlays_body`: laid out down under the pinned group (the box keeps its own height).
                    .then(if (underPinnedPx > 0) Modifier.layout { measurable, constraints ->
                        val h = if (constraints.hasBoundedHeight) constraints.maxHeight + underPinnedPx else constraints.maxHeight
                        val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                        layout(placeable.width, constraints.maxHeight) { placeable.placeRelative(0, 0) }
                    }.testTag(PaywallPurchaseElements.TAG_BODY_UNDER_PINNED) else Modifier)
                    .fillMaxSize()
                    // a `bleed_top` hero first takes the top padding (the list clips above its own top).
                    .padding(
                        start = (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp, end = (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp,
                        bottom = if (overlaysBody) 0.dp else (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp,
                        top = if (heroBleedsTop && !paywallSplit) 0.dp else (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp,
                    ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    bottom = if (overlaysBody) underPinnedDp + (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp else 0.dp,
                ),
            ) {
                // the close control floats over the top corner; when the first section does not own the top
                // (a plan card first, on a sheet), the body starts below the control instead of under it.
                // A nav-row title owns the top row whatever the first section is: the body starts below it too.
                val hasNavTitle = PaywallVariantLooks.navTitle(config.dismiss?.nav_title) != null
                if (!paywallSplit && (hasNavTitle || PaywallHeaderInset.reservesTopForFirstSection(config.dismiss, scrollableSections.firstOrNull()?.type))) {
                    item(key = "close_reserve") {
                        // full screen, the body column already starts below the status bar (see its top padding)
                        val bodyBelowStatusBar = fullscreenPresentation && !(heroBleedsTop && !paywallSplit)
                        // The status bar is added at layout, not read here in composition: `bodyCloseReserve`
                        // with no status inset, then the bar's height when the body is not already below it.
                        // a nav-row title: the row of the controls, whether or not a close is drawn in it
                        val reserve = (if (hasNavTitle) PaywallVariantLooks.navTitleReserve(config.dismiss, (config.layout.padding ?: PAYWALL_PAGE_PADDING).toDouble())
                            else PaywallHeaderInset.closeControlBottom(config.dismiss) + 8 - (config.layout.padding ?: PAYWALL_PAGE_PADDING).toDouble()).dp
                        val reserveInset = if (bodyBelowStatusBar) WindowInsets(0) else WindowInsets.statusBars
                        Spacer(Modifier.heightWithTopInset(reserve, reserveInset).testTag(PAYWALL_CLOSE_RESERVE_TAG))
                    }
                }
                itemsIndexed(
                    items = scrollableSections,
                    key = { idx, section -> "${section.type}_${section.id ?: idx}" },
                ) { index, section ->
                    val collapseRatio = if (section.collapse_on_scroll == true) globalCollapseRatio else 0f
                    val collapseAlpha = 1f - collapseRatio
                    val collapseHeight = if (collapseRatio >= 1f) 0.dp else androidx.compose.ui.unit.Dp.Unspecified
                    // A text section right under another is lowered so its text never draws on the text above (iOS / console same).
                    val outerLift = PaywallHeaderInset.outerLift(section, scrollableSections.getOrNull(index - 1), (config.layout.spacing ?: 16f).toDouble())
                    if (outerLift > 0.0) Spacer(modifier = Modifier.height(outerLift.dp))
                    // The console's box around the section (and its authored margin); sections stack edge to edge.
                    val sectionPlaced = PaywallSectionBox.androidPlaced(section, config.layout.spacing?.toDouble(), heroTop = heroBleedsTop && !paywallSplit && index == 0, drawsNothing = PaywallPurchaseElements.planBoundEmpty(section, config, selectedPlanId))
                    val sectionBox = sectionPlaced.wrapper
                    Box(
                        modifier = Modifier
                            .then(if (collapseHeight == 0.dp) Modifier.height(0.dp) else Modifier)
                            .padding(top = sectionBox.top.dp, bottom = sectionBox.bottom.dp)
                            .alpha(collapseAlpha)
                            .sectionStagger(
                                config.animation?.section_stagger,
                                delayMs = staggerDelay * index,
                            )
                    ) {
                        PaywallSectionView(
                            section = sectionPlaced.section,
                            config = config,
                            // Only the first body section sits beside the close control (iOS the same).
                            headerCloseInset = if (index == 0) headerCloseInset else 0.dp,
                            // Lowered under another header so the two titles never draw on each other.
                            headerTopInset = PaywallHeaderInset.stackedTopInset(section, scrollableSections.getOrNull(index - 1), (config.layout.spacing ?: 16f).toDouble()).dp,
                            // Insets, so the hero reads the status bar's at layout like the padding above.
                            imageTopOutdent = if (heroBleedsTop && !paywallSplit && index == 0 && section.data?.image_look?.bleed_top == true) WindowInsets(
                                top = PaywallImageTopBleed.resolve(true, isFirstBodySection = true, layoutPadding = pagePaddingOf(config), statusInset = 0.0).dp,
                            ).let { if (fullscreenPresentation) it.add(WindowInsets.statusBars) else it } else null,
                            selectedPlanId = selectedPlanId,
                            isPurchasing = isPurchasing,
                            onPlanSelect = { planId ->
                                selectedPlanId = planId
                                // The user CHOSE this plan (see the sibling sites).
                                onAction(PaywallAction.PLAN_CHANGED)
                                // Haptic on plan select
                                HapticEngine.triggerIfEnabled(
                                    currentView,
                                    config.haptic?.triggers?.on_plan_select,
                                    config.haptic,
                                )
                            },
                            onCTATap = { purchaseSelectedPlan() },
                            onRestore = onRestore,
                            // Lets an authored button leave the paywall.
                            onDismiss = { triggerDismiss() },
                            loc = ::loc,
                            toggleStates = toggleStates,
                            onPromoCodeSubmit = onPromoCodeSubmit,
                            promoCode = promoCode,
                            promoState = promoState,
                            onPromoCodeChange = { promoCode = it },
                            onPromoStateChange = { promoState = it },
                        )
                    }
                    // No gap between sections; the box below is drawn by the wrapper above.
                }
            }

            // A short fade into the page colour while the body continues below the pinned group, so the
            // row that runs under it reads as "more below" rather than as a row cut in half. iOS draws
            // the same fade on top of its pinned group.
            // The overflow scroll cue: drawn only while the body continues below (`PaywallScrollCue`), with a small
            // chevron, so a paywall whose author content outgrows one screen says so instead of looking finished.
            androidx.compose.animation.AnimatedVisibility(
                visible = showsScrollCue,
                enter = androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PaywallScrollCue.BAND_HEIGHT.dp)
                        // Fade, then solid page colour under the chevron (`PaywallScrollCue.SOLID_HEIGHT`): the
                        // chevron drew straight onto a half-faded body line cut by the pinned group.
                        .then(
                            if (bodyFadeColor != null) Modifier.background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to bodyFadeColor.copy(alpha = 0f),
                                    (PaywallScrollCue.FADE_HEIGHT / PaywallScrollCue.BAND_HEIGHT) to bodyFadeColor,
                                    1f to bodyFadeColor,
                                ),
                            ) else Modifier,
                        )
                        .testTag("paywall-scroll-cue"),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = PaywallScrollCue.INK_ALPHA),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            }

            // Footer padding — mirror iOS `.padding(.bottom, footer_padding ?? 8)`
            // on the pinned bottom inset (PaywallRenderer.swift:245). Wrap the pinned
            // CTA + legal + sticky-footer group so the configured gap sits below the
            // whole group, composing with each block's own navigationBarsPadding and
            // without touching the weighted scroll body above.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // An authored panel: opaque, rounded at the top, under the footer gap and the navigation bar too
                    // (iOS the same). The group starts a little below its top edge.
                    .then(
                        pinnedPanel?.let { (hex, radius) ->
                            Modifier
                                .background(parseHexColor(hex), RoundedCornerShape(topStart = radius.dp, topEnd = radius.dp))
                                .padding(top = PaywallPurchaseElements.pinnedPanelTopInset(ctaSection?.data).dp)
                        } ?: (if (overlaysBody && pinnedFade == null) overlayBackdrop?.let { hex ->
                            // the body runs on under the group: the group on the page's solid colour, as iOS draws it.
                            Modifier.background(parseHexColor(hex))
                        } else null) ?: pinnedFade?.let { (hex, h) ->
                            val c = parseHexColor(hex)
                            Modifier
                                .testTag(PaywallPurchaseElements.TAG_PINNED_FADE)
                                // Drawn behind the group and ABOVE it (outside its bounds, over the body's last rows).
                                .drawBehind {
                                    val fadePx = h.dp.toPx()
                                    drawRect(
                                        brush = Brush.verticalGradient(listOf(c.copy(alpha = 0f), c), startY = -fadePx, endY = 0f),
                                        topLeft = Offset(0f, -fadePx),
                                        size = androidx.compose.ui.geometry.Size(size.width, fadePx),
                                    )
                                }
                                .background(c)
                        } ?: Modifier,
                    )
                    .padding(bottom = (config.layout.footer_padding ?: 8f).dp)
                    // The pinned group's own height, which is what the cap is measured on.
                    .onSizeChanged { pinnedHeightPx = it.height },
            ) {
            // CTA pinned to the bottom zone: below the scroll
            // body (weight(1f)), above the pinned legal + sticky footer. Same
            // horizontal inset as the scrolled content. Mirrors iOS
            // safeAreaInset(.bottom) ordering (PaywallRenderer.swift:141-230).
            // The authored bottom-zone sections, above the CTA, in authored order.
            bottomZoneSections.forEachIndexed { n, pinned ->
                val pinnedLift = PaywallHeaderInset.outerLift(pinned, bottomZoneSections.getOrNull(n - 1), (config.layout.spacing ?: 16f).toDouble())
                val pinnedPlaced = PaywallSectionBox.androidPlaced(pinned, config.layout.spacing?.toDouble(), heroTop = false, drawsNothing = PaywallPurchaseElements.planBoundEmpty(pinned, config, selectedPlanId))
                val pinnedBox = pinnedPlaced.wrapper
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp).padding(top = pinnedLift.dp)
                    .padding(top = pinnedBox.top.dp, bottom = pinnedBox.bottom.dp)) {
                    PaywallSectionView(
                        section = pinnedPlaced.section,
                        config = config,
                        headerTopInset = PaywallHeaderInset.stackedTopInset(pinned, bottomZoneSections.getOrNull(n - 1), (config.layout.spacing ?: 16f).toDouble()).dp,
                        selectedPlanId = selectedPlanId,
                        isPurchasing = isPurchasing,
                        onPlanSelect = { planId ->
                            selectedPlanId = planId
                            // The user CHOSE this plan. Only a tap reaches here; the
                            // default selection is seeded directly, so it is not reported as a
                            // change the user made.
                            onAction(PaywallAction.PLAN_CHANGED)
                            HapticEngine.triggerIfEnabled(currentView, config.haptic?.triggers?.on_plan_select, config.haptic)
                        },
                        // A `product_as_cta` plan buys on the tap wherever its section sits.
                        onCTATap = { purchaseSelectedPlan() },
                        // A Restore link in a legal row pinned ABOVE the CTA is drawn here, not by the pinned-legal loop.
                        onRestore = onRestore,
                        onDismiss = { triggerDismiss() },
                        loc = ::loc,
                        toggleStates = toggleStates,
                        onPromoCodeSubmit = onPromoCodeSubmit,
                        promoCode = promoCode,
                        promoState = promoState,
                        onPromoCodeChange = { promoCode = it },
                        onPromoStateChange = { promoState = it },
                    )
                }
            }
            // The `text_link` dismiss ("No thanks") sits INSIDE the CTA section's box, 8 under the button, as the console draws
            // it (a 14 / 20 line); it was a 48 dp row below the section's box, ~45 dp further down.
            val textLinkDismissCd = stringResource(R.string.appdna_a11y_paywall_dismiss)
            val textLinkDismiss: @Composable (Boolean) -> Unit = { inCtaBox ->
                val ink = PaywallPurchaseElements.textLinkDismissInk(config.dismiss?.color, ctaSection?.data).let { (kind, hex) ->
                    when (kind) {
                        "authored" -> StyleEngine.parseColor(hex!!)
                        "panel" -> PaywallTextDefaults.readable(hex).copy(alpha = 0.6f)
                        else -> PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = 0.6f)
                    }
                }
                val label = loc("dismiss.text", PaywallPurchaseElements.textLinkDismissText(config.dismiss?.text))
                // the authored weight (a bold "NO THANKS"); unset normal, as before.
                val weight = FontWeight(PaywallPurchaseElements.fontWeightValue(config.dismiss?.font_weight, PaywallPurchaseElements.TEXT_LINK_DISMISS_WEIGHT))
                if (inCtaBox) {
                    // 8 under the button, a 14 / 20 line, as the console's `<p class="text-sm" style="margin-top: 8">`.
                    // The touch target still reaches 48 dp: Compose hit-tests a small clickable at the minimum touch size.
                    Text(
                        text = label, color = ink, fontSize = 14.sp, fontWeight = weight,
                        textAlign = TextAlign.Center,
                        style = TextStyle(lineHeight = PaywallPurchaseElements.TEXT_LINK_DISMISS_LINE.sp,
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                androidx.compose.ui.text.style.LineHeightStyle.Trim.None)),
                        modifier = Modifier
                            .padding(top = PaywallPurchaseElements.TEXT_LINK_DISMISS_GAP.dp)
                            .fillMaxWidth()
                            .testTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS)
                            .semantics { contentDescription = textLinkDismissCd; role = Role.Button }
                            .clickable { triggerDismiss() },
                    )
                } else {
                    TextButton(
                        onClick = { triggerDismiss() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(PaywallPurchaseElements.TAG_TEXT_LINK_DISMISS)
                            .semantics { contentDescription = textLinkDismissCd },
                    ) { Text(text = label, color = ink, fontSize = 14.sp, fontWeight = weight) }
                }
            }
            val textLinkInCta = ctaSection != null && showDismiss &&
                PaywallPurchaseElements.drawsTextLinkDismiss(config.dismiss?.style ?: config.dismiss?.type, config)
            ctaSection?.let { cta ->
                // The CTA's own box (16 / 16 unless a container replaces it), as the console's pinned group draws it.
                val ctaPlaced = PaywallSectionBox.androidPlaced(cta, config.layout.spacing?.toDouble(), heroTop = false, drawsNothing = PaywallPurchaseElements.planBoundEmpty(cta, config, selectedPlanId))
                val ctaBox = ctaPlaced.wrapper
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp)
                    .padding(top = ctaBox.top.dp, bottom = ctaBox.bottom.dp)) {
                    PaywallSectionView(
                        section = ctaPlaced.section,
                        config = config,
                        selectedPlanId = selectedPlanId,
                        isPurchasing = isPurchasing,
                        onPlanSelect = { planId ->
                            selectedPlanId = planId
                            // The user CHOSE this plan. Only a tap reaches here; the
                            // default selection is seeded directly, so it is not reported as a
                            // change the user made.
                            onAction(PaywallAction.PLAN_CHANGED)
                            HapticEngine.triggerIfEnabled(currentView, config.haptic?.triggers?.on_plan_select, config.haptic)
                        },
                        onCTATap = { purchaseSelectedPlan() },
                        onRestore = onRestore,
                        // Lets an authored button leave the paywall.
                        onDismiss = { triggerDismiss() },
                        loc = ::loc,
                        toggleStates = toggleStates,
                        onPromoCodeSubmit = onPromoCodeSubmit,
                        promoCode = promoCode,
                        promoState = promoState,
                        onPromoCodeChange = { promoCode = it },
                        onPromoStateChange = { promoState = it },
                        // inside the section's container, before the footer row, as the console draws it
                        ctaTextLink = if (textLinkInCta) ({ textLinkDismiss(true) }) else null,
                    )
                }
            }

            // Pinned legal sections
            // render between the scroll body and the sticky footer (or above
            // the system inset when no sticky footer). Mirrors iOS
            // PaywallRenderer.swift:213-222 safeAreaInset.bottom layer where
            // legals authored AFTER the cta stay permanently visible.
            if (pinnedLegalSections.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = (config.layout.padding ?: PAYWALL_PAGE_PADDING).dp)
                        // The pinned legal (Terms & Conditions) is the BOTTOM-most
                        // element; without the nav-bar inset it rendered under the gesture bar
                        // and was clipped/invisible (iOS shows it under Restore). Clear the bar.
                        .navigationBarsPadding(),
                ) {
                    for (section in pinnedLegalSections) {
                        // A pinned legal keeps its console box (8 / 8), edge to edge with the CTA above.
                        val legalPlaced = PaywallSectionBox.androidPlaced(section, config.layout.spacing?.toDouble(), heroTop = false, drawsNothing = PaywallPurchaseElements.planBoundEmpty(section, config, selectedPlanId))
                        val legalBox = legalPlaced.wrapper
                        Box(Modifier.padding(top = legalBox.top.dp, bottom = legalBox.bottom.dp)) {
                        PaywallSectionView(
                            section = legalPlaced.section,
                            config = config,
                            headerCloseInset = headerCloseInset,
                            selectedPlanId = selectedPlanId,
                            isPurchasing = isPurchasing,
                            onPlanSelect = {},
                            onCTATap = {},
                            onRestore = onRestore,
                            // Lets an authored button leave the paywall.
                            onDismiss = { triggerDismiss() },
                            loc = ::loc,
                            toggleStates = toggleStates,
                            onPromoCodeSubmit = onPromoCodeSubmit,
                            promoCode = promoCode,
                            promoState = promoState,
                            onPromoCodeChange = { promoCode = it },
                            onPromoStateChange = { promoState = it },
                        )
                        }
                    }
                }
            }

            // Sticky footer pinned to bottom
            if (stickyFooterSection != null) {
                PaywallStickyFooter(
                    section = stickyFooterSection,
                    isPurchasing = isPurchasing,
                    // Round-MZ — selected plan's per-plan cta_text overrides the footer label.
                    selectedPlanCtaText = effectivePlans().firstOrNull { it.id == selectedPlanId }?.cta_text?.takeIf { it.isNotBlank() },
                    config = config,
                    selectedPlanId = selectedPlanId,
                    onCTATap = { purchaseSelectedPlan() },
                    onRestore = onRestore,
                    loc = ::loc,
                )
            }
            // Without a CTA section the `text_link` dismiss stays the LAST row of the pinned group; a CTA section that already
            // offers a dismiss button gets no second one (iOS + the console draw the same).
            if (!textLinkInCta && showDismiss && PaywallPurchaseElements.drawsTextLinkDismiss(config.dismiss?.style ?: config.dismiss?.type, config)) {
                textLinkDismiss(false)
            }
            } // end pinned bottom group (footer_padding wrapper)
        }
        } // end SurfacePanes main pane
        } // end SurfaceMeasure

        // Confetti overlay
        if (showConfetti && config.particle_effect != null) {
            ConfettiOverlay(
                effect = config.particle_effect,
                trigger = showConfetti,
            )
        }

        // Post-purchase success overlay (confetti + lottie).
        // Mirrors iOS `PaywallRenderer.swift:346` `.paywallPurchaseSuccess`
        // notification observer. Confetti uses an ad-hoc ParticleEffect when
        // the paywall has no `particle_effect` config of its own. Lottie URL
        // renders via the shared LottieBlockView.
        postPurchaseOverlay?.let { overlay ->
            // Only render confetti if the
            // paywall config has `particle_effect` set, matching iOS
            // PaywallRenderer.swift:235-237 `if let effect = config
            // .particle_effect`. Was fabricating an ad-hoc ParticleEffect
            // when none was configured — paywall with NO particle_effect
            // celebrated on Android but stayed silent on iOS.
            if (overlay.confetti && config.particle_effect != null) {
                ConfettiOverlay(
                    effect = config.particle_effect,
                    trigger = true,
                )
            }
            if (!overlay.lottieUrl.isNullOrEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f)),
                    contentAlignment = Alignment.Center,
                ) {
                    LottieBlockView(
                        block = LottieBlock(
                            lottie_url = overlay.lottieUrl,
                            loop = false,
                            autoplay = true,
                        ),
                    )
                    if (!overlay.message.isNullOrEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize().padding(bottom = 80.dp),
                        ) {
                            Text(
                                text = overlay.message,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                    }
                }
            } else if (!overlay.message.isNullOrEmpty()) {
                val isFailure = overlay.action == "retry" || overlay.action == "show_error"
                if (isFailure) {
                    /*
                     * 🔴 STOP CELEBRATING on a failure. The CTA tap starts the particle effect
                     * (`if (config.particle_effect != null) showConfetti = true`, with no trigger check
                     * at all) and nothing ever set it back, so a user who cancelled or was declined
                     * watched a congratulatory animation run on top of a payment-failed message,
                     * indefinitely. iOS clears it in its `onFailure` observer for the same reason.
                     *
                     * This removes the user-visible half. Moving the trigger to the success path proper
                     * is the other half.
                     */
                    showConfetti = false
                    /*
                     * The bottom banner iOS draws, not a centred card over a scrim. With no
                     * scrim there is nothing covering the plan rows or the CTA, so the old trap (a
                     * failure authored `allow_dismiss: false` behind a full-screen scrim) cannot recur:
                     * the banner is always tap-to-dismiss and everything else stays reachable.
                     */
                    PurchaseFailureBanner(
                        message = overlay.message,
                        retryText = if (overlay.action == "retry") overlay.retryText ?: "Try Again" else null,
                        pinnedZoneHeight = with(androidx.compose.ui.platform.LocalDensity.current) { pinnedHeightPx.toDp() } +
                            (config.layout.footer_padding ?: 8f).dp,
                        // Retrying is tapping the CTA again: the same purchase path, in-progress
                        // state and metadata (iOS: `showErrorBanner = false; handleCTATap()`).
                        onRetry = {
                            postPurchaseOverlay = null
                            purchaseSelectedPlan()
                        },
                        onDismiss = { postPurchaseOverlay = null },
                    )
                } else {
                    // Message-only SUCCESS overlay (no lottie configured) — a centred card atop the
                    // paywall. `allow_dismiss: false` keeps its meaning here: hold the celebration
                    // until the success action routes.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f))
                            .let { mod ->
                                if (overlay.allowDismiss) mod.clickable { postPurchaseOverlay = null } else mod
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF2E9E51)),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = overlay.message,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }

        // The Back button, rendered INDEPENDENTLY of the close control.
        //
        // The first pass made "back" a dismiss STYLE, so a paywall could have a chevron or an X but
        // never both, and they shared one position/colour/size. They are two buttons. iOS parity:
        // PaywallRenderer.swift `backAffordance`.
        config.dismiss?.back?.let { back ->
            if (back.enabled == true && showBack) {
                // TalkBack announces "Back", not "Close": this control is not the close.
                val backCd = stringResource(R.string.appdna_a11y_back)
                val backSize = back.size ?: 16f
                // The chevron is drawn on the PAGE.
                val backColor = back.color?.let { parseHexColor(it) }
                    ?: PaywallTextDefaults.readable(config.pageBackgroundHex())
                val backOnLeft = (back.position ?: "top_left") == "top_left"
                val backGeometry = PaywallCloseGeometry.of(back)
                val backGlyph: @Composable () -> Unit = {
                    Text(
                        // ‹ chevron or ← arrow — the glyph is the only visual difference.
                        text = if ((back.style ?: "chevron") == "arrow") "\u2190" else "\u2039",
                        color = backColor,
                        fontSize = backSize.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (backGeometry.authored && (back.style ?: "chevron") == "text_link") {
                    // The words start exactly at the authored distances; the tap area reaches 8dp past them.
                    Text(
                        text = loc("back.text", back.text ?: "Back"),
                        color = backColor,
                        fontSize = backSize.sp,
                        modifier = Modifier
                            .align(if (backOnLeft) Alignment.TopStart else Alignment.TopEnd)
                            .statusBarsPadding()
                            .absoluteOffset(
                                x = (if (backOnLeft) backGeometry.side - 8 else 8 - backGeometry.side).dp,
                                y = (backGeometry.top - 8).dp,
                            )
                            .clickable(role = androidx.compose.ui.semantics.Role.Button) { triggerDismiss(DismissReason.BACK) }
                            .padding(8.dp),
                    )
                } else if (backGeometry.authored) {
                    PaywallPlacedControl(backGeometry, backOnLeft, backCd, { triggerDismiss(DismissReason.BACK) }) {
                        PaywallTopControlCircle(sizeDp = backGeometry.box.toFloat(), content = backGlyph)
                    }
                } else if ((back.style ?: "chevron") == "text_link") {
                    TextButton(
                        onClick = { triggerDismiss(DismissReason.BACK) },
                        modifier = Modifier
                            .align(if (backOnLeft) Alignment.TopStart else Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp),
                    ) {
                        // The text link is announced by its visible text ("Back" by default): a custom "Not now" is
                        // read as "Not now", so the spoken name matches the label on screen.
                        Text(
                            text = loc("back.text", back.text ?: "Back"),
                            color = backColor,
                            fontSize = backSize.sp,
                        )
                    }
                } else {
                    IconButton(
                        onClick = { triggerDismiss(DismissReason.BACK) },
                        modifier = Modifier
                            .align(if (backOnLeft) Alignment.TopStart else Alignment.TopEnd)
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size((backSize * 2).dp)
                            .semantics { contentDescription = backCd },
                    ) {
                        // The circle is drawn INSIDE the button at 2 × glyph, as iOS draws it; the
                        // button's own 48dp minimum touch target stays around it, invisible.
                        PaywallTopControlCircle(sizeDp = backSize * 2, content = backGlyph)
                    }
                }
            }
        }

        // Restore as a small text link in the top corner (`restore_position: top_right`), beside a top-right close.
        config.sections.firstOrNull { it.type == "cta" }?.data?.let { ctaData ->
            if (PaywallPurchaseElements.restorePlacement(ctaData) == "top_right" && ctaData.show_restore == true) {
                val dismissType = config.dismiss?.style ?: config.dismiss?.type ?: "x_button"
                val close = PaywallCloseGeometry.of(config.dismiss)
                val closeOnRight = showDismiss && (dismissType == "x_button" || dismissType == "back_button") &&
                    (config.dismiss?.position ?: "top_right") != "top_left"
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = close.top.dp, end = PaywallPurchaseElements.topRestoreTrailingInset(closeOnRight, close).dp)
                        .height(close.box.dp)
                        .testTag(PaywallPurchaseElements.TAG_RESTORE_TOP)
                        .clickable { if (ctaData.restore_action == "dismiss") triggerDismiss() else onRestore() },
                ) {
                    Text(
                        text = loc("cta.restore_text", ctaData.restore_text ?: "Restore"),
                        color = ctaData.restore_text_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                            ?: PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = 0.6f),
                        fontSize = (ctaData.restore_font_size ?: 15f).sp,
                    )
                }
            }
        }

        // A title centred in the row of the back / close controls (`dismiss.nav_title`): on their row (the close's
        // [PaywallCloseGeometry]: its top inset and its box height), clear of both corners (`side + box + 8` each side).
        PaywallVariantLooks.navTitle(config.dismiss?.nav_title)?.let { nav ->
            val g = PaywallCloseGeometry.of(config.dismiss)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = g.top.dp, start = (g.side + g.box + 8).dp, end = (g.side + g.box + 8).dp)
                    .height(g.box.dp)
                    .testTag(PaywallVariantLooks.NAV_TITLE_TAG)
                    .semantics { heading() },
            ) {
                Text(
                    text = loc("dismiss.nav_title", nav.text),
                    color = nav.colorHex?.let { parseHexColor(it) } ?: PaywallTextDefaults.readable(config.pageBackgroundHex()),
                    fontSize = nav.fontSize.sp,
                    fontWeight = FontWeight(nav.fontWeight),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }

        // Dismiss control
        if (showDismiss) {
            // Prefer `dismiss.style`
            // over `dismiss.type`. iOS PaywallRenderer.swift:567-573 reads `_style`
            // first and falls back to `_type` for backward compat with older
            // configs that still use `type`. Both fields parse to PaywallDismiss.
            val dismissType = config.dismiss?.style ?: config.dismiss?.type ?: "x_button"
            when (dismissType) {
                "text_link" -> {
                    // Drawn as the last row of the pinned bottom group (see there), not floated over the CTA zone.
                }
                "swipe_down" -> if (PaywallPurchaseElements.showsGrabHandle(dismissType, config.dismiss?.show_grab_handle)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .testTag(PaywallPurchaseElements.TAG_GRAB_HANDLE)
                            .statusBarsPadding()
                            .padding(top = 8.dp)
                            .width(36.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            // The grabber is the only affordance on a swipe-down paywall,
                            // and white at 50% over a white page is no affordance at all.
                            .background(
                                PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = 0.5f),
                            )
                    )
                }
                // A chevron that LEAVES the paywall, which returns the user to
                // whatever was presented before it. Same operation as close on a single-view
                // paywall; only the glyph differs. Shares the
                // x_button branch so an authored size/colour/position cannot apply to one and be
                // forgotten on the other. Navigation between views INSIDE one paywall is a
                // separate feature ("FR · Console · Multi-view paywalls"), not built here.
                else -> { // back_button chevron, or x_button (the default)
                    val closeCd = stringResource(R.string.appdna_a11y_paywall_close)
                    val glyphSize = (config.dismiss?.size ?: 16f)
                    // The ✕ is drawn on the PAGE, so its default is read off the page.
                    val glyphColor = config.dismiss?.color?.let { parseHexColor(it) }
                        ?: PaywallTextDefaults.readable(config.pageBackgroundHex())
                    val onLeft = (config.dismiss?.position ?: "top_right") == "top_left"
                    val closeBacking = PaywallPurchaseElements.dismissGlyphBackground(config.dismiss?.glyph_background)
                    val closeGlyph: @Composable () -> Unit = {
                        Text(
                            // ✕ for close, ‹ for back — the glyph is the only visual difference.
                            text = if (dismissType == "back_button") "\u2039"
                                else if (PaywallPurchaseElements.dismissGlyph(config.dismiss?.glyph) == "ellipsis") "\u22EF" else "\u2715",
                            color = glyphColor,
                            fontSize = glyphSize.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val closeGeometry = PaywallCloseGeometry.of(config.dismiss)
                    if (closeGeometry.authored) PaywallPlacedControl(closeGeometry, onLeft, closeCd, { triggerDismiss() }) {
                        PaywallTopControlCircle(sizeDp = closeGeometry.box.toFloat(), backing = closeBacking, ink = glyphColor,
                            cornerRadius = PaywallPurchaseElements.dismissCornerRadius(config.dismiss?.glyph_corner_radius),
                            fill = PaywallPurchaseElements.dismissFill(config.dismiss?.glyph_bg_color), content = closeGlyph)
                    } else IconButton(
                        onClick = { triggerDismiss() },
                        modifier = Modifier
                            .align(if (onLeft) Alignment.TopStart else Alignment.TopEnd)
                            // Sit BELOW the status bar (edge-to-edge Activity),
                            // matching iOS which places the X inside the safe area. Without
                            // this the X overlapped the clock/battery and was hard to tap.
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size((glyphSize * 2).dp)
                            // a `rounded_square` backing is drawn HERE, on the button's own node: Material's
                            // IconButton clips its content to a circle, so a square drawn inside came out a disc.
                            .then(
                                if (closeBacking == "rounded_square") Modifier
                                    .clip(RoundedCornerShape(PaywallPurchaseElements.dismissCornerRadius(config.dismiss?.glyph_corner_radius).dp))
                                    .background(PaywallPurchaseElements.dismissFill(config.dismiss?.glyph_bg_color)?.let { StyleEngine.parseColor(it) }
                                        ?: Color.Black.copy(alpha = 0.3f))
                                else Modifier,
                            )
                            // \u2014 close X has no semantic icon
                            // (it's a Text composable with the unicode glyph),
                            // so attach an a11y label that TalkBack reads.
                            .semantics { contentDescription = closeCd },
                    ) {
                        // Drawn at 2 × glyph inside the button, as iOS draws it and as the header's
                        // side reserve (PaywallHeaderInset.resolve) assumes. Clipped on the button
                        // itself, the circle took the button's 48dp minimum touch target as its size.
                        // the authored backing (disc / ring / none) and, for close, the glyph (✕ or ⋯).
                        PaywallTopControlCircle(sizeDp = glyphSize * 2,
                            // the square's fill is on the IconButton above; inside, the glyph sits bare.
                            backing = if (closeBacking == "rounded_square") "none" else closeBacking, ink = glyphColor,
                            cornerRadius = PaywallPurchaseElements.dismissCornerRadius(config.dismiss?.glyph_corner_radius),
                            fill = PaywallPurchaseElements.dismissFill(config.dismiss?.glyph_bg_color), content = closeGlyph)
                    }
                }
            }
        }
    }
    } // LocalPaywallConsent
}

/**
 * Append the selected plan's name to an ALREADY-LOCALISED CTA label.
 *
 * 🔴 The order is the whole point. A multi-plan CTA names the plan it will buy, because a
 * plan tap that drifts far enough is claimed by the scrolling container and the CTA then buys the
 * plan chosen before it with nothing on screen saying so. The first version built the whole
 * string and handed it to `loc("cta.text", …)` as the FALLBACK, so a paywall carrying a translation
 * got the translation and lost the name — the mitigation disappearing on exactly the paywalls
 * hardest to check, since a walk in the default locale would never show it.
 *
 * Three guards, the same three iOS and the console preview apply:
 *   - a SINGLE-plan paywall is untouched, because there is no choice to get wrong;
 *   - a plan carrying its own `cta_text` says it exactly, so nothing is added;
 *   - a label already containing the plan's name is left alone, so "Start Annual" cannot become
 *     "Start Annual — Annual" whichever string localisation produced.
 *
 * The name goes through `plan.<idx>.name`, the key the plan rows already use, so both halves are
 * translated.
 */
private fun appendPlanName(
    localised: String,
    config: PaywallConfig,
    selectedPlanId: String?,
    loc: (String, String) -> String,
): String {
    // Resolved here rather than passed in, because the caller's list is built inside a `run {}`
    // block whose scope the argument list cannot see. Same resolution as iOS `resolvedPlans` and
    // Android's own `effectivePlans()`: the "plans"-type section first, then top-level config.plans.
    val plans = (config.sections.firstOrNull { it.type == "plans" }?.data?.plans ?: config.plans)
        .orEmpty()
    // a label carrying `{price}` takes the selected plan's drawn price, and already says what it buys, so it
    // is not also suffixed with the plan's name (iOS `CTAButton.displayText` parity).
    if (PlanPack.hasToken(localised)) {
        return PlanPack.fillCtaPrice(localised, plans.firstOrNull { it.id == selectedPlanId }?.displayPrice)
    }
    // The author can switch naming off for the whole paywall (it defaults on).
    if (config.cta?.name_plan == false) return localised
    if (plans.size < 2) return localised
    val idx = plans.indexOfFirst { it.id == selectedPlanId }
    if (idx < 0) return localised
    val selected = plans[idx]
    if (!selected.cta_text.isNullOrBlank()) return localised
    val name = loc("plan.$idx.name", selected.displayName).trim()
    // The format is localised too, so a locale can change the separator or the order.
    val format = loc("cta.plan_format", config.cta?.plan_format ?: CtaPlanName.DEFAULT_FORMAT)
    return CtaPlanName.compose(localised, name, format)
}

/**
 * The leading pane of a split paywall: the pitch (every scrolling section before the
 * first plans section), in its own scroll at the paywall's padding. Only composed while split. The
 * pitch carries no plan selection or purchase, so its section callbacks are inert apart from an
 * authored dismiss or restore button.
 */
/**
 * A top-corner control at its authored place: its box is drawn at exactly the authored size, and the touch area around it
 * is at least 48dp, centred on the box, whatever the insets are (it may reach under the status bar or past the edge).
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PaywallPlacedControl(
    g: PaywallCloseGeometry, onLeft: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val grow = (g.touch - g.box) / 2
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .align(if (onLeft) Alignment.TopStart else Alignment.TopEnd)
            .statusBarsPadding()
            .absoluteOffset(x = (if (onLeft) g.side - grow else grow - g.side).dp, y = (g.top - grow).dp)
            .size(g.touch.dp)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick,
            )
            .semantics { contentDescription = label },
    ) { content() }
}

/** The translucent circle a paywall's top-corner control (✕ or Back) is drawn in, [sizeDp] wide. */
@Composable
private fun PaywallTopControlCircle(
    sizeDp: Float, backing: String = "disc", ink: Color = Color.Unspecified,
    cornerRadius: Float = 10f, fill: String? = null, content: @Composable () -> Unit,
) {
    // an authored fill for the disc / rounded square; unset = today's black at 0.3.
    val fillColor = fill?.let { StyleEngine.parseColor(it) } ?: Color.Black.copy(alpha = 0.3f)
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .testTag(PaywallPurchaseElements.TAG_DISMISS_GLYPH)
            .then(
                // `disc` (today's translucent circle), `ring` (an outline in the glyph's ink), `none` (bare);
                // `rounded_square` (the fill in a rounded square of `cornerRadius`).
                when (backing) {
                    "none" -> Modifier
                    "ring" -> Modifier.border(PaywallPurchaseElements.DISMISS_RING_WIDTH.dp, ink, CircleShape)
                    "rounded_square" -> Modifier.clip(RoundedCornerShape(cornerRadius.dp)).background(fillColor)
                    else -> Modifier.clip(CircleShape).background(fillColor)
                },
            ),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun Modifier.featuresOuterGap(gap: Float): Modifier = (-gap.coerceAtLeast(0f) / 2f).dp.let { half ->
    this.blockMargin(top = half, bottom = half, start = 0.dp, end = 0.dp)
}

@Composable
private fun PaywallPitchPane(
    sections: List<PaywallSection>,
    config: PaywallConfig,
    headerCloseInset: androidx.compose.ui.unit.Dp,
    loc: (String, String) -> String,
    toggleStates: MutableMap<String, Boolean>,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    selectedPlanId: String?,
    onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)?,
    promoCode: String,
    promoState: String,
    onPromoCodeChange: (String) -> Unit,
    onPromoStateChange: (String) -> Unit,
) {
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("appdna_split_lead")
            .padding((config.layout.padding ?: PAYWALL_PAGE_PADDING).dp),
        verticalArrangement = Arrangement.Center,
    ) {
        itemsIndexed(
            items = sections,
            key = { idx, section -> "${section.type}_${section.id ?: idx}" },
        ) { idx, section ->
            val pitchLift = PaywallHeaderInset.outerLift(section, sections.getOrNull(idx - 1), (config.layout.spacing ?: 16f).toDouble())
            if (pitchLift > 0.0) Spacer(modifier = Modifier.height(pitchLift.dp))
            val pitchPlaced = PaywallSectionBox.androidPlaced(section, config.layout.spacing?.toDouble(), heroTop = false, drawsNothing = PaywallPurchaseElements.planBoundEmpty(section, config, selectedPlanId))
            val pitchBox = pitchPlaced.wrapper
            Box(Modifier.padding(top = pitchBox.top.dp, bottom = pitchBox.bottom.dp)) {
            PaywallSectionView(
                section = pitchPlaced.section,
                config = config,
                headerCloseInset = headerCloseInset,
                headerTopInset = PaywallHeaderInset.stackedTopInset(section, sections.getOrNull(idx - 1), (config.layout.spacing ?: 16f).toDouble()).dp,
                selectedPlanId = selectedPlanId,
                isPurchasing = false,
                onPlanSelect = {},
                onCTATap = {},
                onRestore = onRestore,
                onDismiss = onDismiss,
                loc = loc,
                toggleStates = toggleStates,
                onPromoCodeSubmit = onPromoCodeSubmit,
                promoCode = promoCode,
                promoState = promoState,
                onPromoCodeChange = onPromoCodeChange,
                onPromoStateChange = onPromoStateChange,
            )
            }
        }
    }
}

@Composable
private fun PaywallBackground(background: PaywallBackground?) {
    // Full PaywallBackground matrix
    // mirroring iOS' PaywallRenderer LegacyBackground/BackgroundStyle paths
    // (PaywallRenderer.swift:386-449). Adds: gradient.stops+angle parsing,
    // video background composable, image_fit honoring, overlay color, and
    // a transparent/clear/none type that returns Color.Transparent.
    when (background?.type) {
        "gradient" -> {
            // Prefer canonical `gradient.stops + angle` (Firestore writes it
            // this way per validator). Fall back to legacy `colors` array.
            val stops = background.gradient?.stops
            val angle = background.gradient?.angle ?: 180.0 // default top→bottom
            val brush: Brush? = when {
                stops != null && stops.size >= 2 -> {
                    val colorStopList = stops.mapNotNull { stop ->
                        val c = stop.color ?: return@mapNotNull null
                        pageGradientStopFraction(stop.position) to parseHexColor(c)
                    }.toTypedArray()
                    if (colorStopList.size >= 2) {
                        // iOS uses UnitPoint (0..1 FRACTIONS). Compose
                        // Brush.linearGradient start/end are in PIXELS, so passing
                        // 0..1 collapsed the whole gradient into the first pixel and
                        // clamped to a near-solid color. Use a size-aware ShaderBrush
                        // so the fractions map to real pixels = a true full-bleed
                        // gradient matching iOS PaywallRenderer.swift:394-412.
                        val ends = pageGradientFractions(angle)
                        object : androidx.compose.ui.graphics.ShaderBrush() {
                            override fun createShader(size: androidx.compose.ui.geometry.Size): android.graphics.Shader {
                                val (fx, fy, tx, ty) = ends
                                return androidx.compose.ui.graphics.LinearGradientShader(
                                    from = androidx.compose.ui.geometry.Offset(fx * size.width, fy * size.height),
                                    to = androidx.compose.ui.geometry.Offset(tx * size.width, ty * size.height),
                                    colors = colorStopList.map { it.second },
                                    colorStops = colorStopList.map { it.first },
                                )
                            }
                        }
                    } else null
                }
                background.colors != null && background.colors.size >= 2 -> {
                    val cs = background.colors.map { parseHexColor(it) }
                    Brush.verticalGradient(cs)
                }
                else -> null
            }
            if (brush != null) {
                Box(modifier = Modifier.fillMaxSize().background(brush))
            } else {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            }
        }
        "image" -> {
            // An OPAQUE base under the picture. This activity's window is translucent, so while the picture loads (or
            // if its fetch fails) anything not painted here is the screen that opened the paywall, drawn under the
            // paywall's own text. The base is black, iOS's placeholder for every phase but success, and the page the
            // default text colours of an image page are chosen for (light ink). It also fills the `contain` bars.
            // The picture shows nothing until it arrives: no grey veil, no spinner.
            Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                // Prefer canonical `image_url`, fall back to legacy `value`.
                val imageUrl = background.image_url ?: background.value
                if (imageUrl != null) {
                    val scale = when (background.image_fit) {
                        "contain" -> androidx.compose.ui.layout.ContentScale.Fit
                        "fill" -> androidx.compose.ui.layout.ContentScale.FillBounds
                        else -> androidx.compose.ui.layout.ContentScale.Crop // "cover" default
                    }
                    ai.appdna.sdk.core.NetworkImage(
                        url = imageUrl,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = scale,
                        placeholderColor = Color.Transparent,
                        showLoadingIndicator = false,
                    )
                    // Optional overlay color tint (iOS PaywallRenderer:593).
                    background.overlay?.let { overlayHex ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(parseHexColor(overlayHex)),
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                }
            }
        }
        "video" -> {
            // The same opaque base as an image page (iOS draws `Color.black` under its video): a poster that is still
            // loading, or a video that has not produced a frame, must not leave the window see-through.
            Box(modifier = Modifier.fillMaxSize().background(Color.Black))
            // PW-8 — Media3/ExoPlayer-backed video background. Mirrors iOS'
            // `VideoBackgroundView` (PaywallRenderer.swift:416). Auto-mutes
            // unless `video_muted == false`, loops by default.
            VideoBackgroundView(
                url = background.video_url ?: background.value,
                posterUrl = background.video_poster_url,
                muted = background.video_muted ?: true,
                loop = background.video_loop ?: true,
                modifier = Modifier.fillMaxSize(),
            )
            background.overlay?.let { overlayHex ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(parseHexColor(overlayHex)),
                )
            }
        }
        "color" -> {
            // PW-6 fix already in parser: `value` now folds in `bg.color`.
            // iOS treats the literal
            // strings "transparent" / "clear" as Color.clear
            // (PaywallRenderer.swift:427-431). Android parseHexColor("transparent")
            // falls through to Color.Black, so console-authored
            // bg.color="transparent" rendered BLACK on Android and CLEAR on iOS.
            // Special-case those literals here before parseHexColor is called.
            //
            // 🔴 An UNSET colour is WHITE, not black.
            //
            // iOS has always resolved this to white (`PaywallRenderer.swift`:
            // `bg?.color ?? bg?.value ?? "#FFFFFF"`) and this side resolved it to BLACK, so one
            // published document painted opposite pages on the two platforms.
            //
            // Worse than a cosmetic split: the server's contrast repair computes every default
            // text colour against #FFFFFF for an unset background — its own log says
            // `header.title #FFFFFF->#111827 on #FFFFFF`. So a repaired paywall carries text
            // chosen to read on WHITE and Android painted it on BLACK. Measured on a Pixel API 34
            // emulator with a paywall whose colours were stripped from the published document:
            // page (0,0,0), title #111827, and the selected plan tile's brightest text pixel
            // IDENTICAL to its background — a contrast ratio of 1:1, text that is simply not there.
            //
            // Two ACTIVE production paywalls publish `background: {"type":"color"}` with no value.
            val color = when (background.value?.lowercase()?.trim()) {
                null, "" -> Color.White
                "transparent", "clear" -> Color.Transparent
                else -> background.value?.let { parseHexColor(it) } ?: Color.White
            }
            Box(modifier = Modifier.fillMaxSize().background(color))
        }
        "transparent", "clear", "none" -> {
            // Explicit transparent type — composable but renders nothing so
            // the host app's underlying screen shows through.
            Box(modifier = Modifier.fillMaxSize())
        }
        else -> {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        }
    }
}

/**
 * Video background composable backed by
 * Media3/ExoPlayer. Mirrors iOS' `VideoBackgroundView` (AVPlayer-backed):
 * auto-plays muted, loops, hides controls.
 *
 * Lifecycle:
 *  - DisposableEffect tears the player down on composition exit so the SDK
 *    doesn't hold an audio focus token across paywall dismissals.
 *  - Renders a poster image as a placeholder until the player is ready.
 */
@Composable
private fun VideoBackgroundView(
    url: String?,
    posterUrl: String?,
    muted: Boolean,
    loop: Boolean,
    modifier: Modifier = Modifier,
) {
    if (url.isNullOrBlank()) {
        // Bare poster fallback — useful if video URL fails to resolve.
        Box(modifier = modifier) {
            posterUrl?.let { p ->
                ai.appdna.sdk.core.NetworkImage(
                    url = p,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
            }
        }
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val exoPlayer = remember(url) {
        androidx.media3.exoplayer.ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(url))
            volume = if (muted) 0f else 1f
            repeatMode = if (loop) {
                androidx.media3.common.Player.REPEAT_MODE_ONE
            } else {
                androidx.media3.common.Player.REPEAT_MODE_OFF
            }
            playWhenReady = true
            prepare()
        }
    }
    androidx.compose.runtime.DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier,
        factory = { ctx ->
            androidx.media3.ui.PlayerView(ctx).apply {
                useController = false
                player = exoPlayer
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        },
    )
}

/**
 * Extra buttons under the CTA, in authored order.
 *
 * What lifts the "two buttons, one of them restore" cap: a second restore, a "Maybe later", or a
 * terms link are all just entries here. Mirrors iOS `extraButtonsView`.
 *
 * `link` goes through `ConfigLink.open` (a host-app link to the deep-link router, anything else through the
 * allowlisted `URLSafety.open`, the same path a legal markdown link uses) — a
 * config-driven URL is never handed straight to an Intent.
 */
@Composable
private fun PaywallExtraButtons(
    buttons: List<PaywallExtraButton>,
    cornerRadius: Float,
    onCTATap: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
    loc: (String, String) -> String,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val onAction = LocalPaywallAction.current   // the host's onPaywallAction
    for (button in buttons) {
        val label = loc("cta.extra.${button.text ?: ""}", button.text ?: "")
        if (label.isBlank()) continue
        val size = (button.font_size ?: 16f).sp
        val onTap: () -> Unit = {
            when (button.action ?: "dismiss") {
                "purchase" -> onCTATap()
                "restore" -> onRestore()
                "link" -> {
                    onAction(PaywallAction.LINK_TAPPED)   // tell the host before opening the link
                    ai.appdna.sdk.core.ConfigLink.open(context, button.url, source = "paywall")
                }
                "dismiss" -> onDismiss()
                // The share sheet over the paywall, with the button's `share_text` and its
                // `url` as the optional link. The paywall STAYS: the user comes back to the plans
                // whether they shared or not. No host action and no event — Android cannot report
                // whether a share completed, so neither platform tracks one.
                ai.appdna.sdk.core.ShareAction.ACTION_NAME ->
                    ai.appdna.sdk.core.ShareAction.open(context, button.share_text, button.url, surface = "paywall button")
                else -> {
                    // An authored action this SDK does not know. It still dismisses, which
                    // is what the unauthored default has always done, but the host is told: that
                    // is the only meaning an action "defined in the paywall config" can have.
                    onAction(PaywallAction.CUSTOM)
                    onDismiss()
                }
            }
        }
        if ((button.style ?: "filled") == "text") {
            Text(
                text = label,
                fontSize = size,
                style = PaywallTextPitch.local("cta.extra_button"),
                fontWeight = FontWeight(PaywallPurchaseElements.fontWeightValue(button.font_weight, 500)),
                color = button.text_color?.let { parseHexColor(it) }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clickable { onTap() }.padding(vertical = 6.dp),
            )
        } else {
            Button(
                onClick = onTap,
                // An extra button had a Background but always inherited the CTA's radius, so
                // a pill CTA forced every extra button to be a pill too. Unset still inherits.
                shape = RoundedCornerShape((button.corner_radius ?: cornerRadius).dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = button.bg_color?.let { parseHexColor(it) }
                        ?: MaterialTheme.colorScheme.secondaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = label,
                    fontSize = size,
                    style = PaywallTextPitch.local("cta.extra_button"),
                    fontWeight = FontWeight(PaywallPurchaseElements.fontWeightValue(button.font_weight, 600)),
                    color = button.text_color?.let { parseHexColor(it) } ?: Color.White,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
// `internal`, not `private`, so the Roborazzi snapshot test can render the REAL plan card
// rather than a copy of it. `internal` is module-scoped — it does not widen the SDK's public
// API surface for consumers.
@Composable
internal fun PaywallSectionView(
    section: PaywallSection,
    config: PaywallConfig,
    selectedPlanId: String?,
    isPurchasing: Boolean,
    onPlanSelect: (String) -> Unit,
    onCTATap: () -> Unit,
    onRestore: () -> Unit,
    // An authored button can be told to DISMISS, which leaves the
    // paywall and so returns the user to the previous screen. Defaulted, so the other
    // call sites of this composable are unaffected.
    onDismiss: () -> Unit = {},
    loc: (String, String) -> String,
    toggleStates: MutableMap<String, Boolean> = mutableMapOf(),
    onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)? = null,
    // Hoisted promo state for purchase metadata.
    promoCode: String = "",
    promoState: String = "idle",
    onPromoCodeChange: (String) -> Unit = {},
    onPromoStateChange: (String) -> Unit = {},
    /** The `text_link` dismiss of a CTA section, drawn inside it: under the button and Restore, above the footer row. */
    ctaTextLink: (@Composable () -> Unit)? = null,
    /**
     * The width the floating dismiss control occupies in the top corner, reserved on BOTH
     * sides of the header so centred text stays centred.
     *
     * The header title is centred across the FULL width and the dismiss control is an overlay with
     * nothing holding space for it, so a title whose first line reaches the edge runs underneath.
     * On a device, two different generated paywalls both put the ✕ on the word "going". It is a
     * generated-content problem meeting a hand-authored default: the prompt asks for an
     * outcome-led headline, so a generated title is a full sentence (31-38 characters on dev)
     * where a hand-authored one is a few words.
     *
     * Passed IN rather than derived here, matching iOS — and so this composable names no
     * paywall-level config that is not its own section's.
     */
    headerCloseInset: Dp = 0.dp,
    /** The space above a header's title: 40, or its `top_inset` (`PaywallHeaderInset.topInset`). */
    headerTopInset: Dp = 40.dp,
    /** how far a `bleed_top` hero reaches up past its slot (the page's top padding + the status bar); 0 = none. */
    imageTopOutdent: WindowInsets? = null,
) {
    val onAction = LocalPaywallAction.current   // the host's onPaywallAction
    /*
     * The page, published once for every composable beneath this one.
     *
     * Twelve of them resolved colours by assuming a backdrop, and the two that were measured
     * came back as blank white rectangles on a light page. Threading one string through
     * twelve signatures is what kept that from being fixed; a CompositionLocal costs each of
     * them one line and no signature at all.
     *
     * Provided HERE rather than only in `PaywallScreen`, because the section renderers are also
     * driven directly — by the snapshot tests, and by the screens surface — and the default of
     * `null` would quietly mean "assume white" on those paths.
     */
    CompositionLocalProvider(LocalPaywallPageHex provides config.pageBackgroundHex()) {
    when (section.type) {
        "header" -> {
            // 40dp above the title (breathing room under the close control and the top of the page), or its `top_inset`
            // (iOS / console same).
            // applyContainerStyle runs after so author overrides still win.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = headerTopInset)
                    // The dismiss control's footprint, reserved on BOTH sides. Computed by
                    // the caller (`headerCloseInset`), the way iOS does it, so this branch names no
                    // paywall-level config of its own.
                    .padding(horizontal = headerCloseInset)
                    .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } }
            ) {
                // Render header section image
                // matching iOS HeaderSection.swift:19-28
                // `BundledAsyncImage(url: data.imageUrl, ...).scaledToFit()
                // .frame(maxHeight: 200)`. Was missing — paywall headers
                // authored with `image_url` showed nothing on Android.
                section.data?.image_url?.takeIf { it.isNotBlank() }?.let { url ->
                    // Round-MZ — honor image_alignment (leading|center|trailing) + image_max_height,
                    // mirroring iOS HeaderSection.swift `.frame(maxHeight:).frame(maxWidth:.infinity,
                    // alignment:)`. Box gives the image full width to align within; heightIn caps it.
                    val imgAlignment = when (section.data?.image_alignment) {
                        "leading" -> Alignment.CenterStart
                        "trailing" -> Alignment.CenterEnd
                        else -> Alignment.Center
                    }
                    val imgMaxHeight = (section.data?.image_max_height ?: 200f).dp
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = imgAlignment) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = url,
                            // the header image's Alt Text (`alt`), the same rule as an image section's
                            // ([PaywallImageAccessibility]): TalkBack reads it as the image's description, on the
                            // image's own node; blank makes it decorative and skipped.
                            modifier = Modifier
                                .heightIn(max = imgMaxHeight)
                                .then(Modifier.authoredImageSemantics(PaywallImageAccessibility.label(section.data))),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                // a tier badge on its own row above the title (left / centre / right), or after it (`inline`).
                val headerBadge = PaywallHeaderBadge.resolve(section.data)
                if (headerBadge != null && headerBadge.position != "inline") {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = when (headerBadge.position) {
                            "top_left" -> Alignment.CenterStart
                            "top_right" -> Alignment.CenterEnd
                            else -> Alignment.Center
                        },
                    ) { PaywallHeaderBadgeChip(headerBadge, loc("section-header.badge_text", headerBadge.text)) }
                    Spacer(Modifier.height(headerBadge.gap.dp))
                }
                if (headerBadge?.position == "inline") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(headerBadge.gap.dp, Alignment.CenterHorizontally),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(Modifier.weight(1f, fill = false)) { PaywallHeaderTitle(section, config, loc) }
                        PaywallHeaderBadgeChip(headerBadge, loc("section-header.badge_text", headerBadge.text))
                    }
                } else {
                    PaywallHeaderTitle(section, config, loc)
                }
                section.data?.subtitle?.let {
                    Spacer(Modifier.height(8.dp))
                    val subtitleStyle = StyleEngine.applyTextStyle(
                        // Shared cross-platform default: muted grey #6B7280 (iOS uses the same),
                        // legible on both light and dark backgrounds.
                        TextStyle(color = Color(0xFF6B7280), fontSize = 16.sp, textAlign = TextAlign.Center),
                        section.data.subtitle_style ?: section.style?.elements?.get("subtitle")?.text_style
                    ).let { PaywallTextPitch.pitched(it, "header.subtitle") }.merge(PaywallHeaderInset.wrapStyle(section.data.text_wrap))
                    ai.appdna.sdk.core.RichText(
                        text = loc("section-header.subtitle", it),
                        style = subtitleStyle,
                        // The subtitle's authored container, as the title has.
                        modifier = Modifier
                            .then(if (PaywallPurchaseElements.blockEdge((section.data.subtitle_style ?: section.style?.elements?.get("subtitle")?.text_style)?.alignment) != null) Modifier.fillMaxWidth() else Modifier)
                            .run {
                            with(StyleEngine) {
                                applyContainerStyle(section.style?.elements?.get("subtitle")?.elementContainer)
                            }
                        },
                    )
                }
            }
        }
        "features" -> {
            /*
             * 🔴 THE PAGE-READABLE INK, NOT WHITE. This defaulted to `Color.White`, so on a
             * light paywall every feature line was WHITE ON WHITE — the text was drawn the whole
             * time and nobody could see it. A device walk read five bullet points with no words
             * beside them, which looks like missing data rather than a colour.
             *
             * It is the page-readable text fix, which every other section on this screen already has (the countdown
             * and the comparison table both read `PaywallTextDefaults.readable`), and which the
             * features list never received. iOS has used it since: `FeatureList.swift` draws with
             * `PaywallTextDefaults.readable(on: pageBackgroundHex)`.
             */
            // `icon_color` is what iOS FeatureList and the preview draw the check in; this section read only the brand accent.
            val featureCheckColor = section.data?.icon_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                ?: ai.appdna.sdk.AppDNA.brandAccentColor()
            // The same colour as a hex, for a NAMED icon (which takes its tint as a string), in iOS's
            // order: `icon_color`, the `icon` element's text colour, the brand accent. An excluded item
            // takes the excluded colour, as its cross does.
            fun featureIconHex(included: Boolean): String =
                if (!included) {
                    section.data?.item_excluded_color?.takeIf { it.isNotBlank() } ?: "#EF4444"
                } else {
                    section.data?.icon_color?.takeIf { it.isNotBlank() }
                        ?: section.style?.elements?.get("icon")?.text_style?.color?.takeIf { it.isNotBlank() }
                        ?: ai.appdna.sdk.AppDNA.brandAccentHex?.takeIf { it.isNotBlank() }
                        ?: "#6366F1"
                }
            val featuresCentered = PaywallPurchaseElements.featuresListLayout(section.data) == "centered"
            val featureItemStyle = StyleEngine.applyTextStyle(
                TextStyle(color = PaywallTextDefaults.readable(LocalPaywallPageHex.current), fontSize = 16.sp),
                // The `item_text` / `item` element, with the section's own row keys on top (iOS and the console same).
                PaywallFeatureRow.textStyle(section),
            ).let { PaywallTextPitch.pitched(it, "features.item") }.let { if (featuresCentered) it.copy(textAlign = TextAlign.Center) else it }
            // The item's authored container, from `item_text` or its `item` alias, resolved
            // ONCE and applied at BOTH text sites below.
            //
            // 🔴 This section renders the same item text TWICE, from two different data keys: the
            // legacy `data.features` list of strings and the rich `data.items` list of objects
            // (see the RICH ITEMS note below). Wiring only the first one is exactly the defect
            // that once shipped on the plans section — the border was authored, served and absent from
            // the screen, because the branch production actually uses was the other one. The
            // device frame is what caught it both times. iOS does not have this hazard: its
            // `itemText(_:)` is one function that both loops call.
            val featureItemModifier = Modifier.run {
                with(StyleEngine) {
                    applyContainerStyle(
                        section.style?.elements?.get("item_text")?.elementContainer
                            ?: section.style?.elements?.get("item")?.elementContainer,
                    )
                }
            }
            // And the `icon` element's container, which the console offers beside the icon
            // colour it already honoured. Applied per branch rather than by wrapping the `when` in
            // a Box: a Box is a layout node whether or not the author set anything, and the five
            // icon shapes below are already aligned by their Row.
            val featureIconModifier = Modifier.run {
                with(StyleEngine) {
                    applyContainerStyle(section.style?.elements?.get("icon")?.elementContainer)
                }
            }
            // \u2014 iOS FeatureList is a content-sized VStack(.leading)
            // CENTERED in its parent (no maxWidth). Mirror that: outer column
            // centers the block; inner wrapContentWidth keeps rows left-aligned
            // among themselves. Checkmark uses the brand accent like iOS
            // (FeatureList.swift:120,132), not a hardcoded green.
            Column(
                modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // `plan_filter`: the rows the SELECTED plan includes (or lacks), switching with the selection.
                val planBound = PaywallPurchaseElements.planFeatureRows(
                    features = section.data?.features.orEmpty(),
                    items = section.data?.items,
                    filter = section.data?.plan_filter,
                    planFeatures = PaywallPurchaseElements.selectedPlanFeatures(config, selectedPlanId),
                )
                // A plan-bound list the selected plan leaves empty draws nothing at all, its heading included (iOS same).
                val boundEmpty = section.data?.plan_filter != null && planBound.first.isEmpty() && planBound.second.isNullOrEmpty()
                // A features section may carry a `title` above its rows; `layout_type: chips` draws the rows as pills.
                if (!boundEmpty) PaywallPurchaseElements.featuresTitle(section.data)?.let { t ->
                    PaywallFeaturesTitle(loc("features.title", t), section.data?.title_style, LocalPaywallPageHex.current)
                }
                if (PaywallPurchaseElements.isChipsLayout(section.data)) {
                    PaywallFeatureChips(
                        chips = (planBound.first + planBound.second.orEmpty().mapNotNull { it.text ?: it.title ?: it.label })
                            .mapIndexed { idx, f -> loc("feature.$idx", f) },
                        cfg = section.data,
                        pageHex = LocalPaywallPageHex.current,
                    )
                } else
                // `layout_type: centered`: the column spans the section and centres every row, text centre-aligned.
                Column(
                    // Every row pads half the gap above and below itself; the list gives back the half above the first row and
                    // below the last, so the gap is only BETWEEN rows, as iOS's stack spaces them.
                    modifier = (if (featuresCentered) Modifier.fillMaxWidth().testTag(FEATURES_CENTERED_TAG)
                    else Modifier.wrapContentWidth(Alignment.CenterHorizontally))
                        .featuresOuterGap(PaywallPurchaseElements.featureLayout(section.data).second),
                    horizontalAlignment = if (featuresCentered) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    planBound.first.forEachIndexed { index, feature ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            /*
                             * The row is TAPPABLE and reports `FEATURE_SELECTED`.
                             *
                             * 🔴 `clickable`, with no ripple and no visual change: a paywall's
                             * feature list lives inside a vertical scroll, and this repo has
                             * already shipped a tap handler that swallowed every gesture on the
                             * screen. `clickable` yields to the scroll's drag; a `pointerInput`
                             * that consumed events would not.
                             *
                             * The whole row, not just the text — a tap target the width of one
                             * word is a tap target nobody hits.
                             */
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) { onAction(PaywallAction.FEATURE_SELECTED) }
                                .padding(vertical = (PaywallPurchaseElements.featureLayout(section.data).second.coerceAtLeast(0f) / 2f).dp)
                        ) {
                            PaywallFeatureRow.IconOnCircle(section.looks, featureIconModifier) { iconModifier ->
                                Text(
                                    text = "\u2713",
                                    color = featureCheckColor,
                                    fontSize = 18.sp,
                                    modifier = iconModifier,
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            ai.appdna.sdk.core.RichText(
                                text = loc("feature.$index", feature),
                                style = featureItemStyle,
                                modifier = featureItemModifier,
                            )
                        }
                    }

                    // 🔴 RICH ITEMS. This branch read ONLY `section.data.features` — a list of plain
                    // strings — while the console has long written `config.items`, the structured
                    // shape with per-item emoji, icon, image and excluded state. So a features
                    // section authored in the console rendered as an EMPTY BLOCK on Android while
                    // iOS drew it in full (FeatureList.swift `richItemRow`). Nothing failed loudly;
                    // the section was simply absent.
                    //
                    // Found while adding per-item subtitles: a per-item subtitle has nowhere to land on a
                    // platform that does not render the items at all.
                    //
                    // The legacy `features` loop above is KEPT rather than replaced. Both keys can
                    // be present on an older document, and rendering only one of them would trade
                    // this bug for its mirror image.
                    val richItems = planBound.second.orEmpty()
                    // The subtitle takes the same readable ink as the line above it,
                    // at the 70% iOS uses, rather than a white that vanishes on a light page.
                    val subtitleColor = section.data?.item_subtitle_color?.takeIf { it.isNotBlank() }
                        ?.let { StyleEngine.parseColor(it) }
                        ?: PaywallTextDefaults.readable(LocalPaywallPageHex.current).copy(alpha = 0.7f)
                    val subtitleSize = (section.data?.item_subtitle_font_size ?: 12f).sp
                    // `rounded` (default, unchanged), `circle` or `square`. iOS parity:
                    // FeatureList.swift `imageClipShape`.
                    val imageShape = when (section.data?.item_image_shape) {
                        "circle" -> CircleShape
                        "square" -> RoundedCornerShape(0.dp)
                        else -> RoundedCornerShape(4.dp)
                    }
                    /*
                     * `feature_columns` lays the rich items out in a grid and `feature_gap` is the gap
                     * between rows (and columns), as iOS `FeatureList` draws them; the console's `columns` / `gap`
                     * reach here under these names at publish. Half the gap pads each side of a row, so the default
                     * 12 is the 6dp the rows always had.
                     */
                    val (featureColumns, featureGapRaw) = PaywallPurchaseElements.featureLayout(section.data)
                    val featureGapDp = featureGapRaw.coerceAtLeast(0f)
                    val featureHalfGap = (featureGapDp / 2f).dp
                    @Composable
                    fun FeatureRichItem(index: Int, item: PaywallGenericItem, cellModifier: Modifier) {
                        val included = item.included ?: true
                        Row(
                            // `Top`, not `CenterVertically`: with a subtitle the row is two lines,
                            // and centring floats the icon against the gap between them. A centred
                            // list centres the icon on its line, as iOS's HStack does.
                            verticalAlignment = if (featuresCentered) Alignment.CenterVertically else Alignment.Top,
                            // A RICH item row is tappable too, and this is the branch a
                            // real paywall uses: the console writes `config.items`, so the device
                            // walk found `clickable="false"` on the only rows anybody actually
                            // renders while the plain-string branch beside it was already wired.
                            // Same no-indication click as there, so the scroll still wins the drag.
                            modifier = cellModifier
                                .clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) { onAction(PaywallAction.FEATURE_SELECTED) }
                                .padding(vertical = featureHalfGap)
                                .alpha(if (included) 1f else 0.4f),
                        ) {
                            PaywallFeatureRow.IconOnCircle(section.looks, featureIconModifier) { iconModifier ->
                            when {
                                !item.emoji.isNullOrEmpty() ->
                                    Text(text = item.emoji, fontSize = 18.sp, modifier = iconModifier)
                                !item.image_url.isNullOrEmpty() ->
                                    ai.appdna.sdk.core.NetworkImage(
                                        url = item.image_url,
                                        modifier = iconModifier.size(20.dp).clip(imageShape),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    )
                                /*
                                 * THROUGH THE RESOLVER, not as raw text. The console
                                 * writes `icon: "check"`, and drawing the string printed the WORD
                                 * "check" down the page where the feature list should be. That is
                                 * right for an emoji and wrong for a NAME, so `NamedIcon` decides
                                 * which it is and `IconView` draws it through the lucide/material
                                 * tables — falling back to an emoji and then a visible placeholder,
                                 * so an unmapped name is seen rather than printed as prose.
                                 */
                                // A check at the authored weight, drawn as a stroked path (iOS + console same shape).
                                PaywallCheckWeight.resolve(item.icon, section.looks?.icon_weight) != null ->
                                    PaywallCheckGlyph(
                                        weight = PaywallCheckWeight.resolve(item.icon, section.looks?.icon_weight)!!,
                                        sizeDp = 18f,
                                        color = StyleEngine.parseColor(featureIconHex(included)),
                                        modifier = iconModifier,
                                    )
                                ai.appdna.sdk.core.NamedIcon.reference(item.icon) != null -> {
                                    // TINTED like the check beside it. Without a colour the vector drew in
                                    // the theme's default ink — near-black on a dark paywall — while iOS
                                    // draws the same icon in `icon_color`.
                                    val ref = ai.appdna.sdk.core.NamedIcon.reference(item.icon)!!
                                    ai.appdna.sdk.core.IconView(
                                        ref = if (ref.color.isNullOrBlank()) ref.copy(color = featureIconHex(included)) else ref,
                                        modifier = iconModifier,
                                        defaultSize = 18f,
                                    )
                                }
                                // The excluded cross is AUTHORABLE, not a hardcoded red. A colour
                                // a person sees is a colour a person should be able to set — and a
                                // fixed red is unreadable on the red-toned paywalls it would land on.
                                else -> Text(
                                    modifier = iconModifier,
                                    text = if (included) "\u2713" else "\u2717",
                                    color = if (included) {
                                        featureCheckColor
                                    } else {
                                        section.data?.item_excluded_color?.takeIf { it.isNotBlank() }
                                            ?.let { StyleEngine.parseColor(it) } ?: parseHexColor("#EF4444")
                                    },
                                    fontSize = 18.sp,
                                )
                            }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(horizontalAlignment = if (featuresCentered) Alignment.CenterHorizontally else Alignment.Start) {
                                ai.appdna.sdk.core.RichText(
                                    text = loc("${'$'}{section.id}.items.$index", item.text ?: item.title ?: item.label ?: ""),
                                    style = featureItemStyle,
                                    modifier = featureItemModifier,
                                )
                                // The second line, when the author wrote one.
                                item.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                    ai.appdna.sdk.core.RichText(
                                        text = loc("${'$'}{section.id}.items.$index.subtitle", sub),
                                        fontSize = subtitleSize,
                                        style = PaywallTextPitch.local("features.subtitle", subtitleSize.value.toDouble()),
                                        color = subtitleColor,
                                        textAlign = if (featuresCentered) TextAlign.Center else null,
                                    )
                                }
                            }
                        }
                    }
                    if (featureColumns > 1) {
                        richItems.withIndex().chunked(featureColumns).forEach { chunk ->
                            Row(
                                modifier = Modifier.fillMaxWidth().testTag("paywall.features.grid_row"),
                                horizontalArrangement = Arrangement.spacedBy(featureGapDp.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                chunk.forEach { (i, item) -> FeatureRichItem(i, item, Modifier.weight(1f)) }
                                repeat(featureColumns - chunk.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        richItems.forEachIndexed { index, item -> FeatureRichItem(index, item, Modifier) }
                    }
                }
            }
        }
        "plans" -> {
            // Gap 10-11: Read plan_display_style from section data, fallback to layout.type
            val displayStyle = section.data?.plan_display_style ?: config.layout.type
            // The console's line-height role variant, under the name its arm below is matched by.
            val planVariant = when (displayStyle) { "segmented" -> "segmented_toggle"; "carousel" -> "horizontal_scroll"; "timeline" -> "timeline_reveal"; else -> displayStyle }
            // Fall back to top-level
            // `config.plans` when section has no plans (matches iOS
            // PaywallRenderer.swift:511-512 effectivePlans logic).
            val sectionPlansRaw = section.data?.plans ?: emptyList()
            // The authored rank, which both platforms decoded and neither read.
            val plans = PaywallPlanOrder.sorted(if (sectionPlansRaw.isEmpty()) (config.plans ?: emptyList()) else sectionPlansRaw)
            // `more_plans_label`: one plan as a plain summary under a link that reveals every plan (`PaywallMorePlans`).
            val morePlansLabel = PaywallMorePlans.label(section.data?.more_plans_label)
            var morePlansRevealed by androidx.compose.runtime.saveable.rememberSaveable(section.id) { mutableStateOf(false) }
            if (morePlansLabel != null && !morePlansRevealed) {
                val summaryId = PaywallMorePlans.summaryId(plans.map { it.id to (it.is_default == true) }, selectedPlanId)
                val summaryIndex = plans.indexOfFirst { it.id == summaryId }.coerceAtLeast(0)
                PaywallMorePlansCollapsed(
                    label = morePlansLabel, plan = plans.getOrNull(summaryIndex), planIndex = summaryIndex,
                    ink = PaywallTextDefaults.readable(config.pageBackgroundHex()), loc = loc,
                    onReveal = { morePlansRevealed = true },
                )
            } else {

            // Card styling from config
            val cardRadius = (section.data?.card_corner_radius ?: 12f).dp
            val cardPad = (section.data?.card_padding ?: 16f).dp
            // Default the unauthored card_gap to 12 to match iOS'
            // primary vertical-stack default (PaywallRenderer.swift:1698
            // `cardStyle.cardGap ?? 12`) and the console/preview default
            // (SectionContentEditor.tsx:385, PaywallPreview.tsx:458). Was 8f, so
            // default vertical-stack cards sat tighter on Android than iOS/preview.
            // (iOS grid/side-by-side use 8; the flat 12 default is the accepted
            // parity tradeoff for the LOW-frequency multi-column layouts.)
            val cardGap = (section.data?.card_gap ?: 12f).dp
            // console card_height → minimum plan-card height. Null when unauthored so it
            // never forces a floor. Mirrors iOS PlanCard `.frame(minHeight:)` + PaywallPreview minHeight.
            val cardHeight = section.data?.card_height?.let { it.dp }
            val cardShape = RoundedCornerShape(cardRadius)
            // Mirror iOS PlanCard.swift:206-210 — accept Bool OR String enum
            // ("sm"/"md"/"lg"/"none") and derive elevation. String values
            // were silently dropped before (cast-to-Boolean returned null).
            val cardShadowRaw = section.data?.card_shadow
            val cardShadowEnabled = when (cardShadowRaw) {
                is Boolean -> cardShadowRaw
                is String -> cardShadowRaw.lowercase() !in setOf("none", "false", "")
                else -> false
            }
            val cardShadowElevation = when {
                cardShadowRaw is String && cardShadowRaw.equals("sm", ignoreCase = true) -> 2.dp
                cardShadowRaw is String && cardShadowRaw.equals("lg", ignoreCase = true) -> 8.dp
                cardShadowEnabled -> 4.dp
                else -> 0.dp
            }

            // Text styles
            /*
             * White, and deliberately, because THIS platform's unselected tile is dark.
             *
             * The first attempt resolved this from the authored page the way iOS does, and a
             * device frame refused it: with no authored colours the plan NAME disappeared. The
             * tile here is `Color.White.copy(alpha = 0.1f)` over the paywall's own Material
             * surface, which this activity themes DARK regardless of the page — so it comes out
             * dark navy even on a white paywall, and white text is the readable choice.
             *
             * iOS composites the same 10% white over the PAGE instead, so its tile follows the
             * authored background and its text has to be derived. Two tiles, two answers, one
             * authored document — tracked as its own divergence rather than papered over by
             * guessing a backdrop here.
             */
            /*
             * The CONTAINER style an element asks for, which the console has always offered
             * and neither platform read. Its editor gives every element a TextStylePanel and an
             * ElementStylePanel; the second writes `element_style`, and the DTO had nowhere to put
             * it. `applyContainerStyle` is the same function a SECTION container uses, so an
             * element and its section are styled by one implementation.
             */
            fun elementStyle(key: String) = section.style?.elements?.get(key)?.elementContainer

            /*
             * The two per-element containers this section can carry, resolved ONCE. Twelve plan
             * display styles draw a name and a price, each in its own composable; repeating the
             * expression at each site is how one of them ends up missing it — which is exactly
             * what happened on the first pass, where the default `vertical_stack` branch was a
             * separate implementation from the `PlanCard` composable and only the latter was wired.
             * A device frame caught it: the borders were authored, served, and absent.
             */
            val planNameElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(elementStyle("plan_name") ?: elementStyle("label")) }
            }
            val priceElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(elementStyle("price")) }
            }
            // The other two plan elements the console styles. `trial_label` already had its
            // text style honoured and nothing else; `feature` had NEITHER — the per-plan feature
            // rows drew a hardcoded 13sp on all three layouts that render them, so the Style tab's
            // feature controls did nothing on either platform.
            val trialElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(elementStyle("trial_label")) }
            }
            val planFeatureElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(elementStyle("feature")) }
            }
            val planFeatureTextStyle = section.style?.elements?.get("feature")?.text_style
            // The `period` element's container. Android has rendered the period's TEXT at
            // five sites all along; what it never had is the container half, and what NOTHING had
            // was a way to author `plan.period` at all (no schema field, no console control, 0 of
            // 81 production plans). Both are real now, and iOS draws the period too.
            val periodElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(elementStyle("period")) }
            }
            /*
             * The plans section's own ink, read off the page.
             *
             * `planNameStyle` and `priceStyle` default to white below, which is right on a tile
             * filled with the brand accent and wrong on every arm that draws straight onto the
             * page. `radio_list` and `segmented_toggle` were measured on a `#FFFFFF` page and came
             * back with 0 page-derived pixels: the selected row was legible only by its accent
             * fill, and the UNSELECTED plan was not on the screen at all — no tile, no border, and
             * white text.
             */
            val planInk = PaywallTextDefaults.readable(config.pageBackgroundHex())
            val planSubtleInk = PaywallTextDefaults.subtleOnPage(config.pageBackgroundHex())
            val planNameStyle = StyleEngine.applyTextStyle(
                TextStyle(fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 16.sp),
                // Mirror iOS PlanCard.swift:22 (elements["plan_name"] ?? elements["label"]) — the
                // console Style tab exposes plan-name under the 'label' element key (SECTION_ELEMENTS.plans),
                // so without the 'label' fallback an authored plan-name style is silently dropped on Android.
                section.style?.elements?.get("plan_name")?.text_style
                    ?: section.style?.elements?.get("label")?.text_style
            ).let { PaywallTextPitch.pitched(it, "plan.name@$planVariant") }
            // The colours the Style tab authored for the plan name and the price, if any. The tile ink
            // (`resolvedTextColor`) is the default; it must not beat an authored colour.
            val planNameStyleColor = ((section.style?.elements?.get("plan_name")?.text_style
                ?: section.style?.elements?.get("label")?.text_style)?.color)?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
            val priceStyleColor = section.style?.elements?.get("price")?.text_style?.color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
            val priceStyle = StyleEngine.applyTextStyle(
                TextStyle(fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp),
                section.style?.elements?.get("price")?.text_style
            ).let { PaywallTextPitch.pitched(it, "plan.price@$planVariant") }
            val periodStyle = StyleEngine.applyTextStyle(
                TextStyle(fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f)),
                section.style?.elements?.get("period")?.text_style
            ).let { PaywallTextPitch.pitched(it, "plan.period@$planVariant") }
            // Console Style tab exposes `trial_label`; apply its authored text style
            // (mirrors priceStyle above). Color still resolved per selected/brand-accent
            // logic at the Text call site.
            // Base color = brand accent so an authored trial_label color wins when present
            // (applyTextStyle overrides base color only when the element style sets one),
            // matching iOS PlanCard + the console preview (getElementStyle spread after accent).
            // The trial and savings lines' colours (`PlanOfferColours`): the section's trial_text_color /
            // savings_text_color, else the paywall accent and green. A Style-tab trial_label colour still wins.
            val offerAccent = PaywallAccent.ctaHex(config) ?: ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"
            // the trial line on its card: `trial_text_color`, else the accent, darkened on a light card it fails on.
            fun trialHexOn(tile: String?): String =
                PlanOfferColours.resolve(section.data?.trial_text_color, null, offerAccent, tile, config.pageBackgroundHex()).trial
            // the savings line's colour on the card it sits on: `savings_text_color`, else the default that reads
            // at AA on [tile] (`PlanOfferColours`). It was #22C55E on every card, 2.3:1 on white.
            fun savingsHexOn(tile: String?): String =
                PlanOfferColours.resolve(null, section.data?.savings_text_color, offerAccent, tile, config.pageBackgroundHex()).savings

            // Badge styling
            // Device QA — default badge bg is the brand accent (matches iOS + the console editor
            // default), not the hardcoded green. Other accent defaults in this file use the same
            // accessor (e.g. selected-border/bg at :1595/:1597).
            // A solid colour or a linear gradient, resolved once for every badge on the section (`PaywallBadgeFill`).
            val badgeFill = PaywallBadgeFill.resolve(section.data?.badge_bg_color, section.data?.badge_gradient, ai.appdna.sdk.AppDNA.brandAccentHex)
            val badgeTxt = section.data?.badge_text_color?.let { parseHexColor(it) } ?: Color.White
            val badgeFontSize = (section.data?.badge_font_size ?: 11f).sp
            // Resolve the badge text style from the Style-tab element
            // `section.style.elements["badge"].text_style` FIRST (iOS PlanCard.badgeView
            // PlanCard.swift:30-32,:312 is badgeTextStyle-first for font/size/color/weight),
            // falling back to the flat badge_font_size + badge_text_color when the element
            // style is absent. Android previously read only the flat fields.
            val badgeTextStyle = StyleEngine.applyTextStyle(
                TextStyle(fontWeight = FontWeight.SemiBold, color = badgeTxt, fontSize = badgeFontSize),
                section.style?.elements?.get("badge")?.text_style,
            )
            // Device QA — badge border + leading icon were decoded (PaywallConfig.kt:312-314) but
            // dropped by BadgeView; iOS PlanCard.badgeView (:298-311/:332-335) renders both.
            val badgeBorderColor = section.data?.badge_border_color?.let { parseHexColor(it) }
            val badgeBorderWidth = section.data?.badge_border_width ?: 0f
            val badgeIcon = section.data?.badge_icon
            val badgeIconColorHex = section.data?.badge_text_color ?: "#FFFFFF"
            /** the `bottom_banner` strip: a hairline, then the badge icon and text across the card's bottom. iOS `PlanCard.bottomBanner`. */
            @Composable
            fun BottomBadgeBanner(badgeText: String, ink: Color, hairline: Color) {
                PaywallBottomBadgeBanner(
                    text = badgeText,
                    icon = badgeIcon,
                    fontSize = section.data?.badge_font_size ?: 13f,
                    textColor = section.data?.badge_text_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) } ?: ink,
                    fill = if (section.data?.badge_bg_color != null || (section.data?.badge_gradient?.stops?.size ?: 0) >= 2) badgeFill else null,
                    hairline = hairline,
                )
            }
            val badgeShapeStr = section.data?.badge_shape ?: "pill"
            // Mirror iOS PlanCard.swift:314-323 — console emits "rectangle"
            // as the iOS-native naming; keep "square" alias for back-compat.
            val badgeCorner = when (badgeShapeStr) {
                "square", "rectangle" -> RoundedCornerShape(2.dp)
                /*
                 * 6dp, not 4. iOS's `badgeShape` has returned
                 * `RoundedRectangle(cornerRadius: 6)` for `rounded` since it shipped
                 * (`PlanCard.swift:632`), so the same authored badge had a visibly tighter corner
                 * on Android. Two pixels, on the one element a paywall uses to say "most popular".
                 */
                "rounded" -> RoundedCornerShape(6.dp)
                // Notched-ribbon: rectangle with a triangular notch cut into the trailing
                // edge, matching the console PaywallPreview clipPath polygon
                // (0,0 → 100,0 → 92,50 → 100,100 → 0,100) and the iOS RibbonBadgeShape.
                "ribbon" -> androidx.compose.foundation.shape.GenericShape { size, _ ->
                    moveTo(0f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width * 0.92f, size.height / 2f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                else -> RoundedCornerShape(999.dp) // pill
            }
            // QA-R11 — default `top_right` to mirror iOS
            // `PlanCard.swift:259` (`cardStyle.badgePosition ?? "top_right"`).
            // Was `"inline"` which forced the badge inside the card body, on
            // top of the plan name and price.
            // The console writes HYPHENATED positions ("top-right" etc.) but the `when`
            // blocks below match UNDERSCORED constants, so an authored value hit the `else` (top-right)
            // while iOS's default hit top-LEFT — opposite corners. Normalize hyphen→underscore so
            // "top-left"/"top-center"/"top-right" route correctly and match iOS.
            val badgePosition = PaywallPlanBadge.cardPosition(section.data?.badge_position)
            // the badge as a full-width strip across the card's top: no straddle, no reserve above the card.
            val badgeIsBanner = badgePosition == "top_banner" || badgePosition == "bottom_banner"
            /** `bottom_banner`: the badge as a strip across the card's bottom, under a hairline (iOS `PlanCard.bottomBanner`). */
            val badgeIsBottomBanner = badgePosition == "bottom_banner"

            /** the `top_banner` badge: a strip the card's full width, in the badge's own fill and ink. The Card clips
             *  it to its shape, so it takes the card's top radius and keeps square bottom corners. iOS `PlanCard.topBanner`. */
            @Composable
            fun BadgeBanner(badgeText: String) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(PaywallPlanBadge.BANNER_TAG)
                        .then(PaywallBadgeFill.modifier(badgeFill, androidx.compose.ui.graphics.RectangleShape))
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = badgeText, style = badgeTextStyle, maxLines = 1)
                }
            }

            @Composable
            fun BadgeView(badgeText: String) {
                Row(
                    modifier = Modifier
                        .testTag(PaywallPlanBadge.TEST_TAG)
                        .then(PaywallBadgeFill.modifier(badgeFill, badgeCorner))
                        .then(
                            // Border only when both width>0 and a color is set (iOS PlanCard.swift:332-335).
                            if (badgeBorderWidth > 0f && badgeBorderColor != null)
                                Modifier.border(badgeBorderWidth.dp, badgeBorderColor, badgeCorner)
                            else Modifier,
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        // The badge's authored container style, applied OUTSIDE its own
                        // chrome so an authored border or padding surrounds it rather than
                        // replacing it.
                        .run { with(StyleEngine) { applyContainerStyle(elementStyle("badge")) } },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Leading badge icon (iOS PlanCard.swift:304-311): an SF Symbol / Material name
                    // (contains "." or "_") renders via IconView; anything else (emoji/glyph) via Text.
                    badgeIcon?.takeIf { it.isNotBlank() }?.let { icon ->
                        if (icon.contains(".") || icon.contains("_")) {
                            ai.appdna.sdk.core.IconView(
                                ref = ai.appdna.sdk.core.IconReference(
                                    library = "sf-symbols",
                                    name = icon,
                                    color = badgeIconColorHex,
                                    size = 11f,
                                ),
                                defaultSize = 11f,
                            )
                        } else {
                            Text(text = icon, color = badgeTxt, fontSize = badgeFontSize)
                        }
                    }
                    Text(
                        text = badgeText,
                        style = badgeTextStyle,
                    )
                }
            }

            // Pull all 5 plan-card show-flags
            // + selection styling colors from section.data. Mirrors iOS'
            // PlanCard rendering flags (PaywallConfig.swift:254-258).
            val showPlanIcons = section.data?.show_plan_icons ?: false
            val showPlanImages = section.data?.show_plan_images ?: false
            val showPlanSubtitles = section.data?.show_plan_subtitles ?: false
            val showPlanFeatures = section.data?.show_plan_features ?: false
            val showSavings = section.data?.show_savings ?: false
            val subtitlePosition = section.data?.subtitle_position ?: "below_price"
            val selectedTextColor = section.data?.selected_text_color?.let { parseHexColor(it) }
            val unselectedBorderColor = section.data?.unselected_border_color?.let { parseHexColor(it) }
            val unselectedBgColor = section.data?.unselected_bg_color?.let { parseHexColor(it) }
            /*
             * The same authored field as the line above, kept as its HEX so a renderer can
             * composite over the page and derive a readable label from the result.
             *
             * 🔴 Read HERE rather than inside the `when` branch that uses it. check:authorability
             * attributes every renderer read to its enclosing dispatch branch, and the matcher
             * treats the timeline branch as the owner of the unnamed default that follows it — so a
             * plans-section field read down there was reported against the timeline block type,
             * which has no such control, while the control it really has sat one attribution away.
             * Hoisting is the fix; regenerating the baseline would bury it.
             */
            /*
             * 🔴 The ink, not an assumed white. `composite("#FFFFFF", page, 0.1)` is the page
             * itself when the page IS white, so the unselected tile had no edge on a light paywall
             * — the screenshot showed the second plan as bare text with no card. Compositing the
             * READABLE ink gives a faint gray there and, on any dark page, `readable` returns
             * `#FFFFFF` and the result is byte-identical to what shipped.
             */
            val unselectedTileHex = section.data?.unselected_bg_color
                ?: PaywallTextDefaults.composite(
                    PaywallTextDefaults.readableHex(config.pageBackgroundHex()),
                    config.pageBackgroundHex(),
                    0.1,
                )
            // Drawn on an UNSELECTED card only (a selected one takes the card's ink), so it is read off that card.
            val trialStyle = StyleEngine.applyTextStyle(
                TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = parseHexColor(trialHexOn(unselectedTileHex))),
                section.style?.elements?.get("trial_label")?.text_style
            ).let { PaywallTextPitch.pitched(it, "plan.trial@$planVariant") }
            val customSelectedBorder = section.data?.selected_border_color?.let { parseHexColor(it) }
            val customSelectedBg = section.data?.selected_bg_color?.let { parseHexColor(it) }

            /*
             * The SELECTED tile, as a hex, derived the same way its unselected sibling is.
             *
             * 🔴 THE SELECTED CARD WAS THE ONE THAT DISAPPEARED, which is the inverse of the usual
             * failure and was sitting in a committed golden:
             * `src/test/snapshots/paywall_light_page_plans_vertical_stack.png` shows the selected
             * plan with NO NAME AND NO PRICE — only its grey description survived — while the
             * unselected plan beside it renders all three lines.
             *
             * Two assumptions stacked. The fill defaulted to `Color.White.copy(alpha = 0.16f)`,
             * which over a white page IS the page. And the text defaulted to `Color.Unspecified`,
             * which inherits the Activity's DARK-themed `onSurface` and so came out near-white.
             * White on white.
             *
             * The comment on `planTextColor` already argued this exact point — "the text can no
             * longer be left to the theme: on a white page a white label on a near-white tile is
             * exactly the 1:1 defect already fixed for the selected tile" — and then applied it to the UNSELECTED branch
             * only. One branch of one expression.
             *
             * A higher alpha than the unselected tile's 0.1 on purpose: the two must be
             * distinguishable from each other, not merely from the page. On any dark page
             * `readableHex` returns `#FFFFFF` and the composite is byte-identical to the white-16%
             * that shipped, so nothing that is live today moves.
             */
            /*
             * The plan CARD's fills, resolved once for both states (`PlanCardTile`, as iOS `PlanCard` and the console):
             * the selected card is the brand accent at 10% over the page, the unselected one WHITE at 10% over it.
             * The selected tile used to be the page's readable INK at 16% (grey on a white page) and the unselected
             * card the ink at 10%, so one document drew a grey selected plan here and an accent-tinted one on iOS.
             * `selectedTileHex` is what every arm judges selected text against, so it follows the same fill.
             */
            val cardTile = PlanCardTile.fills(
                section.data?.selected_bg_color, section.data?.unselected_bg_color,
                ai.appdna.sdk.AppDNA.brandAccentHex, config.pageBackgroundHex(),
            )
            val selectedTileHex = PlanCardTile.opaqueHex(cardTile.selected)
            /** The unselected CARD's tile as a hex (null over a gradient / image page), for its text. */
            val cardUnselectedTileHex = PlanCardTile.opaqueHex(cardTile.unselected)
            val cardUnselectedFill = PlanCardTile.color(cardTile.unselected)
            val cardSelectedFill = PlanCardTile.color(cardTile.selected)
            val cardUnselectedBorderDefault = StyleEngine.parseColor(PlanCardTile.UNSELECTED_BORDER_HEX).copy(alpha = PlanCardTile.UNSELECTED_BORDER_ALPHA)

            @Composable
            fun PlanCard(plan: PaywallPlan, planIdx: Int, modifier: Modifier = Modifier) {
                val isSelected = selectedPlanId == plan.id
                // Everything the card gives a plan, deliberately absent: no border, no
                // background, no badge, no subtitle, no selection control. Just the name and price
                // on one centred line.
                //
                // Still clickable and still calls `onPlanSelect` — the layout this exists for is one
                // prominent card with "or £4.99/month, cancel anytime" beneath it, and a caption you
                // cannot pick would be a different thing entirely. Selection shows as weight rather
                // than a control, because a radio circle is the card treatment this mode removes.
                // iOS parity: PlanCard.swift `textOnlyBody`.
                if ((plan.display_mode ?: "card") == "text_only") {
                    Text(
                        text = "${loc("plan.$planIdx.name", plan.displayName)} · ${loc("plan.$planIdx.price", plan.displayPrice)}",
                        fontSize = (plan.text_only_font_size ?: 13f).sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = plan.text_only_color?.let { StyleEngine.parseColor(it) } ?: Color(0xFF9CA3AF),
                        textAlign = TextAlign.Center,
                        modifier = modifier
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) {
                                role = Role.RadioButton
                                selected = isSelected
                            }
                            .clickable { onPlanSelect(plan.id) }
                            .padding(vertical = 6.dp),
                    )
                    return
                }
                val elevation = cardShadowElevation
                // PW-9: honor authored selected/unselected border + bg colors.
                val selectedBorderColor = customSelectedBorder ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                // iOS `PlanCard.unselectedBorder`: the authored colour, else grey at 30%, 1pt. This card drew no border.
                val unselectedBorder = unselectedBorderColor ?: cardUnselectedBorderDefault
                val selectedBg = customSelectedBg ?: cardSelectedFill
                /*
                 * COMPOSITED OVER THE PAGE, the way iOS does it and the way the contrast
                 * repair already reasons about it.
                 *
                 * `Color.White.copy(alpha = 0.1f)` is a TRANSLUCENT wash, and what it washes over
                 * here is this activity's Material surface — which is themed DARK whatever the
                 * page says. So one published document gave a near-white tile on iOS and a dark
                 * navy one on Android, and the text colour had to be hardcoded white to stay
                 * readable against a backdrop nobody authored.
                 *
                 * Compositing the same 10% white over the authored page yields an OPAQUE colour
                 * that follows the document, so both platforms now draw the same tile from the
                 * same JSON and the text colour can be derived rather than assumed.
                 *
                 * An authored `unselected_bg_color` still wins outright: 15 of 36 active plans
                 * sections on dev author one, and none of them changes.
                 */
                /*
                 * 🔴 The READABLE ink composited over the page, not an assumed white.
                 * `composite("#FFFFFF", page, 0.1)` returns the page itself when the page IS white,
                 * so this tile had no edge at all on a light paywall. Surfaced by
                 * `check:authorability` once its scans stopped reading comments as code, and it is
                 * the same defect the pill arm had. Byte-identical on any dark page, where
                 * `readable` returns `#FFFFFF` and the composite is the one that shipped.
                 */
                val unselectedBg = unselectedBgColor ?: cardUnselectedFill
                /*
                 * PW-9: text color flips when selected if author provided one.
                 *
                 * And when the author provided NONE it follows the TILE, on both states.
                 * Both branches used to be `Color.Unspecified`, which inherits the Activity's
                 * DARK-themed `onSurface` and so comes out near-white.
                 *
                 * 🔴 THIS IS THE SHARED CARD, so that one expression reached five arms —
                 * `grid`, `mini_cards`, `horizontal_scroll`, `carousel_cards` and `single_hero`.
                 * Recorded on a `#FFFFFF` page, `grid` drew "Monthly $9.99" and "Annual $49.99" in
                 * white on a near-white card; only the grey descriptions were legible. Earlier
                 * fixes swept the SECTIONS and the dispatch arms, and this card sat between them: it is
                 * not a section and it is not an arm.
                 *
                 * The selected tile here is the ACCENT at 10% over the page — this card's own fill,
                 * not the dispatch's `selectedTileHex` — so the ink is judged against that. On any
                 * dark page `readable` returns `#FFFFFF`, which is what `Color.Unspecified`
                 * resolved to there, so nothing that ships today moves.
                 */
                val resolvedTextColor = if (isSelected) {
                    selectedTextColor ?: PaywallTextDefaults.readable(selectedTileHex)
                } else {
                    PaywallTextDefaults.readable(cardUnselectedTileHex)
                }
                // Room for the straddling badge, above the card rather than inside it (iOS `PlanCard`'s top padding).
                val badgeReservedTop = if (plan.badge != null && badgePosition != "inline" && !badgeIsBanner) {
                    maxOf(12f, ((section.data?.badge_font_size ?: 11f) + 8f) / 2f + 2f).dp
                } else 0.dp
                Box(modifier = modifier.padding(top = badgeReservedTop)) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .planSelectionAnimation(config.animation?.plan_selection_animation, isSelected)
                        .then(
                            when {
                                isSelected -> PlanBorderWidth.border(PlanBorderWidth.width(section.data, true), selectedBorderColor, cardShape)
                                unselectedBorder != null -> PlanBorderWidth.border(PlanBorderWidth.width(section.data, false), unselectedBorder, cardShape)
                                else -> Modifier
                            }
                        )
                        // Radio-button role + selected
                        // semantics so TalkBack reads "Selected, <plan name>" matching
                        // iOS SwiftUI Button + isSelected in PaywallRenderer.swift:2131.
                        // Was bare Card → "Card" with no selection state.
                        .semantics(mergeDescendants = true) {
                            role = Role.RadioButton
                            selected = isSelected
                        }
                        .then(if (cardHeight != null) Modifier.heightIn(min = cardHeight) else Modifier)
                        .clickable { onPlanSelect(plan.id) },
                    shape = cardShape,
                    elevation = CardDefaults.cardElevation(defaultElevation = elevation),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) selectedBg else unselectedBg,
                    ),
                ) {
                  // the border sits OUTSIDE card_padding (the console's border-box card): 2 selected, 1 when a border is drawn.
                  Column(modifier = Modifier.fillMaxWidth().padding(PlanCardBorderBox.inset(isSelected, drawn = isSelected || unselectedBorder != null, data = section.data).dp)) {
                    if (badgeIsBanner && !badgeIsBottomBanner) PaywallPlanBadge.text(plan.badge)?.let { BadgeBanner(loc("plan.$planIdx.badge", it)) }
                    // The content and, in its own trailing column, the selection circle: the name wraps
                    // before it reaches the circle, as on iOS and the vertical stack.
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(cardPad),
                        // `trailing_stacked`: the price column tops out with the plan's name, as the console's `items-start` row draws it.
                        verticalAlignment = if (PaywallPurchaseElements.planRowAlignment(section.data?.price_layout) == "top") Alignment.Top else Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            // PW-9: optional plan icon (top of card; iOS SF
                            // Symbol rendered via IconView). Resolved from
                            // plan.icon when show_plan_icons flag is true.
                            if (showPlanIcons && !plan.icon.isNullOrBlank()) {
                                ai.appdna.sdk.core.IconView(
                                    ref = ai.appdna.sdk.core.IconReference(
                                        library = "material",
                                        name = plan.icon,
                                        size = 24f,
                                    ),
                                )
                                Spacer(Modifier.height(8.dp))
                            }

                            // PW-9: optional plan image (above name; iOS path).
                            if (showPlanImages && !plan.image_url.isNullOrBlank()) {
                                ai.appdna.sdk.core.NetworkImage(
                                    url = plan.image_url,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(80.dp),
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                )
                                Spacer(Modifier.height(8.dp))
                            }

                            // PW-12 — `plan.displayName` mirrors iOS' computed
                            // `label ?? name` accessor; respect resolvedTextColor.
                            // a PACK leads with its count, large, and its unit.
                            val packQty = plan.packQuantity
                            if (packQty != null) {
                                PlanPackHeader(
                                    quantity = packQty,
                                    unit = loc("plan.$planIdx.unit_label", plan.unit_label?.takeIf { it.isNotBlank() } ?: plan.displayName),
                                    color = PlanTextInk.resolve(isSelected, selectedTextColor, planNameStyleColor, resolvedTextColor),
                                )
                            } else {
                              // An `inline` badge sits BESIDE the name, as iOS `PlanCard` draws it (`HStack(name, badge)`).
                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                // this plan's own name type merged over the section style; its colour wins.
                                // under it, the section's name type for this card's selection state.
                                val planLabel = PaywallPurchaseElements.planLabelLook(plan, PaywallPurchaseElements.planNameState(section.looks, isSelected))
                                Text(
                                    text = loc("plan.$planIdx.name", plan.displayName),
                                    style = planLabel?.let { lk ->
                                        planNameStyle.merge(TextStyle(
                                            fontSize = lk.size?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                                            fontWeight = lk.weight?.let { FontWeight(it) },
                                        ))
                                    } ?: planNameStyle,
                                    // The selected colour (when selected and set), else the Style tab's
                                    // plan-name colour, else the tile ink. `resolvedTextColor` alone beat the style.
                                    color = planLabel?.color?.let { parseHexColor(it) }
                                        ?: PlanTextInk.resolve(isSelected, selectedTextColor, planNameStyleColor, resolvedTextColor),
                                    modifier = planNameElementModifier.weight(1f, fill = false).testTag(PaywallPurchaseElements.TAG_PLAN_NAME),
                                )
                                if (badgePosition == "inline") plan.badge?.let { BadgeView(loc("plan.$planIdx.badge", it)) }
                              }
                            }

                            // PW-9: subtitle above price if `subtitle_position == "above_price"`.
                            if (showPlanSubtitles && subtitlePosition == "above_price" && !plan.description.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                // A coloured pill when the product authored
                                // one, plain text otherwise. `wrapContentWidth` is what makes it
                                // hug its text and read as a badge rather than a full-width banner.
                                val descBadge = plan.description_badge?.takeIf { it.enabled == true }
                                if (descBadge != null) {
                                    Text(
                                        text = loc("plan.$planIdx.description", plan.description),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = descBadge.text_color?.let { parseHexColor(it) } ?: Color.White,
                                        modifier = Modifier
                                            .wrapContentWidth()
                                            .background(
                                                descBadge.bg_color?.let { parseHexColor(it) } ?: parseHexColor("#15803D"),
                                                RoundedCornerShape((descBadge.corner_radius ?: 6f).dp),
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                } else {
                                    // The plan's own subtitle type wins over the section
                                    // style, for the same reason the price colour does. Alignment
                                    // needs `fillMaxWidth` as well as `textAlign`: without a width
                                    // to align WITHIN, a centred subtitle stays left-hugging and
                                    // only its wrapped second line moves, which reads as a bug.
                                    // iOS parity: PlanCard.swift `planSubtitleView`.
                                    Text(
                                        text = loc("plan.$planIdx.description", plan.description),
                                        fontSize = (plan.subtitle_font_size ?: 12f).sp,
                                        style = PaywallTextPitch.local("plan.subtitle"),
                                        color = plan.subtitle_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                                            ?: resolvedTextColor.takeIf { it != Color.Unspecified } ?: Color.Gray,
                                        textAlign = when (plan.subtitle_align) {
                                            "center" -> TextAlign.Center
                                            "right" -> TextAlign.End
                                            else -> TextAlign.Start
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            // PW-12 — `plan.displayPrice` mirrors `price_display ?? price`.
                            // Round-MZ — render struck original_price_display beside the price
                            // (mirrors iOS PlanCard.swift Row-2). strikethrough_color is section-level.
                            // Authored strikethrough size/gap, and the
                            // price_layout preset. Defaults reproduce the previous rendering
                            // exactly, so unauthored paywalls are unchanged.
                            val strikeColor = section.data?.strikethrough_color?.let { parseHexColor(it) }
                                ?: parseHexColor("#9CA3AF")
                            val strikeSize = (section.data?.strikethrough_font_size ?: 12f).sp
                            val strikeGap = (section.data?.strikethrough_gap ?: 4f).dp
                            val struck = plan.original_price_display?.takeIf { it.isNotBlank() }
                            val chargedTotal = plan.price_total_display?.takeIf { it.isNotBlank() }
                            // This plan's own price colour beats BOTH the section's price
                            // style and the selected/unselected text colour. Section styling paints
                            // every plan the same; the point of the field is to make one tier's
                            // price stand out, so anything that could override it would defeat it.
                            // iOS parity: PlanCard.swift `planPriceColor`.
                            // Then the selected colour, then the Style tab's price colour, then the tile ink.
                            val planPriceColor = plan.price_color?.takeIf { it.isNotBlank() }
                                ?.let { StyleEngine.parseColor(it) }
                                ?: PlanTextInk.resolve(isSelected, selectedTextColor, priceStyleColor, resolvedTextColor)

                            if (PaywallPurchaseElements.isTrailingStackedPrice(section.data?.price_layout)) {
                                // `trailing_stacked`: drawn at the row's trailing edge, before the circle.
                            } else if ((section.data?.price_layout ?: "inline") == "headline_stacked") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = loc("plan.$planIdx.price", plan.displayPrice),
                                            style = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                            color = planPriceColor,
                                            modifier = priceElementModifier,
                                        )
                                        Spacer(Modifier.width(2.dp))
                                    // The period, small beside the price. See the note
                                    // below the branch.
                                    // `displayPeriod`, not `period`: an authored period wins,
                                    // and a plan that authored none now reads the STORE's, phrased
                                    // in the device's language instead of drawing nothing.
                                    plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            text = loc("plan.$planIdx.period", it),
                                            // The period follows the TILE, like the price does.
                                            // `periodStyle`'s own default is white at 70%, which assumes a
                                            // dark tile; on the selected tile — light, once the tiles were aligned —
                                            // that is white-on-white. Measured on a device: the period was
                                            // absent from the selected tile while rendering fine on the
                                            // unselected one beside it. Mirrors iOS `.opacity(0.7)`.
                                            color = if (resolvedTextColor != Color.Unspecified) {
                                                resolvedTextColor.copy(alpha = 0.7f)
                                            } else {
                                                Color.Unspecified
                                            },
                                            style = periodStyle,
                                            modifier = periodElementModifier,
                                        )
                                    }
                                    }
                                    if (struck != null || chargedTotal != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(strikeGap),
                                        ) {
                                            struck?.let {
                                                Text(
                                                    text = it,
                                                    fontSize = strikeSize,
                                                    style = PaywallTextPitch.local("plan.strikethrough"),
                                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                                                    color = strikeColor,
                                                )
                                            }
                                            chargedTotal?.let {
                                                Text(text = it, fontSize = strikeSize, style = PaywallTextPitch.local("plan.strikethrough"), color = resolvedTextColor)
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(strikeGap),
                                ) {
                                    struck?.let {
                                        Text(
                                            text = it,
                                            fontSize = strikeSize,
                                            style = PaywallTextPitch.local("plan.strikethrough"),
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                                            // Unset strikethrough_color defaults to #9CA3AF to match
                                            // iOS PlanCard.swift + PaywallPreview.tsx.
                                            color = strikeColor,
                                        )
                                    }
                                    Text(
                                        text = loc("plan.$planIdx.price", plan.displayPrice),
                                        style = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                        modifier = priceElementModifier,
                                        color = planPriceColor,
                                    )
                                    // The period, small beside the price. See the note
                                    // below the branch.
                                    plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                                        Text(
                                            text = loc("plan.$planIdx.period", it),
                                            // The period follows the TILE, like the price does.
                                            // `periodStyle`'s own default is white at 70%, which assumes a
                                            // dark tile; on the selected tile — light, once the tiles were aligned —
                                            // that is white-on-white. Measured on a device: the period was
                                            // absent from the selected tile while rendering fine on the
                                            // unselected one beside it. Mirrors iOS `.opacity(0.7)`.
                                            color = if (resolvedTextColor != Color.Unspecified) {
                                                resolvedTextColor.copy(alpha = 0.7f)
                                            } else {
                                                Color.Unspecified
                                            },
                                            style = periodStyle,
                                            modifier = periodElementModifier,
                                        )
                                    }
                                }
                            }
                            // the per-unit price, in the drawn price's own currency ("$0.67 each").
                            PlanPack.perUnitLine(plan.perUnitPrice, loc("plan.$planIdx.per_unit_format", plan.per_unit_format ?: PlanPack.DEFAULT_PER_UNIT_FORMAT))?.let {
                                PlanPerUnitLine(it, resolvedTextColor)
                            }
                            /*
                             * 🔴 The standalone `plan.period` line is BACK, because all
                             * three reasons for dropping it have stopped being true.
                             *
                             * An earlier pass removed it "to match iOS PlanCard, which never renders
                             * plan.period", because "the console preview omits it", and because
                             * "`period` isn't authored via the console (not in PlanSchema)". Each
                             * was accurate at the time. Now iOS renders it beside the price,
                             * `PaywallPreview.tsx` draws it, and `PlanSchema` carries the field
                             * with a control in the paywall editor.
                             *
                             * Deleting a renderer to match the platform that had the gap is how a
                             * field ends up dead on all four surfaces: the removal was correct
                             * parity work and the wrong direction. Production carries 0 periods
                             * across 81 plans, so nothing authored changes today.
                             */
                            // The note that used to live here read: drop the standalone line to match
                            // iOS PlanCard, which never renders plan.period (PlanCard.swift:27-29
                            // defines only an unused periodTextStyle) and the console preview,
                            // which omits it. `period` isn't authored via the console (not in
                            // PlanSchema; billing_period is folded into price_display), so a
                            // non-console publisher setting `period` previously got a divergent
                            // extra line here. periodStyle is still used by other layouts.

                            // Round-MZ — post-price block order mirrors iOS PlanCard.swift:
                            // trial → subtitle(below) → divider → savings → features.
                            // Was subtitle → features → savings → trial (divergent).

                            // PW-12 — `plan.trialLabel` shows trial copy if present
                            // (computed from `trial?.label ?? trial_duration`).
                            plan.trialLabel?.takeIf { it.isNotBlank() }?.let { trialText ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = loc("plan.$planIdx.trial", trialText),
                                    style = trialStyle,
                                    modifier = trialElementModifier,
                                    // When selected the trial matches name/price (authored selected_text_color,
                                    // else default primary). When unselected, defer to trialStyle.color —
                                    // which is the authored trial_label color, or the brand-accent base —
                                    // so an authored color wins (iOS + preview parity).
                                    color = if (isSelected) (selectedTextColor ?: Color.Unspecified) else Color.Unspecified,
                                )
                            }

                            // PW-9: subtitle below price (default position).
                            if (showPlanSubtitles && subtitlePosition != "above_price" && !plan.description.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                // A coloured pill when the product authored
                                // one, plain text otherwise. `wrapContentWidth` is what makes it
                                // hug its text and read as a badge rather than a full-width banner.
                                val descBadge = plan.description_badge?.takeIf { it.enabled == true }
                                if (descBadge != null) {
                                    Text(
                                        text = loc("plan.$planIdx.description", plan.description),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = descBadge.text_color?.let { parseHexColor(it) } ?: Color.White,
                                        modifier = Modifier
                                            .wrapContentWidth()
                                            .background(
                                                descBadge.bg_color?.let { parseHexColor(it) } ?: parseHexColor("#15803D"),
                                                RoundedCornerShape((descBadge.corner_radius ?: 6f).dp),
                                            )
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                } else {
                                    // The plan's own subtitle type wins over the section
                                    // style, for the same reason the price colour does. Alignment
                                    // needs `fillMaxWidth` as well as `textAlign`: without a width
                                    // to align WITHIN, a centred subtitle stays left-hugging and
                                    // only its wrapped second line moves, which reads as a bug.
                                    // iOS parity: PlanCard.swift `planSubtitleView`.
                                    Text(
                                        text = loc("plan.$planIdx.description", plan.description),
                                        fontSize = (plan.subtitle_font_size ?: 12f).sp,
                                        style = PaywallTextPitch.local("plan.subtitle"),
                                        color = plan.subtitle_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                                            ?: resolvedTextColor.takeIf { it != Color.Unspecified } ?: Color.Gray,
                                        textAlign = when (plan.subtitle_align) {
                                            "center" -> TextAlign.Center
                                            "right" -> TextAlign.End
                                            else -> TextAlign.Start
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            // Round-MZ — per-plan divider between price/subtitle and
                            // savings/features (mirrors iOS PlanCard.swift:150-155,
                            // default #E5E7EB). Decoded + editable + previewed; was
                            // silently dropped here.
                            if (section.data?.show_divider == true) {
                                Spacer(Modifier.height(2.dp))
                                Divider(color = section.data?.divider_color?.let { parseHexColor(it) } ?: parseHexColor("#E5E7EB"))
                                Spacer(Modifier.height(2.dp))
                            }

                            // PW-9: per-plan savings text (typically "Save 20%").
                            // Mirror iOS PlanCard.swift:152 — base green is
                            // #22C55E (Tailwind green-500), flipping to
                            // selectedTextColor when the plan is selected so
                            // it stays readable against custom selected_bg.
                            if (showSavings && !plan.savings_text.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                val savingsColor = if (isSelected && selectedTextColor != null) {
                                    selectedTextColor
                                } else {
                                    parseHexColor(savingsHexOn(if (isSelected) selectedTileHex else unselectedTileHex))
                                }
                                Text(
                                    text = loc("plan.$planIdx.savings", plan.savings_text),
                                    fontSize = 12.sp,
                                    style = PaywallTextPitch.local("plan.savings"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = savingsColor,
                                )
                            }

                            // PW-9: per-plan feature checkmark list.
                            if (showPlanFeatures && !plan.features.isNullOrEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                // Checkmark color matches iOS PlanCard.swift:162
                                // `Color(hex: "#6366F1")` (indigo). When the plan is
                                // selected and the host configured a custom
                                // selectedTextColor, iOS uses that color for the
                                // checkmark to keep contrast against the selected
                                // background — mirrored here via resolvedTextColor.
                                // Was hardcoded #10B981 (emerald green) which
                                // diverged visibly from iOS at default theme.
                                val featureCheckColor = if (isSelected && resolvedTextColor != Color.Unspecified) {
                                    resolvedTextColor
                                } else {
                                    ai.appdna.sdk.AppDNA.brandAccentColor()
                                }
                                plan.features.forEachIndexed { fIdx, feature ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = "✓ ", color = featureCheckColor, fontSize = 13.sp)
                                        Text(
                                            text = loc("plan.$planIdx.feature.$fIdx", feature),
                                            style = PaywallTextPitch.pitched(StyleEngine.applyTextStyle(
                                                TextStyle(fontSize = 13.sp, color = resolvedTextColor),
                                                planFeatureTextStyle,
                                            ), "plan.feature"),
                                            modifier = planFeatureElementModifier,
                                        )
                                    }
                                    Spacer(Modifier.height(2.dp))
                                }
                            }

                        }
                        if (PaywallPurchaseElements.isTrailingStackedPrice(section.data?.price_layout)) {
                            PaywallTrailingStackedPrice(
                                price = loc("plan.$planIdx.price", plan.displayPrice),
                                period = plan.displayPeriod?.takeIf { it.isNotBlank() }?.let { loc("plan.$planIdx.period", it) },
                                struck = plan.original_price_display?.takeIf { it.isNotBlank() },
                                struckColor = section.data?.strikethrough_color?.let { parseHexColor(it) } ?: parseHexColor("#9CA3AF"),
                                priceStyle = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                priceColor = plan.price_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                                    ?: PlanTextInk.resolve(isSelected, selectedTextColor, priceStyleColor, resolvedTextColor),
                                periodColor = if (resolvedTextColor != Color.Unspecified) resolvedTextColor.copy(alpha = 0.7f) else Color.Unspecified,
                            )
                        }
                        // a pack card shows its selection by its border and tint alone (iOS parity).
                        if (plan.packQuantity == null) {
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) (selectedTextColor ?: selectedBorderColor) else (unselectedBorder ?: Color.Gray.copy(alpha = 0.5f)),
                                modifier = Modifier.padding(start = 12.dp).size(24.dp).testTag(PLAN_SELECTION_CIRCLE_TAG),
                            )
                        }
                    }
                    if (badgeIsBottomBanner) PaywallPlanBadge.text(plan.badge)?.let {
                        BottomBadgeBanner(loc("plan.$planIdx.badge", it), resolvedTextColor,
                            (if (isSelected) selectedBorderColor else (unselectedBorder ?: Color.Gray.copy(alpha = 0.3f))).copy(alpha = 0.6f))
                    }
                  }
                }
                        // The badge straddles the card's top edge, half above and half on it. A sibling of
                        // the Card, because the Card clips its content to its shape. iOS `PlanCard` overlays
                        // it and offsets it by half its height, as here.
                        plan.badge?.let { badge ->
                            if (badgePosition != "inline" && !badgeIsBanner) {
                                val alignment = when (badgePosition) {
                                    "top_left" -> Alignment.TopStart
                                    "top_center" -> Alignment.TopCenter
                                    else -> Alignment.TopEnd // top_right default
                                }
                                // iOS uses badge_font + vertical_padding (4+4=8)
                                // / 2 as the offset. Mirror with badge font size
                                // + 8dp total vertical padding.
                                val badgeOverhang = ((section.data?.badge_font_size ?: 11f) + 8f) / 2f
                                Box(
                                    modifier = Modifier
                                        .align(alignment)
                                        .offset(y = (-badgeOverhang).dp)
                                        .padding(horizontal = 8.dp),
                                ) {
                                    BadgeView(loc("plan.$planIdx.badge", badge))
                                }
                            }
                        }
                }
            }

            Column(modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } }) {
                when (PaywallMorePlans.shownStyle(displayStyle, morePlansLabel)) {
                    "horizontal_scroll", "carousel" -> {
                        // Horizontally scrollable plan cards — neighbours PEEK at both edges
                        // (48dp content padding), which is what distinguishes this style from
                        // `carousel_cards` below.
                        val pagerState = rememberPagerState(
                            initialPage = plans.indexOfFirst { it.id == selectedPlanId }.coerceAtLeast(0),
                            pageCount = { plans.size }
                        )
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 48.dp),
                            pageSpacing = cardGap,
                        ) { planIdx ->
                            PlanCard(plan = plans[planIdx], planIdx = planIdx, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    "carousel_cards" -> {
                        /*
                         * SNAP-PAGED CARDS, the next one peeking, as the console previews them.
                         *
                         * `carousel_cards` has its own arm (it used to share `horizontal_scroll`'s, so the two Console
                         * choices drew identically on Android). Each card is 80% of the column, so the next plan shows
                         * at the edge ([PaywallCarouselLook]); page dots draw only when `show_page_dots` is authored
                         * (owner decision), and when they do they read off the PAGE rather than assuming a dark backdrop.
                         */
                        val pagerState = rememberPagerState(
                            initialPage = plans.indexOfFirst { it.id == selectedPlanId }.coerceAtLeast(0),
                            pageCount = { plans.size }
                        )
                        // Each card is 80% of the column (at least 200), so the next card peeks at the edge, as the
                        // console previews it: a `name_row` card sits at the leading edge, a stacked card in the middle.
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val carousel = PaywallCarouselLook.resolve(maxWidth.value, PaywallPurchaseElements.carouselCardLayout(section.data))
                        // Room after the last card too, so EVERY page, the last one included, rests at its snap position
                        // (a name_row row's last card at the leading edge, as iOS draws it); without it the last card
                        // stopped hanging off the trailing edge.
                        val (padLead, padTrail) = PaywallCarouselLook.contentPadding(maxWidth.value, carousel)
                        HorizontalPager(
                            state = pagerState,
                            pageSpacing = cardGap,
                            pageSize = androidx.compose.foundation.pager.PageSize.Fixed(carousel.pageWidth.dp),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = padLead.dp, end = padTrail.dp),
                            modifier = Modifier.testTag(PaywallCarouselLook.TAG),
                        ) { planIdx ->
                            if (PaywallPurchaseElements.carouselCardLayout(section.data) == "name_row") {
                                val p = plans[planIdx]
                                PaywallNameRowPlanCard(
                                    name = loc("plan.$planIdx.name", p.displayName),
                                    description = p.description?.takeIf { it.isNotBlank() }?.let { loc("plan.$planIdx.description", it) },
                                    imageUrl = p.image_url, icon = p.icon, selected = p.id == selectedPlanId,
                                    cfg = section.data, pageHex = config.pageBackgroundHex(),
                                    nameSize = section.style?.elements?.get("label")?.text_style?.font_size?.toFloat(),
                                    nameLine = section.style?.elements?.get("label")?.text_style.let { ls ->
                                        nameRowNameLine(labelStyled = ls != null, labelLineHeight = ls?.line_height) },
                                    onClick = { onPlanSelect(p.id) },
                                )
                            } else {
                            PlanCard(plan = plans[planIdx], planIdx = planIdx, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        }
                        if (plans.size > 1 && section.data?.show_page_dots == true) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().testTag(PaywallCarouselLook.DOTS_TAG),
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                repeat(plans.size) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (idx == pagerState.currentPage) planInk else planSubtleInk),
                                    )
                                }
                            }
                        }
                    }
                    "segmented_toggle", "segmented" -> {
                        // Mirror iOS PaywallRenderer.swift:1762-1783 — native
                        // segmented control followed by a price line for the
                        // currently-selected plan. Material3 SingleChoice
                        // SegmentedButtonRow is the Compose analogue of
                        // Picker(.segmented).
                        val selectedIdx = plans.indexOfFirst { it.id == selectedPlanId }
                            .coerceAtLeast(0)
                        val selectedPlan = plans.getOrNull(selectedIdx)
                        // QA-R7 — explicit SegmentedButton colors so
                        // the active segment doesn't fall back to
                        // `MaterialTheme.colorScheme.primary` (the M3 default
                        // purple `#D0BCFF` / `#6750A4`). iOS uses
                        // `Picker(.segmented)` with the iOS-canonical indigo
                        // `#6366F1` for the active fill. Authored
                        // `selected_bg_color` / `selected_border_color` win.
                        val segActiveBg = customSelectedBg ?: ai.appdna.sdk.AppDNA.brandAccentColor().copy(alpha = 0.2f)
                        val segActiveBorder = customSelectedBorder ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                        val segInactiveBg = unselectedBgColor ?: Color.Transparent
                        /*
                         * BOTH halves, read off what they are actually drawn on.
                         *
                         * The inactive half's border and label were white, and on a `#FFFFFF` page
                         * the capture showed one segment and an empty rectangle where the author's
                         * second plan should be.
                         *
                         * 🔴 The ACTIVE half was white too, and white was wrong there as well —
                         * `segActiveBg` is the brand accent at 20%, which over a light page is a
                         * pale lavender, not a solid fill. The first fixed capture showed "Annual"
                         * correctly and "Monthly" still legible only by its antialiasing. So the
                         * active label is read off the composited ACTIVE TILE rather than off the
                         * page, which gives white on a dark paywall and ink on a light one.
                         */
                        val segInactiveBorder = unselectedBorderColor ?: planSubtleInk.copy(alpha = 0.2f)
                        val segActiveBgHex = section.data?.selected_bg_color
                        val segActiveText = selectedTextColor ?: PaywallTextDefaults.readable(
                            PaywallTextDefaults.composite(
                                segActiveBgHex ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"),
                                config.pageBackgroundHex(),
                                // An authored fill is opaque; the default is the accent at 20%.
                                if (segActiveBgHex != null) 1.0 else 0.2,
                            ),
                        )
                        val segInactiveText = planInk.copy(alpha = 0.7f)
                        /*
                         * each plan's badge, centred over its own segment in a row above the
                         * control (`PaywallPlanBadge` "above_segment"), the shape iOS has to use because
                         * `Picker(.segmented)` holds only a title. The slots are equal width, as the
                         * segments are. A paywall whose plans carry no badge has no row.
                         */
                        if (plans.any { PaywallPlanBadge.text(it.badge) != null }) {
                            Row(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                                plans.forEachIndexed { planIdx, plan ->
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        PaywallPlanBadge.text(plan.badge)?.let { BadgeView(loc("plan.$planIdx.badge", it)) }
                                    }
                                }
                            }
                        }
                        /*
                         * The section's colour keys draw the custom capsule control iOS draws for them (a sliding pill on
                         * a track, no check mark); with none set, the Material segmented row as before, without its check
                         * mark (iOS's native picker draws none). `segmented_width: hug` sizes either to its names, centred.
                         */
                        val segLook = PaywallSegmentedLook.resolve(section.data, ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")
                        val segHug = PaywallPurchaseElements.segmentedWidth(section.data) == "hug"
                        // `segment_contents: full`: a card per segment with its price, trial and savings (iOS same).
                        val segFull = PaywallSegmentContents.isFull(section.data)
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (segFull) {
                            PaywallSegmentedFullRow(
                                plans = plans, selectedIndex = selectedIdx, onSelect = { onPlanSelect(plans[it].id) },
                                cfg = section.data, loc = { k, v -> loc(k, v) }, pageBackgroundHex = config.pageBackgroundHex(),
                                accentHex = ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1",
                            )
                        } else if (segLook.custom) {
                            PaywallSegmentedCapsule(
                                names = plans.mapIndexed { planIdx, plan -> loc("plan.$planIdx.name", plan.displayName) },
                                selectedIndex = selectedIdx,
                                onSelect = { onPlanSelect(plans[it].id) },
                                look = segLook,
                                pageBackgroundHex = config.pageBackgroundHex(),
                                hug = segHug,
                                height = PaywallPurchaseElements.segmentedSize(section.data).first,
                                fontSize = PaywallPurchaseElements.segmentedSize(section.data).second,
                                segmentPadding = PaywallPurchaseElements.segmentedPadding(PaywallSectionLooks.of(section)),
                                nameWeight = PaywallPurchaseElements.segmentedFontWeight(PaywallSectionLooks.of(section)),
                            )
                        } else {
                        SingleChoiceSegmentedButtonRow(
                            modifier = if (segHug) Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max) else Modifier.fillMaxWidth(),
                        ) {
                            plans.forEachIndexed { planIdx, plan ->
                                SegmentedButton(
                                    selected = selectedPlanId == plan.id,
                                    onClick = { onPlanSelect(plan.id) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = planIdx,
                                        count = plans.size,
                                    ),
                                    // No check mark before the selected name: Material's default icon, which iOS's
                                    // native picker and the console never draw, and which pushed the name aside.
                                    icon = {},
                                    colors = SegmentedButtonDefaults.colors(
                                        activeContainerColor = segActiveBg,
                                        activeBorderColor = segActiveBorder,
                                        activeContentColor = segActiveText,
                                        inactiveContainerColor = segInactiveBg,
                                        inactiveBorderColor = segInactiveBorder,
                                        inactiveContentColor = segInactiveText,
                                    ),
                                ) {
                                    Text(
                                        text = loc("plan.$planIdx.name", plan.displayName),
                                        fontSize = 13.sp,
                                        style = PaywallTextPitch.local("plan.name@segmented_toggle"),
                                        maxLines = 1,
                                        // Compose defaults overflow to Clip, which cuts a long price MID-GLYPH
                                        // with no indication anything is missing. Ellipsis at least tells the
                                        // reader the value is truncated.
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        }
                        }
                        // `show_selected_price: false` leaves the price to the page's own text (iOS same).
                        selectedPlan?.takeIf { !segFull && section.data?.segmented?.show_selected_price != false }?.let { sp ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = loc("plan.$selectedIdx.price", sp.displayPrice) +
                                    (sp.displayPeriod?.let { " / ${loc("plan.$selectedIdx.period", it)}" } ?: ""),
                                style = priceStyle,
                                // The section's price colour, else the ink readable on the page (`PaywallSegmentedPriceInk`, as iOS and
                                // the console): `priceStyle`'s base is white, which other arms override where they draw.
                                color = parseHexColor(PaywallSegmentedPriceInk.hex(
                                    section.style?.elements?.get("price")?.text_style?.color, config.pageBackgroundHex(),
                                )),
                                modifier = Modifier.fillMaxWidth().testTag(SEGMENTED_PRICE_LINE_TAG),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    "pill_selector" -> {
                        // Mirror iOS PaywallRenderer.swift:1736-1759 — horizontal
                        // ScrollView so 4+ pills stay readable (previously each
                        // pill was `.weight(1f)` and compressed to unreadable
                        // widths). Each chip sizes to its content.
                        val pillScrollState = rememberScrollState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(pillScrollState)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(cardGap),
                        ) {
                            plans.forEachIndexed { planIdx, plan ->
                                val isSelected = selectedPlanId == plan.id
                                Box(
                                    modifier = Modifier
                                        .clip(cardShape)
                                        /*
                                         * The unselected pill, READ OFF THE PAGE.
                                         *
                                         * Both of these were white: the tile at 10% and the border
                                         * at 30%, which over a WHITE page is a pill that is not
                                         * there at all — no fill, no outline, just its label. The
                                         * vertical_stack tile already composites and
                                         * this arm is a separate implementation that did not, the
                                         * same split that once hid authored borders and the period.
                                         *
                                         * On a dark page both are byte-identical to what they were.
                                         */
                                        .background(
                                            if (isSelected) ai.appdna.sdk.AppDNA.brandAccentColor()
                                            else (unselectedTileHex?.let { StyleEngine.parseColor(it) }
                                                ?: Color.White.copy(alpha = 0.1f)),
                                            cardShape,
                                        )
                                        .border(
                                            if (isSelected) 0.dp else 1.dp,
                                            if (isSelected) Color.Transparent
                                            else PaywallTextDefaults.subtleOnPage(config.pageBackgroundHex()),
                                            cardShape,
                                        )
                                        .clickable { onPlanSelect(plan.id) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    /*
                                     * 🔴 The label, read off the PILL rather than
                                     * assumed. `planNameStyle` and `priceStyle` default to white,
                                     * which is right on the accent-filled selected pill and wrong
                                     * on the unselected one the moment the page is light: the first
                                     * screenshot after the tile became visible showed "Annual BBB"
                                     * as white on near-white, legible only by its antialiasing.
                                     * The selected pill keeps white, because its fill is the brand
                                     * accent whatever the page is.
                                     */
                                    val pillTextColor =
                                        if (isSelected) (selectedTextColor ?: Color.White)
                                        else PaywallTextDefaults.readable(unselectedTileHex)
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = loc("plan.$planIdx.name", plan.displayName),
                                            style = planNameStyle.copy(fontSize = 14.sp, color = pillTextColor),
                                            modifier = planNameElementModifier,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = loc("plan.$planIdx.price", plan.displayPrice),
                                            style = priceStyle.copy(fontSize = 14.sp, color = pillTextColor),
                                            modifier = priceElementModifier,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        )
                                        // `PaywallPlanBadge` "below_price"; a blank badge draws nothing, as on iOS.
                                        PaywallPlanBadge.text(plan.badge)?.let {
                                            Spacer(Modifier.height(4.dp))
                                            BadgeView(loc("plan.$planIdx.badge", it))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "radio_list" -> {
                        /*
                         * One row per plan, the same on iOS and in the console preview: the selected row on a
                         * `selected_bg_color` tint with a 2dp `selected_border_color` border (it was the brand accent
                         * whatever was authored), the others with a 1dp subtle border; the name with its badge, the
                         * trial line in `trial_text_color`, the price large and bold with its second price
                         * (`PlanPriceLines`) or its billing period under it, and the savings line in
                         * `savings_text_color` (`PlanOfferColours`).
                         */
                        val rlAccent = customSelectedBorder ?: paywallAccent(config)
                        plans.forEachIndexed { planIdx, plan ->
                            val isSelected = selectedPlanId == plan.id
                            val rowTileHex = if (isSelected) (section.data?.selected_bg_color ?: config.pageBackgroundHex())
                                else (section.data?.unselected_bg_color ?: config.pageBackgroundHex())
                            val rowInk = if (isSelected) (selectedTextColor ?: PaywallTextDefaults.readable(rowTileHex))
                                else PaywallTextDefaults.readable(rowTileHex)
                            val flipped = isSelected && selectedTextColor != null
                            val lines = PlanPriceLines.split(loc("plan.$planIdx.price", plan.displayPrice))
                            val secondary = lines.secondary ?: plan.displayPeriod?.let { "/ $it" }
                            val rowFill = if (isSelected) (customSelectedBg ?: rlAccent.copy(alpha = 0.1f))
                                else (section.data?.unselected_bg_color?.let { parseHexColor(it) } ?: Color.Transparent)
                            val rowBorder = if (isSelected) rlAccent
                                else (section.data?.unselected_border_color?.let { parseHexColor(it) } ?: planInk.copy(alpha = 0.15f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = cardGap / 2)
                                    .clip(cardShape)
                                    .background(rowFill, cardShape)
                                    .then(PlanBorderWidth.border(PlanBorderWidth.width(section.data, isSelected), rowBorder, cardShape))
                                    .clickable { onPlanSelect(plan.id) }
                                    // an authored width is drawn outside the padding; unset, the padding is as it was.
                                    .padding((PlanBorderWidth.authored(section.data, isSelected) ?: 0f).dp)
                                    .padding(cardPad),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .border(2.dp, if (isSelected) rlAccent else rowInk.copy(alpha = 0.35f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) Box(Modifier.size(12.dp).clip(CircleShape).background(rlAccent))
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = loc("plan.$planIdx.name", plan.displayName),
                                            fontSize = 16.sp,
                                            style = PaywallTextPitch.local("plan.name@radio_list"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = rowInk,
                                            modifier = planNameElementModifier,
                                        )
                                        plan.badge?.let {
                                            Spacer(Modifier.width(6.dp))
                                            BadgeView(loc("plan.$planIdx.badge", it))
                                        }
                                    }
                                    plan.trialLabel?.let { trialText ->
                                        Text(
                                            text = loc("plan.$planIdx.trial", trialText),
                                            fontSize = 13.sp,
                                            style = PaywallTextPitch.local("plan.trial@radio_list"),
                                            fontWeight = FontWeight.Medium,
                                            color = if (flipped) rowInk else parseHexColor(trialHexOn(rowTileHex)),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(text = lines.primary, fontSize = 17.sp, style = PaywallTextPitch.local("plan.price@radio_list"), fontWeight = FontWeight.Bold, color = rowInk, modifier = priceElementModifier)
                                    secondary?.let { Text(text = it, fontSize = 13.sp, style = PaywallTextPitch.local("plan.period@radio_list"), color = rowInk.copy(alpha = 0.7f)) }
                                    if (showSavings && !plan.savings_text.isNullOrBlank()) {
                                        Text(
                                            text = loc("plan.$planIdx.savings", plan.savings_text),
                                            fontSize = 12.sp,
                                            style = PaywallTextPitch.local("plan.savings"),
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (flipped) rowInk else parseHexColor(savingsHexOn(rowTileHex)),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    "accordion" -> {
                        // Expandable vertical list — selected plan shows expanded details
                        plans.forEachIndexed { planIdx, plan ->
                            val isSelected = selectedPlanId == plan.id
                            /*
                             * The text follows the tile, on BOTH states.
                             *
                             * 🔴 MEASURED, NOT READ. Recorded on a `#FFFFFF` page, this arm drew
                             * `Monthly` and `$9.99` in WHITE on a near-white card and the second
                             * plan was not on the screen at all — `planNameStyle` defaults to
                             * `color = Color.White` and nothing here overrode it, while the
                             * unselected fill was `Color.White.copy(alpha = 0.06f)`.
                             *
                             * `vertical_stack` solved exactly this and accordion never got the
                             * same treatment, which is what a capture per arm is for: the golden
                             * for this style did not exist until recently.
                             */
                            val accTileHex = if (isSelected) selectedTileHex else unselectedTileHex
                            val accTextColor = (if (isSelected) selectedTextColor else null)
                                ?: PaywallTextDefaults.readable(accTileHex)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = cardGap / 2)
                                    .planSelectionAnimation(config.animation?.plan_selection_animation, isSelected)
                                    .then(
                                        if (isSelected) PlanBorderWidth.border(PlanBorderWidth.width(section.data, true), ai.appdna.sdk.AppDNA.brandAccentColor(), cardShape)
                                        // an unselected row has no border unless its width is authored.
                                        else PlanBorderWidth.border(PlanBorderWidth.authored(section.data, false) ?: 0f,
                                            section.data?.unselected_border_color?.let { parseHexColor(it) } ?: Color.Gray.copy(alpha = 0.3f), cardShape)
                                    )
                                    .then(if (cardHeight != null) Modifier.heightIn(min = cardHeight) else Modifier)
                                    .clickable { onPlanSelect(plan.id) },
                                shape = cardShape,
                                colors = CardDefaults.cardColors(
                                    // Selected card BACKGROUND must use the authored
                                    // selected_bg_color (e.g. #2c374c) so it's visually DISTINCT
                                    // from the unselected card. Do NOT default it to the brand accent:
                                    // a light brand (e.g. white) collapses onto the white-10% unselected
                                    // fill and the selection becomes invisible. Brand drives foreground
                                    // accents (border/badge/check), not the card fill.
                                    containerColor = if (isSelected) selectedPlanTileFill(customSelectedBg, selectedTileHex) else (unselectedBgColor ?: unselectedTileHex?.let { StyleEngine.parseColor(it) } ?: Color.White.copy(alpha = 0.1f))  // no flat page → the 10% wash, not white
                                ),
                            ) {
                                Column(modifier = Modifier.padding((PlanBorderWidth.authored(section.data, isSelected) ?: 0f).dp).padding(cardPad)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(text = loc("plan.$planIdx.name", plan.displayName), style = planNameStyle, color = accTextColor, modifier = planNameElementModifier)
                                        Text(text = loc("plan.$planIdx.price", plan.displayPrice), style = priceStyle, color = accTextColor, modifier = priceElementModifier)
                                    }
                                    if (isSelected) {
                                        Spacer(Modifier.height(8.dp))
                                        plan.displayPeriod?.let {
                                        Text(
                                            text = loc("plan.$planIdx.period", it),
                                            style = periodStyle, color = accTextColor.copy(alpha = 0.7f),
                                            modifier = periodElementModifier,
                                        )
                                    }
                                        plan.badge?.let {
                                            Spacer(Modifier.height(4.dp))
                                            BadgeView(loc("plan.$planIdx.badge", it))
                                        }
                                        plan.trialLabel?.let {
                                            Spacer(Modifier.height(4.dp))
                                            Text(text = it, style = periodStyle, color = accTextColor.copy(alpha = 0.7f))
                                        }
                                        // Render expanded body
                                        // matching iOS PaywallRenderer.swift:2080-2105:
                                        // description, savings_text (green bold), and full
                                        // features list with leading checkmark icons. DTO
                                        // fields exist in PaywallConfig.kt:400-403; was a
                                        // pure renderer gap. Without this, accordion sold
                                        // as 'expandable details' showed almost nothing
                                        // when expanded.
                                        plan.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                            Spacer(Modifier.height(8.dp))
                                            Text(
                                                text = loc("plan.$planIdx.description", desc),
                                                style = periodStyle, color = accTextColor.copy(alpha = 0.7f),
                                            )
                                        }
                                        plan.savings_text?.takeIf { it.isNotBlank() }?.let { savings ->
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = loc("plan.$planIdx.savings", savings),
                                                // `savings_text_color`, else the default that reads on this
                                                // clear row (the selected one on `selected_bg_color`); it was #22C55E.
                                                color = parseHexColor(savingsHexOn(
                                                    (if (isSelected) section.data?.selected_bg_color else null) ?: config.pageBackgroundHex(),
                                                )),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                style = PaywallTextPitch.local("plan.savings"),
                                            )
                                        }
                                        plan.features?.takeIf { it.isNotEmpty() }?.let { features ->
                                            Spacer(Modifier.height(8.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                features.forEachIndexed { fIdx, feature ->
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = "✓",
                                                            color = parseHexColor("#22C55E"),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 13.sp,
                                                        )
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(
                                                            text = loc("plan.$planIdx.feature.$fIdx", feature),
                                                            style = periodStyle, color = accTextColor.copy(alpha = 0.7f),
                                                            modifier = planFeatureElementModifier,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    "grouped_list" -> {
                        // every plan a row inside ONE card (iOS `GroupedPlanListView`).
                        val pageHex = config.pageBackgroundHex()
                        // A white card on a light page; white at 10% on a dark one. An authored unselected_bg_color wins.
                        val fillHex = section.data?.unselected_bg_color
                            ?: if (PaywallTextDefaults.readableHex(pageHex) == PaywallTextDefaults.DARK) PaywallTextDefaults.LIGHT
                            else (PaywallTextDefaults.composite(PaywallTextDefaults.LIGHT, pageHex, 0.1) ?: "#1F2937")
                        GroupedPlanList(
                            plans = plans,
                            selectedPlanId = selectedPlanId,
                            onSelect = { onPlanSelect(it) },
                            loc = loc,
                            cardFill = StyleEngine.parseColor(fillHex),
                            ink = PaywallTextDefaults.readable(fillHex),
                            // A border authored as the card's own fill would hide the check: see `groupedCheckHex` (iOS same).
                            accent = section.data?.selected_border_color?.takeIf { it.isNotBlank() }?.let {
                                parseHexColor(groupedCheckHex(it, section.data.selected_text_color, fillHex, PaywallTextDefaults.readableHex(fillHex)))
                            } ?: ai.appdna.sdk.AppDNA.brandAccentColor(),
                            hairline = section.data?.unselected_border_color?.let { parseHexColor(it) } ?: Color.Black.copy(alpha = 0.1f),
                            radius = cardRadius,
                            pad = cardPad,
                            badge = { BadgeView(it) },
                            trailingStacked = PaywallPurchaseElements.isTrailingStackedPrice(section.data?.price_layout),
                            radioPosition = PaywallPurchaseElements.radioPosition(section.data),
                            radioSelected = PaywallPurchaseElements.radioColors(section.data).first?.let { parseHexColor(it) },
                            radioUnselected = PaywallPurchaseElements.radioColors(section.data).second?.let { parseHexColor(it) },
                            indicator = PaywallPlanIndicator.resolve(section.data),
                            // The drawn check reads on the selected colour (iOS / console same).
                            indicatorCheckInk = PaywallTextDefaults.readable(
                                PaywallPurchaseElements.radioColors(section.data).first
                                    ?: section.data?.selected_border_color?.takeIf { it.isNotBlank() }?.let {
                                        groupedCheckHex(it, section.data.selected_text_color, fillHex, PaywallTextDefaults.readableHex(fillHex))
                                    } ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1")),
                            rowStyle = section.data?.row_style,
                            selectionIndicator = section.data?.selection_indicator,
                        )
                    }
                    "grid" -> {
                        // 2-column grid
                        val chunked = plans.chunked(2)
                        chunked.forEachIndexed { chunkIdx, row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(cardGap)) {
                                row.forEachIndexed { colIdx, plan ->
                                    val planIdx = chunkIdx * 2 + colIdx
                                    PlanCard(plan = plan, planIdx = planIdx, modifier = Modifier.weight(1f).padding(vertical = cardGap / 2))
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    // 5 plan
                    // display styles previously fell through to the
                    // vertical-stack default. Each iOS branch at
                    // PaywallRenderer.swift mapped to its own visual
                    // shape; Android now mirrors per iOS authoring intent.
                    "mini_cards" -> {
                        // iOS PaywallRenderer.swift:1774 — compact 2-col
                        // LazyVGrid; smaller padding than default cards.
                        plans.chunked(2).forEachIndexed { chunkIdx, row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = cardGap / 4),
                                horizontalArrangement = Arrangement.spacedBy(cardGap / 2),
                            ) {
                                row.forEachIndexed { colIdx, plan ->
                                    val planIdx = chunkIdx * 2 + colIdx
                                    PlanCard(
                                        plan = plan,
                                        planIdx = planIdx,
                                        modifier = Modifier.weight(1f).padding(vertical = cardGap / 4),
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    "tab_groups" -> {
                        /*
                         * A tab bar, one tab per plan, with the SELECTED plan's full card
                         * beneath it. The console has offered this style in its picker since it
                         * shipped and neither renderer had an arm for it, so an author picked
                         * "Tab groups", saw the console preview draw it, published, and every
                         * device silently drew the default vertical stack instead.
                         *
                         * The shape is the console preview's (`PaywallPreview.tsx`, "6. Tab
                         * Groups"), which was the only specification that existed: equal-width
                         * tabs over a full-width rule, the selected tab's segment of that rule in
                         * the accent colour, and one plan card below.
                         *
                         * 🔴 The rule is drawn as a per-tab underline rather than a row-wide border
                         * with an offset child. Both look identical; this one cannot drift out of
                         * alignment when a label wraps, and it needs no `drawBehind` arithmetic to
                         * stay centred under its tab.
                         */
                        val selectedIdx = plans.indexOfFirst { it.id == selectedPlanId }
                            .coerceAtLeast(0)
                        val selectedPlan = plans.getOrNull(selectedIdx)
                        val tabAccent = customSelectedBorder ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                        // Read off the PAGE, not a constant. A 20%-ink rule is visible on a
                        // dark paywall and on a light one; `Color.White` would be invisible on the
                        // second, which is the defect that sweep existed for.
                        val tabRule = unselectedBorderColor ?: planSubtleInk.copy(alpha = 0.2f)
                        val tabInactiveInk = planInk.copy(alpha = 0.7f)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            plans.forEachIndexed { planIdx, plan ->
                                val isSelected = plan.id == selectedPlan?.id
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onPlanSelect(plan.id) },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = loc("plan.$planIdx.name", plan.displayName),
                                        fontSize = 13.sp,
                                        style = PaywallTextPitch.local("plan.name@tab_groups"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) tabAccent else tabInactiveInk,
                                        maxLines = 1,
                                        // Same reason as every other label here: Clip cuts a long
                                        // plan name mid-glyph with no sign anything is missing.
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(2.dp)
                                            .background(if (isSelected) tabAccent else tabRule),
                                    )
                                }
                            }
                        }
                        selectedPlan?.let { sp ->
                            Spacer(Modifier.height(12.dp))
                            PlanCard(
                                plan = sp,
                                planIdx = selectedIdx,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    "single_hero" -> {
                        // the hero is the default plan (else the first), as on iOS and in the console
                        // (`PaywallSingleHero`); the rest wait behind "More options" on every platform.
                        val heroIdx = PaywallSingleHero.heroIndex(plans.map { it.is_default == true })
                        plans.getOrNull(heroIdx)?.let { hero ->
                            PlanCard(
                                plan = hero,
                                planIdx = heroIdx,
                                modifier = Modifier.fillMaxWidth().padding(vertical = cardGap / 2),
                            )
                        }
                        if (plans.size > 1) {
                            var isHeroExpanded by remember { mutableStateOf(false) }
                            Spacer(Modifier.height(4.dp))
                            TextButton(
                                onClick = { isHeroExpanded = !isHeroExpanded },
                                modifier = Modifier.fillMaxWidth().testTag(PaywallSingleHero.TOGGLE_TAG),
                            ) {
                                Text(
                                    text = if (isHeroExpanded) "Hide options" else "More options",
                                    // Was `Color.White.copy(alpha = 0.85f)`. On a light
                                    // paywall this is the only way to reach the other plans, and
                                    // it was invisible: the flow looked like it had one plan.
                                    // `readable` returns the old white on any dark page.
                                    color = planInk.copy(alpha = 0.85f),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            androidx.compose.animation.AnimatedVisibility(visible = isHeroExpanded) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    plans.withIndex().filter { it.index != heroIdx }.forEach { (idx, plan) ->
                                        PlanCard(
                                            plan = plan,
                                            planIdx = idx,
                                            modifier = Modifier.fillMaxWidth().padding(vertical = cardGap / 4),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    "product_as_cta" -> {
                        // iOS PaywallRenderer.swift:1993 — each plan IS
                        // a CTA button itself; tapping the plan triggers
                        // immediate purchase. Render each plan as a
                        // full-width filled button row labeled with
                        // displayPrice + name.
                        // the plan's badge straddles the button's top edge at the authored
                        // `badge_position`, as it does on a card; `inline` puts it under the plan name.
                        val ctaBadgePlacement = PaywallPlanBadge.placement("product_as_cta", section.data?.badge_position)
                        val ctaBadgeOverhang = ((section.data?.badge_font_size ?: 11f) + 8f) / 2f
                        plans.forEachIndexed { planIdx, plan ->
                            val isSelected = selectedPlanId == plan.id
                            val ctaBadge = PaywallPlanBadge.text(plan.badge)
                            val ctaBadgeStraddles = ctaBadge != null && ctaBadgePlacement != "inline"
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = cardGap / 2)
                                    .padding(top = if (ctaBadgeStraddles) maxOf(12f, ctaBadgeOverhang + 2f).dp else 0.dp),
                            ) {
                            Button(
                                onClick = {
                                    // iOS
                                    // PaywallRenderer.swift:1993 fires the
                                    // CTA immediately on plan tap for the
                                    // product_as_cta layout. Match it: select
                                    // the plan THEN trigger purchase in the
                                    // same gesture so users don't have to
                                    // tap twice.
                                    onPlanSelect(plan.id)
                                    onCTATap()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .planSelectionAnimation(config.animation?.plan_selection_animation, isSelected),
                                shape = cardShape,
                                /*
                                 * EVERY row is accent-filled, matching iOS
                                 * (`PaywallRenderer.swift` `case "product_as_cta"`, which fills
                                 * unconditionally with `cardStyle.selectedBorderColor ?? accent`).
                                 *
                                 * 🔴 This was two defects in one expression. The `else` branch drew
                                 * a 10%-white tile carrying 90%-white text — invisible on invisible
                                 * on a light page, so the alternative plans were simply not there.
                                 * And it was drawing a SELECTION state that this layout's own
                                 * interaction makes meaningless: `onClick` above does
                                 * `onPlanSelect` AND `onCTATap` in one gesture, so tapping a row
                                 * buys it. There is no select-then-confirm step for a highlight to
                                 * belong to, and a ghosted row that is really a one-tap purchase
                                 * button reads as disabled.
                                 *
                                 * White content is correct here precisely BECAUSE the fill is now
                                 * always the accent — which is why this arm needs no
                                 * `PaywallTextDefaults.readable(on: pageBackgroundHex)` treatment
                                 * the way its `single_hero` and `timeline_reveal` siblings did: it
                                 * never draws on the page.
                                 *
                                 * `isSelected` is still read by `planSelectionAnimation` below, so
                                 * the tapped row animates.
                                 */
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ai.appdna.sdk.AppDNA.brandAccentColor(),
                                    contentColor = Color.White,
                                ),
                                contentPadding = PaddingValues(horizontal = cardPad, vertical = cardPad),
                            ) {
                                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = loc("plan.$planIdx.name", plan.displayName),
                                        style = planNameStyle,
                                        modifier = planNameElementModifier,
                                    )
                                    Text(
                                        text = loc("plan.$planIdx.price", plan.displayPrice),
                                        style = priceStyle.copy(fontSize = 18.sp),
                                        modifier = priceElementModifier,
                                    )
                                    if (ctaBadge != null && ctaBadgePlacement == "inline") {
                                        Spacer(Modifier.height(4.dp))
                                        BadgeView(loc("plan.$planIdx.badge", ctaBadge))
                                    }
                                }
                            }
                            if (ctaBadge != null && ctaBadgePlacement != "inline") {
                                // A sibling of the Button, which clips its content to its shape. It takes
                                // no clicks, so a tap on its lower half still reaches the button.
                                Box(
                                    modifier = Modifier
                                        .align(
                                            when (ctaBadgePlacement) {
                                                "top_left" -> Alignment.TopStart
                                                "top_center" -> Alignment.TopCenter
                                                else -> Alignment.TopEnd
                                            },
                                        )
                                        .offset(y = (-ctaBadgeOverhang).dp)
                                        .padding(horizontal = 8.dp),
                                ) {
                                    BadgeView(loc("plan.$planIdx.badge", ctaBadge))
                                }
                            }
                            }
                        }
                    }
                    "comparison_table", "comparison_cards", "feature_matrix", "pricing_table" -> {
                        // iOS PaywallRenderer.swift:1880 — feature × plan
                        // matrix. Android already renders a dedicated
                        // PaywallComparisonTableSection; here in the
                        // plan-section context, render each plan as a
                        // full-width card with its features list visible
                        // (PlanCard already supports show_features /
                        // features per PW-9).
                        plans.forEachIndexed { planIdx, plan ->
                            PlanCard(
                                plan = plan,
                                planIdx = planIdx,
                                modifier = Modifier.fillMaxWidth().padding(vertical = cardGap / 2),
                            )
                        }
                    }
                    "timeline_reveal", "timeline" -> {
                        // iOS PaywallRenderer.swift:1809 — vertical
                        // timeline (dot + line + horizontal-card per
                        // plan). Android: render each plan with a
                        // leading dot indicator + connecting line via a
                        // Row, plus the existing PlanCard.
                        plans.forEachIndexed { planIdx, plan ->
                            val isSelected = selectedPlanId == plan.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = cardGap / 2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Timeline indicator (dot)
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(
                                            // The unselected dot was `Color.White` at 40%,
                                            // so on a light page the timeline lost every stop but
                                            // the current one.
                                            if (isSelected) ai.appdna.sdk.AppDNA.brandAccentColor() else planSubtleInk.copy(alpha = 0.4f),
                                        ),
                                )
                                Spacer(Modifier.width(12.dp))
                                PlanCard(plan = plan, planIdx = planIdx, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                    /*
                     * `minimal_chips` and `toggle_cards` USED TO BE RENDERED HERE and iOS
                     * never had either, so the same document drew a pill selector / toggle cards on
                     * one platform and a plain vertical stack on the other. (`minimal_chips` was an
                     * ALIAS on the `pill_selector` arm; `toggle_cards` had eleven lines of its own.)
                     *
                     * 🔴 Removed rather than ported, because neither value exists anywhere in the
                     * platform that could produce it: `grep -rn "minimal_chips\|toggle_cards" src/`
                     * returns NOTHING — not the Console's plan_display_style picker (13 values,
                     * neither among them), not the paywall schema, not the console preview, not the
                     * generator, not a prompt. They could only ever arrive by hand-editing a
                     * document, and a style the SDK renders that the Console cannot set is the
                     * dead-end Rule 8 exists to forbid. Both now fall to the shared vertical stack,
                     * which is exactly what iOS already did — so the two platforms agree.
                     *
                     * Re-adding either means a Console control AND both renderers AND a fixture, in
                     * one change (Rule 8). The old Compose is in git history behind this commit.
                     */
                    else -> {
                        // vertical_stack (default) — mirror iOS PlanCard.swift:
                        // name+price in a LEADING weight(1f) column (price never
                        // truncated; period on its own line), trailing radio circle,
                        // and the badge STRADDLING the card's top edge (offset up +
                        // reserved top padding) so it never lands on top of the price.
                        plans.forEachIndexed { planIdx, plan ->
                            val isSelected = selectedPlanId == plan.id
                            // iOS PlanCard.swift:39,51-56 — authored colors win.
                            val selBorder = customSelectedBorder ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                            /*
                             * GRAY, not white, and iOS fixed this same line already: its
                             * comment reads "(was white.opacity(0.15) — invisible on light paywall
                             * backgrounds)". White at 30% over a white page is nothing, and once
                             * the tile composites over that page there is no fill to see either —
                             * the first device frame after this change showed the Monthly plan as
                             * bare text with no card at all. Gray at 30% reads on both.
                             */
                            val unselBorder = unselectedBorderColor ?: cardUnselectedBorderDefault
                            // `radio_color` / `radio_unselected_color` when authored (iOS / console same).
                            val radioTint = PaywallPurchaseElements.radioColors(section.data)
                            val radioColor = if (isSelected) (radioTint.first?.let { parseHexColor(it) } ?: selectedTextColor ?: selBorder)
                                else (radioTint.second?.let { parseHexColor(it) } ?: unselBorder)
                            // an authored indicator look draws the indicator in these colours; its check reads on the selected one.
                            val indicatorLook = PaywallPlanIndicator.resolve(section.data)
                            val indicatorSel = radioTint.first?.let { parseHexColor(it) } ?: selectedTextColor ?: selBorder
                            val indicatorUnsel = radioTint.second?.let { parseHexColor(it) } ?: unselBorder
                            val indicatorCheckInk = PaywallTextDefaults.readable(radioTint.first ?: section.data?.selected_text_color?.takeIf { it.isNotBlank() }
                                ?: section.data?.selected_border_color?.takeIf { it.isNotBlank() } ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
                            /*
                             * THE TILE AND ITS TEXT MOVE TOGETHER, or one of them is wrong.
                             *
                             * This arm is the `vertical_stack` default and a SEPARATE implementation
                             * from `fun PlanCard` — the same split that once hid authored borders
                             * and the period. Its unselected tile was `Color(0xFF1B2540)`, a navy
                             * constant, and its text was `Color.Unspecified`, which inherits the
                             * activity's DARK-themed `onSurface` and so came out light. Both
                             * assumptions were about a backdrop nobody authored.
                             *
                             * Composited over the page, the tile follows the document — which means
                             * the text can no longer be left to the theme: on a white page a white
                             * label on a near-white tile is exactly the 1:1 defect already fixed for
                             * the selected tile. So the colour is DERIVED from the tile the user
                             * will actually see, authored or composited.
                             */
                            // BOTH branches derive from the tile the user will see. The
                            // selected one used to fall to `Color.Unspecified`, i.e. the Activity's
                            // dark theme, which is why the selected plan's name and price vanished
                            // on a white page while its unselected sibling rendered correctly.
                            val planTextColor = if (isSelected) {
                                selectedTextColor ?: PaywallTextDefaults.readable(selectedTileHex)
                            } else {
                                PaywallTextDefaults.readable(cardUnselectedTileHex)
                            }
                            // The price colour in iOS PlanCard's order: the plan's own `price_color`, then
                            // the selected colour, then the Style tab's price colour, then the tile ink. This arm
                            // drew the tile ink alone, so neither `price_color` nor a styled colour ever showed.
                            val vsPriceColor = plan.price_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
                                ?: PlanTextInk.resolve(isSelected, selectedTextColor, priceStyleColor, planTextColor)
                            // iOS PlanCard.swift:245-247 — reserve overhang so the
                            // straddling badge isn't clipped and doesn't cover content.
                            val badgeTopReserve = if (!plan.badge.isNullOrBlank() && badgePosition != "inline" && badgePosition != "trailing" && !badgeIsBanner)
                                maxOf(12f, ((section.data?.badge_font_size ?: 11f) + 8f) / 2f + 2f).dp else 0.dp
                            val badgeOverhang = ((section.data?.badge_font_size ?: 11f) + 8f) / 2f

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = badgeTopReserve, bottom = cardGap)
                            ) {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .planSelectionAnimation(config.animation?.plan_selection_animation, isSelected)
                                        .then(
                                            // iOS: 2dp selected (authored color) / 1dp subtle unselected.
                                            PlanBorderWidth.border(PlanBorderWidth.width(section.data, isSelected), if (isSelected) selBorder else unselBorder, cardShape)
                                        )
                                        .semantics(mergeDescendants = true) {
                                            role = Role.RadioButton
                                            selected = isSelected
                                        }
                                        .then(if (cardHeight != null) Modifier.heightIn(min = cardHeight) else Modifier)
                                        .clickable { onPlanSelect(plan.id) },
                                    shape = cardShape,
                                    elevation = CardDefaults.cardElevation(defaultElevation = if (cardShadowEnabled) 4.dp else 0.dp),
                                    colors = CardDefaults.cardColors(
                                        // Authored selected_bg_color (e.g. #2c374c) wins;
                                        // Unselected card must be OPAQUE + uniform. A
                                        // translucent white-10% let the navy PAGE GRADIENT bleed
                                        // through, giving a "strange gradient inside the card". Derive
                                        // an opaque subtle tone from the authored selected color (darker)
                                        // so it stays theme-aware + distinct; fall back to a subtle navy.
                                        containerColor = if (isSelected) selectedPlanTileFill(customSelectedBg, selectedTileHex)
                                            // iOS `PlanCard`: white at 10% over the page (opaque on a flat page, the wash
                                            // itself over a gradient or image), unless `unselected_bg_color` is authored.
                                            else (unselectedBgColor ?: cardUnselectedFill)
                                    )
                                ) {
                                    // the border sits OUTSIDE card_padding, as the console's border-box card draws it (border +
                                    // card_padding + content + card_padding + border; 2 selected, 1 not). `.border` draws in this band.
                                    Column(modifier = Modifier.fillMaxWidth().padding(PlanCardBorderBox.inset(isSelected, data = section.data).dp)) {
                                    if (badgeIsBanner && !badgeIsBottomBanner) PaywallPlanBadge.text(plan.badge)?.let { BadgeBanner(loc("plan.$planIdx.badge", it)) }
                                    // Plan image, full-width at the card top (iOS
                                    // PlanCard.swift:75). Dropped on the DEFAULT layout like
                                    // trial/savings/features were; Android's own fun PlanCard (:1618)
                                    // already renders it for the other layouts.
                                    if (showPlanImages && !plan.image_url.isNullOrBlank()) {
                                        ai.appdna.sdk.core.NetworkImage(
                                            url = plan.image_url,
                                            modifier = Modifier.fillMaxWidth().height(80.dp),
                                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                        )
                                    }
                                    val radioPos = PaywallPurchaseElements.radioPosition(section.data)
                                    val radioLeading = radioPos == "leading"
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(cardPad),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        // `radio_position: leading`: the selection circle before the plan's text (iOS / console same).
                                        if (radioLeading && plan.packQuantity == null && indicatorLook != null) {
                                            PlanIndicator(indicatorLook, isSelected, indicatorSel, indicatorUnsel, indicatorCheckInk,
                                                Modifier.padding(end = 12.dp).testTag(PLAN_SELECTION_CIRCLE_LEADING_TAG))
                                        } else if (radioLeading && plan.packQuantity == null) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = radioColor,
                                                modifier = Modifier.padding(end = 12.dp).size(24.dp).testTag(PLAN_SELECTION_CIRCLE_LEADING_TAG),
                                            )
                                        }
                                        // `strikethrough_position: before_subtitle`: the struck original price leads the
                                        // subtitle line (drawn as text) instead of sitting with the price. iOS / console same.
                                        val vsStruckInline = if (PaywallPurchaseElements.strikethroughPosition(section.data, PaywallSectionLooks.of(section)) == "before_subtitle" &&
                                            showPlanSubtitles && !plan.description.isNullOrBlank() && plan.description_badge?.enabled != true
                                        ) plan.original_price_display?.takeIf { it.isNotBlank() } else null
                                        val vsInlineStrikeColor = section.data?.strikethrough_color?.let { parseHexColor(it) } ?: parseHexColor("#9CA3AF")
                                        // iOS leading VStack — full width, no truncation.
                                        Column(modifier = Modifier.weight(1f)) {
                                            // subtitle/description text color falls back to a
                                            // muted grey (iOS PlanCard.swift secondary); accent for trial.
                                            val subtitleColor = planTextColor.takeIf { it != Color.Unspecified } ?: Color.Gray
                                            // The trial line: the tile ink when selected, the paywall's accent otherwise — iOS
                                            // PlanCard's rule. The unselected tile ink is always set (the tile is composited
                                            // over the page), so falling back to the accent after it never reached the accent.
                                            // an authored `trial_text_color` is drawn on both (it was ignored here), unless the selected
                                            // card flips to `selected_text_color`.
                                            val trialColor = if (isSelected && (selectedTextColor != null || section.data?.trial_text_color.isNullOrBlank())) {
                                                planTextColor.takeIf { it != Color.Unspecified } ?: paywallAccent(config)
                                            } else parseHexColor(trialHexOn(if (isSelected) selectedTileHex else unselectedTileHex))
                                            // a PACK leads with its count, large, and its unit (iOS PlanCard parity).
                                            val packQty = plan.packQuantity
                                            if (packQty != null) {
                                                PlanPackHeader(
                                                    quantity = packQty,
                                                    unit = loc("plan.$planIdx.unit_label", plan.unit_label?.takeIf { it.isNotBlank() } ?: plan.displayName),
                                                    color = PlanTextInk.resolve(isSelected, selectedTextColor, planNameStyleColor, planTextColor),
                                                )
                                            } else {
                                              // An `inline` badge sits BESIDE the name, as iOS `PlanCard` draws it (`HStack(name, badge)`).
                                              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                // this plan's own name type merged over the section style; its colour wins. The
                                                // same as `fun PlanCard`: this default arm is a separate implementation and drew neither.
                                                // under it, the section's name type for this card's selection state.
                                                val planLabel = PaywallPurchaseElements.planLabelLook(plan, PaywallPurchaseElements.planNameState(section.looks, isSelected))
                                                Text(
                                                    text = loc("plan.$planIdx.name", plan.displayName),
                                                    style = planLabel?.let { lk ->
                                                        planNameStyle.merge(TextStyle(
                                                            fontSize = lk.size?.sp ?: androidx.compose.ui.unit.TextUnit.Unspecified,
                                                            fontWeight = lk.weight?.let { FontWeight(it) },
                                                        ))
                                                    } ?: planNameStyle,
                                                    color = planLabel?.color?.let { parseHexColor(it) }
                                                        ?: PlanTextInk.resolve(isSelected, selectedTextColor, planNameStyleColor, planTextColor),
                                                    modifier = planNameElementModifier.weight(1f, fill = false).testTag(PaywallPurchaseElements.TAG_PLAN_NAME),
                                                )
                                                if (badgePosition == "inline") plan.badge?.takeIf { it.isNotBlank() }?.let { BadgeView(loc("plan.$planIdx.badge", it)) }
                                                // `trailing`: the badge at the name row's trailing edge, inside the card (iOS / console same).
                                                if (badgePosition == "trailing") plan.badge?.takeIf { it.isNotBlank() }?.let {
                                                    Spacer(Modifier.weight(1f))
                                                    Box(Modifier.testTag(PLAN_BADGE_TRAILING_TAG)) { BadgeView(loc("plan.$planIdx.badge", it)) }
                                                }
                                              }
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            // Subtitle ABOVE price (iOS PlanCard.swift:105).
                                            if (showPlanSubtitles && subtitlePosition == "above_price" && !plan.description.isNullOrBlank()) {
                                                run {
                                                    // Pill when the product authored one.
                                                    val b = plan.description_badge?.takeIf { it.enabled == true }
                                                    if (b != null) {
                                                        Text(
                                                            text = loc("plan.$planIdx.description", plan.description),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = b.text_color?.let { parseHexColor(it) } ?: Color.White,
                                                            modifier = Modifier
                                                                .wrapContentWidth()
                                                                .background(
                                                                    b.bg_color?.let { parseHexColor(it) } ?: parseHexColor("#15803D"),
                                                                    RoundedCornerShape((b.corner_radius ?: 6f).dp),
                                                                )
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    } else {
                                                        PlanSubtitleText(loc("plan.$planIdx.description", plan.description), vsStruckInline, vsInlineStrikeColor, subtitleColor, plan, section)
                                                    }
                                                }
                                                Spacer(Modifier.height(2.dp))
                                            }
                                            // Round-MZ — render struck original_price_display beside the
                                            // price (mirrors iOS PlanCard.swift Row-2 + Android fun PlanCard).
                                            // The standalone plan.period line was dropped to match iOS
                                            // PlanCard (never renders plan.period) and fun PlanCard —
                                            // period is folded into price_display, not authored via console.
                                            // Authored strikethrough size/gap + the
                                            // price_layout preset. Defaults reproduce the previous
                                            // rendering exactly, so unauthored paywalls are unchanged.
                                            val vsStrikeColor = section.data?.strikethrough_color?.let { parseHexColor(it) }
                                                ?: parseHexColor("#9CA3AF")
                                            val vsStrikeSize = (section.data?.strikethrough_font_size ?: 12f).sp
                                            val vsStrikeGap = (section.data?.strikethrough_gap ?: 4f).dp
                                            val vsStruck = plan.original_price_display?.takeIf { it.isNotBlank() && vsStruckInline == null }
                                            val vsTotal = plan.price_total_display?.takeIf { it.isNotBlank() }
                                            if (PaywallPurchaseElements.isTrailingStackedPrice(section.data?.price_layout)) {
                                                // `trailing_stacked`: drawn at the row's trailing edge, before the circle.
                                            } else if ((section.data?.price_layout ?: "inline") == "headline_stacked") {
                                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Row(verticalAlignment = Alignment.Bottom) {
                                                        Text(
                                                            text = loc("plan.$planIdx.price", plan.displayPrice),
                                                            style = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                                            color = vsPriceColor,
                                                            modifier = priceElementModifier,
                                                        )
                                                        Spacer(Modifier.width(2.dp))
                                                    // The period, beside the price. This
                                                    // `else` arm is the DEFAULT vertical_stack
                                                    // layout and a separate implementation from
                                                    // `fun PlanCard`; wiring only the latter is how
                                                    // fields have reached a device and drawn
                                                    // nowhere.
                                                    plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                                                        Text(
                                                            text = loc("plan.$planIdx.period", it),
                                                            // The period follows the TILE, like the price does.
                                                            // `periodStyle`'s own default is white at 70%, which assumes a
                                                            // dark tile; on the selected tile — light, once the tiles were aligned —
                                                            // that is white-on-white. Measured on a device: the period was
                                                            // absent from the selected tile while rendering fine on the
                                                            // unselected one beside it. Mirrors iOS `.opacity(0.7)`.
                                                            color = if (planTextColor != Color.Unspecified) {
                                                                planTextColor.copy(alpha = 0.7f)
                                                            } else {
                                                                Color.Unspecified
                                                            },
                                                            style = periodStyle,
                                                            modifier = periodElementModifier,
                                                        )
                                                    }
                                                    }
                                                    if (vsStruck != null || vsTotal != null) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(vsStrikeGap),
                                                        ) {
                                                            vsStruck?.let {
                                                                Text(
                                                                    text = it,
                                                                    fontSize = vsStrikeSize,
                                                                    style = PaywallTextPitch.local("plan.strikethrough"),
                                                                    textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                                                                    color = vsStrikeColor,
                                                                )
                                                            }
                                                            vsTotal?.let {
                                                                Text(text = it, fontSize = vsStrikeSize, style = PaywallTextPitch.local("plan.strikethrough"), color = planTextColor)
                                                            }
                                                        }
                                                    }
                                                }
                                            } else {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(vsStrikeGap),
                                                ) {
                                                    vsStruck?.let {
                                                        Text(
                                                            text = it,
                                                            fontSize = vsStrikeSize,
                                                            style = PaywallTextPitch.local("plan.strikethrough"),
                                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough,
                                                            color = vsStrikeColor,
                                                        )
                                                    }
                                                    Text(
                                                        text = loc("plan.$planIdx.price", plan.displayPrice),
                                                        style = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                                        color = vsPriceColor,
                                                        modifier = priceElementModifier,
                                                    )
                                                    // The period, beside the price. This
                                                    // `else` arm is the DEFAULT vertical_stack
                                                    // layout and a separate implementation from
                                                    // `fun PlanCard`; wiring only the latter is how
                                                    // fields have reached a device and drawn
                                                    // nowhere.
                                                    plan.displayPeriod?.takeIf { it.isNotBlank() }?.let {
                                                        Text(
                                                            text = loc("plan.$planIdx.period", it),
                                                            // The period follows the TILE, like the price does.
                                                            // `periodStyle`'s own default is white at 70%, which assumes a
                                                            // dark tile; on the selected tile — light, once the tiles were aligned —
                                                            // that is white-on-white. Measured on a device: the period was
                                                            // absent from the selected tile while rendering fine on the
                                                            // unselected one beside it. Mirrors iOS `.opacity(0.7)`.
                                                            color = if (planTextColor != Color.Unspecified) {
                                                                planTextColor.copy(alpha = 0.7f)
                                                            } else {
                                                                Color.Unspecified
                                                            },
                                                            style = periodStyle,
                                                            modifier = periodElementModifier,
                                                        )
                                                    }
                                                }
                                            }
                                            // the per-unit price, in the drawn price's own currency ("$0.67 each").
                                            PlanPack.perUnitLine(plan.perUnitPrice, loc("plan.$planIdx.per_unit_format", plan.per_unit_format ?: PlanPack.DEFAULT_PER_UNIT_FORMAT))?.let {
                                                PlanPerUnitLine(it, planTextColor)
                                            }
                                            // PARITY FIX: the default vertical_stack path
                                            // silently dropped trial/subtitle/savings/features that iOS
                                            // PlanCard.swift renders (free-trial + discount merchandising
                                            // was invisible on Android's DEFAULT paywall layout — revenue).
                                            // Mirror iOS order: trial → subtitle(below) → savings → features.
                                            plan.trialLabel?.takeIf { it.isNotBlank() }?.let { trialText ->
                                                Spacer(Modifier.height(4.dp))
                                                Text(text = loc("plan.$planIdx.trial", trialText), fontSize = 12.sp, style = PaywallTextPitch.local("plan.trial@$planVariant"), fontWeight = FontWeight.Medium, color = trialColor)
                                            }
                                            if (showPlanSubtitles && subtitlePosition != "above_price" && !plan.description.isNullOrBlank()) {
                                                Spacer(Modifier.height(4.dp))
                                                run {
                                                    // Pill when the product authored one.
                                                    val b = plan.description_badge?.takeIf { it.enabled == true }
                                                    if (b != null) {
                                                        Text(
                                                            text = loc("plan.$planIdx.description", plan.description),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = b.text_color?.let { parseHexColor(it) } ?: Color.White,
                                                            modifier = Modifier
                                                                .wrapContentWidth()
                                                                .background(
                                                                    b.bg_color?.let { parseHexColor(it) } ?: parseHexColor("#15803D"),
                                                                    RoundedCornerShape((b.corner_radius ?: 6f).dp),
                                                                )
                                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                                        )
                                                    } else {
                                                        PlanSubtitleText(loc("plan.$planIdx.description", plan.description), vsStruckInline, vsInlineStrikeColor, subtitleColor, plan, section)
                                                    }
                                                }
                                            }
                                            // Round-MZ — per-plan divider between price/subtitle and
                                            // savings (mirrors iOS PlanCard.swift order + Android fun
                                            // PlanCard, default #E5E7EB). Was silently dropped on the
                                            // default vertical_stack layout.
                                            if (section.data?.show_divider == true) {
                                                Spacer(Modifier.height(2.dp))
                                                Divider(color = section.data?.divider_color?.let { parseHexColor(it) } ?: parseHexColor("#E5E7EB"))
                                                Spacer(Modifier.height(2.dp))
                                            }
                                            if (showSavings && !plan.savings_text.isNullOrBlank()) {
                                                Spacer(Modifier.height(4.dp))
                                                // `savings_text_color`, else the default that reads on this card; it was
                                                // a hardcoded #22C55E that ignored the authored colour too.
                                                val savingsColor = if (isSelected && selectedTextColor != null) selectedTextColor
                                                    else parseHexColor(savingsHexOn(if (isSelected) selectedTileHex else unselectedTileHex))
                                                Text(text = loc("plan.$planIdx.savings", plan.savings_text), fontSize = 12.sp, style = PaywallTextPitch.local("plan.savings"), fontWeight = FontWeight.SemiBold, color = savingsColor)
                                            }
                                            if (showPlanFeatures && !plan.features.isNullOrEmpty()) {
                                                Spacer(Modifier.height(8.dp))
                                                val featureCheckColor = if (isSelected && planTextColor != Color.Unspecified) planTextColor else paywallAccent(config)
                                                plan.features.forEachIndexed { fIdx, feature ->
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(text = "✓ ", color = featureCheckColor, fontSize = 13.sp)
                                                        Text(
                                                            text = loc("plan.$planIdx.feature.$fIdx", feature),
                                                            style = PaywallTextPitch.pitched(StyleEngine.applyTextStyle(
                                                                TextStyle(fontSize = 13.sp, color = planTextColor),
                                                                planFeatureTextStyle,
                                                            ), "plan.feature"),
                                                            modifier = planFeatureElementModifier,
                                                        )
                                                    }
                                                    Spacer(Modifier.height(2.dp))
                                                }
                                            }
                                        }
                                        // Plan icon, trailing before the radio (iOS
                                        // PlanCard.swift:178). Dropped on the DEFAULT layout; Android's
                                        // fun PlanCard (:1606) renders it for the other layouts.
                                        if (showPlanIcons && !plan.icon.isNullOrBlank()) {
                                            ai.appdna.sdk.core.IconView(
                                                ref = ai.appdna.sdk.core.IconReference(
                                                    library = "material",
                                                    name = plan.icon,
                                                    size = 24f,
                                                ),
                                            )
                                            Spacer(Modifier.width(8.dp))
                                        }
                                        if (PaywallPurchaseElements.isTrailingStackedPrice(section.data?.price_layout)) {
                                            PaywallTrailingStackedPrice(
                                                price = loc("plan.$planIdx.price", plan.displayPrice),
                                                period = plan.displayPeriod?.takeIf { it.isNotBlank() }?.let { loc("plan.$planIdx.period", it) },
                                                struck = plan.original_price_display?.takeIf { it.isNotBlank() && vsStruckInline == null },
                                                struckColor = section.data?.strikethrough_color?.let { parseHexColor(it) } ?: parseHexColor("#9CA3AF"),
                                                priceStyle = PaywallPurchaseElements.planPriceStyle(priceStyle, plan),
                                                priceColor = vsPriceColor,
                                                periodColor = if (planTextColor != Color.Unspecified) planTextColor.copy(alpha = 0.7f) else Color.Unspecified,
                                            )
                                        }
                                        // iOS PlanCard.swift:182-184 — trailing radio indicator.
                                        // a pack card shows its selection by its border and tint alone.
                                        if (radioPos == "trailing" && plan.packQuantity == null && indicatorLook != null) {
                                            PlanIndicator(indicatorLook, isSelected, indicatorSel, indicatorUnsel, indicatorCheckInk,
                                                Modifier.padding(start = 12.dp).testTag(PLAN_SELECTION_CIRCLE_TAG))
                                        } else if (radioPos == "trailing" && plan.packQuantity == null) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = radioColor,
                                                modifier = Modifier.padding(start = 12.dp).size(24.dp).testTag(PLAN_SELECTION_CIRCLE_TAG),
                                            )
                                        }
                                    }
                                    if (badgeIsBottomBanner) PaywallPlanBadge.text(plan.badge)?.let {
                                        BottomBadgeBanner(loc("plan.$planIdx.badge", it), planTextColor,
                                            (if (isSelected) selBorder else unselBorder).copy(alpha = 0.6f))
                                    }
                                    }
                                }
                                // iOS PlanCard.swift:225-238 — badge straddles the top edge.
                                plan.badge?.takeIf { it.isNotBlank() }?.let { badge ->
                                    if (badgePosition != "inline" && badgePosition != "trailing" && !badgeIsBanner) {
                                        val alignment = when (badgePosition) {
                                            "top_left" -> Alignment.TopStart
                                            "top_center" -> Alignment.TopCenter
                                            else -> Alignment.TopEnd
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(alignment)
                                                .offset(y = (-badgeOverhang).dp)
                                                .padding(horizontal = 8.dp),
                                        ) {
                                            BadgeView(loc("plan.$planIdx.badge", badge))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Restore button moved to the
                // CTA section under `cta.show_restore` (PW-10). Previously this
                // hardcoded button rendered unconditionally below `plans`, so
                // restore appeared TWICE when CTA show_restore was true and
                // appeared even when authors disabled it. Now the CTA section
                // is the single source of truth, matching iOS.
            }
            } // more_plans: the full layout once revealed (or when no link is authored)
        }
        "cta" -> {
            // Full CTA section with optional
            // restore button placed above OR below the main CTA, plus CTA
            // gradient + cta_height + cta_font_size honored from authored
            // values. Mirrors iOS PaywallRenderer CTA branch with the
            // RestoreLinkView wrapping (PaywallRenderer.swift:146-205).
            // QA-R8 — mirror iOS CTAButton.swift:28-45 full resolution
            // chain. Was reading only `section.style.elements.button.background.color`
            // and falling back to `Color(0xFF6366F1)` (indigo). Console-authored
            // `cta.bg_color` / `cta_bg_color` (from the simpler Content-tab fields
            // most authors use) was silently dropped, so a paywall configured
            // with `cta: { bg_color: "#FFFFFF", text_color: "#000000" }` rendered
            // as the indigo default → "text-only with no background" QA report.
            // Guard each step with isNotBlank(). An empty-string
            // bg_color hit StyleEngine.parseColor("") → Color.Transparent, which
            // is non-null and SHORT-CIRCUITED the chain (CTA went transparent =
            // dark bg showing through = "plain black"). iOS `??` over a nil falls
            // through to the brand accent; mirror that by treating "" as absent.
            // iOS PaywallConfig.swift:511 reads `styleObj?.bg_color` FIRST:
            // the console writes `cta: { style: { bg_color, text_color, corner_radius } }`,
            // a NESTED object. Android's PaywallCTA.style is a raw `Any?` that was never
            // read, so an authored `cta.style.bg_color = #ffffff` (white button) was dropped
            // and the CTA fell through to the brand accent / transparent = "plain black".
            // Resolve to null (NOT Transparent) for blank/invalid/
            // "transparent"/shorthand values so the ?: chain CONTINUES to the
            // next authored color instead of short-circuiting and painting the
            // navy PAGE bg through a transparent button. StyleEngine.parseColor
            // returns Color.Transparent (non-null) for those, which hijacked the
            // chain. iOS `??` only falls through on nil; mirror that.
            fun ctaColor(s: String?): Color? = s?.takeIf { it.isNotBlank() }?.let {
                val c = StyleEngine.parseColor(it)
                if (c == Color.Transparent) null else c
            }
            val ctaStyleMap = config.cta?.style as? Map<*, *>
            val sectionCtaStyleMap = section.data?.cta?.style as? Map<*, *>
            // The EXPLICIT solid CTA bg_color, if authored (vs the brand-accent fallback). An authored cta_gradient
            // fills over it.
            val explicitCtaBg: Color? = ctaColor(ctaStyleMap?.get("bg_color") as? String)
                ?: ctaColor(sectionCtaStyleMap?.get("bg_color") as? String)
                ?: ctaColor(section.style?.ctaButton?.background?.color)
                ?: ctaColor(config.cta?.bg_color)
                ?: ctaColor(section.data?.cta?.bg_color)
                ?: ctaColor(section.data?.cta_bg_color)
            val buttonBgColor = explicitCtaBg ?: ai.appdna.sdk.AppDNA.brandAccentColor()
            // QA-R8 — same chain for the button text color. iOS `CTAButton.swift:40-45`
            // reads `buttonTextStyle.color` then `cta?.resolvedTextColor`
            // (= `styleObj?.text_color ?? text_color ?? "#FFFFFF"`).
            val buttonTextColor = ctaColor(ctaStyleMap?.get("text_color") as? String)
                ?: ctaColor(sectionCtaStyleMap?.get("text_color") as? String)
                ?: ctaColor(section.style?.ctaButton?.text_style?.color)
                ?: ctaColor(config.cta?.text_color)
                ?: ctaColor(section.data?.cta?.text_color)
                ?: ctaColor(section.data?.cta_text_color)
                ?: Color.White
            // PW-10: prefer authored cta_font_size over the 17.sp baseline.
            val ctaFontSize = (section.data?.cta_look?.cta_font_size ?: section.data?.cta?.font_size?.toFloat() ?: 17f).sp
            val ctaHeight = (PaywallPurchaseElements.ctaHeight(section.data) ?: section.data?.cta?.height?.toFloat() ?: 56f).dp // clamped 36-80
            val buttonTextStyle = StyleEngine.applyTextStyle(
                TextStyle(fontWeight = resolveCtaWeight(section.data?.cta_look?.cta_font_weight), fontSize = ctaFontSize),
                section.style?.ctaButton?.text_style,
            ).let { PaywallTextPitch.pitched(it, "cta.label") }
            // PW-10 / iOS PaywallRenderer.swift:1052+ — CTA gradient brush
            // built from gradient.stops + angle. Falls back to solid color
            // when no gradient is authored.
            val ctaGradient = section.data?.cta_look?.cta_gradient
            val ctaBrush: Brush? = ctaGradient?.takeIf { (it.stops?.size ?: 0) >= 2 }?.let { g ->
                val stops = g.stops!!.mapNotNull { s ->
                    val c = s.color ?: return@mapNotNull null
                    // Positions are authored 0-100 (the console's GradientEditor, iOS divides by 100); Compose wants 0-1.
                    val pos = ((s.position ?: 0.0) / 100.0).coerceIn(0.0, 1.0).toFloat()
                    pos to parseHexColor(c)
                }.toTypedArray()
                if (stops.size < 2) return@let null
                val rads = (g.angle ?: 90.0) * Math.PI / 180.0
                // Compose Offset is in PIXELS, not 0..1 fractions. Passing
                // fractions collapsed the gradient into the first pixel (clamped to the
                // navy end-stop). Map fractions to real pixels via a size-aware
                // ShaderBrush so it renders like iOS (UnitPoint).
                object : androidx.compose.ui.graphics.ShaderBrush() {
                    override fun createShader(size: androidx.compose.ui.geometry.Size): android.graphics.Shader {
                        val sx = (0.5 - kotlin.math.sin(rads) / 2).toFloat()
                        val sy = (0.5 + kotlin.math.cos(rads) / 2).toFloat()
                        val ex = (0.5 + kotlin.math.sin(rads) / 2).toFloat()
                        val ey = (0.5 - kotlin.math.cos(rads) / 2).toFloat()
                        return androidx.compose.ui.graphics.LinearGradientShader(
                            from = androidx.compose.ui.geometry.Offset(sx * size.width, sy * size.height),
                            to = androidx.compose.ui.geometry.Offset(ex * size.width, ey * size.height),
                            colors = stops.map { it.second },
                            colorStops = stops.map { it.first },
                        )
                    }
                }
            }

            // PW-10 — restore link rendering helper.
            // `top_right` and `footer_row` draw Restore elsewhere (the top corner, the footer row).
            val restorePlacement = PaywallPurchaseElements.restorePlacement(section.data)
            val showRestoreLink = section.data?.show_restore == true && (restorePlacement == "above" || restorePlacement == "below")
            val restorePosition = restorePlacement
            val restoreText = section.data?.restore_text ?: "Restore Purchases"
            // The restore link's DEFAULT colour was `Color.White.copy(alpha = 0.6f)`, a
            // colour that assumes a dark paywall. On the light one this walk published it drew
            // white-on-white: the link was in the view tree, had its authored border, and could be
            // tapped — and was invisible. iOS has always used `.secondary`, which is grey in light
            // appearance, so one published document gave two different screens.
            //
            // An earlier text-colour defect in a different control, so it takes the same answer: the shared
            // WCAG ladder, which the console and both SDKs agree on. 0.6 alpha is kept so an
            // authored-colour-free restore link still reads as secondary to the CTA.
            val restoreColor = section.data?.restore_text_color?.let { parseHexColor(it) }
                ?: PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = 0.6f)
            // the footer-row Restore keeps 13; the line above / below the CTA is the console's 12
            val restoreFontSize = (section.data?.restore_font_size ?: 13f).sp
            val restoreLineFontSize = PaywallPurchaseElements.restoreLineFontSize(section.data?.restore_font_size).sp
            // The CTA↔Restore gap. Unset keeps the previous hardcoded 8.dp.
            val restoreGap = (section.data?.restore_gap ?: 8f).dp
            // Mirrors iOS `performButtonAction`. Without this Android would
            // parse cta_action/restore_action and ignore them, which is exactly the iOS/Android
            // divergence this wave keeps finding. check:authorability caught it as a dead control.
            val ctaCtx = androidx.compose.ui.platform.LocalContext.current
            fun performButtonAction(action: String?, url: String?, default: String) {
                when (action ?: default) {
                    "restore" -> onRestore()
                    "dismiss" -> onDismiss()
                    "link" -> {
                        onAction(PaywallAction.LINK_TAPPED)   // tell the host before opening the link
                        ai.appdna.sdk.core.ConfigLink.open(ctaCtx, url, source = "paywall")
                    }
                    "purchase" -> onCTATap()
                    // An unrecognised authored action still purchases, as every
                    // unauthored CTA always has, and the host is told it was a custom one.
                    else -> {
                        onAction(PaywallAction.CUSTOM)
                        onCTATap()
                    }
                }
            }

            @Composable
            fun RestoreLink() {
                val ctx = androidx.compose.ui.platform.LocalContext.current
                // QA-R13 — Restore Purchases link is centred inside its
                // CTA section row to match iOS `CTAButton.swift:94-126` which
                // uses a `Button` whose label sits inside a `VStack(spacing:
                // 8) { ... restoreButton ... }` — SwiftUI VStack centers all
                // labels horizontally by default. Android `Column` defaults to
                // Start; without `Alignment.CenterHorizontally` on the column
                // OR `.fillMaxWidth() + textAlign = Center` on the text, the
                // Restore link sticks to the left edge.
                // Restore could be recoloured and resized but never given a FILL, so it
                // could not be made to look like a second button next to the CTA. Unset renders the
                // plain centred link exactly as before; the clip/background go on before the
                // clickable so the ripple follows the authored shape.
                val restoreBg = section.data?.restore_bg_color
                    ?.takeIf { it.isNotEmpty() }?.let { parseHexColor(it) }
                val restoreRadius = (section.data?.restore_corner_radius ?: 0f).dp
                // The `restore_text` element, both halves. iOS has honoured its text style
                // since the element existed and Android read NEITHER half, so a restore link
                // styled in the console looked right on one platform and plain on the other.
                val restoreElementStyle = section.style?.elements?.get("restore_text")
                Text(
                    text = loc("cta.restore_text", restoreText),
                    style = StyleEngine.applyTextStyle(
                        TextStyle(
                            color = restoreColor,
                            fontSize = restoreLineFontSize,
                            textAlign = TextAlign.Center,
                        ),
                        restoreElementStyle?.text_style,
                    ).let {
                        // `cta.restore`: the console's 12 on `text-xs`'s 16 line; an authored size inherits 1.5.
                        PaywallTextPitch.pitched(it, "cta.restore", restoreElementStyle?.text_style?.font_size ?: section.data?.restore_font_size?.toDouble())
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .run {
                            with(StyleEngine) { applyContainerStyle(restoreElementStyle?.elementContainer) }
                        }
                        .then(
                            if (restoreBg != null) {
                                Modifier.clip(RoundedCornerShape(restoreRadius)).background(restoreBg)
                            } else {
                                Modifier
                            },
                        )
                        // The restore link's authored action; unset restores.
                        .clickable { performButtonAction(section.data?.restore_action, section.data?.restore_url, "restore") }
                        .padding(vertical = 8.dp)
                        .semantics {
                            contentDescription = ctx.getString(R.string.appdna_a11y_paywall_restore)
                        },
                )
            }

            // The consent checkbox (`consent_text`): the screen's one state when PaywallScreen provides it.
            val consentLine = PaywallPurchaseElements.consentText(section.data)
            val ownConsent = remember { mutableStateOf(false) }
            val consentState = LocalPaywallConsent.current ?: ownConsent
            // The section's own container (padding, background, border) is around everything the section draws, as the console draws it.
            Column(modifier = PaywallSectionBox.around(Modifier.fillMaxWidth().navigationBarsPadding(), section.style?.container, clips = false)) {
                if (showRestoreLink && restorePosition == "above") {
                    RestoreLink()
                    Spacer(Modifier.height(restoreGap))
                }
                consentLine?.let { line ->
                    PaywallConsentRow(
                        text = loc("cta.consent_text", line),
                        checked = consentState.value,
                        onCheckedChange = { consentState.value = it },
                        cfg = section.data,
                        accentHex = PaywallAccent.ctaHex(config) ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"),
                        pageHex = config.pageBackgroundHex(),
                        looks = section.looks,
                    )
                    // An authored `consent_gap` (0-40), else 8 dp (iOS / console same).
                    Spacer(Modifier.height((PaywallPurchaseElements.consentGap(section.looks) ?: 8f).dp))
                }
                // CTA Button — paints gradient if present, else solid color.
                // Gate enabled state by both
                // `!isPurchasing` AND `selectedPlanId != null` matching iOS
                // `.disabled(isPurchasing || selectedPlanId == nil)` at
                // PaywallRenderer.swift:205. Plus 50% alpha when disabled
                // mirrors SwiftUI's auto-dim on `.disabled`. Was firing
                // onCTATap() with no plan selected — purchase no-op'd or
                // bought a default-fallback plan.
                val ctaEnabled = PaywallPurchaseElements.ctaEnabled(
                    isPurchasing = isPurchasing,
                    hasPlan = selectedPlanId != null,
                    consentRequired = consentLine != null,
                    consentGiven = consentState.value,
                )
                // the authored gated colours, while the unticked consent is what gates the button. iOS parity.
                val ctaGatedLook = if (consentLine != null && !consentState.value && !isPurchasing && selectedPlanId != null)
                    PaywallPurchaseElements.ctaDisabledLook(section.looks) else null
                val ctaFaceColor = ctaGatedLook?.bg?.let { StyleEngine.parseColor(it) } ?: buttonBgColor
                val ctaLabelColor = ctaGatedLook?.text?.let { StyleEngine.parseColor(it) } ?: buttonTextColor
                // QA-R9 — disable Compose's default M3 ripple so the CTA
                // doesn't flash `colorScheme.primary` (purple on the default
                // M3 dark scheme) on tap. iOS `Button` has no ripple equivalent
                // — taps just dim. Compose `clickable {}` uses LocalIndication
                // which is a Material ripple by default; we'd otherwise need
                // to override with a tinted ripple matching the authored CTA
                // colour, which is more bookkeeping than this UX warrants.
                val ctaInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                // CTA corner_radius default 12 matches iOS
                // PaywallCTA.resolvedCornerRadius at PaywallConfig.swift:515
                // `styleObj?.corner_radius ?? corner_radius ?? 12.0`. Was 14.
                // The CTA-section `data.cta.corner_radius` is
                // near-always null; the console authors the main CTA radius via
                // `cta.style.corner_radius`, parsed into `config.cta.corner_radius`
                // (PaywallConfig.kt:885) + surfaced through ctaStyleMap. Resolve the
                // shape from the same source used for bg/text (iOS CTAButton.swift:47
                // resolvedCornerRadius, PaywallPreview.tsx:1363), else a non-default
                // slider value rendered on iOS/preview but always 12 on Android.
                // `cta_shape: pointed` is the hexagon outline instead.
                val ctaShape: androidx.compose.ui.graphics.Shape = if (PaywallPurchaseElements.ctaShape(section.data) == "pointed")
                    PointedCtaShape((section.data?.cta_look?.cta_point_corner_radius ?: 0f).coerceIn(0f, PaywallPurchaseElements.CTA_POINT_CORNER_MAX))
                else RoundedCornerShape((
                    section.data?.cta?.corner_radius?.toFloat()
                        ?: (ctaStyleMap?.get("corner_radius") as? Number)?.toFloat()
                        ?: (sectionCtaStyleMap?.get("corner_radius") as? Number)?.toFloat()
                        ?: config.cta?.corner_radius?.toFloat()
                        ?: 12f
                ).dp)
                // the chunky bottom edge (the onboarding button's `ChunkyEdge`): drawn by the outermost node, so
                // the clip a section or element style applies further in cannot cut it; flat, in the fill, when disabled.
                val ctaFillHex = String.format(java.util.Locale.ROOT, "#%06X", 0xFFFFFF and ctaFaceColor.toArgb())
                val ctaChunky = PaywallPurchaseElements.ctaChunkyEdge(section.data, ctaFillHex, disabled = !ctaEnabled)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        // a soft shadow / glow under the button's shape (and its chunky edge), drawn first, behind
                        // everything: the onboarding button's own modifier, outside the face only.
                        .buttonDropShadow(PaywallPurchaseElements.ctaShadow(section.looks), ctaShape)
                        .then(ctaChunky?.let {
                            Modifier.chunkyBottomEdge(it.width.dp, StyleEngine.parseColor(it.color ?: ctaFillHex), ctaShape)
                        } ?: Modifier)
                        // A second line grows the button instead of squeezing two lines into one line's height.
                        .then(
                            if (PaywallPurchaseElements.ctaSubtitle(section.data) != null) Modifier.heightIn(min = ctaHeight)
                            else Modifier.height(ctaHeight),
                        )
                        .ctaAnimation(config.animation?.cta_animation)
                        // The SECTION's container is on the section's column, not here: its padding was taken out of the button's
                        // own height (a 48 button with 12.5 of section padding drew 19.5 tall).
                        // unfaded when the unticked consent is the one thing gating it and the author said so.
                        // BEFORE `.background(…)`: `alpha` is a layer over what is drawn after it in the chain,
                        // so placed after the fill it faded the label and left the face solid (iOS fades the whole
                        // button, `CTAButton` `.opacity(0.5)`).
                        .alpha(if (ctaEnabled || ctaGatedLook != null || (consentLine != null && !consentState.value && !isPurchasing && selectedPlanId != null &&
                            !PaywallPurchaseElements.consentDimsCta(section.looks))) 1f else 0.5f)
                        // CTA corner_radius default 12 matches iOS
                        // PaywallCTA.resolvedCornerRadius at PaywallConfig.swift:515
                        // `styleObj?.corner_radius ?? corner_radius ?? 12.0`. Was 14.
                        // Apply the fill DIRECTLY with the shape (was .clip()+.then()
                        // which rendered transparent on-device despite buttonBgColor=white per logcat).
                        // An authored cta_gradient (2+ stops) WINS over the solid bg_color, as on iOS and in the console
                        // (the console's CTA editor always writes a bg_color, so the old precedence drew every gradient CTA solid).
                        // Only a gated (disabled) look's own fill replaces it.
                        .background(
                            brush = if (ctaGatedLook?.bg == null && ctaBrush != null) ctaBrush
                                else androidx.compose.ui.graphics.SolidColor(ctaFaceColor),
                            // The one shape resolved above (`ctaShape`), shared with the chunky edge.
                            shape = ctaShape,
                        )
                        // The `button` ELEMENT's own container, which is a different thing
                        // from the section's.
                        //
                        // 🔴 AFTER `.background(…)`, not before it. Compose draws modifiers in
                        // chain order, so a `.border()` placed earlier is painted OVER by the
                        // button's own background and vanishes — and the device frame showed worse
                        // than that: the whole button went white-on-white, because the `.clip()`
                        // this helper applies landed between the Box's size and its fill. One
                        // authored CTA border, one blank button. Placed here the button paints
                        // itself first and the authored border draws on top, which is also what
                        // iOS does (`CTAButton`: `.applyElementStyle` sits outside the `Button`).
                        //
                        // `withoutBackground`: the fill is already resolved into `buttonBgColor`
                        // above, so re-applying it here would paint it a second time at a
                        // different radius.
                        .run {
                            with(StyleEngine) {
                                applyContainerStyle(section.style?.ctaButton?.withoutBackground)
                            }
                        }
                        .clickable(
                            enabled = ctaEnabled,
                            interactionSource = ctaInteraction,
                            indication = null, // QA-R9 — no purple ripple
                        // The CTA's authored action; unset purchases.
                        ) { performButtonAction(section.data?.cta_action, section.data?.cta_url, "purchase") },
                    contentAlignment = Alignment.Center,
                ) {
                    if (isPurchasing) {
                        // Mirror iOS CTAButton.swift:58-69 which shows a spinner
                        // AND "Processing..." text; Android previously showed a bare spinner,
                        // so an in-flight purchase read "Processing..." on iOS but was text-less
                        // on Android. QA-R9 — spinner color follows the authored CTA text color
                        // so a white-CTA + black-text config produces a BLACK spinner (not
                        // white-on-white), and an authored primary-coloured CTA shows white.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = buttonTextColor,
                                strokeWidth = 2.dp,
                            )
                            Text(
                                text = "Processing...",
                                style = buttonTextStyle.copy(color = buttonTextColor),
                            )
                        }
                    } else {
                      Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            // iOS resolution chain.
                            // The CTA-SECTION path (this one, the common case) routes through
                            // iOS CTAButton.swift:63/66 whose default is "Subscribe" — NOT
                            // "Continue" (that's only iOS's no-cta-section top-level fallback,
                            // PaywallRenderer.swift:194). The old "Continue" default here made
                            // an unauthored paywall read "Continue" on Android vs "Subscribe" on
                            // iOS. Inlined (not via helper) because PaywallSectionView is a
                            // separate @Composable scope from PaywallScreen.
                            // The plan's name is appended AFTER loc(), not handed to it as
                            // a fallback. Passing the whole string as the fallback meant a paywall
                            // carrying a translation for `cta.text` got the translation and LOST the
                            // name, so the mitigation vanished on exactly the paywalls hardest to
                            // check. The name goes through `plan.<idx>.name` — the key the plan rows
                            // already use — so both halves are translated. iOS composes in the same
                            // order (`PaywallRenderer.planNameSuffix` + `CTAButton.displayText`).
                            text = appendPlanName(loc(
                                "cta.text",
                                // Round-MZ — selected plan's per-plan cta_text overrides the
                                // section/top-level CTA label (mirrors iOS selectedPlanCtaText).
                                // Resolve the plan list like effectivePlans()/iOS selectedPlan do —
                                // the "plans"-type section first, then top-level config.plans — NOT
                                // this CTA section's own (normally absent) plans, which made the
                                // pinned CTA fall through to "Subscribe" when plans lived only in a
                                // plans section.
                                run {
                                    val ctaPlans = (config.sections.firstOrNull { it.type == "plans" }
                                        ?.data?.plans ?: config.plans).orEmpty()
                                    val selected = ctaPlans.firstOrNull { it.id == selectedPlanId }
                                    selected?.cta_text?.takeIf { it.isNotBlank() }?.let { return@run it }
                                    val authored = config.cta?.text?.takeIf { it.isNotBlank() }
                                        ?: section.data?.cta?.text?.takeIf { it.isNotBlank() }
                                        ?: section.data?.cta_text?.takeIf { it.isNotBlank() }
                                        ?: section.data?.text?.takeIf { it.isNotBlank() }
                                        ?: "Subscribe"
                                    /*
                                     * And when nothing names the plan, the button says it
                                     * anyway. A plan tap that drifts ~14pt is claimed by the
                                     * scrolling container, so the selection does not change and the
                                     * CTA buys the plan chosen before it (measured on iOS).
                                     * The platform behaviour is deliberately left alone; what made
                                     * it a wrong purchase rather than a visible mistake is that
                                     * nothing named what was about to be bought. Measured on dev:
                                     * 6 of 129 plans carried a `cta_text` and 27 of 30 ACTIVE
                                     * multi-plan paywalls had none.
                                     *
                                     * Mirrors iOS `PaywallRenderer.ctaLabel` and the console
                                     * preview's `namePlanOnCta` exactly, including the three
                                     * guards: a single-plan paywall is untouched (no choice to get
                                     * wrong), an authored per-plan label wins outright above, and a
                                     * CTA already containing the plan's name is left alone so
                                     * "Start Annual" cannot become "Start Annual — Annual".
                                     * `displayName` is `label.ifBlank { name }` — the short word an
                                     * author typed, not a price.
                                     */
                                    authored
                                },
                            ), config, selectedPlanId, loc),
                            // QA-R8 — apply resolved CTA text color
                            // (was hardcoded Color.White). An authored white-bg
                            // CTA with black text now actually renders the
                            // authored black instead of white-on-white.
                            style = buttonTextStyle.copy(color = ctaLabelColor),
                        )
                        // The CTA's second line (`cta_subtitle`), as iOS `CTAButton`'s `PaywallCTALabel`; under the
                        // button instead with `cta_subtitle_position: below`.
                        PaywallPurchaseElements.ctaSubtitle(section.data)?.takeIf { PaywallPurchaseElements.ctaSubtitlePosition(section.data) == "inside" }?.let { sub ->
                            loc("cta.subtitle", sub).trim().takeIf { it.isNotEmpty() }?.let { line ->
                                PaywallCtaSubtitle(
                                    text = line,
                                    color = section.data?.cta_look?.cta_subtitle_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                                        ?: ctaLabelColor.copy(alpha = 0.85f),
                                    fontSize = PaywallPurchaseElements.ctaSubtitleFontSize(section.data),
                                )
                            }
                        }
                      }
                    }
                }
                // the second line UNDER the button, outside it, at the Restore link's default ink unless authored.
                if (!isPurchasing && PaywallPurchaseElements.ctaSubtitlePosition(section.data) == "below") {
                    PaywallPurchaseElements.ctaSubtitle(section.data)?.let { sub ->
                        loc("cta.subtitle", sub).trim().takeIf { it.isNotEmpty() }?.let { line ->
                            Spacer(Modifier.height(PaywallPurchaseElements.CTA_SUBTITLE_BELOW_GAP.dp))
                            PaywallCtaSubtitle(
                                text = line,
                                color = section.data?.cta_look?.cta_subtitle_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                                    ?: PaywallTextDefaults.readable(config.pageBackgroundHex()).copy(alpha = 0.6f),
                                fontSize = PaywallPurchaseElements.ctaSubtitleFontSize(section.data),
                                below = true,
                            )
                        }
                    }
                }
                // Extra buttons sit between the CTA and the restore link,
                // matching iOS.
                section.data?.extra_buttons?.takeIf { it.isNotEmpty() }?.let { extras ->
                    Spacer(Modifier.height(restoreGap))
                    PaywallExtraButtons(
                        buttons = extras,
                        // `cta.style.corner_radius` is what the console actually writes, parsed
                        // into `config.cta.corner_radius` — the same resolution this file's own
                        // CTA corner-radius comment documents. A section-data fallback
                        // was dropped: check:authorability showed no console control writes it, so
                        // it would have been a dead reference. (Deliberately not naming that field
                        // here — the gate scans raw source, so a comment mentioning it recreates
                        // the finding it explains.)
                        cornerRadius = config.cta?.corner_radius?.toFloat() ?: 12f,
                        onCTATap = onCTATap,
                        onRestore = onRestore,
                        onDismiss = onDismiss,
                        loc = loc,
                    )
                }
                if (showRestoreLink && restorePosition != "above") {
                    Spacer(Modifier.height(restoreGap))
                    RestoreLink()
                }
                ctaTextLink?.invoke()
                // The row under the CTA: a note chip on the left, and Restore on the right with `footer_row`.
                if (PaywallPurchaseElements.hasFooterRow(section.data)) {
                    Spacer(Modifier.height(restoreGap))
                    // Restore keeps its one line at its own width; the note chip takes what is left and ellipsizes
                    // (a Row measures its unweighted children first, so the chip used to take its full width and
                    // squeeze Restore to "Restore purchas"). iOS / console same.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    ) {
                        PaywallPurchaseElements.footerNoteText(section.data)?.let { note ->
                            // The chip and its help glyph are ONE child of the SpaceBetween row, so the glyph sits
                            // FOOTER_NOTE_HELP_GAP after the chip rather than taking a share of the free space.
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
                                PaywallFooterNoteChip(loc("cta.footer_note", note), section.data, config.pageBackgroundHex(),
                                    modifier = Modifier.weight(1f, fill = false))
                                // The help glyph after the chip; with a URL a tap opens it as a `link` action (iOS / console same).
                                PaywallPurchaseElements.footerNoteHelp(section.data)?.let { help ->
                                    Spacer(Modifier.width(PaywallPurchaseElements.FOOTER_NOTE_HELP_GAP.dp))
                                    PaywallFooterHelpGlyph(help, section.data, config.pageBackgroundHex()) { url ->
                                        performButtonAction("link", url, "link")
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (restorePlacement == "footer_row" && section.data?.show_restore == true) {
                            Text(
                                text = loc("cta.restore_text", section.data.restore_text ?: "Restore"),
                                maxLines = 1,
                                softWrap = false,
                                style = StyleEngine.applyTextStyle(
                                    TextStyle(color = restoreColor, fontSize = restoreFontSize),
                                    section.style?.elements?.get("restore_text")?.text_style,
                                ),
                                modifier = Modifier
                                    .testTag(PaywallPurchaseElements.TAG_RESTORE_FOOTER)
                                    .clickable { performButtonAction(section.data.restore_action, null, "restore") }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        "social_proof" -> {
            // Social proof sub-types
            val subType = section.data?.sub_type ?: "app_rating"
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } }
            ) {
                when (subType) {
                    "countdown" -> {
                        CountdownTimer(
                            seconds = section.data?.countdown_seconds ?: 86400,
                            valueTextStyle = section.style?.elements?.get("value")?.text_style,
                            showDays = section.data?.show_days,
                            showHours = section.data?.show_hours,
                            showMinutes = section.data?.show_minutes,
                            showSeconds = section.data?.show_seconds,
                            onExpireAction = section.data?.on_expire_action,
                            expiredText = section.data?.expired_text?.let { loc("countdown.expired_text", it) },
                            onExpire = onDismiss,
                        )
                    }
                    "award", "stats", "logos", "avatars" -> {
                        // award laurels / big-number stats / press logos, ink off the page (iOS socialProofSection).
                        ai.appdna.sdk.core.SocialProofVariants.resolve(subType, section.data?.proof_items)?.let { resolved ->
                            ai.appdna.sdk.core.SocialProofVariantRow(
                                resolved = resolved,
                                caption = section.data?.text?.let { loc("social_proof.text", it) },
                                ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current),
                                accentHex = section.data?.accent_color,
                                textHex = section.data?.text_color,
                                surfaceHex = LocalPaywallPageHex.current,
                                laurelSizeValue = section.looks?.laurel_size,
                            )
                        }
                    }
                    "trial_badge" -> {
                        // The authored badge colour, else the paywall's accent. iOS `trial_badge` is the same chain.
                        val badgeTint = PaywallAccent.trialBadgeHex(section.data, config)?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                        val trialBadgeStyle = StyleEngine.applyTextStyle(
                            TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = badgeTint),
                            section.style?.elements?.get("value")?.text_style
                        )
                        Text(
                            text = loc("social_proof.trial_badge", section.data?.text ?: "Free Trial"),
                            style = trialBadgeStyle,
                            modifier = Modifier
                                .background(
                                    badgeTint.copy(alpha = 0.15f),
                                    RoundedCornerShape(999.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                    else -> { // app_rating
                        /*
                         * 🔴 A defect iOS had already fixed, on the platform that fix did not touch.
                         *
                         * This was `Color.White.copy(alpha = 0.7f)` — white at 70% over a WHITE
                         * page is nothing, so the review count and the quote simply were not there
                         * on any light paywall. iOS retired the same constant on its side when
                         * a measurement found 1,557 pixels changing between appearances; Android kept
                         * it, so the two platforms disagreed about a line both of them draw.
                         *
                         * On a dark page this is byte-identical to the old constant — `readable`
                         * returns `#FFFFFF` for any page dark enough for white to pass AA — which
                         * is what makes it safe: it moves pixels only where the old value drew
                         * nothing. The same reasoning `subtleOnPage` is documented with.
                         */
                        val socialProofSecondary =
                            PaywallTextDefaults.readable(LocalPaywallPageHex.current).copy(alpha = 0.7f)
                        val socialValueStyle = StyleEngine.applyTextStyle(
                            TextStyle(color = socialProofSecondary, fontSize = 13.sp),
                            section.style?.elements?.get("value")?.text_style
                        )
                        // The `value` element's container, beside the text style it
                        // already honoured (iOS SocialProof.swift).
                        val socialValueModifier = Modifier.run {
                            with(StyleEngine) {
                                applyContainerStyle(section.style?.elements?.get("value")?.elementContainer)
                            }
                        }
                        /*
                         * The caption, above the stars.
                         *
                         * `data.text` decoded, travelled and was drawn by the `countdown` and
                         * `trial_badge` branches and by NOTHING in this one, so an author could
                         * write "Loved by 12,000 runners", see it in the console preview, publish
                         * it, and have no device draw it. One saved section on dev carried `text`
                         * and nothing else and rendered blank for exactly this reason. Above the
                         * stars because that is the reading order of the pattern, and where the
                         * countdown branch puts its own label (iOS SocialProof.swift).
                         */
                        // `star_color` and `caption_position` (`PaywallVariantLooks.rating`): above the stars by default.
                        val (ratingStarHex, captionBelow) = PaywallVariantLooks.rating(section.data?.star_color, section.data?.caption_position)
                        val ratingCaption: @Composable () -> Unit = {
                        section.data?.text?.takeIf { it.isNotBlank() }?.let { caption ->
                            Text(
                                text = loc("social_proof.text", caption),
                                style = StyleEngine.applyTextStyle(
                                    TextStyle(fontSize = 12.sp, color = socialProofSecondary),
                                    section.style?.elements?.get("text")?.text_style,
                                ),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.run {
                                    with(StyleEngine) {
                                        applyContainerStyle(section.style?.elements?.get("text")?.elementContainer)
                                    }
                                },
                            )
                        }
                        }
                        if (!captionBelow) ratingCaption()
                        section.data?.rating?.let { rating ->
                            // \u2014 render 5 fixed stars
                            // with filled/half/outline based on rating instead
                            // of `repeat(rating.toInt())` which dropped the
                            // half-star (4.5\u2605 rendered as 4 solid stars).
                            // Mirrors iOS PaywallRenderer.swift socialProofSection
                            // app_rating star loop.
                            // `star_size` / `star_style: outline` (`reviewStarLook`): an earned star drawn as an
                            // outline, in the section's `star_color` (`PaywallVariantLooks.rating`, amber when unset).
                            val stars = PaywallPurchaseElements.reviewStarLook(section.looks)
                            val starTint = parseHexColor(ratingStarHex)
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag(PaywallVariantLooks.STARS_TAG)) {
                                for (i in 0 until 5) {
                                    val delta = rating - i
                                    val (vector, alpha) = when {
                                        stars.outline -> Icons.Filled.StarBorder to (if (delta >= 0.5) 1f else 0.6f)
                                        delta >= 1.0 -> Icons.Filled.Star to 1f
                                        delta >= 0.5 -> Icons.AutoMirrored.Filled.StarHalf to 1f
                                        else -> Icons.Filled.StarBorder to 0.6f
                                    }
                                    Icon(
                                        imageVector = vector,
                                        contentDescription = null,
                                        tint = starTint.copy(alpha = starTint.alpha * alpha),
                                        modifier = Modifier.size((stars.size ?: 20f).dp).testTag(PaywallPurchaseElements.TAG_REVIEW_STAR),
                                    )
                                }
                            }
                            section.data.review_count?.let { count ->
                                // \u2014 compact count
                                // formatter (e.g. 1245 \u2192 "1.2K") matching iOS
                                // formatCount; was the literal string
                                // "$rating from $count reviews".
                                val compact = formatCompactCount(count)
                                Text(
                                    text = loc("social_proof.review_text", "($compact)"),
                                    style = socialValueStyle,
                                    modifier = socialValueModifier,
                                )
                            }
                        }
                        // `caption_position: below`: the caption under the stars.
                        if (captionBelow) ratingCaption()
                        section.data?.testimonial?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "\"${loc("social_proof.testimonial", it)}\"",
                                /*
                                 * The QUOTE's own element, not the review count's.
                                 *
                                 * It shared `value` with the count, so an author who restyled one
                                 * restyled both and neither could be set alone. iOS gave the quote
                                 * `elements["testimonial"]` in the same change, and
                                 * `paywall-element-style-every-site` caught the half-done version
                                 * immediately — "an element styled on one platform and not the
                                 * other is the divergence class this repo keeps shipping".
                                 */
                                style = StyleEngine.applyTextStyle(
                                    TextStyle(fontSize = 13.sp, color = socialProofSecondary),
                                    section.style?.elements?.get("testimonial")?.text_style,
                                ),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.run {
                                    with(StyleEngine) {
                                        applyContainerStyle(
                                            section.style?.elements?.get("testimonial")?.elementContainer,
                                        )
                                    }
                                },
                            )
                            /*
                             * The attribution, which the generator writes and this section
                             * could not draw. 12 of 22 saved sections on dev carry an `author`,
                             * because the paywall prompt asked for one; it decoded as `author_name`
                             * and reached no renderer. The `testimonial` SECTION has drawn it all
                             * along, which is what makes this a gap rather than a feature: the same
                             * content rendered two ways depending on which section type an author
                             * happened to pick.
                             */
                            section.data.author_name?.takeIf { n -> n.isNotBlank() }?.let { author ->
                                Text(
                                    text = "\u2014 ${loc("social_proof.author_name", author)}",
                                    style = StyleEngine.applyTextStyle(
                                        TextStyle(fontSize = 12.sp, color = socialProofSecondary.copy(alpha = 0.75f)),
                                        section.style?.elements?.get("author_name")?.text_style,
                                    ),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.run {
                                        with(StyleEngine) {
                                            applyContainerStyle(
                                                section.style?.elements?.get("author_name")?.elementContainer,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        "guarantee" -> {
            // Full 4-element VStack matching
            // iOS PaywallRenderer.swift:594-661 (icon + capsule badge + title +
            // description). Was bare 12sp text dropping icon/title/description/
            // accent color/badge styling.
            val accentColor = StyleEngine.parseColor(section.data?.accent_color ?: "#22C55E")
            val hasContent = section.data?.guarantee_text != null
                || section.data?.title != null
                || section.data?.text != null
                || section.data?.description != null
            val look = PaywallPurchaseElements.guaranteeLook(section.data, section.looks)
            val inlineLine = section.data?.guarantee_text ?: section.data?.text
            if (hasContent && look.inline && inlineLine != null) {
                // `guarantee_layout: inline` — ONE centred row: the icon, then the text, no capsule (iOS / console same).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag(PaywallPurchaseElements.TAG_GUARANTEE_INLINE)
                        .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconView(
                        ref = IconReference(library = "sf-symbols", name = look.symbol, color = look.iconHex, size = look.iconSize),
                        defaultSize = look.iconSize,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = loc("guarantee.badge", inlineLine),
                        fontSize = look.fontSize.sp,
                        style = PaywallTextPitch.local("guarantee.text@inline"),
                        color = look.textHex?.let { StyleEngine.parseColor(it) } ?: PaywallTextDefaults.readable(config.pageBackgroundHex()),
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (hasContent) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Icon (SF Symbol → Material via IconView; fallback shield)
                    val iconName = section.data?.icon
                    IconView(
                        ref = IconReference(
                            library = "sf-symbols",
                            name = GuaranteeIcon.symbol(iconName),
                            color = section.data?.accent_color ?: "#22C55E",
                            size = 28f,
                        ),
                        defaultSize = 28f,
                    )
                    // Badge text (capsule)
                    val badge = section.data?.guarantee_text ?: section.data?.text
                    if (badge != null) {
                        val badgeStyle = StyleEngine.applyTextStyle(
                            TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = accentColor),
                            section.style?.elements?.get("badge")?.text_style
                        )
                        Text(
                            text = loc("guarantee.badge", badge),
                            style = badgeStyle,
                            modifier = Modifier
                                .background(accentColor.copy(alpha = 0.15f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    }
                    // Title
                    section.data?.title?.let { title ->
                        val titleStyle = StyleEngine.applyTextStyle(
                            TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
                            section.style?.elements?.get("title")?.text_style
                        ).let { PaywallTextPitch.pitched(it, "guarantee.title") }
                        // The guarantee section's own `title` container.
                        Text(
                            text = loc("guarantee.title", title),
                            style = titleStyle,
                            modifier = Modifier.run {
                                with(StyleEngine) {
                                    applyContainerStyle(section.style?.elements?.get("title")?.elementContainer)
                                }
                            },
                        )
                    }
                    // Description (mirrors iOS fallback chain)
                    val desc = section.data?.description
                        ?: section.data?.title?.let { _ ->
                            section.data.text ?: section.data.guarantee_text
                        }
                    desc?.let {
                        val descStyle = StyleEngine.applyTextStyle(
                            TextStyle(fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), textAlign = TextAlign.Center),
                            section.style?.elements?.get("text")?.text_style
                                ?: section.style?.elements?.get("description")?.text_style
                        ).let { PaywallTextPitch.pitched(it, "guarantee.text") }
                        // The same `text` ?: `description` chain the style above uses, so the two
                        // halves of one element resolve from the same key.
                        Text(
                            text = loc("guarantee.description", it),
                            style = descStyle,
                            modifier = Modifier.run {
                                with(StyleEngine) {
                                    applyContainerStyle(
                                        section.style?.elements?.get("text")?.elementContainer
                                            ?: section.style?.elements?.get("description")?.elementContainer,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
        // Missing sections
        "image" -> if (PaywallPhoneFrame.isPhone(section.data?.image_look?.image_frame) && !section.data?.image_url.isNullOrBlank()) {
            // the image as a phone's screen in a device frame, the device cut at the section's foot.
            val sectionHeight = (section.data?.height ?: 240f).dp
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = PaywallSectionBox.around(Modifier.fillMaxWidth(), section.style?.container).height(sectionHeight).clipToBounds(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val f = PaywallPhoneFrame.resolve(section.data?.image_look?.image_frame, section.data?.image_look?.image_frame_width,
                    section.data?.image_look?.image_frame_color, maxWidth.value.toDouble())
                if (f != null) {
                    val ink = StyleEngine.parseColor(f.color)
                    Box(
                        modifier = Modifier
                            .wrapContentHeight(Alignment.Top, unbounded = true)
                            .width(f.width.dp)
                            .height(sectionHeight + f.outerRadius.dp)
                            .testTag(PaywallPhoneFrame.DEVICE_TAG)
                            .background(ink, RoundedCornerShape(f.outerRadius.dp))
                            .padding(start = f.bezel.dp, end = f.bezel.dp, top = f.bezel.dp),
                    ) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = section.data?.image_url,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(f.screenRadius.dp))
                                .background(Color.White)
                                .then(Modifier.authoredImageSemantics(PaywallImageAccessibility.label(section.data))),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .width(f.pillWidth.dp)
                                .height(f.pillHeight.dp)
                                .testTag(PaywallPhoneFrame.PILL_TAG)
                                .background(ink, RoundedCornerShape(bottomStart = f.pillHeight.dp, bottomEnd = f.pillHeight.dp)),
                        )
                    }
                }
            }
        } else if (!section.data?.image_url.isNullOrBlank()) {
            // No picture, nothing drawn (no reserved height), whatever the height, ratio or bleed: the shared paywall
            // image contract. It drew an empty band of the authored height.
            // `bleed`: edge to edge (the page's side padding cancelled, no radius), optionally fading into the page.
            val bleed = PaywallImageBleed.resolve(
                section.data?.image_look?.bleed, section.data?.image_look?.fade_bottom, section.data?.corner_radius?.toDouble(),
                pagePaddingOf(config),
            )
            // a `bleed_top` hero grows by how far it reaches up (its slot already starts at the top edge); that reach is
            // added at layout ([heightWithTopInset]), where the status bar is known on the first frame.
            val imageHeight = (section.data?.height ?: 240f).dp
            // A picture drawn whole (`contain` / `none`) takes its own height at the column width, up to the authored height,
            // as the console sizes it (maxHeight) and iOS frames it: a fixed box left page-coloured bands round it.
            val hugsPicture = PaywallImageFit.hugsPicture(section.data?.image_look?.image_fit)
            // With an aspect ratio the box is the ratio, the height a maximum, centred ([PaywallImageRatioBox]).
            val ratioBox = PaywallImageRatioBox.applies(section.data?.image_look, heroTop = imageTopOutdent != null)
            val heightMod = if (ratioBox) PaywallImageRatioBox.modifier(section.data?.height, section.data?.image_look?.aspect_ratio)
                else if (imageTopOutdent != null) Modifier.heightWithTopInset(imageHeight, imageTopOutdent, asMaximum = hugsPicture)
                else if (hugsPicture) Modifier.heightIn(max = imageHeight) else Modifier.height(imageHeight)
            Box(
                modifier = Modifier
                    .then(
                        if (bleed.outdent > 0) Modifier.layout { measurable, constraints ->
                            val extra = (bleed.outdent.dp.roundToPx()) * 2
                            val w = if (constraints.hasBoundedWidth) constraints.maxWidth + extra else constraints.maxWidth
                            val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
                        } else Modifier,
                    )
                    .fillMaxWidth()
                    // outside the picture's own height: after it, the padding came out of the picture (a 27 tall one with 16 + 13 was gone).
                    .let { PaywallSectionBox.around(it, section.style?.container) }
                    .then(heightMod)
                    .testTag(PaywallImageTopBleed.HERO_TAG),
            ) {
                ai.appdna.sdk.core.NetworkImage(
                    url = section.data?.image_url,
                    // The console's "Alt Text": TalkBack reads it as the image's description — set on the
                    // section's own node (one node, an image), so it is there while the image loads or fails
                    // as well as once it has drawn. A blank Alt Text makes the image decorative: skipped.
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(heightMod)
                        .clip(RoundedCornerShape(bleed.cornerRadius.dp))
                        .then(Modifier.authoredImageSemantics(PaywallImageAccessibility.label(section.data))),
                    contentScale = PaywallImageFit.scale(section.data?.image_look?.image_fit),
                )
                if (bleed.fade) {
                    val page = StyleEngine.parseColor(config.pageBackgroundHex() ?: "#FFFFFF")
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height((section.data?.height ?: 240f).dp * 0.4f)
                            .testTag(PaywallImageBleed.FADE_TAG)
                            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(page.copy(alpha = 0f), page))),
                    )
                }
            }
        }
        "spacer" -> {
            Spacer(modifier = PaywallSectionBox.around(Modifier, section.style?.container).height(PaywallSpacerHeight.resolve(section.data).dp))
        }
        // Lottie section
        "lottie" -> {
            // The block comes from PaywallMediaSection (shared fixture paywall_media_section_playback).
            PaywallMediaSection.lottieBlock(section.data)?.let { LottieBlockView(block = it) }
        }
        // Rive section
        "rive" -> {
            section.data?.rive_url?.let { url ->
                RiveBlockView(
                    block = RiveBlock(
                        rive_url = url,
                        state_machine = section.data.rive_state_machine,
                        height = section.data.height ?: 200f,
                    )
                )
            }
        }
        // Also handle
        // `video_background` so console-published full-bleed background-video
        // sections render. iOS PaywallRenderer.swift:549 dispatches both
        // strings to the same renderer.
        "video", "video_background" -> {
            // The block, its autoplay, loop and controls come from PaywallMediaSection.
            PaywallMediaSection.videoBlock(section.data)?.let { CoreVideoBlockView(block = it) }
        }
        "testimonial" -> {
            // \u2014 honor `data.layout` (quote / card /
            // minimal / default) matching iOS PaywallRenderer.swift:715-799.
            // Was hardcoded "quote" layout regardless of console value.
            val testimonialLayout = section.data?.layout ?: "quote"
            /*
             * The testimonial section's ink reads the PAGE, not the phone.
             *
             * These three were `Color.White`, `Color.White.copy(alpha = 0.9f)` and
             * `Color.White.copy(alpha = 0.7f)`: a white quote with a white attribution on a light
             * paywall, which is the identical defect earlier fixes swept out of the plan-display
             * arms. The section was missed because it is not a plan arm — the sweep was scoped to
             * `plan_display_style`, and this renders above them.
             *
             * iOS has read the page here all along
             * (`PaywallRenderer.swift:1083`: `PaywallTextDefaults.readable(on: pageBackgroundHex)
             * .opacity(0.7)`), so this is Android catching up rather than a new rule.
             *
             * Byte-identical on any dark page, where `readable` returns `#FFFFFF`.
             */
            val testimonialInk = PaywallTextDefaults.readable(config.pageBackgroundHex())
            val testimonialCard = PaywallTextDefaults.testimonialCard(config.pageBackgroundHex())
            val quoteStyle = StyleEngine.applyTextStyle(
                TextStyle(
                    color = testimonialInk.copy(alpha = 0.9f),
                    fontSize = if (testimonialLayout == "minimal") 12.sp else 14.sp,
                    textAlign = TextAlign.Center,
                ),
                PaywallTestimonialStyle.quote(section.style?.elements?.get("quote")?.text_style, section.data)
            ).let { PaywallTextPitch.pitched(it, "testimonial.quote@$testimonialLayout") }
            val authorNameStyle = StyleEngine.applyTextStyle(
                TextStyle(fontWeight = FontWeight.SemiBold, color = testimonialInk, fontSize = 14.sp),
                PaywallTestimonialStyle.author(section.style?.elements?.get("author_name")?.text_style, section.data)
            ).let { PaywallTextPitch.pitched(it, "testimonial.author") }
            val authorRoleStyle = StyleEngine.applyTextStyle(
                TextStyle(color = testimonialInk.copy(alpha = 0.7f), fontSize = 12.sp),
                section.style?.elements?.get("author_role")?.text_style
            ).let { PaywallTextPitch.pitched(it, "testimonial.role") }
            // The three testimonial elements' containers, from the ElementStylePanel the
            // console shows beside each TextStylePanel. Resolved once; the quote is drawn at TWO
            // sites below (the `minimal` layout has its own), and wiring only one is how
            // borders have reached a device and drawn nowhere.
            val quoteElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("quote")?.elementContainer) }
            }
            val authorNameElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("author_name")?.elementContainer) }
            }
            val authorRoleElementModifier = Modifier.run {
                with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("author_role")?.elementContainer) }
            }
            val cardModifier = if (testimonialLayout == "card") {
                Modifier
                    // The card follows the page its text is read off (`PaywallTextDefaults.testimonialCard`).
                    .background(StyleEngine.parseColor(testimonialCard.fill).copy(alpha = testimonialCard.fillAlpha.toFloat()), RoundedCornerShape(12.dp))
                    .border(1.dp, StyleEngine.parseColor(testimonialCard.border).copy(alpha = testimonialCard.borderAlpha.toFloat()), RoundedCornerShape(12.dp))
                    .padding(16.dp)
            } else Modifier
            // `layout: avatar_leading`: the avatar LEFT of a left-aligned quote, the author under it, on a card.
            if (PaywallVariantLooks.testimonialAvatarLeading(section.data?.layout)) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        // The card follows the page as the `card` layout's does ([PaywallTextDefaults.testimonialCard]).
                        .background(StyleEngine.parseColor(testimonialCard.fill).copy(alpha = testimonialCard.fillAlpha.toFloat()), RoundedCornerShape(12.dp))
                        .border(1.dp, StyleEngine.parseColor(testimonialCard.border).copy(alpha = testimonialCard.borderAlpha.toFloat()), RoundedCornerShape(12.dp))
                        .padding(16.dp)
                        .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
                ) {
                    val side = PaywallVariantLooks.TESTIMONIAL_AVATAR_DP.dp
                    val avatarUrl = section.data?.avatar_url
                    if (!avatarUrl.isNullOrBlank()) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = avatarUrl,
                            modifier = Modifier.size(side).clip(CircleShape).testTag(PaywallVariantLooks.AVATAR_LEADING_TAG),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else {
                        val initials = (section.data?.author_name ?: "").split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }.take(2).joinToString("")
                        Box(
                            modifier = Modifier.size(side).clip(CircleShape).background(ai.appdna.sdk.AppDNA.brandAccentColor().copy(alpha = 0.2f))
                                .testTag(PaywallVariantLooks.AVATAR_LEADING_TAG),
                            contentAlignment = Alignment.Center,
                        ) { Text(initials, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ai.appdna.sdk.AppDNA.brandAccentColor()) }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = loc("testimonial.quote", section.data?.quote ?: section.data?.testimonial ?: ""),
                            style = quoteStyle.copy(textAlign = TextAlign.Start),
                            modifier = quoteElementModifier,
                        )
                        section.data?.author_name?.takeIf { it.isNotBlank() }?.let {
                            Text(
                                "\u2014 ${loc("testimonial.author_name", it)}",
                                style = authorNameStyle.copy(color = testimonialInk.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Normal),
                                modifier = authorNameElementModifier,
                            )
                        }
                    }
                }
            } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .then(cardModifier)
                    .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
            ) {
                // Quote-mark only on "quote" layout
                if (testimonialLayout == "quote") {
                    Text(
                        text = "\u201C",
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Bold,
                        color = ai.appdna.sdk.AppDNA.brandAccentColor(),
                    )
                }
                if (testimonialLayout == "minimal") {
                    /*
                     * The quote, then "\u2014 name" on its OWN line 12dp under it, as iOS and the console draw it.
                     * The name used to be appended to the quote in the quote's style, so it read as the quote's last
                     * words and the `author_name` element's text style and container drew nowhere on this layout.
                     */
                    Text(
                        text = loc("testimonial.quote", section.data?.quote ?: section.data?.testimonial ?: ""),
                        style = quoteStyle,
                        modifier = quoteElementModifier,
                    )
                    val authorPill = PaywallPurchaseElements.testimonialAuthorPill(section.data)
                    if (authorPill != null) section.data?.author_name?.takeIf { it.isNotBlank() }?.let { name ->
                        // `author_bg_color`: the name on a capsule of that colour, no dash (iOS / console same).
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = loc("testimonial.author_name", name),
                            style = StyleEngine.applyTextStyle(
                                TextStyle(color = PaywallTextDefaults.readable(authorPill).copy(alpha = 0.8f), fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                                PaywallTestimonialStyle.author(section.style?.elements?.get("author_name")?.text_style, section.data),
                            ),
                            modifier = Modifier
                                .background(StyleEngine.parseColor(authorPill), RoundedCornerShape(50))
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag(TESTIMONIAL_AUTHOR_PILL_TAG),
                        )
                    }
                    if (authorPill == null) section.data?.author_name?.takeIf { it.isNotBlank() }?.let { name ->
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "\u2014 " + loc("testimonial.author_name", name),
                            style = StyleEngine.applyTextStyle(
                                TextStyle(
                                    color = testimonialInk.copy(alpha = 0.7f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                ),
                                PaywallTestimonialStyle.author(section.style?.elements?.get("author_name")?.text_style, section.data),
                            ).let { PaywallTextPitch.pitched(it, "testimonial.author") },
                            modifier = authorNameElementModifier.testTag(TESTIMONIAL_MINIMAL_AUTHOR_TAG),
                        )
                    }
                } else {
                    Text(
                        text = loc("testimonial.quote", section.data?.quote ?: section.data?.testimonial ?: ""),
                        style = quoteStyle,
                        modifier = quoteElementModifier,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Author avatar (URL) or initials fallback
                        val avatarUrl = section.data?.avatar_url
                        if (!avatarUrl.isNullOrBlank()) {
                            ai.appdna.sdk.core.NetworkImage(
                                url = avatarUrl,
                                modifier = Modifier.size(40.dp).clip(CircleShape),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            section.data?.author_name?.let { name ->
                                val initials = name.split(" ").mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }.take(2).joinToString("")
                                Box(
                                    modifier = Modifier.size(40.dp).clip(CircleShape).background(ai.appdna.sdk.AppDNA.brandAccentColor().copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(initials, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ai.appdna.sdk.AppDNA.brandAccentColor())
                                }
                            }
                        }
                        Column {
                            section.data?.author_name?.let {
                                Text(
                                    loc("testimonial.author_name", it),
                                    style = authorNameStyle,
                                    modifier = authorNameElementModifier,
                                )
                            }
                            section.data?.author_role?.let {
                                Text(
                                    loc("testimonial.author_role", it),
                                    style = authorRoleStyle,
                                    modifier = authorRoleElementModifier,
                                )
                            }
                        }
                    }
                }
            }
            }
        }
        // 12 new paywall section types
        "countdown" -> {
            PaywallCountdownSection(section = section, loc = loc, onDismiss = onDismiss)
        }
        "legal" -> {
            PaywallLegalSection(section = section, loc = loc, onRestore = onRestore)
        }
        "divider" -> {
            PaywallDividerSection(section = section)
        }
        "sticky_footer" -> {
            // Rendered outside scrollable content — see PaywallScreen
        }
        "card" -> {
            PaywallCardSection(section = section, loc = loc)
        }
        "carousel" -> {
            PaywallCarouselSection(section = section, config = config, loc = loc)
        }
        "timeline" -> {
            PaywallTimelineSection(section = section, loc = loc)
        }
        "icon_grid" -> {
            PaywallIconGridSection(section = section, loc = loc)
        }
        "comparison_table" -> {
            PaywallComparisonTableSection(section = section, loc = loc)
        }
        "promo_input" -> {
            PaywallPromoInputSection(
                section = section,
                loc = loc,
                onPromoCodeSubmit = onPromoCodeSubmit,
                // Hoisted state plumbing
                promoCode = promoCode,
                promoState = promoState,
                onPromoCodeChange = onPromoCodeChange,
                onPromoStateChange = onPromoStateChange,
            )
        }
        "toggle" -> {
            PaywallToggleSection(section = section, loc = loc, toggleStates = toggleStates)
        }
        "faq" -> {
            // question rows that expand to their answer.
            PaywallFaqSection(section = section, loc = loc)
        }
        "chart" -> {
            // a line or bar graph, or the before/after pair; nothing to draw draws nothing.
            val pair = ai.appdna.sdk.core.StackedPairModel.from(section.config)
            if (pair != null) {
                ai.appdna.sdk.core.StackedPairView(pair, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            } else {
                ai.appdna.sdk.core.ChartModel.from(section.config)?.let {
                    ai.appdna.sdk.core.ChartView(it, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                }
            }
        }
        "reviews_carousel" -> {
            PaywallReviewsCarouselSection(
                section = section,
                pageBackgroundHex = config.pageBackgroundHex(),
                loc = loc,
            )
        }
    }
    }
}

// MARK: - Countdown section

@Composable
private fun PaywallCountdownSection(
    section: PaywallSection,
    loc: (String, String) -> String,
    /*
     * What `on_expire_action: auto_advance` calls. Defaulted to a no-op so the other call
     * sites of this composable are unaffected, and wired to the paywall's OWN dismiss rather than
     * to `finish()`: the Activity keeps a single dismiss path, and a section reaching past it
     * would skip the guard that stops the SDK dismissing twice.
     */
    onDismiss: () -> Unit = {},
) {
    val duration = section.data?.duration_seconds ?: section.data?.countdown_seconds ?: 3600
    // Render label + layout (boxed/banner/
    // inline) + background_color matching iOS PaywallRenderer.swift
    // :875-901 `countdownSectionView`. DTOs already carry `label`,
    // `label_text`, `background_color` (PaywallConfig.kt:168/182/237) and
    // decoder maps them — pure renderer gap before this fix. Console-
    // authored "Offer ends in 23:59:42" boxed banner with red-tinted
    // backdrop now renders identically across platforms.
    val labelText = section.data?.label_text ?: section.data?.label
    val layout = section.data?.layout ?: ""
    val bgHex = section.data?.background_color ?: when (layout) {
        "boxed", "banner" -> "#FEF2F2"
        else -> null
    }
    val bgColor = bgHex?.let { parseHexColor(it) }
    val cornerRadius = when (layout) {
        "boxed" -> 12.dp
        "banner" -> 0.dp
        else -> 0.dp
    }
    val needsContainer = layout == "boxed" || layout == "banner" || bgColor != null

    val outerModifier = Modifier.fillMaxWidth()
        .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } }
        .let { if (needsContainer && bgColor != null) it.background(bgColor, RoundedCornerShape(cornerRadius)) else it }
        .let { if (needsContainer) it.padding(vertical = 12.dp, horizontal = 16.dp) else it }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = outerModifier,
    ) {
        if (!labelText.isNullOrBlank()) {
            Text(
                text = loc("countdown.label", labelText),
                color = section.data?.label_color?.let { parseHexColor(it) }
                    ?: parseHexColor("#7F1D1D"),
                fontSize = (section.data?.label_font_size ?: 14f).sp,
                style = PaywallTextPitch.local("countdown.label"),
                fontWeight = resolveWeight(section.data?.label_font_weight, FontWeight.SemiBold),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        CountdownTimer(
            seconds = duration,
            valueTextStyle = section.style?.elements?.get("value")?.text_style,
            digitFontSize = section.data?.digit_font_size,
            digitFontWeight = section.data?.digit_font_weight,
            digitColorHex = section.data?.text_color,
            showDays = section.data?.show_days,
            showHours = section.data?.show_hours,
            showMinutes = section.data?.show_minutes,
            showSeconds = section.data?.show_seconds,
            onExpireAction = section.data?.on_expire_action,
            expiredText = section.data?.expired_text?.let { loc("countdown.expired_text", it) },
            onExpire = onDismiss,
            // The Variant the console offers and no renderer read.
            variant = section.data?.variant,
        )
    }
}

// MARK: - Legal section

@Composable
private fun PaywallLegalSection(
    section: PaywallSection,
    loc: (String, String) -> String,
    onRestore: () -> Unit = {},
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val textColor = section.data?.color?.let { parseHexColor(it) } ?: ink.copy(alpha = 0.5f)
    val fontSize = section.data?.font_size ?: 11f
    val textAlignment = when (section.data?.alignment) {
        "left" -> TextAlign.Start
        "right" -> TextAlign.End
        else -> TextAlign.Center
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        section.data?.text?.let { text ->
            // Parse markdown links [text](url)
            // Pass the authored link colour through (accent_color, which the
            // console's Link Color now maps onto at the sync boundary).
            val legalLinkColor = section.data?.accent_color?.let { parseHexColor(it) }
            val annotated = buildAnnotatedStringWithLinks(
                text, legalLinkColor, ai.appdna.sdk.onboarding.LinkUnderline.resolveValue(section.link_underline),
            )
            // The `text` element, which the console's Style tab offers for this section and
            // NEITHER half of which was read on either platform: not the text style, not the
            // container. An author styling the legal paragraph got nothing at all.
            val legalTextElement = section.style?.elements?.get("text")
            androidx.compose.foundation.text.ClickableText(
                text = annotated,
                style = StyleEngine.applyTextStyle(
                    TextStyle(color = textColor, fontSize = fontSize.sp, textAlign = textAlignment),
                    legalTextElement?.text_style,
                ).let { PaywallTextPitch.pitched(it, "legal.text") },
                modifier = Modifier.run {
                    with(StyleEngine) { applyContainerStyle(legalTextElement?.elementContainer) }
                },
                onClick = { offset ->
                    annotated.getStringAnnotations(tag = "URL", start = offset, end = offset)
                        .firstOrNull()?.let { annotation ->
                            // `[Restore](appdna://restore)` is the restore action, as a legal link
                            // `{ "action": "restore" }` is.
                            if (PaywallRestoreLink.isRestore(annotation.item)) {
                                onRestore()
                                return@let
                            }
                            // A markdown link in a legal block is still a
                            // CONFIG-DRIVEN url. It goes through the allowlist like every other.
                            ai.appdna.sdk.core.ConfigLink.open(context, annotation.item, source = "paywall")
                        }
                },
            )
        }
        val links = section.data?.links
        if (!links.isNullOrEmpty()) {
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                links.forEach { link ->
                    val accentColor = section.data.accent_color?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                    Text(
                        text = link.label,
                        color = accentColor,
                        fontSize = fontSize.sp,
                        style = PaywallTextPitch.local("legal.links"),
                        // Route restore-action
                        // links to onRestore callback matching iOS
                        // PaywallRenderer.swift:931-938. Was unconditionally
                        // launching ACTION_VIEW with link.url which for restore
                        // was empty/sentinel — tap was no-op (or crashed) and
                        // hosting users could not restore from the legal block.
                        modifier = Modifier.clickable {
                            if (link.action == "restore") {
                                onRestore()
                            } else if (link.url.isNotBlank()) {
                                // allowlisted. A paywall config that names
                                // `javascript:` or `intent:` here is refused, not opened.
                                ai.appdna.sdk.core.ConfigLink.open(context, link.url, source = "paywall")
                            }
                        },
                    )
                }
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Inline `[label](url)` links in paywall legal text.
 *
 * Was `private`, i.e. file-private, so the OTHER legal renderer
 * (`screens/sections/ModuleSectionWrappers.PaywallLegalSection`, used when a paywall section is
 * embedded in a Screen module) could not reach it and drew a plain `Text` with the brackets
 * visible. `internal` makes it reachable across the module, so there is ONE parser rather than a
 * second copy — a duplicate is how the split happened in the first place. iOS had the mirror of
 * exactly this split and is fixed the same way.
 */
/** Whether legal text carries inline emphasis beyond plain links (which the legal parser has always drawn). */
internal fun legalHasEmphasis(text: String): Boolean = ai.appdna.sdk.core.InlineRichText.has(
    text.replace(Regex("""\[([^\]\n]+)\]\((?:https?://|mailto:|tel:)[^)\s]+\)""", RegexOption.IGNORE_CASE), "$1"),
)

internal fun buildAnnotatedStringWithLinks(
    text: String,
    linkColor: Color? = null,
    // a legal section's `link_underline: false` draws its links with no underline.
    linkUnderline: Boolean = true,
): androidx.compose.ui.text.AnnotatedString {
    // Emphasis (`**bold**`, `*italic*`, `++underline++`, `~~strike~~`, a colour run) goes through the inline rich text
    // every other paywall string uses, links included (same "URL" annotations); a line with links alone keeps the
    // parser below, which also takes a link target that is not http(s). Mirrors iOS `legalMarkdownLinks`.
    if (legalHasEmphasis(text)) {
        return ai.appdna.sdk.core.InlineRichText.annotated(text, linkColor ?: ai.appdna.sdk.core.InlineRichText.defaultLinkColor, linkUnderline)
    }
    val builder = androidx.compose.ui.text.AnnotatedString.Builder()
    val pattern = Regex("\\[([^]]+)]\\(([^)]+)\\)")
    var lastIndex = 0
    pattern.findAll(text).forEach { match ->
        // Add text before the match
        builder.append(text.substring(lastIndex, match.range.first))
        // Add the link text with annotation
        val label = match.groupValues[1]
        val url = match.groupValues[2]
        builder.pushStringAnnotation(tag = "URL", annotation = url)
        builder.pushStyle(
            androidx.compose.ui.text.SpanStyle(
                // The AUTHORED link colour when there is one. This was
                // unconditionally the brand accent, so the console's "Link Color" was ignored even
                // once its value finally reached the device. iOS honours it via `.tint(linkColor)`.
                color = linkColor ?: ai.appdna.sdk.AppDNA.brandAccentColor(),
                textDecoration = if (linkUnderline) androidx.compose.ui.text.style.TextDecoration.Underline else null,
            )
        )
        builder.append(label)
        builder.pop() // style
        builder.pop() // annotation
        lastIndex = match.range.last + 1
    }
    if (lastIndex < text.length) {
        builder.append(text.substring(lastIndex))
    }
    return builder.toAnnotatedString()
}

// MARK: - Divider section

@Composable
private fun PaywallDividerSection(section: PaywallSection) {
    // Divider default `#E5E7EB` matches iOS
    // PaywallRenderer.swift:1003 `data?.color ?? "#E5E7EB"` (light gray
    // hairline). Was `Color.White.copy(alpha = 0.2f)` — invisible on
    // light-themed paywalls. iOS uses an absolute hex default that works
    // on both light + dark; mirror that here.
    val dividerColor = section.data?.color?.let { parseHexColor(it) } ?: parseHexColor("#E5E7EB")
    val thickness = section.data?.thickness ?: 1f
    val lineStyle = section.data?.line_style ?: "solid"
    val mTop = section.data?.margin_top ?: 8f
    val mBottom = section.data?.margin_bottom ?: 8f
    val mH = section.data?.margin_horizontal ?: 0f

    Box(
        modifier = Modifier
            .padding(top = mTop.dp, bottom = mBottom.dp, start = mH.dp, end = mH.dp)
            .fillMaxWidth(),
    ) {
        val labelText = section.data?.label_text
        if (labelText != null) {
            // Divider with centered label
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                DividerLine(color = dividerColor, thickness = thickness, style = lineStyle, modifier = Modifier.weight(1f))
                Text(
                    text = labelText,
                    // Divider label default
                    // `#9CA3AF` matches iOS PaywallRenderer.swift:1017
                    // `data?.labelColor ?? "#9CA3AF"`. Was 50%-white —
                    // invisible on light paywalls.
                    color = section.data.label_color?.let { parseHexColor(it) } ?: parseHexColor("#9CA3AF"),
                    fontSize = (section.data.label_font_size ?: 12f).sp,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .background(
                            section.data.label_bg_color?.let { parseHexColor(it) } ?: Color.Transparent,
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 4.dp),
                )
                DividerLine(color = dividerColor, thickness = thickness, style = lineStyle, modifier = Modifier.weight(1f))
            }
        } else {
            DividerLine(color = dividerColor, thickness = thickness, style = lineStyle, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DividerLine(color: Color, thickness: Float, style: String, modifier: Modifier = Modifier) {
    when (style) {
        "dashed", "dotted" -> {
            val dashLength = if (style == "dashed") 6f else 2f
            val gapLength = if (style == "dashed") 3f else 2f
            androidx.compose.foundation.Canvas(
                modifier = modifier.height(thickness.dp),
            ) {
                drawLine(
                    color = color,
                    start = androidx.compose.ui.geometry.Offset(0f, size.height / 2),
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2),
                    strokeWidth = thickness,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                        floatArrayOf(dashLength * density, gapLength * density),
                        0f,
                    ),
                )
            }
        }
        else -> { // solid
            Divider(
                thickness = thickness.dp,
                color = color,
                modifier = modifier,
            )
        }
    }
}

// MARK: - Card section

@Composable
private fun PaywallCardSection(
    section: PaywallSection,
    loc: (String, String) -> String,
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    // The console's keys first (`card_text_color`, `card_bg_color`, `card_border_radius`, `card_padding`, `body`), which
    // its controls wrote and no renderer read (iOS same).
    val ink = section.data?.card_text_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
        ?: PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val radius = section.data?.card_border_radius ?: section.data?.corner_radius ?: 16f
    val bgColor = (section.data?.card_bg_color ?: section.data?.background_color)?.let { parseHexColor(it) } ?: ink.copy(alpha = 0.08f)
    val borderClr = section.data?.border_color?.let { parseHexColor(it) } ?: ink.copy(alpha = 0.15f)

    Card(
        shape = RoundedCornerShape(radius.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderClr, RoundedCornerShape(radius.dp))
            .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        Column(modifier = Modifier.padding((section.data?.card_padding ?: section.data?.padding ?: 16f).dp)) {
            section.data?.title?.let {
                Text(
                    text = loc("card.title", it),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    style = PaywallTextPitch.local("card.title"),
                    color = ink,
                )
                Spacer(Modifier.height(4.dp))
            }
            section.data?.subtitle?.let {
                Text(
                    text = loc("card.subtitle", it),
                    fontSize = 14.sp,
                    color = ink.copy(alpha = 0.8f),
                )
                Spacer(Modifier.height(8.dp))
            }
            (section.data?.text ?: section.data?.body)?.let {
                Text(
                    text = loc("card.body", it),
                    fontSize = 14.sp,
                    style = PaywallTextPitch.local("card.body"),
                    color = ink.copy(alpha = 0.9f),
                )
            }
        }
    }
}

// MARK: - Carousel section

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaywallCarouselSection(
    section: PaywallSection,
    config: PaywallConfig,
    loc: (String, String) -> String,
) {
    val pages = section.data?.pages ?: return
    if (pages.isEmpty()) return
    /*
     * A carousel page's title and subtitle were hard-coded white, so a carousel on a
     * light paywall showed its heading as nothing. `ink` is the readable colour for THIS page and
     * each use keeps the alpha it had: a dark paywall draws exactly what it drew before.
     */
    val ink = PaywallTextDefaults.readable(config.pageBackgroundHex())
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val coroutineScope = rememberCoroutineScope()
    val autoScroll = section.data.auto_scroll ?: false
    val intervalMs = section.data.auto_scroll_interval_ms ?: 3000
    val showIndicators = section.data.show_indicators ?: true

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().height((section.data.height ?: 200f).dp),
        ) { pageIdx ->
            val page = pages[pageIdx]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
            ) {
                page.children?.forEach { child ->
                    child.data?.title?.let {
                        Text(text = it, fontWeight = FontWeight.Bold, color = ink, fontSize = 16.sp)
                        Spacer(Modifier.height(4.dp))
                    }
                    child.data?.subtitle?.let {
                        Text(text = it, color = ink.copy(alpha = 0.8f), fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                    }
                    child.data?.image_url?.let { url ->
                        ai.appdna.sdk.core.NetworkImage(
                            url = url,
                            modifier = Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    }
                }
            }
        }

        if (showIndicators) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) { idx ->
                    /*
                     * An indicator nobody authored, READ OFF THE PAGE. Both of these were
                     * white — the active dot opaque, the rest at 30% — so a carousel on a light
                     * paywall showed no dots at all and the reader had no way to know how many
                     * pages there were. Byte-identical on a dark page.
                     */
                    val activeColor = section.data.indicator_active_color?.let { parseHexColor(it) }
                        ?: PaywallTextDefaults.readable(config.pageBackgroundHex())
                    val inactiveColor = section.data.indicator_color?.let { parseHexColor(it) }
                        ?: PaywallTextDefaults.subtleOnPage(config.pageBackgroundHex())
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (idx == pagerState.currentPage) activeColor else inactiveColor),
                    )
                }
            }
        }
    }

    // Auto-scroll
    if (autoScroll) {
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(intervalMs.toLong())
                val nextPage = (pagerState.currentPage + 1) % pages.size
                pagerState.animateScrollToPage(nextPage)
            }
        }
    }
}

// MARK: - Timeline section

@Composable
private fun PaywallTimelineSection(
    section: PaywallSection,
    loc: (String, String) -> String,
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val items = section.data?.items ?: return
    // The icon-disc look (`marker_style: icon_disc`); absent keeps the dots below exactly.
    if (PaywallPurchaseElements.isIconDisc(section.data)) {
        PaywallIconDiscTimeline(
            items = items,
            cfg = section.data,
            pageHex = LocalPaywallPageHex.current,
            loc = loc,
            modifier = Modifier.run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
            looks = PaywallSectionLooks.of(section),
        )
        return
    }
    val isCompact = section.data.compact ?: false
    val showLine = section.data.show_line ?: true

    // QA-R12 \u2014 full restructure to match iOS vertical timeline
    // (`PaywallRenderer.swift:1267-1340`). Was rendering each item as a
    // self-contained Row with a 24dp circle + 24dp-tall 2dp line stacked
    // below \u2014 visually a chain of large bubbles. iOS uses:
    //   \u2022 8dp accent dots (not 24dp bubbles)
    //   \u2022 1dp-wide hairline connector at `itemSpacing` height (20dp normal,
    //     12dp compact) drawn ONLY between adjacent dots
    //   \u2022 dot color * 0.6 opacity, connector color * 0.25 opacity
    //   \u2022 two sibling columns: left = continuous chain of dots+lines,
    //     right = chain of (title + subtitle) labels with no inter-row gap
    //   \u2022 5dp top inset on the left chain so the first dot aligns to text
    //     baseline
    // The 30/60/90 "misalignment" reported in device QA is the proportion
    // mismatch \u2014 Android's 24dp circles dominated the layout, while iOS's
    // tiny accent dots act as a subtle visual rail.
    val connectorColor = section.data.line_color?.let { parseHexColor(it) }
        ?: section.style?.elements?.get("connector")?.text_style?.color?.let { parseHexColor(it) }
        ?: ink
    val titleFontSize = (section.data.font_size ?: 14f).sp
    val itemSpacing = if (isCompact) 12.dp else 20.dp

    // iOS centers the timeline block (PaywallRenderer.swift:1267-1340).
    // Wrap in a full-width Box and let the Row be content-sized + centered, instead
    // of a fillMaxWidth Row whose titles were left-pinned via weight(1f).
    Box(
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
        contentAlignment = Alignment.Center,
    ) {
        // Per-item Row at IntrinsicSize.Min so the left rail (dot +
        // connector) is exactly as tall as THIS item's title+subtitle, keeping
        // each dot aligned to its own title instead of two independent chains
        // drifting (left height 8dp+itemSpacing != right title+spacer height).
        Column(modifier = Modifier.wrapContentWidth()) {
            items.forEachIndexed { index, item ->
                val baseStatusColor = when (item.status) {
                    "completed" -> parseHexColor(section.data.completed_color ?: "#22C55E")
                    "current" -> parseHexColor(section.data.current_color ?: (ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"))
                    else -> parseHexColor(section.data.upcoming_color ?: "#666666")
                }
                val statusColor = item.color?.let { parseHexColor(it) } ?: baseStatusColor
                val isLast = index == items.size - 1
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.height(IntrinsicSize.Min),
                ) {
                    // Left rail: dot pinned to the title's top, connector fills
                    // the remaining intrinsic height down toward the next dot.
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxHeight().padding(top = 3.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.6f)),
                        )
                        if (showLine && !isLast) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .weight(1f)
                                    .background(connectorColor.copy(alpha = 0.25f)),
                            )
                        }
                    }
                    // Right: title + subtitle. Bottom padding = itemSpacing gives
                    // the vertical rhythm AND drives the Row's intrinsic height,
                    // which the connector then spans.
                    Column(
                        modifier = Modifier
                            .wrapContentWidth()
                            .padding(bottom = if (isLast) 0.dp else itemSpacing),
                    ) {
                        item.title?.let {
                            Text(text = it, fontWeight = FontWeight.SemiBold, color = ink, fontSize = titleFontSize, style = PaywallTextPitch.local("timeline.title"))
                        }
                        item.subtitle?.let {
                            Text(text = it, color = ink.copy(alpha = 0.7f), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Icon grid section

@Composable
private fun PaywallIconGridSection(
    section: PaywallSection,
    loc: (String, String) -> String,
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val items = section.data?.items ?: return
    val columnCount = section.data.columns ?: 3
    val gridSpacing = section.data.spacing ?: 16f
    val iconSz = section.data.icon_size ?: 32f
    val iconClr = section.data.icon_color?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()

    val titleStyle = section.style?.elements?.get("title")?.text_style
    val descStyle = section.style?.elements?.get("description")?.text_style
    // And their containers, from the ElementStylePanel beside each TextStylePanel.
    val titleElementModifier = Modifier.run {
        with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("title")?.elementContainer) }
    }
    val descElementModifier = Modifier.run {
        with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("description")?.elementContainer) }
    }

    // Manual grid since LazyVerticalGrid can't be nested in scrollable Column
    val chunked = items.chunked(columnCount)
    Column(
        verticalArrangement = Arrangement.spacedBy(gridSpacing.dp),
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        chunked.forEach { rowItems ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(gridSpacing.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                rowItems.forEach { item ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f),
                    ) {
                        item.icon?.let { icon ->
                            // An emoji or a shared name draws through `NamedIcon`, as the features list does
                            // (`IconGridIcon`); anything else keeps the SF Symbol path below.
                            val gridKind = ai.appdna.sdk.core.IconGridIcon.kind(icon)
                            val gridHex = section.data.icon_color ?: ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1"
                            // A name the SF Symbol path cannot draw either (no Material twin, no emoji) goes through
                            // `NamedIcon` too, as iOS does when `UIImage(systemName:)` has nothing: its tinted placeholder.
                            val sfRef = IconReference(library = "sf-symbols", name = icon.trim())
                            val sfDraws = ai.appdna.sdk.core.iconVector(sfRef) != null ||
                                ai.appdna.sdk.core.SFSymbolMapping.toEmoji[icon.trim()] != null
                            if (gridKind == "emoji" || gridKind == "named" || (gridKind == "symbol" && !sfDraws)) {
                                val ref = ai.appdna.sdk.core.NamedIcon.reference(icon.trim())!!
                                IconView(
                                    ref = if (ref.color.isNullOrBlank()) ref.copy(color = gridHex) else ref,
                                    modifier = Modifier.size(iconSz.dp),
                                    defaultSize = iconSz,
                                )
                            } else {
                                // An SF Symbol name, as iOS draws it (`Image(systemName:)`); a Material name still draws,
                                // because the SF Symbol path tries the name as a Material name too.
                                IconView(
                                    // Tinted as iOS tints it: the section's icon_color, else the brand accent, else #6366F1.
                                    ref = IconReference(
                                        library = "sf-symbols", name = icon, size = iconSz,
                                        color = section.data.icon_color ?: ai.appdna.sdk.AppDNA.brandAccentHex ?: "#6366F1",
                                    ),
                                    modifier = Modifier.size(iconSz.dp),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        val itemLabel = item.label ?: item.title
                        itemLabel?.let {
                            val ts = if (titleStyle != null) StyleEngine.applyTextStyle(
                                TextStyle(fontWeight = FontWeight.Medium, color = ink, fontSize = 12.sp, textAlign = TextAlign.Center),
                                titleStyle,
                            ) else TextStyle(fontWeight = FontWeight.Medium, color = ink, fontSize = 12.sp, textAlign = TextAlign.Center)
                            Text(text = it, style = ts, textAlign = TextAlign.Center, modifier = titleElementModifier)
                        }
                        val itemDesc = item.description ?: item.subtitle
                        itemDesc?.let {
                            val ds = if (descStyle != null) StyleEngine.applyTextStyle(
                                TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 10.sp, textAlign = TextAlign.Center),
                                descStyle,
                            ) else TextStyle(color = ink.copy(alpha = 0.6f), fontSize = 10.sp, textAlign = TextAlign.Center)
                            Text(text = it, style = ds, textAlign = TextAlign.Center, modifier = descElementModifier)
                        }
                    }
                }
                // Fill remaining slots for last row
                repeat(columnCount - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

// MARK: - Comparison table section

@Composable
internal fun PaywallComparisonTableSection(
    section: PaywallSection,
    loc: (String, String) -> String,
) {
    val rows = section.data?.rows ?: return
    // every colour, size and label comes from the one resolver; nothing here is a constant. The header row
    // was a fixed `#F9FAFB` and the text the Material theme's, so a dark paywall could draw its headers on near-white.
    val pageHex = LocalPaywallPageHex.current
    val t = PaywallComparisonTableStyle.resolve(section.data, pageHex)
    // The cells are positional: with no columns there is nothing to line them up against (docs, both platforms).
    if (t.columns.isEmpty()) return
    val highlightClr = t.highlightHex?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()
    val borderClr = parseHexColor(t.borderHex)
    val headerBg = t.headerBgHex?.let { parseHexColor(it) }
        ?: PaywallTextDefaults.readable(pageHex).copy(alpha = PaywallComparisonTableStyle.DEFAULT_HEADER_ALPHA)
    val headerWeight = FontWeight(t.headerFontWeight)
    val cellWeight = FontWeight(t.cellFontWeight)
    val cellText = parseHexColor(t.cellTextHex)
    val altBg = t.rowAltBgHex?.let { parseHexColor(it) }
    val radius = t.cornerRadius.toFloat()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("paywall-comparison-table")
            .clip(RoundedCornerShape(radius.dp))
            .border(1.dp, borderClr, RoundedCornerShape(radius.dp))
            .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth().background(headerBg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = t.featureHeader,
                fontWeight = headerWeight,
                fontSize = t.headerFontSize.sp,
                color = parseHexColor(t.headerTextHex).copy(alpha = 0.7f),
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 10.dp),
            )
            t.columns.forEach { col ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (col.highlighted) highlightClr.copy(alpha = 0.15f) else Color.Transparent)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = col.label,
                        fontWeight = headerWeight,
                        fontSize = t.headerFontSize.sp,
                        color = parseHexColor(col.headerTextHex),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Divider(color = borderClr, thickness = 1.dp)

        // Data rows
        rows.forEachIndexed { rowIdx, row ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (rowIdx % 2 == 1 && altBg != null) altBg else Color.Transparent),
            ) {
                Text(
                    text = row.feature,
                    fontSize = t.cellFontSize.sp,
                    fontWeight = cellWeight,
                    color = cellText.copy(alpha = t.featureTextAlpha.toFloat()),
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 8.dp),
                )
                // Every column gets a cell, so a row with fewer values keeps its cells under their headers.
                t.columns.forEachIndexed { valIdx, col ->
                    val value = row.values.getOrNull(valIdx) ?: ""
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(if (col.highlighted) highlightClr.copy(alpha = 0.08f) else Color.Transparent)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val iconSize = (t.cellFontSize + 2).sp
                        when (PaywallComparisonTableStyle.cellKind(value)) {
                            "check" -> Text("✓", color = parseHexColor(col.checkHex), fontWeight = FontWeight.Bold, fontSize = iconSize)
                            "cross" -> Text("✕", color = parseHexColor(t.crossHex), fontWeight = FontWeight.Bold, fontSize = iconSize)
                            "partial" -> Text("—", color = parseHexColor(t.partialHex), fontWeight = FontWeight.Bold, fontSize = iconSize)
                            else -> Text(value, fontSize = t.cellFontSize.sp, fontWeight = cellWeight, color = cellText, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            if (rowIdx < rows.size - 1) {
                Divider(color = borderClr.copy(alpha = 0.3f), thickness = 0.5.dp)
            }
        }
    }
}

// MARK: - Promo input section

// `internal` (not private) so PromoCodeFallbackTest can drive the no-delegate
// branch directly. That branch used to accept any non-blank code.
@Composable
internal fun PaywallPromoInputSection(
    section: PaywallSection,
    loc: (String, String) -> String,
    onPromoCodeSubmit: ((String, (Boolean) -> Unit) -> Unit)? = null,
    // State hoisted to parent so CTA tap handlers can read
    // the validated code. When omitted (e.g. legacy callers), falls back to
    // local state.
    promoCode: String? = null,
    promoState: String? = null,
    onPromoCodeChange: ((String) -> Unit)? = null,
    onPromoStateChange: ((String) -> Unit)? = null,
) {
    // Local fallback when parent did not hoist
    var localPromoCode by remember { mutableStateOf("") }
    var localPromoState by remember { mutableStateOf("idle") }
    val effectivePromoCode = promoCode ?: localPromoCode
    val effectivePromoState = promoState ?: localPromoState
    val updateCode: (String) -> Unit = { newCode ->
        if (onPromoCodeChange != null) onPromoCodeChange(newCode) else localPromoCode = newCode
    }
    val updateState: (String) -> Unit = { newState ->
        if (onPromoStateChange != null) onPromoStateChange(newState) else localPromoState = newState
    }

    Column(
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            // the field's own fill, ink, placeholder, border and radius ([PromoFieldStyle]); the ink is read off
            // the FIELD, not the theme (theme onSurface was light on the near-white fill in dark mode).
            val field = PromoFieldStyle.resolve(section.data)
            val ink = parseHexColor(field.ink)
            TextField(
                value = effectivePromoCode,
                onValueChange = updateCode,
                placeholder = {
                    Text(
                        section.data?.placeholder ?: "Promo code",
                        color = field.placeholder?.let { parseHexColor(it) } ?: ink.copy(alpha = 0.5f),
                    )
                },
                modifier = Modifier.weight(1f).then(
                    if (field.border != null && field.borderWidth > 0f) {
                        Modifier.border(field.borderWidth.dp, parseHexColor(field.border), RoundedCornerShape(field.radius.dp))
                    } else Modifier,
                ),
                singleLine = true,
                shape = RoundedCornerShape(field.radius.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = parseHexColor(field.fill),
                    unfocusedContainerColor = parseHexColor(field.fill),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = ink,
                    unfocusedTextColor = ink,
                    cursorColor = ink,
                ),
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = (field.inputFontSize ?: 14f).sp),
            )
            Button(
                onClick = {
                    updateState("loading")
                    // Submit promo code via delegate callback
                    if (onPromoCodeSubmit != null) {
                        onPromoCodeSubmit(effectivePromoCode) { isValid ->
                            updateState(if (isValid) "success" else "error")
                        }
                    } else {
                        // No delegate configured — we cannot validate the code, so we
                        // must NOT report success. The old "any non-empty string is
                        // valid" fallback showed "Code applied!" for anything the user
                        // typed, and then folded that unvalidated string into purchase
                        // metadata as `promo_code` (see onCTATap). Rejecting matches
                        // every delegate default on every platform.
                        Log.warning(
                            "Promo code submitted but no AppDNAPaywallDelegate is registered — " +
                                "rejecting. Implement onPromoCodeSubmit to validate codes."
                        )
                        updateState("error")
                    }
                },
                enabled = effectivePromoState != "loading",
                shape = RoundedCornerShape(field.radius.dp),
                // the label reads on the BUTTON's fill ([PromoFieldStyle]), not the theme's onPrimary.
                colors = ButtonDefaults.buttonColors(
                    containerColor = parseHexColor(field.buttonFill),
                    contentColor = parseHexColor(field.buttonInk),
                ),
            ) {
                Text(
                    text = loc("promo.button", section.data?.button_text ?: "Apply"),
                    fontWeight = field.buttonFontWeight?.let { resolveWeight(it, FontWeight.SemiBold) } ?: FontWeight.SemiBold,
                    fontSize = (field.buttonFontSize ?: 14f).sp,
                    color = parseHexColor(field.buttonInk),
                )
            }
        }
        when (effectivePromoState) {
            "success" -> {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = section.data?.success_text ?: "Code applied!",
                    color = Color(0xFF22C55E),
                    fontSize = 12.sp,
                )
            }
            "error" -> {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = section.data?.error_text ?: "Invalid code",
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                )
            }
        }
    }
}

// MARK: - Toggle section

/** Test tags the FAQ render tests read. */
internal object PaywallFaqTags {
    const val QUESTION = "appdna_paywall_faq_question"
    const val ANSWER = "appdna_paywall_faq_answer"
}

/**
 * the paywall `faq` section: an optional title over question rows that expand to their answer. A tap toggles a
 * row; several can be open; `expand_first` opens the first. Questions in `question_color` (default: the page's readable
 * ink), answers in `answer_color` (default: that ink at 70%), hairlines in `divider_color` (default: ink at 12%). iOS:
 * PaywallFaqSection.swift; console: PaywallPreview `case 'faq'`; fixture `dto_parsing/paywall_faq_section`.
 */
@Composable
private fun PaywallFaqSection(section: PaywallSection, loc: (String, String) -> String) {
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val q = section.data?.question_color?.let { parseHexColor(it) } ?: ink
    val a = section.data?.answer_color?.let { parseHexColor(it) } ?: q.copy(alpha = 0.7f)
    val div = section.data?.divider_color?.let { parseHexColor(it) } ?: q.copy(alpha = 0.12f)
    val items = section.data?.faq_items.orEmpty()
    val open = remember(items.size) { androidx.compose.runtime.mutableStateListOf<Int>().apply { if (section.data?.expand_first == true && items.isNotEmpty()) add(0) } }
    Column(modifier = Modifier.fillMaxWidth()) {
        section.data?.title?.takeIf { it.isNotBlank() }?.let {
            Text(loc("faq.title", it), color = q, fontSize = 20.sp, style = PaywallTextPitch.local("faq.title"), fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        }
        items.forEachIndexed { i, item ->
            val isOpen = i in open
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(PaywallFaqTags.QUESTION)
                    .clickable(onClickLabel = if (isOpen) "Collapse" else "Expand") { if (isOpen) open.remove(i) else open.add(i) }
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(loc("faq.$i.question", item.question), color = q, fontSize = 16.sp, style = PaywallTextPitch.local("faq.question"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material.icons.Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = q.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp).rotate(if (isOpen) 180f else 0f),
                )
            }
            androidx.compose.animation.AnimatedVisibility(visible = isOpen && item.answer.isNotBlank()) {
                Text(loc("faq.$i.answer", item.answer), color = a, fontSize = 15.sp, style = PaywallTextPitch.local("faq.answer"),
                    modifier = Modifier.padding(bottom = 14.dp).testTag(PaywallFaqTags.ANSWER))
            }
            if (i < items.size - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(div))
        }
    }
}

@Composable
private fun PaywallToggleSection(
    section: PaywallSection,
    loc: (String, String) -> String,
    toggleStates: MutableMap<String, Boolean> = mutableMapOf(),
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    val toggleKey = section.data?.label ?: "toggle_${section.type}"
    var isToggled by remember { mutableStateOf(toggleStates[toggleKey] ?: section.data?.default_value ?: false) }
    val onColor = section.data?.on_color?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        section.data?.icon?.let { iconName ->
            IconView(
                ref = IconReference(library = "material", name = iconName, size = 24f, color = section.data?.accent_color),
                modifier = Modifier.size(24.dp).padding(end = 8.dp),
            )
            Spacer(Modifier.width(8.dp))
        }

        Column(modifier = Modifier.weight(1f)) {
            section.data?.label?.let {
                Text(
                    text = loc("toggle.label", it),
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    style = PaywallTextPitch.local("toggle.label"),
                    color = section.data.label_color_val?.let { c -> parseHexColor(c) } ?: ink,
                )
            }
            section.data?.description?.let {
                Text(
                    text = loc("toggle.description", it),
                    fontSize = 12.sp,
                    // Default #9CA3AF matches iOS
                    // PaywallRenderer.swift:1545. Was Color.White 0.6 alpha →
                    // invisible on #FFFFFF paywall background.
                    color = section.data.description_color?.let { c -> parseHexColor(c) } ?: parseHexColor("#9CA3AF"),
                )
            }
        }

        Switch(
            checked = isToggled,
            onCheckedChange = { isToggled = it; toggleStates[toggleKey] = it },
            colors = SwitchDefaults.colors(checkedTrackColor = onColor),
        )
    }
}

// MARK: - Reviews carousel section

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaywallReviewsCarouselSection(
    section: PaywallSection,
    /**
     * The page this section is drawn on, so a colour nobody authored can be read off it.
     *
     * The hex rather than the whole `PaywallConfig`: this composable needs one fact about the
     * document and taking all of it would make the dependency look larger than it is. iOS reads
     * the same value from the environment (`\.paywallBackgroundHex`).
     */
    pageBackgroundHex: String?,
    loc: (String, String) -> String,
) {
    val reviews = section.data?.reviews ?: return
    if (reviews.isEmpty()) return
    /*
     * Every colour below was a hard-coded white, so this whole section was legible
     * only on a dark page: the quote, the author, the date, the avatar circle and the pager dots.
     * `ink` is the readable colour FOR THIS PAGE and each use keeps the alpha it had, so a dark
     * paywall draws exactly the pixels it drew before and a light one becomes readable.
     */
    val ink = PaywallTextDefaults.readable(pageBackgroundHex)
    val pagerState = rememberPagerState(pageCount = { reviews.size })
    val autoScroll = section.data.auto_scroll ?: true
    val intervalMs = section.data.auto_scroll_interval_ms ?: 4000
    val showStars = section.data.show_rating_stars ?: true
    val starClr = section.data.star_color?.let { parseHexColor(it) } ?: Color(0xFFFBBF24)
    val textStyleConfig = section.style?.elements?.get("text")?.text_style
    val authorStyleConfig = section.style?.elements?.get("author")?.text_style
    // The container halves of the same two elements. `card` already had one; the console's
    // ElementStylePanel writes one for `text` and `author` too, and neither was read.
    val quoteElementModifier = Modifier.run {
        with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("text")?.elementContainer) }
    }
    val authorElementModifier = Modifier.run {
        with(StyleEngine) { applyContainerStyle(section.style?.elements?.get("author")?.elementContainer) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().height(180.dp),
        ) { pageIdx ->
            val review = reviews[pageIdx]
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                // The `card` element's container, which iOS has applied to this very view
                // (`cardStyle: elements["card"].container`) and Android never read.
                // An authored review card drew a border on one platform and nothing on the other;
                // the cross-platform half of the element gate is what found it.
                modifier = Modifier
                    .fillMaxSize()
                    .run {
                        with(StyleEngine) {
                            applyContainerStyle(section.style?.elements?.get("card")?.elementContainer)
                        }
                    }
                    .padding(16.dp),
            ) {
                // Star rating
                if (showStars && review.rating != null) {
                    // `star_size` / `star_style: outline` (`reviewStarLook`): an earned star drawn as an outline,
                    // an unearned one faded so the row still reads as a rating.
                    val stars = PaywallPurchaseElements.reviewStarLook(section.looks)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(5) { star ->
                            val earned = star < review.rating.toInt()
                            Text(
                                text = if (earned && !stars.outline) "\u2605" else "\u2606",
                                color = if (stars.outline && !earned) starClr.copy(alpha = starClr.alpha * 0.4f) else starClr,
                                fontSize = (stars.size ?: 16f).sp,
                                modifier = Modifier.testTag(PaywallPurchaseElements.TAG_REVIEW_STAR),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                // Quote text
                val quoteTextStyle = if (textStyleConfig != null) {
                    StyleEngine.applyTextStyle(
                        TextStyle(color = ink.copy(alpha = 0.9f), fontSize = 14.sp, textAlign = TextAlign.Center),
                        textStyleConfig,
                    )
                } else {
                    TextStyle(color = ink.copy(alpha = 0.9f), fontSize = 14.sp, textAlign = TextAlign.Center)
                }.let { PaywallTextPitch.pitched(it, "review.text") }
                Text(
                    text = "\u201C${review.text}\u201D",
                    style = quoteTextStyle,
                    textAlign = TextAlign.Center,
                    modifier = quoteElementModifier,
                )
                Spacer(Modifier.height(12.dp))

                // Author
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Avatar resolution
                    // mirrors iOS PaywallHelperViews.swift:316-343,401-414:
                    //   1. avatar_url → render NetworkImage
                    //   2. avatar_emoji → render unicode glyph (raw or
                    //      mapped from a name like "woman"/"rocket"/"fire")
                    //   3. neither → render initial-letter circle fallback
                    val avatarUrl = review.avatar_url
                    val avatarEmojiRaw = review.avatar_emoji
                    val avatarEmoji = avatarEmojiRaw?.let { ReviewAvatarEmojiMap.resolve(it) }
                    when {
                        avatarUrl != null -> {
                            ai.appdna.sdk.core.NetworkImage(
                                url = avatarUrl,
                                modifier = Modifier.size(28.dp).clip(CircleShape),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        }
                        avatarEmoji != null -> {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(ink.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center,
                            ) { Text(text = avatarEmoji, fontSize = 16.sp) }
                        }
                        review.author.isNotBlank() -> {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(ink.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = review.author.first().uppercaseChar().toString(),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ink,
                                )
                            }
                        }
                    }
                    val authorStyle = if (authorStyleConfig != null) {
                        StyleEngine.applyTextStyle(
                            TextStyle(fontWeight = FontWeight.Medium, color = ink.copy(alpha = 0.7f), fontSize = 12.sp),
                            authorStyleConfig,
                        )
                    } else {
                        TextStyle(fontWeight = FontWeight.Medium, color = ink.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                    Text(text = review.author, style = authorStyle, modifier = authorElementModifier)
                    review.date?.let {
                        Text(text = it, fontSize = 10.sp, color = ink.copy(alpha = 0.4f))
                    }
                }
            }
        }

        // Page indicators
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(reviews.size) { idx ->
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        // Same page-derived default as the carousel indicators above: a
                        // white dot over a white page is one dot's worth of nothing.
                        .background(
                            if (idx == pagerState.currentPage) ink
                            else PaywallTextDefaults.subtleOnPage(pageBackgroundHex),
                        ),
                )
            }
        }
    }

    // Auto-scroll
    if (autoScroll) {
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(intervalMs.toLong())
                val nextPage = (pagerState.currentPage + 1) % reviews.size
                pagerState.animateScrollToPage(nextPage)
            }
        }
    }
}

// Countdown timer for social proof
/*
 * The six fields that were decoded here and read by NOTHING.
 *
 * A timer reached zero and sat at `00:00:00`, which is the one outcome none of
 * `on_expire_action`'s three values describes. They were in `PaywallSectionData`, so every reader
 * believed they worked and the paywall generator could author them into real documents.
 *
 * `showDays` and its siblings are a FORMAT choice: with days shown a 3-day countdown reads
 * "02d 23h 59m" rather than "71h 59m". All four unset means the historical h:m:s, so no published
 * paywall changes. Mirrors iOS `CountdownTimerView`.
 */
@Composable
private fun CountdownTimer(
    seconds: Int,
    valueTextStyle: ai.appdna.sdk.core.TextStyleConfig? = null,
    /*
     * The digits' own three console controls. Unset, they keep exactly the values this
     * composable hard-coded (22sp, Bold, the page-readable ink), so a countdown nobody has styled
     * draws the pixels it drew before. `valueTextStyle` still applies ON TOP: it is the
     * design-system channel and the more specific of the two.
     */
    digitFontSize: Float? = null,
    digitFontWeight: String? = null,
    digitColorHex: String? = null,
    showDays: Boolean? = null,
    showHours: Boolean? = null,
    showMinutes: Boolean? = null,
    showSeconds: Boolean? = null,
    onExpireAction: String? = null,
    expiredText: String? = null,
    onExpire: (() -> Unit)? = null,
    /*
     * `digital` | `circular` | `flip` | `bar`. The console's Variant select offered all four,
     * `CountdownConfigSchema` persisted all four, the generator wrote one on every countdown it
     * produced, and NO renderer on any platform read it: every paywall countdown drew `digital`.
     *
     * The four designs are ported from the ONBOARDING countdown block, which has implemented them
     * on both platforms all along — so the same authored value now looks the same on a paywall as
     * it does in a flow, rather than two surfaces inventing two looks.
     *
     * Unset is `digital`, which is what every published paywall drew, so nothing restyles.
     */
    variant: String? = null,
) {
    // The readable colour FOR THIS PAGE. Every use below keeps the alpha it had, so a
    // dark paywall draws exactly the pixels it drew before and a light one becomes legible.
    val ink = PaywallTextDefaults.readable(LocalPaywallPageHex.current)
    var remaining by remember { mutableIntStateOf(seconds) }
    var didFireExpiry by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (remaining > 0) {
            kotlinx.coroutines.delay(1000)
            remaining--
        }
        // 🔴 Once only, and OUTSIDE the loop: a timer authored at zero never enters it, and a
        // re-entrant fire would dismiss repeatedly under `auto_advance`.
        if (!didFireExpiry) {
            didFireExpiry = true
            if (onExpireAction == "auto_advance") onExpire?.invoke()
        }
    }

    val expired = remaining <= 0
    // `hide` removes the section outright once spent; the other two keep drawing.
    if (expired && onExpireAction == "hide") return
    if (expired && onExpireAction == "show_expired_text" && !expiredText.isNullOrEmpty()) {
        Text(text = expiredText, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        return
    }

    val anyUnitAuthored = showDays != null || showHours != null || showMinutes != null || showSeconds != null
    val uDays = if (anyUnitAuthored) (showDays ?: false) else false
    val uHours = if (anyUnitAuthored) (showHours ?: true) else true
    val uMinutes = if (anyUnitAuthored) (showMinutes ?: true) else true
    val uSeconds = if (anyUnitAuthored) (showSeconds ?: true) else true

    val days = remaining / 86_400
    // With days hidden the hours column carries the whole remainder — 71h rather than 2d 23h.
    val hours = if (uDays) (remaining % 86_400) / 3600 else remaining / 3600
    val minutes = (remaining % 3600) / 60
    val secs = remaining % 60

    // An authored digit colour tints the whole digit row — the chips behind the numbers, the unit
    // letters and the `:` between them — because they are all one element to an author.
    val digitInk = digitColorHex?.let { parseHexColor(it) } ?: ink
    val digitStyle = StyleEngine.applyTextStyle(
        TextStyle(
            fontSize = (digitFontSize ?: 22f).sp,
            fontWeight = resolveWeight(digitFontWeight, FontWeight.Bold),
            color = digitInk,
        ),
        valueTextStyle
    ).let { PaywallTextPitch.pitched(it, "countdown.digits") }

    val shown = buildList {
        if (uDays) add(days to "d")
        if (uHours) add(hours to "h")
        if (uMinutes) add(minutes to "m")
        if (uSeconds) add(secs to "s")
    }
    // `Locale.US` keeps the countdown digits ASCII (`05` not `۰۵`) so the paywall countdown reads
    // the same in every locale. Mirrors iOS NumberFormatter. Every variant uses these.
    val segments = shown.map { String.format(java.util.Locale.US, "%02d", it.first) }
    val labels = shown.map { it.second }
    /*
     * How much is left, 0..1 — the ring's sweep and the bar's width, from the SAME shared rule iOS
     * and the onboarding block use (where this was a frozen 0.75 and the ring never moved).
     */
    val fraction = ai.appdna.sdk.onboarding.CountdownProgress
        .remainingFraction(remaining.toLong(), seconds.toLong()).toFloat()

    // The authored variant, through the shared rule that owns the fallback.
    when (PaywallCountdownVariant.resolve(variant)) {
        "circular" -> {
            // A ring that empties as the timer runs, with the joined time centred in it.
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(80.dp), contentAlignment = Alignment.Center) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sw = 4.dp.toPx()
                        val arcSize = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw)
                        drawArc(
                            // The TRACK, from the page-readable ink rather than a hardcoded light
                            // grey (`check:authorability` caught the literal).
                            color = digitInk.copy(alpha = 0.2f),
                            startAngle = 0f, sweepAngle = 360f, useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = Offset(sw / 2, sw / 2), size = arcSize,
                        )
                        drawArc(
                            color = digitInk,
                            startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false,
                            style = Stroke(width = sw, cap = StrokeCap.Round),
                            topLeft = Offset(sw / 2, sw / 2), size = arcSize,
                        )
                    }
                    Text(
                        text = segments.joinToString(":"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = digitInk,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    )
                }
            }
        }
        "flip" -> {
            /*
             * Each segment on its own tinted card, with the unit label beneath.
             *
             * 🔴 CENTRED. `spacedBy(8.dp)` alone left-aligns inside a `fillMaxWidth` Row, and the
             * device walk caught it: iOS centres (a `.frame(maxWidth: .infinity)` VStack child
             * does) and Android drew the cards hard against the left margin. The same authored
             * paywall looked different on the two platforms, which is the divergence this whole
             * variant work exists to remove.
             */
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                segments.forEachIndexed { index, seg ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .background(digitInk.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = seg,
                                style = digitStyle.copy(fontSize = (digitFontSize ?: 24f).sp),
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            )
                        }
                        Text(
                            text = labels.getOrElse(index) { "" },
                            fontSize = 10.sp,
                            color = digitInk.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
        "bar" -> {
            // The time on one line with a bar beneath it that shrinks as the timer runs.
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = segments.joinToString(":"),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = digitInk,
                    )
                    /*
                     * Plain text, matching iOS and the onboarding block exactly. There is no
                     * SDK-wide string table, so localising it HERE would make one of three places
                     * translatable and leave two in English — worse than three consistent ones.
                     */
                    Text(text = "remaining", fontSize = 15.sp, color = digitInk.copy(alpha = 0.6f))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(digitInk.copy(alpha = 0.2f), RoundedCornerShape(4.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(8.dp)
                            .background(digitInk, RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
        else -> {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segments.forEachIndexed { index, seg ->
                    if (index > 0) {
                        Text(":", color = digitInk.copy(alpha = 0.6f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .background(digitInk.copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = seg, style = digitStyle)
                        Text(
                            text = labels.getOrElse(index) { "" },
                            fontSize = 10.sp,
                            color = digitInk.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Sticky footer section

@Composable
private fun PaywallStickyFooter(
    section: PaywallSection,
    isPurchasing: Boolean,
    onCTATap: () -> Unit,
    onRestore: () -> Unit,
    loc: (String, String) -> String,
    // Round-MZ — selected plan's per-plan cta_text (overrides section cta_text when non-empty).
    selectedPlanCtaText: String? = null,
    // What the sticky CTA needs to name the selected plan, as iOS's sticky CTA always has
    // (`ctaDisplayText(…, locKey: "sticky_footer.cta", …)`); Android's drew the bare text.
    config: PaywallConfig? = null,
    selectedPlanId: String? = null,
) {
    val onAction = LocalPaywallAction.current   // the host's onPaywallAction
    // Default background #FFFFFF matches iOS
    // PaywallRenderer.swift:1054. Was Color.Black 0.95 alpha → light-mode
    // paywalls rendered dark footer.
    val bgColor = section.data?.background_color?.let { parseHexColor(it) } ?: Color.White
    /*
     * `blur_background`, which this section DECODED and never drew. iOS fills the footer
     * with `.ultraThinMaterial` when it is true (`PaywallRenderer.swift`), so a footer authored to
     * float over the page as frosted glass was frosted on iOS and an opaque slab on Android: one
     * document, two paywalls, the divergence class ADR-001 exists to prevent.
     *
     * Compose has no `.ultraThinMaterial`. `StyleEngine.applyBlockContainerStyle` already
     * approximates it for block containers with a translucent white layer, and this uses the same
     * approximation rather than a second one — the effect over a solid background is close enough
     * to read as the same design, and a HazeChild dependency is not worth one section.
     *
     * Unauthored keeps the opaque fill, so nothing already published moves.
     */
    val footerFill = if (section.data?.blur_background == true) {
        Color.White.copy(alpha = 0.72f)
    } else {
        bgColor
    }
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .background(footerFill)
            .padding(horizontal = (section.data?.padding ?: 20f).dp, vertical = 16.dp)
            .run { with(StyleEngine) { applyContainerStyle(section.style?.container) } },
    ) {
        // CTA button — selected plan's per-plan cta_text overrides the footer's configured label.
        // The CTA section's consent line gates this button too (iOS `consentPending`).
        val consentPending = PaywallPurchaseElements.consentText(config?.sections?.firstOrNull { it.type == "cta" }?.data) != null &&
            LocalPaywallConsent.current?.value != true
        (selectedPlanCtaText ?: section.data?.cta_text)?.let { ctaText ->
            Button(
                onClick = onCTATap,
                enabled = !isPurchasing && !consentPending,
                // Honor cta_height + cta_font_size
                // matching iOS PaywallRenderer.swift:1067,1072. Was hardcoded.
                modifier = Modifier.fillMaxWidth().height((section.data?.cta_look?.cta_height ?: 52f).dp),
                shape = RoundedCornerShape((section.data?.cta_corner_radius ?: 14f).dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = section.data?.cta_bg_color?.let { parseHexColor(it) } ?: ai.appdna.sdk.AppDNA.brandAccentColor(),
                ),
            ) {
                if (isPurchasing) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                  val stickyTextColor = section.data?.cta_text_color?.let { parseHexColor(it) } ?: Color.White
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = loc("sticky_footer.cta", ctaText).let { label ->
                            config?.let { appendPlanName(label, it, selectedPlanId, loc) } ?: label
                        },
                        fontWeight = resolveCtaWeight(section.data?.cta_look?.cta_font_weight),
                        fontSize = (section.data?.cta_look?.cta_font_size ?: 17f).sp,
                        color = stickyTextColor,
                    )
                    // The CTA's second line (`cta_subtitle`), as iOS `PaywallCTALabel`; under the button with `below`.
                    PaywallPurchaseElements.ctaSubtitle(section.data)?.takeIf { PaywallPurchaseElements.ctaSubtitlePosition(section.data) == "inside" }?.let { sub ->
                        loc("sticky_footer.cta_subtitle", sub).trim().takeIf { it.isNotEmpty() }?.let { line ->
                            PaywallCtaSubtitle(
                                text = line,
                                color = section.data?.cta_look?.cta_subtitle_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                                    ?: stickyTextColor.copy(alpha = 0.85f),
                                fontSize = PaywallPurchaseElements.ctaSubtitleFontSize(section.data),
                            )
                        }
                    }
                  }
                }
            }
        }

        // the second line under the footer's button, outside it, inked off the footer's fill.
        if (!isPurchasing && (selectedPlanCtaText ?: section.data?.cta_text) != null &&
            PaywallPurchaseElements.ctaSubtitlePosition(section.data) == "below") {
            PaywallPurchaseElements.ctaSubtitle(section.data)?.let { sub ->
                loc("sticky_footer.cta_subtitle", sub).trim().takeIf { it.isNotEmpty() }?.let { line ->
                    Spacer(Modifier.height(PaywallPurchaseElements.CTA_SUBTITLE_BELOW_GAP.dp))
                    PaywallCtaSubtitle(
                        text = line,
                        color = section.data?.cta_look?.cta_subtitle_color?.takeIf { it.isNotBlank() }?.let { parseHexColor(it) }
                            ?: PaywallTextDefaults.readable(section.data?.background_color ?: "#FFFFFF").copy(alpha = 0.6f),
                        fontSize = PaywallPurchaseElements.ctaSubtitleFontSize(section.data),
                        below = true,
                    )
                }
            }
        }

        // Secondary action
        section.data?.secondary_text?.let { secondaryText ->
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = {
                when (section.data.secondary_action) {
                    "restore" -> onRestore()
                    "link" -> {
                        onAction(PaywallAction.LINK_TAPPED)   // tell the host before opening the link
                        // Allowlisted, like every other config-driven URL.
                        ai.appdna.sdk.core.ConfigLink.open(context, section.data.secondary_url, source = "paywall")
                    }
                }
            }) {
                Text(
                    text = loc("sticky_footer.secondary", secondaryText),
                    // Theme-adaptive secondary
                    // matches iOS `.foregroundColor(.secondary)` at
                    // PaywallRenderer.swift:1095. Was White 0.6 alpha → broken
                    // on light footers.
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
        }

        // Legal text
        section.data?.legal_text?.let { legalText ->
            Spacer(Modifier.height(4.dp))
            Text(
                text = loc("sticky_footer.legal", legalText),
                // Theme-adaptive legal matches iOS
                // `.foregroundColor(.secondary)` at PaywallRenderer.swift:1103.
                // Now authorable. Unset keeps this exact colour and 10sp, so a
                // published paywall is unchanged; what changes is that an author CAN size it. The
                // hardcoded 10sp is why this read as a Legal-section bug: the Legal SECTION honoured
                // its authored 13, this line did not honour the 16 set beside it, so the legal
                // paragraph really did render larger.
                color = section.data?.legal_text_color?.let { parseHexColor(it) }
                    ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                fontSize = (section.data?.legal_font_size ?: 10f).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * The ONE colour parser. Delegates to [StyleEngine.parseColor].
 *
 * This file used to carry its own copy, and the copy was wrong in two ways that only showed up
 * when a payload reached a device:
 *
 *  - 8-char hex went through `Color(colorLong)`, which Compose reads as **ARGB**, so `#1122334F`
 *    became (A=0x11, R=0x22, G=0x33, B=0x4F) — every channel rotated, and near-transparent.
 *    iOS reads the same string as **RGBA** (`PaywallHelperViews.swift` `Color(hex:)`). The same
 *    bug was found and fixed in `StyleEngine.parseColor`; this copy never got the fix.
 *  - an unparseable string fell back to `Color.Black`, where `StyleEngine` and iOS both fall back
 *    to transparent. A page background the SDK could not read therefore rendered an opaque black
 *    screen on Android and a see-through one on iOS, from one value — which is what one production
 *    paywall carrying `rgba(255,255,255,0.15)` does today.
 *
 * Keeping the signature means the 77 call sites in this file stay as they are; what changes is
 * that they now agree with the rest of the SDK, and with iOS.
 */
private fun parseHexColor(hex: String): Color = StyleEngine.parseColor(hex)

/**
 * Review avatar emoji resolver.
 * Mirrors iOS PaywallHelperViews.swift `emojiFromName` map. Console
 * authors can store either:
 *   - a raw emoji ("👩"), passed through unchanged
 *   - a descriptive name ("woman", "rocket", "fire"), mapped to the
 *     corresponding unicode glyph
 * Returns null when the input is empty or `null`.
 */
private object ReviewAvatarEmojiMap {
    private val byName: Map<String, String> = mapOf(
        "woman" to "👩",
        "man" to "👨",
        "person" to "🧑",
        "girl" to "👧",
        "boy" to "👦",
        "rocket" to "🚀",
        "fire" to "🔥",
        "star" to "⭐",
        "heart" to "❤️",
        "thumbs_up" to "👍",
        "muscle" to "💪",
        "smile" to "😊",
        "sparkles" to "✨",
        "tada" to "🎉",
        "trophy" to "🏆",
        "crown" to "👑",
        "diamond" to "💎",
        "gem" to "💎",
        "bolt" to "⚡",
        "lightning" to "⚡",
        "100" to "💯",
        "ok_hand" to "👌",
        "clap" to "👏",
    )

    fun resolve(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        // If the input already contains non-ASCII (likely a literal emoji),
        // pass it through.
        if (s.any { it.code > 127 }) return s
        return byName[s.lowercase()]
    }
}

// Compact count formatter mirroring iOS
// PaywallRenderer.swift `formatCount` (e.g. 1245 → "1.2K", 12450 → "12K",
// 1245000 → "1.2M"). Lower than 1000 → bare number.
private fun formatCompactCount(count: Int): String {
    val abs = kotlin.math.abs(count)
    return when {
        abs >= 1_000_000 -> {
            val whole = abs / 1_000_000
            val tenths = (abs % 1_000_000) / 100_000
            if (tenths == 0 || whole >= 10) "${whole}M" else "${whole}.${tenths}M"
        }
        abs >= 1_000 -> {
            val whole = abs / 1_000
            val tenths = (abs % 1_000) / 100
            if (tenths == 0 || whole >= 10) "${whole}K" else "${whole}.${tenths}K"
        }
        else -> "$abs"
    }
}

/**
 * A plan card text's colour, in the order iOS's PlanCard applies it: the selected text colour when the
 * plan is selected and one is set, else the colour the plans section's Style tab authored for that text, else
 * the tile's readable ink. (A plan's own `price_color` beats all of these; the caller checks it first.)
 */
internal object PlanTextInk {
    fun resolve(isSelected: Boolean, selectedTextColor: androidx.compose.ui.graphics.Color?, styleColor: androidx.compose.ui.graphics.Color?, tileInk: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
        (if (isSelected) selectedTextColor else null) ?: styleColor ?: tileInk
}

/** What the paywall draws behind the status bar: its colour, a gradient or image (busy), or the system page. */
internal fun PaywallConfig.systemBarBackdrop(): ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop {
    val bg = layout.background
    return when (bg?.type) {
        "gradient", "image", "video" -> ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Busy
        else -> ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(pageBackgroundHex())
    }
}

@Composable
private fun PaywallSystemBarIcons(config: PaywallConfig) {
    val darkIcons = ai.appdna.sdk.onboarding.systemBarsUseDarkIcons(
        config.systemBarBackdrop(), ai.appdna.sdk.onboarding.googleAttributionThemeIsDark(),
    )
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val controller = androidx.core.view.WindowInsetsControllerCompat(window, view)
        controller.isAppearanceLightStatusBars = darkIcons
        controller.isAppearanceLightNavigationBars = darkIcons
    }
}


/**
 * The SELECTED plan tile's fill when nobody authored `selected_bg_color`.
 *
 * `selectedTileHex` is composited over `pageBackgroundHex()`, which is null for a gradient, image or video page. The
 * fallback used to be `#FFFFFF`, so every gradient paywall drew its selected plan as a white block, and a light
 * `selected_text_color` (the generator's dark-theme shape) became unreadable on it. iOS `PlanCard.selectedTint` and the
 * console preview fall back to the accent at 10% over whatever is beneath, so that is the fallback here too.
 */
internal fun selectedPlanTileFill(customSelectedBg: Color?, selectedTileHex: String?): Color =
    customSelectedBg
        ?: selectedTileHex?.let { StyleEngine.parseColor(it) }
        ?: ai.appdna.sdk.AppDNA.brandAccentColor().copy(alpha = 0.1f)

/** the page's side padding (`layout.padding`, default 20), which a bleeding image section cancels. */
internal fun pagePaddingOf(config: PaywallConfig): Double = (config.layout.padding ?: PAYWALL_PAGE_PADDING).toDouble()

/** Test tag on the `minimal` testimonial's attribution line ("— name"), drawn on its own line under the quote. */
/** A paywall header's title, as the header arm has always drawn it (lifted out so the header's `inline` badge can sit beside it). */
@Composable
private fun PaywallHeaderTitle(section: PaywallSection, config: PaywallConfig, loc: (String, String) -> String) {
    section.data?.title?.let {
        // Prefer data-level
        // `title_style` over section-level
        // `style.elements["title"].text_style` matching iOS
        // HeaderSection.swift:10-15 precedence.
        val titleStyle = StyleEngine.applyTextStyle(
            // Read off the PAGE, not off the theme. `onSurface` is the device's
            // night-mode answer and iOS's `.primary` was the same mistake in the other
            // direction: a paywall with a dark authored background drew a dark title on
            // a light-appearance phone, and the words were gone. The author cannot see
            // the setting that decided it, so the background decides instead.
            TextStyle(color = PaywallTextDefaults.readable(config.pageBackgroundHex()), fontWeight = FontWeight.Bold, fontSize = 28.sp, textAlign = TextAlign.Center),
            section.data.title_style ?: section.style?.elements?.get("title")?.text_style
        ).let { PaywallTextPitch.pitched(it, "header.title") }.merge(PaywallHeaderInset.wrapStyle(section.data.text_wrap))
        val lineBox = remember { PaywallTextPitch.LineBoxHolder() }
        ai.appdna.sdk.core.RichText(
            text = loc("section-header.title", it),
            style = titleStyle,
            onTextLayout = { r -> lineBox.layout = r },
            // Paywall hero/header title is the
            // accessibility heading for the screen, mirroring iOS
            // `accessibilityAddTraits(.isHeader)`.
            // And its authored container style, which the console has always
            // offered and this platform ignored until the key was made to decode.
            // A left / right title is a block at that edge, not a centred block of left-aligned lines.
            modifier = Modifier
                .then(if (PaywallPurchaseElements.blockEdge((section.data.title_style ?: section.style?.elements?.get("title")?.text_style)?.alignment) != null) Modifier.fillMaxWidth() else Modifier)
                .semantics { heading() }
                .run {
                    with(StyleEngine) {
                        applyContainerStyle(section.style?.elements?.get("title")?.elementContainer)
                    }
                }
                // innermost, on the text itself: an authored line tighter than the font draws the console's line
                // boxes, not Compose's glyph padding around them
                .run { with(PaywallTextPitch) { cssLineBox(lineBox) } },
        )
    }
}

/** a header's tier badge: the words, heavy, on the badge's fill, fully rounded. */
@Composable
private fun PaywallHeaderBadgeChip(badge: PaywallHeaderBadge.Resolved, text: String) {
    Text(
        text = text,
        color = StyleEngine.parseColor(badge.textColor),
        fontSize = badge.fontSize.sp,
        style = PaywallTextPitch.local("header.badge"),
        fontWeight = FontWeight.ExtraBold,
        fontStyle = if (badge.italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .testTag(PaywallHeaderBadge.TAG)
            .then(PaywallBadgeFill.modifier(badge.fill, RoundedCornerShape(50)))
            .padding(horizontal = badge.padH.dp, vertical = badge.padV.dp),
    )
}

internal const val TESTIMONIAL_MINIMAL_AUTHOR_TAG = "paywall.testimonial.minimal_author"
internal const val TESTIMONIAL_AUTHOR_PILL_TAG = "paywall.testimonial.author_pill"

/**
 * A stacked card's plain-text subtitle; with [struck] (`strikethrough_position: before_subtitle`) the struck original
 * price leads the line in [struckColor], then the subtitle. iOS `PlanCard.planSubtitleView` / console same.
 */
@Composable
internal fun PlanSubtitleText(text: String, struck: String?, struckColor: Color, color: Color, plan: PaywallPlan? = null, section: PaywallSection? = null) {
    // The plans section's `description` element, under the plan's own size, colour and alignment (iOS `planSubtitleView`,
    // the console's `renderSubtitle`). Unset: 12sp in the tile's ink, as before.
    val element = section?.style?.elements?.get("description")?.text_style
    val own = plan?.subtitle_color?.takeIf { it.isNotBlank() }?.let { StyleEngine.parseColor(it) }
    val base = TextStyle(fontSize = 12.sp, color = color)
    val styled = if (element == null) base else StyleEngine.applyTextStyle(base, element)
    val drawn = styled.copy(
        fontSize = plan?.subtitle_font_size?.sp ?: styled.fontSize,
        color = own ?: styled.color,
        textAlign = when (plan?.subtitle_align) { "center" -> TextAlign.Center; "right" -> TextAlign.End; "left" -> TextAlign.Start; else -> styled.textAlign },
    )
    val plain = drawn == base
    // An authored line_height wins; else the console's line at the size it draws.
    val style = PaywallTextPitch.pitched(drawn, "plan.subtitle")
    val width = if (plan?.subtitle_align == "center" || plan?.subtitle_align == "right") Modifier.fillMaxWidth() else Modifier
    if (struck == null) {
        if (plain) Text(text = text, fontSize = 12.sp, color = color, style = PaywallTextPitch.local("plan.subtitle")) else Text(text = text, style = LocalTextStyle.current.merge(style), modifier = width)
        return
    }
    val line = androidx.compose.ui.text.buildAnnotatedString {
        pushStyle(androidx.compose.ui.text.SpanStyle(color = struckColor, textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough))
        append(struck); pop()
        append(" ")
        append(text)
    }
    if (plain) Text(text = line, fontSize = 12.sp, color = color, style = PaywallTextPitch.local("plan.subtitle"), modifier = Modifier.testTag(PaywallPurchaseElements.TAG_STRUCK_INLINE))
    else Text(text = line, style = LocalTextStyle.current.merge(style), modifier = width.testTag(PaywallPurchaseElements.TAG_STRUCK_INLINE))
}

/** A plan card's border band, kept OUTSIDE its card_padding as the console's border-box card draws it. iOS `PlanCard`. */
internal object PlanCardBorderBox {
    fun inset(selected: Boolean, drawn: Boolean = true, data: PaywallSectionData? = null): Float =
        if (!drawn) 0f else PlanBorderWidth.width(data, selected)
}

/**
 * A plan card's border width: `selected_border_width` / `unselected_border_width` on the plans section (clamped 0-8), else
 * 2 on the selected card and 1 on the others. iOS / console same; fixture `dto_parsing/paywall_plan_border_width`.
 */
internal object PlanBorderWidth {
    fun authored(data: PaywallSectionData?, selected: Boolean): Float? =
        (if (selected) data?.plan_indicator?.selected_border_width else data?.plan_indicator?.unselected_border_width)
            ?.takeIf { it.isFinite() }?.coerceIn(0f, 8f)

    fun width(data: PaywallSectionData?, selected: Boolean): Float = authored(data, selected) ?: if (selected) 2f else 1f

    /** Compose draws a 0dp border as a hairline, so a width of 0 draws none. */
    fun border(width: Float, color: Color, shape: androidx.compose.ui.graphics.Shape): Modifier =
        if (width > 0f) Modifier.border(width.dp, color, shape) else Modifier
}
