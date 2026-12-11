package ai.appdna.sdk.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * One press leaves one step, through the real parser, the real renderer and the real flow host. Taps fire the button's
 * own click action, so a second tap reaches it however fast it follows the first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SingleAdvanceHostTest {

    @get:Rule
    val compose = createComposeRule()

    private val viewed = mutableListOf<String>()
    private val completed = mutableListOf<String>()
    private val completedData = mutableListOf<Map<String, Any>?>()
    private var flowCompletions = 0
    private var finalResponses: Map<String, Any>? = null
    /** The thread each completion was applied on: a webhook's answer must be folded in on the main thread. */
    private val completedThreads = mutableListOf<String>()

    private fun heading(id: String, text: String) = mapOf<String, Any>("id" to id, "type" to "heading", "text" to text)
    private fun screen(id: String, text: String) = mapOf<String, Any>(
        "id" to id, "type" to "custom", "content_blocks" to listOf(heading("h_$id", text), mapOf("id" to "c_$id", "type" to "button", "text" to "Go $id", "action" to "next")),
    )

    private fun flow(vararg after: Map<String, Any>, extra: Map<String, Any> = emptyMap(), settings: Map<String, Any> = emptyMap(), before: List<Map<String, Any>> = emptyList()) =
        OnboardingConfigParser.parseFlowForTest(
            "f",
            mapOf(
                "id" to "f", "name" to "f", "version" to 1, "settings" to settings,
                "steps" to before + listOf(
                    mapOf<String, Any>("id" to "signup", "type" to "custom", "content_blocks" to listOf(
                        heading("h", "Sign up"),
                        mapOf("id" to "s", "type" to "social_login", "providers" to listOf(
                            mapOf("type" to "google", "label" to "With Google"), mapOf("type" to "email", "label" to "With email"),
                        )),
                        mapOf("id" to "login", "type" to "button", "text" to "Log in", "action" to "login"),
                        mapOf("id" to "go", "type" to "button", "text" to "Continue", "action" to "next"),
                    )) + extra,
                ) + after,
            ),
        )

    private val three get() = flow(screen("form", "Account form"), screen("goals", "Goals"))

    /** Answers each action from [answers]; an action with a [gates] entry waits for it. */
    private class Host(val answers: (String?) -> StepAdvanceResult) : AppDNAOnboardingDelegate {
        val actions = mutableListOf<String?>()
        val gates = mutableMapOf<String?, CompletableDeferred<StepAdvanceResult>>()
        override suspend fun onBeforeStepAdvance(
            flowId: String, fromStepId: String, stepIndex: Int, stepType: String,
            responses: Map<String, Any>, stepData: Map<String, Any>?,
        ): StepAdvanceResult {
            val a = stepData?.get("action") as? String
            actions += a
            return gates[a]?.await() ?: answers(a)
        }
    }

    private fun show(flow: OnboardingFlowConfig, delegate: AppDNAOnboardingDelegate?) {
        compose.setContent {
            OnboardingFlowHost(
                flow = flow, viewModel = null, delegate = delegate,
                onStepViewed = { id, _ -> viewed += id },
                onStepCompleted = { id, _, data -> completed += id; completedData += data; completedThreads += if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) "main" else Thread.currentThread().name },
                onStepSkipped = { _, _ -> }, onFlowCompleted = { flowCompletions++; finalResponses = it }, onFlowDismissed = { _, _ -> },
            )
        }
        settle()
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    private fun fire(label: String) { compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick) }
    private fun tap(label: String) { fire(label); settle() }
    private fun exists(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `an email tap leaves one step, and the host still hears both actions`() {
        val host = Host { StepAdvanceResult.Proceed }
        show(three, host)
        tap("With email")
        assertEquals(listOf<String?>("email_login", "social_login"), host.actions)
        assertTrue("the step after sign-up is on screen", exists("Account form"))
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `a slow host - an email tap leaves one step`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates["email_login"] = CompletableDeferred()
        host.gates["social_login"] = CompletableDeferred()
        show(three, host)
        tap("With email")
        assertTrue(exists("Sign up"))
        host.gates.getValue("email_login").complete(StepAdvanceResult.Proceed); settle()
        host.gates.getValue("social_login").complete(StepAdvanceResult.Proceed); settle()
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
        assertFalse("no spinner is left over the next step", exists("Processing..."))
    }

    @Test
    fun `a late email_login block does not put its error over the step that replaced its own`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates["email_login"] = CompletableDeferred()
        show(three, host)
        tap("With email")
        assertTrue("the legacy proceed moved the flow on", exists("Account form"))
        host.gates.getValue("email_login").complete(StepAdvanceResult.Block("Late refusal")); settle()
        assertFalse(exists("Late refusal"))
        assertTrue(exists("Account form"))
    }

    @Test
    fun `an answer still owed for a step already left leaves no spinner, and the next step takes a press`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates["email_login"] = CompletableDeferred()
        show(three, host)
        tap("With email")
        assertFalse(exists("Processing..."))
        tap("Go form")
        assertTrue(exists("Goals"))
        assertEquals(listOf("signup", "form"), completed)
    }

    @Test
    fun `two blocks keep the step, complete nothing, and a retry works`() {
        var answer: StepAdvanceResult = StepAdvanceResult.Block("No")
        val host = Host { answer }
        show(three, host)
        tap("With email")
        assertTrue(exists("Sign up"))
        assertEquals(emptyList<String>(), completed)
        answer = StepAdvanceResult.Proceed
        tap("With email")
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `two answers that end the flow end it once`() {
        show(flow(), Host { StepAdvanceResult.Proceed })
        tap("With email")
        assertEquals(1, flowCompletions)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `a skipTo and a proceed from one press navigate once`() {
        show(three, Host { if (it == "social_login") StepAdvanceResult.SkipTo("goals") else StepAdvanceResult.Proceed })
        tap("With email")
        assertTrue(exists("Goals"))
        assertEquals(0, flowCompletions)
    }

    @Test
    fun `a double tap on Continue asks the host once and leaves one step`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates[null] = CompletableDeferred()
        show(three, host)
        fire("Continue"); fire("Continue"); settle()
        assertEquals(listOf<String?>(null), host.actions)
        host.gates.getValue(null).complete(StepAdvanceResult.Proceed); settle()
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `a double tap on the email provider asks each action once`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates["email_login"] = CompletableDeferred()
        host.gates["social_login"] = CompletableDeferred()
        show(three, host)
        fire("With email"); fire("With email"); settle()
        assertEquals(listOf<String?>("email_login", "social_login"), host.actions)
        host.gates.values.forEach { it.complete(StepAdvanceResult.Proceed) }; settle()
        assertTrue(exists("Account form"))
    }

    @Test
    fun `two different buttons pressed while the host thinks leave one step`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates["social_login"] = CompletableDeferred()
        host.gates["login"] = CompletableDeferred()
        show(three, host)
        fire("With Google"); fire("Log in"); settle()
        host.gates.values.forEach { it.complete(StepAdvanceResult.Proceed) }; settle()
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `an auto-advance that fires while the host thinks does not combine with its answer`() {
        // On a step WITHOUT a sign-in action: a step with one never advances by itself (shared fixture
        // `step_advance/auth_step_never_advances_itself`), so the timer here is an ordinary step's.
        val host = Host { StepAdvanceResult.Proceed }
        host.gates[null] = CompletableDeferred()
        val intro = mapOf<String, Any>(
            "id" to "intro", "type" to "custom", "auto_advance_seconds" to 3,
            "content_blocks" to listOf(heading("ih", "Intro"), mapOf("id" to "ic", "type" to "button", "text" to "Start", "action" to "next")),
        )
        show(flow(screen("form", "Account form"), before = listOf(intro)), host)
        fire("Start"); settle()
        compose.mainClock.advanceTimeBy(4000); settle()
        assertTrue("the timer moved the flow", exists("Sign up"))
        host.gates.getValue(null).complete(StepAdvanceResult.Proceed); settle()
        assertTrue("the host's late answer did not move it again", exists("Sign up"))
        assertFalse(exists("Processing..."))
    }

    @Test
    fun `a sign-in step's own timer never moves it while the host thinks`() {
        val host = Host { StepAdvanceResult.Proceed }
        host.gates[null] = CompletableDeferred()
        show(flow(screen("form", "Account form"), screen("goals", "Goals"), extra = mapOf("auto_advance_seconds" to 3)), host)
        fire("Continue"); settle()
        compose.mainClock.advanceTimeBy(4000); settle()
        assertTrue("the timer did not move a sign-in step", exists("Sign up"))
        host.gates.getValue(null).complete(StepAdvanceResult.Proceed); settle()
        assertTrue("the host's answer moves it once", exists("Account form"))
        assertFalse(exists("Processing..."))
    }

    @Test
    fun `CONTROL Google asks once and leaves one step`() {
        val host = Host { StepAdvanceResult.Proceed }
        show(three, host)
        tap("With Google")
        assertEquals(listOf<String?>("social_login"), host.actions)
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `CONTROL log in leaves one step`() {
        val host = Host { StepAdvanceResult.Proceed }
        show(three, host)
        tap("Log in")
        assertEquals(listOf<String?>("login"), host.actions)
        assertEquals(listOf("signup", "form"), viewed)
    }

    @Test
    fun `CONTROL Continue leaves one step, and the next one too`() {
        show(three, Host { StepAdvanceResult.Proceed })
        tap("Continue")
        tap("Go form")
        assertEquals(listOf("signup", "form", "goals"), viewed)
        assertEquals(listOf("signup", "form"), completed)
    }

    @Test
    fun `CONTROL with no delegate an email tap stays and Continue advances`() {
        show(three, null)
        tap("With email")
        assertTrue(exists("Sign up"))
        tap("Continue")
        assertTrue(exists("Account form"))
    }

    @Test
    fun `CONTROL a host with one answer keeps it - block then proceed data`() {
        var answer: StepAdvanceResult = StepAdvanceResult.Block("Wrong password")
        show(three, Host { answer })
        tap("Log in")
        assertTrue(exists("Wrong password"))
        answer = StepAdvanceResult.ProceedWithData(mapOf("user" to "u"))
        tap("Log in")
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    /** The published sample handler's shape: it answers the actions it knows and blocks every other sign-in action. */
    private fun sample(vararg handled: String) = Host { a ->
        when (a) {
            in handled -> StepAdvanceResult.ProceedWithData(mapOf("user_id" to "u"))
            null -> StepAdvanceResult.Proceed
            else -> StepAdvanceResult.Block("Sign-in isn't available right now.")
        }
    }

    @Test
    fun `the published sample host that handles email_login signs in, with no stray error after it`() {
        val host = sample("email_login")
        show(three, host)
        tap("With email")
        assertEquals(listOf<String?>("email_login", "social_login"), host.actions)
        assertTrue(exists("Account form"))
        assertFalse("the refused legacy call shows nothing", exists("Sign-in isn't available right now."))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `a host that handles only the legacy social_login - one email tap, one advance, the account step shown`() {
        // The published sample before email_login existed: it signs email users in under social_login and blocks
        // every sign-in action it does not know, email_login included. That host must work exactly as before.
        val host = sample("social_login")
        show(three, host)
        tap("With email")
        assertEquals(listOf<String?>("email_login", "social_login"), host.actions)
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
        assertFalse("the refused email_login call shows nothing", exists("Sign-in isn't available right now."))
    }

    @Test
    fun `a legacy-only host whose social_login answers last still moves once`() {
        val host = sample("social_login")
        val legacy = CompletableDeferred<StepAdvanceResult>()
        host.gates["social_login"] = legacy
        show(three, host)
        tap("With email")
        assertTrue("email_login's refusal alone does not decide", exists("Sign up"))
        assertFalse(exists("Sign-in isn't available right now."))
        legacy.complete(StepAdvanceResult.ProceedWithData(mapOf("user_id" to "u"))); settle()
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `the published sample host that handles neither stays, and one that handles both moves once`() {
        var host = sample()
        show(three, Host { host.answers(it) })
        tap("With email")
        assertTrue(exists("Sign up"))
        assertTrue(exists("Sign-in isn't available right now."))
        host = sample("email_login", "social_login")
        tap("With email")
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `the legacy proceed drives over an email_login refusal, once, whichever answers first`() {
        val host = Host { if (it == "email_login") StepAdvanceResult.Block("Wrong password") else StepAdvanceResult.Proceed }
        val gate = CompletableDeferred<StepAdvanceResult>()
        host.gates["email_login"] = gate
        show(three, host)
        tap("With email")
        assertTrue(exists("Account form"))
        gate.complete(StepAdvanceResult.Block("Wrong password")); settle()
        assertFalse(exists("Wrong password"))
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `two stays keep the step`() {
        show(three, Host { StepAdvanceResult.Stay("Check your inbox") })
        tap("With email")
        assertTrue(exists("Sign up"))
        assertEquals(emptyList<String>(), completed)
    }

    @Test
    fun `a legacy refusal does not wait for an email_login call that never returns, and a retry works`() {
        var answer: StepAdvanceResult = StepAdvanceResult.Block("Wrong password")
        val host = Host { answer }
        host.gates["email_login"] = CompletableDeferred()
        show(three, host)
        tap("With email")
        assertTrue(exists("Wrong password"))
        assertFalse(exists("Processing..."))
        answer = StepAdvanceResult.Proceed
        tap("With email")
        assertTrue(exists("Account form"))
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `an unhandled email_login leaves the decision to the legacy answer`() {
        val unhandled = StepAdvanceResult.ProceedWithData(mapOf("__appdna_unhandled" to true))
        show(three, Host { if (it == "email_login") unhandled else StepAdvanceResult.Block("Legacy says no") })
        tap("With email")
        assertTrue(exists("Sign up"))
        assertTrue(exists("Legacy says no"))
    }

    @Test
    fun `a host that handles only email_login (legacy unhandled) still signs in, once`() {
        val unhandled = StepAdvanceResult.ProceedWithData(mapOf("__appdna_unhandled" to true))
        show(three, Host { if (it == "social_login") unhandled else StepAdvanceResult.Proceed })
        tap("With email")
        assertEquals(listOf("signup", "form"), viewed)
        assertEquals(listOf("signup"), completed)
    }

    @Test
    fun `the legacy proceedWithData is the data that is kept`() {
        show(flow(), Host { StepAdvanceResult.ProceedWithData(mapOf("by" to (it ?: ""))) })
        tap("With email")
        assertEquals("social_login", completedData.single()?.get("action"))
        assertEquals("social_login", (finalResponses?.get("signup") as? Map<*, *>)?.get("by"))
    }

    @Test
    fun `a webhook step with no delegate answers an email tap - both posts, one step (the email provider carries no credential)`() {
        ai.appdna.sdk.network.TestHttpServer { _, _ -> 200 to """{"action":"proceed"}""" }.use {
            show(flow(screen("form", "Account form"), screen("goals", "Goals"), extra = mapOf("hook" to mapOf("enabled" to true, "webhook_url" to it.baseUrl + "/h"))), null)
            tap("With email")
            compose.waitUntil(10_000) { it.requests.size >= 2 }
            Thread.sleep(500)
            assertEquals(2, it.requests.size)
            compose.waitUntil(10_000) { exists("Account form") }
            assertFalse("one step, not two", exists("Goals"))
        }
    }

    @Test
    fun `CONTROL a webhook step with no delegate refuses a credential-carrying sign-in and posts nothing`() {
        ai.appdna.sdk.network.TestHttpServer { _, _ -> 200 to """{"action":"proceed"}""" }.use {
            show(flow(screen("form", "Account form"), extra = mapOf("hook" to mapOf("enabled" to true, "webhook_url" to it.baseUrl + "/h"))), null)
            fire("Log in")
            Thread.sleep(500)
            assertEquals(0, it.requests.size)
            assertTrue(exists("Sign up"))
        }
    }

    @Test
    fun `a webhook answer is applied on the main thread, so both answers of an email tap are folded in one at a time`() {
        // Folded in off the main thread, the two answers of one email tap raced each other (and Compose state), and the
        // press could move the flow twice: which of them won depended on timing, so this asserts the thread itself.
        ai.appdna.sdk.network.TestHttpServer { _, _ -> 200 to """{"action":"proceed"}""" }.use {
            show(flow(screen("form", "Account form"), screen("goals", "Goals"), extra = mapOf("hook" to mapOf("enabled" to true, "webhook_url" to it.baseUrl + "/h"))), null)
            tap("With email")
            compose.waitUntil(10_000) { it.requests.size >= 2 }
            Thread.sleep(500)
            // `exists` reads the tree, which runs the main looper; an answer folded in on the main thread is applied there.
            compose.waitUntil(10_000) { exists("Account form") || exists("Goals") }
            settle()
            assertEquals("applied on the main thread", listOf("main"), completedThreads.distinct())
            assertEquals(listOf("signup"), completed)
            assertTrue(exists("Account form"))
            assertFalse("one step, not two", exists("Goals"))
        }
    }

    @Test
    fun `a webhook step posts once for a double tap and leaves one step`() {
        val release = java.util.concurrent.CountDownLatch(1)
        val server = ai.appdna.sdk.network.TestHttpServer { _, _ -> release.await(20, java.util.concurrent.TimeUnit.SECONDS); 200 to """{"action":"proceed"}""" }
        server.use {
            show(flow(screen("form", "Account form"), screen("goals", "Goals"), extra = mapOf("hook" to mapOf("enabled" to true, "webhook_url" to it.baseUrl + "/h"))), null)
            fire("Continue"); fire("Continue")
            compose.waitUntil(10_000) { it.requests.isNotEmpty() }
            Thread.sleep(500)
            assertEquals(1, it.requests.size)
            release.countDown()
            compose.waitUntil(10_000) { exists("Account form") }
            settle()
            assertTrue(exists("Account form"))
            assertEquals(listOf("signup"), completed)
        }
    }
}
