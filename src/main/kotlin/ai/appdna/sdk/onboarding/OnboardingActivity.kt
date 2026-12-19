package ai.appdna.sdk.onboarding

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
// Accessibility string resources for onboarding chrome
// (back / close / dismiss). Hosts can override via their own strings.xml.
import ai.appdna.sdk.Log
import ai.appdna.sdk.R
import androidx.compose.ui.zIndex
import ai.appdna.sdk.core.ConfettiOverlay
import ai.appdna.sdk.core.HapticEngine
import ai.appdna.sdk.core.LocalizationEngine
import ai.appdna.sdk.core.entryAnimation
import ai.appdna.sdk.core.surfaceColumnCentred
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.core.interpolated
import ai.appdna.sdk.events.EventTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * Activity to render onboarding flow UI using Jetpack Compose.
 * Follows the same pattern as SurveyActivity.
 */
class OnboardingActivity : ComponentActivity() {

    /*
     * A debuggable host measures its own main-thread stalls while this surface is in front.
     *
     * A customer's logcat carried `wm_failed_to_pause` for `PaywallActivity` at the moment an
     * onboarding map step ended, and nothing of ours said what was running. A release build pays
     * nothing: `MainThreadStall.start` returns immediately when the host is not debuggable.
     */
    override fun onResume() {
        super.onResume()
        ai.appdna.sdk.core.MainThreadStall.start(this, "OnboardingActivity")
    }

    override fun onPause() {
        ai.appdna.sdk.core.MainThreadStall.stop()
        super.onPause()
    }


    /**
     * VM-backed state survives config changes / process
     * death without leaking pre-launch lambdas across distinct flow launches.
     * `by viewModels()` scopes the VM to THIS Activity instance (each launch
     * is a new ViewModelStoreOwner), so Activity-A's flow never bleeds into
     * Activity-B's flow.
     */
    private val viewModel: OnboardingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Edge-to-edge so Compose `imePadding()`/`safeDrawingPadding()`
        // modifiers in the renderer roots resolve correctly and keyboards don't
        // crop content. The manifest declares `windowSoftInputMode="adjustResize"`
        // so Compose receives IME inset changes.
        // TRUE edge-to-edge so the full-bleed step background paints UNDER the
        // status + nav bars (matches iOS `.ignoresSafeArea()`). The Activity uses the legacy
        // @android:style/Theme.Translucent.NoTitleBar where `statusBarColor=transparent` alone
        // is NOT enough — the content stays inset and the system-bar regions show black bands
        // (reported top + bottom). `enableEdgeToEdge()` (androidx.activity) lays the window out
        // edge-to-edge; clearing the contrast scrim stops the system re-tinting the bars.
        // Pass TRANSPARENT scrims. The no-arg enableEdgeToEdge() installs a default
        // SystemBarStyle.auto scrim on the NAV bar (a translucent dark scrim for contrast); on dark
        // gradient steps that scrim darkened the top of the nav region just below the CTA → a dark
        // band the user read as a "gap below the button" (iOS has no such scrim). Transparent scrims
        // remove it (navigationBarColor=TRANSPARENT alone did NOT — the SystemBarStyle owns the scrim).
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
        // Theme.Translucent.NoTitleBar sets FLAG_TRANSLUCENT_STATUS/NAVIGATION, which forces an
        // opaque/scrim system-bar background and makes statusBarColor=transparent a NO-OP (the bars
        // stayed pure black top + bottom). Clear those flags + enable app-drawn bar backgrounds so
        // the full-bleed step bg paints under the bars (matches iOS .ignoresSafeArea()).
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

        // First-launch path: drain the next-launch payload
        // into the VM. On a config-change recreate the VM is already bound,
        // so we skip rebinding (preserving live currentIndex / responses).
        if (!viewModel.isBound) {
            val payload = consumePendingLaunchPayload()
            if (payload == null) {
                /*
                 * No payload and no bound ViewModel: the OS killed the process while the flow was in
                 * the background, and is now restoring this activity in a new process. The static
                 * payload and the ViewModel died with the old process; only the saved state is left.
                 * Rebuild the flow from it and continue on the step the user left.
                 */
                val saved = OnboardingResumeState.from(savedInstanceState)
                if (saved == null) {
                    Log.warning(
                        "OnboardingActivity started with no flow to show and no saved flow to resume; " +
                            "closing it. Present onboarding through AppDNA.presentOnboarding.",
                    )
                    finish()
                    return
                }
                beginResume(saved)
                return
            }
            viewModel.bind(payload)
        }
        showFlow(savedInstanceState)
    }

    /**
     * The saved state of a flow being restored after the process was killed, held until the SDK can
     * resolve the flow again. Null once the flow is bound, or once the resume was given up.
     */
    private var pendingResume: OnboardingResumeState? = null
    private val resumeHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val resumeTimeout = Runnable {
        abandonResume(
            "the SDK did not finish configuring within ${RESUME_READY_TIMEOUT_MS / 1000}s. Call " +
                "AppDNA.configure in Application.onCreate so a restored flow can be rebuilt",
        )
    }

    /**
     * Restore a flow after process death. Android runs the host's Application.onCreate first, then
     * recreates this activity, before any other screen of the host. A host that configures the SDK in
     * Application.onCreate has a configured SDK by now, and it reads its cached config at once, so
     * the flow usually resolves immediately; when it does not, wait for [AppDNA.onReady], bounded.
     *
     * A host that configures anywhere later — from a screen, or from Dart or JavaScript once a
     * cross-platform engine has started — has not configured yet, and nothing will until this
     * activity is gone. Waiting would only hold the user on a blank screen, so the flow ends at once.
     */
    private fun beginResume(saved: OnboardingResumeState) {
        pendingResume = saved
        if (tryCompleteResume(sdkReady = AppDNA.isReady)) return
        if (!AppDNA.isConfigureStarted) {
            abandonResume(
                "AppDNA.configure had not been called when Android restored this screen, so the flow " +
                    "cannot be rebuilt. Call AppDNA.configure from Application.onCreate for a flow to " +
                    "resume after the app is restarted",
            )
            return
        }
        // A still, plain screen while waiting — not the host's screen showing through this
        // translucent activity, and no animation that keeps the frame loop running meanwhile.
        setContent {
            val dark = isSystemInDarkTheme()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (dark) Color.Black else Color.White),
            )
        }
        val self = java.lang.ref.WeakReference(this)
        AppDNA.onReady { self.get()?.tryCompleteResume(sdkReady = true) }
        resumeHandler.postDelayed(resumeTimeout, RESUME_READY_TIMEOUT_MS)
    }

    /**
     * Resolve the saved flow and show it on the saved step. Returns false only when the flow cannot
     * be resolved YET (the SDK is still configuring); every other outcome — resumed, or given up
     * with a dismissal — returns true.
     */
    private fun tryCompleteResume(sdkReady: Boolean): Boolean {
        val saved = pendingResume ?: return true
        if (isFinishing || isDestroyed) return true
        val payload = AppDNA.onboardingResumePayload(
            activity = this,
            flowId = saved.flowId,
            renderedTreatment = saved.renderedTreatment,
            startTime = saved.startTime,
        )
        if (payload == null) {
            if (!sdkReady) return false
            abandonResume("flow ${saved.flowId} is no longer in the config")
            return true
        }
        val index = saved.resolveStepIndex(payload.flow)
        if (index == null) {
            abandonResume(
                "the published flow changed while the app was closed: step ${saved.stepId} is no " +
                    "longer in flow ${saved.flowId}",
            )
            return true
        }
        resumeHandler.removeCallbacks(resumeTimeout)
        pendingResume = null
        viewModel.bind(payload)
        saved.applyTo(viewModel, index)
        Log.info("Onboarding flow ${saved.flowId} resumed on step ${index + 1} after the app was restarted")
        showFlow(savedInstanceState = null)
        return true
    }

    /**
     * Give up on a restored flow: end it the way a dismissal ends it — the dismissed event and the
     * host's onOnboardingDismissed — so nobody is left waiting, and say why in the log.
     */
    private fun abandonResume(reason: String) {
        val saved = pendingResume ?: return
        pendingResume = null
        resumeHandler.removeCallbacks(resumeTimeout)
        Log.warning(
            "Onboarding flow ${saved.flowId} could not be resumed after the app was restarted: " +
                "$reason. Ending it as dismissed at step ${saved.stepIndex + 1}.",
        )
        AppDNA.reportOnboardingResumeAbandoned(saved.flowId, saved.stepId ?: "", saved.stepIndex)
        finish()
    }

    override fun onStop() {
        super.onStop()
        // The flow's screen is gone once a finishing activity stops (the screen under it is showing): what waited
        // for that — `onOnboardingCompleted` — runs now.
        if (isFinishing) OnboardingSurfaceClosed.closed()
    }

    override fun onDestroy() {
        resumeHandler.removeCallbacks(resumeTimeout)
        super.onDestroy()
        // A flow finished while already stopped (the app in the background) never stops again.
        if (isFinishing) OnboardingSurfaceClosed.closed()
    }

    private fun showFlow(savedInstanceState: Bundle?) {
        val flow = viewModel.flow ?: run {
            finish()
            return
        }
        // Before anything draws: an answer already held (a resumed flow, a default) labels from this.
        SelectedOptionStore.setFlowOptions(flow)

        /*
         * WARM THE MAPS RENDERER BEFORE THE STEP THAT NEEDS IT.
         *
         * 🔴 MEASURED, NOT GUESSED. The main-thread sampler caught the block and named it:
         *
         *     main thread BLOCKED for 719ms and counting, while "OnboardingActivity" was in front
         *       android.widget.TextView.<init>
         *       com.google.maps.api.android.lib6.impl.fc.<init>        (mapsdynamite 23.18.18)
         *       android.os.Binder.transact
         *       com.google.android.gms.maps.internal.zzl.onCreate      (play-services-maps 18.2.0)
         *
         * `MapView.onCreate` is a SYNCHRONOUS Binder round-trip into the dynamite-loaded Maps
         * implementation, which then builds its own view tree. It costs the better part of a
         * second the first time, on the main thread, inside composition — and an activity that
         * cannot return to the looper for that long is exactly what the system reports as
         * `wm_failed_to_pause`, which is how a customer's logcat found it.
         *
         * `MapsInitializer.initialize` does that loading ahead of time, and it is safe off the
         * main thread. Doing it HERE — once, when a flow that contains a map is opened — means the
         * expensive part has already happened by the time the user reaches the map step, and an
         * app whose flows contain no map never loads Play Services at all.
         */
        if (flow.hasMapBlock()) warmGoogleMapsRenderer(applicationContext)

        // Restore (currentStepIndex, responses) from
        // `savedInstanceState` for a recreated activity whose ViewModel is bound.
        //
        // Process death does NOT come through here: an unbound ViewModel with no
        // launch payload goes to [beginResume], which applies the saved step,
        // answers and history before the first composition. This block only
        // runs for a bound ViewModel. Config-change case: the VM survived, so we
        // DON'T overwrite its in-memory state with a (potentially stale) bundle snapshot.
        if (savedInstanceState != null && viewModel.responses.isEmpty() &&
            viewModel.currentIndex.intValue == 0
        ) {
            val savedIndex = savedInstanceState.getInt(KEY_CURRENT_STEP_INDEX, 0)
            val savedResponsesJson = savedInstanceState.getString(KEY_RESPONSES)
            viewModel.restoredStepIndex = savedIndex.coerceAtLeast(0)
            viewModel.restoredResponses = savedResponsesJson?.let { json ->
                try {
                    // Deep-convert JSONObject/JSONArray
                    // → Map/List recursively. iOS Codable round-trip yields
                    // native [String:Any]; Android `obj.opt(k)` returns raw
                    // JSONObject/JSONArray for nested values, which then
                    // fails `as? Map<String, Any?>` cast in
                    // NextStepRuleEvaluator.kt:50, falling through to the
                    // `else -> true` branch and picking the wrong route
                    // for any form/multi-select/chat-transcript step after
                    // process death.
                    fromJsonAny(org.json.JSONObject(json)) as? Map<String, Any>
                } catch (_: Throwable) { null }
            }
            // 8 D2 — restore navigationHistory
            // alongside currentIndex / responses so previous_step_* rules
            // continue to evaluate correctly after process death.
            savedInstanceState.getStringArray(KEY_NAV_HISTORY)?.let { arr ->
                viewModel.navigationHistory.clear()
                viewModel.navigationHistory.addAll(arr)
            }
        }

        setContent {
            // System dark-mode pref so onboarding renderers
            // can pick `dark` overrides from console content blocks.
            val isDark = isSystemInDarkTheme()
            // the flow for the device appearance: its dark variant (every `dark` map merged) in dark mode.
            val drawn = flow.resolved(isDark)
            // Actually apply
            // dark-mode color scheme. Was bare `MaterialTheme {}` which
            // always defaulted to lightColorScheme(); muted text labels
            // (alpha 0.5/0.6/0.7 onBackground/onSurface) rendered
            // dark-on-dark on dark devices and washed out completely.
            // iOS adapts via UIHostingController inheriting
            // userInterfaceStyle automatically.
            MaterialTheme(
                colorScheme = if (isDark)
                    androidx.compose.material3.darkColorScheme()
                else
                    androidx.compose.material3.lightColorScheme(),
            ) {
                CompositionLocalProvider(
                    LocalStepDrafts provides viewModel.stepDrafts,
                    LocalPlacementRules provides PlacementRules.of(drawn.settings.placement_rules),
                    // the design system's spacing (the step inset and the zone block gap): FlowDesignSpacing, below.
                    *FlowDesignSpacing.locals(drawn.settings),
                    // every event a step emits carries the flow's content (chat, sheets,
                    // permissions, widget pins and remote validation read it from here).
                    ai.appdna.sdk.core.LocalContentStamp provides flow.contentStamp,
                ) {
                    OnboardingFlowHost(
                        flow = drawn,
                        viewModel = viewModel,
                        delegate = viewModel.delegate,
                        eventTracker = viewModel.eventTracker,
                        isDark = isDark,
                        onStepViewed = { stepId, stepIndex ->
                            viewModel.onStepViewed?.invoke(stepId, stepIndex)
                        },
                        onStepCompleted = { stepId, stepIndex, data ->
                            viewModel.onStepCompleted?.invoke(stepId, stepIndex, data)
                        },
                        onStepSkipped = { stepId, stepIndex ->
                            viewModel.onStepSkipped?.invoke(stepId, stepIndex)
                        },
                        onFlowCompleted = { responses ->
                            // A step whose onBeforeStepRender is still in flight was
                            // viewed; pay its onStepViewed BEFORE the flow ends (reset() nulls it after).
                            viewModel.hostDataPresentations.current?.fireStepViewedIfOwed()
                            viewModel.onFlowCompleted?.invoke(responses)
                            cleanup()
                        },
                        onFlowDismissed = { lastStepId, lastStepIndex ->
                            viewModel.hostDataPresentations.current?.fireStepViewedIfOwed()
                            viewModel.onFlowDismissed?.invoke(lastStepId, lastStepIndex)
                            cleanup()
                        },
                        onSignInExit = { lastStepId, lastStepIndex, hostTookIt ->
                            viewModel.hostDataPresentations.current?.fireStepViewedIfOwed()
                            val exit = viewModel.onSignInExit
                            if (exit != null) exit(lastStepId, lastStepIndex, hostTookIt)
                            else viewModel.onFlowDismissed?.invoke(lastStepId, lastStepIndex)
                            cleanup()
                        },
                    )
                }
            }
        }
    }

    private fun cleanup() {
        // Null out delegate + lambda captures eagerly so a
        // stray reference to the VM (e.g. held by a still-running coroutine)
        // doesn't keep the host's strategy/view-model graph alive past the
        // flow end. The full VM is also auto-cleared by Android on finish().
        viewModel.reset()
        finish()
    }

    override fun onBackPressed() {
        // An open sheet inside the step takes Back first: it closes (or, not dismissible, swallows it).
        StepSheetBack.handler?.let { it(); return }
        // Back while a restored flow is still waiting for the SDK: the user chose to leave it.
        if (pendingResume != null) {
            abandonResume("the user closed it while it was being restored")
            return
        }
        // Where the flow draws its back arrow, Back goes to the previous step exactly as the arrow does.
        OnboardingSystemBack.stepBack?.let { it(); return }
        // Respect `flow.settings.dismiss_allowed` (canDismiss)
        // when handling the system back button. When dismissal is disallowed
        // the flow intercepts back, mirroring iOS force-flow behavior.
        // Reached only where the back arrow is not shown: the first step, allow_back off, or hide_back.
        val flow = viewModel.flow
        val canDismiss = flow?.settings?.dismiss_allowed ?: true
        if (!canDismiss) {
            // Force-flow: ignore system back to prevent accidental abandonment.
            return
        }
        // Invoke dismiss callback BEFORE finishing
        // the Activity. Was calling `super.onBackPressed()` first, which
        // synchronously calls `finish()` and puts the Activity in
        // `isFinishing = true` before `onOnboardingDismissed` runs. Hosts
        // that do UI work in their dismiss handler (e.g. `startActivity(...)`
        // to navigate to home) launched from a finishing Activity context,
        // causing overlap-animation glitches and Android-only "Activity is
        // destroyed" warnings the iOS counterpart never produces. The
        // X-button path (line ~1334) already uses the correct order; this
        // brings system-back into parity. iOS canonical: callback fires
        // BEFORE `viewController.dismiss()` at OnboardingFlowManager.swift
        // :96-104 + OnboardingRenderer.swift:278-289.
        // Report the currently-visible step (matches iOS
        // OnboardingRenderer.swift:280-281 which uses `currentStep`/
        // `currentIndex`). Previously reported `steps.first()` + index 0
        // which broke `onOnboardingDismissed(atStep:)` semantics and
        // corrupted dismiss analytics for any flow with >1 step.
        flow?.let { f ->
            val idx = viewModel.currentIndex.intValue.coerceIn(0, (f.steps.size - 1).coerceAtLeast(0))
            val stepId = f.steps.getOrNull(idx)?.id ?: ""
            // See onFlowDismissed above: the viewed step is reported before the dismiss.
            viewModel.hostDataPresentations.current?.fireStepViewedIfOwed()
            viewModel.advanceGate.finish()
            viewModel.onFlowDismissed?.invoke(stepId, idx)
        }
        // cleanup() calls reset() + finish(); no need for super.onBackPressed()
        // on top — that would cause a duplicate finish() call.
        cleanup()
    }

    /**
     * Persist current step + responses across config
     * changes / process death so the flow re-enters on the same step.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        // Still waiting to restore: the ViewModel is unbound, so hand the saved state on unchanged.
        pendingResume?.let { it.writeTo(outState); return }
        // What a new process needs to rebuild the flow if this one is killed in the background.
        // Ids and flags only — the flow body is resolved again from config, never put in the Bundle.
        viewModel.flow?.let { flow ->
            OnboardingResumeState.writeFlow(
                outState,
                flow = flow,
                stepIndex = viewModel.currentIndex.intValue,
                renderedTreatment = viewModel.renderedTreatment,
                startTime = viewModel.startTime,
            )
        }
        outState.putInt(KEY_CURRENT_STEP_INDEX, viewModel.currentIndex.intValue)
        // What the user typed on the step on screen and has not submitted, secrets left out.
        viewModel.flow?.steps?.getOrNull(viewModel.currentIndex.intValue)?.let {
            viewModel.stepDrafts.writeTo(outState, it)
        }
        try {
            val obj = org.json.JSONObject()
            for ((k, v) in viewModel.responses) {
                obj.put(k, when (v) {
                    is Map<*, *> -> org.json.JSONObject(v as Map<String, Any?>)
                    is List<*> -> org.json.JSONArray(v)
                    else -> v
                })
            }
            outState.putString(KEY_RESPONSES, obj.toString())
        } catch (_: Throwable) { /* best-effort */ }
        // 8 D2 — persist navigationHistory
        // alongside currentIndex / responses. previous_step_* rules need
        // this for correctness after rotation / process death.
        outState.putStringArray(KEY_NAV_HISTORY, viewModel.navigationHistory.toTypedArray())
    }

    /**
     * Typed payload handed off from
     * [OnboardingFlowManager.present] to the next [OnboardingActivity]
     * `onCreate`. Replaces the previous bag-of-companion-statics. Each
     * Activity instance consumes the slot exactly once on first
     * `onCreate` then writes it into its [OnboardingViewModel] so the
     * payload's lifetime is bounded to that Activity instance.
     */
    internal data class LaunchPayload(
        val flow: OnboardingFlowConfig,
        val delegate: AppDNAOnboardingDelegate?,
        val eventTracker: EventTracker?,
        val onStepViewed: ((String, Int) -> Unit)?,
        val onStepCompleted: ((String, Int, Map<String, Any>?) -> Unit)?,
        val onStepSkipped: ((String, Int) -> Unit)?,
        val onFlowCompleted: ((Map<String, Any>) -> Unit)?,
        val onFlowDismissed: ((String, Int) -> Unit)?,
        /** the flow ended from a `sign_in` press: (lastStepId, lastStepIndex, hostTookIt). */
        val onSignInExit: ((String, Int, Boolean) -> Unit)? = null,
        /** Whether [flow] is an experiment's treatment payload. Saved for a resume after process death. */
        val renderedTreatment: Boolean = false,
        /** Wall-clock start of the flow. Saved for a resume after process death. */
        val startTime: Long = System.currentTimeMillis(),
    )

    companion object {
        internal const val KEY_CURRENT_STEP_INDEX = "appdna_onboarding_current_step_index"
        internal const val KEY_RESPONSES = "appdna_onboarding_responses"
        // 8 D2 — navigation history for
        // previous_step_* rule operators (iOS OnboardingRenderer.swift:982-988).
        internal const val KEY_NAV_HISTORY = "appdna_onboarding_nav_history"

        /**
         * How long a flow restored after process death waits for the SDK to configure before it is
         * given up as dismissed. A restore is never a first launch, so the cached config is on disk;
         * the wait covers a slow bootstrap, not a missing one.
         */
        internal const val RESUME_READY_TIMEOUT_MS = 15_000L

        /**
         * Single-slot next-launch payload. Set by [launch]
         * immediately before `startActivity()` and consumed by `onCreate`
         * via [consumePendingLaunchPayload]. Volatile because [launch]
         * may be called from any thread and `onCreate` runs on Main.
         *
         * Only one onboarding flow can be in-flight at a time. The flow
         * manager doesn't enforce this — but the app itself does, since
         * `presentOnboarding(...)` always blocks the calling Activity
         * until the system stacks the new OnboardingActivity. If a host
         * stacks a second `launch()` before the first `onCreate` ran the
         * later one wins (matches the previous companion-static behavior;
         * we tolerate this edge case rather than queue).
         */
        @Volatile
        private var pendingLaunchPayload: LaunchPayload? = null

        /**
         * Atomically read + clear the next-launch payload. Returns null if
         * no flow was queued (cold restart with no caller, or a same-process
         * recreate where the VM should already be bound).
         */
        @Synchronized
        private fun consumePendingLaunchPayload(): LaunchPayload? {
            val p = pendingLaunchPayload
            pendingLaunchPayload = null
            return p
        }

        /**
         * Drop pending launch payload on SDK
         * shutdown so OnboardingFlowConfig + delegate + EventTracker + 5
         * lambda closures don't leak across `AppDNA.shutdown()` →
         * `configure()`. Mirrors PaywallActivity / SurveyActivity /
         * ScreenHostActivity `clearActiveLaunches()` (called from
         * `AppDNA.shutdown()` at AppDNA.kt:1752-1754). Without this,
         * `presentOnboarding()` immediately followed by `shutdown()` could
         * leave Activity launching with a stale EventTracker whose queue
         * was nulled — onboarding step events become silent no-ops.
         */
        @JvmStatic
        @Synchronized
        internal fun clearActiveLaunches() {
            pendingLaunchPayload = null
        }

        /**
         * Test seam: the payload [launch] queued, without consuming it — the manager's own event closures,
         * so a test can drive them without composing the flow.
         */
        @Synchronized
        internal fun peekPendingLaunchPayloadForTest(): LaunchPayload? = pendingLaunchPayload

        internal fun launch(context: Context, payload: LaunchPayload) {
            pendingLaunchPayload = payload
            // Learns which Activity presents the flow, so a controller purchase can keep provider UI visible.
            ai.appdna.sdk.billing.ProviderUiCover.install(context.applicationContext as? android.app.Application)

            val intent = Intent(context, OnboardingActivity::class.java).apply {
                // In the presenting Activity's task (see PaywallActivity.launch): a flow in a task of its own keeps
                // touches from reaching a provider dialog on the host's Activity during an offer's purchase.
                if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

// Flow-level continuous progress bar. A custom Box-based bar (replaces Material
// LinearProgressIndicator which floored ~4dp) so progress_height honours any thickness, plus an
// optional multi-color gradient fill (progress_gradient_colors). Extracted as a top-level composable
// so the visual-snapshot harness can render it on the JVM.
@Composable
internal fun ContinuousProgressBar(
    progress: Float,
    color: Color,
    trackColor: Color,
    height: androidx.compose.ui.unit.Dp,
    gradientColors: List<Color>? = null,
    modifier: Modifier = Modifier,
    highlight: NavChrome.Highlight? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(trackColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(height / 2))
                .then(
                    if (gradientColors != null) {
                        Modifier.background(androidx.compose.ui.graphics.Brush.horizontalGradient(gradientColors))
                    } else {
                        Modifier.background(color)
                    },
                )
                // A lighter strip along the fill's top (`progress_highlight_color`), between its rounded ends.
                .then(highlight?.let { hl ->
                    val ink = ai.appdna.sdk.core.StyleEngine.parseColor(hl.color)
                    Modifier.drawBehind {
                        val side = hl.side.dp.toPx()
                        val w = size.width - side * 2
                        val h = hl.height.dp.toPx()
                        if (w > 0f) {
                            drawRoundRect(
                                ink,
                                topLeft = androidx.compose.ui.geometry.Offset(side, hl.top.dp.toPx()),
                                size = androidx.compose.ui.geometry.Size(w, h),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2),
                            )
                        }
                    }
                } ?: Modifier),
        )
    }
}

// A nav-bar glyph (custom back arrow / close ✕) as a single Text. Extracted so the
// custom-glyph + back⇄X switch render is snapshot-testable.
@Composable
internal fun NavGlyph(glyph: String, color: Color, size: androidx.compose.ui.unit.TextUnit, stroke: Double? = null, width: Double? = null) {
    when (NavBackGlyph.resolve(glyph, stroke, width)) {
        "arrow" -> { NavBackArrow(size.value, color, stroke, width); return }
        "chevron" -> { NavBackChevron(size.value, color, stroke, width); return }
    }
    Text(
        text = glyph,
        fontSize = size,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = if (PlacementRules.backGlyphCentred(LocalPlacementRules.current)) Modifier.inkCentred(glyph, size) else Modifier,
    )
}

/**
 * Moves a one-line text so that its INK sits in the middle of its box, the size and weight unchanged: a font puts a chevron low in
 * its line, so in a disc it hung about 7dp under the middle. The ink is the platform font's own (semibold), measured once per glyph.
 */
private fun Modifier.inkCentred(text: String, size: androidx.compose.ui.unit.TextUnit): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints)
    val ink = android.graphics.Rect()
    android.graphics.Paint().apply {
        textSize = size.toPx()
        typeface = if (android.os.Build.VERSION.SDK_INT >= 28) android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, 600, false) else android.graphics.Typeface.DEFAULT_BOLD
    }.getTextBounds(text, 0, text.length, ink)
    val baseline = p[androidx.compose.ui.layout.FirstBaseline]
    val known = !ink.isEmpty && baseline != androidx.compose.ui.layout.AlignmentLine.Unspecified
    val dx = if (known) p.width / 2f - ink.exactCenterX() else 0f
    val dy = if (known) p.height / 2f - (baseline + ink.exactCenterY()) else 0f
    layout(p.width, p.height) { p.place(Math.round(dx), Math.round(dy)) }
}

/**
 * flows10 v10 — how the back control draws its glyph. A leftwards arrow (`←`, `⟵`, which is also this platform's
 * default) is drawn as a vector arrow `icon_size` wide ([NavBackArrow]), not as text: each font drew its own arrow,
 * as wide as the font draws it, so its size and shape matched neither iOS nor the console. Any other glyph stays text; blank =
 * `default`. iOS `NavBackGlyph`, console `resolveNavBackGlyph`; shared fixture `dto_parsing/nav_back_glyph`.
 */
internal object NavBackGlyph {
    fun resolve(icon: String?, stroke: Double? = null, width: Double? = null): String {
        val g = icon?.trim().orEmpty()
        if (g.isEmpty()) return "default"
        if (g == "\u2190" || g == "\u27F5") return "arrow"
        return if ((g == "\u2039" || g == "<") && (stroke(stroke) != null || width(width) != null)) "chevron" else "text"
    }

    /** `icon_stroke_width` in points, 0.5 to 6; anything else is unset. */
    fun stroke(raw: Double?): Double? = raw?.takeIf { it.isFinite() && it in 0.5..6.0 }

    /** `icon_width`, 8 to 40 in the measure of `icon_size`; anything else is unset. */
    fun width(raw: Double?): Double? = raw?.takeIf { it.isFinite() && it in 8.0..40.0 }

    /** The line thickness of a drawn chevron whose author set only a width, on the 24 grid of `icon_size`. */
    const val DEFAULT_CHEVRON_STROKE = 2.5
}

/**
 * The lucide `arrow-left` geometry, stroke 2 on 24 with round caps, in a [width] x [sizeDp] box: the console's arrow. The head
 * is drawn off the height, so a wider arrow has a longer shaft and the same head. [width] null = square.
 */
@Composable
internal fun NavBackArrow(sizeDp: Float, color: Color, stroke: Double? = null, width: Double? = null) {
    androidx.compose.foundation.Canvas(
        modifier = Modifier
            .size((width?.toFloat() ?: sizeDp).dp, sizeDp.dp)
            .testTag("onboarding.nav.back_arrow"),
    ) {
        val k = this.size.height / 24f
        val w = stroke?.toFloat()?.dp?.toPx() ?: (2f * k)
        val cap = androidx.compose.ui.graphics.StrokeCap.Round
        val tip = this.size.width * 5f / 24f
        val end = this.size.width * 19f / 24f
        val head = minOf(7f * k, end - tip)
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, androidx.compose.ui.geometry.Offset(x1, y1 * k), androidx.compose.ui.geometry.Offset(x2, y2 * k), strokeWidth = w, cap = cap)
        seg(end, 12f, tip, 12f)
        seg(tip + head, 19f, tip, 12f)
        seg(tip, 12f, tip + head, 5f)
    }
}

/**
 * A chevron with an authored line thickness or width: two arms in a [width] x [sizeDp] box, exactly [sizeDp] high with its round
 * caps and half the box wide (45 degrees when [width] is null: square).
 */
@Composable
internal fun NavBackChevron(sizeDp: Float, color: Color, stroke: Double?, width: Double? = null) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size((width?.toFloat() ?: sizeDp).dp, sizeDp.dp).testTag("onboarding.nav.back_chevron")) {
        val h = this.size.height
        val w = stroke?.toFloat()?.dp?.toPx() ?: (h * NavBackGlyph.DEFAULT_CHEVRON_STROKE.toFloat() / 24f)
        val arm = (this.size.width - w) / 2f
        val tip = (this.size.width - arm) / 2f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(tip + arm, w / 2f); lineTo(tip, h / 2f); lineTo(tip + arm, h - w / 2f)
        }
        drawPath(
            path, color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

/**
 * The ✕ that closes an onboarding flow, with its authored style.
 *
 * 🔴 Every value here was hardcoded: `Text("✕")` at 14sp in `onBackground` at 60% alpha,
 * in a row inset 8dp from the screen edge. The report named all of it. Mirrors iOS `DismissGlyph`,
 * including the 44dp minimum tap target, which does NOT shrink with the glyph: an author making the
 * ✕ smaller must not make it harder to hit, which is half of what was reported.
 */
@Composable
internal fun DismissGlyph(
    style: DismissButtonStyle?,
    fallbackSize: Double? = null,
    fallbackColor: Color? = null,
    // The step behind the ✕ is dark, a gradient or an image: an unstyled ✕ is drawn light ([UnstyledInk]).
    onDark: Boolean = false,
) {
    val size = style?.icon_size ?: fallbackSize ?: 14.0
    val colour = style?.icon_color?.takeIf { it.isNotEmpty() }
        ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
        ?: fallbackColor
        ?: if (onDark) UnstyledInk.DARK_CHROME else UnstyledInk.LIGHT_CHROME
    val background = style?.bg_color?.takeIf { it.isNotEmpty() }
        ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }

    Box(
        modifier = Modifier.size(44.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = if (background != null) {
                Modifier
                    .background(
                        background,
                        androidx.compose.foundation.shape.RoundedCornerShape((style?.bg_radius ?: size).dp),
                    )
                    .padding((size * 0.5).dp)
            } else {
                Modifier
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = style?.icon?.takeIf { it.isNotEmpty() } ?: "\u2715",
                fontSize = size.sp,
                fontWeight = FontWeight.SemiBold,
                color = colour,
            )
        }
    }
}

