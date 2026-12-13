package ai.appdna.sdk.onboarding

import ai.appdna.sdk.events.EventTracker
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ai.appdna.sdk.IdentityManager
import ai.appdna.sdk.storage.LocalStorage
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * SPEC-571 (#2864) — a `sign_in` press through the real parser and the real flow host: the app is asked once, and the
 * flow closes (host took it), opens the named in-flow step, or ends as a dismiss. Nothing on the step is required.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SignInActionHostTest {

    @get:Rule
    val compose = createComposeRule()

    private fun flow(actionValue: String?) = OnboardingConfigParser.parseFlowForTest(
        "f",
        mapOf(
            "id" to "f", "name" to "f", "version" to 1, "settings" to emptyMap<String, Any>(),
            "steps" to listOf(
                mapOf("id" to "welcome", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h", "type" to "heading", "text" to "Welcome screen"),
                    // A required field the press must NOT be held by: the user has not done anything here.
                    mapOf("id" to "name", "type" to "input_text", "field_id" to "nickname", "field_required" to true),
                    mapOf("id" to "start", "type" to "button", "text" to "Get started", "action" to "next"),
                    buildMap<String, Any> {
                        put("id", "have_account"); put("type", "button"); put("text", "I already have an account")
                        put("action", "sign_in"); put("variant", "text")
                        if (actionValue != null) put("action_value", actionValue)
                    },
                )),
                mapOf("id" to "name_step", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h2", "type" to "heading", "text" to "Name screen"),
                )),
                mapOf("id" to "sign_in", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h3", "type" to "heading", "text" to "In-flow sign-in screen"),
                )),
            ),
        ),
    )

    private class Host(val answer: Boolean) : AppDNAOnboardingDelegate {
        val asked = mutableListOf<Pair<String, String>>()
        override suspend fun onSignInRequested(flowId: String, stepId: String): Boolean {
            asked += flowId to stepId
            return answer
        }
    }

    private data class Run(val exits: MutableList<Triple<String, Int, Boolean>> = mutableListOf(),
                           val dismissals: MutableList<Pair<String, Int>> = mutableListOf(),
                           val events: MutableList<Pair<String, Map<String, Any>?>> = mutableListOf())

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun press(flow: OnboardingFlowConfig, delegate: AppDNAOnboardingDelegate?, taps: Int = 1): Run {
        val run = Run()
        // The REAL tracker; its trigger sink sees every event it is handed (consent or not).
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val tracker = EventTracker(IdentityManager(LocalStorage(ctx)), "1.0", "sandbox")
        tracker.triggerSink = { name, props -> run.events += name to props }
        compose.setContent {
            OnboardingFlowHost(
                flow = flow, viewModel = null, delegate = delegate, eventTracker = tracker,
                onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                onFlowCompleted = {}, onFlowDismissed = { id, i -> run.dismissals += id to i },
                onSignInExit = { id, i, took -> run.exits += Triple(id, i, took) },
            )
        }
        compose.waitForIdle()
        repeat(taps) { compose.onNodeWithText("I already have an account").performClick() }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
        return run
    }

    private fun Run.signInEvents() = events.filter { it.first == SignInRequest.EVENT_NAME }

    @Test
    fun `the app takes it - the flow closes as the app's sign-in, once, with nothing required`() {
        val host = Host(true)
        val run = press(flow("sign_in"), host, taps = 2)
        assertEquals(listOf("f" to "welcome"), host.asked)
        assertEquals(listOf(Triple("welcome", 0, true)), run.exits)
        assertEquals(emptyList<Pair<String, Int>>(), run.dismissals)
        val ev = run.signInEvents().single().second!!
        assertEquals("host", ev["outcome"]); assertEquals("have_account", ev["block_id"]); assertEquals("welcome", ev["step_id"])
        assertFalse("nothing was completed", run.events.any { it.first == "onboarding_step_completed" })
    }

    @Test
    fun `the app declines - the in-flow sign-in step opens`() {
        val host = Host(false)
        val run = press(flow("sign_in"), host)
        assertEquals(1, host.asked.size)
        assertTrue(exists("In-flow sign-in screen"))
        assertFalse(exists("Name screen"))
        assertEquals(emptyList<Triple<String, Int, Boolean>>(), run.exits)
        assertEquals("step", run.signInEvents().single().second!!["outcome"])
    }

    @Test
    fun `the app declines and no step is named - the flow ends as a dismiss`() {
        val run = press(flow(null), Host(false))
        assertEquals(listOf(Triple("welcome", 0, false)), run.exits)
        assertEquals("dismissed", run.signInEvents().single().second!!["outcome"])
    }

    @Test
    fun `no delegate - the flow ends as a dismiss and never opens the in-flow step`() {
        val run = press(flow("sign_in"), null)
        assertEquals(listOf(Triple("welcome", 0, false)), run.exits)
        assertFalse(exists("In-flow sign-in screen"))
        assertEquals("dismissed", run.signInEvents().single().second!!["outcome"])
    }

    @Test
    fun `RED CONTROL a host that does not implement the method is a decline, never a walk into onboarding`() {
        val run = press(flow("sign_in"), object : AppDNAOnboardingDelegate {})
        assertFalse("the #2864 defect: the link walked into the name step", exists("Name screen"))
        assertTrue(exists("In-flow sign-in screen"))
        assertEquals(emptyList<Triple<String, Int, Boolean>>(), run.exits)
    }
}
