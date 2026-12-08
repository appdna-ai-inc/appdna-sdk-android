package ai.appdna.sdk

import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.OnboardingFlowHost
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallScreen
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Full-flow rebuild walk (opt-in): each `<KEY>.json` in `APPDNA_FLOWS_DIR` is `{ surface, device }`, where `device` is the
 * DEVICE copy the console's sync writes for a hand-authored onboarding flow or paywall. A flow is drawn once per step by the
 * production `OnboardingFlowHost` opened at that step (its view model's `currentIndex`), so the progress bar, back chevron
 * and chrome are what a user who walked there sees: `<dir>/android/<KEY>-<NN>.png`. A paywall is `<dir>/android/<KEY>.png`.
 * One parameter per frame. Skips when the directory is absent. Synthetic content only.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// h860dp: Robolectric keeps 56dp of the screen for its system bars, so this is an 804dp window, the window a 393x852
// gesture-navigation phone gives an app (852 less a 24dp status bar and a 24dp gesture bar). h852dp gave 796dp, 8dp short,
// so a step that fits a real phone by a few dp drew its copy under the pinned CTA (PinnedBottomZoneOverflowRenderTest).
@Config(sdk = [34], qualifiers = "w393dp-h860dp-xxhdpi")
class FlowsWalkRenderTest(private val key: String, private val step: Int) {
    companion object {
        private val DIR: File? = System.getenv("APPDNA_FLOWS_DIR")?.let { File(it) }?.takeIf { it.isDirectory }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}-{1}")
        fun frames(): List<Array<Any>> {
            val d = DIR ?: return listOf(arrayOf("none", -1))
            return d.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }.flatMap { f ->
                val o = JSONObject(f.readText())
                val key = f.name.removeSuffix(".json")
                if (o.optString("surface") == "onboarding") {
                    val n = o.getJSONObject("device").optJSONArray("steps")?.length() ?: 0
                    (0 until n).map { arrayOf<Any>(key, it) }
                } else listOf(arrayOf<Any>(key, -1))
            }
        }
    }

    @get:Rule val compose = createComposeRule()


    @Before fun enableCapture() { System.setProperty("roborazzi.test.record", "true") }

    /**
     * The JVM has no network, so a remote photo would draw as its placeholder. When `<dir>/img/images.json` maps
     * each URL the frames use to a local copy of the same image, every image request for that URL is served from
     * the file instead: through the SDK's own loader (`AppDNAImageLoader`, used by `NetworkImage`) and Coil's default
     * singleton (a bare `AsyncImage`). Same bytes as the console and iOS columns draw. The crossfade is off
     * for these requests: it is timed by the system clock, which Robolectric holds still, so the frame would catch it at
     * alpha 0; and the bitmap is a software one, which the JVM's native canvas can draw (a hardware bitmap draws black).
     */
    @Before fun serveImagesLocally() {
        val manifest = dir?.let { File(it, "img/images.json") }?.takeIf { it.exists() } ?: return
        val json = JSONObject(manifest.readText())
        val map = json.keys().asSequence().associateWith { File(json.getString(it)) }
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val local = object : coil.intercept.Interceptor {
            override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult {
                val file = (chain.request.data as? String)?.let { map[it] }
                return if (file != null && file.exists()) chain.proceed(chain.request.newBuilder().data(file).crossfade(false).allowHardware(false).build()) else chain.proceed(chain.request)
            }
        }
        val loader = coil.ImageLoader.Builder(context)
            .components { add(local) }
            .dispatcher(kotlinx.coroutines.Dispatchers.Unconfined)
            .build()
        coil.Coil.setImageLoader(loader)
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, loader)
    }

    private val defaultLocale: java.util.Locale = java.util.Locale.getDefault()
    @org.junit.After fun restoreLocale() { java.util.Locale.setDefault(defaultLocale) }

    @org.junit.After fun restoreImageLoaders() {
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, null)
        coil.Coil.reset()
    }

    private val dir: File? = System.getenv("APPDNA_FLOWS_DIR")?.let { File(it) }?.takeIf { it.isDirectory }

    private fun toAny(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> v.keys().asSequence().mapNotNull { k -> toAny(v.get(k))?.let { k to it } }.toMap()
        is JSONArray -> (0 until v.length()).mapNotNull { toAny(v.get(it)) }
        else -> v
    }

    @Suppress("UNCHECKED_CAST")
    @Test fun frame() {
        assumeTrue("no APPDNA_FLOWS_DIR", dir != null && key != "none")
        val o = JSONObject(File(dir, "$key.json").readText())
        val surface = o.getString("surface")
        val device = toAny(o.getJSONObject("device")) as Map<String, Any>
        // The original app's region, when the walk file names one. A date wheel orders its columns as the device locale
        // writes a date (shared fixture date_wheel_model), and Robolectric's default locale is en-US, so without this
        // every flow drew month/day/year, whatever region the original was shot in. The step's own entry in the
        // harness-only `android_locale_by_step` map wins (one English locale cannot give both day/month/year and an
        // upper-case "PM", so a flow can need two); else the top-level `locale` (`"en_GB"`), the key the iOS
        // FlowsWalkTests reads; else the default. Restored after each frame.
        val stepId = if (step >= 0) (device["steps"] as? List<*>)?.getOrNull(step)?.let { (it as? Map<*, *>)?.get("id") as? String } else null
        (stepId?.let { o.optJSONObject("android_locale_by_step")?.optString(it) }?.takeIf { it.isNotBlank() }
            ?: o.optString("locale").takeIf { it.isNotBlank() })?.let {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag(it.replace('_', '-')))
        }
        // The frame clock is driven by hand: an idle wait must not run it past a step's auto_advance.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(background = Color.White)) {
                when (surface) {
                    "paywall" -> {
                        val cfg = PaywallConfigParser.parseSinglePaywall(key, device) ?: error("$key: paywall did not parse")
                        val p = ai.appdna.sdk.core.ResolvedSurfacePresentation.resolve(cfg.layout.presentation, dismissible = cfg.dismiss?.allowed ?: true)
                        ai.appdna.sdk.core.PresentedSurface(presentation = p, greedy = true,
                            fill = cfg.layout.background?.color?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) } ?: Color.White, onDismiss = {}) {
                            PaywallScreen(config = cfg, onPlanSelected = { _, _ -> }, onRestore = {}, onDismiss = {})
                        }
                    }
                    "onboarding" -> {
                        val flow = OnboardingConfigParser.parseFlowForTest(key, device)
                        // Opened at step N as a user who walked there: the steps before it are the back history, so the back
                        // control draws (iOS FlowsWalkTests seeds the same through `initialStepIndex`). Without it the
                        // host correctly showed no back on any step after the first, because nothing was behind it.
                        val vm = ai.appdna.sdk.onboarding.OnboardingViewModel().also { m ->
                            m.currentIndex.intValue = step
                            m.navigationHistory.addAll(flow.steps.take(step).map { it.id })
                        }
                        OnboardingFlowHost(flow = flow, viewModel = vm, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                            onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                    }
                    else -> error("$key: unknown surface $surface")
                }
            }
        }
        // 1.2 s: long enough for entry animations, shorter than the shortest auto_advance (1.5 s) in a rebuilt flow, so an
        // auto-advancing step is captured as itself, not as the step after it.
        compose.mainClock.advanceTimeBy(1_200)
        // Photos decode off the main thread in real time: give them real time to land (the frame clock stays put).
        repeat(10) { Thread.sleep(150); compose.mainClock.advanceTimeByFrame() }
        compose.waitForIdle()
        val name = if (step >= 0) "%s-%02d".format(key, step + 1) else key
        val out = File(dir, "android/$name.png")
        out.parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(out.path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        println("[flows10] wrote ${out.path}")
    }
}