@Composable
internal fun OnboardingFlowHost(
    flow: OnboardingFlowConfig,
    // VM is the single source of truth for `currentIndex`
    // + `responses`. The composable observes Compose state inside the VM
    // directly so writes survive Activity recreation without a separate
    // mirroring `LaunchedEffect`. Optional for tests / previews that build
    // the host without an Activity — when null we fall back to local
    // `remember`-backed state, mirroring the original behavior.
    viewModel: OnboardingViewModel? = null,
    delegate: AppDNAOnboardingDelegate? = null,
    eventTracker: EventTracker? = null,
    onStepViewed: (String, Int) -> Unit,
    onStepCompleted: (String, Int, Map<String, Any>?) -> Unit,
    onStepSkipped: (String, Int) -> Unit,
    onFlowCompleted: (Map<String, Any>) -> Unit,
    onFlowDismissed: (String, Int) -> Unit,
    // the flow ends from a `sign_in` press: (lastStepId, lastStepIndex, hostTookIt). `hostTookIt` = the app
    // answered `onSignInRequested` with true (then `onOnboardingDismissed` is not called). Null (a test or preview host):
    // `onFlowDismissed` runs instead.
    onSignInExit: ((String, Int, Boolean) -> Unit)? = null,
    // Propagated to step renderers so block-level `dark`
    // overrides from the console are picked correctly.
    @Suppress("UNUSED_PARAMETER") isDark: Boolean = false,
) {
    // When running under an Activity, use the VM's state
    // directly so the composable's `currentIndex` / `responses` survive
    // Activity recreation. When the VM is null (test / preview path) fall
    // back to local `remember`-backed state seeded from the legacy
    // process-death restore route below.
    // read once per presentation; refused everywhere but sandbox + a test key.
    val signInTestMode = remember(flow.id) {
        SignInTestMode.isActive(flow).also {
            if (!it && flow.settings.sign_in_test_mode == true) {
                ai.appdna.sdk.Log.warning("[Onboarding] sign_in_test_mode is ignored: it needs the sandbox environment and an adn_test_ key.")
            }
        }
    }
    val currentIndexState = viewModel?.currentIndex
        ?: remember { mutableIntStateOf(0) }
    val responses: SnapshotStateMap<String, Any> = viewModel?.responses
        ?: remember { mutableStateMapOf() }

    // One-shot consume the process-death restore snapshot.
    // The VM holds the snapshot when the Activity rehydrated from
    // `savedInstanceState` and the responses map was empty (cold restore).
    LaunchedEffect(viewModel) {
        val vm = viewModel ?: return@LaunchedEffect
        val ri = vm.restoredStepIndex
        val rr = vm.restoredResponses
        if (ri != null) {
            currentIndexState.intValue = ri
            vm.restoredStepIndex = null
        }
        if (rr != null) {
            responses.putAll(rr)
            vm.restoredResponses = null
        }
    }

    // Compose's `MutableIntState` `getValue` / `setValue`
    // operator extensions let us bind a local `var` to the VM-backed state
    // so the rest of the composable body keeps its existing assignment
    // syntax (`currentIndex++`, `currentIndex = targetIndex`) while writes
    // route through `currentIndexState.intValue` and survive recreation.
    var currentIndex by currentIndexState

    // Haptic feedback for step advance / back / dismiss /
    // button-tap interactions, gated by `flow.settings.haptic.enabled`.
    val hostView = LocalView.current
    val hapticConfig = flow.settings.haptic
    val coroutineScope = rememberCoroutineScope()
    // OB-5 — hoist Activity context for the
    // OnboardingPaywallBridge presentation path. AppDNA.paywall.present
    // requires an Activity, and the OnboardingActivity itself is the
    // topmost; this Composable is rendered inside it.
    val activityCtx = androidx.compose.ui.platform.LocalContext.current

    // 7+8 — navigation history stack for
    // `previous_step_equals` / `previous_step_in` rule operators
    // (iOS OnboardingRenderer.swift:982-988, 1065-1088). Push the step
    // id we're LEAVING from before changing currentIndex; rule evaluator
    // reads `lastOrNull()` as the user's previous step. Mirrors iOS
    // `navigationHistory: [String]`.
    //
    // Hoisted into OnboardingViewModel so it survives
    // Activity recreation alongside currentIndex / responses. Test path
    // (no VM available) falls back to a `remember` list — recreation
    // wouldn't apply there.
    val navigationHistory = viewModel?.navigationHistory ?: remember { mutableStateListOf<String>() }

    // Hook state
    var isProcessing by remember { mutableStateOf(false) }
    // One press leaves a step at most once; see [AdvanceGate]. In the VM so an answer in flight across an Activity
    // recreation is still the one that counts.
    val advanceGate = viewModel?.advanceGate ?: remember { AdvanceGate() }
    // Every way out of the flow closes the gate, so a late answer cannot complete or dismiss it a second time.
    @Suppress("NAME_SHADOWING")
    val onFlowCompleted: (Map<String, Any>) -> Unit = { advanceGate.finish(); onFlowCompleted(it) }
    @Suppress("NAME_SHADOWING")
    val onFlowDismissed: (String, Int) -> Unit = { id, idx -> advanceGate.finish(); onFlowDismissed(id, idx) }
    // a `sign_in` press is with the app; a second press is not asked again.
    var signInPending by remember { mutableStateOf(false) }
    // The in-flight guard for element interactions moved from here (flow-level) to
    // the step's per-PRESENTATION `InteractionCoordinator`: a slow reply from a step the user left no
    // longer blocks the next step's interactions.
    var loadingText by remember { mutableStateOf("Processing...") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showError by remember { mutableStateOf(false) }
    // Success banner state (port of iOS v1.0.60
    // amendment `.stay(message:)`). Mirrors the existing error banner pair.
    var successMessage by remember { mutableStateOf<String?>(null) }
    var showSuccess by remember { mutableStateOf(false) }
    // the chrome rows' height in px: a `content_on_nav_row` step's content is pulled up beneath them by it.
    var navChromeHeightPx by remember { mutableStateOf(0) }
    // Read from VM so onBeforeStepRender
    // overrides survive Activity recreation. Was composable-scoped
    // `remember` which reset on rotation/locale/dark-mode toggle while
    // sister state (currentIndex/responses/navHistory) survived,
    // causing a flash of original config until LaunchedEffect re-awaited
    // onBeforeStepRender. Mirrors iOS @State preservation via SwiftUI
    // view-identity diffing.
    val configOverrides = viewModel?.configOverrides ?: remember { mutableStateMapOf() }
    // Host data pending, per presentation of the step on screen. Created here, in
    // composition, BEFORE the step's first resolve: the delegate call itself only starts in the
    // LaunchedEffect below, and without this the first frame would be treated as "after pending".
    val hostDataPresentations = viewModel?.hostDataPresentations ?: remember { HostDataPresentations() }
    // The interaction data layer, its stamps and `callSeq`, beside `configOverrides`
    // with exactly its lifetime; the holder every reader of `hook_data` goes through.
    val hostDataInteractionStore = viewModel?.hostDataInteractionStore ?: remember { HostDataInteractionStore() }
    val hostDataAccess = remember(configOverrides, hostDataInteractionStore, hostDataPresentations) {
        HostDataInteractionAccess(configOverrides, hostDataInteractionStore, hostDataPresentations)
    }
    val hostDataPresentation: HostDataPresentation? = if (currentIndex < flow.steps.size) {
        val s = flow.steps[currentIndex]
        hostDataPresentations.presentationFor(
            step = s,
            stepIndex = currentIndex,
            hasDelegate = delegate != null,
            // Cached = a base, or a layer VALUE under a key the step references. Sampled only
            // when the presentation is created (latched).
            // Read WITHOUT observation: it only matters when a presentation is created (a navigation,
            // which recomposes anyway), so a layer write must not recompose the whole flow host.
            hasCachedOverride = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                hostDataAccess.cachedAtArrival(s)
            },
        )
    } else null

    val progress = if (flow.steps.isNotEmpty()) {
        (currentIndex + 1).toFloat() / flow.steps.size
    } else 0f

    // Hook event tracking helper
    fun trackHookEvent(event: String, step: OnboardingStep, extra: Map<String, Any> = emptyMap()) {
        val props = mutableMapOf<String, Any>(
            "flow_id" to flow.id,
            "step_id" to step.id,
        )
        props.putAll(extra)
        eventTracker?.track(event, ai.appdna.sdk.core.ContentStamp.apply(props, flow.contentStamp))
    }

    // Flow-host half of the element-interaction wiring. Awaits the host delegate's
    // onElementInteraction, then folds the ElementInteractionResult into an AppliedInteraction the STEP
    // scope applies (inputValues + fieldConfigOverrides + advance). No advance logic here — the flow host
    // can't see the step's blocks to validate; the step scope routes any advance through the required-
    // field-gated handleAction("next"). Mirrors iOS OnboardingFlowHost.performInteraction.
    //
    // Now the bare host call. The lock, the 8 s refresh deadline, throw → nil, the
    // generation token and the "still current?" check live in the step's `InteractionCoordinator`, which
    // also passes its OWN step id (reading `flow.steps[currentIndex]` here sent the INCOMING step's id
    // during an exit transition).
    // Stable instances that read the LATEST delegate / flow, so the per-step wiring can be remembered.
    val latestInteractionDelegate by rememberUpdatedState(delegate)
    val latestFlowId by rememberUpdatedState(flow.id)
    val elementInteractionCall: ElementInteractionCall = remember {
        { stepId, blockId, action, value, inputValues ->
            latestInteractionDelegate?.onElementInteraction(
                flowId = latestFlowId,
                stepId = stepId,
                blockId = blockId,
                action = action,
                value = value,
                inputValues = inputValues,
            )
        }
    }
    val hasInteractionHandler: () -> Boolean = remember { { latestInteractionDelegate != null } }

    // OB-7 — image preload at flow init.
    // iOS `OnboardingRenderer.swift:130-139` walks every step's content_blocks
    // recursively, collects every image_url referenced, and pre-warms
    // NSURLCache + UIImage decode so the first paint of each step doesn't
    // do a synchronous network fetch. Without this, every step renders
    // blank-image placeholders that snap to loaded mid-scroll.
    //
    // The Android `ImagePreloader` (core/ImagePreloader.kt) was already
    // shipped earlier but never CALLED. Wire it here once at
    // flow start; Coil dedupes its own work so a second call (e.g. from
    // a hook-driven config refresh) is safe.
    val preloaderContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(flow.id) {
        try {
            val urls = collectFlowImageURLs(flow)
            if (urls.isNotEmpty()) {
                ai.appdna.sdk.core.ImagePreloader(preloaderContext).prefetch(urls)
            }
        } catch (e: Throwable) {
            // Non-fatal — image preload is purely a UX speedup.
            ai.appdna.sdk.Log.warning { "Image preload failed: ${e.message}" }
        }
    }

    // Before-render hook + step viewed tracking
    // Gate by VM-scoped lastViewedStepIndex so
    // onBeforeStepRender + onStepViewed only fire on genuine currentIndex
    // changes, NOT on every Activity recreation (rotation, locale change,
    // dark/light toggle, process-death restore). Without this, hosts whose
    // onBeforeStepRender does network work pay duplicate billing per
    // rotation; ETL sees inflated `onboarding_step_viewed` counts. Mirrors
    // iOS `OnboardingRenderer.swift:421-438` `.onAppear` semantics on a
    // view tagged with `.id(currentIndex)` — fires once per index change
    // (including back-nav re-visits via id swap) but NOT on rotation.
    LaunchedEffect(currentIndex) {
        val presentation = hostDataPresentation
        // A call cancelled before replying (Activity recreation) is re-fired ONCE,
        // bypassing the lastViewedStepIndex guard, as the latest generation with a fresh deadline.
        // The decision lives in `beforeStepRenderEffect` so the shared fixture drives the SAME gate.
        beforeStepRenderEffect(
            stepIndex = currentIndex,
            stepCount = flow.steps.size,
            presentation = presentation,
            lastViewedStepIndex = { viewModel?.lastViewedStepIndex },
            setLastViewedStepIndex = { viewModel?.lastViewedStepIndex = it },
        ) {
            val step = flow.steps[currentIndex]
            val stepIndex = currentIndex
            val d = delegate

            /*
             * Ask the OS for a review as the step APPEARS, never from a tap.
             *
             * Inside the per-step effect, so it fires once per arrival and not on recomposition.
             * `triggerReview` is itself rate-limited (3 a year, 90 days apart) on top of the OS
             * quota, and reports nothing about the outcome — neither store will say.
             */
            if (step.request_store_review == true) {
                ai.appdna.sdk.feedback.ReviewPromptManager.triggerReview(activityCtx)
            }
            // 🔴 BOUNDED. Every host is asked to FETCH DATA here, so a customer awaiting their
            // own backend on a bad connection would otherwise hang the step indefinitely. 3s rather
            // than the hook default of 10s: this call stands between the user and a visible screen.
            // The deadline is a SEPARATE delay(3000) path that ends pending even when
            // the host ignores cancellation (withTimeoutOrNull alone cannot), with generation tokens
            // so only the latest call ends it; `onStepViewed` fires exactly once per step view.
            runBeforeStepRenderHook(
                presentation = presentation ?: HostDataPresentation(step.id, stepIndex, -1).also { it.start(false) },
                hostScope = this,
                call = {
                    d?.onBeforeStepRender(
                        flowId = flow.id,
                        stepId = step.id,
                        stepIndex = stepIndex,
                        stepType = step.type.value,
                        responses = responses.toMap()
                    )
                },
                onOverride = {},
                // The base is stamped with the `callSeq` this call drew at its START.
                drawSeq = hostDataAccess::nextCallSeq,
                onStampedOverride = { override, seq ->
                    // Called only for a reply that arrived BEFORE the 3 s deadline — a reply after it
                    // is dropped (`runBeforeStepRenderHook`), as on iOS. Even then it is applied only
                    // if the user is STILL on this step: writing it into a step they have left would
                    // rewrite a screen they are no longer looking at (iOS `handleStepAppear`). On
                    // expiry the flow proceeds with cache then static options.
                    if (currentIndex < flow.steps.size && flow.steps[currentIndex].id == step.id) {
                        hostDataAccess.applyBeforeRenderReply(step.id, override, seq)
                    }
                },
                onStepViewed = { onStepViewed(step.id, stepIndex) },
                // Left before the reply (the index moved on): the step WAS viewed — fire it now.
                // Still presented (recreation): the re-fire fires it instead.
                stillPresented = { presentation == null || hostDataPresentations.current === presentation },
            )
        }
    }

    // Auto-dismiss error after 5 seconds
    LaunchedEffect(showError) {
        if (showError) {
            kotlinx.coroutines.delay(5000)
            showError = false
            errorMessage = null
        }
    }

    // Auto-dismiss success after 4 seconds (mirrors iOS
    // `OnboardingRenderer.swift:351-388` 4000ms LaunchedEffect timer).
    LaunchedEffect(showSuccess) {
        if (showSuccess) {
            kotlinx.coroutines.delay(4000)
            showSuccess = false
            successMessage = null
        }
    }

    // Helper functions

    // Forward reference to `advanceOrComplete`
    // so `presentPaywallTriggerNode.routeOutcome` can re-run next-step
    // rules when a paywall outcome target is unknown / typo'd. Direct
    // forward reference to a local function is illegal in Kotlin (advance
    // is declared after presentPaywallTriggerNode); a lambda var bridges
    // the gap. Assigned right after `advanceOrComplete` is defined below.
    // Matches iOS `renderer.navigateToTarget(chosen)` →
    // `advanceOrComplete()` fallthrough at OnboardingRenderer.swift:1236-1238.
    var advanceOrCompleteRef: (() -> Unit)? = null

    // OB-5 — present a paywall_trigger node by id.
    // Mirrors iOS OnboardingRenderer.swift:1186-1272 (`presentPaywallTrigger`)
    // + `routeOutcome`. Extracted as a local function so it can be invoked
    // from BOTH the rule-evaluation `RuleTarget.PaywallTrigger` branch AND
    // recursively from within `routeOutcome`'s "default" branch when an
    // outcome target points at another paywall_trigger node (winback / soft
    // → hard chain). iOS handles chained triggers via `navigateToTarget`;
    // this Android local function mirrors the same routing surface.
    //
    // `depth` is a recursion guard — chained paywalls deeper than 8 levels
    // are almost certainly a config loop; collapse to flow-complete.
    fun presentPaywallTriggerNode(triggerNodeId: String, depth: Int = 0) {
        if (depth > 8) {
            ai.appdna.sdk.Log.warning(
                "OnboardingPaywallBridge: chained paywall depth >8, completing flow"
            )
            @Suppress("UNCHECKED_CAST")
            onFlowCompleted(responses.toMap() as Map<String, Any>)
            return
        }
        // Resolve trigger data — mirrors iOS resolvePaywallTriggerData:
        // prefer graph_nodes, fall back to graph_layout.nodes for back-compat.
        @Suppress("UNCHECKED_CAST")
        val triggerData: Map<String, Any?>? = run {
            val fromNodes = flow.graph_nodes?.get(triggerNodeId) as? Map<String, Any?>
            if (fromNodes != null) return@run fromNodes
            val nodes = flow.graph_layout?.get("nodes") as? List<*>
            val match = nodes?.firstOrNull {
                ((it as? Map<*, *>)?.get("id") as? String) == triggerNodeId
            } as? Map<*, *>
            (match?.get("data") as? Map<String, Any?>)
        }
        // Resolve paywall id + the skip gate. Both now live in the pure
        // [PaywallTriggerResolver] so they can be exercised without an Activity, Play Billing
        // or the event tracker; this closure only performs what the outcome describes.
        val runtimeLocked = AppDNA.runtimeLock != null
        val decision = PaywallTriggerResolver.decide(
            triggerData = triggerData,
            hasActiveSubscription = !runtimeLocked && AppDNA.billing.hasActiveSubscription(),
            runtimeLocked = runtimeLocked,
        )
        val paywallId: String = when (decision) {
            is PaywallTriggerResolver.PaywallTriggerOutcome.CompleteFlow -> {
                Log.warning("Onboarding paywall_trigger node $triggerNodeId has no paywall_id; completing flow.")
                @Suppress("UNCHECKED_CAST")
                onFlowCompleted(responses.toMap() as Map<String, Any>)
                return
            }
            is PaywallTriggerResolver.PaywallTriggerOutcome.Present -> decision.paywallId
            is PaywallTriggerResolver.PaywallTriggerOutcome.Skip -> decision.paywallId
        }
        val onSuccessTarget = (triggerData?.get("on_success_target") as? String)?.takeIf { it.isNotBlank() }
        val onFailTarget = (triggerData?.get("on_fail_target") as? String)?.takeIf { it.isNotBlank() }
        val onDismissTarget = (triggerData?.get("on_dismiss_target") as? String)?.takeIf { it.isNotBlank() }
        val legacyDismiss = triggerData?.get("on_dismiss") as? String ?: "continue"
        val edgeTarget = triggerData?.get("next_target") as? String
        // Detect whether a target id refers to a paywall_trigger node.
        // Mirrors iOS `graphNodeType(for:)` plus the `paywall_trigger_` prefix
        // fallback at OnboardingRenderer.swift:1166-1184. Used by routeOutcome
        // below to detect chained paywall_trigger destinations.
        fun isPaywallTriggerTarget(target: String): Boolean {
            if (target.startsWith("paywall_trigger_")) return true
            val nodeData = flow.graph_nodes?.get(target) as? Map<*, *>
            return (nodeData?.get("type") as? String) == "paywall_trigger"
        }
        // Outcome router — mirrors iOS `routeOutcome` closure at lines
        // 1207-1245. Recurses into `presentPaywallTriggerNode` when the
        // chosen target is itself a paywall_trigger (winback chain).
        val routeOutcome: (String?, String, String) -> Unit = { configured, defaultBehavior, reason ->
            val chosen = configured ?: defaultBehavior
            when (chosen) {
                "stay" -> {
                    eventTracker?.track(
                        "onboarding_paywall_stay",
                        mapOf(
                            "flow_id" to flow.id,
                            "paywall_id" to paywallId,
                            "reason" to reason,
                        ) + flow.contentStamp,
                    )
                }
                "complete_flow", "" -> {
                    eventTracker?.track(
                        "onboarding_completed",
                        mapOf(
                            "flow_id" to flow.id,
                            "paywall_id" to paywallId,
                            "completed_via" to reason,
                        ) + flow.contentStamp,
                    )
                    @Suppress("UNCHECKED_CAST")
                    onFlowCompleted(responses.toMap() as Map<String, Any>)
                }
                "continue" -> {
                    if (!edgeTarget.isNullOrBlank()) {
                        if (isPaywallTriggerTarget(edgeTarget)) {
                            presentPaywallTriggerNode(edgeTarget, depth + 1)
                        } else if (edgeTarget.startsWith("end_") ||
                            ((flow.graph_nodes?.get(edgeTarget) as? Map<*, *>)?.get("type") as? String) == "end") {
                            // Match iOS
                            // navigateToTarget(edge) `end_*` / nodeType=="end"
                            // detection (OnboardingRenderer.swift:1169-1172).
                            // Without this, paywall outcomes whose continue
                            // edge targets an end node fell into the step
                            // lookup, missed, and re-ran the SAME step's
                            // rules — re-firing the paywall_trigger up to 8
                            // times before depth>8 force-completed with
                            // wrong analytics.
                            eventTracker?.track(
                                "onboarding_completed",
                                mapOf(
                                    "flow_id" to flow.id,
                                    "paywall_id" to paywallId,
                                    "completed_via" to reason,
                                ) + flow.contentStamp,
                            )
                            @Suppress("UNCHECKED_CAST")
                            onFlowCompleted(responses.toMap() as Map<String, Any>)
                        } else {
                            val tIdx = flow.steps.indexOfFirst { it.id == edgeTarget }
                            if (tIdx >= 0) {
                                // DO NOT push history here.
                                // advanceOrComplete already pushed the leaving
                                // step before invoking presentPaywallTriggerNode
                                // (line 711). Pushing again caused back-nav to
                                // consume two history entries to move one step
                                // back.
                                currentIndex = tIdx
                            }
                            else {
                                // Re-run
                                // current step's next_step_rules via the
                                // forward-ref lambda set up below
                                // advanceOrComplete. Matches iOS
                                // navigateToTarget(edge) → advanceOrComplete
                                // fallthrough at OnboardingRenderer.swift
                                // :1166-1184.
                                advanceOrCompleteRef?.invoke()
                                    ?: run {
                                        if (currentIndex + 1 < flow.steps.size) {
                                            currentIndex++
                                        } else {
                                            @Suppress("UNCHECKED_CAST")
                                            onFlowCompleted(responses.toMap() as Map<String, Any>)
                                        }
                                    }
                            }
                        }
                    } else {
                        eventTracker?.track(
                            "onboarding_completed",
                            mapOf(
                                "flow_id" to flow.id,
                                "paywall_id" to paywallId,
                                "completed_via" to reason,
                            ) + flow.contentStamp,
                        )
                        @Suppress("UNCHECKED_CAST")
                        onFlowCompleted(responses.toMap() as Map<String, Any>)
                    }
                }
                else -> {
                    // Detect chained paywall_trigger or end node first
                    // (iOS navigateToTarget at OnboardingRenderer.swift:1166).
                    if (isPaywallTriggerTarget(chosen)) {
                        presentPaywallTriggerNode(chosen, depth + 1)
                    } else if (chosen.startsWith("end_") ||
                        ((flow.graph_nodes?.get(chosen) as? Map<*, *>)?.get("type") as? String) == "end") {
                        @Suppress("UNCHECKED_CAST")
                        onFlowCompleted(responses.toMap() as Map<String, Any>)
                    } else {
                        // Treat as a step ID — navigate.
                        val tIdx = flow.steps.indexOfFirst { it.id == chosen }
                        if (tIdx >= 0) {
                            // DO NOT push history here.
                            // advanceOrComplete already pushed the leaving
                            // step (line 711) before invoking
                            // presentPaywallTriggerNode. Pushing again
                            // caused double-pop on back-nav.
                            currentIndex = tIdx
                        } else {
                            // Re-run current
                            // step's next_step_rules via the forward-ref
                            // lambda set up below advanceOrComplete.
                            // Matches iOS navigateToTarget(chosen) →
                            // advanceOrComplete fallthrough at
                            // OnboardingRenderer.swift:1180-1184. Was a
                            // simplified linear `currentIndex++` that
                            // skipped conditional logic on typo'd outcome
                            // targets.
                            advanceOrCompleteRef?.invoke()
                                ?: run {
                                    if (currentIndex + 1 < flow.steps.size) {
                                        currentIndex++
                                    } else {
                                        @Suppress("UNCHECKED_CAST")
                                        onFlowCompleted(responses.toMap() as Map<String, Any>)
                                    }
                                }
                        }
                    }
                }
            }
        }
        val legacyDismissDefault: String = when (legacyDismiss) {
            "block", "skip_to_end" -> "complete_flow"
            "continue" -> "continue"
            else -> "continue"
        }

        // The already-subscribed and runtime-lock skip gates. The decision
        // was taken above by [PaywallTriggerResolver]; both branches auto-skip
        // resolver chain (on_subscribed_skip_target → on_success_target → legacy "continue" edge)
        // and are told apart in analytics by `reason`.
        if (decision is PaywallTriggerResolver.PaywallTriggerOutcome.Skip) {
            eventTracker?.track(
                "onboarding_paywall_skip",
                mapOf(
                    "flow_id" to flow.id,
                    "paywall_id" to paywallId,
                    "reason" to decision.reason,
                ) + flow.contentStamp,
            )
            routeOutcome(decision.target, decision.defaultBehavior, decision.reason)
            return
        }

        val bridge = OnboardingPaywallBridge(
            onPurchased = { routeOutcome(onSuccessTarget, "continue", "paywall_purchased") },
            onFailed = { routeOutcome(onFailTarget, "stay", "paywall_payment_failed") },
            onDismissedWithoutPurchase = {
                routeOutcome(onDismissTarget, legacyDismissDefault, "paywall_dismissed")
            },
            // Back returns the user to the step that opened the paywall. That step never left the screen
            // (the paywall is an activity over this one), but advancing into the paywall pushed it onto the
            // history as the step being LEFT; take that entry back off, or the step's own back arrow would
            // "go back" to itself.
            onBack = {
                val here = flow.steps.getOrNull(currentIndex)?.id
                OnboardingPaywallBack.restoreHistory(navigationHistory, here)
            },
        )
        val activity = activityCtx as? android.app.Activity
        if (activity != null) {
            // 100ms delay before presenting paywall mirrors
            // iOS Task.sleep(100ms) at OnboardingRenderer.swift:1280 so
            // the host fade-out cadence is preserved. Android previously
            // called presentPaywall immediately producing a snappier-but-
            // jarring transition.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                // Use the static AppDNA.presentPaywall — it accepts a per-call
                // listener (AppDNA.paywall.present instance method only re-uses
                // the global listener slot). The bridge then forwards every
                // delegate event to the global host listener via
                // AppDNA.paywall.listener (OnboardingPaywallBridge.forwardOnMain).
                AppDNA.presentPaywall(
                    activity = activity,
                    id = paywallId,
                    context = null,
                    listener = bridge,
                )
            }, 100)
        } else {
            ai.appdna.sdk.Log.warning(
                "OnboardingPaywallBridge: no Activity context; falling back to legacy __paywall_trigger marker."
            )
            val merged = responses.toMutableMap()
            merged["__paywall_trigger"] = paywallId
            @Suppress("UNCHECKED_CAST")
            onFlowCompleted(merged.toMap() as Map<String, Any>)
        }
    }

    /**
     * A step submission whose completion event is waiting on the hook's verdict.
     *
     * Null unless a hook is in flight. [applyOutcome] fires it if — and only if — the outcome actually
     * navigates away from the step, and clears it otherwise so a blocked attempt cannot leak into the
     * next one. Deliberately a plain `var`, not Compose state: nothing renders from it, and a
     * recomposition must not resurrect a consumed completion.
     */
    var pendingStepCompletion: Triple<String, Int, Map<String, Any>?>? = null

    // The advance/skip/merge/hook-result logic moved verbatim into the pure
    // [OnboardingAdvance] state machine (it was unreachable from any test while it lived in
    // these closures). This is the only place that turns its description of what should happen
    // into the Compose-scoped side effects: haptic, history push, analytics, navigation.
    fun applyOutcome(outcome: OnboardingAdvance.AdvanceOutcome) {
        // 🔴 THE STEP COMPLETES WHEN THE FLOW LEAVES IT — NOT WHEN THE USER TAPS THE BUTTON.
        //
        // `Stay` means the hook said no (wrong password, failed sign-in, validation error): the user is
        // still looking at the same step and nothing completed. Emitting only on a navigating outcome is
        // what makes `onboarding_step_completed` mean what its name says.
        //
        // Cleared either way — a blocked attempt must not leak into the next one, and a user who fixes
        // their password and succeeds emits exactly ONE completion.
        pendingStepCompletion?.let { (stepId, index, data) ->
            pendingStepCompletion = null
            if (outcome.navigation.completesStep) {
                onStepCompleted(stepId, index, data)
            }
        }

        // `on_step_advance` haptic fires before any analytics or navigation,
        // and only on a natural advance (mirrors iOS HapticController in advanceStep()).
        if (outcome.hapticOnAdvance) {
            HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig)
        }
        navigationHistory.addAll(outcome.historyPush)
        if (outcome.navigation.completesStep) {
            advanceGate.left()
            isProcessing = false
        }
        if (outcome.responses != responses) {
            responses.clear()
            responses.putAll(outcome.responses)
        }
        // Persist computed data for cross-module access.
        outcome.computedData?.let { ai.appdna.sdk.core.SessionDataStore.instance?.mergeComputedData(it) }
        outcome.events.forEach { eventTracker?.track(it.name, ai.appdna.sdk.core.ContentStamp.apply(it.props, flow.contentStamp)) }
        when (val banner = outcome.banner) {
            is OnboardingAdvance.Banner.Error -> {
                errorMessage = banner.message
                showError = true
            }
            is OnboardingAdvance.Banner.Success -> {
                successMessage = banner.message
                showSuccess = true
            }
            null -> Unit
        }
        when (val nav = outcome.navigation) {
            is OnboardingAdvance.Navigation.GoToIndex -> currentIndex = nav.index
            is OnboardingAdvance.Navigation.CompleteFlow -> {
                // `Complete` / `CompleteWithDeepLink`: recorded BEFORE completion, so the one completion
                // opener opens it after `onOnboardingCompleted`.
                outcome.completionLink?.let { PendingCompletionRoute.record(it) }
                onFlowCompleted(nav.responses)
            }
            is OnboardingAdvance.Navigation.PresentPaywallTrigger -> presentPaywallTriggerNode(nav.nodeId)
            is OnboardingAdvance.Navigation.Stay -> Unit
        }
    }

    fun advanceOrComplete() {
        applyOutcome(
            OnboardingAdvance.advance(
                flow = flow,
                currentIndex = currentIndex,
                responses = responses.toMap(),
                navigationHistory = navigationHistory.toList(),
                pressedButtonId = OnboardingPressedButton.take(),
            )
        )
    }

    /**
     * What the progress bar's "Skip" link does.
     *
     * 🔴 `settings.skip_to_step` WAS DECODED BY BOTH PLATFORMS AND READ BY NEITHER. It sits one
     * field away from `progress_skip_label` in `OnboardingSettings`, and this link was the only
     * thing it could have meant: Skip advanced ONE step, which is indistinguishable from pressing
     * the CTA, so a flow that offered "Skip" walked the user through the rest of it anyway.
     *
     * With a target set, Skip jumps there through [OnboardingAdvance.skipTo] — the same path a
     * `skip_to` button action takes, so the jump emits `step_skipped` with its `from`/`to` and the
     * funnel can tell a step that was jumped over from one the user never reached. An unknown
     * target falls through to an ordinary advance inside `skipTo`, so a stale step id degrades to
     * today's behaviour rather than trapping the user.
     *
     * Mirrors iOS `skipFromProgress`.
     */
    fun skipFromProgress() {
        val target = ProgressSkipTarget.resolve(flow.settings.skip_to_step, flow.steps.map { it.id })
        if (target == null) {
            advanceOrComplete()
            return
        }
        HapticEngine.triggerIfEnabled(
            hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig,
        )
        applyOutcome(
            OnboardingAdvance.skipTo(
                flow = flow,
                currentIndex = currentIndex,
                targetStepId = target,
                responses = responses.toMap(),
                navigationHistory = navigationHistory.toList(),
            )
        )
    }

    /**
     * The step-back the flow's own back arrow performs: haptic, then the step the user came FROM.
     * Android's system Back calls the same function wherever the arrow is shown ([OnboardingSystemBack]).
     */
    /**
     * flows10 — what a tap on the nav row's accessory does. The same moves the chrome already makes: Skip is the
     * progress Skip (honouring `skip_to_step`), Next advances, Go-to-step jumps like a `skip_to`, a link opens in a
     * Custom Tab and the step stays, Close is the ✕. Mirrors iOS `navAccessoryTapped`.
     */
    fun navAccessoryTapped(acc: NavChrome.Accessory) {
        if (isProcessing || currentIndex >= flow.steps.size) return
        when (acc.action) {
            "next" -> { pendingStepCompletion = null; advanceOrComplete() }
            "skip" -> { pendingStepCompletion = null; skipFromProgress() }
            "go_to_step" -> {
                val target = acc.actionValue ?: return
                pendingStepCompletion = null
                HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig)
                applyOutcome(
                    OnboardingAdvance.skipTo(
                        flow = flow,
                        currentIndex = currentIndex,
                        targetStepId = target,
                        responses = responses.toMap(),
                        navigationHistory = navigationHistory.toList(),
                    )
                )
            }
            "link" -> ai.appdna.sdk.core.InAppLinks.open(hostView.context, acc.actionValue)
            "dismiss" -> {
                HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_button_tap, hapticConfig)
                pendingStepCompletion = null
                onFlowDismissed(flow.steps[currentIndex].id, currentIndex)
            }
        }
    }

    fun stepBack() {
        // Back navigation reuses
        // `on_step_advance` haptic style.
        HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig)
        // Jump to the popped step's
        // index, NOT currentIndex-1. iOS uses the popped
        // index (OnboardingRenderer.swift:259-262) so
        // non-linear flows (rule-skip, paywall continue,
        // analytics→target) back-nav lands on the step
        // the user actually came FROM. The old
        // `currentIndex--` path landed on whatever step
        // sat at index-1 even if the user had skipped
        // over it. Android tracks step IDs (not Ints)
        // so we look up the index by id; if the id no
        // longer resolves (e.g. flow rebuilt), fall
        // back to currentIndex-1.
        val previousId = navigationHistory.lastOrNull()
        val previousIndex = previousId
            ?.let { id -> flow.steps.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: maxOf(currentIndex - 1, 0)
        // 🔴 Discard a completion waiting on an in-flight hook — going back means
        // the user did NOT complete this step; the next applyOutcome would otherwise
        // record a completion for the step they just abandoned. iOS does the same.
        pendingStepCompletion = null
        if (navigationHistory.isNotEmpty()) {
            navigationHistory.removeAt(navigationHistory.lastIndex)
        }
        advanceGate.left()
        currentIndex = previousIndex
    }

    /**
     * THE STEP'S TAP-ANYWHERE ADVANCE, in one place.
     *
     * 🔴 The guard takes the index it is asked about rather than reading `currentIndex`, because
     * the step view's own handler fires for the step it is drawing — which during a transition is
     * not always the current one. A tap that reaches more than one call site still advances ONCE:
     * `advanceOrComplete()` moves the index, and the guard re-reads the NEW step's flag.
     */
    /**
     * a finished drag on the step. A leading-edge swipe takes the same guarded advance a tap-anywhere step
     * takes; a trailing-edge one goes back exactly as the back arrow does. Mirrors iOS `swipeEnded`.
     */
    fun swipeEnded(index: Int, dx: Double, dy: Double) {
        val step = flow.steps.getOrNull(index) ?: return
        if (isProcessing || index != currentIndex) return
        val canGoBack = flow.settings.allow_back && navigationHistory.isNotEmpty()
        when (StepPresentation.swipeDecision(dx, dy, step.swipe_advances == true, canGoBack)) {
            "next" -> {
                HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig)
                advanceOrComplete()
            }
            "back" -> stepBack()
        }
    }

    fun tapAnywhereAdvance(index: Int) {
        val step = flow.steps.getOrNull(index) ?: return
        if (!StepAutoAdvance.tapAnywhereAdvances(step) || isProcessing) return
        if (index != currentIndex) return
        HapticEngine.triggerIfEnabled(
            hostView, hapticConfig?.triggers?.on_step_advance, hapticConfig,
        )
        advanceOrComplete()
    }

    // Bind the forward-ref now that
    // `advanceOrComplete` exists. Read by `presentPaywallTriggerNode
    // .routeOutcome` unknown-target fallback above.
    advanceOrCompleteRef = { advanceOrComplete() }

    /*
     * A step that advances by itself.
     *
     * A `LaunchedEffect` keyed on `currentIndex`, which is cancellation for free and the reason
     * this is simpler than iOS's explicit timer: Compose cancels the coroutine when the index
     * changes (a tap, a rule, the host advancing the step) and when the composable leaves (the
     * flow being dismissed), so a stale timer cannot advance a screen nobody is looking at.
     *
     * Placed after the forward-ref binding above because the effect calls `advanceOrComplete`,
     * which is declared just above it.
     *
     * 🔴 The guard after the delay re-reads `currentIndex` and compares the step ID. A rule can
     * route BACK to an earlier step, so an index can repeat; without the identity check a timer
     * armed on the first visit could fire against the second.
     */
    LaunchedEffect(currentIndex) {
        if (currentIndex >= flow.steps.size) return@LaunchedEffect
        val step = flow.steps[currentIndex]
        val millis = StepAutoAdvance.delayMillis(step) ?: return@LaunchedEffect
        kotlinx.coroutines.delay(millis)
        if (currentIndex < flow.steps.size && flow.steps[currentIndex].id == step.id) {
            advanceOrComplete()
        }
    }

    // The answer to [ticket]'s call: applied when the press is still the step's to decide, otherwise dropped.
    fun handleHookResult(answer: StepAdvanceResult, step: OnboardingStep, ticket: AdvanceGate.Ticket, completion: Triple<String, Int, Map<String, Any>?>) {
        val live = advanceGate.isLive(ticket, currentIndex)
        val result = advanceGate.answered(ticket, answer, currentIndex)
        // A dead ticket leaves the spinner to whichever press is in flight on the step now on screen.
        if (live) isProcessing = advanceGate.isWaiting && isProcessing
        if (result == null) return
        pendingStepCompletion = completion
        applyOutcome(
            OnboardingAdvance.apply(
                flow = flow,
                currentIndex = currentIndex,
                responses = responses.toMap(),
                result = result,
                navigationHistory = navigationHistory.toList(),
                step = step,
                pressedButtonId = OnboardingPressedButton.take(),
                authAction = pendingStepCompletion?.third?.get("action") as? String,
            )
        )
    }


    // The five wire strings now live in OnboardingAdvance.kt so they can be asserted without a
    // Compose tree (the shared fixtures pin them). Same values, one owner.
    fun resultName(result: StepAdvanceResult): String = stepAdvanceResultName(result)

    val currentStep = if (currentIndex < flow.steps.size) flow.steps[currentIndex] else null
    // Android's system Back does what the back arrow does wherever the arrow is shown (allow_back, a step to
    // go back to, not hide_back). While a step is processing the arrow is disabled, so Back is swallowed.
    // Elsewhere the activity keeps its dismiss behaviour.
    val systemBackGoesBack = flow.settings.allow_back && navigationHistory.isNotEmpty() && currentStep?.hide_back != true
    val latestStepBack by rememberUpdatedState(newValue = { if (!isProcessing) stepBack() })
    DisposableEffect(systemBackGoesBack) {
        OnboardingSystemBack.stepBack = if (systemBackGoesBack) ({ latestStepBack() }) else null
        onDispose { OnboardingSystemBack.stepBack = null }
    }

    // Adapt status bar icon tint to onboarding background
    // luminance. With edge-to-edge layout, the system status bar paints over
    // our content; without setting `isAppearanceLightStatusBars` based on
    // background luminance, white system icons are invisible on a light
    // onboarding background and vice versa. iOS handles this automatically
    // via `preferredStatusBarStyle` inheritance from the parent VC.
    // The background the step actually DRAWS (its own, else the flow's, which the parser copies onto it), not the phone
    // theme's: a dark flow on a Light phone took dark icons, and a light flow on a Dark phone light ones. Only a step with
    // no colour of its own falls back to the theme. Same rule the step's ink follows (`UnstyledInk`).
    val statusBarBackdrop = currentStep?.let { GoogleMapsAttribution.backdrop(ofStep = it.config, type = it.type) }
        ?: GoogleMapsAttribution.Backdrop.Plain(null)
    val darkIconsOnBars = systemBarsUseDarkIcons(statusBarBackdrop, googleAttributionThemeIsDark())
    // The theme's background, for the top scrim below (a step with no colour of its own).
    val bgColorForStatusBar = MaterialTheme.colorScheme.background
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window
        if (window != null) {
            val controller = androidx.core.view.WindowInsetsControllerCompat(window, view)
            controller.isAppearanceLightStatusBars = darkIconsOnBars
            // Also adapt the bottom nav-bar icon tint.
            // Same edge-to-edge problem as the status bar: without this, the
            // host app's nav-bar tint persists into onboarding and 3-button
            // nav icons are invisible against the onboarding background.
            controller.isAppearanceLightNavigationBars = darkIconsOnBars
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        /*
         * THE FLOW'S OWN CELEBRATION, which the console has offered since it shipped.
         *
         * `settings.particle_effect` was parsed right here in `OnboardingConfig.kt` and read by no
         * composable, and iOS did not parse it at all — so the "Celebration Effect" control in the
         * flow settings panel did nothing on either platform. `ConfettiOverlay` existed the whole
         * time; onboarding was simply never one of its callers.
         *
         * `zIndex` rather than placement order, so this sits over the step content without having
         * to be the Box's last child in a composable this long.
         *
         * A SERIAL, not a Boolean, and `key()` on it: the overlay starts itself when it enters
         * composition, so a second celebration on an already-composed overlay would draw nothing
         * and a per-step effect would fire only once. Mirrors iOS's `flowConfettiSerial`.
         *
         * `on_flow_complete` is deliberately NOT a moment here: the Activity finishes when the flow
         * completes, so celebrating there means holding the completion for the effect's duration —
         * a change to every flow's completion timing, which needs its own proof.
         */
        var confettiSerial by remember { mutableIntStateOf(0) }
        LaunchedEffect(currentIndex) {
            flow.settings.particle_effect?.let { effect ->
                if (OnboardingCelebration.celebratedMoment(effect.trigger, currentIndex) != null) {
                    confettiSerial++
                }
            }
        }
        if (confettiSerial > 0) {
            flow.settings.particle_effect?.let { effect ->
                key(confettiSerial) {
                    Box(modifier = Modifier.fillMaxSize().zIndex(10f)) {
                        ConfettiOverlay(effect = effect)
                    }
                }
            }
        }

        // QA-R1 — full-bleed step background painted UNDER the
        // status/nav bars. Mirrors iOS `OnboardingRenderer.swift:112-116`
        // `.background(stepFullScreenBackground.ignoresSafeArea())`.
        //
        // Old version painted `MaterialTheme.colorScheme.background` AFTER
        // `safeDrawingPadding()`, confining the paint to the safe-area
        // rectangle. On hosts whose Activity theme used `lightColorScheme()`
        // (most apps — the default) the status-bar inset region showed the
        // host's `#FFFBFE` surface tint as a white/pink strip above the
        // step's authored dark gradient. The back-arrow IconButton inside
        // that band rendered `#6B7280` grey on white → "invisible back
        // button" QA report. With the background now full-bleed, the
        // step's gradient extends edge-to-edge and the grey back glyph
        // contrasts against it as it does on iOS.
        // a page-sheet step draws its background on a rounded card over the backdrop instead (`PageSheetLayer`).
        val hostPresentation = StepPresentation.resolve(flow.settings, currentStep)
        val pageSheet = hostPresentation.pageSheet
        if (pageSheet == null) {
            StepFullScreenBackground(currentStep = currentStep)
        } else {
            PageSheetLayer(sheet = pageSheet) { StepFullScreenBackground(currentStep = currentStep) }
        }
        // the header band's strip behind the status bar; the chrome column below continues it.
        hostPresentation.headerBand?.let { band ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.safeDrawing)
                    .background(ai.appdna.sdk.core.StyleEngine.parseColor(band.color)),
            )
        }

        // The top status-bar shade, which iOS does not draw: kept by default as it shipped, off when the flow authors
        // `settings.status_bar_scrim: false` ([StatusBarScrim] holds the rule). Painted OVER the bg, UNDER the safe-area
        // content so chrome and text stay legible.
        val showTopScrim = StatusBarScrim.shows(
            authored = flow.settings.status_bar_scrim,
            background = currentStep?.config?.background,
            isChat = currentStep?.type == OnboardingStep.StepType.INTERACTIVE_CHAT,
            chatBackground = currentStep?.config?.chat_config?.style?.background_color,
            themeBackground = bgColorForStatusBar,
        )
        if (showTopScrim && pageSheet == null && hostPresentation.headerBand == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                        ),
                    ),
            )
        }

        // Safe-area content layer — sits on top of the full-bleed
        // background. `imePadding()` keeps keyboards from cropping inputs;
        // `safeDrawingPadding()` insets for status + nav bars so chrome
        // (progress, back/close, step body) avoids the system gutters
        // while the background underneath stays full-bleed.
        // Measures the usable size, the window class and a vertical hinge, and publishes
        // them to the step layout, which centres a column or splits into two panes from them.
        ai.appdna.sdk.core.SurfaceMeasure(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .safeDrawingPadding()
                // a page-sheet step's chrome and content start on the sheet, below the gap.
                .padding(top = (pageSheet?.topInset ?: 0.0).dp)
        ) { surface ->
        Column(modifier = Modifier.fillMaxSize()) {
            // flows10 — the chrome for this step (`NavChrome`; shared fixture `onboarding_nav_chrome`): where the bar
            // sits (`progress_placement`), the back label / disc, the trailing accessory and the centred logo.
            val navChrome = NavChrome.resolve(flow.settings, currentStep, currentIndex, flow.steps.size)
            // Where the row's ends are: the flow's own rules, so an SDK update never moves a published flow.
            val navRowEnds = PlacementRules.navRowEnds(LocalPlacementRules.current)
            val showsProgressBar = flow.settings.show_progress && currentStep?.hide_progress != true
            // Progress bar (Gap 9: custom progress_color/progress_track_color)
            // hide_progress per-step: hidden on this step but still counts in total
            // The bar's own room at its sides. With authored ends (`progress_inset_left` / `_right`) it is measured from the screen's
            // edges: here above or below the top row, and by the layer over the row when it is drawn in it.
            val barEnds = navChrome.progressEnds
            val barInRow = navChrome.placement == "nav_row"
            val barSides = when {
                barEnds == null -> Modifier.padding(horizontal = ProgressBarInset.horizontal(flow.settings.progress_style, navRowEnds && barInRow).dp)
                barInRow -> Modifier
                else -> Modifier.padding(start = barEnds.left.dp, end = barEnds.right.dp)
            }
            val progressBarContent: @Composable (Modifier) -> Unit = { barModifier ->
                // Restart attempt 2 F2: progress
                // color resolution mirrors iOS OnboardingRenderer.swift:174-186
                // — step.config.progress_color > step.config.element_style?
                // .background?.color > flow.settings.progress_color > default.
                val stepProgressColor = currentStep?.config?.progress_color
                    ?: currentStep?.config?.element_style?.background?.color
                // Default to iOS-canonical
                // indigo `#6366F1` (OnboardingRenderer.swift:186) instead of
                // MaterialTheme.colorScheme.primary which on darkColorScheme()
                // is M3 default purple (`#D0BCFF`) and on lightColorScheme()
                // is `#6750A4`. Same flow with no author override now matches
                // iOS on both light + dark mode.
                // the flow's dark pair in dark appearance, the light colours otherwise.
                val (schemeFill, schemeTrack) = flow.settings.progressColors(isSystemInDarkTheme())
                val progressColor = (stepProgressColor ?: schemeFill)?.let {
                    ai.appdna.sdk.core.StyleEngine.parseColor(it)
                } ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                val progressTrackColor = schemeTrack?.let {
                    ai.appdna.sdk.core.StyleEngine.parseColor(it)
                } ?: Color.Gray.copy(alpha = 0.2f)
                // Dynamic color flash on step-advance: briefly animate the fill to flash_color then back.
                val progressFlashColor = flow.settings.progress_flash_color?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                var prevFlashIndex by remember { mutableStateOf(currentIndex) }
                var progressFlashing by remember { mutableStateOf(false) }
                LaunchedEffect(currentIndex) {
                    if (currentIndex != prevFlashIndex && progressFlashColor != null) {
                        progressFlashing = true
                        kotlinx.coroutines.delay(450)
                        progressFlashing = false
                    }
                    prevFlashIndex = currentIndex
                }
                val flashedProgressColor by animateColorAsState(
                    targetValue = if (progressFlashing && progressFlashColor != null) progressFlashColor else progressColor,
                    animationSpec = tween(durationMillis = 350),
                    label = "progressFlash",
                )
                // Phase B — progress_style branches.
                // Mirrors iOS OnboardingRenderer.swift progress style switch:
                //   "dots" — N circles, filled to currentIndex
                //   "segmented_bar" — N segments, filled to currentIndex
                //   "fraction" — Text "i / N"
                //   "none" — render nothing (still in show_progress branch)
                //   default / "continuous_bar" — LinearProgressIndicator (existing)
                val totalSteps = flow.steps.size.coerceAtLeast(1)
                val current = (currentIndex + 1).coerceIn(1, totalSteps)
                // Animate progress style transitions
                // to mirror iOS .animation(.easeInOut(duration: 0.2-0.3)) on
                // OnboardingRenderer.swift:199, 211, 235. Was snapping per
                // step → visible flicker on each `next`.
                val animatedProgress by animateFloatAsState(
                    // a step's own `progress_override` (0–1) over the step count (`NavChrome.progressFraction`).
                    targetValue = navChrome.progressFraction?.toFloat() ?: progress,
                    animationSpec = tween(durationMillis = 300),
                    label = "progressAnim",
                )
                // Thin sizing (custom height) + multiple colors at once (gradient), flow-level progress.
                val progressHeight = navChrome.progressHeight.dp
                val gradientCols = flow.settings.progress_gradient_colors?.takeIf { it.size >= 2 }
                    ?.map { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                // Optional "Skip" link beside the progress. When set the bar shrinks to make
                // room for the Skip on the trailing side; when null the Box fills the row (no visual change).
                val progressSkipLabel = flow.settings.progress_skip_label
                // In the surface column: on a wide window the bar stops stretching edge to edge.
                Row(modifier = barModifier, verticalAlignment = Alignment.CenterVertically) {
                  Box(Modifier.weight(1f)) {
                when (flow.settings.progress_style?.lowercase()) {
                    "none" -> { /* explicit suppress */ }
                    "dots" -> {
                        Row(
                            // 8→16dp matching
                            // iOS OnboardingRenderer.swift:203 .padding(.horizontal)
                            // (system default 16pt).
                            modifier = Modifier.fillMaxWidth().then(barSides),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        ) {
                            for (i in 1..totalSteps) {
                                val filled = i <= current
                                // Drop dot-size animation added in
                                // iOS OnboardingRenderer.swift:198 uses fixed
                                // .frame(width: 8, height: 8) for every dot — only
                                // fill color animates. Was causing visible "pop"
                                // larger drift from iOS.
                                val animatedColor by animateColorAsState(
                                    targetValue = if (filled) flashedProgressColor else progressTrackColor,
                                    animationSpec = tween(durationMillis = 200),
                                    label = "dotColor",
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(animatedColor),
                                )
                            }
                        }
                    }
                    "segmented_bar" -> {
                        Row(
                            // 8→16dp matching
                            // iOS OnboardingRenderer.swift:215 .padding(.horizontal).
                            modifier = Modifier.fillMaxWidth().then(barSides),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            for (i in 1..totalSteps) {
                                val filled = i <= current
                                val animatedColor by animateColorAsState(
                                    targetValue = if (filled) flashedProgressColor else progressTrackColor,
                                    animationSpec = tween(durationMillis = 200),
                                    label = "segColor",
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(progressHeight)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(animatedColor),
                                )
                            }
                        }
                    }
                    "fraction" -> {
                        // Match iOS OnboardingRenderer.swift:218
                        // `"\(current+1)/\(total)"` (no spaces) at
                        // `.font(.caption.monospacedDigit())` ~12pt monospaced.
                        // Android was rendering `"3 / 10"` at 14sp non-mono so
                        // digits jittered on each tick.
                        Text(
                            text = "$current/$totalSteps",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            // Fraction
                            // digits inherit progressColor matching iOS
                            // OnboardingRenderer.swift:217-221
                            // `Text("\(current+1)/\(total)").foregroundColor(fillColor)`.
                            // Was MaterialTheme.colorScheme.onBackground (near
                            // black/white), now indigo `#6366F1` (or authored
                            // override) just like the dots/segments use.
                            color = progressColor,
                        )
                    }
                    else -> {
                        // Material3 1.2 deprecated the
                        // `progress: Float` overload in favor of the lambda
                        // form. Pre-emptive switch silences runtime warnings
                        // and unblocks the next BOM bump.
                        // Custom continuous bar (honors any height; the Material
                        // LinearProgressIndicator floored ~4dp so flows couldn't go thinner) +
                        // optional multi-color gradient. Extracted so it's snapshot-testable.
                        // Inset 16 each side as iOS and the console draw it (it ran edge to edge).
                        ContinuousProgressBar(
                            modifier = Modifier.then(barSides)
                                .testTag("onboarding.progress_track"),
                            progress = animatedProgress,
                            color = flashedProgressColor,
                            trackColor = progressTrackColor,
                            height = progressHeight,
                            gradientColors = gradientCols,
                            highlight = navChrome.progressHighlight,
                        )
                    }
                }
                  } // end weighted progress Box
                  if (progressSkipLabel != null) {
                      Text(
                          text = progressSkipLabel,
                          modifier = Modifier
                              .padding(start = 12.dp, end = 16.dp)
                              .clickable(enabled = !isProcessing) { skipFromProgress() },
                          color = progressColor,
                          fontSize = 14.sp,
                          fontWeight = FontWeight.Medium,
                      )
                  }
                } // end progress+skip Row
            }
            // the chrome rows sit on the header band when one is authored (the strip behind the status bar is
            // painted in the full-bleed layer above); unset, this column is invisible.
            val chromePresentation = StepPresentation.resolve(flow.settings, currentStep)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // measured, and drawn over the content on a `content_on_nav_row` step.
                    .onSizeChanged { navChromeHeightPx = it.height }
                    .zIndex(if (chromePresentation.contentOnNavRow) 1f else 0f)
                    // a hairline across the full width at the column's foot (under the band's padding), drawn
                    // over it in no height of its own; only where the column has height. iOS / console same.
                    .then(chromePresentation.navDivider?.let { line ->
                        val lineColor = ai.appdna.sdk.core.StyleEngine.parseColor(line.color)
                        Modifier.drawWithContent {
                            drawContent()
                            if (size.height > 0f) {
                                val t = line.thickness.dp.toPx()
                                drawRect(lineColor, topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - t),
                                    size = androidx.compose.ui.geometry.Size(size.width, t))
                            }
                        }
                    } ?: Modifier)
                    .then(chromePresentation.headerBand?.let { Modifier.background(ai.appdna.sdk.core.StyleEngine.parseColor(it.color)).padding(bottom = it.bottomPadding.dp) } ?: Modifier),
            ) {
            if (showsProgressBar && navChrome.placement == "top") {
                progressBarContent(Modifier.surfaceColumnCentred(surface.column))
            }

            // Gate entire nav-bar Row when both back +
            // dismiss are hidden. iOS doesn't render the empty VStack
            // child in that case (OnboardingRenderer.swift:46-49); on
            // Android the IconButton spacers reserve ~48dp regardless,
            // so authored "no-chrome" flows had a phantom band at top.
            // Per-step `hide_back` (authored in the step's layout) suppresses the back affordance on
            // this step — mirrors `hide_progress`. iOS: OnboardingRenderer.swift currentStepHidesBack.
            val navBackVisible = flow.settings.allow_back && navigationHistory.isNotEmpty() &&
                currentStep?.hide_back != true
            val navDismissAllowed = flow.settings.dismiss_allowed ?: true
            // Back-arrow⇄X switch: on the first/no-history step show the dismiss "✕" in the
            // LEADING slot (leading-back pattern) instead of an empty spacer; the trailing X is then hidden.
            val leadingIsClose = !navBackVisible && navDismissAllowed &&
                (flow.settings.back_button_style?.close_on_first == true)
            if (navBackVisible || navDismissAllowed || navChrome.accessory != null || navChrome.logoUrl != null || navChrome.title != null ||
                (navChrome.backOnFirst && currentStep?.hide_back != true) ||
                (showsProgressBar && navChrome.placement == "nav_row")) {
            // Navigation bar
            // "pushed as far as possible into the top-right corner, which makes it hard
            // to tap". 8 is what shipped; an author can now move it in. Shared with iOS.
            val dismissStyle = flow.settings.dismiss_button_style
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val chromeOnDark = flow.steps.getOrNull(currentIndex)?.let { s ->
                UnstyledInk.onDark(GoogleMapsAttribution.backdrop(ofStep = s.config, type = s.type))
            } ?: false
            // A step's own `back_button_style.icon_color` over the flow's (`NavChrome`).
            val backIconColor = navChrome.backIconColor?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                ?: if (chromeOnDark) UnstyledInk.DARK_CHROME else ai.appdna.sdk.core.StyleEngine.parseColor("#6B7280")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = (dismissStyle?.resolvedInset ?: 8.0).dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Gate the back arrow on
                // navigationHistory.isNotEmpty() rather than currentIndex>0.
                // Mirrors iOS OnboardingRenderer.swift:257. After a skipTo
                // jump that clears the history, currentIndex can be >0 with
                // empty history; the old gate showed a back arrow that
                // popped to a step the user never visited.
                // Wire back_button_style
                // (icon_size + icon_color) and dismiss_allowed. iOS reads
                // these from OnboardingRenderer.swift:250-292.
                val bbStyle = flow.settings.back_button_style
                // Default 16sp matches iOS
                // OnboardingRenderer.swift:252 (16pt). Android previously
                // defaulted to 20sp making the back glyph noticeably
                // larger than iOS for the same flow config.
                val backIconSize = (bbStyle?.icon_size?.toFloat() ?: 16f).sp
                // Default to iOS gray (#6B7280) instead
                // of Material onBackground (black in light theme).
                // Mirrors iOS OnboardingRenderer.swift:253.
                // The chrome sits on the current step's background: on a dark, gradient or image step an
                // unstyled back and close are drawn light ([UnstyledInk]).
                // (chromeOnDark / backIconColor are computed above the row: the centred title reads them too.)
                if (flow.settings.allow_back && navigationHistory.isNotEmpty() && currentStep?.hide_back != true) {
                    val backCd = stringResource(R.string.appdna_a11y_onboarding_back)
                    if (navChrome.backLabel != null || navChrome.backDiscColor != null) {
                        // flows10 — a label beside the glyph or a disc behind it does not fit an IconButton's fixed
                        // 40dp face, so the same tap target (48dp minimum) is drawn around the wider face instead.
                        Box(
                            modifier = Modifier
                                .navRowSlot(navRowEnds)
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable(enabled = !isProcessing) { stepBack() }
                                .semantics { contentDescription = backCd },
                            contentAlignment = Alignment.Center,
                        ) {
                            NavBackFace(navChrome, bbStyle?.icon ?: "\u2190", backIconColor, backIconSize)
                        }
                    } else {
                    IconButton(
                        onClick = { stepBack() },
                        enabled = !isProcessing,
                        // Back arrow rendered as Text glyph
                        // (no semantic icon); attach contentDescription so
                        // TalkBack announces purpose.
                        modifier = Modifier.navRowSlot(navRowEnds).semantics { contentDescription = backCd },
                    ) {
                        NavGlyph(bbStyle?.icon ?: "\u2190", backIconColor, backIconSize, navChrome.backStroke, navChrome.backWidth)
                    }
                    }
                } else if (leadingIsClose) {
                    // \u2014 back\u21c4X switch: dismiss glyph in the leading slot on the first step.
                    val leadCloseCd = stringResource(R.string.appdna_a11y_onboarding_close)
                    IconButton(
                        onClick = {
                            HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_button_tap, hapticConfig)
                            // Same race as Back/Skip (see :1381): dismissing during the hook grace-window
                            // must discard a completion waiting on that hook — the in-flight hook can still
                            // resolve into applyOutcome and emit a phantom completion for the dismissed step.
                            pendingStepCompletion = null
                            if (currentIndex < flow.steps.size) {
                                onFlowDismissed(flow.steps[currentIndex].id, currentIndex)
                            }
                        },
                        enabled = !isProcessing,
                        modifier = Modifier.navRowSlot(navRowEnds).semantics { contentDescription = leadCloseCd },
                    ) {
                        // The same affordance in the other corner: the authored dismiss style
                        // when one is set, the back control's look when it is not.
                        DismissGlyph(
                            style = dismissStyle,
                            fallbackSize = backIconSize.value.toDouble(),
                            fallbackColor = backIconColor,
                        )
                    }
                } else if (navChrome.backOnFirst && currentStep?.hide_back != true && currentIndex < flow.steps.size) {
                    // `show_on_first`: the back control on a step with nothing behind it; it leaves the onboarding.
                    val firstBackCd = stringResource(R.string.appdna_a11y_onboarding_back)
                    Box(
                        modifier = Modifier
                            .navRowSlot(navRowEnds)
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(enabled = !isProcessing) {
                                HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_button_tap, hapticConfig)
                                pendingStepCompletion = null
                                onFlowDismissed(flow.steps[currentIndex].id, currentIndex)
                            }
                            .semantics { contentDescription = firstBackCd },
                        contentAlignment = Alignment.Center,
                    ) {
                        NavBackFace(navChrome, bbStyle?.icon ?: "\u2190", backIconColor, backIconSize)
                    }
                } else {
                    // the start keeps its slot without a control; its height keeps the row's.
                    Spacer(Modifier.width(if (navRowEnds) NAV_ROW_SLOT_DP.dp else 48.dp).height(48.dp))
                }

                // flows10 — the bar inside the nav row when `progress_placement: nav_row`; else the gap as before.
                if (showsProgressBar && navChrome.placement == "nav_row") {
                    // Rules 3: the bar brings its own 8 on either side (`ProgressBarInset.IN_NAV_ROW`), as iOS and the console. Before:
                    // 12 more, so the bar never touched the back label or the accessory.
                    Box(Modifier.weight(1f).padding(horizontal = if (navRowEnds) 0.dp else 12.dp)) { if (barEnds == null) progressBarContent(Modifier.fillMaxWidth()) }
                } else if (navChrome.accessory != null) {
                    Spacer(Modifier.weight(1f))
                }

                // flows10 — the trailing accessory (step counter, link, pill, Skip), before the ✕.
                navChrome.accessory?.let { acc ->
                    val accent = flow.settings.progress_color?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                        ?: ai.appdna.sdk.AppDNA.brandAccentColor()
                    // Unstyled accessory text takes the back control's ink, so the two ends of the row match.
                    val plainInk = backIconColor
                    NavAccessoryFace(
                        accessory = acc,
                        plainInk = plainInk,
                        accent = accent,
                        modifier = if (acc.action == "none") Modifier
                            else Modifier.clickable(enabled = !isProcessing) { navAccessoryTapped(acc) },
                    )
                }

                // Gate dismiss X on
                // `flow.settings.dismiss_allowed`. iOS suppresses dismiss
                // when set false (e.g. mandatory onboarding flows).
                // Without one nothing stands in for it under rules 3: the bar or the accessory runs to the row's own end.
                if (!navDismissAllowed || leadingIsClose) {
                    if (!navRowEnds) Spacer(Modifier.size(48.dp))
                } else {
                val dismissCd = stringResource(R.string.appdna_a11y_onboarding_close)
                IconButton(
                    onClick = {
                        // Dismiss reuses on_button_tap haptic.
                        HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_button_tap, hapticConfig)
                        // See leading-close above: clear a hook-pending completion before dismissing.
                        pendingStepCompletion = null
                        if (currentIndex < flow.steps.size) {
                            val step = flow.steps[currentIndex]
                            onFlowDismissed(step.id, currentIndex)
                        }
                    },
                    enabled = !isProcessing,
                    // Close X is a Text glyph with no
                    // semantic label by default.
                    modifier = Modifier.navRowSlot(navRowEnds).semantics { contentDescription = dismissCd },
                ) {
                    DismissGlyph(style = dismissStyle, onDark = chromeOnDark)
                }
                } // end dismissAllowed
            }
            // Authored ends: the bar lies over the row, its ends measured from the screen's edges whatever stands in the row.
            if (showsProgressBar && barInRow && barEnds != null) {
                Box(Modifier.matchParentSize().padding(start = barEnds.left.dp, end = barEnds.right.dp), contentAlignment = Alignment.Center) { progressBarContent(Modifier.fillMaxWidth()) }
            }
            // flows10 — a logo centred in the row, over it (it takes no taps).
            // a centred title takes the logo's place when both are set.
            val navTitle = navChrome.title
            if (navTitle != null) NavTitleText(navTitle, backIconColor)
            else navChrome.logoUrl?.let { NavLogo(it, navChrome.logoHeight) }
            } // end nav row Box
            } // end navBarVisible gate

            if (showsProgressBar && navChrome.placement == "below_nav") {
                progressBarContent(Modifier.surfaceColumnCentred(surface.column))
            }
            } // end header-band chrome column

            // Step content with animated transitions
            if (currentIndex < flow.steps.size) {
                AnimatedContent<Int>(
                    targetState = currentIndex,
                    transitionSpec = {
                        // Match iOS step transition: pure
                        // horizontal slide with `easeInOut(0.25s)` curve.
                        // Previous Compose default added cross-dissolve
                        // (fadeIn/fadeOut) and used a 300ms FastOutSlowIn
                        // tween, both visible side-by-side with iOS.
                        val spec = tween<IntOffset>(durationMillis = 250, easing = FastOutSlowInEasing)
                        slideInHorizontally(animationSpec = spec) { it } togetherWith
                            slideOutHorizontally(animationSpec = spec) { -it }
                    },
                    label = "step_transition",
                    /*
                     * A tap ANYWHERE advances the step.
                     *
                     * 🔴 `pointerInput` with `awaitEachGesture` on the PASS of `Final`, not
                     * `clickable`: a clickable container consumes the tap, so a step with this on
                     * AND a button would stop the button working. Waiting for the FINAL pass means
                     * the children get first refusal — a tap they handled arrives already consumed
                     * and is ignored here, and a tap on empty space reaches this. That is what
                     * "anywhere" has to mean on a step that also has something to tap.
                     *
                     * It calls the same `advanceOrComplete` the CTA does, so the step's rules, its
                     * completion event and the required-field gate behave identically. Mirrors iOS,
                     * which uses `simultaneousGesture` for the same reason.
                     */
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        // `content_on_nav_row`: the content starts at the top of the chrome rows, under them.
                        .then(if (chromePresentation.contentOnNavRow) Modifier.pullUnder(navChromeHeightPx) else Modifier)
                        .pointerInput(currentIndex) {
                            awaitEachGesture {
                                /*
                                 * 🔴 NOT `waitForUpOrCancellation`. It returns NULL for a change
                                 * a child consumed, which is indistinguishable from a cancelled
                                 * gesture — so the `up.isConsumed` test below it was dead code,
                                 * and on a device EVERY tap came back `up=false` whether it
                                 * landed on the heading or on empty space. Measured with a
                                 * diagnostic after two walks had learned nothing:
                                 *
                                 *     [DIAG tap] up=false consumed=null idx=0 flag=true processing=false
                                 *
                                 * Everything else was right. The gesture simply never saw an up.
                                 *
                                 * So the pointer is followed by hand: take the down on the
                                 * INITIAL pass so no child can hide it, then watch the FINAL pass
                                 * until every pointer lifts, remembering whether a child consumed
                                 * anything and whether the finger travelled past touch slop. A tap
                                 * the children did not take, and did not turn into a scroll, is
                                 * what "anywhere" means on a step that also has a button.
                                 */
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                var takenByChild = false
                                // What a SWIPE asks is narrower: did a child take the DRAG itself (a scroll, a carousel)?
                                // Neither the DOWN nor the RELEASE says so: the step view's `detectTapGestures` consumes the
                                // down of every gesture AND the release of any that ends inside it, however far it moved
                                // (it cancels only on a consumed or out-of-bounds move), so a swipe gated on either never
                                // advanced. Only a consumed MOVE is a child's drag.
                                var dragTakenByChild = false
                                // The step the gesture began on: a release a button turned into a click (or a tap-anywhere
                                // advance) has already moved the flow on, and the swipe must not move it a second time.
                                val gestureIndex = currentIndex
                                var travelled = false
                                var lastPosition = down.position
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change != null) {
                                        lastPosition = change.position
                                        if (change.isConsumed) takenByChild = true
                                        if (change.isConsumed && change.pressed && change.previousPressed) dragTakenByChild = true
                                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            travelled = true
                                        }
                                    }
                                    if (event.changes.none { it.pressed }) break
                                }
                                // a drag no child took may be a swipe on a swipe step (`StepPresentation.swipeDecision`).
                                if (!dragTakenByChild && travelled) {
                                    val d = lastPosition - down.position
                                    swipeEnded(gestureIndex, d.x.toDp().value.toDouble(), d.y.toDp().value.toDouble())
                                    return@awaitEachGesture
                                }
                                if (takenByChild || travelled) return@awaitEachGesture
                                tapAnywhereAdvance(currentIndex)
                            }
                        },
                ) { stepIdx ->
                val step = flow.steps[stepIdx]
                val effectiveConfig = configOverrides[step.id]
                    ?.let { step.config.applyingOverride(it) }
                    ?: step.config
                // This composition's OWN presentation (looked up on every recomposition)
                // and the flow-level holder, threaded to the step through a local (see StepHostDataWiring).
                val stepWiring = rememberStepHostDataWiring(
                    hostDataAccess, stepIdx, step.id, elementInteractionCall, hasInteractionHandler,
                )
                // The countdown takes its own row above or below the content, so it never prints over
                // the step's first block or its pinned button. The step's background is painted behind
                // this whole column by the host.
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                AutoAdvanceIndicatorOverlay(step = step, placement = "top")
                Box(Modifier.weight(1f).fillMaxWidth()) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalStepHostDataWiring provides stepWiring,
                    // this step's own presentation, for a floating bottom zone in its three-zone layout.
                    LocalStepPresentation provides StepPresentation.resolve(flow.settings, step),
                ) {
                OnboardingStepView(
                    step = step,
                    effectiveConfig = effectiveConfig,
                    // The step's tap-anywhere advance, handed to the root keyboard-dismiss
                    // handler, which is what actually receives a tap anywhere in the step.
                    onContentTap = { tapAnywhereAdvance(stepIdx) },
                    // The UN-merged override (the host-data pipeline merges it after
                    // resolve) and the pending flag of THIS step's presentation. An outgoing step
                    // mid-transition keeps the pending flag it had (no selection is cleared
                    // while pending — forcing it out of pending would re-resolve it with no hook data
                    // and prune a restored value), and never prunes at all.
                    stepOverride = configOverrides[step.id],
                    hostDataPending = hostDataPresentations.pendingFor(stepIdx, step.id),
                    hostDataIsCurrent = stepIdx == currentIndex,
                    flowId = flow.id,
                    // 🔴 The delegate the RENDERER holds — the same reference `onBeforeStepAdvance`
                    // is called on. The auth gate + permission callbacks downstream must read THIS,
                    // not the global `AppDNA.onboarding.listener`, or a native host that passed its
                    // delegate to `presentOnboarding(...)` gets a veto seam that works and an auth
                    // gate that thinks there is no delegate at all.
                    delegate = delegate ?: SignInTestMode.StandIn.takeIf { signInTestMode },
                    // The interaction seam reaches the step through
                    // LocalStepHostDataWiring above (the coordinator is per presentation).
                    // Pass accumulated responses (immutable
                    // snapshot of the host's SnapshotStateMap) so block-level
                    // `visibility_condition` operators evaluate against real
                    // user answers, not an empty map.
                    accumulatedResponses = responses.toMap(),
                    // The host's `{{hook_data.…}}` payload for this step. `hookData` has
                    // been threaded through OnboardingStepView → BlockBasedStepView →
                    // ThreeZoneBlockLayout → ContentBlockRendererView since an earlier fix, but NO
                    // caller ever supplied it, so it was `null` on every render and every
                    // `hook_data` binding and `{{hook_data.x}}` token resolved to nothing.
                    // The EFFECTIVE map: the base plus the interaction layer. Its
                    // top-level values are never null (a null member is a removal), hence the cast.
                    hookData = effectiveHookDataForView(hostDataAccess, step.id),
                    // When revisiting a step
                    // via back navigation, restore previously-entered field
                    // values. Mirrors iOS OnboardingStepRouter savedResponses
                    // (OnboardingRenderer.swift:1316,1448) which is threaded
                    // into FormStepView/BlockBasedStepView so inputValues
                    // pre-populate from `responses[step.id]`.
                    savedResponses = (responses[step.id] as? Map<*, *>)?.let { raw ->
                        @Suppress("UNCHECKED_CAST")
                        raw as Map<String, Any>
                    },
                    onNext = advance@{ rawData ->
                        // 🔴 AN OUTGOING STEP CANNOT ADVANCE THE FLOW. `AnimatedContent` keeps the previous step
                        // composed while it animates out, so a timer inside it (an `animated_loading` block with
                        // `auto_advance`, which ends on its own clock) can still call `onNext` after the step's
                        // own `auto_advance_seconds` has already moved the flow on — and that second advance ran
                        // against the NEW step and skipped it (a generated loading → result screen was never
                        // shown on Android; iOS showed it). Only the step on screen may advance.
                        if (!StepAdvanceGate.isCurrent(stepIdx, currentIndex)) return@advance
                        // a `sign_in` press. Nothing is stored and no step event fires: the user did not
                        // answer this step. Ask the app, then close the flow, open the named step, or end as a dismiss.
                        if (SignInRequest.isRequest(rawData)) {
                            OnboardingPressedButton.clear()
                            pendingStepCompletion = null
                            if (signInPending || isProcessing) return@advance
                            signInPending = true
                            val index = currentIndex
                            val actionValue = rawData?.get(SignInRequest.TARGET_KEY) as? String
                            val blockId = rawData?.get(SignInRequest.BLOCK_KEY) as? String
                            val host = delegate
                            coroutineScope.launch {
                                val handled = try {
                                    host?.onSignInRequested(flow.id, step.id) ?: false
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    ai.appdna.sdk.Log.warning("[Onboarding] onSignInRequested threw: ${e.message}; treating it as not handled.")
                                    false
                                }
                                if (currentIndex != index || flow.steps.getOrNull(index)?.id != step.id) {
                                    signInPending = false
                                    return@launch
                                }
                                val outcome = SignInRequest.decide(handled, host != null, actionValue, flow, index)
                                // A press that ends the flow keeps the guard up: a tap during the close is not asked again.
                                if (outcome is SignInRequest.Outcome.Step) signInPending = false
                                eventTracker?.track(SignInRequest.EVENT_NAME, mapOf(
                                    "flow_id" to flow.id,
                                    "step_id" to step.id,
                                    "block_id" to (blockId ?: ""),
                                    "outcome" to outcome.name,
                                ) + flow.contentStamp)
                                when (outcome) {
                                    is SignInRequest.Outcome.Step -> applyOutcome(OnboardingAdvance.AdvanceOutcome(
                                        navigation = OnboardingAdvance.Navigation.GoToIndex(outcome.index),
                                        responses = responses.toMap(),
                                        historyPush = listOf(step.id),
                                    ))
                                    else -> {
                                        if (host == null) {
                                            ai.appdna.sdk.Log.warning("[Onboarding] 'sign_in' pressed with no onboarding delegate set; the flow ends as a dismiss. Implement onSignInRequested to open your app's sign-in.")
                                        }
                                        HapticEngine.triggerIfEnabled(hostView, hapticConfig?.triggers?.on_button_tap, hapticConfig)
                                        val exit = onSignInExit
                                        if (exit != null) {
                                            advanceGate.finish()
                                            exit(step.id, index, outcome == SignInRequest.Outcome.Host)
                                        } else {
                                            onFlowDismissed(step.id, index)
                                        }
                                    }
                                }
                            }
                            return@advance
                        }
                        // "Forgot password?" that opens a forgot-password step: go there and do nothing
                        // else. No host call, no event, nothing stored. iOS `handleStepCompleted`.
                        ForgotPasswordStep.targetIndex(rawData, flow, currentIndex)?.let { target ->
                            OnboardingPressedButton.clear()
                            // A press still with the host did not complete this step.
                            pendingStepCompletion = null
                            applyOutcome(OnboardingAdvance.AdvanceOutcome(
                                navigation = OnboardingAdvance.Navigation.GoToIndex(target),
                                responses = responses.toMap(),
                                historyPush = listOf(step.id),
                            ))
                            return@advance
                        }
                        val data = rawData?.let { d ->
                            if (d.containsKey(ForgotPasswordStep.KEY)) {
                                ai.appdna.sdk.Log.warning("[Onboarding] reset_password names step '${d[ForgotPasswordStep.KEY]}', which is not another step of this flow; sending the reset from this step instead.")
                                d - ForgotPasswordStep.KEY
                            } else d
                        }
                        // sign-in test mode (sandbox environment and a test key only): the host is not asked.
                        val testAction = data?.get("action") as? String
                        val testMode = signInTestMode && testAction in SignInTestMode.ACTIONS
                        if (testMode && SignInTestMode.ignores(testAction, data?.get("provider") as? String)) return@advance
                        // A double tap whose first tap is still with the host is not sent again. A test-mode press is
                        // answered here, in place of the host, and takes a ticket like a host press does.
                        val asksFirst = delegate != null || step.hook?.enabled == true || testMode
                        val ticket = if (asksFirst) advanceGate.begin(step.id, stepIdx, data) ?: return@advance else null
                        // 🔴 THE PASSWORD GOES TO THE HOST — AND NOWHERE ELSE.
                        //
                        // Both sinks below used to take the RAW field map, which on a `login` /
                        // `register` / `change_password` step contains the password the user just
                        // typed: (1) `SessionDataStore` persists it to SharedPreferences in plaintext
                        // and exposes it to the `{{…}}` template namespace, and (2) `onStepCompleted`
                        // emits `onboarding_step_completed` with `selection_data` = this map verbatim,
                        // which is uploaded and lands in `raw.sdk_events`. Every login attempt shipped
                        // an end-user's plaintext password into the warehouse.
                        //
                        // The delegate still receives the credentials in full (`stepData` in
                        // `onBeforeStepAdvance`) — that is how the host signs the user in. See
                        // `AuthSecretRedactor`; iOS does the same, at the same two sinks.
                        val safeData = AuthSecretRedactor.redact(data, step)
                        if (safeData != null) {
                            responses[step.id] = safeData
                            // A flag CTA's key is ALSO collected flat under `responses["flags"]`, so a
                            // host routing after `onOnboardingCompleted` reads one bucket instead of
                            // walking every step of the flow. The step's own copy above is untouched —
                            // next-step rules and `{{responses.*}}` still find the flag where they find
                            // every other answer. iOS does the same, at the same point.
                            //
                            // Which keys count as flags comes from the step's own CTA CONFIG, not from
                            // the data map. Reading the map would let a form field named `flags` — or a
                            // field whose id happened to match a flag key — write into the bucket the
                            // host makes routing decisions on. Same structural discipline as
                            // `AuthSecretRedactor` above, and for the same reason.
                            responses.putAll(OnboardingCTAFlag.applyTo(responses, step, safeData))
                        }
                        // Persist responses incrementally so TemplateEngine has fresh data for next step.
                        // Was an unsafe
                        // `as Map<String, Map<String, Any>>` cast that
                        // throws ClassCastException whenever a step writes
                        // a primitive top-level value (very common). Drop
                        // the cast — `setOnboardingResponses` already takes
                        // `Map<String, Any>` (SessionDataStore.kt:70) so
                        // pass-through is type-safe.
                        ai.appdna.sdk.core.SessionDataStore.instance?.setOnboardingResponses(responses.toMap())

                        // 🔴 `onboarding_step_completed` USED TO FIRE HERE — BEFORE THE HOOK DECIDED.
                        //
                        // On a hook step the HOOK decides whether the step completes. A `login` step
                        // whose delegate answers `Block("Wrong password")` does NOT complete — the user
                        // stays exactly where they were. But the event had already gone out. Mistype a
                        // password three times and the funnel records FOUR completions of a step you
                        // never completed; the successful fourth attempt makes five.
                        //
                        // It corrupts the metric the product is sold on — step-completion and funnel
                        // conversion — and it over-counts worst at the credential step, the step users
                        // actually fail at. So the flows that convert worst look healthiest.
                        //
                        // The emit now happens in [applyOutcome], the single place a decision becomes
                        // navigation, and only when the flow ACTUALLY LEAVES the step. iOS does the
                        // same, at the same seam.
                        val completion = Triple(step.id, currentIndex, safeData)
                        if (ticket != null) pendingStepCompletion = completion

                        // sign-in test mode: the host is not asked, and the press counts as a success.
                        if (testMode && ticket != null) {
                            ai.appdna.sdk.Log.warning("[Onboarding] ${SignInTestMode.MESSAGE} ('$testAction'). Nobody was signed in.")
                            handleHookResult(SignInTestMode.answer(step, OnboardingPressedButton.peek(), testAction!!), step, ticket, completion)
                            successMessage = SignInTestMode.MESSAGE
                            showSuccess = true
                            return@advance
                        }

                        // Determine hook type — client delegate takes priority
                        if (delegate != null && ticket != null) {
                            // Client-side hook
                            // Match iOS 300ms grace window
                            // (OnboardingRenderer.swift:483-503). iOS schedules a
                            // DispatchWorkItem to flip isProcessing=true after
                            // 300ms, cancelled if the hook returns first. Without
                            // this, every <50ms hook flashes the dimmer + spinner.
                            loadingText = step.hook?.loading_text ?: "Processing..."
                            val hookFinished = java.util.concurrent.atomic.AtomicBoolean(false)
                            val startTime = System.currentTimeMillis()
                            trackHookEvent("onboarding_hook_started", step, mapOf("hook_type" to "client"))

                            // Grace timer — only show spinner if hook hasn't returned within 300ms.
                            // Capture the timer Job so
                            // the hook completion can cancel it. Without cancellation, a
                            // bursty hook completion right at the 300ms boundary could
                            // race the timer's `if (!hookFinished.get())` check and
                            // leave a stuck spinner. iOS uses
                            // DispatchWorkItem.cancel() at OnboardingRenderer.swift:502.
                            val graceTimerJob = coroutineScope.launch {
                                kotlinx.coroutines.delay(300)
                                if (!hookFinished.get() && advanceGate.isLive(ticket, currentIndex) && advanceGate.isAwaited(ticket)) {
                                    isProcessing = true
                                }
                            }

                            // The host is asked on the NEXT main-loop turn, never inside the tap. The email
                            // provider fires `email_login` and then the legacy `social_login` from ONE click; both
                            // must hold a ticket before either answer is folded in, or a fast host decides the
                            // press alone and the legacy call is sent as a press of its own. A dispatcher that runs
                            // `launch` eagerly (a test's unconfined one) did exactly that; iOS's `Task {}` never does.
                            coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                                // Wrap in
                                // NonCancellable so `onboarding_hook_completed`
                                // still fires (and handleHookResult cleanup
                                // runs) even when host backgrounds/dismisses
                                // the modal mid-await. Without this, scope-
                                // cancellation cancels the suspending delegate
                                // call and the started/completed event pair
                                // breaks. iOS unstructured `Task { … }` at
                                // OnboardingRenderer.swift:489-511 is
                                // independent of view lifetime — same effect.
                                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                    val decision = delegate.onBeforeStepAdvance(
                                        flowId = flow.id,
                                        fromStepId = step.id,
                                        stepIndex = currentIndex,
                                        stepType = step.type.value,
                                        responses = responses.toMap(),
                                        stepData = data
                                    )
                                    // a host that never implemented the hook has not signed anyone in.
                                    val result = AuthAdvanceGuard.resolve(decision, data?.get("action") as? String)
                                    hookFinished.set(true)
                                    graceTimerJob.cancel()
                                    val durationMs = System.currentTimeMillis() - startTime
                                    trackHookEvent(ONBOARDING_HOOK_COMPLETED_EVENT, step, mapOf(
                                        "hook_type" to "client",
                                        "result" to resultName(result),
                                        "duration_ms" to durationMs,
                                    ))
                                    handleHookResult(result, step, ticket, completion)
                                }
                            }
                        } else {
                            val hookConfig = step.hook?.takeIf { it.enabled }
                            if (hookConfig != null && ticket != null) {
                            // Server-side hook (P1)
                            loadingText = hookConfig.loading_text ?: "Processing..."
                            isProcessing = true
                            val startTime = System.currentTimeMillis()
                            trackHookEvent("onboarding_hook_started", step, mapOf(
                                "hook_type" to "server",
                                "webhook_url" to hookConfig.webhook_url,
                            ))

                            // On the main thread, as the client hook above. The gate is main-thread only: with the
                            // scope's own dispatcher an answer could resume on the IO worker that posted it (a test's
                            // unconfined dispatcher did), so the two answers of one email tap were folded in on two
                            // worker threads at once and the press could move the flow two steps.
                            coroutineScope.launch(kotlinx.coroutines.Dispatchers.Main) {
                                // Same
                                // NonCancellable wrap for server hook;
                                // ETL hook-duration percentiles depend on
                                // started/completed event pairing.
                                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                                    val result = executeWebhook(
                                        flow = flow,
                                        step = step,
                                        // the WEBHOOK gets the redacted map: no password / OTP, and no
                                        // email / phone on an auth step. Credentials go to the host's handler only.
                                        data = safeData,
                                        responses = responses.toMap(),
                                        hookConfig = hookConfig,
                                        currentIndex = currentIndex,
                                        attempt = 0,
                                        onRetry = { attemptNum ->
                                            trackHookEvent("onboarding_hook_retry", step, mapOf(
                                                "attempt_number" to attemptNum
                                            ))
                                        },
                                        onError = { errorType, errorMsg ->
                                            trackHookEvent("onboarding_hook_error", step, mapOf(
                                                "hook_type" to "server",
                                                "error_type" to errorType,
                                                "error_message" to errorMsg,
                                            ))
                                        }
                                    )
                                    val durationMs = System.currentTimeMillis() - startTime
                                    trackHookEvent(ONBOARDING_HOOK_COMPLETED_EVENT, step, mapOf(
                                        "hook_type" to "server",
                                        "result" to resultName(result),
                                        "duration_ms" to durationMs,
                                    ))
                                    handleHookResult(result, step, ticket, completion)
                                }
                            }
                            } else {
                                // No hook — nothing can veto, so the step completes on submit.
                                onStepCompleted(step.id, currentIndex, safeData)
                                advanceOrComplete()
                            }
                        }
                    },
                    onSkip = {
                        // Skipping is not completing — discard any completion waiting on a hook.
                        pendingStepCompletion = null
                        onStepSkipped(step.id, currentIndex)
                        advanceOrComplete()
                    },
                    modifier = Modifier.fillMaxSize(),
                    currentStepIndex = currentIndex,
                    totalSteps = flow.steps.size,
                )
                } // LocalStepHostDataWiring
                }
                AutoAdvanceIndicatorOverlay(step = step, placement = "bottom")
                }
                }
            }
        }

        // Error banner
        // Wrap in AnimatedVisibility to mirror iOS
        // OnboardingRenderer.swift:80-83,318-347 transition + the success
        // banner sibling below. Was popping in/out instantly.
        AnimatedVisibility(
            visible = showError && errorMessage != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(top = if (flow.settings.show_progress && currentStep?.hide_progress != true) 56.dp else 52.dp)
                    // Match iOS systemRed
                    // (#FF3B30 light) which is what SwiftUI `Color.red`
                    // resolves to at OnboardingRenderer.swift:337. Was
                    // Compose `Color.Red` (#FF0000 saturated red) which
                    // sits harsher than the iOS counterpart and never
                    // adapts for dark mode.
                    .background(Color(0xFFFF3B30), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = errorMessage ?: "",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .weight(1f)
                        // Assertive a11y
                        // announce when the error banner mounts. iOS auto-
                        // announces SwiftUI Text inserted into the hierarchy.
                        .semantics { liveRegion = LiveRegionMode.Assertive },
                )
                val errorDismissCd = stringResource(R.string.appdna_a11y_onboarding_dismiss_error)
                IconButton(
                    onClick = { showError = false; errorMessage = null },
                    // Error-banner close (Text glyph).
                    modifier = Modifier
                        .size(24.dp)
                        .semantics { contentDescription = errorDismissCd },
                ) {
                    Text("\u2715", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                }
            }
        }

        // \u2014 success banner (port of iOS v1.0.60
        // amendment `OnboardingRenderer.swift:351-388`). Same scaffold slot
        // as the error banner above. Animated entry/exit.
        AnimatedVisibility(
            visible = showSuccess && successMessage != null,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .padding(top = if (flow.settings.show_progress && currentStep?.hide_progress != true) 56.dp else 52.dp)
                    .background(Color(0xFF2E9E51), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = successMessage ?: "",
                    color = Color.White,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .weight(1f)
                        // Polite a11y announce
                        // for success banner mount (lower priority than error).
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                val successDismissCd = stringResource(R.string.appdna_a11y_onboarding_dismiss_success)
                IconButton(
                    onClick = { showSuccess = false; successMessage = null },
                    modifier = Modifier.size(24.dp),
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Filled.Close,
                        // Pull from string resource so RTL
                        // locales / hosts can override the a11y label.
                        contentDescription = successDismissCd,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Loading overlay
        if (isProcessing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    // Consume pointer events so
                    // step CTAs underneath stop receiving taps during async
                    // webhook waits. iOS uses `.ignoresSafeArea()` on a
                    // hit-testable Color (OnboardingRenderer.swift:296-313).
                    // Compose Box.background paints but doesn't consume hits;
                    // users could double-fire `next`/`continue` during the
                    // 300ms-3s loading spinner.
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    // TalkBack announcement
                    // when overlay appears + traversal trap. iOS SwiftUI
                    // ProgressView is auto-announced by VoiceOver and modal
                    // overlays trap a11y focus. Compose needs explicit
                    // liveRegion + isTraversalGroup.
                    .semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = loadingText
                        isTraversalGroup = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.7f))
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            // 32→28dp matches
                            // iOS `ProgressView().scaleEffect(1.2)` ≈ 24pt × 1.2
                            // ≈ 29pt at OnboardingRenderer.swift:302-303.
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            loadingText,
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
        } // QA-R1 — close inner safe-area Box (paired with line ~1186)
    }
}

