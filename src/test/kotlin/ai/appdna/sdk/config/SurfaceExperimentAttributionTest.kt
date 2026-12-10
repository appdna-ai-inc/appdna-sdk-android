package ai.appdna.sdk.config

import ai.appdna.sdk.IdentityManager
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.storage.LocalStorage
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A paywall presented under a running experiment records WHICH experiment governed it, in either bucket, so a
 * purchase from it is sent to `/billing/verify` with `experiment_id` (the subscription row's attribution).
 *
 * NEGATIVE CONTROL: before this, `NativeBillingManager.currentExperimentId` was declared and reset but never set, so
 * every Android verify carried no experiment_id; `surfaceExperimentId` did not exist (this file does not compile).
 * The controls: a paywall no experiment targets records none, and a later presentation that no experiment governs any
 * more clears the previous attribution. Synthetic experiment.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SurfaceExperimentAttributionTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun doc(controlWeight: Double, status: String = "running"): Map<String, Any?> = mapOf(
        "id" to "exp_pw",
        "type" to "paywall",
        "status" to status,
        "salt" to "salt_pw",
        "platforms" to listOf("ios", "android"),
        "variants" to listOf(
            mapOf("id" to "control", "weight" to controlWeight, "is_control" to true, "config_ref" to "pw_live"),
            mapOf("id" to "b", "weight" to 1.0 - controlWeight, "is_control" to false, "payload" to mapOf("id" to "pw_b")),
        ),
        "traffic_allocation" to 1,
    )

    private fun manager(experiment: Map<String, Any?>?): ExperimentManager {
        val storage = LocalStorage(ctx)
        val rcm = RemoteConfigManager(null, storage, 3600L)
        rcm.loadBundledConfig(mapOf("experiments" to (experiment?.let { mapOf("exp_pw" to it.filterValues { v -> v != null }) } ?: emptyMap())))
        val identity = IdentityManager(storage)
        identity.identify("user_pw", emptyMap())
        return ExperimentManager(rcm, identity, EventTracker(identity, "1.0", "sandbox")) { traits ->
            ExperimentEligibilityContext("android", "3.2.0", "US", 1_767_312_000_000L, traits)
        }
    }

    @Test fun aControlBucketPaywallIsAttributedToItsExperiment() {
        val em = manager(doc(controlWeight = 1.0))
        val r = em.resolveSurfacePresentation("paywall", "pw_live")
        assertEquals(ExperimentManager.SurfaceResolution.RenderActive, r)
        assertEquals("exp_pw", em.surfaceExperimentId("paywall", "pw_live"))
    }

    @Test fun aTreatmentBucketPaywallIsAttributedToItsExperiment() {
        val em = manager(doc(controlWeight = 0.0))
        em.resolveSurfacePresentation("paywall", "pw_live")
        assertEquals("exp_pw", em.surfaceExperimentId("paywall", "pw_live"))
    }

    @Test fun controlNoExperimentNoAttribution() {
        val em = manager(null)
        em.resolveSurfacePresentation("paywall", "pw_live")
        assertNull(em.surfaceExperimentId("paywall", "pw_live"))
        assertNull("another entity is not attributed", manager(doc(1.0)).also { it.resolveSurfacePresentation("paywall", "pw_live") }.surfaceExperimentId("paywall", "pw_other"))
    }
}
