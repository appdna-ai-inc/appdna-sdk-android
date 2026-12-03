package ai.appdna.sdk.onboarding

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * #2909 — through the real parser and the real flow host: a social press is never held by the step's required fields,
 * and the step does not move until the host says the user is signed in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AuthAdvanceHostTest {

    @get:Rule
    val compose = createComposeRule()

    private val flow = OnboardingConfigParser.parseFlowForTest(
        "f",
        mapOf(
            "id" to "f", "name" to "f", "version" to 1, "settings" to emptyMap<String, Any>(),
            "steps" to listOf(
                mapOf("id" to "sign_in", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h", "type" to "heading", "text" to "Sign in screen"),
                    mapOf("id" to "name", "type" to "input_text", "field_id" to "nickname", "field_required" to true),
                    mapOf("id" to "email", "type" to "input_email", "field_id" to "email", "field_required" to true),
                    mapOf("id" to "social", "type" to "social_login", "providers" to listOf(
                        mapOf("type" to "google", "label" to "Continue with Google"),
                        mapOf("type" to "email", "label" to "Continue with Email"),
                    )),
                    mapOf("id" to "go", "type" to "button", "text" to "Sign in now", "action" to "login"),
                )),
                mapOf("id" to "plain", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h2", "type" to "heading", "text" to "Second screen"),
                )),
            ),
        ),
    )

    private val plainFlow = OnboardingConfigParser.parseFlowForTest(
        "p",
        mapOf(
            "id" to "p", "name" to "p", "version" to 1, "settings" to emptyMap<String, Any>(),
            "steps" to listOf(
                mapOf("id" to "a", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "go", "type" to "button", "text" to "Continue", "action" to "next"),
                )),
                mapOf("id" to "b", "type" to "custom", "content_blocks" to listOf(
                    mapOf("id" to "h2", "type" to "heading", "text" to "Second screen"),
                )),
            ),
        ),
    )

    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** Shows [flow], taps [label], returns the actions the host's hook saw. */
    private class Answering(val answer: StepAdvanceResult) : AppDNAOnboardingDelegate {
        val actions = mutableListOf<Any?>()
        override suspend fun onBeforeStepAdvance(
            flowId: String, fromStepId: String, stepIndex: Int, stepType: String,
            responses: Map<String, Any>, stepData: Map<String, Any>?,
        ): StepAdvanceResult { actions += stepData?.get("action"); return answer }
    }

    private fun tap(flow: OnboardingFlowConfig, label: String, delegate: AppDNAOnboardingDelegate) {
        compose.setContent {
            OnboardingFlowHost(
                flow = flow, viewModel = null, delegate = delegate,
                onStepViewed = { _, _ -> }, onStepCompleted = { _, _, _ -> }, onStepSkipped = { _, _ -> },
                onFlowCompleted = {}, onFlowDismissed = { _, _ -> },
            )
        }
        compose.waitForIdle()
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    @Test
    fun `a social press reaches the host with every required field empty, and a refusal stays`() {
        val host = Answering(StepAdvanceResult.Block("Cancelled"))
        tap(flow, "Continue with Google", host)
        assertEquals(listOf<Any?>("social_login"), host.actions)
        assertTrue(exists("Sign in screen"))
        assertFalse(exists("Second screen"))
    }

    @Test
    fun `RED CONTROL the sign-in button is still held by the same empty fields`() {
        val host = Answering(StepAdvanceResult.Proceed)
        tap(flow, "Sign in now", host)
        assertEquals("the gate refuses before the host is asked", emptyList<Any?>(), host.actions)
        assertTrue(exists("Sign in screen"))
    }

    @Test
    fun `the email provider is held by the required fields, both of its actions`() {
        val host = Answering(StepAdvanceResult.Proceed)
        tap(flow, "Continue with Email", host)
        assertEquals(emptyList<Any?>(), host.actions)
        assertTrue(exists("Sign in screen"))
    }

    @Test
    fun `a host that does not implement the hook never advances a social press`() {
        tap(flow, "Continue with Google", object : AppDNAOnboardingDelegate {})
        assertTrue(exists("Sign in screen"))
        assertFalse(exists("Second screen"))
        assertTrue("the user is told", exists(AuthAdvanceGuard.MESSAGE))
    }

    @Test
    fun `the host's own yes advances`() {
        tap(flow, "Continue with Google", Answering(StepAdvanceResult.Proceed))
        assertTrue(exists("Second screen"))
    }

    @Test
    fun `a host that does not implement the hook still advances an ordinary step`() {
        tap(plainFlow, "Continue", object : AppDNAOnboardingDelegate {})
        assertTrue(exists("Second screen"))
    }
}