// MARK: - Server-side webhook execution

@Suppress("UNCHECKED_CAST")
private suspend fun executeWebhook(
    flow: OnboardingFlowConfig,
    step: OnboardingStep,
    data: Map<String, Any>?,
    responses: Map<String, Any>,
    hookConfig: StepHookConfig,
    currentIndex: Int,
    attempt: Int,
    onRetry: (Int) -> Unit,
    onError: (String, String) -> Unit
): StepAdvanceResult = withContext(Dispatchers.IO) {
    try {
        val url = URL(hookConfig.webhook_url)
        val conn = url.openConnection() as? HttpURLConnection
            ?: return@withContext StepAdvanceResult.Block("Webhook URL must use HTTP(S)")
        // Ensure socket + input stream are
        // released on every exit path. Without this, retry_count up to 3 ×
        // every step → keep-alive sockets accumulate until GC. Mirrors the
        // sibling pattern in ChatStepComposable.fireWebhook.
        try {
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.connectTimeout = hookConfig.timeout_ms
            conn.readTimeout = hookConfig.timeout_ms
            conn.doOutput = true

            // Apply custom headers with variable interpolation
            hookConfig.headers?.forEach { (key, value) ->
                conn.setRequestProperty(key, interpolateVariables(value))
            }

            // Build request body
            val body = JSONObject().apply {
                put("flow_id", flow.id)
                put("step_id", step.id)
                put("step_index", currentIndex)
                put("step_type", step.type.value)
                // redacted HERE too, whatever the caller passed: a webhook never receives a password, an
                // OTP, or (on an auth step) an email / phone.
                put("step_data", JSONObject(AuthSecretRedactor.redact(data, step) ?: emptyMap<String, Any>()))
                put("responses", JSONObject(responses))
                put("user_id", AppDNA.getCurrentUserId() ?: "")
                put("app_id", AppDNA.getCurrentAppId() ?: "")
            }

            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }

            val responseCode = conn.responseCode
            if (responseCode in 200..299) {
                val responseBody = conn.inputStream.use { it.bufferedReader().readText() }
                return@withContext parseWebhookResponse(responseBody, hookConfig)
            }

            throw java.io.IOException("HTTP $responseCode")
        } finally {
            runCatching { conn.disconnect() }
        }

    } catch (e: SocketTimeoutException) {
        val maxRetries = minOf(hookConfig.retry_count, 3)
        if (attempt < maxRetries) {
            onRetry(attempt + 1)
            val delay = Math.pow(2.0, attempt.toDouble()).toLong() * 1000
            kotlinx.coroutines.delay(delay)
            return@withContext executeWebhook(
                flow, step, data, responses, hookConfig,
                currentIndex, attempt + 1, onRetry, onError
            )
        }
        onError("timeout", "Request timed out")
        StepAdvanceResult.Block(hookConfig.error_text ?: "Request timed out. Please try again.")

    } catch (e: Exception) {
        val maxRetries = minOf(hookConfig.retry_count, 3)
        if (attempt < maxRetries) {
            onRetry(attempt + 1)
            val delay = Math.pow(2.0, attempt.toDouble()).toLong() * 1000
            kotlinx.coroutines.delay(delay)
            return@withContext executeWebhook(
                flow, step, data, responses, hookConfig,
                currentIndex, attempt + 1, onRetry, onError
            )
        }
        onError("network", e.message ?: "Network error")
        StepAdvanceResult.Block(hookConfig.error_text ?: "Network error. Please check your connection.")
    }
}

