package ai.appdna.sdk.feedback

import ai.appdna.sdk.AppDNA
import ai.appdna.sdk.AppDNASurveyDelegate
import ai.appdna.sdk.IdentityManager
import ai.appdna.sdk.SurveyResponse
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.events.TriggerDispatcher
import ai.appdna.sdk.storage.LocalStorage
import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * `SurveyLifecycle.COMPLETED_CALLBACK_AT_SUBMIT` moves the host's callback and nothing else; and the events of a
 * thank-you reach the in-app message and survey triggers once it has closed, through the REAL tracker and dispatcher.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SurveyCompletedCallbackTimingTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val log = mutableListOf<String>()
    private lateinit var lifecycle: SurveyLifecycle

    private fun manager(atSubmit: Boolean): SurveyManager {
        val tracker = EventTracker(IdentityManager(LocalStorage(app)), "1.0", "sandbox")
        tracker.eventSink = { name, _ -> log += name }
        val triggers = TriggerDispatcher()
        tracker.triggerSink = triggers::record
        triggers.attach { surface, event, _ -> if (surface == TriggerDispatcher.Surface.MESSAGE) log += "message:$event" }
        triggers.markConfigReady()
        AppDNA.surveys.setDelegate(object : AppDNASurveyDelegate {
            override fun onSurveyCompleted(surveyId: String, responses: List<SurveyResponse>) { log += "delegate:completed" }
        })
        val manager = SurveyManager(app, tracker, holdTriggers = triggers::holdForThankYou, completedCallbackAtSubmit = atSubmit)
        val config = SurveyConfig.fromMap(mapOf(
            "name" to "fx", "survey_type" to "custom",
            "questions" to listOf(mapOf("id" to "q1", "type" to "nps", "text" to "?")),
            "trigger_rules" to mapOf("event" to "fx", "frequency" to "every_time"),
            "appearance" to mapOf("presentation" to "bottom_sheet"),
            "follow_up_actions" to mapOf("on_neutral" to mapOf("action" to "trigger_winback", "message" to "m")),
        ))!!
        manager.updateConfigs(mapOf("fx" to config))
        manager.present("fx")
        idle()
        lifecycle = SurveyActivity.pendingLifecycleForTest()!!
        log.clear()
        return manager
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    @After fun tearDown() {
        SurveyActivity.clearActiveLaunches()
        AppDNA.surveys.setDelegate(null)
    }

    private fun drive(atSubmit: Boolean): Pair<List<String>, List<String>> {
        val manager = manager(atSubmit)
        lifecycle.submit(listOf(SurveyAnswer("q1", 8)))
        idle()
        val submitted = log.toList()
        log.clear()
        lifecycle.close()
        idle()
        manager.shutdown()
        return submitted to log.toList()
    }

    @Test fun atSubmit() {
        val (submitted, closed) = drive(atSubmit = true)
        assertEquals(listOf("survey_completed", "survey_followup_winback", "delegate:completed"), submitted)
        assertEquals(listOf("message:survey_completed", "message:survey_followup_winback"), closed)
    }

    @Test fun atClose() {
        val (submitted, closed) = drive(atSubmit = false)
        assertEquals(listOf("survey_completed", "survey_followup_winback"), submitted)
        assertEquals(listOf("message:survey_completed", "message:survey_followup_winback", "delegate:completed"), closed)
    }
}
