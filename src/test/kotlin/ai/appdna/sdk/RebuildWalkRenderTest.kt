package ai.appdna.sdk

import ai.appdna.sdk.feedback.SurveyConfig
import ai.appdna.sdk.feedback.SurveyScreen
import ai.appdna.sdk.messages.InAppMessageView
import ai.appdna.sdk.messages.MessageConfigParser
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * coverage-3 "rebuild 10 real screens" walk (opt-in): each `<KEY>.json` in `APPDNA_REBUILD_DIR` is `{ surface, device }`,
 * where `device` is the DEVICE copy the console's sync writes for that artifact (`buildPaywallConfig` /
 * `buildMessageConfig` / `buildSurveyConfig` / the onboarding sync). It is parsed by the production parser and drawn by
 * the production composable in a 393x852 dp frame, and the frame is written to `<dir>/android/<KEY>.png`. Skips when the
 * directory or the key is absent. Synthetic content only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class RebuildWalkRenderTest {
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

    @org.junit.After fun restoreImageLoaders() {
        ai.appdna.sdk.core.AppDNAImageLoader::class.java.getDeclaredField("instance").apply { isAccessible = true }
            .set(ai.appdna.sdk.core.AppDNAImageLoader, null)
        coil.Coil.reset()
    }

    private val dir: File? = System.getenv("APPDNA_REBUILD_DIR")?.let { File(it) }?.takeIf { it.isDirectory }

    private fun toAny(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> v.keys().asSequence().mapNotNull { k -> toAny(v.get(k))?.let { k to it } }.toMap()
        is JSONArray -> (0 until v.length()).mapNotNull { toAny(v.get(it)) }
        else -> v
    }

    @Suppress("UNCHECKED_CAST")
    private fun walk(key: String) {
        assumeTrue("no APPDNA_REBUILD_DIR", dir != null)
        val f = File(dir, "$key.json")
        assumeTrue("no $key.json", f.exists())
        val o = JSONObject(f.readText())
        val surface = o.getString("surface")
        val device = toAny(o.getJSONObject("device")) as Map<String, Any>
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
                    "message" -> {
                        val cfg = MessageConfigParser.parseSingleMessage(device) ?: error("$key: message did not parse")
                        InAppMessageView(config = cfg, onCTATap = {}, onDismiss = {}, isDark = false)
                    }
                    "survey" -> {
                        val cfg = SurveyConfig.fromMap(device) ?: error("$key: survey did not parse")
                        SurveyScreen(config = cfg, onComplete = {}, onDismiss = {}, isDark = false)
                    }
                    "onboarding" -> {
                        val flow = OnboardingConfigParser.parseFlowForTest(key, device)
                        OnboardingFlowHost(flow = flow, onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> },
                            onStepSkipped = { _, _ -> }, onFlowCompleted = {}, onFlowDismissed = { _, _ -> })
                    }
                    else -> error("$key: unknown surface $surface")
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        val out = File(dir, "android/$key.png")
        out.parentFile?.mkdirs()
        compose.onRoot().captureRoboImage(out.path, roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record))
        println("[rebuild] wrote ${out.path}")
    }

    @Test fun p1() = walk("P1")
    @Test fun p2() = walk("P2")
    @Test fun p3() = walk("P3")
    @Test fun m1() = walk("M1")
    @Test fun m2() = walk("M2")
    @Test fun m3() = walk("M3")
    @Test fun s1() = walk("S1")
    @Test fun s2() = walk("S2")
    @Test fun o1() = walk("O1")
    @Test fun o2() = walk("O2")
}