@Suppress("UNCHECKED_CAST")
internal fun parseWebhookResponse(responseBody: String, hookConfig: StepHookConfig): StepAdvanceResult {
    return try {
        val json = JSONObject(responseBody)
        val action = json.optString("action", "proceed")
        val message = json.optString("message", null as String?)
        val targetStepId = json.optString("target_step_id", null as String?)

        // Deep-convert nested JSONObject/JSONArray to
        // native Map/List using the same helper R33 added for process-death
        // restore. Was returning raw JSONObject/JSONArray for nested values
        // → host code reading `responses[stepId]["profile"]` via the
        // delegate broke `as? Map` casts; iOS Codable round-trips into
        // native [String: Any] so works.
        @Suppress("UNCHECKED_CAST")
        val responseData: Map<String, Any>? = if (json.has("data") && !json.isNull("data")) {
            fromJsonAny(json.get("data")) as? Map<String, Any>
        } else null

        when (action) {
            "proceed" -> {
                if (responseData != null) StepAdvanceResult.ProceedWithData(responseData)
                else StepAdvanceResult.Proceed
            }
            "proceed_with_data" -> StepAdvanceResult.ProceedWithData(responseData ?: emptyMap())
            "block" -> StepAdvanceResult.Block(message ?: hookConfig.error_text ?: "Request blocked by server.")
            "skip_to" -> {
                if (targetStepId != null) StepAdvanceResult.SkipTo(targetStepId, responseData)
                else StepAdvanceResult.Proceed
            }
            // `"stay"` webhook action surfaces the success
            // banner. Mirrors iOS v1.0.60 `parseWebhookResponse` extension.
            "stay" -> StepAdvanceResult.Stay(message)
            // the server finished the flow; an optional `deep_link` opens after completion.
            "complete" -> json.optString("deep_link", "").trim().takeIf { it.isNotEmpty() }
                ?.let { StepAdvanceResult.CompleteWithDeepLink(it) } ?: StepAdvanceResult.Complete
            else -> StepAdvanceResult.Proceed
        }
    } catch (e: Exception) {
        StepAdvanceResult.Block(hookConfig.error_text ?: "Invalid server response.")
    }
}

private fun interpolateVariables(value: String): String {
    // Delegate to shared TemplateEngine. The hook's headers go to the customer's server, not to this
    // screen, so nothing here can carry the step's Google credit: a Google answer is its typed text,
    // as on every surface other than an onboarding step's own text.
    // Nor a picked option's label: the customer's server keeps the id it can join on.
    val ctx = ai.appdna.sdk.core.TemplateEngine.buildContext(ai.appdna.sdk.core.TemplateSurface.OTHER).copy(selected = emptyMap())
    return ai.appdna.sdk.core.TemplateEngine.interpolate(value, ctx)
}

/**
 * Recursively convert JSONObject/JSONArray trees into
 * native Map/List so downstream code (NextStepRuleEvaluator,
 * AppDNAOnboardingDelegate, host code reading `responses[stepId]`) sees
 * the same shape iOS Codable round-trips into Foundation types. Without
 * this, restored responses for form/multi-select/chat steps surface as
 * raw JSONObject/JSONArray and fail every `as? Map`/`as? List` cast.
 */
internal fun fromJsonAny(value: Any?): Any? = when (value) {
    null, org.json.JSONObject.NULL -> null
    is org.json.JSONObject -> {
        val map = mutableMapOf<String, Any?>()
        value.keys().forEach { k -> map[k] = fromJsonAny(value.opt(k)) }
        map
    }
    is org.json.JSONArray -> {
        (0 until value.length()).map { i -> fromJsonAny(value.opt(i)) }
    }
    else -> value
}

/**
 * QA-R1 — full-bleed background painted behind the system status +
 * navigation bars. Mirrors iOS `OnboardingRenderer.swift:142-164`
 * (`stepFullScreenBackground`) which `.background(...)` modifier is
 * `.ignoresSafeArea()`'d to extend under the safe area.
 *
 * Resolution order matches iOS:
 *   1. step.config.background (BackgroundStyleConfig: color/gradient/image/lottie/rive)
 *   2. step.config.chat_config.style.background_color (chat step convention)
 *   3. interactive_chat fallback: #0F172A (dark navy, iOS canonical)
 *   4. MaterialTheme.colorScheme.background (host-theme-aware fallback)
 *
 * NOTE: the rendering branches mirror the existing background painter in
 * `BlockBasedStepView` (~line 2761) — extracted here so it paints at the
 * Activity root, full-bleed under the status bar. The duplicate painter in
 * BlockBasedStepView remains but is now defensive (no-op since the root
 * already painted) and only fires for legacy non-block steps where the
 * root resolver doesn't catch the authored background.
 */
/**
 * the page-sheet presentation's full-bleed layer: the backdrop colour, an optional narrower card peeking
 * above the sheet, and the step's own background on a card with rounded top corners `topInset` below the status bar
 * (reaching the bottom edge). Same geometry as iOS `PageSheetFrame` and the console's `PageSheetPreviewFrame`.
 */
@Composable
private fun PageSheetLayer(sheet: StepPresentation.Sheet, background: @Composable () -> Unit) {
    val r = sheet.cornerRadius.dp
    Box(Modifier.fillMaxSize().background(ai.appdna.sdk.core.StyleEngine.parseColor(sheet.backdropColor))) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing))
            Box(Modifier.fillMaxSize()) {
                if (sheet.peek) {
                    Box(
                        Modifier
                            .padding(top = maxOf(sheet.topInset - 8.0, 0.0).dp, start = 16.dp, end = 16.dp)
                            .fillMaxWidth()
                            .height(24.dp)
                            .clip(RoundedCornerShape(r))
                            .background(sheet.peekColor?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) } ?: Color.White.copy(alpha = 0.35f)),
                    )
                }
                Box(
                    Modifier
                        .padding(top = sheet.topInset.dp)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = r, topEnd = r)),
                ) { background() }
            }
        }
    }
}

