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
 * A survey is completed at Submit: its response is sent and `survey_completed` tracked there, once, and leaving during
 * the thank-you (a tap outside, Back, a recreation, the background, a process death) changes nothing about that.
 *
 * The REAL path: `SurveyManager.present` → the launched `SurveyActivity`, operated through Compose → the manager's own
 * events, the host's delegate, and the POST on a loopback server. The survey is a bottom sheet that may be dismissed,
 * with no thank-you animation. Synthetic content.
 *
 * Red control: on the tree that completed AFTER the 1.6 s hold, each of these fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class SurveySubmitCompletesTest {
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
        manager = SurveyManager(app, tracker, ApiClient("adn_test_survey_submit", server.baseUrl))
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
        id: String = "fx_submit",
    ) = id to SurveyConfig.fromMap(buildMap {
        put("name", id); put("survey_type", "custom")
        put("questions", (1..questions).map { q -> mapOf(
            "id" to "q$q", "type" to "single_choice", "text" to "Question number $q", "required" to true,
            "choice_config" to mapOf("options" to listOf(mapOf("id" to "a", "label" to "Choice $q"), mapOf("id" to "b", "label" to "Other $q"))),
        ) })
        put("trigger_rules", mapOf("event" to "fx", "frequency" to "every_time"))
        put("appearance", mapOf("presentation" to presentation, "dismiss_allowed" to true, "show_progress" to true))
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

    @Test fun submitSendsTheResponseWhileTheThankYouIsUp() {
        val c = present(survey())
        answerAndSubmit()
        assertEquals("tracked at Submit; $log", 1, count("survey_completed"))
        val body = awaitPost()
        assertEquals("fx_submit", body.getString("survey_id"))
        assertEquals("q1", body.getJSONArray("answers").getJSONObject(0).getString("question_id"))
        compose.onNodeWithText(SurveyThankYou.DEFAULT_TEXT).assertIsDisplayed()
        assertFalse("the thank-you is still up", c.get().isFinishing)
        advance(SurveyThankYou.PLAIN_HOLD_MS)
        assertTrue("it closes once read", c.get().isFinishing)
        assertCompletedOnce()
    }

    @Test fun aTapOutsideDuringTheThankYouOnlyClosesIt() {
        val c = present(survey())
        answerAndSubmit()
        tapOutside()
        assertTrue("the tap closed it", c.get().isFinishing)
        assertCompletedOnce()
    }

    @Test fun aTapOutsideAModalDuringTheThankYouOnlyClosesIt() {
        val c = present(survey(presentation = "modal"))
        answerAndSubmit()
        tapOutside()
        assertTrue("the tap closed it", c.get().isFinishing)
        assertCompletedOnce()
    }

    /** Control: before Submit the same tap is a dismissal, so the tap above really lands on the backdrop. */
    @Test fun controlATapOutsideBeforeSubmitDismisses() {
        val c = present(survey())
        tap("Choice 1")
        tapOutside()
        assertTrue(c.get().isFinishing)
        advance(3_000)
        assertEquals("$log", 1, count("survey_dismissed:1"))
        assertEquals("$log", 1, count("delegate:dismissed"))
        assertEquals("$log", 0, count("survey_completed"))
        assertEquals(0, posts().size)
    }

    @Test fun backDuringTheThankYouOnlyClosesIt() {
        val c = present(survey())
        answerAndSubmit()
        back(c)
        assertTrue("Back closed it", c.get().isFinishing)
        assertCompletedOnce()
    }

    /** With more than one question Back used to step a hidden question back instead of closing the thank-you. */
    @Test fun backDuringTheThankYouOfALongerSurveyClosesItAtOnce() {
        val c = present(survey(questions = 3))
        answerAndSubmit(3)
        back(c)
        assertTrue("one Back closed it", c.get().isFinishing)
        assertCompletedOnce()
    }

    @Test fun goingToTheBackgroundLosesNothing() {
        val c = present(survey())
        answerAndSubmit()
        assertEquals("already reported before the app was left; $log", 1, count("survey_completed"))
        awaitPost()
        c.pause().stop()
        advance(SurveyThankYou.PLAIN_HOLD_MS + 500)
        assertCompletedOnce()
    }

    /** Dark mode, language and font size recreate this activity (rotation does not: it is in its `configChanges`). */
    @Test fun aRecreationDuringTheThankYouShowsItAgainAndReportsNothingTwice() {
        val c = present(survey(questions = 2))
        answerAndSubmit(2)
        c.recreate()
        advance(400)
        compose.onNodeWithText(SurveyThankYou.DEFAULT_TEXT).assertIsDisplayed()
        compose.onNode(hasText("Submit") and hasClickAction()).assertDoesNotExist()
        compose.onNode(hasText("Next") and hasClickAction()).assertDoesNotExist()
        advance(SurveyThankYou.PLAIN_HOLD_MS + 200)
        assertTrue("the recreated thank-you closes too", c.get().isFinishing)
        assertCompletedOnce()
    }

    /** The process died behind the thank-you and Android restores the activity with nothing left to show. */
    @Test fun aProcessDeathAfterSubmitIsNotADismissal() {
        fun restore(submit: Boolean): List<String> {
            val c = present(survey())
            if (submit) answerAndSubmit()
            val state = Bundle()
            c.pause().stop().saveInstanceState(state)
            SurveyActivity.clearActiveLaunches()
            log.clear()
            val restored = Robolectric.buildActivity(SurveyActivity::class.java, Intent(app, SurveyActivity::class.java).putExtra("survey_id", "fx_submit"))
            restored.create(state)
            idle()
            assertTrue("nothing to show, so it finishes", restored.get().isFinishing)
            return log.toList()
        }
        assertEquals("submitted", emptyList<String>(), restore(submit = true))
        manager.shutdown()
        setUp()
        assertEquals("control: not submitted, so it was dismissed", listOf("delegate:dismissed"), restore(submit = false))
    }

    @Test fun theOrderOfWhatIsReported() {
        present(survey(followUp = mapOf("action" to "trigger_winback", "message" to "m")))
        answerAndSubmit()
        val atSubmit = log.filter { it != "survey_shown" }
        assertEquals(listOf("survey_question_answered", "survey_completed", "survey_followup_winback"), atSubmit.filter { !it.startsWith("delegate") })
        assertCompletedOnce()
        assertEquals("the win-back is signalled once; $log", 1, count("survey_followup_winback"))
    }

    /** What shows something over the app waits until the thank-you is gone. */
    @Test fun aFeedbackFormWaitsForTheThankYouToClose() {
        present(survey(followUp = mapOf("action" to "show_feedback_form", "message" to "m")))
        answerAndSubmit()
        assertEquals("$log", 1, count("survey_completed"))
        assertEquals("not over the thank-you; $log", 0, count("survey_followup_feedback_form"))
        tapOutside()
        assertEquals("as it closes; $log", 1, count("survey_followup_feedback_form"))
        assertCompletedOnce()
        assertEquals("once; $log", 1, count("survey_followup_feedback_form"))
    }

    /** A survey the host shows from `onSurveyCompleted` is shown, after the first has closed. */
    @Test fun aSurveyAskedForFromTheCallbackIsShownAfterTheFirst() {
        val second = survey(questions = 2, id = "fx_second")
        onCompleted = { onCompleted = {}; manager.present("fx_second") }
        val c = present(survey(), second)
        answerAndSubmit()
        advance(SurveyThankYou.PLAIN_HOLD_MS + 500)
        assertTrue(c.get().isFinishing)
        val next = launchNext()
        c.pause().stop().destroy()
        advance(200)
        assertEquals("$log", 2, count("survey_shown"))
        tap("Choice 1")
        tap("Next")
        back(next)
        assertFalse("Back steps to question 1: the first survey's teardown left the second's Back alone", next.get().isFinishing)
        back(next)
        assertEquals("the second is its own survey; $log", 1, count("delegate:dismissed"))
    }

    /** A host that opens its own screen, or shows a dialog on it, from `onSurveyCompleted`: both work. */
    @Test fun aHostThatOpensItsOwnScreenFromTheCallback() {
        val host = Robolectric.buildActivity(Activity::class.java).setup().also { controllers += it }
        var dialog: AlertDialog? = null
        onCompleted = {
            host.get().startActivity(Intent(app, HostScreen::class.java))
            dialog = AlertDialog.Builder(host.get()).setTitle("Host dialog").create().also { it.show() }
        }
        present(survey())
        answerAndSubmit()
        advance(SurveyThankYou.PLAIN_HOLD_MS + 500)
        val started = shadowOf(host.get()).nextStartedActivity
        assertNotNull("the host's activity was started", started)
        assertEquals(HostScreen::class.java.name, started.component?.className)
        assertTrue("the host's dialog is up after the survey closed", dialog!!.isShowing)
        dialog!!.dismiss()
        assertCompletedOnce()
    }

    class HostScreen : Activity()
}
