package ai.appdna.sdk.billing

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.ImageView
import ai.appdna.sdk.Log
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Lets a purchase controller's provider UI be seen when the provider draws it on the HOST's Activity.
 *
 * The SDK's surfaces (paywall, onboarding, screens, surveys) are their own translucent Activities on top of the host's.
 * A controller is handed the paywall's Activity, but a cross-platform host's controller cannot pass it on: the
 * React Native and Flutter provider plugins (react-native-purchases, purchases_flutter, ...) take no Activity and use
 * the one their framework lives in. Provider UI that is a dialog on that Activity — RevenueCat's Test Store purchase
 * dialog — is a window of an Activity BELOW the paywall, so it was drawn under it: the CTA stayed on "Processing...",
 * and the first Back closed the paywall and revealed the dialog.
 *
 * So for the length of a controller purchase started from an SDK surface:
 *  1. the top surface is captured (what the user sees, with its CTA on "Processing...");
 *  2. that picture is shown as a full-screen, non-interactive cover Dialog on the host Activity — a provider dialog
 *     created on the host after it stacks ABOVE the cover;
 *  3. the SDK surfaces' content is made invisible and their windows pass touches through. They stay alive (state, routing and
 *     dismiss accounting untouched) and the top one keeps key focus, so Back still reaches the paywall.
 * When the purchase ends the surfaces are shown again first, then the cover is removed, so nothing flickers. Provider
 * UI that is its own Activity (Play's purchase sheet) starts on top of everything, over a picture of the paywall
 * instead of the paywall.
 */
internal object ProviderUiCover {

    /** The SDK's own full-screen surfaces: the only Activities ever hidden. */
    private val SDK_SURFACES: Set<String> = setOf(
        "ai.appdna.sdk.paywalls.PaywallActivity",
        "ai.appdna.sdk.onboarding.OnboardingActivity",
        "ai.appdna.sdk.screens.ScreenHostActivity",
        "ai.appdna.sdk.feedback.SurveyActivity",
    )

    internal fun isSdkSurface(activity: Activity): Boolean = activity.javaClass.name in SDK_SURFACES

    // MARK: - Who presented whom

    /*
     * A new Activity's presenter is the one paused just before it was created (A.onPause runs before B.onCreate when
     * A starts B). Recorded for SDK surfaces only, so the chain from a paywall down to the host's Activity can be
     * walked: paywall -> onboarding -> host.
     */
    private val presenters = WeakHashMap<Activity, WeakReference<Activity>>()
    private var lastPaused: WeakReference<Activity>? = null
    private var installedOn: WeakReference<Application>? = null
    private var session: Session? = null

    private val callbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (isSdkSurface(activity)) lastPaused?.get()?.takeIf { it !== activity }?.let { presenters[activity] = WeakReference(it) }
        }
        override fun onActivityPaused(activity: Activity) {
            lastPaused = WeakReference(activity)
            if (activity.isFinishing) session?.onFinishing(activity)
        }
        override fun onActivityDestroyed(activity: Activity) {
            session?.onFinishing(activity)
            presenters.remove(activity)
        }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    }

    /** Idempotent. Called from `configure` and before every SDK surface is presented. */
    fun install(application: Application?) {
        application ?: return
        // Unregister first, always: registering twice would double every callback, and a cached "already installed"
        // goes stale when the callbacks are cleared under it (test environments reset them per test).
        installedOn?.get()?.unregisterActivityLifecycleCallbacks(callbacks)
        application.unregisterActivityLifecycleCallbacks(callbacks)
        application.registerActivityLifecycleCallbacks(callbacks)
        installedOn = WeakReference(application)
    }

    /** The SDK surfaces from [top] down, and the host Activity under the lowest one (null when unknown). */
    internal fun layers(top: Activity): Pair<List<Activity>, Activity?> {
        val surfaces = mutableListOf<Activity>()
        var current: Activity? = top
        while (current != null && isSdkSurface(current) && current !in surfaces) {
            surfaces += current
            current = presenters[current]?.get()
        }
        return surfaces to current?.takeIf { !isSdkSurface(it) }
    }

    // MARK: - Capture (injectable for tests)

    /** Captures [activity]'s window. Null when it cannot be read. */
    internal var capture: (Activity, (Bitmap?) -> Unit) -> Unit = ::captureWindow

    private fun captureWindow(activity: Activity, done: (Bitmap?) -> Unit) {
        val decor = activity.window?.decorView
        val w = decor?.width ?: 0
        val h = decor?.height ?: 0
        if (decor == null || w <= 0 || h <= 0) return done(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // The real composited pixels: hardware bitmaps, video and blur included.
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(activity.window, bitmap, { result ->
                    done(if (result == PixelCopy.SUCCESS) bitmap else softwareCapture(decor, w, h))
                }, Handler(Looper.getMainLooper()))
            } catch (t: Throwable) {
                done(softwareCapture(decor, w, h))
            }
        } else {
            done(softwareCapture(decor, w, h))
        }
    }

    private fun softwareCapture(decor: android.view.View, w: Int, h: Int): Bitmap? = try {
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { decor.draw(Canvas(it)) }
    } catch (t: Throwable) {
        // A hardware bitmap cannot be drawn in software. No picture: the surfaces still step aside.
        null
    }

    // MARK: - The cover

    /**
     * Runs [block] (a controller purchase from [activity]) with the provider's UI visible. A no-op wrapper unless
     * [activity] is an SDK surface over a known host Activity.
     */
    suspend fun <T> around(activity: Activity, block: suspend () -> T): T {
        val started = withContext(Dispatchers.Main.immediate) { begin(activity) }
        try {
            return block()
        } finally {
            if (started != null) withContext(NonCancellable + Dispatchers.Main.immediate) { started.end() }
        }
    }

    private suspend fun begin(top: Activity): Session? {
        if (!isSdkSurface(top) || top.isFinishing) return null
        val (surfaces, host) = layers(top)
        if (host == null || host.isFinishing || host.isDestroyed) {
            Log.debug("ProviderUiCover: no host Activity under ${top.javaClass.simpleName}; purchase runs uncovered")
            return null
        }
        session?.end()
        // One frame first, so the picture shows the CTA's "Processing..." state the tap just set.
        top.window?.decorView?.let { awaitDrawn(it) }
        val picture = suspendCancellableCoroutine<Bitmap?> { cont -> capture(top) { if (cont.isActive) cont.resume(it) } }
        if (top.isFinishing || host.isFinishing) return null
        val s = Session(surfaces, host)
        session = s
        s.show(picture)
        return s
    }

    /** One covered purchase: the hidden surfaces (with what to restore) and the cover. */
    internal class Session(surfaces: List<Activity>, host: Activity) {
        private class Hidden(val activity: WeakReference<Activity>, val contentVisibility: Int, val addedNotTouchable: Boolean, val a11y: Int)

        private val hidden = surfaces.map { a ->
            val attrs = a.window.attributes
            Hidden(
                WeakReference(a), a.contentView()?.visibility ?: android.view.View.VISIBLE,
                attrs.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE == 0,
                a.window.decorView.importantForAccessibility,
            )
        }
        private val host = WeakReference(host)
        internal var cover: Dialog? = null
            private set
        private var ended = false

        suspend fun show(picture: Bitmap?) {
            val host = host.get() ?: return
            if (picture != null) {
                cover = try {
                    coverDialog(host, picture).also { it.show() }
                } catch (t: Throwable) {
                    Log.warning("ProviderUiCover: cover not shown: ${t.message}")
                    null
                }
                // The cover must be on screen before the surfaces vanish, or the host flashes through.
                cover?.window?.decorView?.let { awaitDrawn(it) }
            }
            if (ended) return
            hidden.forEach { h ->
                h.activity.get()?.window?.let { w ->
                    // The CONTENT goes invisible, not the window: a window at alpha 0 cannot hold key focus, and a key
                    // event with no focused window is an ANR ("Application does not have a focused window").
                    h.activity.get()?.contentView()?.visibility = android.view.View.INVISIBLE
                    w.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                    // Invisible, so not read out either: TalkBack reaches the provider's dialog instead.
                    w.decorView.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                }
            }
        }

        fun end() {
            if (ended) return
            ended = true
            if (session === this) session = null
            restoreSurfaces()
            val c = cover ?: return
            cover = null
            // Shown again first, then the cover goes on the next frames, so nothing flickers.
            val decor = hidden.firstOrNull()?.activity?.get()?.window?.decorView
            val dismiss = Runnable { dismissQuietly(c) }
            if (decor != null && decor.isAttachedToWindow) decor.postDelayed(dismiss, COVER_HOLD_MS) else dismiss.run()
        }

        /** An SDK surface or the host is going away mid-purchase: drop everything now. */
        fun onFinishing(activity: Activity) {
            val involved = activity === host.get() || hidden.any { it.activity.get() === activity }
            if (!involved || ended) return
            ended = true
            if (session === this) session = null
            restoreSurfaces()
            cover?.let { dismissQuietly(it) }
            cover = null
        }

        private fun restoreSurfaces() {
            hidden.forEach { h ->
                val w = h.activity.get()?.window ?: return@forEach
                h.activity.get()?.contentView()?.visibility = h.contentVisibility
                if (h.addedNotTouchable) w.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                w.decorView.importantForAccessibility = h.a11y
            }
        }

        private fun dismissQuietly(d: Dialog) {
            try {
                if (d.isShowing) d.dismiss()
            } catch (t: Throwable) {
                // The host already went away with its window.
            }
        }
    }

    /** The surface's own content (a Compose surface's ComposeView); the window and its decor stay up. */
    private fun Activity.contentView(): android.view.View? = window?.decorView?.findViewById(android.R.id.content)

    private const val COVER_HOLD_MS = 48L
    private const val DRAW_WAIT_MS = 120L

    private fun coverDialog(host: Activity, picture: Bitmap): Dialog {
        val image = ImageView(host).apply {
            scaleType = ImageView.ScaleType.MATRIX // the capture is the surface's window, pixel for pixel, at 0,0
            setImageBitmap(picture)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        return Dialog(host, android.R.style.Theme_Translucent_NoTitleBar).apply {
            setOwnerActivity(host)
            setCancelable(false)
            setCanceledOnTouchOutside(false)
            setContentView(image, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setWindowAnimations(0)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    attributes = attributes.apply {
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) setDecorFitsSystemWindows(false)
                decorView.setPadding(0, 0, 0, 0)
            }
        }
    }

    /** Resumes once [view] has drawn a frame (or after a short bound, so a purchase never waits on it). */
    private suspend fun awaitDrawn(view: android.view.View) = suspendCancellableCoroutine<Unit> { cont ->
        val handler = Handler(Looper.getMainLooper())
        var listener: ViewTreeObserver.OnDrawListener? = null
        val finish = Runnable {
            listener?.let { l -> view.post { runCatching { view.viewTreeObserver.removeOnDrawListener(l) } } }
            if (cont.isActive) cont.resume(Unit)
        }
        listener = ViewTreeObserver.OnDrawListener { handler.postDelayed(finish, COVER_HOLD_MS) }
        runCatching { view.viewTreeObserver.addOnDrawListener(listener) }
        handler.postDelayed(finish, DRAW_WAIT_MS)
    }
}