@Composable
private fun StepFullScreenBackground(currentStep: OnboardingStep?) {
    val bg = currentStep?.config?.background
    val chatBg = currentStep?.config?.chat_config?.style?.background_color
    when {
        bg != null -> {
            when (bg.type) {
                // No colour authored: white, as iOS draws it (`StyleEngine.backgroundView`).
                "color" -> (bg.color ?: GoogleMapsAttribution.DEFAULT_COLOR_BACKGROUND).let {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(ai.appdna.sdk.core.StyleEngine.parseColor(it))
                    )
                }
                "gradient" -> ai.appdna.sdk.core.BackgroundGradient.brush(bg.gradient)?.let { Box(Modifier.fillMaxSize().background(it)) }
                "image" -> {
                    // An OPAQUE base under the picture: while it loads (or if it fails) the step is the theme's
                    // background, as iOS's full-screen presentation is, never the host app behind a see-through
                    // window. It also fills the `contain` bars. The picture itself shows nothing until it arrives
                    // (iOS draws `Color.clear` for every phase but success), no grey veil and no spinner.
                    // Pinned to the top (`image_pin_top`), the picture leaves the rest of a tall screen to the background's own colour.
                    val pinTop = bg.image_pin_top == true
                    val base = bg.color?.takeIf { pinTop && it.isNotBlank() }?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
                    Box(Modifier.fillMaxSize().background(base ?: MaterialTheme.colorScheme.background)) {
                        val imageScale = if (pinTop) androidx.compose.ui.layout.ContentScale.FillWidth else when (bg.image_fit?.lowercase()) {
                            "fit", "contain" -> androidx.compose.ui.layout.ContentScale.Fit
                            else -> androidx.compose.ui.layout.ContentScale.Crop
                        }
                        ai.appdna.sdk.core.NetworkImage(
                            url = bg.image_url,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = imageScale,
                            alignment = if (pinTop) Alignment.TopCenter else Alignment.Center,
                            placeholderColor = Color.Transparent,
                            showLoadingIndicator = false,
                        )
                        bg.overlay?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }?.let { overlay ->
                            val op = bg.overlay_opacity ?: run {
                                val l = overlay.lowercase()
                                if (l == "#000000" || l == "#ffffff" || l == "000000" || l == "ffffff") 0.4 else null
                            }
                            val color = ai.appdna.sdk.core.StyleEngine.parseColor(overlay)
                            val tinted = if (op != null) color.copy(alpha = op.toFloat()) else color
                            Box(Modifier.fillMaxSize().background(tinted))
                        }
                        // a gradient scrim over the photo (iOS StyleEngine.backgroundView).
                        ai.appdna.sdk.core.OverlayGradientScrim(bg.overlay_gradient, Modifier.fillMaxSize())
                    }
                }
                else -> {
                    // lottie/rive backgrounds keep painting inside the
                    // step renderer (BlockBasedStepView) for now — they
                    // need lifecycle-bound players that the root layer
                    // can't manage cleanly. Fall through to a neutral
                    // base color so the status bar doesn't show host
                    // theme through transparent.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
            }
        }
        chatBg != null -> Box(
            Modifier
                .fillMaxSize()
                .background(ai.appdna.sdk.core.StyleEngine.parseColor(chatBg))
        )
        currentStep?.type == OnboardingStep.StepType.INTERACTIVE_CHAT -> Box(
            Modifier
                .fillMaxSize()
                .background(ai.appdna.sdk.core.StyleEngine.parseColor(GoogleMapsAttribution.INTERACTIVE_CHAT_BACKGROUND))
        )
        else -> Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
    }
}

@Composable
fun OnboardingStepView(
    step: OnboardingStep,
    effectiveConfig: StepConfig,
    onNext: (Map<String, Any>?) -> Unit,
    onSkip: () -> Unit,
    /**
     * WHAT A TAP ON THIS STEP SHOULD DO, besides dismissing the keyboard.
     *
     * 🔴 The tap-anywhere gesture lived on the AnimatedContent OUTSIDE this view and never fired.
     * Measured, after two device walks that learned nothing and a diagnostic that did:
     *
     *     [DIAG tap] taken=true travelled=false idx=0 flag=true processing=false
     *
     * `taken=true` for a tap on the heading AND for a tap on empty space — because the root-level
     * `detectTapGestures` below, which exists to dismiss the keyboard, CONSUMES every tap in the
     * step before any outer gesture sees it. Exactly the same cause as iOS, where a
     * `.contentShape(Rectangle()).onTapGesture` sat above everything the blocks carry.
     *
     * So the action goes to the handler that already receives the tap, rather than the outer
     * gesture being reshaped for a sixth time.
     */
    onContentTap: () -> Unit = {},
    modifier: Modifier = Modifier,
    flowId: String = "",
    /** The renderer's delegate — see the call site in [OnboardingFlowHost]. */
    delegate: AppDNAOnboardingDelegate? = null,
    currentStepIndex: Int = 0,
    totalSteps: Int = 1,
    /**
     * Previously-entered responses for
     * THIS step, threaded down so back-nav restores text/selection/toggle
     * state. Mirrors iOS OnboardingStepRouter.savedResponses
     * (OnboardingRenderer.swift:1316,1448).
     */
    savedResponses: Map<String, Any>? = null,
    // Accumulated `responses` (across all prior steps)
    // and per-step `hookData` propagated down to the visibility-condition
    // evaluator. iOS plumbs through OnboardingStepView → ThreeZoneStepLayout.
    accumulatedResponses: Map<String, Any> = emptyMap(),
    hookData: Map<String, Any>? = null,
    // Flow-host interaction seam (delegate round-trip + applyInteractionResult),
    // threaded into BlockBasedStepView where the step scope owns advance + inputValues + overrides.
    performInteraction: suspend (String, String, String?, Map<String, Any>) -> AppliedInteraction? = NoElementInteraction,
    /** `configOverrides[step.id]`, UN-merged: the host-data pipeline merges it after resolve. */
    stepOverride: StepConfigOverride? = null,
    /** This presentation's host data is still pending. */
    hostDataPending: Boolean = false,
    /** False for the outgoing step of a transition: it renders, but never prunes. */
    hostDataIsCurrent: Boolean = true,
) {
    // Pre-populate from savedResponses on
    // first composition. `step.id` keying the remember ensures a fresh
    // clear when the user navigates forward to a different step.
    //
    // Both maps are the step's DRAFT, held by the ViewModel when the flow runs in its activity, so
    // what the user typed and has not submitted survives a recreation (rotation, or a restore after
    // process death). A draft brought back that way is already seeded, and is not seeded again.
    val draft = rememberStepDraft(step.id)
    val seedDraft = draft?.seeded != true
    val toggleValues = remember(step.id, draft) {
        (draft?.toggles ?: mutableMapOf()).apply {
            if (seedDraft) savedResponses?.forEach { (k, v) ->
                if (k.startsWith("toggle_") && v is Boolean) put(k.removePrefix("toggle_"), v)
            }
        }
    }
    // SnapshotStateMap (was mutableMapOf) so the step scope's handleInteract can
    // clear()/putAll() host-pushed inputValue patches and have the tree recompose. It's a `val` — never
    // reassign; mutate in place.
    val inputValues = remember(step.id, draft) {
        (draft?.inputs ?: mutableStateMapOf()).apply {
            if (seedDraft) savedResponses?.forEach { (k, v) ->
                if (!k.startsWith("toggle_") && k != "action" && k != "selected" && k != "selection_mode") {
                    put(k, v)
                }
            }
            draft?.seeded = true
        }
    }

    // Per-block field_config overrides pushed by the host delegate (blockId -> key ->
    // value). Snapshot-observable so a merged override recomposes the affected block.
    // Keyed by PRESENTATION: a composition reused for a new presentation (0→1→0 inside
    // the exit tween) starts clean, like a normal revisit. Created here, not in the block view,
    // because the step's Google credit walks them too.
    val presentation = LocalStepHostDataWiring.current?.presentation
    val fieldConfigOverrides = remember(step.id, presentation) { mutableStateMapOf<String, Map<String, Any>>() }
    // Per-block replacement options from a refresh interaction. Same read-time override
    // shape as the config overrides above, and keyed the same way.
    val fieldOptionsOverrides = remember(step.id, presentation) { mutableStateMapOf<String, List<InputOption>>() }

    // Google's attribution, in the step's own container, when its text shows a Google answer's
    // content: decided here, from the step's own source and the answers, before anything renders —
    // so there is no child-to-parent report and no stale first frame. A derived state, so typing into
    // a field recomposes this view only when the answer to "does it credit?" changes.
    // The answers each root reads, read when the credit is decided: the step's live inputs, the
    // session store, and the options picked on earlier steps (`selected`).
    fun creditAnswers() = GoogleCredit.Answers(
        accumulated = accumulatedResponses,
        stepInputs = inputValues,
        sessionStore = ai.appdna.sdk.core.SessionDataStore.instance?.onboardingResponses ?: emptyMap(),
        selected = SelectedOptionStore.snapshot(),
    )
    // Memoised: the derived state below re-runs on every keystroke once a Google answer is held, and
    // building the step's sources is the cost. Keyed by presentation, as the patch maps are.
    val creditMemo = remember(step.id, presentation) { GoogleCreditMemo() }
    // Keyed on the override maps too: they are re-created per presentation (above), and a decision
    // that captured the previous presentation's maps would never see this one's patches.
    val showsGoogleCredit by remember(step, stepOverride, accumulatedResponses, fieldConfigOverrides, fieldOptionsOverrides) {
        derivedStateOf {
            // A pick on an earlier step is a `selected` answer: re-decide when one is recorded.
            SelectedOptionStore.revision.intValue
            creditMemo.shows(step, stepOverride, fieldConfigOverrides, fieldOptionsOverrides, creditAnswers())
        }
    }
    // Keyed on the `selected` store's revision too: a sheet's credit reads the options picked so far —
    // a pick that opens the sheet, or one made inside it — not the ones picked when the step appeared.
    val creditSheetContext = remember(
        step, stepOverride, accumulatedResponses, fieldConfigOverrides, fieldOptionsOverrides, SelectedOptionStore.revision.intValue,
    ) {
        GoogleCreditSheetContext(
            sources = { creditMemo.sources(step, stepOverride, fieldConfigOverrides, fieldOptionsOverrides) },
            answers = creditAnswers(),
            index = { creditMemo.sheetIndex(step, stepOverride, fieldConfigOverrides, fieldOptionsOverrides) },
        )
    }
    // What the host actually draws behind the step (a chat step's own dark fill included).
    val attributionBackdrop = GoogleMapsAttribution.backdrop(ofStep = effectiveConfig, type = step.type)

    // ONE container for both branches, always present, so the credit appearing never changes the
    // content's identity (a field's state would be rebuilt if it did).
    CompositionLocalProvider(
        LocalGoogleAttributionBackdrop provides attributionBackdrop,
        LocalGoogleCreditSheetContext provides creditSheetContext,
        // The step's container credits Google, so its blocks draw a Google answer's content.
        LocalTemplateSurface provides ai.appdna.sdk.core.TemplateSurface.ONBOARDING,
    ) {
        // Legacy step views use the theme's `onBackground` and system controls: they resolve against the step's surface.
        SurfaceTheme(attributionBackdrop) {
        Column(modifier = Modifier.fillMaxSize()) {
            // A legacy step (question, form, welcome, chat) lays out in the centred
            // column; a block step centres or splits itself (ThreeZoneBlockLayout).
            ai.appdna.sdk.core.SurfaceColumnLimit(
                limit = effectiveConfig.content_blocks.isNullOrEmpty(),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                OnboardingStepBody(
                    step = step,
                    effectiveConfig = effectiveConfig,
                    onNext = onNext,
                    onSkip = onSkip,
                    onContentTap = onContentTap,
                    modifier = modifier,
                    flowId = flowId,
                    delegate = delegate,
                    currentStepIndex = currentStepIndex,
                    totalSteps = totalSteps,
                    savedResponses = savedResponses,
                    accumulatedResponses = accumulatedResponses,
                    hookData = hookData,
                    performInteraction = performInteraction,
                    stepOverride = stepOverride,
                    hostDataPending = hostDataPending,
                    hostDataIsCurrent = hostDataIsCurrent,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    fieldConfigOverrides = fieldConfigOverrides,
                    fieldOptionsOverrides = fieldOptionsOverrides,
                )
            }
            if (showsGoogleCredit) {
                GoogleMapsTextAttribution(
                    backdrop = attributionBackdrop,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp, bottom = 8.dp),
                )
            }
        }
        }
    }
}

/** The step's content, block-based or legacy. [OnboardingStepView] owns its state and its container. */
@Composable
private fun OnboardingStepBody(
    step: OnboardingStep,
    effectiveConfig: StepConfig,
    onNext: (Map<String, Any>?) -> Unit,
    onSkip: () -> Unit,
    onContentTap: () -> Unit,
    modifier: Modifier,
    flowId: String,
    delegate: AppDNAOnboardingDelegate?,
    currentStepIndex: Int,
    totalSteps: Int,
    savedResponses: Map<String, Any>?,
    accumulatedResponses: Map<String, Any>,
    hookData: Map<String, Any>?,
    performInteraction: suspend (String, String, String?, Map<String, Any>) -> AppliedInteraction?,
    stepOverride: StepConfigOverride?,
    hostDataPending: Boolean,
    hostDataIsCurrent: Boolean,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: SnapshotStateMap<String, Any>,
    fieldConfigOverrides: SnapshotStateMap<String, Map<String, Any>>,
    fieldOptionsOverrides: SnapshotStateMap<String, List<InputOption>>,
) {
    // Block-based vs legacy rendering
    val blocks = effectiveConfig.content_blocks
    if (!blocks.isNullOrEmpty()) {
        // The step's location fields register here. Every advance below goes through `onNext`, after
        // the step's own required gate, so settling there stores the typed text of a field whose
        // resolve is still in flight before the answers leave the step. The fields' own dispose runs
        // a frame too late for that.
        val locationSettlement = remember(step.id) { LocationAdvanceSettlement() }
        // The step's draft reads these for the saved state (a tap still resolving has stored nothing).
        val stepDraft = LocalStepDrafts.current?.peek(step.id)
        DisposableEffect(stepDraft, locationSettlement) {
            stepDraft?.inputsLocations = locationSettlement
            onDispose { if (stepDraft != null && stepDraft.inputsLocations === locationSettlement) stepDraft.inputsLocations = null }
        }
        CompositionLocalProvider(LocalLocationAdvanceSettlement provides locationSettlement) {
            // Block-based rendering with layout variants
            BlockBasedStepView(
                // Forwarded to the root handler that receives every tap in the step.
                onContentTap = onContentTap,
                effectiveConfig = effectiveConfig,
                blocks = blocks,
                toggleValues = toggleValues,
                inputValues = inputValues,
                onNext = { data -> onNext(locationSettlement.settleInto(data)) },
                // Pass this through UNCONDITIONALLY, as iOS does.
                //
                // This used to read `if (step.config.skip_enabled == true) onSkip else null`, which made a CTA with
                // `action: "skip"` a silent dead button: the dispatch below is `onSkip?.invoke()`, so a null handler
                // does nothing at all. A live customer flow's Location step is exactly that — {"text":"Confirm","action":"skip"}
                // on a step where `skip_enabled` is undefined — and their users could not get past it on Android while
                // iOS advanced fine.
                //
                // `skip_enabled` means "render a Skip affordance", not "is skipping possible". iOS uses it in exactly
                // two places and both are a Button("Skip") — ChatStepView.swift:405 and OnboardingRenderer.swift:1512 —
                // while its CTA path (OnboardingRenderer.swift:1622) is an unconditional `case "skip": onSkip()`.
                // The two affordance call sites below still consult the flag, because that IS what it means.
                onSkip = onSkip,
                modifier = modifier,
                currentStepIndex = currentStepIndex,
                totalSteps = totalSteps,
                // Flow visibility-eval data through.
                responses = accumulatedResponses,
                hookData = hookData,
                // Identity for auth-action analytics emit.
                flowId = flowId,
                stepId = step.id,
                // Pass the flow-host interaction seam down to the step scope.
                performInteraction = performInteraction,
                delegate = delegate,
                step = step,
                stepOverride = stepOverride,
                hostDataPending = hostDataPending,
                hostDataIsCurrent = hostDataIsCurrent,
                fieldConfigOverrides = fieldConfigOverrides,
                fieldOptionsOverrides = fieldOptionsOverrides,
            )
        }
    } else {
        // Legacy rendering
        // Chat step contains a LazyColumn that
        // crashes inside a verticalScroll-wrapping parent
        // ("Vertically scrollable component was measured with an
        // infinity maximum height constraints"). iOS uses a plain
        // VStack at OnboardingRenderer.swift:1466-1490 with no
        // ScrollView, so ChatStepView's own ScrollView lays out
        // fine. On Android, branch the wrapper: chat gets a
        // non-scrolling Column with fillMaxSize so its internal
        // LazyColumn measures correctly. Other step types keep the
        // verticalScroll fallback for long-content overflow.
        if (step.type == OnboardingStep.StepType.INTERACTIVE_CHAT) {
            // Wrap ChatStepComposable
            // in Box(weight=1f) so it gets bounded constraints. Was using
            // bare fillMaxSize() inside an unbounded Column which made the
            // chat composable swallow all available vertical space, leaving
            // the Skip TextButton with 0dp height (invisible/clipped).
            // Match the bare-wrapper pattern at line 1875 used by every
            // other step type.
            Column(
                modifier = modifier
                    .entryAnimation(effectiveConfig.animation?.entry_animation, effectiveConfig.animation?.entry_duration_ms)
                    .fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) {
                    ChatStepComposable(
                        step = step,
                        flowId = flowId,
                        onNext = { data -> onNext(data) },
                        onSkip = { onSkip() },
                        // Pass prior step transcript so back-nav
                        // restores chat bubbles + completion state. iOS does
                        // the same via `savedTranscript: savedResponses` at
                        // OnboardingRenderer.swift:1480.
                        savedTranscript = savedResponses,
                    )
                }
                // Skip button
                if (step.config.skip_enabled == true) {
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                    ) {
                        // Skip 15sp matching iOS .subheadline.
                        Text("Skip", fontSize = 15.sp, color = if (UnstyledInk.onDark()) UnstyledInk.DARK_CHROME else UnstyledInk.LIGHT_CHROME.copy(alpha = 0.5f))
                    }
                }
            }
            return
        }
        // Bare-VStack wrapper matching
        // iOS legacyStepView at OnboardingRenderer.swift:1466-1490: NO outer
        // padding, NO verticalScroll, NO verticalArrangement=Center.
        // Each step composable owns its own padding + scroll + Spacer-based
        // vertical layout (mirroring iOS step views). Was wrapping every
        // step in `Column(.verticalScroll, padding(24), Center)` which:
        //   (a) double-padded each step (24dp wrapper + 24dp inner = 48dp)
        //   (b) made `Spacer.weight(1f)` undefined inside the infinite-tall
        //       scroll, breaking iOS-style vertical centering on tall
        //       screens (Welcome/Form CTA position drifted vs iOS).
        //   (c) forced unwanted scroll on short steps.
        // Each step now controls its own scroll behavior — Form does scroll,
        // Welcome/Question/ValueProp/Custom use Spacer.weight for centering.
        Column(
            modifier = modifier
                .entryAnimation(effectiveConfig.animation?.entry_animation, effectiveConfig.animation?.entry_duration_ms)
                .fillMaxSize(),
            // 8dp gap between step body
            // and Skip mirroring SwiftUI VStack default spacing
            // (OnboardingRenderer.swift:1467 legacyStepView VStack).
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Inner Box weight=1f reserves space for the step body so the
            // skip button can sit at the bottom edge without conflict with
            // the step's Spacer.weight pieces.
            androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f)) {
                when (step.type) {
                    OnboardingStep.StepType.WELCOME -> WelcomeStep(effectiveConfig, onNext)
                    OnboardingStep.StepType.QUESTION -> QuestionStep(effectiveConfig, onNext, savedResponses, stepId = step.id)
                    OnboardingStep.StepType.VALUE_PROP -> ValuePropStep(effectiveConfig, onNext)
                    // `info` + `permission` mirror iOS
                    // OnboardingRenderer.swift:1497 routing through
                    // CustomStepView. Authored content-blocks render via the
                    // block-based path; this handles the no-blocks fallback so
                    // configured title/subtitle/cta still appear.
                    OnboardingStep.StepType.CUSTOM,
                    OnboardingStep.StepType.INFO,
                    OnboardingStep.StepType.PERMISSION -> CustomStep(effectiveConfig, onNext)
                    OnboardingStep.StepType.FORM -> FormStep(effectiveConfig, onNext, savedResponses, stepId = step.id)
                    // INTERACTIVE_CHAT handled via the early return above.
                    OnboardingStep.StepType.INTERACTIVE_CHAT -> Unit
                }
            }

            // Skip button — pinned to bottom outside step body.
            if (step.config.skip_enabled == true) {
                TextButton(
                    onClick = onSkip,
                    // Bottom 8→16dp
                    // matching iOS OnboardingRenderer.swift:1487
                    // .padding(.bottom, 16).
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 16.dp),
                ) {
                    // Skip 15sp matching iOS .subheadline.
                    Text("Skip", fontSize = 15.sp, color = if (UnstyledInk.onDark()) UnstyledInk.DARK_CHROME else UnstyledInk.LIGHT_CHROME.copy(alpha = 0.5f))
                }
            }
        }
    }
}

/**
 * Strict-typed auth/account action emitter for
 * Android. Mirrors iOS `OnboardingRenderer.swift:1559-1583`
 * `emitAuthAction(...)`. Builds a `{action, [recipient?], ...inputValues}`
 * payload and dispatches via `onNext` so the host can route through
 * `onBeforeStepAdvance`. Stays on the step (no auto-advance) — host is
 * expected to return `.Block("Signing in…")` while the side effect runs.
 *
 * Merge order matches iOS: inputValues first so SDK-controlled keys
 * (`action`, `recipient`) always win on a field-id collision. We do not
 * resolve OTP channel here (Android does not yet ship OtpChannelResolver
 * parity). The `actionValue` half of the colon-
 * encoded action surfaces as `recipient` for OTP flows and
 * `action_value` for everything else, leaving channel resolution to the
 * host.
 */
// OB-4 — actions iOS' AuthActionPolicy says
// REQUIRE a host-registered onboarding delegate (`onBeforeStepAdvance`)
// before they can advance. iOS source-of-truth:
// `OnboardingRenderer.swift:1605-1618 AuthActionPolicy.delegateRequiredActions`.
// Without a delegate, sensitive credentials (email/password/OTP) would
// silently flow through `onNext` -> `responses` payload while no host
// authentication side-effect actually runs. iOS logs a warning and
// stays on the step so the user notices auth didn't happen.
// The set moved to AuthActionPolicy.delegateRequiredActions.

/**
 * Pure resolver for the OTP delivery
 * channel used by `request_otp` / `verify_otp` buttons. Mirrors iOS
 * `OtpChannelResolver` at OnboardingRenderer.swift:1625-1674.
 *
 * Resolution order:
 *   1) Explicit `actionValue` from button config — "sms"|"email"|"whatsapp"|"voice"
 *   2) Auto-detect: exactly one phone-typed block → "sms";
 *      exactly one email-typed block → "email"
 *   3) (null, null) — ambiguous. Host must fail explicitly rather than guess.
 *
 * Recipient is taken from `inputValues[block.field_id ?: block.id]` for the
 * matching block.
 */
internal object OtpChannelResolver {
    private val SUPPORTED = setOf("sms", "email", "whatsapp", "voice")

    fun resolve(
        actionValue: String?,
        blocks: List<ContentBlock>,
        inputValues: Map<String, Any>,
    ): Pair<String?, String?> {
        val phoneBlocks = blocks.filter { it.type == "input_phone" }
        val emailBlocks = blocks.filter { it.type == "input_email" }

        val raw = actionValue?.lowercase()
        if (raw != null && raw in SUPPORTED) {
            val recipient = when (raw) {
                "sms", "whatsapp", "voice" ->
                    phoneBlocks.firstOrNull()?.let { inputValues[it.field_id ?: it.id] as? String }
                "email" ->
                    emailBlocks.firstOrNull()?.let { inputValues[it.field_id ?: it.id] as? String }
                else -> null
            }
            return raw to recipient
        }

        if (phoneBlocks.size == 1 && emailBlocks.isEmpty()) {
            val b = phoneBlocks[0]
            return "sms" to (inputValues[b.field_id ?: b.id] as? String)
        }
        if (emailBlocks.size == 1 && phoneBlocks.isEmpty()) {
            val b = emailBlocks[0]
            return "email" to (inputValues[b.field_id ?: b.id] as? String)
        }
        return null to null
    }
}

internal fun emitAuthAction(
    action: String,
    actionValue: String?,
    toggleValues: Map<String, Boolean>,
    inputValues: Map<String, Any>,
    onNext: (Map<String, Any>?) -> Unit,
    // Shows the same pill the required-field validation uses. Without it, an auth action with no host
    // delegate stayed on the step and logged a warning the USER never sees — "Continue with email"
    // was a dead button: tap, nothing, no error, forever. The log line is for the developer; the pill
    // is for the person holding the phone. Both platforms now show it.
    onError: (String) -> Unit = {},
    blocks: List<ContentBlock> = emptyList(),
    /**
     * 🔴 THE DELEGATE THE RENDERER ACTUALLY HOLDS — not `AppDNA.onboarding.listener`.
     *
     * This gate used to read the GLOBAL listener while the renderer's veto seam
     * (`onBeforeStepAdvance`) reads the delegate that was passed to `present`. A native Kotlin host
     * that calls the documented `AppDNA.presentOnboarding(activity, "welcome", myDelegate)` WITHOUT
     * also calling `AppDNA.onboarding.setDelegate(...)` therefore had a working veto seam and a gate
     * that saw NO delegate: every `email_login` / `request_otp` / `social_login` step refused to
     * advance, forever, with a delegate sitting right there.
     */
    delegate: AppDNAOnboardingDelegate? = null,
    /** The step has an enabled webhook (`hook.enabled`): it may answer the email provider ([AuthActionPolicy.webhookMayDrive]). */
    stepHasWebhook: Boolean = false,
) {
    // OB-4 — auth-action delegate gate. If the
    // host has not registered an AppDNAOnboardingDelegate (which is the
    // contract surface for `onBeforeStepAdvance`), refuse to advance
    // for actions in AuthActionPolicy.delegateRequiredActions. Mirrors iOS
    // OnboardingRenderer.swift:1465-1474 (warn + return early). Logging
    // via SDK Log so production builds (BuildConfig.DEBUG=false) don't
    // suppress the message — auth flow misconfiguration is a developer
    // contract issue worth surfacing in release builds too.
    if (delegate == null && action in AuthActionPolicy.delegateRequiredActions &&
        AuthActionPolicy.refusedWithoutDelegate(action, null, stepHasWebhook)) {
        // 🔴 NO `onboarding_step_completed` HERE. The step did NOT complete — it refused to
        // advance. Android used to emit one anyway (with a `blocked_reason: "no_delegate"` property
        // no dbt model has ever heard of), inflating Android step-completion counts and funnel
        // conversion by every misconfigured auth tap. iOS's blocked path emits nothing (its only
        // `onboarding_step_completed` emitter is the real advance, via `onStepCompleted`).
        ai.appdna.sdk.Log.warning(
            "Auth action `$action` was triggered but no AppDNAOnboardingDelegate " +
            "is registered. Register via AppDNA.onboarding.setDelegate(...) and " +
            "implement onBeforeStepAdvance to handle authentication. Step will NOT " +
            "advance to avoid silently leaking credentials into the responses payload."
        )
        onError("Sign-in isn't available right now. Please try again later.")
        return
    }

    val data = mutableMapOf<String, Any>()
    // input values first so SDK-controlled keys overwrite collisions
    data.putAll(inputValues)
    for ((k, v) in toggleValues) {
        data["toggle_$k"] = v
    }
    data["action"] = action
    when (action) {
        "request_otp", "verify_otp" -> {
            // Emit BOTH `channel` (sms|email|whatsapp|voice)
            // AND `recipient` (resolved from inputValues via OtpChannelResolver),
            // matching iOS OnboardingRenderer.swift:1559-1594. Previously Android
            // only emitted `recipient = actionValue` (which is actually the channel
            // string, not a phone/email) and never emitted `channel` at all,
            // breaking every host that branches on the OTP delivery method.
            val (channel, recipient) = OtpChannelResolver.resolve(actionValue, blocks, inputValues)
            if (channel != null) data["channel"] = channel
            if (recipient != null) data["recipient"] = recipient
        }
        else -> {
            if (actionValue != null) data["action_value"] = actionValue
        }
    }
    onNext(data)
}

/**
 * The `social_login` CTA. Extracted from the Compose `when (action)` branch so the delegate gate is
 * reachable — and provable — without a live Activity; it was previously unreachable by any test,
 * which is how it kept BOTH bugs (global-listener gate, fake `onboarding_step_completed`) that
 * [emitAuthAction] had.
 *
 * iOS treats `social_login` as one more entry in `AuthActionPolicy.delegateRequiredActions`
 * (OnboardingRenderer.swift:1697), so the blocked path behaves exactly like every other auth action:
 * log, show the error toast, DO NOT advance, emit nothing.
 */
internal fun emitSocialLoginAction(
    provider: String?,
    inputValues: Map<String, Any>,
    onNext: (Map<String, Any>?) -> Unit,
    onError: (String) -> Unit = {},
    delegate: AppDNAOnboardingDelegate? = null,
    /** The step has an enabled webhook: it may answer the email provider ([AuthActionPolicy.webhookMayDrive]). */
    stepHasWebhook: Boolean = false,
) {
    // The email provider on a step with a webhook is the one no-delegate press the webhook may answer.
    if (delegate == null && !AuthActionPolicy.refusedWithoutDelegate("social_login", provider, stepHasWebhook)) {
        onNext(mutableMapOf<String, Any>().apply { putAll(inputValues); put("provider", provider ?: "unknown"); put("action", "social_login") })
        return
    }
    if (delegate == null) {
        ai.appdna.sdk.Log.warning(
            "social_login button tapped but no AppDNAOnboardingDelegate is " +
            "registered. Register via AppDNA.onboarding.setDelegate(...) and " +
            "implement onBeforeStepAdvance to handle the OAuth flow. Step will " +
            "NOT advance until a delegate is provided."
        )
        onError("Sign-in isn't available right now. Please try again later.")
        return
    }
    // social_login retains its existing data shape
    // (`{provider, action: "social_login"}`) for hosts that switch on
    // `action == "social_login"`. iOS `OnboardingRenderer.swift:1507-1524`.
    // Step inputs FIRST, then the SDK's own keys, so a form field with the id `action` or `provider`
    // can never replace them — a host that switches on `action == "social_login"` must see exactly
    // that (the same order as [emitAuthAction] and [permissionActionPayload]).
    val data = mutableMapOf<String, Any>()
    data.putAll(inputValues)
    data["provider"] = provider ?: "unknown"
    data["action"] = "social_login"
    onNext(data)
}

// OB-8 — three-zone block layout helper.
// Full parity with iOS `ThreeZoneStepLayout.swift`:
//   - Top + center are scrollable together (iOS line 40: `ScrollView`)
//   - Bottom is sticky / keyboard-aware (iOS line 80: `.safeAreaInset(edge: .bottom)`
//     + `.ignoresSafeArea(.keyboard, edges: .bottom)`)
//   - Default unzoned blocks go to TOP, not center (iOS line 118: `default: top.append`)
//   - Tap on empty area dismisses keyboard (iOS line 53: `resignFirstResponder`)
//   - Responsive horizontal padding `max(24dp, screenWidth * 8%)` (iOS line 106)
//   - Zone top paddings: 16dp top + 20dp center (iOS lines 44, 48)
//   - "only-center" path centers a lone center block vertically (iOS lines 30-37)
//
// Without these, the CTA authored at the bottom of a step + footer-pinned
// legal text scrolled inline with the question content, making every step's
// vertical rhythm wrong vs iOS. The keyboard would also push the CTA off
// the screen on Android, while iOS pinned it via safeAreaInset.
/**
 * How much room the scrolling content must leave for the pinned bottom zone.
 *
 * `measured` is 0 on the first composition, before the zone has been laid out. Falling back to the
 * old 80dp there keeps the first frame identical to previous releases; once the real height arrives
 * the reserve becomes exact. Returning 0 with no bottom zone is what lets a short screen still
 * centre its content.
 */
internal fun bottomZoneReserve(hasBottomZone: Boolean, measured: Dp): Dp = when {
    !hasBottomZone -> 0.dp
    measured > 0.dp -> measured
    else -> 80.dp
}

/**
 * `center_zone_fill`: the last child (the centre zone, whose box carries [ZONE_TOP_PAD] above its blocks) is centred in the
 * height the first leaves, its blocks never closer than [spacing] + [ZONE_TOP_PAD] = 32 under the top zone.
 */
internal object CenterZoneFill : Arrangement.Vertical {
    private const val ZONE_TOP_PAD = 20
    override val spacing = 12.dp
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        if (sizes.isEmpty()) return
        val above = if (sizes.size > 1) sizes[0] else 0
        val gap = if (sizes.size > 1) spacing.roundToPx() else 0
        val pad = ZONE_TOP_PAD.dp.roundToPx()
        val blocks = sizes.last() - pad
        outPositions[0] = 0
        outPositions[sizes.size - 1] = above + maxOf(gap, (totalSize - above - blocks) / 2 - pad)
    }
}

