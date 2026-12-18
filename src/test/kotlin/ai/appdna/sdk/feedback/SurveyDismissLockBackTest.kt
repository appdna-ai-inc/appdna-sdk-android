package ai.appdna.sdk.feedback

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNASurveyDelegate
import ai.appdna.sdk.IdentityManager
import ai.appdna.sdk.SurveyResponse
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.network.ApiClient
import ai.appdna.sdk.network.TestHttpServer
import ai.appdna.sdk.storage.LocalStorage
import android.app.Activity
import android.app.AlertDialog
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * `appearance.dismiss_allowed: false` keeps a survey on screen until Submit: system Back on its first screen does nothing
 * (iOS: the sheet refuses a swipe). Back still steps back a question, and after Submit it closes the thank-you as before.
 * Unset or `true`, Back on the first screen dismisses, as it always did.
 *
 * The REAL path: `SurveyManager.present` → the launched `SurveyActivity` → its `OnBackPressedDispatcher`, operated through
 * Compose; the manager's own events and the host's delegate are read back. Synthetic content.
 *
 * Red control: without the `SurveyDismissLock` check in the Back callback, the locked cases fail and the controls pass.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveyDismissLockBackTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val log = mutableListOf<String>()
    private val controllers = mutableListOf<ActivityController<*>>()
    private lateinit var server: TestHttpServer
    private lateinit var manager: SurveyManager
    private var onCompleted: () -> Unit = {}

    @Before fun setUp() {
        server = TestHttpServer { _, _ -> 201 to "{}" }
        val tracker = EventTracker(IdentityManager(LocalStorage(app)), "1.0", "sandbox")
        tracker.eventSink = { name, props -> log += name + (props?.get("questions_answered")?.let { ":$it" } ?: "") }
        manager = SurveyManager(app, tracker, ApiClient("adn_test_survey_lock", server.baseUrl))
        AppDNA.surveys.setDelegate(object : AppDNASurveyDelegate {
            override fun onSurveyCompleted(surveyId: String, responses: List<SurveyResponse>) {
                log += "delegate:completed:${responses.size}"
                onCompleted()
            }
            override fun onSurveyDismissed(surveyId: String) { log += "delegate:dismissed" }
        })
    }

    @After fun tearDown() {
        for (c in controllers.asReversed()) runCatching { c.pause().stop().destroy() }
        manager.shutdown()
        SurveyActivity.clearActiveLaunches()
        AppDNA.surveys.setDelegate(null)
        idle()
        server.close()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun survey(
        questions: Int = 1,
        followUp: Map<String, Any>? = null,
        presentation: String = "bottom_sheet",
        id: String = "fx_lock",
        dismissAllowed: Boolean? = false,
    ) = id to SurveyConfig.fromMap(buildMap {
        put("name", id); put("survey_type", "custom")
        put("questions", (1..questions).map { q -> mapOf(
            "id" to "q$q", "type" to "single_choice", "text" to "Question number $q", "required" to true,
            "choice_config" to mapOf("options" to listOf(mapOf("id" to "a", "label" to "Choice $q"), mapOf("id" to "b", "label" to "Other $q"))),
        ) })
        put("trigger_rules", mapOf("event" to "fx", "frequency" to "every_time"))
        put("appearance", buildMap<String, Any> {
            put("presentation", presentation); put("show_progress", true)
            if (dismissAllowed != null) put("dismiss_allowed", dismissAllowed)
        })
        if (followUp != null) put("follow_up_actions", mapOf("on_positive" to followUp, "on_negative" to followUp, "on_neutral" to followUp))
    })!!

    private fun present(vararg surveys: Pair<String, SurveyConfig>): ActivityController<SurveyActivity> {
        manager.updateConfigs(surveys.toMap())
        manager.present(surveys.first().first)
        idle()
        return launchNext()
    }

    private fun launchNext(): ActivityController<SurveyActivity> {
        val intent = shadowOf(app).nextStartedActivity ?: error("no survey was launched; log: $log")
        assertEquals(SurveyActivity::class.java.name, intent.component?.className)
        return Robolectric.buildActivity(SurveyActivity::class.java, intent).setup().also { controllers += it; advance(400) }
    }

    /** Compose's clock and the main looper together, as a device runs them. */
    private fun advance(ms: Long) {
        compose.mainClock.autoAdvance = false
        var left = ms
        while (left > 0) {
            compose.mainClock.advanceTimeBy(50)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            left -= 50
        }
    }

    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); advance(200) }

    private fun answerAndSubmit(questions: Int = 1) {
        for (q in 1..questions) {
            tap("Choice $q")
            tap(if (q == questions) "Submit" else "Next")
        }
        advance(300)
    }

    private fun posts() = server.requests.toList().filter { it.first.contains("/feedback/responses") }

    private fun awaitPost(): JSONObject {
        val end = System.currentTimeMillis() + 5_000
        while (posts().isEmpty() && System.currentTimeMillis() < end) { Thread.sleep(20); idle() }
        assertEquals("one response sent; log: $log", 1, posts().size)
        return JSONObject(posts().single().second)
    }

    private fun count(entry: String) = log.count { it == entry || it.startsWith("$entry:") }

    /** Completed exactly once, sent exactly once, never dismissed — however and whenever the survey closed. */
    private fun assertCompletedOnce() {
        advance(4_000)
        awaitPost()
        Thread.sleep(200)
        idle()
        assertEquals("sent once", 1, posts().size)
        assertEquals("survey_completed once; $log", 1, count("survey_completed"))
        assertEquals("onSurveyCompleted once; $log", 1, count("delegate:completed"))
        assertEquals("never survey_dismissed; $log", 0, count("survey_dismissed"))
        assertEquals("never onSurveyDismissed; $log", 0, count("delegate:dismissed"))
    }

    private fun tapOutside() {
        compose.onNode(isRoot()).performTouchInput { down(Offset(width / 2f, 60f)); up() }
        advance(200)
    }

    private fun back(c: ActivityController<SurveyActivity>) {
        c.get().onBackPressedDispatcher.onBackPressed()
        advance(200)
    }

    private fun assertStillUp(c: ActivityController<SurveyActivity>, why: String) {
        advance(1_000)
        assertFalse("$why: the survey is still on screen; log: $log", c.get().isFinishing)
        assertEquals("$why: no survey_dismissed; $log", 0, count("survey_dismissed"))
        assertEquals("$why: no onSurveyDismissed; $log", 0, count("delegate:dismissed"))
    }

    @Test fun backOnANonDismissibleSheetDoesNothingUntilSubmit() {
        for (presentation in listOf("bottom_sheet", "modal", "fullscreen")) {
            log.clear()
            val c = present(survey(presentation = presentation, id = "fx_lock_$presentation"))
            back(c)
            assertStillUp(c, "[$presentation] Back before answering")
            tap("Choice 1")
            back(c)
            assertStillUp(c, "[$presentation] Back after answering")
            compose.onNodeWithText("Question number 1").assertIsDisplayed()
            // Then Submit, and Back closes the thank-you without turning it into a dismissal.
            tap("Submit")
            advance(300)
            back(c)
            assertTrue("[$presentation] after Submit Back closes the thank-you", c.get().isFinishing)
            advance(3_000)
            assertEquals("[$presentation] completed once; $log", 1, count("survey_completed"))
            assertEquals("[$presentation] never dismissed; $log", 0, count("survey_dismissed"))
            c.pause().stop().destroy(); controllers.remove(c); idle()
        }
    }

    @Test fun backStillStepsBackAQuestionOnANonDismissibleSurvey() {
        val c = present(survey(questions = 2))
        tap("Choice 1"); tap("Next")
        compose.onNodeWithText("Question number 2").assertIsDisplayed()
        back(c)
        compose.onNodeWithText("Question number 1").assertIsDisplayed()
        back(c)
        assertStillUp(c, "Back on the first question")
    }

    /** Control: dismissible, or unset, Back on the first screen dismisses with the answered count, as before. */
    @Test fun controlBackDismissesADismissibleOrUnsetSurvey() {
        for (flag in listOf<Boolean?>(true, null)) {
            log.clear()
            val c = present(survey(dismissAllowed = flag, id = "fx_open_$flag"))
            tap("Choice 1")
            back(c)
            assertTrue("[dismiss_allowed=$flag] Back closed it", c.get().isFinishing)
            advance(3_000)
            assertEquals("[dismiss_allowed=$flag] $log", 1, count("survey_dismissed:1"))
            assertEquals("[dismiss_allowed=$flag] $log", 1, count("delegate:dismissed"))
            c.pause().stop().destroy(); controllers.remove(c); idle()
        }
    }

    @Test fun thePolicy() {
        assertTrue(SurveyDismissLock.locked(false, submitted = false))
        assertFalse(SurveyDismissLock.locked(false, submitted = true))
        assertFalse(SurveyDismissLock.locked(true, submitted = false))
        assertFalse(SurveyDismissLock.locked(null, submitted = false))
    }
}