@androidx.compose.runtime.Composable
internal fun ThreeZoneBlockLayout(
    blocks: List<ContentBlock>,
    onAction: (String) -> Unit,
    /**
     * What a tap on the step should do besides dismissing the keyboard. The root-level
     * `detectTapGestures` below is what actually RECEIVES every tap in the step — it consumes
     * them, which is why the tap-anywhere gesture outside this layout never fired.
     */
    onContentTap: () -> Unit = {},
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    currentStepIndex: Int,
    totalSteps: Int,
    // `responses` + `hookData` flow into the visibility
    // filter. iOS threads these through ThreeZoneStepLayout
    // (ThreeZoneStepLayout.swift:13-14, 23-26); without them every
    // `visibility_condition` operator (when_equals / when_not_empty /
    // when_gt / when_lt) silently evaluates against an empty map,
    // breaking conditional content rendering on Android.
    responses: Map<String, Any> = emptyMap(),
    hookData: Map<String, Any>? = null,
    /** The presented step's id, so a `visibility_condition` naming a field on THIS step
     *  evaluates against what the control holds right now ([VisibilityScope]). Empty = no merge. */
    stepId: String = "",
    modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier,
    // Interactive-element fire closure + per-block field_config override read-layer,
    // threaded to every zone's ContentBlockRendererView.
    onInteract: (String, String, String?) -> Unit = { _, _, _ -> },
    fieldConfigOverrides: Map<String, Map<String, Any>> = emptyMap(),
    // Per-block replacement options from a refresh interaction, threaded to the renderer.
    fieldOptionsOverrides: Map<String, List<InputOption>> = emptyMap(),
) {
    // Apply `visibility_condition` BEFORE partitioning,
    // mirroring iOS at ThreeZoneStepLayout.swift:23-26. Previously Android
    // partitioned ALL blocks first (visible + hidden) and the inner
    // ContentBlockRendererView filtered per-zone, so the
    // `onlyCenterContent` decision used the unfiltered top count and
    // took the wrong layout branch when a top block was hidden.
    // A block the raw pass hid (`hide_when_empty` at 0 options) takes no zone slot.
    val rawIds = hostDataRawResolvedIds()
    // Rules 4: a row / stack / carousel / multi-buttons group left with no child takes no zone slot.
    val nestedVisibility = NestedVisibility(responses = responses, hookData = hookData, stepId = stepId, stepInputs = inputValues)
    val placementRules = LocalPlacementRules.current
    val visibleBlocks = blocks.filter { block ->
        evaluateVisibilityCondition(
            block.visibility_condition, responses = responses, hookData = hookData,
            stepId = stepId, stepInputs = inputValues,
        ) && !block.isHiddenByHostData(rawIds)
            && !block.isEmptiedContainer(rawIds, placementRules, nestedVisibility)
    }
    // The consent-CTA gate judges the WHOLE layered step (lifted maps included), not
    // just the column this layout draws.
    val stepGateBlocks = LocalStepGateBlocks.current ?: blocks
    /*
     * False only while a map child has a finger down on it; true everywhere else, so a step
     * taller than the viewport still scrolls (removing the scroll wholesale would strand a tall step).
     *
     * Reading `.value` HERE invalidates this composable, so the step's content recomposes when the
     * flag moves. That is affordable because the flag moves exactly TWICE per gesture — once on the
     * press and once on the release — and never per motion event: `mapClaimsTheDrag` writes
     * `changes.none { it.pressed }`, which is the same boolean for every move in between, and
     * Compose does not invalidate on a write that does not change the value.
     */
    val stepScrollClaimable = LocalStepScrollEnabled.current?.value ?: true
    // Drop the `!anyZoned` early
    // return so the unzoned case still runs through the partition + zone
    // render path, getting responsive horizontal padding + scroll wrapper
    // + keyboard-dismiss tap + bottom-zone safeArea inset for free.
    // iOS ThreeZoneStepLayout.swift:109-122 always partitions and routes
    // unzoned blocks to top via `default: top.append`. Was bypassing all
    // those wrappers when no block had an explicit zone.
    // iOS partition (`ThreeZoneStepLayout.swift:113-119`)
    // routes UNKNOWN/empty zones to TOP via `default: top.append(block)`,
    // not center. Earlier Android comment was factually wrong about iOS.
    // Fixing makes the same flow render with the same vertical rhythm
    // on both platforms (was P0: a block authored without an explicit
    // zone landed in different parts of the screen on each native).
    val allTop = mutableListOf<ContentBlock>()
    val allCenter = mutableListOf<ContentBlock>()
    val bottom = mutableListOf<ContentBlock>()
    for (block in visibleBlocks) {
        val effectiveZone = (block.zone ?: block.vertical_align ?: "top").lowercase()
        when (effectiveZone) {
            "center" -> allCenter.add(block)
            "bottom" -> bottom.add(block)
            else -> allTop.add(block)
        }
    }
    /*
     * On a wide window the step's hero (the leading run of visual blocks in the first
     * non-empty zone of top, then centre) moves into a leading pane beside everything else. The rule
     * is shared with iOS and the console (`surface_layout` fixture). The trailing pane below is the
     * same composition in both modes, so a fold or unfold keeps typed text, picks and scroll.
     */
    val partition = ai.appdna.sdk.core.SurfaceLayout.onboardingSplit(
        visibleBlocks.map { it.type to (it.zone ?: it.vertical_align) },
    )
    val heroFromTop = allTop.isNotEmpty()
    val heroBlocks = (if (heroFromTop) allTop else allCenter).take(partition.hero)
    ai.appdna.sdk.core.SurfacePanes(
        splits = partition.splits,
        modifier = modifier,
        lead = {
            OnboardingHeroPane(
                hero = heroBlocks,
                onAction = onAction,
                toggleValues = toggleValues,
                inputValues = inputValues,
                loc = loc,
                responses = responses,
                hookData = hookData,
                currentStepIndex = currentStepIndex,
                totalSteps = totalSteps,
                onInteract = onInteract,
                fieldConfigOverrides = fieldConfigOverrides,
                fieldOptionsOverrides = fieldOptionsOverrides,
                stepGateBlocks = stepGateBlocks,
                stepId = stepId,
            )
        },
    ) { split ->
    val top = if (split && heroFromTop) allTop.drop(partition.hero) else allTop
    val center = if (split && !heroFromTop) allCenter.drop(partition.hero) else allCenter
    // 🔴 The scrolling content reserved a FIXED 80dp for the pinned bottom zone.
    //
    // The bottom zone is an overlay (`align(Alignment.BottomCenter)`), so that number is the only
    // thing keeping content out from underneath it. Two stacked buttons plus a line of legal text —
    // a typical summary or cross-sell screen — are ~110-140dp, so the last lines of content sat
    // BEHIND the buttons and could not be scrolled into view: the scroll range ends where the
    // padding ends, which is why it read as "not scrollable" rather than "clipped".
    //
    // Measuring the zone is the only correct reserve, because its height is authored: one button,
    // three buttons, a button plus legal copy, are all legitimate.
    var measuredBottomHeight by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current

    val onlyCenterContent = top.isEmpty() && center.isNotEmpty()
    // `bottom_zone_floats`: the bottom zone floats over the scrolling content, which runs on under it.
    val stepPresentation = LocalStepPresentation.current
    val bottomFloats = stepPresentation?.bottomZoneFloats == true && bottom.isNotEmpty()
    val bottomFade = if (bottomFloats) stepPresentation?.bottomZoneFade else null

    // iOS uses `max(24, screenWidth * 0.08)` for responsive
    // horizontal margins (`ThreeZoneStepLayout.swift:106`). Mirror the
    // formula in dp so wider screens (foldables, tablets) get proportional
    // breathing room and small phones stay at the 24dp floor.
    // The ONE definition of the step's horizontal inset, shared with the full-bleed modifier that
    // has to cancel it. A constant there and a formula here is how a background "reaching
    // the screen edges" stopped short on iOS.
    // A fraction of the COLUMN (or pane) the content is in, not of the screen.
    val horizontalPadding = BlockFullBleed.stepHorizontalInset(ai.appdna.sdk.core.surfaceColumnWidthDp().toDouble(), LocalStepContentPadding.current).dp

    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current

    // With no pinned zone the scroll runs to the screen's foot; the room under the step (its padding and the gesture bar) goes
    // INSIDE it, so the last block still scrolls clear. 0 with a pinned zone, with the keyboard up, or with anything under the step.
    var underStep by remember { mutableStateOf(0) }
    val foot = stepFootReach(hasBottomZone = bottom.isNotEmpty(), underStep = underStep)

    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { c ->
                val root = c.findRootCoordinates()
                val below = (root.size.height - (root.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero).y + c.size.height)).toInt()
                if (below != underStep) underStep = below
            }
            // Root-level keyboard dismiss to
            // match iOS OnboardingRenderer.swift:123-129. Was scoped to the
            // inner scroll Column only, so taps in the bottom-zone gutter,
            // nav-bar gutter, or progress-bar gutter left the keyboard up
            // and the user got stuck.
            /*
             * `onContentTap` is keyed in alongside `Unit` so the lambda the gesture holds
             * is replaced when the step changes. Keyed on `Unit` alone it would capture the first
             * step's closure for the life of the flow, which is a silent "it worked once".
             */
            .pointerInput(onContentTap) {
                detectTapGestures {
                    keyboardController?.hide()
                    focusManager.clearFocus()
                    onContentTap()
                }
            },
    ) {
        // ── TOP + CENTER (scrollable, keyboard-aware) ─────────────────────
        if (onlyCenterContent) {
            // Only center content — vertically centre it WHEN IT FITS, and scroll from the top
            // when it does not.
            //
            // 🔴 This was `fillMaxSize()` + `Arrangement.Center` with no scroll container.
            // It is correct for the small case the comment named (a loading spinner), but a step
            // whose blocks all sit in the CENTER zone takes this branch too — a cross-sell screen,
            // for instance — and once that content is taller than the viewport, centring pushes its
            // top off-screen with nothing to scroll.
            //
            // `verticalScroll` + `heightIn(min = maxHeight)` is the Compose shape for this: short
            // content still centres exactly as before (the column is stretched to the viewport and
            // Center splits the slack), and tall content grows past it and scrolls from the top.
            // iOS parity: ThreeZoneStepLayout.swift `GeometryReader { ScrollView { … minHeight } }`.
            BoxWithConstraints(modifier = Modifier.reachDown(foot).fillMaxSize()) {
                val viewportHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // `enabled = false` while a map child holds the gesture.
                        .verticalScroll(rememberScrollState(), enabled = stepScrollClaimable)
                        .heightIn(min = viewportHeight)
                        .padding(horizontal = horizontalPadding)
                        .padding(bottom = bottomZoneReserve(bottom.isNotEmpty(), measuredBottomHeight) + foot),
                    verticalArrangement = Arrangement.Center,
                ) {
                ContentBlockRendererView(
                    blocks = center,
                    onAction = onAction,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    loc = loc,
                    responses = responses,
                    hookData = hookData,
                    currentStepIndex = currentStepIndex,
                    totalSteps = totalSteps,
                    onInteract = onInteract,
                    fieldConfigOverrides = fieldConfigOverrides,
                    fieldOptionsOverrides = fieldOptionsOverrides,
                    stepBlocks = stepGateBlocks,
                    stepId = stepId,
                    blockSpacing = LocalZoneBlockSpacing.current,
                )
                }
            }
        } else {
            // Normal: top scrolls with center; tap empty area dismisses
            // keyboard; bottom zone leaves room via padding(bottom = 80dp)
            // (iOS uses safeAreaInset with intrinsic height — 80dp covers
            // the typical CTA + small footer).
            // Outer
            // verticalArrangement = spacedBy(12.dp) matching iOS
            // ThreeZoneStepLayout.swift:41 VStack(spacing: 12). Per-zone
            // top-pads (16dp on top, 20dp on center) reapplied via
            // ContentBlockRendererView's wrapping Box modifier so the
            // iOS-canonical gap top→center = 12 + 20 = 32pt is preserved.
            // Was Spacer(20dp) only = 20dp, drift 12dp.
            /*
             * The scroll state is HOISTED so blocks authored `collapse_on_scroll` can be
             * told how far the step has scrolled. iOS reads the same number off a preference key;
             * here it is the state's own value, converted from pixels to dp because every authored
             * threshold is in points.
             */
            val stepScroll = rememberScrollState()
            val scrolledDp = with(density) { stepScroll.value.toDp().value }
            Column(
                modifier = Modifier
                    .reachDown(foot)
                    .fillMaxSize()
                    // a floating bottom zone: the scroll runs to the foot under the zone and the reserve is
                    // room INSIDE it (the last block still scrolls clear); otherwise the scroll ends above the zone.
                    .then(if (bottomFloats) Modifier else Modifier.padding(bottom = bottomZoneReserve(bottom.isNotEmpty(), measuredBottomHeight)))
                    // `enabled = false` while a map child holds the gesture.
                    .verticalScroll(stepScroll, enabled = stepScrollClaimable)
                    .padding(horizontal = horizontalPadding)
                    .then(if (bottomFloats) Modifier.padding(bottom = bottomZoneReserve(true, measuredBottomHeight)) else Modifier.padding(bottom = foot)),
                // `center_zone_fill`: the column is at least as tall as the space above the bottom zone (the scroll passes its
                // own height down as the minimum), and the arrangement puts the centre zone in the middle of what the top
                // zone leaves. Taller content has no slack, which is the same 12 between the two as unset.
                verticalArrangement = if (stepPresentation?.centerZoneFill == true && center.isNotEmpty()) CenterZoneFill else Arrangement.spacedBy(12.dp),
            ) {
                if (top.isNotEmpty()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.padding(top = 16.dp),
                    ) {
                        ContentBlockRendererView(
                            blocks = top,
                            onAction = onAction,
                            toggleValues = toggleValues,
                            inputValues = inputValues,
                            loc = loc,
                            responses = responses,
                            hookData = hookData,
                            currentStepIndex = currentStepIndex,
                            totalSteps = totalSteps,
                    onInteract = onInteract,
                    fieldConfigOverrides = fieldConfigOverrides,
                    fieldOptionsOverrides = fieldOptionsOverrides,
                    stepBlocks = stepGateBlocks,
                    stepId = stepId,
                    blockSpacing = LocalZoneBlockSpacing.current,
                    scrollOffset = scrolledDp,
                        )
                    }
                }
                if (center.isNotEmpty()) {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.padding(top = 20.dp),
                    ) {
                        ContentBlockRendererView(
                            blocks = center,
                            onAction = onAction,
                            toggleValues = toggleValues,
                            inputValues = inputValues,
                            loc = loc,
                            responses = responses,
                            hookData = hookData,
                            currentStepIndex = currentStepIndex,
                            totalSteps = totalSteps,
                    onInteract = onInteract,
                    fieldConfigOverrides = fieldConfigOverrides,
                    fieldOptionsOverrides = fieldOptionsOverrides,
                    stepBlocks = stepGateBlocks,
                    stepId = stepId,
                    blockSpacing = LocalZoneBlockSpacing.current,
                    scrollOffset = scrolledDp,
                        )
                    }
                }
            }
        }

        // the fade behind a floating bottom zone: clear `height` above the zone's top to the colour at its foot,
        // across the full width, under the zone and taking no taps. iOS / console same.
        if (bottomFade != null) {
            val fadeColor = ai.appdna.sdk.core.StyleEngine.parseColor(bottomFade.color)
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(measuredBottomHeight + bottomFade.height.dp)
                    .background(Brush.verticalGradient(listOf(fadeColor.copy(alpha = 0f), fadeColor)))
                    .testTag(BOTTOM_ZONE_FADE_TAG),
            )
        }
        // ── BOTTOM (sticky, keyboard-aware) ──────────────────────────────
        // iOS pins the CTA via `safeAreaInset(edge: .bottom)`
        // and explicitly calls `ignoresSafeArea(.keyboard, edges: .bottom)`
        // so the IME doesn't push it. Compose's `Modifier.imePadding()`
        // is the standard Android idiom for the same behavior.
        if (bottom.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Report the real height so the scrolling content above reserves exactly
                    // this much and no authored bottom zone can bury the end of the content.
                    .onGloballyPositioned { coords ->
                        val h = with(density) { coords.size.height.toDp() }
                        if (h != measuredBottomHeight) measuredBottomHeight = h
                    }
                    // the zone's top edge (`bottom_zone_edge`): its fill, the line along it and the shade above it.
                    .then(stepPresentation?.bottomZoneEdge?.let { Modifier.bottomZoneEdge(it, split) } ?: Modifier)
                    .padding(horizontal = horizontalPadding)
                    // No extra bottom pad: the CTA sits right above the nav/gesture
                    // safe-area inset (the parent's safeDrawingPadding already insets it), matching
                    // iOS where the CTA sits right above the home indicator. The old 8dp pushed the
                    // button ~8dp higher → a visible dark gap below it vs iOS (user-reported).
                    .imePadding(),
            ) {
                ContentBlockRendererView(
                    blocks = bottom,
                    onAction = onAction,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    loc = loc,
                    responses = responses,
                    hookData = hookData,
                    currentStepIndex = currentStepIndex,
                    totalSteps = totalSteps,
                    onInteract = onInteract,
                    fieldConfigOverrides = fieldConfigOverrides,
                    fieldOptionsOverrides = fieldOptionsOverrides,
                    stepBlocks = stepGateBlocks,
                    stepId = stepId,
                    blockSpacing = LocalZoneBlockSpacing.current,
                )
            }
        }
    }
    }
}


/**
 * The leading pane of a split step: the step's hero (its leading visual blocks),
 * vertically centred in the pane at the pane's own inset. Only composed while the step is split;
 * moving between modes restarts this decorative media at most once, which is the one accepted loss.
 * It scrolls only if the hero is taller than the pane.
 */
@androidx.compose.runtime.Composable
private fun OnboardingHeroPane(
    hero: List<ContentBlock>,
    onAction: (String) -> Unit,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any>,
    loc: ((String, String) -> String)?,
    responses: Map<String, Any>,
    hookData: Map<String, Any>?,
    currentStepIndex: Int,
    totalSteps: Int,
    onInteract: (String, String, String?) -> Unit,
    fieldConfigOverrides: Map<String, Map<String, Any>>,
    fieldOptionsOverrides: Map<String, List<InputOption>>,
    stepGateBlocks: List<ContentBlock>,
    stepId: String,
) {
    val inset = BlockFullBleed.stepHorizontalInset(ai.appdna.sdk.core.surfaceColumnWidthDp().toDouble(), LocalStepContentPadding.current).dp
    BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("appdna_split_lead")) {
        val viewport = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewport)
                .padding(horizontal = inset),
            verticalArrangement = Arrangement.Center,
        ) {
            ContentBlockRendererView(
                blocks = hero,
                onAction = onAction,
                toggleValues = toggleValues,
                inputValues = inputValues,
                loc = loc,
                responses = responses,
                hookData = hookData,
                currentStepIndex = currentStepIndex,
                totalSteps = totalSteps,
                onInteract = onInteract,
                fieldConfigOverrides = fieldConfigOverrides,
                fieldOptionsOverrides = fieldOptionsOverrides,
                stepBlocks = stepGateBlocks,
                stepId = stepId,
                blockSpacing = LocalZoneBlockSpacing.current,
            )
        }
    }
}

// OB-7 — collect every image URL referenced by a
// flow so [ImagePreloader.prefetch] can warm Coil's cache before the first
// paint. Mirrors iOS `OnboardingRenderer.swift:866-916` `collectImageURLs`
// recursive walk over content_blocks, step.config fields, and per-block
// option lists. Returns trimmed, non-empty URLs.
private fun collectFlowImageURLs(flow: OnboardingFlowConfig): List<String> {
    val urls = mutableListOf<String>()
    fun pushIfPresent(s: String?) {
        val t = s?.trim()
        if (!t.isNullOrEmpty()) urls += t
    }
    fun walkBlocks(blocks: List<ContentBlock>?) {
        if (blocks.isNullOrEmpty()) return
        for (b in blocks) {
            pushIfPresent(b.image_url)
            // Also preload `placeholder_image_url`.
            // iOS collectImageURLs walks every block.placeholder_image_url so the
            // first-frame poster paints immediately while Lottie/video stream.
            // Android previously skipped it even though the field IS in the DTO,
            // making lottie blocks flash empty until the network response landed.
            pushIfPresent(b.placeholder_image_url)
            pushIfPresent(b.video_thumbnail_url)
            pushIfPresent(b.lottie_url) // pre-warm Lottie too (Coil renders the JSON URL as a network resource)
            pushIfPresent(b.rive_url)
            // Nested blocks: card.children, row.children, stack.children.
            walkBlocks(b.children)
            // InputOption-shaped images for select/chips/segmented blocks.
            b.field_options?.forEach { opt ->
                pushIfPresent(opt.image_url)
            }
        }
    }
    for (step in flow.steps) {
        pushIfPresent(step.config.image_url)
        pushIfPresent(step.config.background?.image_url)
        walkBlocks(step.config.content_blocks)
    }
    return urls.distinct()
}

// OB-1 — auth-class actions that ALSO require
// required-field validation (you can't login without an email, etc.).
// Mirrors the validation policy iOS' OnboardingRenderer applies inside
// `emitAuthAction` (`OnboardingRenderer.swift:1561-1567`): canAdvance
// runs BEFORE invoking the auth handler.
private val AUTH_ACTIONS_REQUIRING_VALIDATION = setOf(
    "login",
    "register",
    "reset_password",
    "magic_link",
    "verify_email",
    "email_login",
    "request_otp",
    "verify_otp",
    "change_password",
    "set_new_password",
    "update_profile",
    // `social_login` is NOT here: the press goes to the provider's own sign-in, so no required field of the
    // step holds it, credential or not. Like iOS. The step still waits for the host (`AuthAdvanceGuard`).
    // Hotfix-1.0.33 — close parity gap with iOS `emitAuthAction`
    // (OnboardingRenderer.swift:1598-1606) which gates EVERY auth action via
    // canAdvance. Android originally placed the gate at the dispatch switch
    // keyed off membership, but missed these 4. Without them a screen that
    // pairs a required input with `resend_verification` / `enable_biometric`
    // / `logout` / `delete_account` advanced with empty payload on Android
    // while iOS showed the validation pill.
    "resend_verification",
    "enable_biometric",
    "logout",
    "delete_account",
)

// Block-based step view with 5 layout variants
/**
 * Whether the built-in "Skip" affordance renders on a legacy step (a block-based step never draws one:
 * its Skip is a button block).
 *
 * Two independent things used to be conflated: `skip_enabled` (the AUTHOR asked for a Skip
 * link) and the presence of a skip handler (the SDK is ABLE to skip). A later change made the handler
 * unconditional so a CTA with `action: "skip"` would stop being a dead button; anything gating a
 * RENDER on the handler therefore started drawing itself everywhere.
 *
 * Exposed (rather than inlined) so the rule is asserted by a unit test instead of only by a
 * screenshot: the render sites are Composables, and a gate that can only be checked by eye is how
 * this regression shipped.
 */
internal fun shouldRenderSkipAffordance(skipEnabled: Boolean?, hasSkipHandler: Boolean): Boolean =
    skipEnabled == true && hasSkipHandler

@Composable
private fun BlockBasedStepView(
    /** What a tap on the step should do besides dismissing the keyboard; forwarded
     *  to `ThreeZoneBlockLayout`, whose root handler is what actually receives it. */
    onContentTap: () -> Unit = {},
    effectiveConfig: StepConfig,
    blocks: List<ContentBlock>,
    toggleValues: MutableMap<String, Boolean>,
    inputValues: MutableMap<String, Any> = mutableMapOf(),
    onNext: (Map<String, Any>?) -> Unit,
    onSkip: (() -> Unit)?,
    modifier: Modifier = Modifier,
    currentStepIndex: Int = 0,
    totalSteps: Int = 1,
    // Flow `responses` + `hookData` through to the
    // ThreeZoneBlockLayout / ContentBlockRendererView so authored
    // `visibility_condition` operators evaluate against real responses
    // instead of an empty map. Mirrors iOS BlockBasedStepView path
    // (OnboardingRenderer.swift:1452-1460).
    responses: Map<String, Any> = emptyMap(),
    hookData: Map<String, Any>? = null,
    // flowId/stepId so the auth-action no-delegate
    // path can fire `onboarding_step_completed` analytics with the
    // correct identity (matches iOS handleStepCompleted pre-gate emit).
    flowId: String = "",
    stepId: String = "",
    // Flow-host interaction seam. This is the STEP scope: it owns fieldConfigOverrides
    // + handleInteract and routes any host-requested advance through the required-field-gated handleAction.
    performInteraction: suspend (String, String, String?, Map<String, Any>) -> AppliedInteraction? = NoElementInteraction,
    /**
     * The renderer's delegate. Read by the auth-action gate ([emitAuthAction] /
     * [emitSocialLoginAction]) and by the permission callbacks below, all of which used to read the
     * GLOBAL `AppDNA.onboarding.listener` instead — a different reference.
     */
    delegate: AppDNAOnboardingDelegate? = null,
    /**
     * The presented step (its raw blocks drive the host-data pass), the UN-merged
     * `configOverrides[step.id]` (merged by the pipeline AFTER resolve, never before) and the
     * pending flag of this presentation. A step without raw blocks keeps today's view-level pass.
     */
    step: OnboardingStep? = null,
    stepOverride: StepConfigOverride? = null,
    hostDataPending: Boolean = false,
    hostDataIsCurrent: Boolean = true,
    /**
     * Per-block field_config overrides pushed by the host delegate (blockId -> key -> value), and
     * per-block replacement options from a refresh interaction. Owned by [OnboardingStepView], which
     * also walks them for the step's Google credit.
     */
    fieldConfigOverrides: SnapshotStateMap<String, Map<String, Any>>,
    fieldOptionsOverrides: SnapshotStateMap<String, List<InputOption>>,
) {
    val variant = effectiveConfig.layout_variant ?: "no_image"

    // The flow host's holder + THIS composition's presentation (null outside the host).
    val hostDataWiring = LocalStepHostDataWiring.current
    val myPresentation = hostDataWiring?.presentation
    // `fieldConfigOverrides` / `fieldOptionsOverrides` are created by OnboardingStepView, keyed by the
    // same presentation (see there).

    // ONE layered block list for every reader: raw pass → typed decode (per-key
    // revert) → StepConfigOverride merge → interaction layering. Rendering, the required gate, the
    // validation toast and the consent-CTA gate all read `blocks` below. Memoised inside the
    // pipeline, so a recomposition whose inputs did not change re-uses the previous resolve.
    val hostPipeline = remember(step) { step?.takeIf { it.rawContentBlocks != null }?.let { HostDataStepPipeline(it) } }
    @Suppress("UNUSED_VARIABLE")
    val selectedRevision = SelectedOptionStore.revision.intValue // a read subscribes: `selected` root
    // The inputs of one resolve — a function, so an interaction that asks to advance can re-run the
    // pipeline with the overrides it just wrote (handleInteract). The presentation parameters
    // are passed in: this composition's for the frame, `liveParamsState.value` for handleInteract's
    // coroutine, which resumes AFTER the host round-trip and must not read tap-time values.
    val liveParams = HostDataLiveParams(stepOverride, responses, hostDataPending, hostDataIsCurrent)
    val liveParamsState = rememberUpdatedState(liveParams)
    // The effective `hook_data` is read from the flow-level owner at CALL time (base +
    // interaction layer), never from a composition snapshot.
    fun hostDataInputs(p: HostDataLiveParams): HostDataInputs = liveHostDataInputs(
        p.stepOverride, hostDataWiring?.access?.effectiveHookData(stepId) ?: p.stepOverride?.dataContext,
        p.responses, inputValues, p.pending, fieldConfigOverrides, fieldOptionsOverrides,
    )
    val hostResolved: ResolvedHostDataStep? = hostPipeline?.resolve(hostDataInputs(liveParams))
    val layeredBlocks: List<ContentBlock> = hostResolved?.blocks ?: blocks
    @Suppress("NAME_SHADOWING")
    val effectiveConfig: StepConfig = hostResolved?.let { effectiveConfig.copy(localizations = it.localizations) } ?: effectiveConfig
    // After host data settles, a value no longer rendered leaves inputValues + the store. Only
    // the step on screen prunes: an outgoing step mid-transition must not touch the (global)
    // SelectedOptionStore or a restored value.
    LaunchedEffect(hostResolved?.blocks, hostDataIsCurrent) {
        if (hostDataIsCurrent) hostResolved?.let { pruneHostDataSelections(it.blocks, it.rawResolvedIds, inputValues) }
    }

    /**
     * The two map placements that are NOT blocks in the column.
     *
     * A `fullscreen` map is the step's BACKGROUND, and a `top`/`bottom` anchored map is pinned to a
     * step edge with the content flowing past it. Neither can be rendered from inside
     * ThreeZoneBlockLayout, which lays its children out in a scrolling column — so they are lifted
     * out here and the column renders what is left.
     *
     * 🔴 Lifted, not COPIED. The filter below removes them from `blocks`, or a fullscreen map would
     * be drawn twice: once behind the content and once as an 844dp block inside it.
     *
     * Only the FIRST of each is honoured. Two backgrounds is not a thing an author can mean, and
     * silently stacking them is how you get a map nobody can explain.
     */
    val backdropMap = layeredBlocks.firstOrNull { it.type == "map" && it.mapPlacement() == MapPlacement.BACKDROP }
    val topMap = layeredBlocks.firstOrNull { it.type == "map" && it.mapPlacement() == MapPlacement.ANCHOR_TOP }
    val bottomMap = layeredBlocks.firstOrNull { it.type == "map" && it.mapPlacement() == MapPlacement.ANCHOR_BOTTOM }
    // The gate reads the WHOLE layered step, lifted maps included — and every sheet inside the step:
    // a sheet's answers are the step's, so its required consents gate the step's CTA (and the consent-reactive CTA,
    // which reads `LocalStepGateBlocks`).
    val stepSheets = effectiveConfig.sheets
    val gateBlocks = StepSheets.gateBlocks(layeredBlocks, stepSheets)
    @Suppress("NAME_SHADOWING")
    val blocks = layeredBlocks.filterNot { it === backdropMap || it === topMap || it === bottomMap }
    val interactionScope = rememberCoroutineScope()
    // ONE coordinator per presentation: the lock, the loading block, the 8 s refresh
    // deadline, the generation token and the live "still current?" check.
    val coordinator = rememberInteractionCoordinator(stepId, hostDataWiring, interactionScope, performInteraction)

    // In-app validation pill. iOS shows a
    // bottom-aligned styled pill `OnboardingRenderer.swift:1383-1402`
    // instead of system Toast. android.widget.Toast inherits OEM theming
    // and looks foreign vs. the rest of the SDK UI.
    var validationMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(validationMessage) {
        if (validationMessage != null) {
            kotlinx.coroutines.delay(2500)
            validationMessage = null
        }
    }

    // Localization helper for step text
    // Also interpolates {{variables}} after localization
    fun loc(key: String, fallback: String): String {
        // Lookup-only for a step the raw pass resolved: the translations are already
        // resolved, and interpolating again would re-scan host data containing `{{`.
        if (hostResolved != null) {
            return lookupOnlyLoc(key, fallback, effectiveConfig.localizations, effectiveConfig.default_locale)
        }
        val localized = LocalizationEngine.resolve(key, effectiveConfig.localizations, effectiveConfig.default_locale, fallback)
        return localized.interpolated()
    }

    // OB-1 — required-field validation gate.
    // Mirrors iOS `OnboardingRenderer.swift:1465-1487` `canAdvance` walk:
    // enumerate every block where `field_required == true`, check whether
    // `inputValues[field_id ?: id]` is non-empty, return false (with the
    // first failing block's id for highlighting / error copy) if any are
    // empty. iOS shows `showValidationToast`; Android Toast is the
    // equivalent surface. Without this gate, the BlockBasedStepView's
    // "next" branch advanced unconditionally — required fields had a red
    // asterisk in the label but no actual gating.
    // Delegates to the pure, unit-testable RequiredFieldGate. The empty-check walk
    // (including the QA-R19 `List<*>` empty-multi-select branch) moved there verbatim, so behavior is
    // unchanged; extracting it proves an interaction-driven advance can NOT bypass required-field
    // validation without a live host (see ElementInteractionWiringTest).
    // An interaction-requested advance sets [interactionGate] to the step re-resolved with
    // the overrides that interaction just wrote; `gateBlocks` above is this composition's list, which
    // predates them (a host that replaces an empty required Select's options and advances in the same
    // reply would otherwise advance past the now-unanswered field).
    val interactionGate = remember(stepId) { arrayOfNulls<ResolvedHostDataStep>(1) }
    fun canAdvance(): RequiredFieldGate.Result = interactionGate[0]?.let {
        RequiredFieldGate.evaluateDetailed(StepSheets.gateBlocks(it.blocks, stepSheets), inputValues, it.rawResolvedIds)
    } ?: RequiredFieldGate.evaluateDetailed(gateBlocks, inputValues, hostResolved?.rawResolvedIds.orEmpty())

    // the gate a `reset_password` press runs: the step's secret fields are not required to reset one.
    fun canAdvanceIgnoringSecrets(): RequiredFieldGate.Result = interactionGate[0]?.let {
        RequiredFieldGate.evaluateDetailed(
            AuthSecretRedactor.withoutSecretBlocks(StepSheets.gateBlocks(it.blocks, stepSheets)), inputValues, it.rawResolvedIds,
        )
    } ?: RequiredFieldGate.evaluateDetailed(
        AuthSecretRedactor.withoutSecretBlocks(gateBlocks), inputValues, hostResolved?.rawResolvedIds.orEmpty(),
    )

    // the step's sheets: which is open, and the action its Continue refused. The sheets' agreement
    // defaults are seeded into the step's answers as the step appears, as an on-step agreement seeds itself.
    var shownSheet by remember(stepId) { mutableStateOf<StepSheet?>(null) }
    // the flow's content, on every event this step emits.
    val contentStamp = ai.appdna.sdk.core.LocalContentStamp.current
    val stepActionRef = remember(stepId) { arrayOfNulls<(String) -> Unit>(1) }
    val refusedPress = remember(stepId) { arrayOfNulls<String>(1) }
    val sheetController = remember(stepId, stepSheets) {
        StepSheetController(stepSheets.orEmpty(), flowId, stepId, object : StepSheetController.Effects {
            override fun track(name: String, properties: Map<String, Any>) =
                AppDNA.track(name, ai.appdna.sdk.core.ContentStamp.apply(properties, contentStamp))
            override fun present(sheet: StepSheet?) { shownSheet = sheet }
            override fun rerun(action: String) {
                // The re-run is the refused CTA's press, not the sheet button's that triggered it.
                refusedPress[0]?.let { OnboardingPressedButton.record(it, "next") }
                refusedPress[0] = null
                stepActionRef[0]?.invoke(action)
            }
            override fun skip() { onSkip?.invoke() }
        })
    }
    LaunchedEffect(stepId, stepSheets) { StepSheets.seedDefaults(stepSheets, inputValues) }

    // Live validation — the step's live validation of text inputs through the host (`onValidateInput`). One coordinator per
    // presentation; the host is read live, like every other hook on this step.
    val currentDelegate = rememberUpdatedState(delegate)
    val remoteValidation = remember(stepId, myPresentation) {
        RemoteValidationCoordinator.forStep(
            scope = interactionScope,
            delegate = { currentDelegate.value },
            flowId = flowId,
            stepId = stepId,
            isOnline = { ai.appdna.sdk.AppDNA.connectivity?.isConnected ?: true },
            track = { props ->
                ai.appdna.sdk.AppDNA.trackInternal("input_validation_result", ai.appdna.sdk.core.ContentStamp.apply(props, contentStamp))
            },
        )
    }
    // A field that ended offline checks again, once, when the connection returns.
    DisposableEffect(remoteValidation) {
        val monitor = ai.appdna.sdk.AppDNA.connectivity
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val observer: () -> Unit = { main.post { remoteValidation.connectivityRegained() } }
        monitor?.addRegainedObserver(observer)
        onDispose {
            monitor?.removeRegainedObserver(observer)
            remoteValidation.presentationEnded()
        }
    }
    /** The step's fields under live validation, with their current values, in step order. */
    fun remoteValidationEntries(): List<RemoteValidationCoordinator.Entry> =
        (interactionGate[0]?.let { StepSheets.gateBlocks(it.blocks, stepSheets) } ?: gateBlocks).mapNotNull { b ->
            val config = RemoteValidationConfig.of(b, ::loc) ?: return@mapNotNull null
            val id = b.field_id ?: b.id
            RemoteValidationCoordinator.Entry(id, inputValues[id] as? String ?: "", config)
        }

    val activityCtx = androidx.compose.ui.platform.LocalContext.current

    // Runtime permission pipeline plumbing. The ActivityResultLauncher MUST be registered
    // at COMPOSITION (never lazily at button-tap, which throws IllegalStateException when RESUMED).
    // The launcher callback completes the manager's in-flight `request()` deferred, bridging the
    // callback → suspend so the async pipeline can await the OS result. Mirrors the iOS pipeline.
    val permissionManager = remember { PermissionManager(activityCtx) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> permissionManager.completePending(granted) }
    // Wire the launcher bridge (the launcher is stable across recompositions).
    permissionManager.requestLauncher = { perm -> permLauncher.launch(perm) }
    // Device QA (s4.1) — SCHEDULE_EXACT_ALARM has no runtime-permission dialog; it's a Settings
    // screen opened via ACTION_REQUEST_SCHEDULE_EXACT_ALARM. StartActivityForResult fires its callback
    // when the user returns, at which point completePendingExactAlarm() re-reads canScheduleExactAlarms().
    val exactAlarmLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { permissionManager.completePendingExactAlarm() }
    permissionManager.exactAlarmSettingsLauncher = {
        val intent = permissionManager.exactAlarmSettingsIntent()
        // Guard the launch: if the SDK's host app never declared USE_EXACT_ALARM /
        // SCHEDULE_EXACT_ALARM (nor the queries entry), the settings deep-link may
        // fail to resolve and throw ActivityNotFoundException, crashing the host or
        // hanging requestExactAlarm()'s deferred so the step never advances. Mirror
        // the sibling link-open try/catch in ButtonBlock: resolve-check, and on any
        // failure still complete the pending request so the pipeline advances.
        if (intent != null && intent.resolveActivity(activityCtx.packageManager) != null) {
            try {
                exactAlarmLauncher.launch(intent)
            } catch (e: Exception) {
                permissionManager.completePendingExactAlarm()
            }
        } else {
            permissionManager.completePendingExactAlarm()
        }
    }
    // Opt-in "Open Settings" affordance for a permanently-denied permission.
    var permSettingsFallback by remember(stepId) { mutableStateOf<PermissionSettingsFallback?>(null) }

    // Analytics props attached to every `permission_*` literal (parity with iOS permissionProps).
    fun permissionProps(type: String): Map<String, Any> =
        mapOf("permission_type" to type, "flow_id" to flowId, "step_id" to stepId) + contentStamp

    // Store the resolved value under `permission_{type}` (routable by next_step_rules) and fire the
    // observe-only delegate callback. Does NOT advance — callers advance explicitly.
    fun storePermissionResult(type: String, granted: Boolean) {
        inputValues["permission_" + type] = if (granted) "granted" else "denied"
        delegate?.onPermissionResult(
            flowId = flowId, stepId = stepId, permissionType = type, granted = granted,
        )
    }

    // Advance via the same collect-and-onNext path the primary CTA uses so the freshly stored
    // `permission_{type}` value rides along in the step response. Mirrors iOS advancePermissionStep.
    //
    // The payload now also carries the `onAction` pair (`action` = "permission",
    // `action_value` = the resolved type) via [permissionActionPayload], so a host reading
    // `onBeforeStepAdvance`'s stepData can see WHICH permission this advance came from. Before, a
    // permission step advanced with an anonymous bag of inputs and the host had to guess.
    fun advancePermissionStep(type: String) {
        val merged = permissionActionPayload(type, toggleValues, inputValues).toMutableMap()
        onNext(if (merged.isEmpty()) null else merged)
    }

    // Present the opt-in "Open Settings" affordance (advance handled on the user's choice), or advance.
    fun maybeShowSettingsFallbackOrAdvance(type: String) {
        val showFallback = (effectiveConfig.show_settings_fallback_on_denied
            ?: (effectiveConfig.layout?.get("show_settings_fallback_on_denied") as? Boolean)) == true
        val label = effectiveConfig.settings_fallback_label
            ?: (effectiveConfig.layout?.get("settings_fallback_label") as? String) ?: "Open Settings"
        if (showFallback) {
            permSettingsFallback = PermissionSettingsFallback(type = type, label = label)
        } else {
            advancePermissionStep(type)
        }
    }

    // The full async permission pipeline for a `permission` CTA: runs the optional host
    // pre-hook, status check, native OS request, analytics + delegate callbacks, stores the result,
    // and advances. Never crashes on an undeclared manifest permission (status returns UNAVAILABLE →
    // emit + advance without launching). Mirrors iOS OnboardingRenderer.runPermissionPipeline.
    //
    // [type] is now resolved by the pure [resolvePermissionType] seam at the call site
    // (config → layout → the button's own `action_value`) instead of being re-read from `layout`
    // inside this closure, so the type + prompt/fallback decision is assertable without Compose.
    fun runPermissionPipeline(type: String) {
        interactionScope.launch {
            // 1. Optional host pre-hook — host may resolve without prompting.
            val handling = delegate?.onPermissionRequest(type)
            if (handling is PermissionHandling.HandledByHost) {
                val granted = handling.granted
                if (granted) {
                    AppDNA.track("permission_granted", permissionProps(type))
                } else {
                    AppDNA.track("permission_denied", permissionProps(type))
                }
                storePermissionResult(type, granted)
                advancePermissionStep(type)
                return@launch
            }

            // 2. Status check → route.
            when (permissionManager.status(type)) {
                PermissionStatus.GRANTED -> {
                    AppDNA.track("permission_already_granted", permissionProps(type))
                    storePermissionResult(type, true)
                    advancePermissionStep(type)
                }
                PermissionStatus.DENIED -> {
                    AppDNA.track("permission_denied", permissionProps(type))
                    storePermissionResult(type, false)
                    maybeShowSettingsFallbackOrAdvance(type)
                }
                PermissionStatus.UNAVAILABLE -> {
                    AppDNA.track("permission_unavailable", permissionProps(type))
                    ai.appdna.sdk.Log.warning(
                        "[Permission] '$type' unavailable (not declared in host manifest or " +
                        "unsupported type) — advancing without prompting.",
                    )
                    advancePermissionStep(type)
                }
                PermissionStatus.UNDETERMINED -> {
                    // 3. Request the OS prompt (async via the composition-registered launcher).
                    AppDNA.track("permission_prompted", permissionProps(type))
                    val granted = permissionManager.request(type)
                    if (granted) {
                        AppDNA.track("permission_granted", permissionProps(type))
                        storePermissionResult(type, true)
                        advancePermissionStep(type)
                    } else {
                        AppDNA.track("permission_denied", permissionProps(type))
                        storePermissionResult(type, false)
                        // Sticky-denied detection is post-request only (never-asked vs permanently-denied
                        // are indistinguishable from checkSelfPermission alone).
                        val blocked = PermissionManager.isBlockedAfterDenial(
                            granted = false,
                            shouldShowRationale = permissionManager.shouldShowRationale(type),
                        )
                        if (blocked) maybeShowSettingsFallbackOrAdvance(type) else advancePermissionStep(type)
                    }
                }
            }
        }
    }

    fun handleAction(action: String, remoteChecked: Boolean = false) {
        // Strict-typed auth/account action cases mirror iOS
        // `OnboardingRenderer.swift:1531-1545`. Action strings travel as either
        // a bare token ("login", "logout", ...) OR as a colon-encoded pair
        // ("social_login:google", "request_otp:sms", "email_login:email") so
        // the existing `(String) -> Unit` callback shape stays intact across
        // ContentBlockRenderer call sites. The recipient/value half — when
        // present — is forwarded to the host via `data["action_value"]` so
        // `onBeforeStepAdvance` can branch on it.
        // The split lives in `OnboardingActionPair` so a JVM test can call the REAL decode — inside
        // this `@Composable`-scoped method nothing could reach it, which is why the existing
        // passthrough test mirrors the dispatch table instead of driving it.
        val (rawAction, actionValue) = OnboardingActionPair.decode(action)

        // a sheet inside the step: `open_sheet` opens one (no gate, no advance); `close_sheet` closes it.
        if (rawAction == StepSheets.OPEN_ACTION) { sheetController.open(actionValue, "button"); return }
        if (rawAction == StepSheets.CLOSE_ACTION) { sheetController.onSheetAction(rawAction, actionValue); return }
        // "I already have an account". Handed up at once, ungated, nothing collected: the flow host asks the
        // app (`onSignInRequested`) and closes the flow, opens the named in-flow sign-in step, or ends as a dismiss.
        if (rawAction == SignInRequest.ACTION_NAME) {
            onNext(SignInRequest.submission(actionValue, OnboardingPressedButton.peek()))
            return
        }

        // A permission step whose CTA is authored as plain `action:"next"` runs the
        // permission pipeline (prompt) BEFORE the required-field validation gate below, matching
        // iOS (OnboardingRenderer.swift `case "next"` short-circuits before `guard canAdvance`).
        // Permission steps skip required-field validation by design (the pipeline owns advance).
        // The decision is the pure `permissionTypeForNext` seam, which the shared fixtures drive.
        // A plain `next` diverts into the pipeline only when the step declares a supported
        // permission AND offers no explicit `permission` CTA of its own. When it does offer one,
        // `next` is the step's decline ("Maybe later") and advances without prompting.
        if (rawAction == "next") {
            val nextPermissionType = permissionTypeForNext(
                configType = effectiveConfig.permission_type,
                layoutType = effectiveConfig.layout?.get("permission_type") as? String,
                blocks = effectiveConfig.content_blocks,
            )
            if (nextPermissionType != null) {
                runPermissionPipeline(nextPermissionType)
                return
            }
        }

        // OB-1 — actions that finalize/submit the step must pass validation.
        // Auth-class actions (login, register, request_otp, email_login, ...)
        // also gate on required fields because the host can't authenticate
        // with empty credentials.
        // `flag` advances the step, so it gates on required fields exactly like `next`. Leaving it
        // out would let a CTA skip an unanswered required field purely because it also set a flag.
        // "Forgot password?" that opens a forgot-password step: handed up at once, ungated (the flow host
        // checks the step exists, else treats it as an in-place reset). iOS `emitAuthAction`.
        if (rawAction == "reset_password") {
            ForgotPasswordStep.target(actionValue)?.let { target ->
                onNext(mapOf("action" to rawAction, ForgotPasswordStep.KEY to target))
                return
            }
        }
        val requiresValidation = rawAction == "next" ||
            rawAction == OnboardingCTAFlag.ACTION_NAME ||
            rawAction == PendingCompletionRoute.ACTION_NAME ||
            // The email provider is not a redirect: it sends the typed values, so its legacy `social_login:email` is
            // held exactly as the `email_login` of the same press is.
            (rawAction == "social_login" && actionValue == "email") ||
            rawAction in AUTH_ACTIONS_REQUIRING_VALIDATION
        if (requiresValidation) {
            val gate = if (rawAction == "reset_password") canAdvanceIgnoringSecrets() else canAdvance()
            if (!gate.canAdvance) {
                // The press did not advance, so a later advance must not route on it.
                val refused = OnboardingPressedButton.peek()
                OnboardingPressedButton.clear()
                // when what is missing is in a sheet that opens on the gate, Continue opens that sheet
                // instead of the toast, and the sheet's `next` re-runs this action.
                if (gate.toastKind != "loading") {
                    val ownBlocks = interactionGate[0]?.blocks ?: layeredBlocks
                    val rawIds = interactionGate[0]?.rawResolvedIds ?: hostResolved?.rawResolvedIds.orEmpty()
                    val outcome = sheetController.onGateRefused(action, ownBlocks) {
                        RequiredFieldGate.evaluateDetailed(it, inputValues, rawIds).canAdvance
                    }
                    if (outcome == StepSheetGateOutcome.OPENED_SHEET) { refusedPress[0] = refused; return }
                }
                // Match iOS toast copy at
                // OnboardingRenderer.swift:1393 `"Please fill in <field>"`.
                // Was Android-bespoke `"<field> is required"` — analytics
                // filtering on the toast text would split between platforms.
                // While host data is pending the field is not the user's fault.
                val msg = if (gate.toastKind == "loading") "Loading…"
                    else "Please fill in ${gate.fieldLabel ?: "required fields"}"
                // Surface as in-app pill instead of system
                // Toast (iOS OnboardingRenderer.swift:1383-1402).
                validationMessage = msg
                return
            }
            // Live validation — then live validation: an invalid value blocks with its message; a tap
            // while a check runs waits for the answer (then this action runs again, required gate included); no
            // answer continues unless the field blocks. A sign-up action cannot send a value the host refused.
            if (!remoteChecked && remoteValidationEntries().isNotEmpty()) {
                remoteValidation.tap({ remoteValidationEntries() }) { decision ->
                    if (decision is RemoteValidationCoordinator.Decision.Block) {
                        OnboardingPressedButton.clear()
                        validationMessage = decision.message
                    } else {
                        handleAction(action, remoteChecked = true)
                    }
                }
                return
            }
        }

        /*
         * THE ONE COLLECTING ADVANCE. Four callers built this map independently
         * (`next`/`continue`, the completion-route CTA, the flag CTA and the unrecognised-action
         * fallback), and a past defect was exactly a case of one advance path carrying the step's answers
         * while another did not. Three copies of "what an advance carries" is three places to
         * forget the next key.
         *
         * A LOCAL fun, not a method: `inputValues` and `toggleValues` are `remember(step.id)`
         * inside this composable, so a class-level function cannot see them — the trap that made
         * the first attempt at this fix uncompilable.
         *
         * iOS has had one `advanceCollectingStepData(extra:)` all along; this is the mirror.
         * `extra` is merged LAST so a form field cannot silently overwrite a flag the CTA recorded.
         */
        fun advanceCollectingStepData(extra: Map<String, Any> = emptyMap()) {
            // The assembly itself lives in `StepAdvancePayload` so a unit test can reach
            // it. It cannot reach this local fun: `inputValues` and `toggleValues` are
            // `remember(step.id)` inside the composable.
            onNext(StepAdvancePayload.build(inputValues, toggleValues, extra))
        }

        when (rawAction) {
            // `continue` is an authored SYNONYM of `next`. It used to fall to `else`,
            // which called `onNext(null)` and threw the step's answers away. A flow that
            // authors its CTA exactly that way lost a selected location every time.
            "next", "continue" -> {
                // (permission-step-via-"next" is handled above, before validation)
                // Match iOS OnboardingRenderer.swift:1518-1527.
                // iOS prefixes every toggle key with `toggle_` so the namespaces
                // never collide with form input keys; Android previously merged
                // raw toggle keys, breaking cross-platform analytics aggregation
                // and any NextStepRule JSON authored against `toggle_<id>`.
                // Order: inputs first, then toggle_<key> entries — matches iOS
                // line ordering at 1519-1526.
                advanceCollectingStepData()
            }
            // A CTA that records WHERE TO GO when the flow finishes and continues — see
            // `PendingCompletionRoute`. Advances exactly like "next": this exists for a cross-sell
            // the user meets BEFORE the end ("book a workshop"), and opening on tap would abandon the
            // rest of the flow. `link` already covers "open it now".
            PendingCompletionRoute.ACTION_NAME -> {
                val raw = actionValue?.trim()
                if (raw.isNullOrEmpty()) {
                    // Authored without a URL. Advancing is the honest behaviour — a button that does
                    // nothing reads as broken. Same line, same point, as iOS.
                    Log.warning(
                        "A CTA is configured to open a link after onboarding but has no URL; " +
                            "it will advance without recording a destination."
                    )
                } else {
                    PendingCompletionRoute.record(raw)
                }
                advanceCollectingStepData()
            }
            // A CTA that RECORDS A CHOICE and continues — see `OnboardingCTAFlag`. Identical to
            // "next" above plus one key, and deliberately NOT a branch: a flag must not change which
            // step comes next. An author who wants the flow itself to fork already has
            // `next_step_rules`, which can read the very key this writes.
            OnboardingCTAFlag.ACTION_NAME -> {
                // Merged LAST so a form field cannot silently overwrite the flag.
                val flag = OnboardingCTAFlag.parse(actionValue)
                if (flag != null) {
                    advanceCollectingStepData(mapOf(flag.key to flag.value))
                } else {
                    // An author selected "Flag & continue" and left the key blank. Advancing without
                    // recording anything is the honest behaviour — doing nothing at all would look
                    // like a dead button.
                    ai.appdna.sdk.Log.warning(
                        "A CTA is configured to set a flag but has no flag key; " +
                            "it will advance without recording one."
                    )
                    advanceCollectingStepData()
                }
            }
            "skip" -> onSkip?.invoke()
            // social_login retains its existing data shape
            // (`{provider, action: "social_login"}`) for backwards compatibility
            // with hosts that switch on `action == "social_login"`. iOS
            // `OnboardingRenderer.swift:1507-1524`.
            "social_login" -> {
                emitSocialLoginAction(
                    actionValue, inputValues, onNext,
                    onError = { msg -> validationMessage = msg },
                    delegate = delegate,
                    stepHasWebhook = step?.hook?.enabled == true,
                )
            }
            // Strict-typed auth/account actions. Every case
            // emits `onNext({action, [recipient?], ...inputValues})` so the
            // host can route via `onBeforeStepAdvance`. Mirrors iOS
            // `OnboardingRenderer.swift:1531-1546` `emitAuthAction(...)`.
            //
            // Auth entry actions:
            "login", "register", "reset_password", "magic_link",
            "verify_email", "resend_verification", "enable_biometric",
            "email_login",
            // OTP actions — channel/recipient resolved via OtpChannelResolver
            // (parity with iOS):
            "request_otp", "verify_otp",
            // Account lifecycle:
            "logout", "change_password", "set_new_password",
            "delete_account", "update_profile" -> {
                emitAuthAction(
                    rawAction, actionValue, toggleValues, inputValues, onNext,
                    onError = { msg -> validationMessage = msg },
                    blocks = blocks,
                    delegate = delegate,
                    stepHasWebhook = step?.hook?.enabled == true,
                )
            }
            // A `permission` CTA now goes through the [emitPermissionAction]
            // seam. It (a) makes the tap OBSERVABLE to the host — `{action: "permission",
            // action_value: <type>}` on the same `onNext` channel every other CTA uses, which is what
            // the cross-platform fixtures call `onAction` — and (b) decides prompt-vs-safe-fallback
            // purely. Supported type → fire the real OS prompt (async), capture grant/deny, emit
            // analytics + the delegate hook, store the result for next-step routing, then advance.
            // Absent/unsupported type → emit `permission_unavailable` and ADVANCE (the seam already
            // emitted the action + completed the step), so the button is never a dead end.
            // Mirrors iOS `OnboardingRenderer.swift` `case "permission"`.
            "permission" -> {
                val decision = emitPermissionAction(
                    configType = effectiveConfig.permission_type,
                    layoutType = effectiveConfig.layout?.get("permission_type") as? String,
                    actionValue = actionValue,
                    toggleValues = toggleValues,
                    inputValues = inputValues,
                    onNext = onNext,
                )
                when (decision) {
                    is PermissionActionDecision.RunPipeline -> runPermissionPipeline(decision.type)
                    is PermissionActionDecision.SafeFallbackAdvance -> {
                        AppDNA.track("permission_unavailable", permissionProps(decision.type))
                        ai.appdna.sdk.Log.warning(
                            "[Permission] '${decision.type}' is not a permission this platform can " +
                                "request (unsupported or undeclared type) — the action was reported to " +
                                "the host and the flow advanced without prompting.",
                        )
                    }
                }
            }
            /*
             * A button that takes the user to the store to leave a review.
             *
             * 🔴 It opens the LISTING; it does not ask the OS for the in-place sheet. Apple's rule
             * is explicit — don't call the review prompt in response to a user action — and a tap
             * is exactly that. The sheet is asked for when a step APPEARS
             * (`step.request_store_review`), which is a moment in a flow rather than a request.
             *
             * No auto-advance, for the same reason `link` does not: the user leaves the app, and
             * advancing behind their back means they come back to a screen they never saw.
             * `action_value` carries the numeric App Store ID on iOS; Android derives its own
             * package name and ignores it.
             */
            "rate_app" -> ai.appdna.sdk.feedback.ReviewPromptManager.openStoreListing(activityCtx)
            /*
             * `share` opens the share sheet AT THE TAP (`ButtonBlock`), the one place that holds
             * the block's `share_text` / `share_url` — this method only ever receives the action name
             * and an `action_value`. The arm exists so a `share` that reaches here by any other route
             * STAYS: falling to `else` below would advance the step, and a share must never move the
             * user on. No event and no onNext, as at the tap.
             */
            // A string literal, not `ShareAction.ACTION_NAME`: `check:docs-parity` reads these arms.
            "share" -> Log.debug(
                "Onboarding: a share action reached the step dispatcher; the sheet is opened by the button itself — staying on the step",
            )
            else -> {
                /*
                 * 🔴 COLLECT, DO NOT DISCARD. This was `onNext(null)`, which advanced the
                 * step and threw away everything the user had entered on it, because the SDK did
                 * not recognise the BUTTON's action name. The answers belong to the step, not to
                 * the button: there is no action for which losing them is right, and advancing
                 * with the data is otherwise identical.
                 *
                 * The structural half of that fix, and the larger one — a new action the console
                 * ships before an SDK release supports it, an action one platform has and the
                 * other does not, or a plain typo all took this branch and cost the user their
                 * answers, silently. So it says so now.
                 */
                Log.warning("Onboarding: unrecognised block action \"$rawAction\" — advancing and keeping the step's answers")
                advanceCollectingStepData()
            }
        }
    }

    // Step-scope half of the interaction wiring. An interactive element calls this
    // with (blockId, action, value); we await the flow-host delegate round-trip, then on a non-nil
    // result apply inputValue patches (clear()/putAll() the SnapshotStateMap — it's a val, never
    // reassigned), key-level-merge field_config overrides, and — if the host asked to advance — funnel
    // through the EXISTING handleAction("next"), the ONLY entry that runs canAdvance (RequiredFieldGate)
    // then onNext → onBeforeStepAdvance. Mirrors iOS OnboardingStepRouter.handleInteract.
    //
    // The call goes through this presentation's coordinator (refused when not current /
    // in flight / a refresh while pending). A reply that passes its arrival check is applied in one
    // snapshot (applyInteractionReply: patches onto the CURRENT answers, dataContext into the layer,
    // options, field_config), then an `advance` is gated on the step re-resolved from the layer as just
    // written.
    fun handleInteract(blockId: String, action: String, value: String?) {
        coordinator.start(blockId, action, value, inputValues.toMap(), liveParamsState.value.pending) { result, stamp ->
            applyInteractionReply(result, stamp, stepId, inputValues, hostDataWiring?.access, fieldConfigOverrides, fieldOptionsOverrides)
            if (result.advance) {
                // Gate on the step re-resolved with what was just written, its vanished
                // selections pruned first (the LaunchedEffect prune only runs after the next frame).
                val now = liveParamsState.value
                interactionGate[0] = hostPipeline?.let { p ->
                    resolveForInteractionAdvance(p, now.isCurrent, inputValues) { hostDataInputs(now) }
                }
                try { handleAction("next") } finally { interactionGate[0] = null }
            }
        }
    }
    // What nested renderers (row, stack, section_background, carousel pages) read.
    val stepInteraction = rememberStepInteraction(coordinator, ::handleInteract) { liveParamsState.value.pending }
    // what a sheet's `next` re-runs: this composition's dispatcher (it gates again).
    stepActionRef[0] = ::handleAction

    // "Add widget" — the step's pin attempt, which an `add_widget` button at any depth reaches through
    // [LocalWidgetAction]. The required-field gate runs FIRST (a refusal starts nothing), and the one
    // advance carries `widget_status`, merged last, exactly as a flag CTA's key is.
    fun widgetGateMessage(gate: RequiredFieldGate.Result): String =
        if (gate.toastKind == "loading") "Loading…" else "Please fill in ${gate.fieldLabel ?: "required fields"}"
    val widgetWiring = rememberWidgetStepWiring(
        context = activityCtx,
        flowId = flowId,
        stepId = stepId,
        gatePasses = {
            val gate = canAdvance()
            if (!gate.canAdvance) validationMessage = widgetGateMessage(gate)
            // Live validation too: the attempt cannot wait, so a check in progress refuses the tap with
            // "Checking…" (the check starts at once) and the user taps again on its answer.
            val remote = if (gate.canAdvance) remoteValidation.decideNow(remoteValidationEntries()) else null
            when (remote) {
                is RemoteValidationCoordinator.Decision.Block -> validationMessage = remote.message
                RemoteValidationCoordinator.Decision.Wait -> validationMessage = "Checking…"
                else -> {}
            }
            gate.canAdvance && (remote == null || remote == RemoteValidationCoordinator.Decision.Allow)
        },
        advance = { status ->
            // Nothing on the step can change while a dialog or modal sheet is up, so this passes the
            // gate the tap passed. Should it not, the user sees why and stays; the attempt is over.
            val gate = canAdvance()
            if (!gate.canAdvance) {
                Log.warning("Add widget: the step's gate refused the advance after the attempt; staying")
                validationMessage = widgetGateMessage(gate)
            } else {
                onNext(StepAdvancePayload.build(inputValues, toggleValues, mapOf(WidgetPinAttempt.STATUS_KEY to status)))
            }
        },
    )

    /*
     * The step's scroll stands down while a finger is on an embedded map.
     *
     * A `GoogleMap` is an `AndroidView` around a `MapView`, and the content column it sits in is a
     * `Modifier.verticalScroll`. Both want the drag, and the Compose scroll wins it before the
     * MapView's own `MotionEvent`s are dispatched — so the map panned by a few pixels, or not at
     * all. The map lowers this flag on ACTION_DOWN (`MapInteractive.mapClaimsTheDrag`) and raises
     * it on UP/CANCEL, and the two content columns below read it as `verticalScroll(enabled =)`.
     *
     * Hoisted HERE rather than inside `ThreeZoneBlockLayout` because the provider has to sit above
     * every renderer a map can appear in, and this is the step's render scope.
     */
    val stepScrollEnabled = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalStepScrollEnabled provides stepScrollEnabled,
        LocalHostDataRawResolved provides (hostResolved != null),
        LocalHostDataRawResolvedIds provides (hostResolved?.rawResolvedIds ?: emptySet()),
        LocalHostDataSheets provides (hostResolved?.sheetRaw ?: emptyMap()),
        LocalStepGateBlocks provides gateBlocks,
        LocalStepInteraction provides stepInteraction,
        LocalWidgetAction provides widgetWiring.channel,
        LocalRemoteValidation provides remoteValidation,
        // Lucide icons draw as the onboarding console draws them, outlines except its solid silhouettes.
        ai.appdna.sdk.core.LocalLucideConsoleOutline provides true,
    ) {
    WidgetHowtoSheet(widgetWiring, ::loc)
    Box(modifier = modifier.entryAnimation(effectiveConfig.animation?.entry_animation, effectiveConfig.animation?.entry_duration_ms)) {
        // Step-level background (color, gradient, image)
        effectiveConfig.background?.let { bg ->
            // Color + gradient are painted FULL-BLEED by StepFullScreenBackground at the
            // Activity root (under the system bars). Re-painting them HERE — inside the safe-area
            // content, so `fillMaxSize` is bounded to the CONTENT height, not the screen — made the
            // gradient finish at the safe-area bottom and render darker in the content area than the
            // full-bleed copy shows in the nav region: the banded "gap"/dark area below the CTA the
            // user reported (iOS spans full-screen → uniform). Skip the duplicate color/gradient
            // fills here. An IMAGE is skipped too: the root draws it full-bleed under the status bar, as iOS
            // does, and a second copy here was a different size (bounded to the content), so the picture showed twice
            // with a hard seam below the chrome, everything in it sat ~37dp low, and an overlay doubled wherever the
            // picture does not cover. Lottie / rive stay: the root draws only a neutral base for them, not the player.
            val bgType = if (bg.type == "color" || bg.type == "gradient" || bg.type == "image") "__rootPaintsFullBleed__" else bg.type
            when (bgType) {
                "color" -> bg.color?.let {
                    Box(Modifier.fillMaxSize().background(ai.appdna.sdk.core.StyleEngine.parseColor(it)))
                }
                "gradient" -> ai.appdna.sdk.core.BackgroundGradient.brush(bg.gradient)?.let { Box(Modifier.fillMaxSize().background(it)) }
                "lottie" -> {
                    // Full-screen Lottie background
                    // (iOS StyleEngine.swift:361-392). Without this branch
                    // a console-authored Lottie background rendered as a
                    // transparent / theme-default screen on Android.
                    Box(Modifier.fillMaxSize()) {
                        bg.lottie_url?.let { url ->
                            // LottieBlockView constrains height; for a
                            // full-screen background pass screenHeightDp.
                            val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat()
                            ai.appdna.sdk.core.LottieBlockView(
                                block = ai.appdna.sdk.core.LottieBlock(
                                    lottie_url = url,
                                    autoplay = true,
                                    loop = bg.animation_loop ?: true,
                                    speed = 1.0f,
                                    width = null,
                                    height = screenHeight,
                                    alignment = "center",
                                    play_on_scroll = null,
                                    play_on_tap = null,
                                ),
                            )
                        }
                        bg.overlay?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }?.let { overlay ->
                            val op = bg.overlay_opacity ?: run {
                                val l = overlay.lowercase()
                                if (l == "#000000" || l == "#ffffff" || l == "000000" || l == "ffffff") 0.4 else null
                            }
                            val color = ai.appdna.sdk.core.StyleEngine.parseColor(overlay)
                            val tinted = if (op != null) color.copy(alpha = op.toFloat()) else color
                            Box(Modifier.fillMaxSize().background(tinted))
                        }
                        // a gradient scrim over the photo (iOS StyleEngine.backgroundView).
                        ai.appdna.sdk.core.OverlayGradientScrim(bg.overlay_gradient, Modifier.fillMaxSize())
                    }
                }
                "rive" -> {
                    // Full-screen Rive background (iOS
                    // StyleEngine.swift:393-425). Mirrors the "lottie" branch.
                    Box(Modifier.fillMaxSize()) {
                        bg.rive_url?.let { url ->
                            val screenHeight = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.toFloat()
                            ai.appdna.sdk.core.RiveBlockView(
                                block = ai.appdna.sdk.core.RiveBlock(
                                    rive_url = url,
                                    autoplay = true,
                                    height = screenHeight,
                                    alignment = "center",
                                ),
                            )
                        }
                        bg.overlay?.takeIf { it.isNotEmpty() && it.lowercase() != "transparent" }?.let { overlay ->
                            val op = bg.overlay_opacity ?: run {
                                val l = overlay.lowercase()
                                if (l == "#000000" || l == "#ffffff" || l == "000000" || l == "ffffff") 0.4 else null
                            }
                            val color = ai.appdna.sdk.core.StyleEngine.parseColor(overlay)
                            val tinted = if (op != null) color.copy(alpha = op.toFloat()) else color
                            Box(Modifier.fillMaxSize().background(tinted))
                        }
                        // a gradient scrim over the photo (iOS StyleEngine.backgroundView).
                        ai.appdna.sdk.core.OverlayGradientScrim(bg.overlay_gradient, Modifier.fillMaxSize())
                    }
                }
                else -> {}
            }
        }

        StepMapFrame(backdrop = backdropMap, top = topMap, bottom = bottomMap) {
            when (variant) {
                "image_fullscreen" -> {
                    Box(Modifier.fillMaxSize()) {
                        // Only render the variant image + its darkening overlay when an image
                        // is ACTUALLY authored. Some authored steps use layout_variant=image_fullscreen
                        // but have NO image_url (the bg is a gradient painted full-bleed by
                        // StepFullScreenBackground). The Transparent→Black0.7 overlay was firing anyway,
                        // darkening the BOTTOM of the CONTENT area (it's bounded to the safe-area content)
                        // → a banded dark "gap" below the CTA vs the uniform navy in the nav region (the
                        // user-reported bottom band). iOS only darkens over a real image; no image → no
                        // overlay → the gradient stays uniform top-to-bottom.
                        if (effectiveConfig.image_url != null) {
                            ai.appdna.sdk.core.NetworkImage(
                                url = effectiveConfig.image_url,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                            // Gradient overlay (legibility scrim over the image)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)),
                                            startY = 300f,
                                        )
                                    )
                            )
                        }
                        // Let ThreeZoneBlockLayout own ALL vertical positioning
                        // (top/center/bottom zones), matching iOS which renders the bg full-screen
                        // and positions the zone layout normally. The old `Arrangement.Bottom` +
                        // 200dp top Spacer shoved a TOP-zone block (e.g. an injected select) ~200dp
                        // down, so the block iOS pins to the top rendered a third of the way down.
                        // The Box(weight = 1f) gives TZBL an explicitly BOUNDED height so its inner
                        // verticalScroll never measures to infinity (the crash the old wrapper
                        // guarded against) — without imposing any vertical offset.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = PlacementRules.contentTopExtra(LocalPlacementRules.current).dp, bottom = 20.dp), // Horizontal owned by ThreeZoneBlockLayout (8%) so margins match iOS ~10.4% (was double-padded ~15% → headings wrapped more)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                ThreeZoneBlockLayout(blocks = blocks, onAction = ::handleAction, onContentTap = onContentTap, toggleValues = toggleValues, inputValues = inputValues, loc = ::loc, responses = responses, hookData = hookData, stepId = stepId, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = ::handleInteract, fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides)
                            }
                        }
                    }
                }
                // A variant with its own authored image keeps to the centred column.
                "image_split" -> ai.appdna.sdk.core.SurfaceColumnLimit(limit = true) {
                    Row(Modifier.fillMaxSize()) {
                        // Image side (40%)
                        ai.appdna.sdk.core.NetworkImage(
                            url = effectiveConfig.image_url,
                            modifier = Modifier.weight(0.4f).fillMaxHeight(),
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                        // Content side (60%) — TZBL provides its own internal
                        // verticalScroll (Hotfix-1.0.33 — was nested-scroll crash).
                        Column(
                            modifier = Modifier
                                .weight(0.6f)
                                .padding(16.dp),
                        ) {
                            ThreeZoneBlockLayout(blocks = blocks, onAction = ::handleAction, onContentTap = onContentTap, toggleValues = toggleValues, inputValues = inputValues, loc = ::loc, responses = responses, hookData = hookData, stepId = stepId, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = ::handleInteract, fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides)
                        }
                    }
                }
                // A variant with its own authored image keeps to the centred column.
                "image_bottom" -> ai.appdna.sdk.core.SurfaceColumnLimit(limit = true) {
                    // Hotfix-1.0.33 — outer scroll removed; TZBL owns scrolling.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 20.dp), // Horizontal owned by TZBL (8%) → margins match iOS ~10.4%
                    ) {
                        ThreeZoneBlockLayout(blocks = blocks, onAction = ::handleAction, onContentTap = onContentTap, toggleValues = toggleValues, inputValues = inputValues, loc = ::loc, responses = responses, hookData = hookData, stepId = stepId, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = ::handleInteract, fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides)
                        Spacer(Modifier.height(16.dp))
                        ai.appdna.sdk.core.NetworkImage(
                            url = effectiveConfig.image_url,
                            modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                }
                // A variant with its own authored image keeps to the centred column.
                "image_top" -> ai.appdna.sdk.core.SurfaceColumnLimit(limit = true) {
                    // Hotfix-1.0.33 — outer scroll removed; TZBL owns scrolling.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 20.dp), // Horizontal owned by TZBL (8%) → margins match iOS ~10.4%
                    ) {
                        ai.appdna.sdk.core.NetworkImage(
                            url = effectiveConfig.image_url,
                            modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                        Spacer(Modifier.height(16.dp))
                        ThreeZoneBlockLayout(blocks = blocks, onAction = ::handleAction, onContentTap = onContentTap, toggleValues = toggleValues, inputValues = inputValues, loc = ::loc, responses = responses, hookData = hookData, stepId = stepId, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = ::handleInteract, fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides)
                    }
                }
                else -> { // no_image
                    // Hotfix-1.0.33 — outer scroll removed; TZBL owns scrolling.
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = PlacementRules.contentTopExtra(LocalPlacementRules.current).dp, bottom = 20.dp), // Horizontal owned by TZBL (8%) → margins match iOS ~10.4%
                    ) {
                        ThreeZoneBlockLayout(blocks = blocks, onAction = ::handleAction, onContentTap = onContentTap, toggleValues = toggleValues, inputValues = inputValues, loc = ::loc, responses = responses, hookData = hookData, stepId = stepId, currentStepIndex = currentStepIndex, totalSteps = totalSteps, onInteract = ::handleInteract, fieldConfigOverrides = fieldConfigOverrides, fieldOptionsOverrides = fieldOptionsOverrides)
                    }
                }
            }
        }

        // No step-level "Skip" on a block-based step. Its layout is the author's: a Skip there is a
        // button block with `action: "skip"`, placed where the author wants it, as the console preview
        // and iOS draw it. A Skip link laid over the step used to sit on top of a bottom-zone button and
        // take its taps, so tapping Continue skipped the step and dropped its answers. A step's
        // `skip_enabled` keeps drawing Skip on the legacy step types ([OnboardingStepBody]).

        // the open sheet, over the step (the step stays drawn under its scrim).
        shownSheet?.let { sheet ->
            StepSheetOverlay(
                sheet = sheet,
                stepBackgroundHex = effectiveConfig.background?.takeIf { it.type == "color" }?.color,
                stepGateBlocks = gateBlocks,
                toggleValues = toggleValues,
                inputValues = inputValues,
                loc = ::loc,
                responses = responses,
                hookData = hookData,
                onAction = { encoded ->
                    val (a, v) = OnboardingActionPair.decode(encoded)
                    if (sheetController.onSheetAction(a, v) == StepSheetActionOutcome.PASS_TO_STEP) handleAction(encoded)
                },
                onDismiss = { via -> sheetController.onDismissGesture(via) },
            )
        }

        // In-app validation pill. Mirrors iOS
        // bottom-pill at OnboardingRenderer.swift:1383-1402 — `.background(
        // Color.black.opacity(0.8))`, `.cornerRadius(12)`, slide+fade
        // transition. Replaces system Toast which inherited OEM theming.
        AnimatedVisibility(
            visible = validationMessage != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 100.dp),
        ) {
            Box(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    text = validationMessage ?: "",
                    color = Color.White,
                    // 14→15sp Medium
                    // matching iOS .subheadline.weight(.medium) at
                    // OnboardingRenderer.swift:1393-1394.
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    // Assertive announce so
                    // screen-reader users know why Continue didn't advance.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
                )
            }
        }

        // Settings fallback for a permanently-denied permission (opt-in via
        // `show_settings_fallback_on_denied`). Both choices advance, mirroring the iOS alert.
        permSettingsFallback?.let { fallback ->
            AlertDialog(
                onDismissRequest = {
                    permSettingsFallback = null
                    advancePermissionStep(fallback.type)
                },
                title = { Text("Permission needed") },
                text = { Text("You can enable this in Settings.") },
                confirmButton = {
                    TextButton(onClick = {
                        permissionManager.openAppSettings()
                        permSettingsFallback = null
                        advancePermissionStep(fallback.type)
                    }) { Text(fallback.label) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        permSettingsFallback = null
                        advancePermissionStep(fallback.type)
                    }) { Text("Continue") }
                },
            )
        }
    }
    } // CompositionLocalProvider
}

/** Identifies a pending "Open Settings" affordance for a denied permission. */
private data class PermissionSettingsFallback(val type: String, val label: String)

@Composable
private fun WelcomeStep(config: StepConfig, onNext: (Map<String, Any>?) -> Unit) {
    // Outer Column uses
    // verticalArrangement = spacedBy(24.dp) matching iOS
    // WelcomeStepView.swift VStack(spacing: 24). All explicit
    // Spacer(Modifier.height(...)) drops are folded into the spacing
    // so iOS and Android compute identical inter-element gaps.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Flexible top spacer instead of fixed 48dp.
        // iOS uses Spacer() top + Spacer() between image-block and
        // CTA so the content vertically centers on tall screens.
        Spacer(Modifier.weight(1f))
        // Legacy step image_url. Mirrors iOS WelcomeStepView
        // .swift:13-21 — 280×280dp ContentScale.Fit (matches scaledToFit)
        // with rounded 16dp corners.
        config.image_url?.takeIf { it.isNotBlank() }?.let { url ->
            // Match iOS WelcomeStepView.swift:20
            // `.frame(maxWidth: 280, maxHeight: 280)`. Was fixed 280dp square
            // → non-square images letterboxed.
            ai.appdna.sdk.core.NetworkImage(
                url = url,
                contentDescription = null,
                modifier = androidx.compose.ui.Modifier
                    .sizeIn(maxWidth = 280.dp, maxHeight = 280.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        }
        // iOS WelcomeStepView wraps title +
        // subtitle in an inner `VStack(spacing: 12)` while the outer is
        // `VStack(spacing: 24)`. Without this nesting the title↔subtitle gap
        // was 24dp on Android vs 12pt on iOS — 2x too wide. Inner Column
        // becomes a single child of the outer Column so outer 24dp spacing
        // applies above and below the pair, matching iOS.
        if (config.title != null || config.subtitle != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                config.title?.let {
                    // iOS .largeTitle ≈ 34pt
                    // (was 28sp). Step title is the
                    // screen heading for a11y. Horizontal
                    // padding 32dp matching iOS .padding(.horizontal, 32)
                    // (WelcomeStepView.swift:45).
                    Text(
                        text = it.interpolated(),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 32.dp)
                            .semantics { heading() },
                    )
                }
                config.subtitle?.let {
                    // Horizontal padding 32dp.
                    // 16→17sp matching
                    // iOS WelcomeStepView.swift:39-40 .body (~17pt).
                    Text(
                        text = it.interpolated(),
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
            }
        }
        // Match iOS WelcomeStepView.swift:10,47 vertical
        // distribution: `Spacer()` top + `Spacer()` bottom so content
        // vertically centers on tall screens.
        Spacer(Modifier.weight(1f))
        // CTA height 54dp matching iOS
        // .frame(height: 54); horizontal/bottom padding matching iOS
        // .padding(.horizontal, 24).padding(.bottom, 32).
        Button(
            onClick = { onNext(null) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            // Match iOS WelcomeStepView.swift:55 fixed
            // indigo `#6366F1` so the same flow renders the same CTA
            // color on both natives, regardless of host's Material theme
            // primary override.
            colors = ButtonDefaults.buttonColors(containerColor = ai.appdna.sdk.AppDNA.brandAccentColor(), contentColor = androidx.compose.ui.graphics.Color.White)
        ) {
            Text(text = (config.cta_text ?: "Get Started").interpolated(), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
    }
}

@Composable
private fun QuestionStep(
    config: StepConfig,
    onNext: (Map<String, Any>?) -> Unit,
    /** The step's stored answer: a user who comes back to the question sees what they chose. */
    savedResponses: Map<String, Any>? = null,
    /** Keys the draft that keeps a pick not yet submitted across a recreation. */
    stepId: String? = null,
) {
    // The pick lives in the step's draft (held by the ViewModel), so a rotation or a restore after
    // process death keeps a pick not yet submitted; a fresh draft starts from the stored answer.
    val draft = stepId?.let { rememberStepDraft(it) }
    val selectedOptions = remember(draft) {
        (draft?.selection ?: mutableStateListOf()).apply {
            if (draft?.selectionSeeded != true) {
                clear()
                addAll(QuestionSelection.restored(savedResponses, config))
                draft?.selectionSeeded = true
            }
        }
    }
    val isMulti = config.selection_mode == SelectionMode.MULTI

    // Split into title (top
    // pinned) + scrollable options (Box weight=1f) + CTA (bottom pinned)
    // mirroring iOS QuestionStepView.swift:53-103. Was wrapping the whole
    // step in verticalScroll which made user scroll past option list to
    // reach the Continue button on long question lists. iOS keeps both
    // the title and CTA visible with only the option grid scrolling.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
            .padding(top = 24.dp),
    ) {
        config.title?.let {
            // Question step title is the screen heading.
            // Title 24→22sp matching iOS
            // QuestionStepView.swift:57 `.font(.title2.bold())` (~22pt).
            Text(
                text = it.interpolated(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }
        // DROP config.subtitle from
        // QuestionStep. iOS QuestionStepView.swift:53-103 renders only
        // title + options + CTA — no subtitle. Was an Android-only extra
        // line that diverged from iOS canon.
        Spacer(Modifier.height(24.dp))

        // 2-column grid mirrors iOS
        // QuestionStepView.swift:63-78 manual grid (`rowCount =
        // (count + 1) / 2`, 12pt spacing). Was a single-column vertical
        // list — same JSON rendered visually different layouts on
        // each platform. When a row has a lone option, the second slot
        // is filled with a transparent weight Spacer so the populated
        // card keeps half-width.
        // element_style passthrough.
        // iOS QuestionStepView.swift:147-154 derives accent + container
        // colors from element_style. Without this Android renders every
        // brand-overridden question step in default Material primary.
        val accentColor = config.element_style?.border?.color
            ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            ?: config.element_style?.background?.color
                ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            ?: ai.appdna.sdk.AppDNA.brandAccentColor()
        // iOS QuestionStepView.swift:24-27
        // piggy-backs `element_style.shadow.color` as the selected_bg override
        // before falling back to accent×0.15. Authored payloads with that key
        // were dropped on Android.
        val selectedBgColor = config.element_style?.shadow?.color
            ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            ?: accentColor.copy(alpha = 0.15f)
        val optionBgColor = config.element_style?.background?.overlay
            ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            ?: config.element_style?.background?.color
                ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it).copy(alpha = 0.1f) }
            ?: MaterialTheme.colorScheme.surface
        // element_style.text_style.color
        // resolves the option label color. iOS QuestionStepView.swift:48-51,
        // 132, 139. Brand-themed payloads with text_style.color set kept
        // showing default Material on Android.
        val optionTextColor = config.element_style?.text_style?.color
            ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            ?: UnstyledInk.onFill(config.element_style?.background?.overlay)
            ?: Color.Unspecified
        // Option corner_radius from
        // element_style.corner_radius. iOS QuestionStepView.swift:111
        // defaults to 12pt. Was hardcoded 12dp.
        val optionCornerRadius = (config.element_style?.corner_radius ?: 12.0).dp
        // Unselected border color iOS
        // chain at QuestionStepView.swift:42-45: when border.color set,
        // use that × 0.3; else `Color.white.opacity(0.15)`. Was deriving
        // from accentColor which incorrectly substituted background.color
        // when only background was authored.
        val unselectedBorderColor = config.element_style?.border?.color
            ?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it).copy(alpha = 0.3f) }
            ?: Color.White.copy(alpha = 0.15f)
        // Wrap option grid in
        // Box(weight=1f).verticalScroll so the title stays pinned top and
        // the CTA pinned bottom (mirrors iOS QuestionStepView.swift:65-78
        // ScrollView around only the option list).
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
        config.options?.chunked(2)?.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { option ->
                    val isSelected = selectedOptions.contains(option.id)
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 80.dp)
                            .border(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) accentColor else unselectedBorderColor,
                                RoundedCornerShape(optionCornerRadius),
                            )
                            // The highlight, for accessibility services too: iOS marks the card
                            // with the `.isSelected` trait.
                            .semantics { selected = isSelected }
                            .clickable {
                                if (isMulti) {
                                    if (isSelected) selectedOptions.remove(option.id) else selectedOptions.add(option.id)
                                } else {
                                    selectedOptions.clear(); selectedOptions.add(option.id)
                                }
                            },
                        shape = RoundedCornerShape(optionCornerRadius),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) selectedBgColor else optionBgColor,
                        ),
                    ) {
                        // VStack stacked layout.
                        // iOS QuestionStepView.swift:124-143 places icon on TOP
                        // (32pt), label center, optional subtitle below. Min
                        // height 80. Was Row(icon-left, 20sp) — same JSON
                        // produced visually different cards on each platform.
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            option.icon?.let { Text(text = it, fontSize = 32.sp) }
                            // 15sp medium
                            // matches iOS .subheadline.weight(.medium); pass through
                            // optionTextColor from element_style.text_style.color.
                            Text(
                                text = option.label.interpolated(),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = optionTextColor,
                                textAlign = TextAlign.Center,
                            )
                            option.subtitle?.takeIf { it.isNotEmpty() }?.let { sub ->
                                Text(
                                    text = sub.interpolated(),
                                    // 13→12sp
                                    // matching iOS QuestionStepView.swift:138 .caption.
                                    fontSize = 12.sp,
                                    color = if (optionTextColor != Color.Unspecified)
                                        optionTextColor.copy(alpha = 0.65f)
                                    else
                                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        }
        // CTA pinned bottom outside the scroll, mirrors iOS Spacer() +
        // Button at QuestionStepView.swift:81,98-103.
        Button(
            // Include `selection_mode` in the
            // CTA payload (iOS QuestionStepView.swift:86-90 emits
            // {"selected": [...], "selection_mode": "single"|"multi"}). Hosts
            // that branch on the mode (e.g. multi-select rendering vs radio)
            // were missing this field on Android.
            onClick = {
                onNext(
                    mapOf(
                        "selected" to selectedOptions.toList(),
                        "selection_mode" to if (isMulti) "multi" else "single",
                    )
                )
            },
            enabled = selectedOptions.isNotEmpty(),
            // CTA height 52→54dp matching iOS.
            // Top spacer 16dp instead
            // of 24dp wrapper-padding. Bottom 32dp matches iOS.
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 32.dp).height(54.dp),
            // Read element_style.corner_radius
            // matching iOS QuestionStepView.swift:98
            // `.cornerRadius(CGFloat(config.element_style?.corner_radius ?? 14))`.
            // Sibling option cards already honor it via `optionCornerRadius`
            // (line 3053). Was hardcoded 14dp — author setting
            // element_style.corner_radius=24 got 24dp option cards next to
            // a 14dp CTA on Android, fully matched 24dp on iOS.
            shape = RoundedCornerShape((config.element_style?.corner_radius ?: 14.0).dp),
            // Use accentColor (already
            // computed at line 2945-2949) so element_style.border.color or
            // element_style.background.color overrides reach the CTA.
            // iOS QuestionStepView.swift:97 uses the same accent chain.
            // Was hardcoded #6366F1 — brand-themed flows lost their CTA color.
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                // White label on the accent, as iOS `.foregroundColor(.white)`: the step's own theme must not pick it.
                contentColor = androidx.compose.ui.graphics.Color.White,
                // Match iOS QuestionStepView
                // .swift:97 `selectedIds.isEmpty ? Color.gray : accentColor`.
                // R59 wrongly applied FormStepView's accent×0.4 pattern here;
                // QuestionStep uses iOS Color.gray (system grey adaptive),
                // not accent-derived alpha. Brand-themed flows now show a
                // neutral grey CTA when disabled (matches iOS), reserving
                // the brand color for the enabled state.
                disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            ),
        ) {
            Text(text = (config.cta_text ?: "Continue").interpolated(), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
        // Spacer.height(32) dropped; CTA modifier already
        // pads bottom=32dp and is now outside the verticalScroll.
    }
}

@Composable
private fun ValuePropStep(config: StepConfig, onNext: (Map<String, Any>?) -> Unit) {
    // Own fillMaxSize + 24dp horizontal padding mirroring
    // iOS ValuePropStepView.swift:9-56. Title gets top=24dp padding directly
    // since the Column already pads horizontal.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
    ) {
        config.title?.let {
            // iOS .title2.bold() ≈ 22pt.
            // iOS .padding(.top, 24)
            // (horizontal already supplied by Column).
            Text(
                text = it.interpolated(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(top = 24.dp)
                    .semantics { heading() },
            )
        }
        // title↔items 24dp gap matching iOS
        // ValuePropStepView.swift:9 outer `VStack(spacing: 24)`. Outer Column
        // has no verticalArrangement (defaults to 0); inserting a Spacer
        // here preserves the existing CTA spacing (Button already pads
        // top=32dp) instead of adding spacedBy on the outer column.
        Spacer(Modifier.height(24.dp))
        // Wrap items in scrollable Column so
        // long bullet lists don't clip on small screens. iOS uses ScrollView
        // (ValuePropStepView.swift:19-41).
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            config.items?.forEach { item ->
                // Horizontal padding 24dp matching
                // iOS .padding(.horizontal, 24). Icon 36sp inside
                // 48dp Box for stable column alignment regardless of emoji
                // intrinsic width.
                // Drop the per-item
                // horizontal=24dp padding. Outer Column already pads
                // horizontal=24 (line 3091) so the duplicate stacked
                // 48dp horizontal-pad on items vs iOS 24pt.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = item.icon, fontSize = 36.sp)
                    }
                    Spacer(Modifier.width(16.dp))
                    // title↔subtitle 4dp gap
                    // matching iOS VStack(spacing: 4).
                    // Title 16→17sp
                    // (.headline), subtitle 14→15sp (.subheadline) per
                    // iOS ValuePropStepView.swift:29,32. weight(1f) so
                    // multi-line text wraps to remaining row width
                    // (iOS HStack uses Spacer() trailing — same effect).
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(text = item.title.interpolated(), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                        Text(text = item.subtitle.interpolated(), fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                    }
                }
            }
        }
        Button(
            onClick = { onNext(null) },
            // CTA height 52→54dp matching iOS.
            // top=32dp + bottom=32dp
            // padding mirroring iOS ValuePropStepView.swift:55
            // .padding(.bottom, 32). Was Spacer(32) only above CTA.
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 32.dp).height(54.dp),
            shape = RoundedCornerShape(14.dp),
            // Match iOS ValuePropStepView.swift:51 fixed
            // indigo `#6366F1` so flows render the same CTA color on both
            // natives regardless of host's MaterialTheme primary override.
            colors = ButtonDefaults.buttonColors(containerColor = ai.appdna.sdk.AppDNA.brandAccentColor(), contentColor = androidx.compose.ui.graphics.Color.White)
        ) {
            Text(text = (config.cta_text ?: "Continue").interpolated(), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
    }
}

@Composable
private fun CustomStep(config: StepConfig, onNext: (Map<String, Any>?) -> Unit) {
    // Own fillMaxSize + Spacer.weight top/bottom for
    // vertical centering (iOS CustomStepView.swift:9-11,43 VStack(spacing:24)
    // { Spacer(); title; subtitle; image; Spacer(); button }).
    // Outer spacedBy(24) matching
    // iOS VStack(spacing: 24); drops explicit Spacer(24)s.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Spacer(Modifier.weight(1f))
        config.title?.let {
            // Custom step title is the screen heading.
            // Title 24→22sp matching iOS
            // CustomStepView.swift:9-56 .title2.bold() (~22pt) + horizontal
            // padding 24.
            Text(
                text = it.interpolated(),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .semantics { heading() },
            )
        }
        config.subtitle?.let {
            // Title→subtitle 24dp gap supplied by outer spacedBy(24).
            // Subtitle horizontal padding 32 per iOS.
            // 15→17sp matching iOS .body.
            Text(
                text = it.interpolated(),
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
        // Legacy step image_url. Mirrors iOS CustomStepView
        // .swift:29-41 — image renders AFTER title+subtitle, ContentScale
        // .Fit (matches scaledToFit so non-square assets are letterboxed
        // not cropped), and NO rounded corners (iOS uses no clip-shape).
        // Affects custom/info/permission step types.
        // sizeIn(maxWidth=280, maxHeight=280)
        // matches iOS .frame(maxWidth: 280, maxHeight: 280) so non-square
        // assets aren't square-cropped.
        config.image_url?.takeIf { it.isNotBlank() }?.let { url ->
            // Drop redundant Spacer(24).
            // Outer Column already has Arrangement.spacedBy(24.dp); the
            // extra Spacer stacks 3×24=72dp gap between subtitle and
            // image vs iOS 24pt (CustomStepView.swift:9-41 outer
            // VStack(spacing:24)). R55 cleanup comment says "drops
            // explicit Spacer(24)s" — this one was missed.
            ai.appdna.sdk.core.NetworkImage(
                url = url,
                contentDescription = null,
                modifier = androidx.compose.ui.Modifier
                    .sizeIn(maxWidth = 280.dp, maxHeight = 280.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        }
        // Spacer.weight before CTA so the title+subtitle+
        // image group vertically centers between top safe area and CTA on
        // tall screens (iOS VStack puts a Spacer() between image + button).
        Spacer(Modifier.weight(1f))
        Button(
            onClick = { onNext(null) },
            // CTA height 52→54dp matching iOS.
            // Horizontal padding 24 + bottom
            // padding 32 matching iOS CustomStepView.swift:51-52.
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            // Match iOS CustomStepView.swift:51 fixed
            // indigo `#6366F1`. Affects custom/info/permission steps.
            colors = ButtonDefaults.buttonColors(containerColor = ai.appdna.sdk.AppDNA.brandAccentColor(), contentColor = androidx.compose.ui.graphics.Color.White)
        ) {
            Text(text = (config.cta_text ?: "Continue").interpolated(), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
    }
}

/**
 * Does any step in this flow draw an interactive map?
 *
 * Cheap and total: the whole flow is already in memory, and a map block is the only thing that
 * triggers the Maps SDK's dynamite load.
 */
private fun OnboardingFlowConfig.hasMapBlock(): Boolean = steps.any { step ->
    // `content_blocks` lives on the step's CONFIG, and the renderer's own ladder is the one to
    // follow — a flow saved before the hoist carries them only there.
    step.config.content_blocks?.any { it.type == "map" } == true
}

/**
 * Load the Maps renderer OFF the main thread, once per process.
 *
 * Failures are swallowed deliberately: this is a warm-up, and an app without Play Services must
 * reach the static map tier exactly as it does today rather than crash on the way.
 */
private val mapsWarmed = java.util.concurrent.atomic.AtomicBoolean(false)

private fun warmGoogleMapsRenderer(context: android.content.Context) {
    if (!mapsWarmed.compareAndSet(false, true)) return
    Thread({
        runCatching { com.google.android.gms.maps.MapsInitializer.initialize(context) }
            .onFailure { ai.appdna.sdk.Log.debug { "Maps renderer warm-up skipped: ${it.message}" } }
    }, "appdna-maps-warmup").apply { isDaemon = true }.start()
}

/**
 * Whether the system bars take DARK icons (`isAppearanceLightStatusBars`) over [behind], the background a step draws: dark
 * icons on a light background, light icons on a dark or busy one. A step with no colour of its own reads the theme.
 */
internal fun systemBarsUseDarkIcons(behind: GoogleMapsAttribution.Backdrop, themeIsDark: Boolean): Boolean =
    !GoogleMapsAttribution.needsLightInk(behind, themeIsDark)

/** The step-back that Android's system Back performs while the flow's back arrow is shown; null elsewhere. */
internal object OnboardingSystemBack {
    @Volatile var stepBack: (() -> Unit)? = null
}

/**
 * `content_on_nav_row`: lays the content out `px` taller and `px` higher, so it starts at the top of the chrome
 * rows above it (which are drawn over it) and still reaches the same bottom edge. iOS pulls the content up with a
 * negative top padding of the same height; the console draws the chrome in no height over the content.
 */
internal fun Modifier.pullUnder(px: Int): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val grow = px.coerceAtLeast(0)
        val c = if (constraints.hasBoundedHeight) {
            constraints.copy(minHeight = constraints.minHeight + grow, maxHeight = constraints.maxHeight + grow)
        } else constraints
        val placeable = measurable.measure(c)
        val h = (placeable.height - grow).coerceAtLeast(0)
        layout(placeable.width, h) { placeable.place(0, -grow) }
    },
)

/**
 * How far a step's scrolling content reaches past the step's own foot, to the screen's: the [underStep] px between the two
 * when they are only the step's padding (at most [STEP_FOOT_PAD]) and the system bar. 0 when a pinned zone holds the foot, when the
 * keyboard is up (a field behind it must still be brought into view), and when something else sits under the step.
 */
@androidx.compose.runtime.Composable
private fun stepFootReach(hasBottomZone: Boolean, underStep: Int): Dp {
    val density = LocalDensity.current
    val bar = WindowInsets.navigationBars.getBottom(density)
    if (hasBottomZone || underStep <= 0 || WindowInsets.ime.getBottom(density) > bar) return 0.dp
    return with(density) { if (underStep <= bar + (STEP_FOOT_PAD + 1.dp).roundToPx()) underStep.toDp() else 0.dp }
}

/** The padding a block step keeps under its content. */
private val STEP_FOOT_PAD = 20.dp

/** Draws and scrolls [extra] further down than the space given, without taking it: the parent's layout does not change. */
private fun Modifier.reachDown(extra: Dp): Modifier = if (extra <= 0.dp) this else layout { measurable, c ->
    val e = extra.roundToPx()
    if (!c.hasBoundedHeight) { val p = measurable.measure(c); layout(p.width, p.height) { p.place(0, 0) } } else {
        val p = measurable.measure(c.copy(minHeight = if (c.hasFixedHeight) c.maxHeight + e else c.minHeight, maxHeight = c.maxHeight + e))
        layout(p.width, (p.height - e).coerceAtLeast(0)) { p.place(0, 0) }
    }
}

/**
 * The bottom zone's top edge: a fill from the edge to the screen's bottom (behind the gesture bar), a line along the edge
 * and a soft glow on it ([ZoneGlow]), each across the screen's width ([split]: the pane's). Drawn behind the zone's blocks and over the
 * scrolling content, taking no height; the first block sits `topPadding` below the edge. iOS / console same.
 */
@androidx.compose.runtime.Composable
internal fun Modifier.bottomZoneEdge(edge: StepPresentation.ZoneEdge, split: Boolean): Modifier {
    // How far the zone's own foot is above the screen's: the step's bottom padding plus the gesture bar, measured.
    var foot by remember { mutableStateOf(0f) }
    val fill = edge.fill?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
    val line = edge.line?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it.color) }
    val shade = edge.shade?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it.color) }
    return this
        .onGloballyPositioned { c ->
            val root = c.findRootCoordinates()
            val below = root.size.height - (root.localPositionOf(c, androidx.compose.ui.geometry.Offset.Zero).y + c.size.height)
            if (below != foot) foot = below.coerceAtLeast(0f)
        }
        .drawBehind {
            // The column is at most 560dp wide on a wide window: reach past it to the screen's edges.
            val gutter = if (split) 0f else 600.dp.toPx()
            val w = size.width + gutter * 2
            fun band(top: Float, height: Float) = androidx.compose.ui.geometry.Offset(-gutter, top) to androidx.compose.ui.geometry.Size(w, height)
            fill?.let { c -> band(0f, size.height + foot).let { (o, s) -> drawRect(c, o, s) } }
            shade?.let { c ->
                val stops = ZoneGlow.STOPS.map { (at, left) -> at to c.copy(alpha = c.alpha * left) }.toTypedArray()
                val middle = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f)
                // Each half is a circle of its own height, stretched sideways about the middle of the edge and cut at the edge.
                fun half(h: Float, top: Float) = clipRect(left = -gutter, top = top, right = size.width + gutter, bottom = top + h) {
                    val wide = size.width * ZoneGlow.WIDTH
                    scale(scaleX = wide / h, scaleY = 1f, pivot = middle) { drawCircle(Brush.radialGradient(*stops, center = middle, radius = h), radius = h, center = middle) }
                }
                half(edge.shade.height.dp.toPx(), -edge.shade.height.dp.toPx())
                half(ZoneGlow.below(edge.shade.height).dp.toPx(), 0f)
            }
            line?.let { c -> band(0f, edge.line.thickness.dp.toPx()).let { (o, s) -> drawRect(c, o, s) } }
        }
        .padding(top = edge.topPadding.dp)
}

/** the fade behind a floating bottom zone, for tests. */
internal const val BOTTOM_ZONE_FADE_TAG = "appdna_onboarding_bottom_zone_fade"

/**
 * The design system's spacing locals a flow's steps read: the step inset (`content_padding`) and the zone block gap
 * (`block_spacing`), both AUTHORED values or null. The activity provides exactly these; render tests use the same call.
 */
internal object FlowDesignSpacing {
    fun locals(settings: OnboardingSettings): Array<androidx.compose.runtime.ProvidedValue<*>> = arrayOf(
        LocalStepContentPadding provides settings.resolvedContentPadding(),
        LocalZoneBlockSpacing provides settings.authoredBlockSpacing(),
    )
}
