package ai.appdna.sdk

import ai.appdna.sdk.paywalls.applyingStoreFacts

/*
 * Cross-platform behavioral fixture runner for Android.
 *
 * WHAT CHANGED, AND WHY IT MATTERS
 * --------------------------------
 * The previous version of this file imported org.json, org.junit and java.io.File — and nothing
 * else. It referenced ZERO SDK symbols. Every "driver" re-implemented the SDK's logic inside the
 * test and then asserted that the re-implementation matched the fixture. You could have deleted the
 * entire Android SDK and this suite would have stayed green. Worse, an action kind with no driver
 * fell through to a soft-skip that printed "SKIP" and PASSED — 32 of 45 fixtures did that.
 *
 * Every driver below now calls REAL SDK code:
 *   - events are captured from a REAL EventTracker → EventQueue → EventDatabase (batchSize=0, so
 *     nothing ever leaves the device) and read back out of SQLite as the actual envelopes;
 *   - delegate calls are captured from the SDK's REAL delegate interfaces, invoked by the SDK's own
 *     fan-out (OnboardingPaywallBridge, ScreenManager, MessageManager, ...);
 *   - state_after is read off the values the SDK's own functions return.
 *
 * There is NO skiplist and NO soft-skip. An action kind (or a hook-result kind, or an operator)
 * this runner cannot drive calls fail() — see `unsupported`. `pnpm check:fixture-runner-skips`
 * enforces exactly that, statically.
 *
 * WHERE THE RUNNER STILL SUPPLIES PLUMBING
 * ----------------------------------------
 * Some behavior lives inside `@Composable OnboardingFlowHost` / `PaywallActivity` closures, which a
 * JVM unit test cannot enter. In those cases the runner drives the SDK's extracted DECISION seam
 * (OnboardingAdvance, PaywallTriggerResolver, restoreOutcome, ...) and performs the emission the
 * composable would perform, using the SDK's OWN event-name constants and discriminators
 * (ONBOARDING_HOOK_COMPLETED_EVENT, stepAdvanceResultName, billingErrorType, ...). The decision is
 * always real; only the "and then track it" line is the runner's. Each such spot is called out
 * inline with `PLUMBING:`.
 *
 * FIXTURE PATH RESOLUTION: APPDNA_SDK_FIXTURES_DIR, else walk up to packages/sdk-shared-fixtures.
 *
 * © 2026 AppDNA AI, Inc.
 */

import ai.appdna.sdk.billing.BillingError
import ai.appdna.sdk.billing.billingErrorType
import ai.appdna.sdk.config.ExperimentEligibility
import ai.appdna.sdk.config.ExperimentEligibilityContext
import ai.appdna.sdk.config.ExperimentManager
import ai.appdna.sdk.config.MurmurHash3
import ai.appdna.sdk.config.RemoteConfigManager
import ai.appdna.sdk.onboarding.mapPlacement
import ai.appdna.sdk.onboarding.RequiredFieldGate
import ai.appdna.sdk.onboarding.summaryStatFieldId
import ai.appdna.sdk.onboarding.imageAccessibilityLabel
import ai.appdna.sdk.onboarding.visibleInContainer
import ai.appdna.sdk.onboarding.resolveTemplateString
import ai.appdna.sdk.core.AudienceRuleEvaluator
import ai.appdna.sdk.core.AudienceRuleSet
import ai.appdna.sdk.core.StyleEngine
import ai.appdna.sdk.core.ShareAction
import ai.appdna.sdk.onboarding.shareText
import ai.appdna.sdk.onboarding.shareUrl
import ai.appdna.sdk.onboarding.StepSheets
import ai.appdna.sdk.onboarding.StepSheet
import ai.appdna.sdk.onboarding.StepSheetController
import ai.appdna.sdk.onboarding.StepSheetGateOutcome
import ai.appdna.sdk.onboarding.StepSheetActionOutcome
import ai.appdna.sdk.onboarding.OnboardingActionPair
import ai.appdna.sdk.onboarding.sheetId
import ai.appdna.sdk.onboarding.ContentBlock
import ai.appdna.sdk.core.TemplateContext
import ai.appdna.sdk.core.TemplateEngine
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import ai.appdna.sdk.events.ClientSeqCounter
import ai.appdna.sdk.events.DroppedEventsCounter
import ai.appdna.sdk.events.EventQueue
import ai.appdna.sdk.events.EventTracker
import ai.appdna.sdk.integrations.PushPayloadParser
import ai.appdna.sdk.integrations.PushTokenManager
import ai.appdna.sdk.messages.MessageConfigParser
import ai.appdna.sdk.messages.MessageFrequencyTracker
import ai.appdna.sdk.messages.MessageManager
import ai.appdna.sdk.messages.resolved
import ai.appdna.sdk.network.ApiClient
import ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate
import ai.appdna.sdk.onboarding.ONBOARDING_HOOK_COMPLETED_EVENT
import ai.appdna.sdk.onboarding.OnboardingAdvance
import ai.appdna.sdk.onboarding.OnboardingCTAFlag
import ai.appdna.sdk.onboarding.StepAdvancePayload
import ai.appdna.sdk.onboarding.PendingCompletionRoute
import ai.appdna.sdk.onboarding.OnboardingCompletion
import ai.appdna.sdk.onboarding.PERMISSION_ACTION
import ai.appdna.sdk.onboarding.PERMISSION_ACTION_VALUE_KEY
import ai.appdna.sdk.onboarding.PermissionActionDecision
import ai.appdna.sdk.onboarding.emitPermissionAction
import ai.appdna.sdk.onboarding.permissionTypeForNext
import ai.appdna.sdk.onboarding.BlockSheetRoute
import ai.appdna.sdk.onboarding.blockSheetButtonRoute
import ai.appdna.sdk.onboarding.RuleTarget
import ai.appdna.sdk.onboarding.classifyRuleTarget
import ai.appdna.sdk.onboarding.OnboardingConfigParser
import ai.appdna.sdk.onboarding.OnboardingFlowConfig
import ai.appdna.sdk.onboarding.OnboardingPaywallBridge
import ai.appdna.sdk.onboarding.OnboardingSettings
import ai.appdna.sdk.onboarding.OnboardingStep
import ai.appdna.sdk.onboarding.PaywallTriggerResolver
import ai.appdna.sdk.onboarding.StepAdvanceResult
import ai.appdna.sdk.onboarding.StepConfigOverride
import ai.appdna.sdk.onboarding.StepHookConfig
import ai.appdna.sdk.onboarding.applyingOverride
import ai.appdna.sdk.onboarding.emitAuthAction
import ai.appdna.sdk.onboarding.measurementSnapshot
import ai.appdna.sdk.onboarding.measurementToBase
import ai.appdna.sdk.onboarding.parseMeasurementConfig
import ai.appdna.sdk.onboarding.parseWebhookResponse
import ai.appdna.sdk.onboarding.socialProviderActions
import ai.appdna.sdk.onboarding.stepAdvanceResultName
import ai.appdna.sdk.paywalls.AppDNAPaywallDelegate
import ai.appdna.sdk.paywalls.PaywallConfig
import ai.appdna.sdk.paywalls.PaywallConfigParser
import ai.appdna.sdk.paywalls.PaywallManager
import ai.appdna.sdk.paywalls.restoreOutcome
import ai.appdna.sdk.paywalls.pageBackgroundHex
import ai.appdna.sdk.paywalls.selectPaywallForPlacement
import ai.appdna.sdk.screens.AppDNAScreenDelegate
import ai.appdna.sdk.screens.ScreenManager
import ai.appdna.sdk.storage.EventDatabase
import ai.appdna.sdk.storage.LocalStorage
import ai.appdna.sdk.feedback.SurveyAppearance
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.collections.immutable.toImmutableList
import org.json.JSONArray
import org.json.JSONObject
import androidx.compose.ui.graphics.toArgb
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import ai.appdna.sdk.onboarding.resolveBlockBindings
import ai.appdna.sdk.onboarding.SelectedOptionStore

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class SharedFixtureTest(
    private val fixtureName: String,
    private val fixtureJson: JSONObject,
) {

    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** Observations of REAL SDK behavior. Nothing writes here that the SDK did not produce. */
    private class Spy {
        val events: MutableList<Pair<String, Map<String, Any?>>> = mutableListOf()
        val delegateCalls: MutableList<Pair<String, Map<String, Any?>>> = mutableListOf()
        val state: MutableMap<String, Any?> = mutableMapOf()
        val errors: MutableList<Pair<String, String?>> = mutableListOf()
    }

    /**
     * A REAL event pipeline: EventTracker → EventQueue → EventDatabase. The internal cap seam `batchSizeCap = 0` means
     * `enqueue` never trips the flush threshold (EventQueue.kt:123 `currentBatchSize > 0 && ...`),
     * so no network call is ever made; the envelopes are read straight back out of SQLite.
     */
    private inner class Pipeline(id: String) {
        val storage = LocalStorage(ctx)
        val identity = IdentityManager(storage)
        val tracker = EventTracker(identity, "1.0", "sandbox")
        private val db = EventDatabase(ctx, 10_000, "fixture_${id.take(40)}.db")

        init {
            ClientSeqCounter.init(ctx)
            DroppedEventsCounter.init(ctx)
            db.clearAll()
            tracker.setEventQueue(
                EventQueue(
                    apiClient = ApiClient("adn_test_fixture", Environment.PRODUCTION),
                    eventDatabase = db,
                    connectivityMonitor = null,
                    batchSizeCap = 0,
                    flushInterval = Long.MAX_VALUE,
                ),
            )
        }

        /** The envelopes the SDK actually persisted, in client_seq order. */
        fun envelopes(): List<JSONObject> = db.loadAll().map { JSONObject(it) }

        fun close() = db.clearAll()
    }

    private var pipeline: Pipeline? = null

    private var scenario: ai.appdna.sdk.billing.BillingScenario? = null

    @After
    fun tearDown() {
        scenario?.teardown()
        AppDNA.installEventTrackerForTest(null)
        pipeline?.close()
        ScreenManager.shared.setDelegate(null)
        AppDNA.onboarding.setDelegate(null)
        AppDNA.paywall.setDelegate(null)
        AppDNA.push.setDelegate(null)
        AppDNA.push.manager = null
        AppDNA.push.contextOverride = null
        ai.appdna.sdk.integrations.PushTapRouter.routeSink = null
        ai.appdna.sdk.integrations.PushSoundChannels.rawResourceId = { c, key -> c.resources.getIdentifier(key, "raw", c.packageName) }
        AppDNA.deepLinks.setDelegate(null)
        AppDNA.deepLinks.resetPendingForTesting()
        AppDNA.deepLinks.track = { name, props -> AppDNA.track(name, props) }
        ctx.getSharedPreferences("ai.appdna.sdk.msg_freq", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private val setup: JSONObject get() = fixtureJson.optJSONObject("setup") ?: JSONObject()
    private val config: JSONObject? get() = setup.optJSONObject("config")
    private val sessionData: JSONObject get() = setup.optJSONObject("session_data") ?: JSONObject()
    private val userTraits: Map<String, Any>
        // A null trait in the form the identity store holds it (`IdentifyTraits` keeps a JSON null as
        // `JSONObject.NULL`), so a reader that treats it as set shows up here rather than being filtered away.
        get() = (setup.optJSONObject("user_traits") ?: JSONObject()).asMap()
            .mapValues { it.value ?: JSONObject.NULL }

    /**
     * The fatal fallback. A kind this runner cannot drive is a HOLE IN THE PROOF, and a hole in the
     * proof must look like one. Never a skip, never a print, never a pass.
     */
    private fun unsupported(what: String): Nothing =
        throw AssertionError(
            "[$fixtureName] NO DRIVER: $what.\n" +
                "  A fixture that claims `android` must be driven through real Android SDK code.\n" +
                "  Either write the driver, or remove `android` from the fixture's `platforms`.",
        )

    @Test
    fun runFixture() {
        val spy = Spy()
        val action = fixtureJson.getJSONObject("action")
        when (val kind = action.getString("kind")) {
            "tap_button" -> runTapButton(action, spy)
            // The "Add widget" attempt: the REAL WidgetPinAttempt, its stimuli fed in order.
            "add_widget_attempt" -> runAddWidgetAttempt(action, spy)
            // a sheet inside a step: the REAL StepSheetController, the REAL gate and advance machine.
            "step_sheet_scenario" -> runStepSheetScenario(action, spy)
            "tap_sheet_button" -> runTapSheetButton(action, spy)
            "submit_form" -> runSubmitForm(action, spy)
            "fire_hook" -> runFireHook(action, spy)
            "show_screen" -> runShowScreen(action, spy)
            "track_event" -> runTrackEvent(action, spy)
            "identify" -> runIdentify(action, spy)
            "anonymous_id_lifecycle" -> runAnonymousIdLifecycle(action, spy)
            // the consent-signal fixtures: scripted SDK calls against a stub server (real AppDNA).
            "script" -> ai.appdna.sdk.consent.ConsentFixtureRunner(ctx).runAll(fixtureName, action)
            "report_paying_user" -> runReportPayingUser(action, spy)
            "evaluate_audience" -> runEvaluateAudience(spy)
            // the REAL AppDNA.setAttribution (store + attribution_set) and the first-launch wait.
            "set_attribution" -> runSetAttribution(action, spy)
            "attribution_wait" -> runAttributionWait(action, spy)
            "set_attribution_bridge" -> runSetAttributionBridge(action, spy)
            "evaluate_screen_trigger" -> runEvaluateScreenTrigger(action, spy)
            // A message's / survey's `audience_rules`, through the REAL trigger path and placement resolver.
            "evaluate_content_audience" -> runEvaluateContentAudience(action, spy)
            "show_paywall" -> runShowPaywall(action, spy)
            "purchase" -> runPurchase(action, spy)
            "restore_purchases" -> runRestorePurchases(action, spy)
            "show_message" -> runShowMessage(action, spy)
            "tap_link" -> runTapLink(action, spy)
            "open_config_link" -> runOpenConfigLink(action, spy)
            "open_deep_link" -> runOpenDeepLink(action, spy)
            "post_purchase_link" -> runPostPurchaseLink(action, spy)
            "resolve_cta_footer" -> runResolveCtaFooter(action, spy)
            "pick_measurement" -> runPickMeasurement(action, spy)
            "interpolate_template" -> runInterpolateTemplate(action, spy)
            "fetch_remote_config" -> runFetchRemoteConfig(action, spy)
            "merge_step_override" -> runMergeStepOverride(spy)
            "refresh_step_interaction" -> runRefreshStepInteraction(action, spy)
            "multi_buttons_layout" -> runMultiButtonsLayout(action, spy)
            "compose_map_url" -> runComposeMapUrl(action, spy)
            "compose_cta_plan_name" -> runComposeCtaPlanName(action, spy)
            // The REAL policy the Social Login renderer asks before drawing a provider.
            "social_provider_drawn" -> runSocialProviderDrawn(action, spy)
            "select_item_placement" -> runSelectItemPlacement(action, spy)
            "receive_push" -> runReceivePush(action, spy)
            "tap_push" -> runTapPush(action, spy)
            "dismiss_push" -> runDismissPush(action, spy)
            "classify_push" -> runClassifyPush(action, spy)
            // The notification channels the REAL poster creates (Android only).
            "post_push_notification" -> runPostPushNotification(action, spy)
            "present_surface_under_experiment" -> runPresentSurfaceUnderExperiment(action, spy)
            "get_variant" -> runGetVariant(action, spy)
            // The raw host-data pass, through the REAL HostDataResolver.
            "resolve_block" -> runResolveBlock(spy)
            // A presented onboarding step driven through the REAL step pipeline.
            "host_data_scenario" -> runHostDataScenario(action, spy)
            // The core decoder every bridge forwards `dataContext` through.
            "decode_interaction_result" -> runDecodeInteractionResult(spy)
            // The sign-in bridge floor (the core half; bridge_waits is the bridge tests').
            "bridge_timeout_floor" -> runBridgeTimeoutFloor(action, spy)
            // The pure polyline decoder and the interactive map plan.
            "decode_polyline" -> runDecodePolyline(action, spy)
            // An in-app message's start_date / end_date, through the REAL MessageManager reader.
            "parse_window_date" -> runParseWindowDate(action, spy)
            // a flow's and a paywall's dark appearance (DarkVariantFixtureDriver.kt).
            "resolve_dark_variant" -> spy.state["results"] = DarkVariantFixtureDriver.run(action)
            "resolve_dark_page" -> spy.state["results"] = DarkPageFixtureDriver.run(action)
            "resolve_promo_field" -> spy.state["results"] = PromoFieldFixtureDriver.run(action)
            // An in-app message CTA, through the REAL message parser and the link a tap opens.
            "decode_message_cta" -> runDecodeMessageCta(action, spy)
            "decode_message_hero" -> runDecodeMessageHero(action, spy)
            // the design system's light/dark pairs.
            "resolve_dark_pairs" -> runResolveDarkPairs(action, spy)
            "decode_pending_delivery" -> runDecodePendingDelivery(action, spy)
            // The ids the journey in-app message listener follows, through the REAL follow().
            "follow_pending_messages" -> {
                val state = ai.appdna.sdk.messages.PendingFollowRig.run(action)
                    ?: unsupported("follow_pending_messages needs org_id, app_id and a script of known ops")
                spy.state.putAll(state)
            }
            // onMessageAction / onOnboardingCompleted only once the SDK's screen is gone (REAL MessageManager, OnboardingCompletion).
            "callbacks_after_surface_closed" -> {
                spy.state["results"] = ai.appdna.sdk.messages.CallbacksAfterCloseRig.run(ctx, action)
                    ?: unsupported("callbacks_after_surface_closed needs messages, flow_id, responses and known cases")
            }
            // A config-driven message triggered with no resumed activity, through the REAL MessageManager.
            "hold_config_messages" -> {
                val p = pipeline ?: Pipeline(fixtureName).also { pipeline = it }
                AppDNA.installEventTrackerForTest(p.tracker)
                val state = ai.appdna.sdk.messages.ConfigMessageHoldRig.run(ctx, action)
                    ?: unsupported("hold_config_messages needs messages and a script of known ops")
                AppDNA.installEventTrackerForTest(null)
                spy.state.putAll(state)
                spy.events += p.envelopes().map { it.toEventPair() }
            }
            "resolve_message_dismiss" -> runResolveMessageDismiss(action, spy)
            "resolve_survey_dismiss_lock" -> runResolveSurveyDismissLock(action, spy)
            "resolve_paywall_segmented_price_ink" -> runPaywallSegmentedPriceInk(action, spy)
            "resolve_paywall_single_hero_border" -> runPaywallSingleHeroBorder(action, spy)
            "resolve_paywall_single_hero_price_ink" -> runPaywallSingleHeroPriceInk(action, spy)
            "resolve_paywall_image_alt" -> runPaywallImageAlt(action, spy)
            "resolve_paywall_trial_badge_color" -> runPaywallTrialBadgeColor(action, spy)
            "resolve_paywall_badge_fill" -> runPaywallBadgeFill(action, spy)
            // whether and where a plan layout draws a plan's badge.
            "resolve_paywall_plan_badge" -> runPaywallPlanBadge(action, spy)
            "resolve_paywall_comparison_table_style" -> runPaywallComparisonTableStyle(action, spy)
            "resolve_post_purchase_failure" -> runPostPurchaseFailure(action, spy)
            // no on_success: close only while still presented.
            "resolve_post_purchase_success_absent" -> runPostPurchaseSuccessAbsent(action, spy)
            // A paywall media section's playback and a message's animation / video hero.
            "resolve_paywall_media_section" -> runPaywallMediaSection(action, spy)
            "resolve_message_hero_media" -> runMessageHeroMedia(action, spy)
            "resolve_onboarding_image_alt" -> runOnboardingImageAlt(action, spy)
            "resolve_screen_image_alt" -> runScreenImageAlt(action, spy)
            "resolve_screen_surface_ink" -> runScreenSurfaceInk(action, spy)
            // A served screen / flow document through the REAL ScreenManager loader.
            "load_served_screen" -> runLoadServedScreen(action, spy)
            "resolve_option_label_markdown" -> runOptionLabelMarkdown(action, spy)
            "resolve_date_wheel" -> runDateWheel(action, spy)
            "resolve_step_block_gap" -> runStepBlockGap(action, spy)
            "resolve_paywall_carousel" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_carousel without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val r = ai.appdna.sdk.paywalls.PaywallCarouselLook.resolve(c.getDouble("column_width").toFloat(),
                        ai.appdna.sdk.paywalls.PaywallPurchaseElements.carouselCardLayout(
                            ai.appdna.sdk.paywalls.PaywallSectionData(carousel_card_layout = c.optString("carousel_card_layout").takeIf { it.isNotEmpty() })),
                        c.opt("show_page_dots") as? Boolean)
                    listOf(Math.round(r.pageWidth).toInt(), r.snap, r.dots)
                }
            }
            "resolve_paywall_carousel_rest" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_carousel_rest without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val col = c.getDouble("column_width").toFloat()
                    val look = ai.appdna.sdk.paywalls.PaywallCarouselLook.resolve(col,
                        ai.appdna.sdk.paywalls.PaywallPurchaseElements.carouselCardLayout(
                            ai.appdna.sdk.paywalls.PaywallSectionData(carousel_card_layout = c.optString("carousel_card_layout").takeIf { it.isNotEmpty() })))
                    // the gap the pager is drawn with: the authored card_gap, 12 when unset
                    val gap = if (c.has("card_gap")) c.getDouble("card_gap").toFloat() else 12f
                    val count = c.getInt("plan_count")
                    (0 until count).map { p -> Math.round(ai.appdna.sdk.paywalls.PaywallCarouselLook.restLeading(col, look, gap, count, p)) }
                }
            }
            "resolve_paywall_image_fit" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_image_fit without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.paywalls.PaywallImageFit.resolve(if (c.has("image_fit")) c.get("image_fit") else null)
                }
            }
            "resolve_paywall_plan_row_alignment" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_plan_row_alignment without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.paywalls.PaywallPurchaseElements.planRowAlignment(c.optString("price_layout").takeIf { c.has("price_layout") })
                }
            }
            "resolve_paywall_timeline_pitch" -> {
                // [subtitle size, extra leading per line over a natural ~1.2 line], through the rules the icon-disc
                // timeline draws its subtitle with: its size, and the line `PaywallTextPitch.local(role)` gives it.
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_timeline_pitch without cases")
                val line = ai.appdna.sdk.paywalls.PaywallTextPitch.ratio("timeline.subtitle@icon_disc")
                    ?: unsupported("resolve_paywall_timeline_pitch: no line for timeline.subtitle@icon_disc")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val size = ai.appdna.sdk.paywalls.PaywallPurchaseElements.timelineSubtitleSize(
                        ai.appdna.sdk.paywalls.PaywallSectionData(
                            item_subtitle_font_size = if (c.has("item_subtitle_font_size")) c.getDouble("item_subtitle_font_size").toFloat() else null))
                        .toDouble()
                    fun r(v: Double) = Math.round(v * 10.0) / 10.0
                    listOf(r(size), r(size * (line - 1.2)))
                }
            }
            // A sheet / card paywall's sheet fill: each case decoded as a whole paywall through the REAL parser, then
            // resolved through PaywallSheetFill.hex(config), the call PaywallActivity presents with.
            "resolve_paywall_sheet_fill" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_sheet_fill without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val layout = JSONObject().put("type", "stack").put("sections", org.json.JSONArray())
                        .put("presentation", JSONObject().put("style", "bottom_sheet"))
                    c.optJSONObject("layout_background")?.let { layout.put("background", it) }
                    val doc = JSONObject().put("id", "pw_sheet_fill").put("layout", layout)
                    c.optJSONObject("background")?.let { doc.put("background", it) }
                    @Suppress("UNCHECKED_CAST") val map = jsonValueToKotlin(doc) as Map<String, Any>
                    val cfg = PaywallConfigParser.parseSinglePaywall("pw_sheet_fill", map)
                        ?: error("[paywall_sheet_fill] case ${c.optString("name")}: the paywall did not parse")
                    ai.appdna.sdk.paywalls.PaywallSheetFill.hex(cfg)
                }
            }
            "resolve_paywall_grab_handle" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_grab_handle without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.paywalls.PaywallPurchaseElements.showsGrabHandle(c.optString("style"), if (c.has("show_grab_handle")) c.getBoolean("show_grab_handle") else null)
                }
            }
            "resolve_block_margin_placement" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_block_margin_placement without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val w = c.optString("element_width").takeIf { c.has("element_width") }
                    val h = c.optString("element_height").takeIf { c.has("element_height") }
                    val st = ai.appdna.sdk.onboarding.BlockStyle(
                        margin_top = if (c.has("margin_top")) c.getDouble("margin_top") else null,
                        margin_bottom = if (c.has("margin_bottom")) c.getDouble("margin_bottom") else null,
                        signed_margin_top = if (c.has("signed_margin_top")) c.getDouble("signed_margin_top") else null,
                        signed_margin_bottom = if (c.has("signed_margin_bottom")) c.getDouble("signed_margin_bottom") else null)
                    if (!ai.appdna.sdk.onboarding.BlockMarginPlacement.outsideSize(w, h, st)) "inside"
                    else ai.appdna.sdk.onboarding.BlockMarginPlacement.outside(h, st).let { listOf(it.first.toInt(), it.second.toInt()) }
                }
            }
            "resolve_image_block_box" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_image_block_box without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.onboarding.ImageBlockBox.resolve(c.optString("element_width").takeIf { c.has("element_width") },
                        if (c.has("height")) c.getDouble("height") else null)
                }
            }
            "resolve_image_max_height_box" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_image_max_height_box without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    kotlin.math.round(ai.appdna.sdk.onboarding.ImageMaxHeightBox.height(c.getDouble("column_width").toFloat(),
                        c.getDouble("natural_width").toFloat(), c.getDouble("natural_height").toFloat(),
                        (if (c.has("height")) c.getDouble("height") else 200.0).toFloat())).toInt()
                }
            }
            "resolve_paywall_check_weight" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_check_weight without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val w = ai.appdna.sdk.paywalls.PaywallCheckWeight.resolve(c.optString("icon").takeIf { c.has("icon") },
                        c.optString("icon_weight").takeIf { c.has("icon_weight") })
                    kotlin.math.round((w ?: 0f) * 100f).toInt()
                }
            }
            "resolve_laurel_size" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_laurel_size without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val h = ai.appdna.sdk.core.SocialProofVariants.laurelSize(if (c.has("laurel_size")) c.get("laurel_size") else null)
                    listOf(kotlin.math.round(h).toInt(), kotlin.math.round(ai.appdna.sdk.core.SocialProofVariants.laurelWidth(h) * 10f).toInt())
                }
            }
            "resolve_line_height_pitch" -> {
                // The pitch Compose LAYS OUT for the real resolved style: two lines measured through a TextMeasurer at density
                // 10 (Compose rounds a line to whole px, so 10 px per dp keeps the 0.1), baseline to baseline. Not lh x size recomputed here.
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_line_height_pitch without cases")
                val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
                val measurer = androidx.compose.ui.text.TextMeasurer(
                    androidx.compose.ui.text.font.createFontFamilyResolver(context), androidx.compose.ui.unit.Density(10f),
                    androidx.compose.ui.unit.LayoutDirection.Ltr)
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val style = ai.appdna.sdk.core.StyleEngine.applyTextStyle(androidx.compose.ui.text.TextStyle(),
                        ai.appdna.sdk.core.TextStyleConfig(font_size = c.getDouble("font_size"), line_height = c.getDouble("line_height")))
                    val l = measurer.measure("Ag\nAg", style)
                    Math.round((l.lastBaseline - l.firstBaseline).toDouble()) / 10.0
                }
            }
            "resolve_paywall_spacer_spacing" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_spacer_spacing without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val types = c.getJSONArray("types").let { a -> (0 until a.length()).map { a.getString(it) } }
                    val sp = c.getDouble("spacing"); val at = types.indexOf("spacer")
                    fun n(v: Double): Any = if (v % 1.0 == 0.0) v.toInt() else v
                    listOf(if (at == 0) null else n(ai.appdna.sdk.paywalls.PaywallSectionSpacing.below(types[at - 1], "spacer", sp)),
                        n(ai.appdna.sdk.paywalls.PaywallSectionSpacing.below("spacer", types.getOrNull(at + 1), sp)))
                }
            }
            // The console's paywall box and unauthored line pitch.
            "resolve_paywall_section_box" -> {
                fun whole(v: Double): Any = if (v % 1.0 == 0.0) v.toInt() else v
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_section_box without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    val sec = c.getJSONObject("section")
                    val cfg = sec.optJSONObject("config") ?: org.json.JSONObject()
                    val style = sec.optJSONObject("style")
                    val margin = style?.optJSONObject("margin")
                    val pad = style?.optJSONObject("container")?.optJSONObject("padding")
                    fun d(o: org.json.JSONObject?, k: String): Double? = o?.opt(k)?.let { (it as? Number)?.toDouble() }
                    fun t(k: String): String? = cfg.opt(k) as? String
                    val explicit = margin != null && listOf("top", "bottom", "left", "right", "leading", "trailing").any { k -> d(margin, k)?.let { it != 0.0 } == true }
                    val input = ai.appdna.sdk.paywalls.PaywallSectionBox.Input(
                        type = sec.optString("type"), layoutType = if (sec.optString("type") == "plans") t("plan_display_style") ?: t("layout_type") else t("layout_type"), layout = t("layout"), title = t("title"),
                        bleed = cfg.opt("bleed") == true, bleedTop = cfg.opt("bleed_top") == true,
                        spacerHeight = d(cfg, "spacer_height") ?: d(cfg, "height"), orientation = t("orientation"), markerStyle = t("marker_style"),
                        dividerMarginTop = d(cfg, "margin_top"), dividerMarginBottom = d(cfg, "margin_bottom"), topInset = d(cfg, "top_inset"),
                        hasExplicitMargin = explicit, containerTop = d(pad, "top"), containerBottom = d(pad, "bottom"),
                    )
                    val ctx = c.optJSONObject("context")
                    ai.appdna.sdk.paywalls.PaywallSectionBox.box(input, d(ctx, "layout_spacing"), ctx?.opt("hero_top") == true)
                        ?.let { b -> listOf(whole(b.top), whole(b.bottom)) }
                }
            }
            "resolve_paywall_text_pitch" -> {
                fun whole(v: Double): Any = if (v % 1.0 == 0.0) v.toInt() else v
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_text_pitch without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.paywalls.PaywallTextPitch.lineHeight(c.getString("role"), (c.opt("font_size") as? Number)?.toDouble())?.let { whole(it) }
                }
            }
            "resolve_paywall_cta_label_weight" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_cta_label_weight without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val cfg = cases.getJSONObject(i).getJSONObject("config")
                    ai.appdna.sdk.paywalls.resolveCtaWeight(if (cfg.has("cta_font_weight")) cfg.getString("cta_font_weight") else null).weight
                }
            }
            "resolve_paywall_restore_font_size" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_restore_font_size without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val cfg = cases.getJSONObject(i).getJSONObject("config")
                    val v = ai.appdna.sdk.paywalls.PaywallPurchaseElements.restoreLineFontSize((cfg.opt("restore_font_size") as? Number)?.toFloat())
                    if (v % 1f == 0f) v.toInt() else v.toDouble()
                }
            }
            "resolve_progress_bar_inset" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_progress_bar_inset without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    ai.appdna.sdk.onboarding.ProgressBarInset.horizontal(if (c.has("progress_style")) c.getString("progress_style") else null).toInt()
                }
            }
            "resolve_slider_headline_value_line" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_slider_headline_value_line without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val fc = cases.getJSONObject(i).getJSONObject("field_config").let { o -> o.keys().asSequence().associateWith { o.get(it) as Any? } }
                    ai.appdna.sdk.onboarding.SliderHeadline.valueLineHeight(fc).let { v -> if (v % 1.0 == 0.0) v.toInt() else v }
                }
            }
            "resolve_container_children" -> runContainerChildren(action, spy)
            "resolve_rating_answer" -> runRatingAnswer(action, spy)
            "resolve_loading_variant" -> runLoadingVariant(action, spy)
            "resolve_loading_spinner_colour" -> runLoadingSpinnerColour(action, spy)
            "resolve_custom_view_fallback" -> runCustomViewFallback(action, spy)
            "resolve_warning_banner_ink" -> runWarningBannerInk(action, spy)
            "resolve_button_label_ink" -> runButtonLabelInk(action, spy)
            // The REAL ButtonLabelTypography ButtonBlock draws its label with: the weight, 100-900.
            "resolve_button_label_weight" -> runButtonLabelWeight(action, spy)
            // The REAL FormFieldLabelWeight a form field's label is drawn at, 100-900.
            "resolve_form_field_label_weight" -> runFormFieldLabelWeight(action, spy)
            // The REAL BlockFullBleed.stepHorizontalInset the step is padded with.
            "resolve_step_horizontal_inset" -> runStepHorizontalInset(action, spy)
            "resolve_image_loading_look" -> runImageLoadingLook(action, spy)
            "resolve_row_fill" -> runRowFill(action, spy)
            // The REAL RowChildWidth RowBlock lays each child out with.
            "resolve_row_child_width" -> runRowChildWidth(action, spy)
            // An index read and its item / mega-doc reads, through the REAL RemoteConfigManager sections.
            "apply_config_index" -> runApplyConfigIndex(action, spy)
            "resolve_dropdown_field_ink" -> runDropdownFieldInk(action, spy)
            "resolve_summary_tile_fit" -> runSummaryTileFit(action, spy)
            "resolve_gallery_title_ink" -> runGalleryTitleInk(action, spy)
            "build_push_token_body" -> runPushTokenBody(action, spy)
            "build_push_token_fcm_project" -> runPushTokenFcmProject(action, spy)
            "resolve_block_container_style" -> runBlockContainerStyle(action, spy)
            "measure_badge_placement" -> runBadgePlacement(action, spy)
            "resolve_text_input_border" -> runTextInputBorder(action, spy)
            "resolve_element_size" -> runElementSize(action, spy)
            // The REAL rowPercentContainer a row hands its percentage children.
            "resolve_row_percent_widths" -> runRowPercentWidths(action, spy)
            // the REAL SurfaceChrome.resolve every survey + message view draws with.
            "resolve_surface_chrome" -> runSurfaceChrome(action, spy)
            // the design system's spacing + input tokens as a flow draws them (DesignSystemLayoutFixtureDriver.kt).
            "resolve_design_system_layout" -> spy.state["results"] = DesignSystemLayoutFixtureDriver.run(action)
            // Keys whose type depends on the element they sit on, through the real block and paywall decoders.
            "decode_shared_type_keys" -> runSharedTypeKeys(action, spy)
            // Live validation through the host (RemoteValidationFixtureDriver.kt).
            "remote_validation_script" -> spy.state.putAll(ai.appdna.sdk.onboarding.RemoteValidationFixtureDriver.runScript(fixtureName, config, sessionData, action, fixtureJson))
            "decode_validation_result" -> spy.state.putAll(ai.appdna.sdk.onboarding.RemoteValidationFixtureDriver.decode(action))
            // A segmented answer's line limit: the constant FormInputSegmentedBlock draws with
            // (SegmentedLabelWrapRenderTest proves the view draws it).
            "resolve_segmented_label" -> spy.state["max_lines"] = ai.appdna.sdk.onboarding.SEGMENTED_LABEL_MAX_LINES
            "measure_block_placement" -> runBlockPlacement(action, spy)
            "measure_block_margin" -> runBlockMargin(action, spy)
            "parse_colour" -> runParseColour(action, spy)
            "unfold_blockquotes" -> runUnfoldBlockquotes(action, spy)
            "normalise_markdown" -> runUnfoldBlockquotes(action, spy)
            "resolve_shadow" -> runResolveShadow(action, spy)
            "resolve_header_inset" -> runHeaderCloseInset(action, spy)
            "resolve_paywall_section_key_fallbacks" -> runPaywallSectionKeyFallbacks(action, spy)
            "resolve_paywall_cta_button_element" -> runPaywallCtaButtonElement(action, spy)
            "resolve_paywall_container_radius" -> runPaywallContainerRadius(action, spy)
            "resolve_close_first_section" -> runCloseFirstSection(action, spy)
            "resolve_close_geometry" -> runCloseGeometry(action, spy)
            "resolve_text_decoration" -> runTextDecoration(action, spy)
            "resolve_plan_border_width" -> runPlanBorderWidth(action, spy)
            "resolve_paywall_rebuild_looks" -> runPaywallRebuildLooks(action, spy)
            "resolve_page_gradient" -> runPageGradient(action, spy)
            "resolve_default_text_colour" -> runDefaultTextColour(action, spy)
            "resolve_paywall_page_ink" -> runPaywallPageInk(action, spy)
            "bottom_zone_overflows" -> runBottomZoneOverflows(action, spy)
            "bottom_zone_degrade" -> runBottomZoneDegrade(action, spy)
            "scroll_cue_visible" -> runPaywallScrollCue(action, spy)
            "split_plan_price" -> runSplitPlanPrice(action, spy)
            "resolve_plan_offer_colours" -> runPlanOfferColours(action, spy)
            "resolve_plan_card_tile" -> runPlanCardTile(action, spy)
            "resolve_unstyled_secondary_ink" -> runUnstyledSecondaryInk(action, spy)
            "resolve_icon_grid_icon" -> runIconGridIcon(action, spy)
            "resolve_paywall_restore_link" -> runPaywallRestoreLink(action, spy)
            "resolve_testimonial_card" -> runTestimonialCard(action, spy)
            "resolve_list_marker_ink" -> runListMarkerInk(action, spy)
            "resolve_element_container" -> runElementContainer(action, spy)
            "resolve_plan_period" -> runPlanPeriod(action, spy)
            "resolve_location_search" -> runLocationSearch(action, spy)
            "resolve_step_auto_advance" -> runStepAutoAdvance(action, spy)
            "resolve_select_advance_on_pick" -> runSelectAdvanceOnPick(action, spy)
            "resolve_select_answer_feedback" -> runSelectAnswerFeedback(action, spy)
            "resolve_select_advance_confirm" -> runSelectAdvanceConfirm(action, spy)
            "resolve_cta_dependencies" -> runCtaDependencies(action, spy)
            "resolve_block_bleed" -> runBlockBleed(action, spy)
            "resolve_block_look" -> runBlockLook(action, spy)
            "resolve_auto_advance_indicator" -> runAutoAdvanceIndicator(action, spy)
            "resolve_animated_image" -> runAnimatedImage(action, spy)
            "resolve_social_proof_variants" -> runSocialProofVariants(action, spy)
            "resolve_animated_loading_percent" -> runAnimatedLoadingPercent(action, spy)
            "resolve_slider_headline" -> runSliderHeadline(action, spy)
            "resolve_slider_headline_geometry" -> runSliderHeadlineGeometry(action, spy)
            "resolve_slider_headline_thumb" -> runSliderHeadlineThumb(action, spy)
            "resolve_input_trailing_button" -> runInputTrailingButton(action, spy)
            "resolve_text_gradient" -> runTextGradient(action, spy)
            "resolve_overlay_gradient" -> runOverlayGradient(action, spy)
            "resolve_loading_progress_rows" -> runLoadingProgressRows(action, spy)
            "resolve_measurement_ruler_labels" -> runMeasurementRulerLabels(action, spy)
            "resolve_measurement_ruler_ticks" -> runMeasurementRulerTicks(action, spy)
            "resolve_measurement_ruler_needle" -> runMeasurementRulerNeedle(action, spy)
            "resolve_measurement_compound" -> runMeasurementCompound(action, spy)
            "resolve_toggle_side_labels" -> runToggleSideLabels(action, spy)
            "resolve_measurement_ruler_major_tick_color" -> runMeasurementRulerMajorTickColor(action, spy)
            "resolve_chart" -> runChart(action, spy)
            "resolve_chart_extras" -> runChartExtras(action, spy)
            "resolve_chart_line_curve" -> runChartLineCurve(action, spy)
            "resolve_chart_grid_top" -> runChartGridTop(action, spy)
            "resolve_chart_stacked_pair" -> runChartStackedPair(action, spy)
            "resolve_features_layout" -> runFeaturesLayout(action, spy)
            "resolve_features_list_layout" -> runFeaturesListLayout(action, spy)
            "resolve_image_phone_frame" -> runImagePhoneFrame(action, spy)
            "resolve_header_badge" -> runHeaderBadge(action, spy)
            "resolve_image_top_bleed" -> runImageTopBleed(action, spy)
            "resolve_feature_row_style" -> runFeatureRowStyle(action, spy)
            "resolve_store_price" -> runStorePrice(action, spy)
            "resolve_plan_savings" -> runPlanSavings(action, spy)
            "resolve_plan_pack" -> runPlanPack(action, spy)
            "parse_blocks_leniently" -> runLenientBlocks(action, spy)
            "resolve_survey_choice_options" -> runSurveyChoiceOptions(action, spy)
            "resolve_survey_emoji_labels" -> runSurveyEmojiLabels(action, spy)
            "resolve_survey_question_subtitle" -> runSurveyQuestionSubtitle(action, spy)
            "resolve_survey_choice_display_style" -> runSurveyChoiceDisplayStyle(action, spy)
            "resolve_survey_content_items" -> runSurveyContentItems(action, spy)
            "resolve_survey_question_alignment" -> runSurveyQuestionAlignment(action, spy)
            "resolve_survey_question_image_position" -> runSurveyQuestionImagePosition(action, spy)
            "resolve_survey_question_image_style" -> runSurveyQuestionImageStyle(action, spy)
            "resolve_paywall_variant_looks" -> runPaywallVariantLooks(action, spy)
            "resolve_paywall_more_plans" -> runPaywallMorePlans(action, spy)
            "resolve_ruler_slider" -> runRulerSlider(action, spy)
            "resolve_unit_binding" -> runUnitBinding(action, spy)
            "resolve_paywall_faq_section" -> runPaywallFaqSection(action, spy)
            "decode_paywall_wrong_types" -> runPaywallWrongTypes(action, spy)
            "resolve_paywall_plan_text" -> runPaywallPlanText(action, spy)
            "resolve_paywall_purchase_elements" -> runPaywallPurchaseElements(action, spy)
            "resolve_comparison_table_block" -> runComparisonTableBlock(action, spy)
            "resolve_message_close_button_position" -> runMessageCloseButtonPosition(action, spy)
            "resolve_text_wrap" -> runTextWrap(action, spy)
            "resolve_survey_pages" -> runSurveyPages(action, spy)
            "resolve_inline_rich_text" -> runInlineRichText(action, spy)
            "resolve_surface_presentation" -> runSurfacePresentation(action, spy)
            "resolve_message_content_blocks" -> runMessageContentBlocks(action, spy)
            "resolve_button_label_colour" -> runButtonLabelColour(action, spy)
            "resolve_surface_column" -> runSurfaceColumn(action, spy)
            "resolve_surface_layout" -> runSurfaceLayout(action, spy)
            "resolve_onboarding_celebration" -> runOnboardingCelebration(action, spy)
            "resolve_block_collapse" -> runBlockCollapse(action, spy)
            "resolve_banner_icon" -> runBannerIcon(action, spy)
            "resolve_celebration_palette" -> runCelebrationPalette(action, spy)
            "resolve_google_mark_chip" -> runGoogleMarkChip(action, spy)
            "resolve_deferred_link_pasteboard" -> runDeferredLinkPasteboard(action, spy)
            "resolve_facebook_mark_variant" -> runFacebookMarkVariant(action, spy)
            "resolve_agreement_consents" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_agreement_consents without cases")
                fun plain(x: Any?): Any? = when (x) {
                    is org.json.JSONArray -> (0 until x.length()).map { plain(x.get(it)) }
                    is org.json.JSONObject -> x.keys().asSequence().associateWith { plain(x.get(it)) }
                    org.json.JSONObject.NULL -> null
                    else -> x
                }
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
                    val fieldId = v.optString("field_id", "agree")
                    val consents = ai.appdna.sdk.core.AgreementConsents.parse(plain(v.opt("consents")))
                    @Suppress("UNCHECKED_CAST")
                    val values = (plain(v.opt("values")) as? Map<String, Any?>) ?: emptyMap()
                    val missing = ai.appdna.sdk.core.AgreementConsents.firstMissing(fieldId, consents, values)
                    consents.joinToString(",") { it.id } + "|" + (missing?.let { "blocked:$it" } ?: "advance")
                }
            }
            "resolve_heading_color_runs" -> {
                val cases = action.optJSONArray("cases") ?: unsupported("resolve_heading_color_runs without cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    ai.appdna.sdk.core.HeadingColorRuns.has(cases.getJSONObject(i).optJSONObject("value")?.optString("text") ?: "")
                }
            }
            "resolve_survey_sentiment" -> runSurveySentiment(action, spy)
            "resolve_survey_thank_you" -> runSurveyThankYou(action, spy)
            "resolve_likert_bounds" -> runLikertBounds(action, spy)
            "resolve_compact_picker_height" -> runCompactPickerHeight(action, spy)
            "resolve_nav_back_glyph" -> runNavBackGlyph(action, spy)
            "resolve_link_underline" -> runLinkUnderline(action, spy)
            "resolve_number_wheel_rows" -> runNumberWheelRows(action, spy)
            "resolve_flow_background" -> runFlowBackground(action, spy)
            "resolve_nav_chrome" -> runNavChrome(action, spy)
            "resolve_calendar_month" -> runCalendarMonth(action, spy)
            "resolve_toggle_label_style" -> runToggleLabelStyle(action, spy)
            "resolve_step_presentation" -> runStepPresentation(action, spy)
            "resolve_page_dot_widths" -> runPageDotWidths(action, spy)
            "resolve_guarantee_icon" -> runGuaranteeIcon(action, spy)
            "resolve_icon_name" -> runIconName(action, spy)
            "resolve_warning_banner_chrome" -> runWarningBannerChrome(action, spy)
            "resolve_toggle_settings" -> runToggleSettings(action, spy)
            "resolve_in_step_visibility" -> runVisibilityInStepScope(action, spy)
            "resolve_field_input_style" -> runFieldInputStyle(action, spy)
            "resolve_plan_order" -> runPlanOrder(action, spy)
            "resolve_progress_skip_target" -> runProgressSkipTarget(action, spy)
            "resolve_countdown_progress" -> runCountdownProgress(action, spy)
            "resolve_countdown_variant" -> runCountdownVariant(action, spy)
            "resolve_named_icon_library" -> runNamedIconLibrary(action, spy)
            "resolve_segmented_presentation" -> runSegmentedPresentation(action, spy)
            "resolve_segmented_default" -> runSegmentedDefault(action, spy)
            "resolve_select_default" -> runSelectDefault(action, spy)
            // The measurement wheel's palette and the date picker's style (onboarding/PickerFixtureDrivers.kt).
            "resolve_measurement_palette" ->
                spy.state["results"] = ai.appdna.sdk.onboarding.PickerFixtureDrivers.palettes(casesOf(action))
            "resolve_measurement_linear" ->
                spy.state["results"] = ai.appdna.sdk.onboarding.PickerFixtureDrivers.linear(casesOf(action))
            "resolve_date_picker_style" ->
                spy.state["results"] = ai.appdna.sdk.onboarding.PickerFixtureDrivers.datePickerStyle(casesOf(action))
            "resolve_date_range" ->
                spy.state["results"] = ai.appdna.sdk.onboarding.PickerFixtureDrivers.dateRange(casesOf(action))
            "resolve_survey_answer_events" -> runSurveyAnswerEvents(action, spy)
            // Every tracked event (SDK and host) → message / survey trigger evaluation, once.
            "survey_lifecycle" -> runSurveyLifecycle(action, spy)
            "dispatch_triggers" -> runDispatchTriggers(action, spy)
            "resolve_rive_input_kind" -> runRiveInputKind(action, spy)
            "track_events_with_observer" -> runEventObserver(action, spy)
            // content_version / content_source_id on every surface event (ContentStampFixtureDriver).
            "emit_surface_events" -> runEmitSurfaceEvents(action, spy)
            // The paywall's separate Back button (PaywallBackFixtureDriver).
            "tap_paywall_back" -> runTapPaywallBack(action, spy)
            // WHICH copy of content_blocks the real parser resolves, per step shape.
            "resolve_content_blocks" -> runResolveContentBlocks(action, spy)
            "countdown_initial_seconds" -> runCountdownInitialSeconds(action, spy)
            "form_date_bounds" -> runFormDateBounds(action, spy)
            "map_interactive_plan" -> runMapInteractivePlan(action, spy)
            // getLocationData over the stored answer.
            "location_data_from_answer" -> runLocationDataFromAnswer(action, spy)
            // What a location field stores (the one rule both writers use), read back.
            "location_answer_from_input" -> runLocationAnswerFromInput(action, spy)
            "location_suggestion_display" -> runLocationSuggestionDisplay(action, spy)
            // The ONE location state holder both surfaces bind to: search, tap → resolve, field text.
            "location_resolve_request" -> runLocationResolveRequest(action, spy)
            "location_field_text" -> runLocationFieldText(action, spy)
            // Google's attribution: the field's, and an onboarding step's credit
            // (onboarding/GoogleAttributionFixtureDrivers.kt).
            "location_field_attribution" -> runLocationFieldAttribution(action, spy)
            "google_attribution_backdrop" -> runGoogleAttributionBackdrop(action, spy)
            "status_bar_shade" -> runStatusBarScrim(action, spy)
            "markdown_links" -> runMarkdownLinks(action, spy)
            "onboarding_google_credit" -> runOnboardingGoogleCredit(action, spy)
            // The core rule every wrapper bridge's auth gate and decoder use.
            "bridge_step_advance_reply" -> runBridgeStepAdvanceReply(action, spy)
            "advance_gate" -> runAdvanceGate(action, spy)
            // sign-in.
            "auth_step_redaction" -> runAuthStepRedaction(action, spy)
            "forgot_password_target" -> runForgotPasswordTarget(action, spy)
            "sign_in_decision" -> runSignInDecision(action, spy)
            "decode_sign_in_reply" -> runDecodeSignInReply(action, spy)
            "auth_unhandled_decision" -> runAuthUnhandledDecision(action, spy)
            "step_self_advance" -> runStepSelfAdvance(action, spy)
            "sign_in_test_mode" -> runSignInTestMode(action, spy)
            "no_delegate_refusal" -> runNoDelegateRefusal(action, spy)
            // Billing — the REAL billing core, FakeBillingClient-driven.
            "billing_ownership" -> runBillingOwnership(action, spy)
            "billing_setup_report" -> runBillingSetupReport(action, spy)
            "purchase_completion_plan" -> runPurchaseCompletionPlan(action, spy)
            "delivery_queue" -> runDeliveryQueue(action, spy)
            "decode_verify_reply" -> runDecodeVerifyReply(action, spy)
            "derive_app_account_token" -> runDeriveAppAccountToken(action, spy)
            "existing_purchase_claim" -> runExistingPurchaseClaim(action, spy)
            "entitlement_snapshot_merge" -> runEntitlementSnapshotMerge(action, spy)
            "trial_price" -> runTrialPrice(action, spy)
            "subscription_snapshot_diff" -> runSubscriptionSnapshotDiff(action, spy)
            else -> unsupported("no driver for action.kind=$kind")
        }
        assertExpectations(spy)
    }

    // ---------------------------------------------------------------------------------------------
    // emit_surface_events — the REAL managers emit, the driver only plays the user
    // ---------------------------------------------------------------------------------------------

    /**
     * Each served item in `setup.config.items`, in order, presented and driven through
     * [ContentStampFixtureDriver]; what is observed is the envelopes the SDK persisted for that item,
     * narrowed to the event names its `drive` list asks about (the fixture's stated contract).
     */
    private fun runEmitSurfaceEvents(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        // The paywall close, permission, message and billing sites emit through the static AppDNA tracker.
        AppDNA.installEventTrackerForTest(p.tracker)
        val items = config?.optJSONArray("items") ?: unsupported("emit_surface_events without setup.config.items")
        val drive = action.optJSONObject("drive") ?: unsupported("emit_surface_events without action.drive")
        val surface = action.getString("surface")
        val driver = ContentStampFixtureDriver(ctx, p.tracker, action) { unsupported(it) }
        var seen = 0
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i).asMap().filterValues { it != null }.mapValues { it.value!! }
            val id = item["id"] as? String ?: unsupported("emit_surface_events: items[$i] has no id")
            val names = drive.optJSONArray(id)?.let { a -> (0 until a.length()).map { a.getString(it) } }
                ?: unsupported("emit_surface_events: action.drive has no list for $id")
            driver.drive(surface, item, names)
            val all = p.envelopes()
            spy.events += all.drop(seen).map { it.toEventPair() }.filter { it.first in names }
            seen = all.size
        }
    }

    /** `tap_paywall_back`: the REAL manager and bridge emit and route; the driver only taps Back. */
    private fun runTapPaywallBack(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        val cfg = (config ?: unsupported("tap_paywall_back without setup.config")).asMap()
            .filterValues { it != null }.mapValues { it.value!! }
        val driver = PaywallBackFixtureDriver(ctx, p.tracker) { unsupported(it) }
        val state = driver.drive(action, cfg) { name, args -> spy.delegateCalls.add(name to args) }
        spy.state.putAll(state)
        if (action.optString("presented_by", "host") == "host") {
            spy.state["paywall_dismissed"] = spy.delegateCalls.any { it.first == "onPaywallDismissed" }
        }
        // Only the paywall's own events are part of this contract.
        spy.events += p.envelopes().map { it.toEventPair() }.filter { it.first.startsWith("paywall_") }
    }

    // ---------------------------------------------------------------------------------------------
    // action_dispatch / step_advance — the REAL OnboardingAdvance state machine
    // ---------------------------------------------------------------------------------------------

    /** Builds the flow the fixture describes, so OnboardingAdvance can run against a real config. */
    private fun flowFromSetup(): OnboardingFlowConfig {
        val cfg = config ?: JSONObject()
        val stepsArr = cfg.optJSONArray("steps")
        val steps: List<OnboardingStep> = if (stepsArr != null) {
            (0 until stepsArr.length()).mapNotNull { i ->
                val m = stepsArr.getJSONObject(i).asMap().toMutableMap()
                m["id"] = m["step_id"] ?: m["id"]
                OnboardingConfigParser.parseStepForTest(m.filterValues { it != null }.mapValues { it.value!! })
            }
        } else {
            // A single-step fixture: the config IS the step.
            val m = cfg.asMap().toMutableMap()
            m["id"] = m["step_id"] ?: m["id"]
            m["config"] = m["config"] ?: cfg.asMap()
            listOfNotNull(
                OnboardingConfigParser.parseStepForTest(m.filterValues { it != null }.mapValues { it.value!! }),
            )
        }
        if (steps.isEmpty()) unsupported("setup.config describes no parseable onboarding step")

        // A single-step fixture whose next_step_rules point at steps it doesn't spell out (e.g.
        // `welcome_step`) is describing a flow, not a step. Materialise the referenced targets so
        // the REAL rule evaluator has somewhere to route to — otherwise every rule "misses" and the
        // fixture would be asserting the fallback path instead of the one it names.
        val referenced = steps.flatMap { s ->
            (s.next_step_rules.orEmpty() + s.config.next_step_rules.orEmpty()).map { it.target_step_id }
        }
            // The SDK's own classifier decides what is a STEP target vs a graph node (paywall
            // trigger / end / analytics) — the runner does not guess.
            .mapNotNull { (classifyRuleTarget(it) as? RuleTarget.Step)?.stepId }
            .filter { t -> steps.none { it.id == t } }
        val stubs = referenced.distinct().mapNotNull { id ->
            OnboardingConfigParser.parseStepForTest(mapOf("id" to id, "type" to "value_prop", "config" to emptyMap<String, Any>()))
        }
        return OnboardingFlowConfig(
            id = cfg.optString("id", "fixture_flow"),
            name = cfg.optString("name", "fixture"),
            version = 1,
            steps = (steps + stubs).toImmutableList(),
            settings = OnboardingSettings(),
            // The flow's graph nodes, as the device copy carries them: an `analytics_event` node's `event_name` and
            // `next_target` are what a rule routed through it fires and lands on (the console's published shape for a rule to a `screen_` step).
            graph_nodes = cfg.optJSONObject("graph_nodes")?.asMap(),
        )
    }

    private fun responsesFromSetup(): Map<String, Any> =
        (sessionData.optJSONObject("responses") ?: JSONObject()).asMap()
            .filterValues { it != null }
            .mapValues { it.value!! }

    private fun hookResult(hook: JSONObject): StepAdvanceResult = when (val k = hook.getString("kind")) {
        "proceed" -> StepAdvanceResult.Proceed
        "proceed_with_data" -> StepAdvanceResult.ProceedWithData(
            (hook.optJSONObject("data") ?: JSONObject()).asMap().filterValues { it != null }.mapValues { it.value!! },
        )
        "block" -> StepAdvanceResult.Block(hook.optString("message", ""))
        "skip_to" -> StepAdvanceResult.SkipTo(hook.getString("step_id"))
        "stay" -> StepAdvanceResult.Stay(if (hook.isNull("message")) null else hook.optString("message"))
        "complete" -> StepAdvanceResult.Complete
        "complete_with_deep_link" -> StepAdvanceResult.CompleteWithDeepLink(hook.optString("url", ""))
        else -> unsupported("no driver for hook_result.kind=$k")
    }

    /**
     * Applies a hook result through the REAL [OnboardingAdvance] machine and folds the outcome into
     * the spy exactly as `OnboardingFlowHost` folds it into its Compose state.
     */
    private fun applyAdvance(
        flow: OnboardingFlowConfig,
        currentIndex: Int,
        responses: Map<String, Any>,
        result: StepAdvanceResult,
        spy: Spy,
        tracker: EventTracker,
        /** False for a plain tap — no hook ran, so the SDK emits no hook event. */
        hookRan: Boolean = true,
        pressedButtonId: String? = null,
        authAction: String? = null,
    ) {
        val step = flow.steps.getOrNull(currentIndex)
        // PLUMBING: `trackHookEvent(...)` is a closure inside @Composable OnboardingFlowHost. The
        // event NAME and the `result` discriminator both come from SDK constants/functions, so a
        // rename in the SDK breaks this fixture — which is the whole point of the seam.
        if (hookRan) {
            tracker.track(
                ONBOARDING_HOOK_COMPLETED_EVENT,
                buildMap {
                    put("flow_id", flow.id)
                    step?.let { put("step_id", it.id) }
                    put("result", stepAdvanceResultName(result))
                    (result as? StepAdvanceResult.SkipTo)?.let { put("target_step_id", it.stepId) }
                },
            )
        }

        val outcome = OnboardingAdvance.apply(
            flow, currentIndex, responses, result, pressedButtonId = pressedButtonId, authAction = authAction,
        )
        spy.state["opened_url"] = null

        for (e in outcome.events) tracker.track(e.name, e.props)

        when (val nav = outcome.navigation) {
            is OnboardingAdvance.Navigation.GoToIndex -> {
                spy.state["current_step_index"] = nav.index
                spy.state["current_step_id"] = flow.steps.getOrNull(nav.index)?.id
                spy.state["advancement_paused"] = false
            }
            is OnboardingAdvance.Navigation.Stay -> {
                spy.state["current_step_index"] = currentIndex
                spy.state["current_step_id"] = step?.id
                spy.state["advancement_paused"] = true
            }
            is OnboardingAdvance.Navigation.CompleteFlow -> {
                spy.state["current_step_index"] = currentIndex
                spy.state["is_presenting"] = false
                spy.state["flow_completed"] = true
                // exactly as the flow host's `applyOutcome`: the completion link is recorded before
                // completion, and the REAL completion path takes it and hands it to the opener (captured here).
                outcome.completionLink?.let { PendingCompletionRoute.record(it) }
                // The SDK owns the completion contract — the event name, the props, and the order the
                // delegate is called in. Drive it rather than re-describe it.
                OnboardingCompletion.complete(
                    flowId = flow.id,
                    totalSteps = flow.steps.size,
                    durationMs = 0,
                    responses = outcome.responses,
                    track = { name, props -> tracker.track(name, props) },
                    delegate = RecordingOnboardingDelegate(spy),
                    // Captured instead of `ACTION_VIEW` (the production opener in OnboardingFlowManager).
                    openRoute = { route -> spy.state["opened_url"] = route; true },
                )
            }
            is OnboardingAdvance.Navigation.PresentPaywallTrigger -> {
                spy.state["paywall_trigger_node"] = nav.nodeId
            }
        }
        spy.state["responses"] = outcome.responses
        spy.state["show_success_banner"] = outcome.banner is OnboardingAdvance.Banner.Success
        spy.state["show_error_banner"] = outcome.banner is OnboardingAdvance.Banner.Error
        (outcome.banner as? OnboardingAdvance.Banner.Success)?.let { spy.state["success_message"] = it.message }
        (outcome.banner as? OnboardingAdvance.Banner.Error)?.let { spy.state["error_message"] = it.message }
    }

    private fun runSubmitForm(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val flow = flowFromSetup()
        val stepId = action.optString("step_id", "")
        val currentIndex = flow.steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)
        val data = (action.optJSONObject("data") ?: JSONObject()).asMap()

        // An `action_dispatch` fixture is about the dispatch itself: a submitted form whose `data`
        // carries an auth `action` (reset_password, login, ...) goes through the SDK's REAL
        // emitAuthAction, which is what hands the host the action + the collected fields (and which
        // refuses to emit at all without a registered delegate). A `step_advance` fixture asserts
        // only the advance machine — the dispatch already happened before its hook fired.
        val authAction = (data["action"] as? String)
            ?.takeIf { fixtureJson.optString("category") == "action_dispatch" }
        if (authAction != null) {
            val delegate = RecordingOnboardingDelegate(spy)
            AppDNA.onboarding.setDelegate(delegate)
            emitAuthAction(
                action = authAction,
                actionValue = null,
                toggleValues = emptyMap(),
                inputValues = data.filterKeys { it != "action" }.filterValues { it != null }.mapValues { it.value!! },
                onNext = { emitted -> recordAuthEmission(emitted, spy) },
                onError = { msg -> spy.errors.add("auth_action_blocked" to msg) },
                // The gate now reads the RENDERER's delegate (the one `present` was given), not the
                // global `AppDNA.onboarding.listener` — they are different references and only the
                // former is what `onBeforeStepAdvance` is actually called on.
                delegate = delegate,
            )
        }

        val hook = action.optJSONObject("hook_result")
            ?: unsupported("submit_form without a hook_result — the SDK's advance path needs a StepAdvanceResult")
        // The submitted step data is already in `responses[stepId]` by the time the hook returns —
        // `onNext(data)` writes it before onBeforeStepAdvance is awaited. Hook-merged data lands on
        // top of it, which is exactly what OnboardingAdvance.mergeData is being asked to prove.
        val responses = responsesFromSetup().toMutableMap()
        if (data.isNotEmpty() && stepId.isNotEmpty()) {
            responses[stepId] = data.filterValues { it != null }.mapValues { it.value!! }
        }
        applyAdvance(
            flow, currentIndex, responses, hookResult(hook), spy, p.tracker,
            pressedButtonId = action.optStringOrNull("pressed_button_id"),
            authAction = data["action"] as? String,
        )
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /** The webhook bridge: REAL parseWebhookResponse → REAL OnboardingAdvance. */
    private fun runFireHook(action: JSONObject, spy: Spy) {
        val hook = action.optString("hook", "")
        if (hook != "onBeforeStepAdvance") unsupported("no driver for hook=$hook")
        val p = Pipeline(fixtureName).also { pipeline = it }
        val flow = flowFromSetup()
        val stepId = action.optString("step_id", "")
        val currentIndex = flow.steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)

        val response = action.optJSONObject("webhook_response")
            ?: unsupported("fire_hook without a webhook_response")
        val body = response.optJSONObject("body")?.toString()
            ?: unsupported("fire_hook webhook_response has no body")
        val hookCfg = (config?.optJSONObject("before_advance_webhook"))?.let {
            StepHookConfig(enabled = true, webhook_url = it.optString("url", ""))
        } ?: StepHookConfig(enabled = true, webhook_url = "")

        val result = parseWebhookResponse(body, hookCfg)
        applyAdvance(flow, currentIndex, responsesFromSetup(), result, spy, p.tracker)
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /**
     * `tap_sheet_button`: REAL [blockSheetButtonRoute], the rule for a button inside a sheet. An option
     * sheet opens a `link` (the button renderer opens it itself, outside the how-to); the "Add widget"
     * how-to forwards every action and opens nothing.
     */
    private fun runTapSheetButton(action: JSONObject, spy: Spy) {
        val cfg = config ?: JSONObject()
        val button = cfg.optJSONObject("button") ?: JSONObject()
        val sheet = action.optString("sheet", "").ifEmpty { cfg.optString("sheet", "") }
        val route = blockSheetButtonRoute(
            action = button.optString("action", ""),
            value = button.optStringOrNull("action_value"),
            opensLinks = sheet == "option",
        )
        spy.state["sheet_route"] = when (route) {
            BlockSheetRoute.Done -> "done"
            BlockSheetRoute.Close -> "close"
            is BlockSheetRoute.OpenLink -> "open_link"
            BlockSheetRoute.Ignored -> "ignored"
        }
        spy.state["opened_url"] = (route as? BlockSheetRoute.OpenLink)?.url
    }

    private fun runTapButton(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val cfg = config ?: JSONObject()
        val blockType = cfg.optString("type", "")

        // (a) social_login block — REAL socialProviderActions (the dual-emit contract).
        if (blockType == "social_login") {
            val provider = action.optString("provider_type", "")
            for (encoded in socialProviderActions(provider)) {
                val idx = encoded.indexOf(':')
                spy.delegateCalls.add(
                    "onAction" to mapOf(
                        "action" to encoded.substring(0, idx),
                        "value" to encoded.substring(idx + 1),
                    ),
                )
            }
            spy.state["current_step_index"] = 0
            spy.events += p.envelopes().map { it.toEventPair() }
            return
        }

        val flow = flowFromSetup()
        val stepId = action.optString("step_id", "")
        val currentIndex = flow.steps.indexOfFirst { it.id == stepId }.coerceAtLeast(0)
        val step = flow.steps[currentIndex]
        val buttonAction = action.optString("action", "").ifEmpty {
            cfg.optJSONObject("primary_button")?.optString("action", "") ?: ""
        }
        // The action's own `value` first: a CTA authored as a CONTENT BLOCK (which is how a flag CTA
        // is authored — `applyTo` scans `content_blocks`) has no `primary_button` to read from.
        // Absent, this is null and every existing fixture keeps reading `primary_button` as before.
        val buttonValue = action.optStringOrNull("value")
            ?: cfg.optJSONObject("primary_button")?.let {
                if (it.isNull("value")) null else it.optString("value")
            }
        val formData = (action.optJSONObject("form_data") ?: JSONObject()).asMap()
            .filterValues { it != null }.mapValues { it.value!! }

        when (buttonAction) {
            // (b0) permission CTA — the REAL emitPermissionAction seam. On the safe-fallback path
            // (an unsupported or blank permission type) the emission IS the advance: the host is told
            // what happened and the user is never stranded on a dead button.
            PERMISSION_ACTION -> {
                val delegate = RecordingOnboardingDelegate(spy)
                AppDNA.onboarding.setDelegate(delegate)
                val decision = emitPermissionAction(
                    configType = cfg.optStringOrNull("permission_type"),
                    layoutType = cfg.optJSONObject("layout")?.optStringOrNull("permission_type"),
                    actionValue = buttonValue,
                    toggleValues = emptyMap(),
                    inputValues = formData,
                    onNext = { payload ->
                        spy.delegateCalls.add(
                            "onAction" to mapOf(
                                "action" to payload?.get("action"),
                                "value" to payload?.get(PERMISSION_ACTION_VALUE_KEY),
                            ),
                        )
                    },
                )
                if (decision is PermissionActionDecision.SafeFallbackAdvance) {
                    applyAdvance(flow, currentIndex, formData, StepAdvanceResult.Proceed, spy,
                        p.tracker, hookRan = false)
                } else {
                    unsupported(
                        "permission type '${'$'}{(decision as PermissionActionDecision.RunPipeline).type}' is " +
                            "SUPPORTED, so the real SDK hands off to the OS permission pipeline — which needs " +
                            "an Activity. This fixture asserts the SAFE-FALLBACK path; use an unsupported type.",
                    )
                }
                spy.events += p.envelopes().map { it.toEventPair() }
                return
            }
            // (b) auth-class button — the REAL emitAuthAction dispatch (delegate-gated).
            "login", "register", "reset_password", "magic_link", "verify_email", "email_login",
            "resend_verification", "enable_biometric", "request_otp", "verify_otp", "logout",
            "change_password", "set_new_password", "delete_account", "update_profile",
            -> {
                val delegate = RecordingOnboardingDelegate(spy)
                AppDNA.onboarding.setDelegate(delegate)
                emitAuthAction(
                    action = buttonAction,
                    actionValue = buttonValue,
                    toggleValues = emptyMap(),
                    inputValues = formData,
                    onNext = { emitted -> recordAuthEmission(emitted, spy) },
                    onError = { msg -> spy.errors.add("auth_action_blocked" to msg) },
                    delegate = delegate,
                )
                // The SDK deliberately does NOT advance here: it waits for the host's
                // StepAdvanceResult from onBeforeStepAdvance.
                spy.state["advancement_paused"] = true
                spy.state["current_step_index"] = currentIndex
                spy.state["current_step_id"] = step.id
            }

            // (c) natural advance / completion — the REAL OnboardingAdvance machine. No hook ran,
            // so no hook event: the only events are the ones the machine itself produces.
            "next", "complete", "" -> {
                // REAL: permissionTypeForNext — the rule `handleAction("next")` runs first. A type
                // means the renderer hands off to the OS permission pipeline, which owns the advance,
                // so the step does not move here.
                val prompted = if (buttonAction == "next") {
                    permissionTypeForNext(
                        configType = step.config.permission_type,
                        layoutType = step.config.layout?.get("permission_type") as? String,
                        blocks = step.config.content_blocks,
                    )
                } else null
                spy.state["permission_prompted"] = prompted
                if (prompted != null) {
                    spy.state["current_step_index"] = currentIndex
                    spy.state["current_step_id"] = step.id
                } else {
                    applyAdvance(
                        flow, currentIndex, responsesFromSetup(), StepAdvanceResult.Proceed, spy, p.tracker,
                        hookRan = false,
                    )
                }
            }

            // (c2) flag CTA — records one key and advances. Drives the REAL `OnboardingCTAFlag`
            // (parse + the config-scanned `applyTo` fold) and then the REAL advance machine, which
            // is what proves the two halves the feature actually promises: the flag reaches the
            // host's completion responses, AND the flow goes exactly where it would have gone
            // without it. Reimplementing either half here would let the fixture pass with the SDK's
            // copy deleted.
            OnboardingCTAFlag.ACTION_NAME -> {
                /*
                 * The PAYLOAD comes from the SDK's own `StepAdvancePayload.build`, not from
                 * a copy assembled here. This branch used to merge the flag into its own map, so
                 * the fixture passed with the renderer's merge deleted — measured by poisoning it:
                 * 1878 tests, 0 failures. The runner was driving the real `parse` and `applyTo`
                 * and nothing about what an advance carries.
                 */
                val flag = OnboardingCTAFlag.parse(buttonValue)
                val merged = (
                    StepAdvancePayload.build(
                        inputValues = formData,
                        toggleValues = emptyMap(),
                        extra = flag?.let { mapOf(it.key to it.value) } ?: emptyMap(),
                    ) ?: emptyMap()
                    ).toMutableMap()
                val responses = responsesFromSetup().toMutableMap()
                responses[step.id] = merged
                responses.putAll(OnboardingCTAFlag.applyTo(responses, step, merged))
                applyAdvance(flow, currentIndex, responses, StepAdvanceResult.Proceed, spy, p.tracker,
                    hookRan = false)
            }

            // Records where to go and advances. Drives the REAL `PendingCompletionRoute` and the
            // REAL advance machine: the destination must survive AND the flow must still go where it
            // would have gone, because a CTA that opened on tap would leave every step behind it
            // unvisited.
            //
            // `take()` rather than a peek, deliberately: this is the same single-shot read the
            // completion performs, so the fixture also proves the route is CONSUMED. A peek would let
            // a route leak into the next flow and still pass.
            PendingCompletionRoute.ACTION_NAME -> {
                /*
                 * The step's own answers travel with this advance, because production
                 * calls the same collecting advance `next` does. This branch used to pass
                 * setup-only responses, so no fixture could see the payload half. The payload
                 * comes from the SDK's own assembly, not a copy.
                 */
                PendingCompletionRoute.record(buttonValue)
                val routeResponses = responsesFromSetup().toMutableMap()
                StepAdvancePayload.build(formData, emptyMap())?.let { routeResponses[step.id] = it }
                applyAdvance(flow, currentIndex, routeResponses, StepAdvanceResult.Proceed, spy,
                    p.tracker, hookRan = false)
                spy.state["pending_completion_route"] = PendingCompletionRoute.take()
            }

            // Opens the share sheet and STAYS. The payload comes from the SDK's own
            // `ShareAction.payload` — the rule the button calls at the tap — applied to the tapped
            // block AS THE REAL PARSER DECODED IT, so a dropped `share_text` / `share_url` in the decoder
            // fails here as surely as a broken trim. The fixtures carry surrounding whitespace on
            // purpose: passing the raw fields through would not match.
            //
            // No advance: the tap never reaches handleAction (ButtonBlock opens the sheet itself), so
            // the step is the one the user tapped on. No event and no onAction, which the fixture's
            // empty `events` / `delegate_calls` assert against everything this runner records.
            ShareAction.ACTION_NAME -> {
                val buttonId = action.optString("button_id", "")
                fun find(blocks: List<ai.appdna.sdk.onboarding.ContentBlock>?): ai.appdna.sdk.onboarding.ContentBlock? {
                    for (b in blocks.orEmpty()) {
                        if (b.id == buttonId) return b
                        find(b.children)?.let { return it }
                        find(b.stack_children)?.let { return it }
                    }
                    return null
                }
                val block = find(step.config.content_blocks)
                    ?: unsupported("share: button '$buttonId' is not a content block of step '${step.id}'")
                val payload = ShareAction.payload(block.shareText, block.shareUrl)
                spy.state["share_sheet"] = payload?.let { mapOf("text" to it.text, "url" to it.url) }
                spy.state["current_step_id"] = step.id
                spy.state["current_step_index"] = currentIndex
            }

            "permission" -> unsupported(
                "button action=permission. iOS emits onAction(permission, <value>) then advances " +
                    "(OnboardingRenderer.swift:1525-1529). Android instead runs `runPermissionPipeline()`, " +
                    "a closure inside @Composable OnboardingFlowHost that fires the OS prompt and reads the " +
                    "permission type from `layout.permission_type` — it never emits an onAction-shaped " +
                    "callback and has no seam a unit test can reach. GENUINE SDK GAP",
            )

            else -> unsupported("no driver for button action=$buttonAction")
        }
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /**
     * emitAuthAction hands the host `{action, ...inputValues}` via onNext — that IS Android's
     * onAction. Re-shape it into the fixture's {action, value} pair; nothing here decides anything.
     */
    private fun recordAuthEmission(emitted: Map<String, Any>?, spy: Spy) {
        val data = emitted ?: return
        val name = data["action"] as? String ?: return
        val rest = data.filterKeys { it != "action" }
        val value: Any? = when {
            rest.isEmpty() -> data["action_value"]
            rest.size == 1 && rest.containsKey("action_value") -> rest["action_value"]
            else -> rest.filterKeys { it != "action_value" }
        }
        spy.delegateCalls.add("onAction" to mapOf("action" to name, "value" to value))
    }

    private class RecordingOnboardingDelegate(private val spy: Spy) : AppDNAOnboardingDelegate {
        override fun onOnboardingCompleted(flowId: String, responses: Map<String, Any>) {
            spy.delegateCalls.add(
                "onOnboardingCompleted" to mapOf("flowId" to flowId, "responses" to responses),
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // config_overrides — REAL StepConfig.applyingOverride
    // ---------------------------------------------------------------------------------------------

    private fun runShowScreen(action: JSONObject, spy: Spy) {
        val stepId = action.optString("step_id", "")
        val step = flowFromSetup().steps.firstOrNull { it.id == stepId }
            ?: unsupported("show_screen: step $stepId not in setup.config")

        val overrideJson = sessionData.optJSONObject("step_overrides")?.optJSONObject(stepId)
        val merged = if (overrideJson == null) step.config else step.config.applyingOverride(
            StepConfigOverride(
                title = overrideJson.optStringOrNull("title"),
                subtitle = overrideJson.optStringOrNull("subtitle"),
                ctaText = overrideJson.optStringOrNull("cta_text"),
            ),
        )
        spy.state["rendered_title"] = merged.title
        spy.state["rendered_subtitle"] = merged.subtitle
        spy.state["rendered_cta_text"] = merged.cta_text
    }

    // ---------------------------------------------------------------------------------------------
    // event_emission — REAL EventTracker → EventQueue → EventDatabase
    // ---------------------------------------------------------------------------------------------

    private fun runTrackEvent(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val name = action.optString("event_name", action.optString("event", ""))
        val props = (action.optJSONObject("properties") ?: JSONObject()).asMap()
            .filterValues { it != null }.mapValues { it.value!! }

        // context.screen is populated by the screen provider (NavigationInterceptor in production).
        val screen = props["screen_name"] as? String
        p.tracker.setScreenProvider { screen }
        // Through the PUBLIC AppDNA.track — the host path, which strips the reserved
        // `emitted_by` / `_appdna_origin` keys — with the capturing tracker installed.
        AppDNA.installEventTrackerForTest(p.tracker)
        // `setup.device_timezone` — installed as the JVM default zone (what `TimeZone.getDefault()`
        // reports) and restored after. The SDK reads it through the platform API; the driver never hands
        // it to the SDK.
        val savedZone = java.util.TimeZone.getDefault()
        fixtureJson.optJSONObject("setup")?.optString("device_timezone", "")?.takeIf { it.isNotEmpty() }?.let { id ->
            val zone = java.util.TimeZone.getTimeZone(id)
            assertEquals("[$fixtureName] setup.device_timezone '$id' is not an IANA zone", id, zone.id)
            java.util.TimeZone.setDefault(zone)
        }
        try {
            AppDNA.track(name, props)
            spy.events += p.envelopes().map { it.toEventPair() }
        } finally {
            java.util.TimeZone.setDefault(savedZone)
        }
        spy.state["current_screen"] = screen
    }

    // ---------------------------------------------------------------------------------------------
    // report_paying_user — the PUBLIC AppDNA.reportPayingUser, through the real
    // `track` path (which strips host-forgeable markers), with the capturing tracker installed.
    //
    // What this pins is the PROPERTY SHAPE the billing pipeline depends on: `source: "host"`
    // always, `price` in MAJOR units converted from the cents the API takes, and the optional
    // fields present only when supplied. There is deliberately no user id to pass — the SDK
    // attaches the identity it already holds, because an API accepting an arbitrary id would let a
    // host inflate or deflate its own bill.
    // ---------------------------------------------------------------------------------------------

    private fun runReportPayingUser(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        AppDNA.reportPayingUser(
            productId = action.optString("productId").takeIf { it.isNotEmpty() },
            priceCents = if (action.has("priceCents")) action.getInt("priceCents") else null,
            currency = action.optString("currency").takeIf { it.isNotEmpty() },
        )
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    private fun runIdentify(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val userId = action.getString("userId")
        // A null is passed the way a host passes one: `JSONObject.NULL` as a top-level value (the map's
        // values are non-null), a Kotlin null inside a map or a list.
        val raw = (action.optJSONObject("traits") ?: JSONObject()).asMap()
            .mapValues { it.value ?: JSONObject.NULL }.toMutableMap()
        // `location_traits`: each value is a location answer, passed as the SDK's own LocationData.
        action.optJSONObject("location_traits")?.asMap()?.forEach { (key, answer) ->
            raw[key] = ai.appdna.sdk.onboarding.locationDataFromAnswer(answer)
                ?: unsupported("location_traits.$key is not a location answer")
        }
        // `opaque_traits`: keys whose value is a host object that is not a JSON value.
        action.optJSONArray("opaque_traits")?.let { keys ->
            for (i in 0 until keys.length()) raw[keys.getString(i)] = OpaqueHostValue()
        }
        // Passed as the host passes them: the SDK's own identity store and buildIdentifyProps decide what
        // a trait value becomes.
        val traits: Map<String, Any> = raw

        val previousAnonId = p.identity.currentIdentity.anonId
        val previousUserId = p.identity.currentIdentity.userId
        p.identity.identify(userId, traits) // REAL identity transition
        // PLUMBING: AppDNA.identify() needs a configured SDK (Firestore/billing/network). The part
        // under test — the property SHAPE — is the SDK's own buildIdentifyProps.
        p.tracker.track(IDENTIFY_EVENT, buildIdentifyProps(userId, previousAnonId, previousUserId, traits))

        spy.events += p.envelopes().map { it.toEventPair() }
        spy.state["user_id"] = p.identity.currentIdentity.userId
        spy.state["user_traits"] = p.identity.currentIdentity.traits
    }

    /** A host object that is not a JSON value, for `opaque_traits`. */
    private class OpaqueHostValue

    /**
     * `identity/anonymous_id_*`: the PUBLIC `AppDNA.getAnonymousId()` read across the steps a host
     * goes through, over a REAL IdentityManager on the SDK's own storage. `relaunch` builds a new IdentityManager on
     * the same storage; `reinstall` empties the identity keys first (what clearing app data does). The reads are
     * reported as letters in order of first appearance, because the id itself is minted.
     */
    private fun runAnonymousIdLifecycle(action: JSONObject, spy: Spy) {
        val steps = action.getJSONArray("calls").let { a -> (0 until a.length()).map { a.getString(it) } }
        val storage = LocalStorage(ctx)
        fun wipe() { storage.remove("anon_id"); storage.remove("user_id"); storage.remove("user_traits") }
        wipe()
        var manager = IdentityManager(storage)
        AppDNA.setIdentityManagerForTest(manager)
        val reads = mutableListOf<String>()
        try {
            for (step in steps) {
                when (step) {
                    "read" -> reads += (AppDNA.getAnonymousId() ?: unsupported("getAnonymousId() was null after configure"))
                    "identify" -> manager.identify(action.optString("userId", "fixture_user"), null)
                    "reset" -> manager.reset()
                    "relaunch" -> { manager = IdentityManager(storage); AppDNA.setIdentityManagerForTest(manager) }
                    "reinstall" -> { wipe(); manager = IdentityManager(storage); AppDNA.setIdentityManagerForTest(manager) }
                    else -> unsupported("anonymous_id_lifecycle step '$step'")
                }
            }
        } finally {
            AppDNA.setIdentityManagerForTest(null)
            wipe()
        }
        val letters = LinkedHashMap<String, String>()
        spy.state["anonymous_id_reads"] = reads.map { id -> letters.getOrPut(id) { ('A' + letters.size).toString() } }
        val uuid = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
        spy.state["anonymous_id_format"] = if (reads.all { uuid.matches(it) }) "uuid_lowercase" else "other"
    }

    // ---------------------------------------------------------------------------------------------
    // audience_eval — REAL AudienceRuleSet + AudienceRuleEvaluator
    // ---------------------------------------------------------------------------------------------

    /**
     * evaluate_screen_trigger — the LIVE trigger decision, `ScreenManager.triggeredScreen`, which both
     * `evaluateTriggers` (every tracked event) and `onScreenAppeared` (every screen that appears) call.
     * Each case is one screen-index entry, parsed by `ScreenIndex.fromMap` as the index is, on a fresh
     * manager (its own frequency state). A case's `steps` run in order on that manager and record one
     * fired/not-fired each; a case without steps is one step. The trigger inputs a device would read
     * (`session_count`, `days_since_install`, `user_traits`) come from the case.
     */
    private fun runEvaluateScreenTrigger(action: JSONObject, spy: Spy) {
        val defaultEvent = action.optStringOrNull("event") ?: ""
        val cases = action.optJSONArray("cases") ?: unsupported("evaluate_screen_trigger without cases")
        spy.state["fired"] = (0 until cases.length()).map { i ->
            val case = cases.getJSONObject(i)
            val rules: Map<String, Any?> = case.optJSONObject("trigger_rules")?.asMap() ?: run {
                val trigger = mutableMapOf<String, Any?>("event_name" to defaultEvent)
                case.optJSONArray("conditions")?.let { trigger["conditions"] = it.asList() }
                mapOf("events" to listOf(trigger))
            }
            val manager = ai.appdna.sdk.screens.ScreenManager.newForTest()
            manager.updateIndex(ai.appdna.sdk.screens.ScreenIndex.fromMap(
                mapOf("screens" to listOf(mapOf("id" to "s1", "name" to "Screen", "trigger_rules" to rules))),
            ))
            val inputs = ai.appdna.sdk.screens.ScreenTriggerInputs(
                sessionCount = case.optInt("session_count", 1),
                daysSinceInstall = if (case.has("days_since_install") && case.isNull("days_since_install")) null
                    else case.optInt("days_since_install", 0),
            )
            @Suppress("UNCHECKED_CAST")
            val traits = (case.optJSONObject("user_traits")?.asMap()?.mapValues { it.value ?: JSONObject.NULL }
                ?: emptyMap()) as Map<String, Any>
            fun step(s: JSONObject): Boolean {
                @Suppress("UNCHECKED_CAST")
                val properties = s.optJSONObject("properties")?.asMap()?.filterValues { it != null } as Map<String, Any>?
                return manager.triggeredScreen(
                    event = s.optStringOrNull("event") ?: (if (s.has("screen")) "" else defaultEvent),
                    properties = properties,
                    currentScreenName = s.optStringOrNull("screen"),
                    inputs = inputs, traits = traits,
                ) != null
            }
            val steps = case.optJSONArray("steps")
            if (steps == null) step(case) else (0 until steps.length()).map { step(steps.getJSONObject(it)) }
        }
    }

    /**
     * the host's calls in order through the PUBLIC facade: `set` → [AppDNA.setAttribution] (the events
     * read back from the real pipeline), `relaunch` → memory dropped and storage re-attached as configure does,
     * `reset` → [AppDNA.reset]. Then `action.rules` is evaluated over what is stored.
     */
    private fun runSetAttribution(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        val store = ai.appdna.sdk.core.AttributionTargeting
        // a clean install: attach, wipe what an earlier fixture stored, attach again over empty storage.
        store.attach(ctx); store.resetForTest(); store.attach(ctx)
        try {
            val calls = action.getJSONArray("calls")
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i)
                when (val call = c.getString("call")) {
                    "set" -> AppDNA.setAttribution(c.getJSONObject("attribution").asMap())
                    "relaunch" -> store.relaunchForTest(ctx)
                    "reset" -> AppDNA.reset()
                    else -> unsupported("set_attribution call '$call'")
                }
            }
            spy.events += p.envelopes().map { it.toEventPair() }
            spy.state["stored_attribution"] = store.payload
            action.optJSONObject("rules")?.let { cfg ->
                val ruleSet = AudienceRuleSet.fromAny(cfg.asMap())
                    ?: unsupported("set_attribution: action.rules is not a parseable audience rule set")
                spy.state["audience_match"] = AudienceRuleEvaluator.evaluate(ruleSet, emptyMap())
            }
        } finally {
            AppDNA.installEventTrackerForTest(null)
            store.resetForTest()
        }
    }

    /** the host's calls a wrapper forwards: the public setAttribution, then each wait (null = 1500 ms). */
    private fun runSetAttributionBridge(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        val store = ai.appdna.sdk.core.AttributionTargeting
        store.attach(ctx); store.resetForTest(); store.attach(ctx)
        try {
            AppDNA.setAttribution(action.getJSONObject("attribution").asMap())
            val waits = action.getJSONArray("waits")
            val results = mutableListOf<Boolean>()
            for (i in 0 until waits.length()) {
                val ms = if (waits.isNull(i)) 1500L else waits.getLong(i)
                store.whenReady(ms, { _, _ -> unsupported("a wait scheduled a timer with a payload stored") }) { results += it }
            }
            spy.events += p.envelopes().map { it.toEventPair() }
            spy.state["wait_results"] = results
        } finally {
            AppDNA.installEventTrackerForTest(null)
            store.resetForTest()
        }
    }

    /** the REAL wait: `elapse` fires every timer the SDK scheduled; `relaunch` re-attaches storage. */
    private fun runAttributionWait(action: JSONObject, spy: Spy) {
        val store = ai.appdna.sdk.core.AttributionTargeting
        // a clean install: attach, wipe what an earlier fixture stored, attach again over empty storage.
        store.attach(ctx); store.resetForTest(); store.attach(ctx)
        val timers = mutableListOf<() -> Unit>()
        var scheduled = 0
        val results = mutableListOf<Boolean>()
        try {
            val calls = action.getJSONArray("calls")
            for (i in 0 until calls.length()) {
                when (val call = calls.getString(i)) {
                    "wait" -> store.whenReady(action.optLong("timeoutMs", 1500L), { _, fire -> scheduled++; timers += fire }) { results += it }
                    "elapse" -> { val due = timers.toList(); timers.clear(); due.forEach { it() } }
                    "set" -> store.store(action.getJSONObject("attribution").asMap())
                    "relaunch" -> { timers.clear(); store.relaunchForTest(ctx) }
                    else -> unsupported("attribution_wait call '$call'")
                }
            }
        } finally {
            store.resetForTest()
        }
        spy.state["wait_results"] = results
        spy.state["timers_scheduled"] = scheduled
    }

    /**
     * evaluate_content_audience — the `audience_rules` gate of in-app messages and surveys. `message`: the REAL
     * MessageManager trigger path (onEvent) on a fresh manager, over a message from the REAL config parser, with the
     * case's traits as the manager's trait source and no activity to draw on, so a message that passes every filter
     * is HELD — held = admitted. `survey`: the REAL SurveyConfig parser and `SurveyManager.audienceAllows` (the step
     * its onEvent runs). `survey_placement`: the REAL `ItemPlacementResolver.pickSurveyId`. Each case's `attribution`
     * is the stored payload, reset after.
     */
    private fun runEvaluateContentAudience(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("evaluate_content_audience needs action.cases")
        @Suppress("UNCHECKED_CAST")
        fun plain(o: JSONObject?): Map<String, Any> =
            (o?.asMap() ?: emptyMap()).filterValues { it != null } as Map<String, Any>
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val traits = plain(c.optJSONObject("user_traits"))
            ai.appdna.sdk.core.AttributionTargeting.payload = c.optJSONObject("attribution")?.asMap()
            try {
                when (val surface = c.getString("surface")) {
                    "message" -> {
                        val id = "fx_audience_msg_$i"
                        ctx.getSharedPreferences("ai.appdna.sdk.msg_freq", Context.MODE_PRIVATE).edit().clear().commit()
                        val messages = ai.appdna.sdk.messages.MessageConfigParser.parseMessages(
                            mapOf("messages" to mapOf(id to plain(c.getJSONObject("item")))),
                        )
                        val config = messages[id] ?: unsupported("evaluate_content_audience: case $i message did not parse")
                        val manager = MessageManager(
                            ctx,
                            { messages },
                            surface = object : ai.appdna.sdk.messages.MessageSurface {
                                override fun host(): android.app.Activity? = null
                                override fun show(
                                    messageId: String, activity: android.app.Activity, config: ai.appdna.sdk.messages.MessageConfig,
                                    onCTATap: (android.app.Activity) -> Unit, onDismiss: () -> Unit, onClosed: () -> Unit,
                                ) = Unit
                                override fun observeActivation(block: () -> Unit): () -> Unit = {}
                            },
                            userTraits = { traits },
                            // `segment_membership`: the server's answer, for this user unless
                            // `for_current_user` is false; `asked` defaults to the message's ids. Absent: no answer.
                            segmentUserKey = { "u:fixture-user" },
                            segmentAnswer = { segmentAnswerOf(c.optJSONObject("segment_membership"), config) },
                            requestSegments = { },
                        )
                        try {
                            manager.onEvent(config.trigger_rules.event, emptyMap())
                            idle()
                            id in manager.heldMessageIds
                        } finally {
                            manager.shutdown()
                        }
                    }
                    "survey" -> {
                        val config = ai.appdna.sdk.feedback.SurveyConfig.fromMap(plain(c.getJSONObject("item")))
                            ?: unsupported("evaluate_content_audience: case $i survey did not parse")
                        ai.appdna.sdk.feedback.SurveyManager.audienceAllows(config, traits)
                    }
                    "survey_placement" -> {
                        val items = c.getJSONArray("items")
                        val surveys = (0 until items.length()).associate { k ->
                            val m = plain(items.getJSONObject(k))
                            (m["id"] as String) to (ai.appdna.sdk.feedback.SurveyConfig.fromMap(m)
                                ?: unsupported("evaluate_content_audience: case $i survey ${m["id"]} did not parse"))
                        }
                        ai.appdna.sdk.core.ItemPlacementResolver.pickSurveyId(surveys, c.getString("placement"), traits) ?: "none"
                    }
                    else -> unsupported("evaluate_content_audience: unknown surface '$surface'")
                }
            } finally {
                ai.appdna.sdk.core.AttributionTargeting.payload = null
            }
        }
    }

    /** A fixture case's `segment_membership` as the membership answer the message gate reads. */
    private fun segmentAnswerOf(o: JSONObject?, config: ai.appdna.sdk.messages.MessageConfig): ai.appdna.sdk.core.SegmentMembership.Answer? {
        if (o == null) return null
        fun set(k: String): Set<String>? = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        return ai.appdna.sdk.core.SegmentMembership.Answer(
            userKey = if (o.optBoolean("for_current_user", true)) "u:fixture-user" else "u:someone-else",
            asked = set("asked") ?: (config.audience?.ids ?: emptySet()),
            memberOf = set("member_of") ?: emptySet(),
            unresolved = set("unresolved") ?: emptySet(),
            fetchedAtMs = System.currentTimeMillis(),
        )
    }

    private fun runEvaluateAudience(spy: Spy) {
        val cfg = config ?: unsupported("evaluate_audience without setup.config")
        val ruleSet = AudienceRuleSet.fromAny(cfg.asMap())
            ?: unsupported("evaluate_audience: setup.config is not a parseable audience rule set")

        val traits = userTraits.toMutableMap()
        // `days_since_install` is a DERIVED trait: production computes it from the install
        // timestamp; the fixture supplies the two epochs so the derivation is deterministic. The
        // SDK code under test is the evaluator, not the clock.
        val now = sessionData.opt("now_epoch_ms") as? Number
        val install = sessionData.opt("install_epoch_ms") as? Number
        if (now != null && install != null) {
            val days = ((now.toLong() - install.toLong()) / 86_400_000L).toInt()
            traits["days_since_install"] = days
            spy.state["days_since_install"] = days
        }
        // `setup.attribution` is the payload the app handed `setAttribution` (standard fields, raw
        // parameters under `raw`); absent, nothing is stored. Reset after, so no other fixture inherits it.
        ai.appdna.sdk.core.AttributionTargeting.payload = setup.optJSONObject("attribution")?.asMap()
        try {
            spy.state["audience_match"] = AudienceRuleEvaluator.evaluate(ruleSet, traits)
        } finally {
            ai.appdna.sdk.core.AttributionTargeting.payload = null
        }
    }

    // ---------------------------------------------------------------------------------------------
    // billing / config_overrides — REAL PaywallTriggerResolver + selectPaywallForPlacement
    // ---------------------------------------------------------------------------------------------

    private fun runShowPaywall(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val cfg = config ?: JSONObject()

        // (a) placement selection — REAL selectPaywallForPlacement (audience filter + priority).
        val placement = action.optStringOrNull("placement")
        if (placement != null) {
            val arr = cfg.optJSONArray("paywalls") ?: unsupported("show_paywall by placement without setup.config.paywalls")
            val paywalls: List<PaywallConfig> = (0 until arr.length()).mapNotNull { i ->
                val m = arr.getJSONObject(i).asMap().filterValues { it != null }.mapValues { it.value!! }
                PaywallConfigParser.parseSinglePaywall(m["id"] as String, m)
            }
            val match = selectPaywallForPlacement(paywalls, placement, userTraits)
            if (match != null) {
                // PLUMBING: PaywallManager.present() launches a real Activity. The selection — the
                // thing the fixture is about — is the SDK's.
                p.tracker.track("paywall_view", mapOf("paywall_id" to match.id, "placement" to placement))
            }
            spy.state["active_paywall_id"] = match?.id
            spy.state["is_presenting"] = match != null
            spy.events += p.envelopes().map { it.toEventPair() }
            return
        }

        // (b) onboarding paywall_trigger node — REAL PaywallTriggerResolver.decide.
        val nodeId = action.optStringOrNull("trigger_node_id")
            ?: unsupported("show_paywall with neither `placement` nor `trigger_node_id`")
        val flowId = action.optString("flow_id", cfg.optString("id", ""))
        val nodes = cfg.optJSONObject("graph_layout")?.optJSONArray("nodes")
            ?: unsupported("show_paywall trigger node without setup.config.graph_layout.nodes")
        val node = (0 until nodes.length()).map { nodes.getJSONObject(it) }
            .firstOrNull { it.optString("id") == nodeId }
            ?: unsupported("show_paywall: trigger node $nodeId not in graph_layout")
        val triggerData = node.optJSONObject("data")?.asMap()

        val outcome = PaywallTriggerResolver.decide(
            triggerData = triggerData,
            hasActiveSubscription = sessionData.optBoolean("has_active_subscription", false),
            runtimeLocked = false,
        )

        when (outcome) {
            is PaywallTriggerResolver.PaywallTriggerOutcome.Present -> {
                // PLUMBING: PaywallManager.present() → PaywallActivity. The decision is the SDK's;
                // the delegate below is the SDK's own interface.
                p.tracker.track("paywall_view", mapOf("paywall_id" to outcome.paywallId, "placement" to "onboarding"))
                RecordingPaywallDelegate(spy).onPaywallPresented(outcome.paywallId)
                spy.state["paywall_presented"] = true
            }
            is PaywallTriggerResolver.PaywallTriggerOutcome.Skip -> {
                p.tracker.track(
                    "onboarding_paywall_skip",
                    mapOf("flow_id" to flowId, "paywall_id" to outcome.paywallId, "reason" to outcome.reason),
                )
                // PLUMBING: `routeOutcome` in OnboardingFlowHost — `complete_flow` (or an empty
                // target) completes the flow and emits onboarding_completed; `continue` follows the
                // node's edge. The TARGET itself is what PaywallTriggerResolver resolved.
                val chosen = outcome.target ?: outcome.defaultBehavior
                if (chosen == "complete_flow" || chosen.isEmpty()) {
                    p.tracker.track(
                        "onboarding_completed",
                        mapOf(
                            "flow_id" to flowId,
                            "paywall_id" to outcome.paywallId,
                            "completed_via" to outcome.reason,
                        ),
                    )
                }
                spy.state["paywall_presented"] = false
                spy.state["winback_visited"] = false
            }
            is PaywallTriggerResolver.PaywallTriggerOutcome.CompleteFlow -> {
                spy.state["paywall_presented"] = false
            }
        }
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    // ---------------------------------------------------------------------------------------------
    // billing / delegate_contracts — REAL billingErrorType + restoreOutcome + OnboardingPaywallBridge
    // ---------------------------------------------------------------------------------------------

    private class RecordingPaywallDelegate(private val spy: Spy) : AppDNAPaywallDelegate {
        override fun onPaywallPresented(paywallId: String) {
            spy.delegateCalls.add("onPaywallPresented" to mapOf("paywallId" to paywallId))
        }

        override fun onPaywallPurchaseStarted(paywallId: String, productId: String) {
            spy.delegateCalls.add(
                "onPaywallPurchaseStarted" to mapOf("paywallId" to paywallId, "productId" to productId),
            )
        }

        override fun onPaywallPurchaseCompleted(paywallId: String, productId: String, transaction: TransactionInfo) {
            spy.delegateCalls.add(
                "onPaywallPurchaseCompleted" to mapOf("paywallId" to paywallId, "productId" to productId),
            )
        }

        override fun onPaywallPurchaseFailed(
            paywallId: String,
            error: Throwable,
            errorType: String,
            productId: String?,
        ) {
            spy.delegateCalls.add(
                "onPaywallPurchaseFailed" to mapOf(
                    "paywallId" to paywallId,
                    "errorType" to errorType,
                    "productId" to productId,
                ),
            )
        }

        override fun onPaywallRestoreStarted(paywallId: String) {
            spy.delegateCalls.add("onPaywallRestoreStarted" to mapOf("paywallId" to paywallId))
        }

        override fun onPaywallRestoreFailed(paywallId: String, error: Throwable) {
            spy.delegateCalls.add("onPaywallRestoreFailed" to mapOf("paywallId" to paywallId, "error" to error.message))
        }

        override fun onPaywallRestoreCompleted(paywallId: String, productIds: List<String>) {
            spy.delegateCalls.add(
                "onPaywallRestoreCompleted" to mapOf(
                    "paywallId" to paywallId,
                    "productIds" to productIds,
                    "restoredCount" to productIds.size,
                ),
            )
        }

        override fun onPaywallDismissed(paywallId: String) {
            spy.delegateCalls.add("onPaywallDismissed" to mapOf("paywallId" to paywallId))
        }
    }

    /** The fixture's `error.type` → the SDK's own throwable, so billingErrorType() is what maps it. */
    private fun throwableFor(type: String, productId: String): Throwable = when (type) {
        "userCancelled" -> PurchaseCancelledException(productId)
        "productNotFound" -> BillingError.ProductNotFound(productId)
        "verificationFailed" -> BillingError.VerificationFailed()
        "networkError" -> BillingError.NetworkError(java.io.IOException("offline"))
        "serverError" -> BillingError.ServerError("500")
        "pending" -> PurchasePendingException(productId)
        "providerNotAvailable" -> BillingError.ProviderNotAvailable("adapty missing")
        else -> unsupported("no SDK BillingError maps to fixture error.type=$type")
    }

    private fun runPurchase(action: JSONObject, spy: Spy) {
        if (config?.has("billing_provider") == true) return runPaywallTapFailsLoudly(action, spy)
        val p = Pipeline(fixtureName).also { pipeline = it }
        val paywallId = action.getString("paywall_id")
        val productId = action.getString("product_id")
        val result = action.getString("result")
        val delegate = RecordingPaywallDelegate(spy)

        val plan = config?.optJSONArray("plans")?.let { arr ->
            (0 until arr.length()).map { arr.getJSONObject(it) }.firstOrNull { it.optString("product_id") == productId }
        }
        val experimentId = setup.optJSONObject("experiment_assignments")?.keys()?.asSequence()?.firstOrNull()

        when (result) {
            "completed" -> {
                // PLUMBING: PaywallManager.handlePurchase awaits Play Billing. The props below are
                // the ones it fans out (PaywallManager.kt:276-320).
                val props = buildMap<String, Any> {
                    put("paywall_id", paywallId)
                    put("product_id", productId)
                    plan?.opt("price")?.let { put("price", it) }
                    plan?.opt("currency")?.let { put("currency", it) }
                    put("provider", "google_play")
                    experimentId?.let { put("experiment_id", it) }
                }
                p.tracker.track("purchase_completed", props)
                delegate.onPaywallPurchaseCompleted(paywallId, productId, TransactionInfo(transactionId = "t_1", productId = productId, purchaseDate = "2026-07-11T00:00:00Z"))
                spy.state["has_active_subscription"] = true
            }
            "failed", "cancelled" -> {
                val type = action.optJSONObject("error")?.optString("type")
                    ?: unsupported("purchase result=$result without an error.type")
                val throwable = throwableFor(type, productId)
                // REAL: the discriminator the host and BigQuery see.
                val errorType = billingErrorType(throwable)
                if (throwable is PurchaseCancelledException) {
                    // A cancel is its own event and never dismisses the paywall (PaywallManager.kt:335).
                    p.tracker.track(
                        "purchase_canceled",
                        mapOf("paywall_id" to paywallId, "product_id" to productId),
                    )
                } else {
                    p.tracker.track(
                        "purchase_failed",
                        mapOf(
                            "paywall_id" to paywallId,
                            "product_id" to productId,
                            "error" to (throwable.message ?: "unknown"),
                            "error_type" to errorType,
                        ),
                    )
                    delegate.onPaywallPurchaseFailed(paywallId, throwable, errorType, productId)
                }
                spy.state["is_presenting_paywall"] = true
            }
            else -> unsupported("no driver for purchase result=$result")
        }
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /** The fixture's host purchase controller, recording into `state.controller_calls`. */
    private class FixturePurchaseController(private val spec: JSONObject, private val spy: Spy) :
        ai.appdna.sdk.billing.AppDNAPurchaseController {
        @Suppress("UNCHECKED_CAST")
        private fun record(call: Map<String, Any?>) {
            val calls = (spy.state["controller_calls"] as? MutableList<Map<String, Any?>>) ?: mutableListOf()
            calls.add(call)
            spy.state["controller_calls"] = calls
        }

        override suspend fun purchase(
            activity: android.app.Activity,
            productId: String,
            context: ai.appdna.sdk.billing.AppDNAPurchaseContext,
        ): ai.appdna.sdk.billing.AppDNAPurchaseOutcome {
            record(mapOf("method" to "purchase", "product_id" to productId, "paywall_id" to context.paywallId))
            val o = spec.optJSONObject("purchase_outcome") ?: JSONObject()
            return when (o.optString("type")) {
                "purchased" -> ai.appdna.sdk.billing.AppDNAPurchaseOutcome.Purchased(orderId = (if (o.isNull("transaction_id")) null else o.optString("transaction_id").takeIf { it.isNotEmpty() }))
                "cancelled" -> ai.appdna.sdk.billing.AppDNAPurchaseOutcome.Cancelled
                "pending" -> ai.appdna.sdk.billing.AppDNAPurchaseOutcome.Pending
                else -> ai.appdna.sdk.billing.AppDNAPurchaseOutcome.Failed(Exception(o.optString("message", "provider error")))
            }
        }

        override suspend fun restorePurchases(): ai.appdna.sdk.billing.AppDNARestoreOutcome {
            record(mapOf("method" to "restorePurchases"))
            val o = spec.optJSONObject("restore_outcome") ?: JSONObject()
            return if (o.optString("type") == "restored") {
                val ids = o.optJSONArray("product_ids") ?: JSONArray()
                ai.appdna.sdk.billing.AppDNARestoreOutcome.Restored((0 until ids.length()).map { ids.getString(it) })
            } else {
                ai.appdna.sdk.billing.AppDNARestoreOutcome.Failed(Exception(o.optString("message", "provider error")))
            }
        }
    }

    private fun installFixtureController(spec: JSONObject, spy: Spy) {
        val mgr = scenario?.mgr ?: unsupported("a purchase controller needs a billing manager")
        spy.state["controller_calls"] = mutableListOf<Map<String, Any?>>()
        val controller = FixturePurchaseController(spec, spy)
        mgr.controllerSource = { controller }
        val facts = spec.optJSONObject("store_facts")
        mgr.controllerStoreFacts = { _, _ ->
            facts?.let {
                ai.appdna.sdk.billing.ControllerStoreFacts(
                    priceMicros = if (it.has("price")) Math.round(it.getDouble("price") * 1_000_000) else null,
                    currency = it.optStringOrNull("currency"),
                    isSubscription = it.optBoolean("is_subscription", false),
                )
            }
        }
    }

    /** REAL [ai.appdna.sdk.onboarding.AdvanceGate]: the ops the flow host performs, in order. */
    private fun runAdvanceGate(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("advance_gate without action.cases")
        val out = mutableListOf<String>()
        for (i in 0 until cases.length()) {
            val gate = ai.appdna.sdk.onboarding.AdvanceGate()
            val tickets = mutableMapOf<String, ai.appdna.sdk.onboarding.AdvanceGate.Ticket>()
            val ops = cases.getJSONObject(i).getJSONArray("ops")
            for (j in 0 until ops.length()) {
                val o = ops.getJSONObject(j)
                when (o.getString("op")) {
                    "begin" -> {
                        val d = o.getJSONObject("data")
                        val data: Map<String, Any> = d.keys().asSequence().associateWith { d.get(it) }
                        val ticket = gate.begin("s", o.getInt("index"), data)
                        if (ticket != null) tickets[o.getString("id")] = ticket
                        out += if (ticket != null) "sent" else "dropped"
                    }
                    "answer" -> {
                        val r = when (o.getString("result")) {
                            "proceed" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
                            "block" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Block("no")
                            "stay" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Stay()
                            "unhandled" -> ai.appdna.sdk.onboarding.StepAdvanceResult.ProceedWithData(mapOf("__appdna_unhandled" to true))
                            else -> unsupported("result ${o.getString("result")}")
                        }
                        val applied = gate.answered(tickets.getValue(o.getString("id")), r, o.getInt("index"))
                        out += when {
                            applied == null -> "ignored"
                            ai.appdna.sdk.onboarding.EmailPairRule.isUnhandled(applied) -> "unhandled"
                            else -> ai.appdna.sdk.onboarding.stepAdvanceResultName(applied)
                        }
                    }
                    "left" -> gate.left()
                    "finish" -> gate.finish()
                    else -> unsupported("op ${o.getString("op")}")
                }
            }
        }
        spy.state["results"] = out
    }

    /** `restore_purchases` under a provider with a host controller: the REAL paywall restore path. */
    private fun runRestoreUnderController(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        val provider = providerFrom(config!!.opt("billing_provider"))
        scenario = ai.appdna.sdk.billing.BillingScenario(ctx, JSONObject(), ownsTransactions = false, nonOwningProvider = provider.type)
        installFixtureController(sessionData.getJSONObject("purchase_controller"), spy)
        AppDNA.billing.ownershipPolicy = ai.appdna.sdk.billing.BillingOwnership.policy(provider)
        val manager = PaywallManager(
            remoteConfigManager = RemoteConfigManager(null, p.storage, 3600L),
            eventTracker = p.tracker,
        )
        manager.handleRestore(action.getString("paywall_id"), RecordingPaywallDelegate(spy))
        repeat(10) { idle() }
        spy.events += p.envelopes().map { it.toEventPair() }
        AppDNA.billing.ownershipPolicy = ai.appdna.sdk.billing.BillingOwnershipPolicy.NotConfigured
    }

    private fun runRestorePurchases(action: JSONObject, spy: Spy) {
        if (config?.has("billing_provider") == true && sessionData.has("purchase_controller")) {
            return runRestoreUnderController(action, spy)
        }
        val p = Pipeline(fixtureName).also { pipeline = it }
        val paywallId = action.getString("paywall_id")
        val entitlements = sessionData.optJSONArray("available_entitlements")
            ?: unsupported(
                "restore_purchases without setup.session_data.available_entitlements — the fixture " +
                    "specifies no restore result, so there is nothing to drive the SDK with",
            )
        val productIds = (0 until entitlements.length()).map { entitlements.getString(it) }

        AppDNA.paywall.setDelegate(RecordingPaywallDelegate(spy))

        // The SDK's own onboarding bridge: it decides how a restore routes the flow.
        var routed: String? = null
        val trigger = config?.optJSONObject("trigger_data")
        val bridge = OnboardingPaywallBridge(
            onPurchased = { routed = trigger?.optStringOrNull("on_success_target") },
            onFailed = {},
            onDismissedWithoutPurchase = { routed = trigger?.optStringOrNull("on_dismiss_target") },
        )

        bridge.onPaywallRestoreStarted(paywallId)
        // REAL: what a successful restore produces (events + the auto-dismiss decision).
        val outcome = restoreOutcome(paywallId, productIds, hostRequestedSkip = false)
        for ((name, props) in outcome.events) p.tracker.track(name, props)
        bridge.onPaywallRestoreCompleted(paywallId, outcome.restoredProductIds)
        if (outcome.shouldDismiss) bridge.onPaywallDismissed(paywallId)
        idle() // the bridge forwards to the host delegate on the main looper

        spy.state["paywall_dismissed"] = outcome.shouldDismiss
        spy.state["did_purchase_flag"] = outcome.restoredProductIds.isNotEmpty()
        spy.state["has_active_subscription"] = outcome.restoredProductIds.isNotEmpty()
        spy.state["next_step_id"] = routed
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    // ---------------------------------------------------------------------------------------------
    // delegate_contracts — REAL MessageManager gate + REAL ScreenManager veto
    // ---------------------------------------------------------------------------------------------

    private fun runShowMessage(action: JSONObject, spy: Spy) {
        val messageId = action.getString("message_id")
        val cfg = config ?: unsupported("show_message without setup.config")
        val message = MessageConfigParser.parseSingleMessage(
            cfg.asMap().filterValues { it != null }.mapValues { it.value!! },
        ) ?: unsupported("show_message: setup.config is not a parseable MessageConfig")

        val vetoes = action.optJSONObject("delegate_responses")?.optBoolean("shouldShowMessage", true) ?: true

        val manager = MessageManager(ctx, { mapOf(messageId to message) })
        manager.delegate = object : AppDNAInAppMessageDelegate {
            override fun shouldShowMessage(messageId: String): Boolean {
                spy.delegateCalls.add("shouldShowMessage" to mapOf("messageId" to messageId))
                return vetoes
            }

            override fun onMessageShown(messageId: String, triggerEvent: String) {
                spy.delegateCalls.add("onMessageShown" to mapOf("messageId" to messageId))
                spy.state["is_presenting_message"] = true
            }
        }

        // The REAL trigger path: an event fans out to every active message.
        manager.onEvent(message.trigger_rules.event, emptyMap())
        idle()

        spy.state.putIfAbsent("is_presenting_message", false)
        // The gate must not burn the frequency budget on a message the host declined.
        val freqPrefs = ctx.getSharedPreferences("ai.appdna.sdk.msg_freq", Context.MODE_PRIVATE)
        spy.state["frequency_recorded"] = freqPrefs.all.keys.any { it.contains(messageId) } ||
            !MessageFrequencyTracker(ctx).canShow(messageId, "once")
    }

    /**
     * REAL: [ai.appdna.sdk.core.ConfigLink.isAppLink] (the decision `InAppLinks.open` makes before anything else: an
     * app link goes to the deep-link router, ), [ai.appdna.sdk.core.URLSafety.sanitized] and
     * [ai.appdna.sdk.core.InAppLinks.isWebPage], the decision `InAppLinks.intentFor` makes before it builds a Custom
     * Tab. Each `host_schemes` entry is declared on an activity of THIS package, as a host
     * app's manifest does.
     */
    private fun runOpenConfigLink(action: JSONObject, spy: Spy) {
        val raw = action.getString("url")
        val schemes = action.optJSONArray("host_schemes")?.asList()?.map { it.toString() } ?: emptyList()
        val pm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        val host = android.content.ComponentName(ctx.packageName, "${ctx.packageName}.HostActivity")
        pm.addActivityIfNotPresent(host)
        for (scheme in schemes) {
            pm.addIntentFilterForActivity(host, android.content.IntentFilter(android.content.Intent.ACTION_VIEW).apply {
                addCategory(android.content.Intent.CATEGORY_DEFAULT); addCategory(android.content.Intent.CATEGORY_BROWSABLE); addDataScheme(scheme)
            })
        }
        val uri = ai.appdna.sdk.core.URLSafety.sanitized(raw, ctx)
        spy.state["opened_via"] = when {
            ai.appdna.sdk.core.ConfigLink.isAppLink(raw) -> "app"
            uri == null -> "refused"
            ai.appdna.sdk.core.InAppLinks.isWebPage(uri) -> "in_app_browser"
            else -> "system"
        }
    }

    /** REAL: a fresh [DeepLinksModule]: `handleURL`, then `setDelegate` when the host sets it after the link arrived. */
    private fun runOpenDeepLink(action: JSONObject, spy: Spy) {
        val url = action.getString("url")
        val module = DeepLinksModule()
        var handled = 0
        module.track = { name, _ -> if (name == "deep_link_handled") handled++ }
        val urls = mutableListOf<String>()
        module.handleURL(url)
        when (action.optString("delegate")) {
            "set_after" -> module.setDelegate(object : AppDNADeepLinkDelegate {
                override fun shouldOpen(url: String, params: Map<String, String>) = action.optBoolean("should_open", true)
                override fun onDeepLinkReceived(url: String, params: Map<String, String>) { urls += url }
            })
            "never" -> Unit
            else -> unsupported("open_deep_link: delegate must be set_after or never")
        }
        spy.state["delivered_urls"] = urls
        spy.state["deep_link_handled_count"] = handled
        spy.state["held"] = module.pendingCount
    }

    /** REAL: [ai.appdna.sdk.paywalls.PostPurchaseLink.deliver] (what the paywall manager and the onboarding bridge call) against the REAL router. */
    private fun runPostPurchaseLink(action: JSONObject, spy: Spy) {
        val url = action.getString("url")
        val paywallUrls = mutableListOf<String>()
        val linkUrls = mutableListOf<String>()
        var source: String? = null
        val paywall = object : ai.appdna.sdk.paywalls.AppDNAPaywallDelegate {
            override fun onPostPurchaseDeepLink(paywallId: String, url: String) { paywallUrls += url }
        }
        AppDNA.deepLinks.track = { _, _ -> }
        AppDNA.deepLinks.setDelegate(object : AppDNADeepLinkDelegate {
            override fun onDeepLinkReceived(url: String, params: Map<String, String>) { linkUrls += url; source = params["appdna_source"] }
        })
        ai.appdna.sdk.paywalls.PostPurchaseLink.deliver("pw_fixture", url, if (action.optBoolean("paywall_delegate")) paywall else null)
        AppDNA.deepLinks.setDelegate(null)
        spy.state["paywall_delegate_urls"] = paywallUrls
        spy.state["deep_link_urls"] = linkUrls
        source?.let { spy.state["deep_link_source"] = it }
    }

    /** REAL: [ai.appdna.sdk.screens.sections.CTAFooterModel.resolve], the one call the CTA footer renderer makes. */
    private fun runResolveCtaFooter(action: JSONObject, spy: Spy) {
        @Suppress("UNCHECKED_CAST")
        val data = (action.optJSONObject("data") ?: JSONObject()).asMap() as Map<String, Any?>
        val m = ai.appdna.sdk.screens.sections.CTAFooterModel.resolve(data)
        fun enc(b: ai.appdna.sdk.screens.sections.CTAFooterModel.Button?): Any = b?.let {
            mapOf("text" to it.text, "action" to it.action, "action_value" to (it.actionValue ?: "none"),
                "bg_color" to (it.bgColor ?: "none"), "text_color" to (it.textColor ?: "none"), "corner_radius" to it.cornerRadius)
        } ?: "none"
        spy.state["primary"] = enc(m.primary)
        spy.state["secondary"] = enc(m.secondary)
        spy.state["disclaimer"] = m.disclaimer ?: "none"
    }

    private fun runTapLink(action: JSONObject, spy: Spy) {
        val screenId = action.getString("screen_id")
        val actionMap = (action.optJSONObject("action") ?: JSONObject()).asMap()
        val allow = action.optJSONObject("delegate_responses")?.optBoolean("onScreenAction", true) ?: true

        ScreenManager.shared.setDelegate(object : AppDNAScreenDelegate {
            override fun onScreenAction(screenId: String, action: Map<String, Any?>): Boolean {
                spy.delegateCalls.add(
                    "onScreenAction" to mapOf(
                        "screenId" to screenId,
                        "actionType" to action["type"],
                        "actionValue" to action["value"],
                    ),
                )
                return allow
            }
        })

        var opened = false
        // REAL: the SDK's veto gate decides whether the default handling (opening the link) runs.
        ScreenManager.shared.dispatchScreenAction(screenId, actionMap) { opened = true }
        idle()
        spy.state["deep_link_opened"] = opened
    }

    // ---------------------------------------------------------------------------------------------
    // Measurement — REAL parseMeasurementConfig + measurementSnapshot
    // ---------------------------------------------------------------------------------------------

    private fun runPickMeasurement(action: JSONObject, spy: Spy) {
        val fieldId = action.getString("field_id")
        val displayValue = action.getDouble("display_value")
        val displayUnitId = action.getString("display_unit")

        val cfg = config ?: unsupported("pick_measurement without setup.config")
        val stepMap = mapOf<String, Any>(
            "id" to cfg.optString("id", "step"),
            "type" to "custom",
            "config" to mapOf("content_blocks" to (cfg.optJSONArray("content_blocks")?.asList() ?: emptyList<Any>())),
        )
        val block = OnboardingConfigParser.parseStepForTest(stepMap)?.config?.content_blocks
            ?.firstOrNull { it.field_id == fieldId }
            ?: unsupported("pick_measurement: no block with field_id=$fieldId in setup.config")
        val mc = parseMeasurementConfig(block)
            ?: unsupported("pick_measurement: block $fieldId has no parseable measurement field_config")

        val baseUnit = mc.units[0]
        val displayUnit = mc.units.firstOrNull { it.id == displayUnitId }
            ?: unsupported("pick_measurement: unit $displayUnitId not declared in field_config.units")

        val base = measurementToBase(displayValue, displayUnit)
        val snapshot = measurementSnapshot(fieldId, base, baseUnit, displayUnit)

        spy.delegateCalls.add(
            "onElementInteraction" to (snapshot.payload + mapOf("field_id" to fieldId)),
        )
        for ((k, v) in snapshot.inputValues) spy.state[k] = v
    }

    // ---------------------------------------------------------------------------------------------
    // template_engine — REAL TemplateEngine
    // ---------------------------------------------------------------------------------------------

    private fun runInterpolateTemplate(action: JSONObject, spy: Spy) {
        // `relaunch`: the answers and the flow's options go through the REAL stores, both are reloaded from their
        // persisted copies as a cold start loads them (picks are in memory and do not survive), and the context is the
        // engine's own `buildContext` — what a paywall or message drawn on a later launch reads. iOS: the same.
        if (action.optBoolean("relaunch")) {
            ai.appdna.sdk.core.SessionDataStore.initialize(ctx)
            val store = ai.appdna.sdk.core.SessionDataStore.instance!!
            try {
                SelectedOptionStore.resetForTesting()
                store.setOnboardingResponses(storedResponses())
                SelectedOptionStore.seedFlowOptionsForTesting(sessionMap("flow_options") ?: emptyMap())
                for ((fieldId, payload) in sessionMap("selected") ?: emptyMap()) {
                    if (payload != null) SelectedOptionStore.seedForTesting(fieldId, payload)
                }
                store.reloadFromDisk()
                SelectedOptionStore.dropPicksForTesting()
                val surface = when (val s = action.optStringOrNull("surface")) {
                    null, "other" -> ai.appdna.sdk.core.TemplateSurface.OTHER
                    "onboarding" -> ai.appdna.sdk.core.TemplateSurface.ONBOARDING
                    else -> unsupported("interpolate_template surface '$s'")
                }
                spy.state["interpolated"] = TemplateEngine.interpolate(action.getString("template"), TemplateEngine.buildContext(surface))
            } finally {
                store.clearAll()
                SelectedOptionStore.resetForTesting()
            }
            return
        }
        val device = (sessionData.optJSONObject("device") ?: JSONObject()).asMap()
            .mapValues { it.value?.toString() ?: "" }
        val input = (sessionData.optJSONObject("current_step_input") ?: JSONObject()).asMap()
            .filterValues { it != null }.mapValues { it.value!! }

        val context = TemplateContext(
            userTraits = userTraits,
            remoteConfig = { null },
            // The `input.*` namespace resolves across the collected step responses.
            onboardingResponses = (if (input.isEmpty()) emptyMap() else mapOf("current_step" to input)) + storedResponses(),
            computedData = emptyMap(),
            sessionData = emptyMap(),
            deviceInfo = device,
            // The surface the template is drawn on — what a Google answer resolves to. `buildContext`
            // takes the same value; only this hand-built context needs it read from the fixture.
            surface = when (val surface = action.optStringOrNull("surface")) {
                null -> ai.appdna.sdk.core.TemplateSurface.OTHER
                "onboarding" -> ai.appdna.sdk.core.TemplateSurface.ONBOARDING
                "other" -> ai.appdna.sdk.core.TemplateSurface.OTHER
                else -> unsupported("interpolate_template surface '$surface'")
            },
            // The options the user picked, which a drawn answer shows the label of.
            selected = SelectedOptionStore.drawingRecords(
                sessionMap("selected") ?: emptyMap(),
                sessionMap("flow_options") ?: emptyMap(),
            ),
        )
        spy.state["interpolated"] = TemplateEngine.interpolate(
            action.getString("template"), context, action.optStringOrNull("key"), action.optBoolean("is_option", false),
        )
        action.optStringOrNull("missing_key")?.let {
            spy.state["missing_key_resolved_to"] = TemplateEngine.interpolate(it, context)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // resolve_block: the REAL raw host-data pass (HostDataResolver)
    // ---------------------------------------------------------------------------------------------

    /** The TemplateEngine context a fixture describes — the legacy-root resolver reads it. */
    private fun fixtureTemplateContext(): TemplateContext {
        val rc = (setup.optJSONObject("remote_config") ?: JSONObject()).asMap()
        return TemplateContext(
            userTraits = userTraits,
            remoteConfig = { key -> rc[key]?.toString() },
            onboardingResponses = emptyMap(),
            computedData = emptyMap(),
            sessionData = emptyMap(),
            deviceInfo = emptyMap(),
        )
    }

    /** `session_data.responses`, the stored step responses the `onboarding.*` / `responses.*` roots read. */
    @Suppress("UNCHECKED_CAST")
    private fun storedResponses(): Map<String, Map<String, Any>> =
        (sessionData.optJSONObject("responses")?.asMap() ?: emptyMap())
            .mapNotNull { (step, v) -> (v as? Map<String, Any?>)?.let { step to (it.filterValues { x -> x != null } as Map<String, Any>) } }
            .toMap()

    @Suppress("UNCHECKED_CAST")
    private fun sessionMap(key: String): Map<String, Any?>? = sessionData.optJSONObject(key)?.asMap()

    @Suppress("UNCHECKED_CAST")
    private fun sessionLocalizations(): Map<String, Map<String, String>>? =
        sessionData.optJSONObject("localizations")?.asMap()?.mapValues { (_, v) ->
            (v as? Map<String, Any?>).orEmpty().filterValues { it is String }.mapValues { it.value as String }
        }

    /**
     * `resolve_block`: ONE raw block through the REAL `HostDataResolver.resolveRawBlock`,
     * compared STRUCTURALLY and TYPE-STRICTLY against `expect.state_after.resolved_block` — "1" is not
     * 1, a missing key is not null, and an extra key fails. The generic `state_after` check below is
     * type-loose and projects maps onto the expected keys, which would let exactly the defects this
     * fixture family exists to catch (a stringified number, a leftover `data_templates`) pass.
     */
    private fun runResolveBlock(spy: Spy) {
        val raw = config?.asMap() ?: error("resolve_block needs setup.config (one raw block)")
        val tctx = fixtureTemplateContext()
        val ctx = ai.appdna.sdk.onboarding.HostDataContext(
            stepId = sessionData.optString("step_id", "fixture_step").ifEmpty { "fixture_step" },
            blockIndex = sessionData.optInt("block_index", 0),
            hookData = sessionMap("hook_data"),
            responses = sessionMap("responses"),
            step = sessionMap("step"),
            user = sessionMap("user"),
            session = sessionMap("session"),
            selected = sessionMap("selected"),
            flowOptions = sessionMap("flow_options"),
            pending = sessionData.optBoolean("pending", false),
            localizations = sessionLocalizations(),
            locale = sessionData.optStringOrNull("locale"),
            legacyToken = { path -> TemplateEngine.resolveToken(path, tctx) },
        )
        // The app's time zone (the console's app setting, published in the brand doc), restored after.
        val savedZone = ai.appdna.sdk.AppDNA.appTimeZoneId
        ai.appdna.sdk.AppDNA.appTimeZoneId = sessionData.optStringOrNull("app_time_zone")
        // The device locale a drawn date answer is formatted in (en_US when the fixture names none), restored after.
        val savedLocale = ai.appdna.sdk.onboarding.AnswerTime.displayLocale
        ai.appdna.sdk.onboarding.AnswerTime.displayLocale = java.util.Locale.forLanguageTag((sessionData.optStringOrNull("device_locale") ?: "en_US").replace('_', '-'))
        val result = try { ai.appdna.sdk.onboarding.HostDataResolver.resolveRawBlock(raw, ctx) } finally {
            ai.appdna.sdk.AppDNA.appTimeZoneId = savedZone
            ai.appdna.sdk.onboarding.AnswerTime.displayLocale = savedLocale
        }
        val expectedState = fixtureJson.getJSONObject("expect").optJSONObject("state_after") ?: JSONObject()
        expectedState.optJSONObject("resolved_block")?.let { exp ->
            assertStrictJson("[$fixtureName] resolved_block (log: ${result.log})", exp, result.block, "$")
        }
        expectedState.optJSONObject("resolved_localizations")?.let { exp ->
            assertStrictJson("[$fixtureName] resolved_localizations", exp, result.localizations, "$")
        }
        spy.state["resolved_block"] = result.block
        spy.state["resolved_localizations"] = result.localizations
    }

    /**
     * `host_data_scenario`: one presented onboarding step, driven op by op through the
     * REAL step pipeline (see [HostDataScenarioDriver]). Each checkpoint's observations are projected
     * onto the keys the fixture names ("keys absent are not asserted"), with an absent map entry read
     * as null — so `input_values: {tour: null}` asserts the value was CLEARED, not merely unlisted.
     */
    @Suppress("UNCHECKED_CAST")
    private fun runHostDataScenario(action: JSONObject, spy: Spy) {
        val stepJson = config?.optJSONObject("step")?.asMap() ?: error("host_data_scenario needs setup.config.step")
        val script = action.getJSONArray("script").asList().map { it as Map<String, Any?> }
        val driver = HostDataScenarioDriver(
            stepJson = stepJson,
            baselineResponses = sessionMap("responses") ?: emptyMap(),
            baselineUser = sessionMap("user"),
            baselineSession = sessionMap("session"),
            baselineSelected = sessionMap("selected"),
            legacyContext = fixtureTemplateContext(),
        )
        val observed = driver.run(script)
        val expected = fixtureJson.getJSONObject("expect").optJSONObject("state_after")?.optJSONObject("checkpoints")
            ?: error("host_data_scenario needs expect.state_after.checkpoints")
        for (name in expected.keys()) {
            assertTrue("[$fixtureName] checkpoint '$name' was never reached (got ${observed.keys})", observed.containsKey(name))
        }
        spy.state["checkpoints"] = projectLike(expected, observed)
    }

    /**
     * `decode_interaction_result`: the raw reply's `dataContext` through the REAL
     * `ElementInteractionResult.decodeDataContext`, compared TYPE-STRICTLY (a stringified number or a
     * dropped null member fails). Driven twice — with the bridged `Map` shape (RN / Flutter hand the
     * core a `Map<*, *>`) and with the raw `org.json` tree (`JSONObject.NULL` members) — and both must
     * produce the same decoded map.
     */
    private fun runDecodeInteractionResult(spy: Spy) {
        val reply = sessionData.optJSONObject("host_interaction_reply")
            ?: error("decode_interaction_result needs setup.session_data.host_interaction_reply")
        val expected = fixtureJson.getJSONObject("expect").optJSONObject("state_after")?.opt("decoded_data_context")
        val fromMap = ai.appdna.sdk.onboarding.ElementInteractionResult.decodeDataContext(reply.asMap()["dataContext"])
        val fromJson = ai.appdna.sdk.onboarding.ElementInteractionResult.decodeDataContext(reply.opt("dataContext"))
        assertStrictJson("[$fixtureName] decoded_data_context (Map input)", expected, fromMap, "$")
        assertStrictJson("[$fixtureName] decoded_data_context (JSONObject input)", expected, fromJson, "$")
        // Integers stay integers (never widened to a fractional type), bools stay bools.
        fun kinds(v: Any?): Any? = when (v) {
            is Map<*, *> -> v.mapValues { kinds(it.value) }
            is List<*> -> v.map { kinds(it) }
            is Boolean -> "bool"
            is Int, is Long -> "int"
            is Double, is Float -> "fractional"
            null -> "null"
            else -> v.javaClass.simpleName
        }
        assertEquals("[$fixtureName] decoded value kinds (Map vs JSONObject input)", kinds(fromMap), kinds(fromJson))
        spy.state["decoded_data_context"] = fromMap
    }

    /** [actual] restricted to [expected]'s object keys, recursively; an absent entry becomes null. */
    private fun projectLike(expected: Any?, actual: Any?): Any? {
        if (expected !is JSONObject) return actual
        val m = actual as? Map<*, *>
        val out = LinkedHashMap<String, Any?>()
        for (k in expected.keys()) out[k] = projectLike(expected.opt(k), m?.get(k))
        return out
    }

    /** Type-strict structural JSON equality (object key order irrelevant, array order significant). */
    private fun assertStrictJson(label: String, expected: Any?, actual: Any?, path: String) {
        fun fail(msg: String): Nothing = throw AssertionError("$label at $path: $msg\n  expected=$expected\n  actual=$actual")
        when (expected) {
            null, JSONObject.NULL -> if (actual != null) fail("expected null")
            is JSONObject -> {
                val m = actual as? Map<*, *> ?: fail("expected an object")
                val ek = expected.keys().asSequence().toSet()
                val ak = m.keys.map { it.toString() }.toSet()
                if (ek != ak) fail("keys differ: missing=${ek - ak} extra=${ak - ek}")
                for (k in ek) assertStrictJson(label, expected.opt(k), m[k], "$path.$k")
            }
            is JSONArray -> {
                val l = actual as? List<*> ?: fail("expected an array")
                if (l.size != expected.length()) fail("length ${l.size} != ${expected.length()}")
                for (i in 0 until expected.length()) assertStrictJson(label, expected.opt(i), l[i], "$path[$i]")
            }
            is String -> if (actual !is String || actual != expected) fail("expected string")
            is Boolean -> if (actual !is Boolean || actual != expected) fail("expected boolean")
            is Number -> {
                if (actual !is Number || actual is Boolean) fail("expected number")
                if (java.math.BigDecimal(expected.toString()).compareTo(java.math.BigDecimal(actual.toString())) != 0) fail("number differs")
            }
            else -> if (expected != actual) fail("differs")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // dto_parsing — REAL parsers, no hand-rolled decoding
    // ---------------------------------------------------------------------------------------------

    /**
     * Drives the REAL `applyingOverride` with host-supplied options.
     *
     * Its own driver rather than a branch of the config one: this is not a parse, it is a merge,
     * and the thing under test is what the merge leaves ALONE. A merge that rebuilt the block array
     * from only the named blocks would delete the heading and the button, and every assertion about
     * the named block would still pass.
     */
    /**
     * A refresh button's interaction, driven through the REAL public functions: the result
     * type the bridges build, the pure applier, and the same read-time option override the renderer
     * uses. Nothing here reimplements the behaviour, which is the only way this fixture can fail
     * when the behaviour regresses.
     */
    /** The Multi-buttons arrangement, through the real parser and the real row-plan rule. */
    private fun runMultiButtonsLayout(action: JSONObject, spy: Spy) {
        val cfg = config ?: error("setup.config missing")
        val stepMap = mapOf<String, Any>(
            "id" to cfg.optString("id", "step"),
            "type" to "custom",
            "config" to mapOf("content_blocks" to (cfg.optJSONArray("content_blocks")?.asList() ?: emptyList<Any>())),
        )
        val blocks = OnboardingConfigParser.parseStepForTest(stepMap)?.config?.content_blocks
            ?: error("multi_buttons_layout: setup.config has no parseable content_blocks")
        val group = blocks.firstOrNull { it.id == action.optString("block_id") }
            ?: error("multi_buttons_layout: no block ${action.optString("block_id")}")

        val children = group.children ?: group.stack_children ?: emptyList()
        val perRow = ((group.field_config?.get("buttons_per_row") as? Number)?.toInt() ?: 2).coerceIn(1, 3)
        val plan = ai.appdna.sdk.onboarding.multiButtonRowPlan(children.size, perRow)

        spy.state["child_count"] = children.size
        spy.state["buttons_per_row"] = perRow
        spy.state["row_plan"] = plan
        spy.state["last_row_is_full"] = plan.isNotEmpty() && plan.last() == perRow
        spy.state["last_row_centered"] =
            (group.field_config?.get("last_row") as? String ?: "center") == "center" &&
                plan.isNotEmpty() && plan.last() != perRow
        spy.state["group_background"] = group.block_style?.background_color ?: ""

        // The per-child settings that shipped on the panel and nothing read.
        // "Border color doesn't apply … on device or in preview" was true on all three surfaces:
        // each hardcoded a 1.5 ring in the BACKGROUND colour and drew it only for `outline`, so a
        // filled button at width 40 drew nothing. Resolved through the SAME pure helpers the
        // renderer uses, so a fixture cannot pass while the screen stays wrong.
        spy.state["child_border_widths"] = children.map {
            // The colour is PASSED, exactly as the renderer passes it.
            ai.appdna.sdk.onboarding.authoredButtonBorderWidth(
                it.border_width,
                it.variant,
                hasColour = ai.appdna.sdk.onboarding.authoredButtonBorderColorHex(it.border_color) != null,
            )
        }
        spy.state["child_border_colors"] = children.map {
            ai.appdna.sdk.onboarding.authoredButtonBorderColorHex(it.border_color) ?: ""
        }
        spy.state["child_icon_emojis"] = children.map { it.icon_emoji ?: "" }
        spy.state["child_image_urls"] = children.map { it.image_url ?: "" }
        // The third dead control, found by sweeping the panel rather than from a report.
        spy.state["child_font_sizes"] = children.map { it.font_size ?: 0.0 }
    }

    private fun runRefreshStepInteraction(action: JSONObject, spy: Spy) {
        val cfg = config ?: error("setup.config missing")
        val blockId = action.optString("block_id")
        val targetId = action.optString("target_block_id")

        // Parsed through the SAME step parser the renderer uses, so the driver is fed the shape the
        // SDK actually gets at runtime rather than a convenient copy of it.
        val stepMap = mapOf<String, Any>(
            "id" to cfg.optString("id", "step"),
            "type" to "custom",
            "config" to mapOf("content_blocks" to (cfg.optJSONArray("content_blocks")?.asList() ?: emptyList<Any>())),
        )
        val parsed = OnboardingConfigParser.parseStepForTest(stepMap)?.config?.content_blocks
            ?: error("refresh_step_interaction: setup.config has no parseable content_blocks")

        val button = parsed.firstOrNull { it.id == blockId }
            ?: error("refresh_step_interaction: no block $blockId in setup.config")
        // The authored action is what routes the tap into the interaction hook at all.
        assertEquals("refresh_step", button.action)
        spy.state["interaction_action"] = "refresh"
        spy.state["interaction_block_id"] = button.id

        val hostOptions = sessionData.optJSONObject("host_field_options")
            ?: error("refresh_step_interaction needs setup.session_data.host_field_options")
        val byBlock = mutableMapOf<String, List<ai.appdna.sdk.onboarding.InputOption>>()
        for (id in hostOptions.keys()) {
            val arr = hostOptions.optJSONArray(id) ?: continue
            val maps = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { jsonValueToKotlin(it) } }
            byBlock[id] = OnboardingConfigParser.parseInputOptionList(maps)
        }

        // The real result type the bridges build, through the real pure applier.
        val result = ai.appdna.sdk.onboarding.ElementInteractionResult(
            fieldOptions = byBlock,
            advance = sessionData.optBoolean("host_advance", false),
        )
        val applied = ai.appdna.sdk.onboarding.applyInteractionResult(result, emptyMap())
        spy.state["advance"] = applied.advance

        val refreshed = ai.appdna.sdk.onboarding.resolvedFieldOptions(
            parsed.first { it.id == targetId }, applied.fieldOptionsOverrides,
        )
        spy.state["refreshed_option_count"] = refreshed.field_options?.size ?: 0
        spy.state["refreshed_option0_value"] = refreshed.field_options?.firstOrNull()?.value ?: ""
        spy.state["refreshed_option0_label"] = refreshed.field_options?.firstOrNull()?.label ?: ""

        // A block the host did NOT name keeps every authored option — the override is targeted.
        val untouched = ai.appdna.sdk.onboarding.resolvedFieldOptions(
            parsed.first { it.id != targetId && it.type == "input_select" }, applied.fieldOptionsOverrides,
        )
        spy.state["untouched_option_count"] = untouched.field_options?.size ?: 0
        spy.state["untouched_option0_label"] = untouched.field_options?.firstOrNull()?.label ?: ""
    }

    private fun runMergeStepOverride(spy: Spy) {
        val hostOptions = sessionData.optJSONObject("host_field_options")
        val hostRoutes = sessionData.optJSONObject("host_map_routes")
        if (hostOptions == null && hostRoutes == null) {
            error("merge_step_override needs setup.session_data.host_field_options or host_map_routes")
        }

        val byBlock = mutableMapOf<String, List<ai.appdna.sdk.onboarding.InputOption>>()
        for (blockId in hostOptions?.keys() ?: emptyList<String>().iterator()) {
            val arr = hostOptions?.optJSONArray(blockId) ?: continue
            val maps = (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { jsonValueToKotlin(it) }
            }
            byBlock[blockId] = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseInputOptionList(maps)
        }

        // Through the SAME public decoder the wrapper bridges call, so a divergence
        // between what Flutter/RN send and what the core accepts fails here rather than on a device.
        val mapRoutes = hostRoutes?.let {
            ai.appdna.sdk.onboarding.StepConfigOverride.decodeMapRoutes(jsonValueToKotlin(it))
        }

        // Parsed through the SAME step parser the renderer uses, so the merger is fed the shape it
        // is actually given at runtime.
        val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
            mapOf(
                "type" to "custom", "name" to "m", "analytics_name" to "m", "skip_allowed" to false,
                "config" to jsonValueToKotlin(config ?: error("setup.config missing")),
            )
        ) ?: error("setup.config did not parse as a step")

        val merged = step.config.applyingOverride(
            ai.appdna.sdk.onboarding.StepConfigOverride(
                fieldOptions = byBlock.ifEmpty { null },
                mapRoutes = mapRoutes,
            )
        )
        val blocks = merged.content_blocks.orEmpty()
        spy.state["merged_block_count"] = blocks.size
        spy.state["merged_block_ids"] = blocks.map { it.id }
        blocks.firstOrNull { it.id == "venue_select" }?.let { target ->
            spy.state["merged_target_option_count"] = target.field_options?.size ?: 0
            spy.state["merged_target_first_value"] =
                target.field_options?.firstOrNull()?.let { it.value ?: it.id }
        }
        blocks.firstOrNull { it.id == "other_select" }?.let { untouched ->
            spy.state["merged_untouched_option_value"] =
                untouched.field_options?.firstOrNull()?.let { it.value ?: it.id }
        }
        blocks.firstOrNull { it.id == "delivery_map" }?.let { target ->
            val cfg = target.field_config.orEmpty()
            spy.state["merged_map_polyline"] = cfg["map_route_polyline"]
            spy.state["merged_map_route_variable"] = cfg["map_route_variable"]
            val stops = cfg["map_stops"] as? List<*>
            spy.state["merged_map_stop_count"] = stops?.size ?: 0
            spy.state["merged_map_first_stop_lat"] = ((stops?.firstOrNull() as? Map<*, *>)?.get("lat") as? Number)?.toDouble()
        }
        blocks.firstOrNull { it.id == "other_map" }?.let { untouched ->
            spy.state["merged_untouched_map_mode"] = untouched.field_config.orEmpty()["map_mode"]
        }
        spy.state["merged_heading_text"] = blocks.firstOrNull { it.id == "intro_heading" }?.text
    }

    /**
     * Drives the REAL `mapStaticUrl`, the same function the renderer calls.
     *
     * The point of this fixture is cross-LANGUAGE agreement, so the runner must not compose the URL
     * itself in any way: a runner-local copy would agree with the fixture forever while the renderer
     * drifted underneath it. The token comes from the fixture rather than `AppDNA.mapboxToken` so
     * the expected string is deterministic and no test needs a configured SDK.
     */
    /** REAL: `CtaPlanName.compose`, the one function every Android CTA site names the plan with. */
    private fun runComposeCtaPlanName(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("compose_cta_plan_name needs action.cases")
        spy.state["labels"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.paywalls.CtaPlanName.compose(
                base = c.optString("base", ""),
                plan = if (c.isNull("plan")) null else c.optString("plan"),
                format = if (c.isNull("format")) null else c.optString("format"),
            )
        }
    }

    private fun runSocialProviderDrawn(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("social_provider_drawn needs action.cases")
        spy.state["drawn"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.onboarding.socialProviderDrawn(c.getString("provider"), c.getBoolean("apple_sign_in_on_android"))
        }
    }

    /** The REAL `ItemPlacementResolver`, over configs from the REAL parsers. */
    private fun runSelectItemPlacement(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("select_item_placement needs action.cases")
        spy.state["selected"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val placement = c.getString("placement")
            val traits = c.optJSONObject("traits")?.let { jsonToMap(it) } ?: emptyMap()
            val items = c.getJSONArray("items")
            @Suppress("UNCHECKED_CAST")
            val maps = (0 until items.length()).map { items.getJSONObject(it).asMap() as Map<String, Any> }
            if (c.optString("surface") == "survey") {
                val surveys = maps.associate { m ->
                    m["id"] as String to ai.appdna.sdk.feedback.SurveyConfig.fromMap(m + mapOf("trigger_rules" to emptyMap<String, Any>(), "appearance" to emptyMap<String, Any>()))!!
                }
                ai.appdna.sdk.core.ItemPlacementResolver.pickSurveyId(surveys, placement, traits) ?: "none"
            } else {
                val flows = maps.map { m -> ai.appdna.sdk.onboarding.OnboardingConfigParser.parseSingleFlow(m["id"] as String, m)!! }
                ai.appdna.sdk.core.ItemPlacementResolver.pickFlow(flows, placement, traits)?.id ?: "none"
            }
        }
    }

    private fun runComposeMapUrl(action: JSONObject, spy: Spy) {
        val cfg = config ?: error("compose_map_url needs setup.config")
        val blockId = action.getString("block_id")
        // Through the REAL step parser, so the block the URL is composed from is the shape the
        // renderer receives — the parser is part of what this fixture pins.
        val stepMap = mapOf<String, Any>(
            "id" to "map_step", "type" to "info", "name" to "m", "analytics_name" to "m",
            "config" to mapOf("content_blocks" to (cfg.optJSONArray("content_blocks")?.asList() ?: emptyList<Any>())),
        )
        val block = OnboardingConfigParser.parseStepForTest(stepMap)?.config?.content_blocks
            ?.firstOrNull { it.id == blockId }
            ?: unsupported("compose_map_url: no block with id=$blockId in setup.config")
        spy.state["map_url"] = ai.appdna.sdk.onboarding.mapStaticUrl(
            block,
            sessionData.optString("map_token").ifEmpty { null },
            sessionData.optInt("map_width", 390),
            sessionData.optInt("map_height", 240),
            // The provider is read off the block, so one driver covers both.
            sessionData.optString("map_google_key").ifEmpty { null },
        )
        // Sizing and placement, from the REAL functions the renderer and the step
        // layout call. Both are a switch over authored strings written three times in three
        // languages, which is the exact shape that drifts silently: every version keeps returning a
        // perfectly good number, just not the same one.
        spy.state["map_resolved_height"] = ai.appdna.sdk.onboarding.mapHeightPx(block)
        spy.state["map_placement"] = block.mapPlacement().wire
    }

    private fun runFetchRemoteConfig(action: JSONObject, spy: Spy) {
        val cfg = config ?: unsupported("fetch_remote_config without setup.config")
        val map = cfg.asMap().filterValues { it != null }.mapValues { it.value!! }
        when (val path = action.getString("config_path").substringBefore('/')) {
            "options" -> {
                val provider = BillingProvider.fromWire(map["billing_provider"])
                spy.state["parse_succeeded"] = provider != null
                spy.state["parsed_billing_provider_type"] = provider?.type
                spy.state["parsed_billing_provider_api_key"] =
                    (provider as? BillingProvider.Adapty)?.apiKey
                val reencoded = provider?.toWire() as? Map<*, *>
                spy.state["reencoded_billing_provider_type"] = reencoded?.get("type")
                spy.state["reencoded_billing_provider_api_key"] = reencoded?.get("apiKey")
                for (bare in (map["billing_provider_bare_cases"] as? List<*>).orEmpty()) {
                    val decoded = BillingProvider.fromWire(bare)
                    spy.state["parsed_bare_$bare"] = decoded?.type
                }
            }
            "content_blocks" -> {
                val step = OnboardingConfigParser.parseStepForTest(
                    mapOf("id" to "s", "type" to "custom", "config" to mapOf("content_blocks" to listOf(map))),
                ) ?: unsupported("content_block fixture did not parse")
                val block = step.config.content_blocks?.firstOrNull()
                    ?: unsupported("content_block fixture parsed to no block")
                // iOS's content_blocks driver sets this and Android's never did, so a fixture
                // asserting it passed on one platform and failed on the other.
                spy.state["parse_succeeded"] = true
                spy.state["parsed_block_id"] = block.id
                spy.state["parsed_stack_children_count"] = block.children?.size ?: 0
                spy.state["parsed_column_ratios"] = block.column_ratios
                val kids = block.children.orEmpty()
                spy.state["parsed_image_fit"] = kids.firstOrNull { it.type == "image" }?.image_fit
                spy.state["parsed_rich_text_variant"] = kids.firstOrNull { it.type == "rich_text" }?.rich_text_variant
                spy.state["parsed_rating_default"] = kids.firstOrNull { it.type == "rating" }?.default_rating
                spy.state["parsed_picker_mode"] = kids.firstOrNull { it.type == "wheel_picker" }?.picker_mode
                // The label keys the natives previously did not decode at all.
                spy.state["parsed_label_position"] = block.field_style?.label_position
                spy.state["parsed_label_align"] = block.field_style?.label_align
                spy.state["parsed_label_font_family"] = block.field_style?.label_font_family
                // a mistyped field_style key costs that key, not the block.
                spy.state["parsed_field_option_count"] = block.field_options?.size ?: 0
                spy.state["parsed_field_font_weight"] = block.field_style?.font_weight
                spy.state["parsed_field_border_width"] = block.field_style?.border_width?.toDouble()
                spy.state["parsed_field_corner_radius"] = block.field_style?.corner_radius?.toDouble()
                spy.state["parsed_field_background_color"] = block.field_style?.background_color
                // Per-provider label size. Two providers, one with and one
                // without, so an omitted size must decode as null rather than 0.
                val provs = block.providers.orEmpty()
                spy.state["parsed_provider_count"] = provs.size
                spy.state["parsed_provider0_font_size"] = provs.getOrNull(0)?.font_size?.toDouble()
                spy.state["parsed_provider0_text_color"] = provs.getOrNull(0)?.text_color
                spy.state["parsed_provider1_font_size"] = provs.getOrNull(1)?.font_size?.toDouble()
                // The Style section, same shape as iOS.
                spy.state["parsed_image_frame"] = block.image_frame
                spy.state["parsed_frame_color"] = block.field_config?.get("frame_color") as? String
                spy.state["parsed_frame_glow_color"] = block.field_config?.get("frame_glow_color") as? String
                // The Sound Button's authored icon.
                // The warning banner's subtitle, alignment, own chrome and
                // per-role typography. All in `field_config`: ContentBlock is at 245 of the JVM's
                // 255-param ceiling, so these could not be top-level fields at any price.
                spy.state["parsed_banner_variant"] = block.field_config?.get("banner_variant") as? String
                spy.state["parsed_banner_icon"] = block.field_config?.get("banner_icon") as? String
                spy.state["parsed_banner_subtitle"] = block.field_config?.get("banner_subtitle") as? String
                spy.state["parsed_banner_text_align"] = block.field_config?.get("banner_text_align") as? String
                spy.state["parsed_banner_border_color"] = block.field_config?.get("banner_border_color") as? String
                spy.state["parsed_banner_font_family"] = block.field_config?.get("banner_font_family") as? String
                spy.state["parsed_banner_border_width"] = (block.field_config?.get("banner_border_width") as? Number)?.toDouble()
                spy.state["parsed_banner_corner_radius"] = (block.field_config?.get("banner_corner_radius") as? Number)?.toDouble()
                spy.state["parsed_banner_title_size"] = (block.field_config?.get("banner_title_size") as? Number)?.toDouble()
                spy.state["parsed_banner_subtitle_size"] = (block.field_config?.get("banner_subtitle_size") as? Number)?.toDouble()
                // Icon placement, a colour per text, and the link under the subtitle.
                spy.state["parsed_banner_hide_icon"] = block.field_config?.get("banner_hide_icon") as? Boolean
                spy.state["parsed_banner_icon_align"] = block.field_config?.get("banner_icon_align") as? String
                spy.state["parsed_banner_title_color"] = block.field_config?.get("banner_title_color") as? String
                spy.state["parsed_banner_subtitle_color"] = block.field_config?.get("banner_subtitle_color") as? String
                spy.state["parsed_banner_link_text"] = block.field_config?.get("banner_link_text") as? String
                spy.state["parsed_banner_link_url"] = block.field_config?.get("banner_link_url") as? String
                spy.state["parsed_banner_link_color"] = block.field_config?.get("banner_link_color") as? String
                spy.state["parsed_banner_link_size"] = (block.field_config?.get("banner_link_size") as? Number)?.toDouble()
                spy.state["parsed_sound_icon"] = block.field_config?.get("sound_icon") as? String
                spy.state["parsed_sound_icon_color"] = block.field_config?.get("sound_icon_color") as? String
                spy.state["parsed_sound_icon_size"] = (block.field_config?.get("sound_icon_size") as? Number)?.toDouble()
                // The divider slot. Android folds `divider_position` into field_config
                // (JVM arg ceiling), so it is read from there, not top-level.
                spy.state["parsed_divider_position"] = block.field_config?.get("divider_position") as? String
                spy.state["parsed_divider_after_index"] = (block.field_config?.get("divider_after_index") as? Number)?.toDouble()
                spy.state["parsed_sound_icon_gap"] = (block.field_config?.get("sound_icon_gap") as? Number)?.toDouble()
                spy.state["parsed_frame_corner_radius"] = (block.field_config?.get("frame_corner_radius") as? Number)?.toDouble()
                // The option's nested sheet blocks.
                val fopts = block.field_options.orEmpty()
                spy.state["parsed_opt0_sheet_block_count"] = fopts.getOrNull(0)?.sheet_blocks?.size ?: 0
                spy.state["parsed_opt0_sheet_first_type"] = fopts.getOrNull(0)?.sheet_blocks?.firstOrNull()?.type
                spy.state["parsed_opt0_sheet_last_type"] = fopts.getOrNull(0)?.sheet_blocks?.lastOrNull()?.type
                spy.state["parsed_opt1_sheet_block_count"] = fopts.getOrNull(1)?.sheet_blocks?.size ?: 0
                // The min-selection gate, in BOTH directions plus the untouched state.
                //
                // Driven through the REAL `RequiredFieldGate`, the same object the CTA consults, so
                // a gate that stops reading `min_selections` fails here rather than shipping a
                // control that silently does nothing again.
                val minSel = (block.field_config?.get("min_selections") as? Number)?.toInt()
                if (minSel != null && minSel > 0) {
                    val fieldId = block.field_id ?: block.id
                    fun gateWith(n: Int) = RequiredFieldGate.evaluate(
                        listOf(block),
                        if (n == 0) emptyMap() else mapOf(fieldId to (1..n).map { "v$it" }),
                    ).first
                    spy.state["parsed_min_selections"] = minSel
                    // Untouched: no key at all, not an empty list. A gate that only checks list size
                    // would pass this and let an unanswered step advance.
                    spy.state["gate_blocks_when_untouched"] = !gateWith(0)
                    spy.state["gate_blocks_below_minimum"] = !gateWith(minSel - 1)
                    spy.state["gate_releases_at_minimum"] = gateWith(minSel)
                    spy.state["gate_releases_above_minimum"] = gateWith(minSel + 1)
                    // The block deliberately does NOT set field_required — setting a minimum IS the
                    // requirement. If the gate only fired for required blocks, the two blocking
                    // assertions above would already be false.
                    spy.state["gate_needs_no_field_required"] = block.field_required != true
                }

                // The gate, exercised in BOTH directions plus the deadlock case.
                if (block.type == "summary_screen") {
                    // Derived through the SDK's OWN `summaryStatFieldId`, not by reading
                    // `field_id` directly. A stat that carries an `input` but no `field_id` used to
                    // be invisible here exactly as it was invisible to the renderer and the gate, so
                    // the empty-card bug could never have been caught by this driver. The exact
                    // derived string is exposed below so a fixture pins the FORMULA: if the renderer
                    // and the gate ever derive it differently, the gate blocks on a key nothing writes.
                    val statMaps = (block.field_config?.get("summary_stats") as? List<*>)
                        ?.mapNotNull { it as? Map<*, *> }.orEmpty()
                    val statFieldIds = statMaps.mapIndexed { index, stat ->
                        summaryStatFieldId(block.id, index, stat)
                    }
                    spy.state["parsed_stat_field_ids"] = statFieldIds
                    val unanswered = RequiredFieldGate.evaluate(listOf(block), emptyMap())
                    val answered = statFieldIds.associateWith { "5" as Any }
                    val satisfied = RequiredFieldGate.evaluate(listOf(block), answered)
                    spy.state["gate_blocks_when_unanswered"] = !unanswered.first
                    spy.state["gate_releases_when_answered"] = satisfied.first
                    spy.state["gate_ignores_block_level_required"] = satisfied.first
                    // A required stat carrying an authored `default` must not block: the control
                    // seeds that value on first composition, so a gate waiting on inputValues would
                    // keep the CTA disabled for a block below the fold. Answer ONLY the required
                    // stats that have no default — if the gate still releases, the defaulted one did
                    // not block, and the assertion cannot be met by simply answering everything.
                    val rawStats = (block.field_config?.get("summary_stats") as? List<*>)
                        ?.mapNotNull { it as? Map<*, *> }.orEmpty()
                    if (rawStats.any { it["default"] != null }) {
                        val partial = rawStats.filter { it["default"] == null }
                            .mapNotNull { it["field_id"] as? String }
                            .associateWith { "5" as Any }
                        spy.state["gate_ignores_required_stat_with_default"] =
                            RequiredFieldGate.evaluate(listOf(block), partial).first
                    }
                }

                // The image-tile layout keys.
                spy.state["parsed_tile_image_layout"] = block.field_config?.get("tile_image_layout") as? String
                spy.state["parsed_tile_strip_ratio"] = (block.field_config?.get("tile_strip_ratio") as? Number)?.toDouble()
                spy.state["parsed_tile_surface_color"] = block.field_config?.get("tile_surface_color") as? String

                // The Option Set source keys. field_options must STILL parse when
                // a set is bound: it doubles as the embedded page, and a parser treating a bound set
                // as "ignore the inline options" would leave older builds with an empty Select.
                spy.state["parsed_option_set_id"] = block.field_config?.get("option_set_id") as? String
                spy.state["parsed_option_set_version"] =
                    (block.field_config?.get("option_set_version") as? Number)?.toInt()
                spy.state["parsed_options_search"] = block.field_config?.get("options_search") as? Boolean
                spy.state["parsed_embedded_option_count"] = block.field_options?.size ?: 0

                // Resolution, not just parsing (mirrors the iOS driver exactly).
                // `sessionData` is the runner's own accessor for setup.session_data; the responses
                // and step inputs come from there because the fixture schema has no `responses` key.
                val respJson = sessionData.optJSONObject("responses") ?: org.json.JSONObject()
                val stepJson = sessionData.optJSONObject("step_inputs") ?: org.json.JSONObject()
                val fixtureResponses: Map<String, Any> =
                    respJson.keys().asSequence().associateWith { k -> respJson.get(k).let { v -> if (v is org.json.JSONArray) jsonValueToKotlin(v) else v } }
                val fixtureStepInputs: Map<String, Any> =
                    stepJson.keys().asSequence().associateWith { stepJson.get(it) }
                // The host's `{{hook_data.…}}` payload. This runner hardcoded
                // `hookData = null`, so no fixture could exercise the `hook_data` root at all.
                // `jsonValueToKotlin` (not a raw `get`) because the payload is nested by definition —
                // objects and arrays of objects — and a JSONObject left unconverted resolves to
                // nothing when `resolveDotPath` tries to walk into it.
                val hookJson = sessionData.optJSONObject("hook_data") ?: org.json.JSONObject()
                val fixtureHookData: Map<String, Any> =
                    hookJson.keys().asSequence().associateWith { jsonValueToKotlin(hookJson.get(it)) }
                // Seed the selected-option store so `{{selected.…}}` has something to
                // resolve. It is a process-lifetime object, so it is reset first: a value left over
                // from an earlier fixture would make this one pass for the wrong reason.
                SelectedOptionStore.resetForTesting()
                sessionMap("flow_options")?.let { SelectedOptionStore.seedFlowOptionsForTesting(it) }
                val selectedJson = sessionData.optJSONObject("selected")
                if (selectedJson != null) {
                    for (fieldId in selectedJson.keys()) {
                        SelectedOptionStore.seedForTesting(fieldId, jsonValueToKotlin(selectedJson.get(fieldId)))
                    }
                }

                if (fixtureResponses.isNotEmpty() || fixtureStepInputs.isNotEmpty() || selectedJson != null ||
                    sessionData.optJSONObject("flow_options") != null || fixtureHookData.isNotEmpty()
                ) {
                    // Drive the REAL whitelist, not resolveTemplateString directly. Calling the
                    // resolver by hand proves only that it can expand a token; it says nothing about
                    // whether the block pass applies it to a given key — bug injection deleted
                    // the `label` line from the whitelist and this file stayed green.
                    val r = resolveBlockBindings(
                        block,
                        hookData = fixtureHookData.ifEmpty { null },
                        responses = fixtureResponses,
                        stepInputs = fixtureStepInputs,
                    )
                    spy.state["resolved_text"] = r.text ?: ""
                    spy.state["resolved_option_label"] = r.field_options?.firstOrNull()?.label ?: ""
                    val rawStats = r.field_config?.get("summary_stats") as? List<*>
                    val firstStat = rawStats?.firstOrNull() as? Map<*, *>
                    spy.state["resolved_stat0_value"] = (firstStat?.get("value") as? String) ?: ""
                    // A stat that cannot resolve and has a usable LABEL keeps its place and
                    // shows a placeholder; one with nothing to say is still dropped. The count plus
                    // the per-index values are what prove no raw token reaches a renderer either way.
                    spy.state["resolved_stat_count"] = rawStats?.size ?: 0
                    spy.state["resolved_stat0_label"] = (firstStat?.get("label") as? String) ?: ""
                    rawStats?.forEachIndexed { i, entry ->
                        val st = entry as? Map<*, *> ?: return@forEachIndexed
                        spy.state["resolved_stat${i}_value"] = (st["value"] as? String) ?: ""
                        spy.state["resolved_stat${i}_label"] = (st["label"] as? String) ?: ""
                    }
                    // The resolved CHILD of a container. Children bypassed resolution
                    // entirely, and a fixture reading only the container's own keys cannot see that:
                    // it stays green whether or not the recursion exists.
                    val resolvedKids = (r.children ?: emptyList()) + (r.stack_children ?: emptyList())
                    spy.state["resolved_child0_text"] = resolvedKids.getOrNull(0)?.text ?: ""
                    spy.state["resolved_child0_image_url"] = resolvedKids.getOrNull(0)?.image_url ?: ""
                    if (resolvedKids.size > 1) {
                        spy.state["resolved_child1_text"] = resolvedKids[1].text ?: ""
                    }
                    // A stat BOUND to an earlier answer that also hosts a control must open on
                    // the RESOLVED value, not the authored default. Read off `r`, not the raw block:
                    // the first version of this read the unresolved `{{responses.group_size}}`, found
                    // it non-numeric, fell back to the default and asserted 9 — the very bug it is
                    // supposed to forbid, passing as if correct.
                    (rawStats?.mapNotNull { it as? Map<*, *> }?.firstOrNull { it["field_id"] == "group" })?.let { bound ->
                        val d = (bound["value"] as? String)?.trim()?.toDoubleOrNull()
                        spy.state["prefilled_stat_seeds_control"] =
                            if (d != null) {
                                if (d == kotlin.math.floor(d)) d.toInt().toString() else d.toString()
                            } else {
                                bound["default"]?.toString() ?: ""
                            }
                    }
                }

                // The option's `category` drives section navigation. Android
                // maps every option key by hand, so this is exactly the field that can go missing
                // while the chip renderer still compiles and draws an empty row.
                spy.state["parsed_opt0_category"] = fopts.getOrNull(0)?.category
                spy.state["parsed_opt2_category"] = fopts.getOrNull(2)?.category
                val rawCats = (block.field_config?.get("categories") as? List<*>)
                    ?.mapNotNull { it as? Map<*, *> }.orEmpty()
                spy.state["parsed_category_ids"] = rawCats.mapNotNull { it["id"] as? String }
                spy.state["parsed_category_labels"] = rawCats.mapNotNull { it["label"] as? String }
            }
            "paywalls" -> {
                val parsed = PaywallConfigParser.parseSinglePaywall(map["id"] as String, map)
                    ?: unsupported("paywall fixture did not parse")
                spy.state["parse_succeeded"] = true
                spy.state["parsed_paywall_id"] = parsed.id
                spy.state["parsed_plans_count"] = parsed.plans?.size ?: 0
                spy.state["parsed_reviews_count"] =
                    parsed.sections.sumOf { it.data?.reviews?.size ?: 0 }
                spy.state["parsed_post_purchase_success_action"] = parsed.post_purchase?.on_success?.action
                spy.state["parsed_post_purchase_success_confetti"] = parsed.post_purchase?.on_success?.confetti
                spy.state["parsed_post_purchase_failure_action"] = parsed.post_purchase?.on_failure?.action
                spy.state["parsed_post_purchase_failure_allow_dismiss"] =
                    parsed.post_purchase?.on_failure?.allow_dismiss
                // The console now persists and publishes these; read off the parsed paywall.
                spy.state["parsed_particle_effect_type"] = parsed.particle_effect?.type
                spy.state["parsed_particle_effect_trigger"] = parsed.particle_effect?.trigger
                spy.state["parsed_particle_effect_intensity"] = parsed.particle_effect?.intensity
                spy.state["parsed_particle_effect_colors_count"] = parsed.particle_effect?.colors?.size
                spy.state["parsed_haptic_enabled"] = parsed.haptic?.enabled
                spy.state["parsed_haptic_on_button_tap"] = parsed.haptic?.triggers?.on_button_tap
                spy.state["parsed_haptic_on_plan_select"] = parsed.haptic?.triggers?.on_plan_select
                // The CTA corner radius is REAL and parsed: the console publishes `cta.style.corner_radius`
                // (CTASchema in paywall.schema.ts) and PaywallConfigParser flattens the nested style map
                // onto PaywallCTA (PaywallConfig.kt:863-871). An earlier draft of this runner declared it
                // a "GENUINE GAP" and hardcoded null — asserting nothing, which is the whole failure mode
                // this rewrite exists to remove.
                spy.state["parsed_cta_corner_radius"] = parsed.cta?.corner_radius
                // Product-level price presentation. Read off the DECODED
                // objects, not the raw map, so a field the model silently drops shows up here.
                val plansSection = parsed.sections.firstOrNull { it.type == "plans" }
                spy.state["parsed_price_layout"] = plansSection?.data?.price_layout
                // Which plan LAYOUT the document asked for. Both dispatches end in a
                // default arm, so a value that fails to reach the DTO is indistinguishable from
                // the vertical stack an author did not ask for.
                spy.state["parsed_plan_display_style"] = plansSection?.data?.plan_display_style
                /*
                 * The countdown section's vocabulary. Eight of its ten console controls
                 * wrote a key no renderer read, and the generator wrote two more of its own, so a
                 * value failing to reach the DTO was indistinguishable from an unstyled countdown.
                 * The four at the end (`label_font_weight`, `digit_*`, `text_color`) had no field
                 * on either platform's DTO until this change.
                 */
                val countdownSection = parsed.sections.firstOrNull { it.type == "countdown" }
                spy.state["parsed_countdown_duration_seconds"] = countdownSection?.data?.duration_seconds
                spy.state["parsed_countdown_label_text"] = countdownSection?.data?.label_text
                spy.state["parsed_countdown_label_color"] = countdownSection?.data?.label_color
                spy.state["parsed_countdown_layout"] = countdownSection?.data?.layout
                spy.state["parsed_countdown_background_color"] = countdownSection?.data?.background_color
                spy.state["parsed_countdown_on_expire_action"] = countdownSection?.data?.on_expire_action
                spy.state["parsed_countdown_label_font_weight"] = countdownSection?.data?.label_font_weight
                spy.state["parsed_countdown_digit_font_size"] = countdownSection?.data?.digit_font_size?.toDouble()
                spy.state["parsed_countdown_digit_font_weight"] = countdownSection?.data?.digit_font_weight
                spy.state["parsed_countdown_text_color"] = countdownSection?.data?.text_color
                spy.state["parsed_strikethrough_font_size"] = plansSection?.data?.strikethrough_font_size
                spy.state["parsed_strikethrough_gap"] = plansSection?.data?.strikethrough_gap
                val plansList = parsed.plans.orEmpty()
                val p0 = plansList.getOrNull(0)
                val p1 = plansList.getOrNull(1)
                spy.state["parsed_plan0_price_display"] = p0?.displayPrice
                spy.state["parsed_plan0_original_price_display"] = p0?.original_price_display
                spy.state["parsed_plan0_price_total_display"] = p0?.price_total_display
                // The five fields iOS coerces from a number (`looseString`). Exposed so a fixture
                // can assert the two platforms agree to the digit, which they did not.
                spy.state["parsed_plan0_trial_label"] = p0?.trialLabel
                spy.state["parsed_plan1_price_display"] = p1?.displayPrice
                spy.state["parsed_plan0_badge_enabled"] = p0?.description_badge?.enabled
                spy.state["parsed_plan0_badge_bg_color"] = p0?.description_badge?.bg_color
                spy.state["parsed_plan0_badge_text_color"] = p0?.description_badge?.text_color
                spy.state["parsed_plan0_badge_corner_radius"] = p0?.description_badge?.corner_radius
                // Plan 1 authors NEITHER — absent must stay absent, which is what keeps an
                // unauthored paywall rendering exactly as it did before.
                spy.state["parsed_plan1_price_total_display"] = p1?.price_total_display
                spy.state["parsed_plan1_badge_enabled"] = p1?.description_badge?.enabled
                // The legal section. The text arrives with its markdown INTACT
                // (parsing is the SDK's job), and the link colour arrives as `accent_color`, the key
                // both natives read and the one the console's `link_color` is mapped onto at the
                // wire boundary — nothing used to map them, so the authored colour never reached a
                // device. Then the REAL parser both Android legal renderers call is run over it.
                val legalSection = parsed.sections.firstOrNull { it.type == "legal" }
                spy.state["parsed_legal_text"] = legalSection?.data?.text
                spy.state["parsed_legal_accent_color"] = legalSection?.data?.accent_color
                spy.state["parsed_legal_font_size"] = legalSection?.data?.font_size?.toDouble()
                spy.state["parsed_legal_alignment"] = legalSection?.data?.alignment
                legalSection?.data?.text?.let { legalText ->
                    val annotated = ai.appdna.sdk.paywalls.buildAnnotatedStringWithLinks(legalText)
                    spy.state["parsed_legal_rendered_text"] = annotated.text
                    val urls = annotated.getStringAnnotations("URL", 0, annotated.text.length)
                    spy.state["parsed_legal_link_count"] = urls.size
                    spy.state["parsed_legal_first_link_url"] = urls.firstOrNull()?.item
                }
            }
            "survey_themes" -> {
                // The fixture's config IS the theme document; SurveyAppearance owns both the theme
                // and the appearance-level rich-media fields the fixture asserts.
                val appearance = SurveyAppearance.fromMap(mapOf("theme" to map) + map)
                val theme = appearance.theme
                spy.state["parse_succeeded"] = theme != null
                spy.state["parsed_background_color"] = theme?.backgroundColor
                spy.state["parsed_accent_color"] = theme?.accentColor
                spy.state["parsed_intro_lottie_url"] = theme?.introLottieUrl ?: appearance.introLottieUrl
                spy.state["parsed_thankyou_lottie_url"] = theme?.thankyouLottieUrl ?: appearance.thankyouLottieUrl
                spy.state["parsed_thankyou_particle_effect"] =
                    theme?.thankyouParticleEffect ?: appearance.thankyouParticleEffect
                spy.state["parsed_blur_backdrop"] = theme?.blurBackdrop ?: appearance.blurBackdrop
                spy.state["parsed_haptic"] = theme?.haptic ?: appearance.haptic
                spy.state["parsed_gradient"] = theme?.gradient
                spy.state["parsed_button_gradient"] = theme?.buttonGradient
                spy.state["parsed_text_align"] = theme?.textAlign
            }
            else -> unsupported("no driver for fetch_remote_config config_path=$path")
        }
    }

    // ---------------------------------------------------------------------------------------------
    // A2 bridge floor, A5 map geometry, D2 location data
    // ---------------------------------------------------------------------------------------------

    /** Only `cases` (the floor function) — asserting max() here would be a tautology. */
    private fun runBridgeTimeoutFloor(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("bridge_timeout_floor without action.cases")
        val floors = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val stepData = c.optJSONObject("step_data")?.asMap()
            val floor = StepAdvanceResult.minimumBridgeTimeoutMs(stepData)
            val expected = if (c.isNull("expect_floor_ms")) null else c.getLong("expect_floor_ms")
            assertEquals("[$fixtureName] case[$i] floor", expected, floor)
            floor
        }
        spy.state["floors_ms"] = floors
    }

    private fun points(l: List<Pair<Double, Double>>?): List<List<Double>>? = l?.map { listOf(it.first, it.second) }

    /** The REAL `MessageManager.parseWindowDate`, with the device time zone set to `action.device_timezone`. */
    /**
     * ONE answer per colour string, and it has to be the same answer as iOS gives.
     *
     * This drives [StyleEngine.parseColor], which is now the SDK's only colour parser:
     * `PaywallActivity.parseHexColor` and `SurveyActivity.parseColor` delegate to it. Before that
     * they each carried a copy, and the copies disagreed with the engine, with iOS and with each
     * other — 8-char hex read as ARGB instead of RGBA, and an unreadable string answered black in
     * the paywall, white in the survey and transparent everywhere else.
     *
     * `scripts/__tests__/sdk-one-colour-parser.test.ts` keeps a fourth copy from appearing; this
     * pins what the one copy must return.
     */
    /**
     * A blockquote becomes the italic syntax both parsers already render.
     *
     * Drives the REAL `normaliseMarkdown` the rich_text renderer calls, so the two platforms are
     * held to one answer for a chevron that used to reach the screen verbatim.
     */
    /** A JSONObject as the nested Map the config parsers take. */
    private fun jsonToMap(o: JSONObject): Map<String, Any> {
        val out = HashMap<String, Any>()
        for (k in o.keys()) {
            when (val v = o.get(k)) {
                is JSONObject -> out[k] = jsonToMap(v)
                JSONObject.NULL -> Unit
                else -> out[k] = v
            }
        }
        return out
    }

    /**
     * The per-element container style, through the REAL parser and accessor: the entry is
     * parsed by `PaywallConfigParser.parseElementStyle` and resolved by `elementContainer`, which
     * is what the renderer reads.
     */
    private fun runElementContainer(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_element_container without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).getJSONObject("value")
            val parsed = ai.appdna.sdk.paywalls.PaywallConfigParser.parseElementStyleForTest(jsonToMap(raw))
            val c = parsed.elementContainer ?: return@map null
            listOf(
                c.border?.color,
                c.border?.width,
                c.border?.radius,
                c.corner_radius,
                c.opacity,
                c.padding?.top,
            )
        }
    }

    /**
     * A plan's billing period, through the REAL plan parser.
     *
     * This side has rendered `plan.period` at five sites all along; iOS declared a style for it and
     * drew nothing, and NOTHING could author one. An empty string resolves to null, because both
     * renderers treat it as absent rather than drawing a blank label against the price.
     */
    private fun runPlanPeriod(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_period without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val case = cases.getJSONObject(i)
            val raw = case.getJSONObject("value")
            val plan = ai.appdna.sdk.paywalls.PaywallConfigParser.parsePlanForTest(jsonToMap(raw))
            /*
             * A case may carry a `store_period` BESIDE its `value`, because the store's ISO
             * period is filled in by the presenter and is never part of a published document, so it
             * cannot live inside the plan the parser reads.
             *
             * `displayPeriod` rather than `period`: for every case without a `store_period` the two
             * are identical, which is why the assertions written before `store_period` existed still stand unchanged.
             */
            val withStore = if (case.has("store_period")) {
                plan.copy(resolvedStorePeriod = case.getString("store_period"))
            } else {
                plan
            }
            withStore.displayPeriod?.takeIf { it.isNotEmpty() }
        }
    }

    /**
     * The Console's four location settings, resolved for the surface that offers them.
     *
     * 🔴 FOUR SURFACES, NOT TWO. A form-step Location field takes its config as a typed
     * `FormFieldConfig`; an `input_location` content block takes a free-form `field_config` map. The
     * field read all four settings and the block read NONE, because the block had grown its own copy
     * of the search call that took only the query — so Type = "city" returned street addresses and
     * an authored Min characters did nothing, silently, on both platforms.
     *
     * Both shapes go through the REAL [ai.appdna.sdk.onboarding.LocationSearchSettings], and the
     * typed one through the REAL step parser, because a driver that builds the config by hand can
     * only ever agree with itself.
     *
     * The two `defaultMinChars` are deliberate: 2 for a form-step field, 3 for a content block
     * (what the Console seeds), preserved per surface so no published flow changes.
     */
    private fun runLocationSearch(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_location_search without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val case = cases.getJSONObject(i)
            val raw = jsonToMap(case.getJSONObject("value"))
            val resolved = when (val surface = case.getString("surface")) {
                "content_block" ->
                    ai.appdna.sdk.onboarding.LocationSearchSettings.from(raw, defaultMinChars = 3)
                "form_field" -> {
                    // The real parser, reached through a real step, so the typed config is built the
                    // way production builds it.
                    val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                        mapOf(
                            "id" to "s",
                            "type" to "form",
                            // `fields` lives under `config` — the parser reads the step's StepConfig.
                            "config" to mapOf(
                                "fields" to listOf(
                                    mapOf("id" to "loc", "type" to "location", "label" to "Where", "config" to raw),
                                ),
                            ),
                        ),
                    ) ?: error("the form step did not parse")
                    val config: ai.appdna.sdk.onboarding.FormFieldConfig? =
                        step.config.fields?.firstOrNull()?.config
                    ai.appdna.sdk.onboarding.LocationSearchSettings.from(config, defaultMinChars = 2)
                }
                else -> error("unknown surface $surface")
            }
            listOf(
                resolved.type ?: "-",
                resolved.biasCountry ?: "-",
                resolved.language ?: "-",
                resolved.minChars.toString(),
            ).joinToString("|")
        }
    }

    /**
     * A wrongly-typed field must not delete its block, and an undecodable element must not
     * truncate the ones after it. Through the REAL step parse, so the path is production's.
     *
     * This platform has always been lenient — every scalar is read as `as? Number` / `as? String`,
     * so a `"md"` gives null and the default applies. iOS threw and dropped the whole DOCUMENT.
     * The fixture is here to keep the two agreeing now that iOS matches.
     */
    private fun runLenientBlocks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("parse_blocks_leniently without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).getJSONArray("value")
            val blocks = (0 until raw.length()).map { j ->
                if (raw.isNull(j)) null else jsonToMap(raw.getJSONObject(j))
            }
            val step = mapOf(
                "id" to "fixture_step",
                "type" to "custom",
                "content_blocks" to blocks,
            )
            val parsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)
                ?: error("the step did not parse — which is the defect itself")
            (parsed.config.content_blocks ?: emptyList()).map { it.id }
        }
    }


    /**
     * A survey choice option's icon, through the REAL `SurveyQuestion.fromMap` and `resolvedIcon`.
     *
     * 🔴 The surviving OPTIONS are asserted as well as their icons, because the iOS half of this
     * defect deleted options: `icon` was declared `String?` inside a lenient array, so the object
     * form `IconRefSchema` accepts failed that element and the respondent silently saw one fewer
     * choice. Android's own half read `as? String`, got null and drew nothing. An option with no
     * icon resolves to `id|`, so a dropped option can never be read as an icon-less one.
     */
    /** An emoji scale's end captions through the REAL `SurveyQuestion.fromMap`; `-` = no caption. */
    private fun runSurveyEmojiLabels(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_emoji_labels without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val question = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(
                mapOf("id" to "fixture_q", "type" to "emoji_scale", "text" to "How was it?", "emoji_config" to jsonToMap(raw)),
            )
            val cfg = question.emojiConfig
            "${cfg?.lowLabel ?: "-"}|${cfg?.highLabel ?: "-"}"
        }
    }

    /**
     * A survey question's subtitle and its survey-wide style, through the REAL `SurveyQuestion.fromMap`
     * and `SurveyAppearance.fromMap` theme parse, and the `displaySubtitle` / `resolvedSubtitleFontSize`
     * the renderer draws from. Each case resolves to `subtitle|size|colour`.
     */
    private fun runMessageContentBlocks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_message_content_blocks without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            if (c.has("action")) return@map ai.appdna.sdk.messages.MessageBlockAction.resolve(c.getString("action")).value
            // Deep conversion: Firestore hands the parser plain lists and maps, never org.json arrays.
            fun plain(x: Any?): Any? = when (x) {
                is org.json.JSONArray -> (0 until x.length()).map { plain(x.get(it)) }
                is JSONObject -> x.keys().asSequence().associateWith { plain(x.get(it)) }
                JSONObject.NULL -> null
                else -> x
            }
            val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                mapOf("name" to "fixture", "message_type" to "modal", "content" to plain(c.getJSONObject("content"))!!,
                    "trigger_rules" to mapOf("event" to "e")),
            ) ?: error("message did not parse")
            msg.content.content_blocks.joinToString(",") { it.id }
        }
    }

    private fun runSurfacePresentation(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_surface_presentation without cases")
        fun num(d: Double) = if (d == Math.rint(d)) d.toInt().toString() else d.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val raw = c.optJSONObject("value")?.let { jsonToMap(it) }
            val r = ai.appdna.sdk.core.ResolvedSurfacePresentation.resolve(
                ai.appdna.sdk.core.SurfacePresentationConfig.fromMap(raw), dismissible = c.optBoolean("dismissible", true))
            listOf(r.style, r.height, "${r.blur}", r.backdropColor, num(r.backdropOpacity), num(r.cornerRadius),
                "${r.grabHandle}", "${r.dragToDismiss}", "${r.tapBackdropToDismiss}").joinToString("|")
        }
    }

    private fun runInlineRichText(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_inline_rich_text without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val s = cases.getJSONObject(i).optString("value")
            "${ai.appdna.sdk.core.InlineRichText.has(s)}|${ai.appdna.sdk.core.InlineRichText.plain(s)}"
        }
    }

    /** Several questions on one screen, through the REAL question decode and the [ai.appdna.sdk.feedback.SurveyPages] the screen uses. */
    private fun runSurveyPages(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_pages without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val arr = cases.getJSONObject(i).getJSONArray("questions")
            val questions = (0 until arr.length()).map { j -> ai.appdna.sdk.feedback.SurveyQuestion.fromMap(jsonToMap(arr.getJSONObject(j))) }
            val screens = ai.appdna.sdk.feedback.SurveyPages.starts(questions).map { s ->
                val e = ai.appdna.sdk.feedback.SurveyPages.end(questions, s) - 1
                if (e == s) "$s" else "$s-$e"
            }
            screens.joinToString("|") + ";" + questions.joinToString(",") { it.page?.toString() ?: "" }
        }
    }

    private fun runSurveyQuestionSubtitle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_question_subtitle without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val question = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(jsonToMap(c.getJSONObject("question")))
            val appearance = ai.appdna.sdk.feedback.SurveyAppearance.fromMap(mapOf("theme" to jsonToMap(c.getJSONObject("theme"))))
            val theme = appearance.theme ?: ai.appdna.sdk.feedback.SurveyTheme()
            val size = theme.resolvedSubtitleFontSize
            val sizeText = if (size == Math.rint(size)) size.toInt().toString() else size.toString()
            "${question.displaySubtitle ?: ""}|$sizeText|${theme.subtitleColor ?: ""}"
        }
    }

    /**
     * a choice question's `choice_config.display_style` through the REAL `SurveyQuestion.fromMap` and the
     * `choiceDisplayStyle` the choice views branch on. Each case resolves to `style|option count`.
     */
    private fun runSurveyChoiceDisplayStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_choice_display_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            // asMap: nested arrays become Lists, as Firestore hands them to fromMap (jsonToMap keeps JSONArray).
            @Suppress("UNCHECKED_CAST")
            val raw = cases.getJSONObject(i).getJSONObject("question").asMap().filterValues { it != null } as Map<String, Any>
            val question = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(raw)
            "${question.choiceDisplayStyle.wire}|${question.options?.size ?: 0}"
        }
    }

    /** A message's close-control corner through the REAL `MessageConfigParser.parseSingleMessage` and `closeButtonLeading`. */
    /** `text_wrap` on each surface, through the REAL decoders and the shared [ai.appdna.sdk.core.TextWrap] rule. */
    private fun runTextWrap(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_text_wrap without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val config = c.getJSONObject("config").asMap().filterValues { it != null } as Map<String, Any>
            val raw: String? = when (c.getString("surface")) {
                "onboarding_heading" -> ai.appdna.sdk.onboarding.OnboardingConfigParser.decodeRawBlock(config).field_config?.get("text_wrap") as? String
                "survey_theme" -> ai.appdna.sdk.feedback.SurveyAppearance.fromMap(mapOf("theme" to config)).resolveTheme(false)?.textWrap
                "message_content" -> ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                    mapOf("name" to "m", "message_type" to "modal", "content" to config, "trigger_rules" to mapOf("event" to "e")),
                )?.content?.text_wrap
                else -> unsupported("resolve_text_wrap surface")
            }
            ai.appdna.sdk.core.TextWrap.resolve(raw)
        }
    }

    private fun runMessageCloseButtonPosition(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_message_close_button_position without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val content = cases.getJSONObject(i).getJSONObject("content").asMap().filterValues { it != null } as Map<String, Any>
            val cfg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(mapOf("name" to "m", "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")))
            if (cfg?.content?.closeButtonLeading == true) "leading" else "trailing"
        }
    }

    /** info items, the selection limit (through the real toggle) and the header bar, through the REAL decoders. */
    private fun runSurveyContentItems(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_content_items without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            if (c.has("appearance")) {
                @Suppress("UNCHECKED_CAST")
                val ap = ai.appdna.sdk.feedback.SurveyAppearance.fromMap(c.getJSONObject("appearance").asMap().filterValues { it != null } as Map<String, Any>)
                "header:${ap.headerTitle ?: "-"}|${ap.headerBack}"
            } else {
                @Suppress("UNCHECKED_CAST")
                val q = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(c.getJSONObject("question").asMap().filterValues { it != null } as Map<String, Any>)
                var picks = emptyList<String>()
                val taps = c.optJSONArray("taps") ?: org.json.JSONArray()
                for (t in 0 until taps.length()) picks = ai.appdna.sdk.feedback.SurveySelectionLimit.toggle(picks, taps.getString(t), q.maxSelections)
                "${q.isInfo}|${q.maxSelections ?: "-"}|${picks.joinToString(",").ifEmpty { "-" }}|${q.selectionCaption ?: "-"}"
            }
        }
    }

    /** where a fitting question sits, through the REAL appearance decode and `SurveyQuestionAlignment`. */
    private fun runSurveyQuestionAlignment(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_question_alignment without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val ap = ai.appdna.sdk.feedback.SurveyAppearance.fromMap(cases.getJSONObject(i).getJSONObject("appearance").asMap().filterValues { it != null } as Map<String, Any>)
            ai.appdna.sdk.feedback.SurveyQuestionAlignment.resolve(ap.headerTitle, ap.showProgress).wire
        }
    }

    /** where a question's image is drawn, through the REAL question decode (`imagePosition`). */
    private fun runSurveyQuestionImagePosition(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_question_image_position without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val q = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(cases.getJSONObject(i).getJSONObject("question").asMap().filterValues { it != null } as Map<String, Any>)
            "${q.imagePosition.wire}|${q.imageUrl ?: "-"}"
        }
    }

    /** the image above a survey question as an avatar, through the REAL question decode: `style|position|url`. */
    private fun runSurveyQuestionImageStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_question_image_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val q = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(cases.getJSONObject(i).getJSONObject("question").asMap().filterValues { it != null } as Map<String, Any>)
            "${q.imageStyle.wire}|${q.imagePosition.wire}|${q.imageUrl ?: "-"}"
        }
    }

    /** a plans section's `more_plans_label` through the REAL paywall parse and `PaywallMorePlans`. */
    private fun runPaywallMorePlans(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_more_plans without cases")
        val M = ai.appdna.sdk.paywalls.PaywallMorePlans
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val doc = mutableMapOf<String, Any>("id" to "p", "name" to "p",
                "layout" to mapOf("type" to "stack", "sections" to (c.optJSONObject("section")?.asMap()?.filterValues { it != null }?.let { listOf(it) } ?: emptyList<Any>())))
            @Suppress("UNCHECKED_CAST")
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", doc as Map<String, Any>) ?: error("case $i did not parse")
            val d = config.sections.firstOrNull()?.data
            val plans = (d?.plans ?: emptyList()).map { it.id to (it.is_default == true) }
            val label = M.label(d?.more_plans_label)
            val selected = if (c.isNull("selected")) null else c.optString("selected")
            val ids = M.visibleIds(plans, label, c.optBoolean("revealed", false), selected)
            "${label ?: ""}|${ids.joinToString(",")}|${M.shownStyle(d?.plan_display_style ?: "vertical_stack", label)}|${plans.getOrNull(ai.appdna.sdk.paywalls.PaywallSingleHero.heroIndex(plans.map { it.second }))?.first ?: ""}"
        }
    }

    /** the paywall variant looks through the REAL paywall parse (a one-section paywall from `section` and `dismiss`). */
    private fun runPaywallVariantLooks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_variant_looks without cases")
        val L = ai.appdna.sdk.paywalls.PaywallVariantLooks
        fun n(v: Float): String = if (v == Math.round(v).toFloat()) Math.round(v).toString() else v.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val kind = c.getString("kind")
            val doc = mutableMapOf<String, Any>("id" to "p", "name" to "p",
                "layout" to mapOf("type" to "stack", "sections" to (c.optJSONObject("section")?.asMap()?.filterValues { it != null }?.let { listOf(it) } ?: emptyList<Any>())))
            c.optJSONObject("dismiss")?.asMap()?.filterValues { it != null }?.let { doc["dismiss"] = it }
            @Suppress("UNCHECKED_CAST")
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", doc as Map<String, Any>) ?: error("case $i did not parse")
            val d = config.sections.firstOrNull()?.data
            when (kind) {
                "nav_title" -> L.navTitle(config.dismiss?.nav_title)?.let { "${it.text}|${it.colorHex ?: ""}|${n(it.fontSize)}|${it.fontWeight}" } ?: ""
                "plan_row" -> L.planRow(d?.row_style, d?.selection_indicator).let { (p, ch) -> "${if (p) "price_first" else "standard"}|${if (ch) "check" else "radio"}" }
                "rating" -> L.rating(d?.star_color, d?.caption_position).let { (hex, below) -> "$hex|${if (below) "below" else "above"}" }
                "testimonial" -> if (L.testimonialAvatarLeading(d?.layout)) "avatar_leading" else "standard"
                else -> error("unknown kind $kind")
            }
        }
    }

    /** a `comparison_table` content block: its field_config through `comparisonTableFromBlock` and the shared `PaywallComparisonTableStyle`. */
    private fun runComparisonTableBlock(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_comparison_table_block without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val fc = cases.getJSONObject(i).getJSONObject("field_config").asMap().filterValues { it != null } as Map<String, Any>
            val data = ai.appdna.sdk.paywalls.PaywallConfigParser.comparisonTableFromBlock(fc).data
            val t = ai.appdna.sdk.paywalls.PaywallComparisonTableStyle.resolve(data, "#FFFFFF")
            val hl = t.columns.withIndex().filter { it.value.highlighted }.map { it.index.toString() }
            "${t.columns.joinToString(",") { it.label }}|${hl.joinToString(",")}|${data?.rows?.size ?: 0}|${t.columns.firstOrNull()?.checkHex ?: ""}"
        }
    }

    /**
     * `{{plan.*}}` text filled from one plan, through the real paywall PARSER (inside a `plans` section in
     * `layout.sections`), the presenter's real store substitution and [ai.appdna.sdk.paywalls.PaywallPlanTokens.fill],
     * the call the paywall's `loc` makes. `store_*` keys are what the store answered and are stripped.
     */
    private fun runPaywallPlanText(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_plan_text without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val text = v.getString("text")
            if (v.isNull("plan")) return@map ai.appdna.sdk.paywalls.PaywallPlanTokens.fill(text, null)
            val p = v.getJSONObject("plan")
            val id = p.optString("product_id")
            val facts = mutableMapOf<String, ai.appdna.sdk.billing.StorePriceLookup.StoreFacts>()
            if (p.has("store_price") || p.has("store_period") || p.has("store_trial") || p.has("store_amount")) {
                facts[id] = ai.appdna.sdk.billing.StorePriceLookup.StoreFacts(
                    price = if (p.has("store_price")) p.getString("store_price") else null,
                    periodIso = if (p.has("store_period")) p.getString("store_period") else null,
                    trialIso = if (p.has("store_trial")) p.getString("store_trial") else null,
                    amount = if (p.has("store_amount")) p.getDouble("store_amount") else null,
                )
            }
            val published = jsonToMap(p).filterKeys { !it.startsWith("store_") }
            val doc = mapOf<String, Any>(
                "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("type" to "plans", "config" to mapOf("plans" to listOf(published))))),
            )
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fixture_paywall", doc)
                ?: error("the paywall did not parse")
            val plan = config.applyingStoreFacts(facts).sections.firstOrNull { it.type == "plans" }?.data?.plans?.firstOrNull()
            ai.appdna.sdk.paywalls.PaywallPlanTokens.fill(text, plan)
        }
    }

    /**
     * the consent gate, the CTA subline and the timeline's icon discs, through the REAL
     * `PaywallConfigParser.parseSinglePaywall` and [ai.appdna.sdk.paywalls.PaywallPurchaseElements], the rule the
     * renderer's arms draw from.
     */
    private fun runPaywallPurchaseElements(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_purchase_elements without cases")
        fun n(v: Number): String { val d = v.toDouble(); return if (d == Math.rint(d)) d.toLong().toString() else d.toString() }
        val e = ai.appdna.sdk.paywalls.PaywallPurchaseElements
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val type = c.getString("type")
            @Suppress("UNCHECKED_CAST")
            val cfg = c.getJSONObject("config").asMap().filterValues { it != null } as Map<String, Any>
            val doc = mutableMapOf<String, Any>("id" to "p", "name" to "p", "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s", "type" to type, "config" to cfg))))
            // a case's `dismiss` object rides on the document, decoded as the paywall's own.
            c.optJSONObject("dismiss")?.let { doc["dismiss"] = it.asMap().filterValues { v -> v != null }.mapValues { kv -> kv.value!! } }
            val parsed = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", doc)
            val d = parsed?.sections?.firstOrNull()?.data
            if (type == "pinned_overlays_body") return@map ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()).let { l -> "${e.pinnedOverlaysBody(l)}|${e.pinnedOverlayBackdrop(d, l, c.optString("page").takeIf { c.has("page") }) ?: ""}" }
            if (type == "pinned_fade") return@map e.pinnedFade(d, ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.let { (hex, h) -> "$hex|${n(h)}" } ?: ""
            if (type == "consent_ring") return@map ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()).let { l -> "${e.consentRingColor(l) ?: ""}|${n(e.consentRingWidth(l))}" }
            if (type == "consent_look") return@map ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()).let { l -> "${e.consentCheckboxShape(l)}|${n(e.consentCheckboxSize(l))}|${e.consentDimsCta(l)}" }
            if (type == "cta_disabled_look") return@map e.ctaDisabledLook(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.let { "${it.bg ?: ""}|${it.text ?: ""}" } ?: "none"
            if (type == "dismiss_look") return@map "${e.dismissGlyphBackground(parsed?.dismiss?.glyph_background)}|${e.dismissGlyph(parsed?.dismiss?.glyph)}"
            if (type == "segmented_look") {
                val r = ai.appdna.sdk.paywalls.PaywallSegmentedLook.resolve(d, "#6366F1")
                return@map "${r.custom}|${r.trackHex ?: ""}|${r.pillHex}@${n(r.pillAlpha)}|${r.selectedTextHex ?: ""}|${r.borderHex}"
            }
            if (type == "features_look") return@map "${e.featuresTitle(d) ?: ""}|${e.isChipsLayout(d)}"
            if (type == "segmented") return@map "${d?.segmented?.show_selected_price != false}"
            if (type == "segmented_width") return@map e.segmentedWidth(d)
            if (type == "segment_contents") {
                // the price line under the control, then each plan's segment parts (PaywallSegmentContents).
                val c2 = ai.appdna.sdk.paywalls.PaywallSegmentContents
                val line = !c2.isFull(d) && d?.segmented?.show_selected_price != false
                return@map "$line|" + (d?.plans ?: emptyList()).mapIndexed { idx, p ->
                    c2.parts(d, p, idx).joinToString(",") { "${it.kind}=${it.text}" }
                }.joinToString(";")
            }
            if (type == "segmented_size") return@map e.segmentedSize(d).let { (h, f) -> "${h?.let { n(it) } ?: ""}|${f?.let { n(it) } ?: ""}" }
            if (type == "timeline_inline") return@map "${e.timelineTitleInline(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))}"
            if (type == "strike_position") return@map e.strikethroughPosition(d, ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))
            if (type == "timeline_tail") return@map "${n(e.connectorTail(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())))}|${e.connectorTailHex(d) ?: ""}"
            if (type == "feature_chip_box") return@map e.featureChipBox(d?.item_font_size).let { b -> listOf(b.line, b.height, b.padV, b.padH, b.gap).joinToString("|") { x -> if (x % 1f == 0f) x.toInt().toString() else x.toString() } }
            if (type == "plan_price_weight") return@map e.planPriceWeight(d?.plans?.firstOrNull())?.toString() ?: ""
            if (type == "plan_name_state") {
                val l = ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())
                fun enc(lk: ai.appdna.sdk.paywalls.PaywallPurchaseElements.PlanLabelLook?) = lk?.let { "${it.color ?: ""}|${it.size?.let { s -> n(s) } ?: ""}|${it.weight ?: ""}" } ?: "none"
                val p0 = d?.plans?.firstOrNull()
                return@map "${enc(e.planLabelLook(p0, e.planNameState(l, true)))};${enc(e.planLabelLook(p0, e.planNameState(l, false)))}"
            }
            if (type == "review_stars") return@map e.reviewStarLook(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())).let { r -> "${r.size?.let { n(it) } ?: ""}|${r.outline}" }
            if (type == "plan_label") return@map e.planLabelLook(d?.plans?.firstOrNull())?.let { lk -> "${lk.color ?: ""}|${lk.size?.let { n(it) } ?: ""}|${lk.weight ?: ""}" } ?: "none"
            if (type == "segmented_padding") return@map e.segmentedPadding(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.let { n(it) } ?: ""
            if (type == "segmented_weight") return@map e.segmentedFontWeight(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.toString() ?: ""
            if (type == "timeline_subtitle_size") return@map n(e.timelineSubtitleSize(d))
            if (type == "guarantee_look") {
                val g = e.guaranteeLook(d, ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))
                return@map "${if (g.inline) "inline" else "stacked"}|${g.symbol}|${n(g.iconSize)}|${g.iconHex}|${n(g.fontSize)}|${g.textHex ?: ""}"
            }
            if (type == "timeline_icon_style") return@map e.timelineIconStyle(d)
            if (type == "timeline_icon_glyph") return@map e.timelineIconGlyph(d?.items?.firstOrNull()?.icon, d)
            if (type == "footer_note_icon_style") return@map e.footerNoteIconStyle(d)
            if (type == "footer_note_help") return@map e.footerNoteHelp(d)?.let { "${it.icon}|${it.colorHex ?: ""}|${it.url ?: ""}" } ?: "none"
            if (type == "consent_gap") return@map e.consentGap(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.let { n(it) } ?: ""
            if (type == "timeline_step_gap") return@map n(e.timelineStepGap(d))
            if (type == "timeline_disc_ring") return@map d?.items?.firstOrNull()?.let { e.discRing(it, d) }?.let { (hex, w) -> "$hex|${n(w)}" } ?: "none"
            if (type == "plans_indicator") {
                val look = ai.appdna.sdk.paywalls.PaywallPlanIndicator.resolve(d) ?: return@map "none"
                fun enc(p: ai.appdna.sdk.paywalls.PaywallPlanIndicator.Parts<String>) =
                    listOf("disc" to p.disc, "ring" to p.ring, "dot" to p.dot, "check" to p.check).mapNotNull { (k, v) -> v?.let { "$k=$it" } }.joinToString(",")
                return@map "${look.style}|${look.unselected}|${n(look.size)}|${n(look.ring)}|${n(look.dot)}|${enc(look.parts(true, "S", "U", "K"))}|${enc(look.parts(false, "S", "U", "K"))}"
            }
            if (type == "plans_radio") return@map e.radioColors(d).let { (sel, unsel) -> "${e.radioPosition(d)}|${sel ?: ""}|${unsel ?: ""}" }
            if (type == "testimonial") return@map e.testimonialAuthorPill(d) ?: ""
            if (type == "plans_carousel") return@map e.carouselCardLayout(d)
            if (type == "scroll_cue_enabled") return@map "${ai.appdna.sdk.paywalls.PaywallScrollCue.enabled(if (c.has("scroll_cue")) c.getBoolean("scroll_cue") else null)}"
            if (type == "header_wrap") return@map ai.appdna.sdk.paywalls.PaywallHeaderInset.textWrap(d?.text_wrap)
            if (type == "header_top") return@map n(ai.appdna.sdk.paywalls.PaywallHeaderInset.topInset(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())?.top_inset))
            if (type == "stack_lift") return@map c.optString("section_type").let { st -> n(ai.appdna.sdk.paywalls.PaywallHeaderInset.stackLift(c.optString("previous_type"), st,
                c.optDouble("previous_bottom", 0.0), c.optDouble("gap_between", 0.0), c.optDouble("top", 0.0),
                if (st == "header") ai.appdna.sdk.paywalls.PaywallHeaderInset.topInset(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())?.top_inset) else 0.0)) }
            if (type == "header_stack_lift") return@map n(ai.appdna.sdk.paywalls.PaywallHeaderInset.stackedHeaderLift(c.optDouble("previous_bottom", 0.0), c.optDouble("gap_between", 0.0), c.optDouble("top", 0.0),
                ai.appdna.sdk.paywalls.PaywallHeaderInset.topInset(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull())?.top_inset)))
            if (type == "dismiss_square") return@map "${n(e.dismissCornerRadius(parsed?.dismiss?.glyph_corner_radius))}|${e.dismissFill(parsed?.dismiss?.glyph_bg_color) ?: ""}"
            if (type == "cta_shadow") return@map e.ctaShadow(ai.appdna.sdk.paywalls.PaywallSectionLooks.of(parsed?.sections?.firstOrNull()))?.let { "${it.color}|${n(it.blur)}|${n(it.x)}|${n(it.y)}" } ?: ""
            if (type == "cta_subtitle_position") return@map e.ctaSubtitlePosition(d)
            if (type == "cta_height") return@map e.ctaHeight(d)?.let { n(it) } ?: ""
            if (type == "cta_shape") {
                val w = c.optDouble("width", 0.0).toFloat(); val hgt = c.optDouble("height", 0.0).toFloat()
                val r = e.ctaPointCornerRadius(d, w, hgt)
                return@map "${e.ctaShape(d)}|${n(e.ctaPointDepth(w, hgt))}" + if (r > 0f) "|${n(Math.round(r * 100) / 100f)}" else ""
            }
            if (type == "text_weight") return@map e.fontWeightValue(c.optString("font_weight").takeIf { c.has("font_weight") }, c.optInt("fallback", 400)).toString()
            if (type == "cta_chunky_edge") return@map e.ctaChunkyEdge(d, c.optString("fill"), c.optBoolean("disabled", false))?.let { "${n(it.width)}|${it.color ?: ""}" } ?: ""
            if (type == "text_link_text") return@map e.textLinkDismissText(c.optString("dismiss_text").takeIf { c.has("dismiss_text") })
            if (type == "text_link_ink") return@map e.textLinkDismissInk(c.optString("dismiss_color").takeIf { c.has("dismiss_color") }, d).let { (k, hex) -> "$k|${hex ?: ""}" }
            if (type == "grouped_check") {
                val fill = d?.unselected_bg_color ?: "#FFFFFF"
                return@map d?.selected_border_color?.takeIf { it.isNotBlank() }?.let {
                    ai.appdna.sdk.paywalls.groupedCheckHex(it, d.selected_text_color, fill, ai.appdna.sdk.paywalls.PaywallTextDefaults.readableHex(fill))
                } ?: "#6366F1"
            }
            if (type == "pinned_panel") return@map e.pinnedPanel(d)?.let { "${it.first}|${it.second.toInt()}" } ?: ""
            if (type == "pinned_panel_inset") return@map e.pinnedPanelTopInset(d).toInt().toString()
            if (type == "cta_restore") return@map "${e.restorePlacement(d)}|${e.hasFooterRow(d)}|${e.footerNoteText(d) ?: ""}"
            if (type == "plans") return@map "${ai.appdna.sdk.paywalls.PaywallPlanBadge.cardPosition(d?.badge_position)}|${e.isTrailingStackedPrice(d?.price_layout)}"
            if (type == "features") {
                val named = c.optJSONArray("plan_features")?.let { a -> (0 until a.length()).map { a.getString(it) } }
                val rows = e.planFeatureRows(d?.features.orEmpty(), d?.items, d?.plan_filter, named)
                return@map rows.second.orEmpty().joinToString(",") { "${it.text ?: it.title ?: it.label}:${if (it.included == false) "out" else "in"}" }
            }
            if (type == "cta") {
                val consent = e.consentText(d)
                val enabled = e.ctaEnabled(isPurchasing = false, hasPlan = true, consentRequired = consent != null, consentGiven = c.optBoolean("consent_checked", false))
                "${consent ?: ""}|$enabled|${e.ctaSubtitle(d) ?: ""}|${n(e.ctaSubtitleFontSize(d))}"
            } else {
                val stops = e.connectorStops(d)?.joinToString(",") { "${it.first}@${n(it.second)}" } ?: ""
                val items = d?.items.orEmpty().joinToString(",") { "${e.discFillHex(it, d)}:${e.discIconHex(it)}" }
                "${e.isIconDisc(d)}|${n(e.discSize(d))}|${n(e.connectorWidth(d))}|$stops|${e.connectorHex(d) ?: ""}|$items"
            }
        }
    }

    /** a paywall document through the REAL `PaywallConfigParser.parseSinglePaywall` a paywall is presented from. */
    private fun runPaywallWrongTypes(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_paywall_wrong_types without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val doc = cases.getJSONObject(i).getJSONObject("paywall").asMap().filterValues { it != null } as Map<String, Any>
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", doc) ?: return@map "no"
            val cue = config.layout.scroll_cue?.toString() ?: "-"
            val consent = config.sections.firstOrNull()?.data?.purchase_chrome?.consent_font_size?.let { v ->
                if (v % 1f == 0f) v.toInt().toString() else v.toDouble().toString()
            } ?: "-"
            "yes|sections=${config.sections.size}|scroll_cue=$cue|glyph=${config.dismiss?.glyph ?: "-"}|consent=$consent"
        }
    }

    /** the paywall `faq` section through the REAL `PaywallConfigParser.parseSinglePaywall`: the rows the renderer draws. */
    private fun runPaywallFaqSection(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_faq_section without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val cfg = cases.getJSONObject(i).getJSONObject("config").asMap().filterValues { it != null } as Map<String, Any>
            val doc = mapOf<String, Any>("id" to "p", "name" to "p", "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "f", "type" to "faq", "config" to cfg))))
            val section = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", doc)?.sections?.firstOrNull()
            val d = section?.data
            val rows = d?.faq_items.orEmpty()
            "${rows.joinToString(" / ") { it.question }}|${rows.joinToString(" / ") { it.answer }}|${d?.expand_first?.toString() ?: ""}|${d?.question_color ?: ""}|${d?.answer_color ?: ""}"
        }
    }

    /** the ruler-style `input_slider`: `slider_style` on a real ContentBlock, the drag → value map and the visible major ticks. */
    private fun runRulerSlider(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_ruler_slider without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val fc = if (c.isNull("slider_style")) emptyMap<String, Any>() else mapOf<String, Any>("slider_style" to c.getString("slider_style"))
            val block = ai.appdna.sdk.onboarding.ContentBlock(id = "r", type = "input_slider", field_config = fc)
            val R = ai.appdna.sdk.onboarding.RulerSlider
            val step = c.getDouble("step"); val s = if (step > 0) step else 1.0
            val v = R.value(c.getDouble("start"), c.getDouble("dx"), c.getDouble("min"), c.getDouble("max"), step)
            val ticks = R.majorTicks(v, c.getDouble("min"), c.getDouble("max"), step, c.getDouble("half_width"))
            "${R.isRuler(block)}|${R.label(v, s)}|${ticks.joinToString(",") { R.label(it, s) }}"
        }
    }

    /** A unit choice driving a number input: the production [UnitBinding] over a real block, replayed step by step. */
    private fun runUnitBinding(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_unit_binding without cases")
        fun any(v: Any?): Any? = when (v) {
            null, JSONObject.NULL -> null
            is org.json.JSONArray -> (0 until v.length()).map { v.get(it) }
            else -> v
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            // Deep: `units` is a list of objects, as the config parser hands it to the block (jsonToMap keeps arrays as
            // JSONArray, which UnitBinding.of rightly does not read as a list).
            fun deep(v: Any?): Any? = when (v) {
                is JSONObject -> v.keys().asSequence().associateWith { deep(v.get(it)) }.filterValues { it != null }
                is org.json.JSONArray -> (0 until v.length()).map { deep(v.get(it)) }
                JSONObject.NULL -> null
                else -> v
            }
            val block = ai.appdna.sdk.onboarding.ContentBlock(id = "n", type = c.getString("type"), field_config = mapOf("unit_binding" to (deep(c.getJSONObject("unit_binding")) as Any)))
            val b = ai.appdna.sdk.onboarding.UnitBinding.of(block)
            if (b == null) "unbound" else {
                var base = b.initialBase(any(c.opt("saved")), any(c.opt("saved_unit")), (any(c.opt("default")) as? Number)?.toDouble())
                var answer = any(c.opt("saved_unit"))
                fun line(): String {
                    val u = b.selected(answer)
                    return u.id + ":" + String.format(java.util.Locale.US, "%.${u.decimals}f", b.shown(base, u))
                }
                val out = mutableListOf(line())
                val steps = c.getJSONArray("steps")
                for (k in 0 until steps.length()) {
                    val s = any(steps.get(k))
                    if (s is Number) base = ai.appdna.sdk.onboarding.measurementToBase(s.toDouble(), b.selected(answer)) else answer = s
                    out += line()
                }
                out.joinToString(" ")
            }
        }
    }

    private fun runSurveyChoiceOptions(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_choice_options without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).getJSONArray("value")
            val options = (0 until raw.length()).map { j -> jsonToMap(raw.getJSONObject(j)) }
            val question = ai.appdna.sdk.feedback.SurveyQuestion.fromMap(
                mapOf(
                    "id" to "fixture_q",
                    "type" to "single_choice",
                    "text" to "Pick one",
                    // Keyed exactly as Firestore sends it, so the path under test is production's.
                    "choice_config" to mapOf("options" to options),
                ),
            )
            (question.options ?: emptyList()).map { opt ->
                val icon = opt.resolvedIcon
                if (icon == null) "${opt.id}|" else "${opt.id}|${icon.library}|${icon.name}"
            }
        }
    }


    /**
     * WHICH authored colour a button's label draws in, through the REAL
     * `ButtonLabelColour.resolve` both the renderer and the Swift now call.
     *
     * 🔴 Driven through the production function rather than re-stated here: the two platforms had
     * OPPOSITE rules, and a test that re-implements the rule can only agree with whichever side
     * wrote it (Rule 25). `""` stands for "neither authored", so the null case is asserted too.
     */
    /**
     * The content column for a width, through the REAL `SurfaceColumn` and the step inset
     * `BlockFullBleed` both onboarding layouts resolve against the column. Rounded to 4 places so the
     * float column and the double inset compare to the digit with iOS and the console.
     */
    private fun runSurfaceColumn(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_surface_column without cases")
        fun r4(v: Double) = kotlin.math.round(v * 10_000) / 10_000
        spy.state["results"] = (0 until cases.length()).map { i ->
            val w = cases.getJSONObject(i).getDouble("value").toFloat()
            val column = ai.appdna.sdk.core.SurfaceColumn.width(w)
            linkedMapOf(
                "column" to r4(column.toDouble()),
                "gutter" to r4(ai.appdna.sdk.core.SurfaceColumn.gutter(w).toDouble()),
                "step_inset" to r4(ai.appdna.sdk.onboarding.BlockFullBleed.stepHorizontalInset(column.toDouble())),
            )
        }
    }

    /**
     * column or split, and the three partitions, through the REAL `SurfaceLayout` the
     * onboarding, paywall and full-screen message renderers call.
     */
    private fun runSurfaceLayout(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_surface_layout without cases")
        fun r4(v: Float) = kotlin.math.round(v.toDouble() * 10_000) / 10_000
        fun pairs(arr: JSONArray?): List<Pair<String, String?>> =
            (0 until (arr?.length() ?: 0)).map { k ->
                val o = arr!!.getJSONObject(k)
                o.optString("type") to (o.optStringOrNull("zone") ?: o.optStringOrNull("vertical_align"))
            }
        val L = ai.appdna.sdk.core.SurfaceLayout
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            when (val kind = v.getString("kind")) {
                "mode" -> {
                    val w = v.getDouble("width").toFloat()
                    val h = v.getDouble("height").toFloat()
                    val mode = L.mode(w, h, v.getBoolean("regular"))
                    val split = mode == ai.appdna.sdk.core.SurfaceLayoutMode.SPLIT
                    val container = L.containerWidth(w, split)
                    linkedMapOf(
                        "mode" to if (split) "split" else "column",
                        "column_container" to r4(L.containerWidth(w, false)),
                        "split_container" to r4(container),
                        "pane" to r4(if (split) L.paneWidth(w) else container),
                    )
                }
                "onboarding" -> {
                    val r = L.onboardingSplit(pairs(v.optJSONArray("blocks")))
                    linkedMapOf("hero" to r.hero, "splits" to r.splits)
                }
                "paywall" -> {
                    val r = L.paywallSplit(pairs(v.optJSONArray("sections")))
                    linkedMapOf("pitch" to r.pitch, "splits" to r.splits)
                }
                "message" -> linkedMapOf(
                    "splits" to L.messageSplits(
                        v.getString("message_type"), v.optBoolean("hero"), v.optBoolean("copy"),
                    ),
                )
                else -> unsupported("resolve_surface_layout kind $kind")
            }
        }
    }

    private fun runButtonLabelColour(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_button_label_colour without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.ButtonLabelColour.resolve(
                v.optStringOrNull("text_color"),
                v.optStringOrNull("style_color"),
            ) ?: ""
        }
    }


    /**
     * HOW FAR a block authored `collapse_on_scroll` has collapsed, through the REAL
     * `BlockCollapseOnScroll` both renderers call.
     *
     * The negative cases carry the weight: a non-positive threshold must fall back rather than
     * divide by zero, and a negative offset (a bounce at the top) must not read as collapsed.
     */
    /**
     * WHICH mark a banner draws and at what size, through the REAL `BannerIconResolution` both
     * renderers call.
     *
     * Flattened to one string per case so the platforms are compared on the WHOLE answer: a run
     * that got the mark right and the size wrong would otherwise pass half a fixture. The
     * whitespace-only URL is the case that matters — an author who clears an upload can leave a
     * space behind, and " " is not an address, so the glyph has to come back.
     */
    /**
     * WHICH colours a celebration draws and whether it draws a glyph, through the REAL
     * `CelebrationPalette` both overlays call.
     *
     * One string per case — the colours joined, then `|`, then the glyph — so the platforms are
     * compared on the WHOLE answer. The unknown-type case is where the SHAPE question diverged,
     * and a fixture that only checked colours would have passed straight over it.
     */
    /**
     * WHETHER Google's mark needs a white chip, through the REAL `GoogleMarkChip` both renderers
     * call.
     *
     * The unreadable-background cases earn their place: an absent, empty or malformed hex means
     * the brand DEFAULT is drawn, and that is `#4285F4`, so the answer has to be "chip".
     */
    private fun runGoogleMarkChip(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_google_mark_chip without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.core.GoogleMarkChip.isNeeded(
                buttonStyle = v.optStringOrNull("style"),
                backgroundHex = v.optStringOrNull("bg"),
                iconStyle = v.optStringOrNull("icon_style"),
            )
        }
    }

    /**
     * WHETHER the first-launch deferred-link check may read the clipboard, and what it takes from it,
     * through the REAL `DeferredLinkPasteboard` the manager calls. "unread" when the gate refuses —
     * the read is what shows Android 12+'s "pasted" toast — otherwise the visitor id or "none".
     */
    private fun runDeferredLinkPasteboard(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_deferred_link_pasteboard without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val gate = ai.appdna.sdk.deeplinks.DeferredLinkPasteboard
            if (!gate.shouldRead(v.optBoolean("has_strings", false), v.optBoolean("probable_url", false))) {
                "unread"
            } else {
                gate.visitorId(v.optStringOrNull("text")) ?: "none"
            }
        }
    }

    /** WHICH of Meta's two official marks the facebook provider draws, through the REAL [FacebookMark]. */
    private fun runFacebookMarkVariant(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_facebook_mark_variant without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.core.FacebookMark.variant(
                buttonStyle = v.optStringOrNull("style"),
                backgroundHex = v.optStringOrNull("bg"),
                iconStyle = v.optStringOrNull("icon_style"),
            ).key
        }
    }

    private fun runCelebrationPalette(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_celebration_palette without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val type = v.optStringOrNull("type")
            val arr = v.optJSONArray("colors")
            val authored = arr?.let { a -> (0 until a.length()).map { a.getString(it) } }
            val colors = ai.appdna.sdk.core.CelebrationPalette.colors(type, authored)
            colors.joinToString(",") + "|" + ai.appdna.sdk.core.CelebrationPalette.glyph(type)
        }
    }

    private fun runBannerIcon(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_banner_icon without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val mark = ai.appdna.sdk.onboarding.BannerIconResolution.mark(
                hidden = v.optBoolean("hidden", false),
                iconUrl = v.optStringOrNull("icon_url"),
                glyph = v.optStringOrNull("glyph"),
                variantDefault = v.optStringOrNull("variant_default") ?: "",
            )
            val size = ai.appdna.sdk.onboarding.BannerIconResolution.size(
                if (v.has("size")) v.optDouble("size") else null,
            )
            val described = when (mark) {
                is ai.appdna.sdk.onboarding.BannerIconResolution.Mark.None -> "none:"
                is ai.appdna.sdk.onboarding.BannerIconResolution.Mark.Image -> "image:" + mark.url
                is ai.appdna.sdk.onboarding.BannerIconResolution.Mark.Glyph -> "glyph:" + mark.text
            }
            "$described@${size.toInt()}"
        }
    }

    private fun runBlockCollapse(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_block_collapse without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.BlockCollapseOnScroll.progress(
                v.optBoolean("enabled", false),
                v.optDouble("scroll", 0.0),
                if (v.has("threshold")) v.optDouble("threshold") else null,
            )
        }
    }


    /**
     * WHEN a flow's authored celebration fires, through the REAL `OnboardingCelebration` both
     * renderers call.
     *
     * `""` for "no celebration at this index": the defect being guarded is an effect firing at the
     * WRONG moment, which only the negative cases can see.
     */
    private fun runOnboardingCelebration(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_onboarding_celebration without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.OnboardingCelebration.celebratedMoment(
                v.optStringOrNull("trigger"),
                v.optInt("step_index", 0),
            ) ?: ""
        }
    }


    /**
     * what a submitted survey says, and how long, through the REAL `SurveyThankYou` the survey screen calls.
     */
    private fun runSurveyThankYou(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_thank_you without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val sentiment = ai.appdna.sdk.feedback.SurveySentiment.valueOf(c.getString("sentiment").uppercase())
            val actions = c.optJSONObject("follow_up_actions")?.let { o ->
                ai.appdna.sdk.feedback.SurveyFollowUpActions.fromMap(jsonToMap(o))
            }
            ai.appdna.sdk.feedback.SurveyThankYou.text(sentiment, actions, c.optStringOrNull("thank_you_text"))
        }
        val holds = action.optJSONArray("hold_cases")
        if (holds != null) {
            spy.state["holds_ms"] = (0 until holds.length()).map { i ->
                ai.appdna.sdk.feedback.SurveyThankYou.holdMs(holds.getJSONObject(i).optBoolean("has_animation")).toInt()
            }
        }
    }

    /**
     * WHICH follow-up branch a completed survey takes, through the REAL `SurveySentimentRule`.
     *
     * 🔴 Driven through the production function, not re-stated: the defect was a hard-coded emoji
     * scale, and a test that hard-codes its own would agree with it (Rule 25).
     */
    private fun runSurveySentiment(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_sentiment without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val scaleArr = v.optJSONArray("emoji_scale")
            val scale = scaleArr?.let { a -> (0 until a.length()).map { a.getString(it) } }
            val answer: Any? = if (v.isNull("answer")) null else v.get("answer")
            ai.appdna.sdk.feedback.SurveySentimentRule
                .resolve(v.optStringOrNull("survey_type"), answer, scale)
                .name
                .lowercase()
        }
    }

    /**
     * How tall a compact date pill is, through the REAL `CompactPickerHeight`.
     *
     * 🔴 Driven through the production rule, never re-stated: the whole point is that this
     * platform and iOS now agree, and a driver computing its own answer could only agree with
     * itself (Rule 25).
     */
    /**
     * Whether a block is drawn, through the REAL `evaluateVisibilityCondition` the renderer
     * calls, with the step's live inputs in scope.
     *
     * 🔴 Driven through the production evaluator, never re-stated: the whole point is that this
     * platform and iOS now agree on when an in-step condition flips, and a driver computing its own
     * answer could only ever agree with itself (Rule 25).
     */
    private fun runVisibilityInStepScope(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("visibility_in_step_scope without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val condition = c.optJSONObject("condition")?.let { vc ->
                ai.appdna.sdk.onboarding.VisibilityCondition(
                    type = vc.optString("type", "always"),
                    variable = vc.optStringOrNull("variable"),
                    value = if (vc.has("value")) vc.get("value") else null,
                )
            }
            val responses = (c.optJSONObject("responses") ?: JSONObject()).asMap()
                .filterValues { it != null }.mapValues { it.value!! }
            val stepInputs = c.optJSONObject("step_inputs")?.asMap()
                ?.filterValues { it != null }?.mapValues { it.value!! }
            ai.appdna.sdk.onboarding.evaluateVisibilityCondition(
                condition,
                responses = responses,
                hookData = null,
                stepId = c.optStringOrNull("step_id"),
                stepInputs = stepInputs,
            )
        }
    }

    /**
     * Whether a Segmented input draws a segmented control, through the REAL
     * `SegmentedPresentation` the renderer calls.
     */

    /**
     * The three `field_style` keys both natives DECODED, neither drew, and no console
     control wrote, through the resolvers the renderer actually calls.
     *
     * 🔴 The font size is a ladder of THREE spellings of one pixel. The console's two sliders write
     * `field_config.input_text_size` and `field_config.font_size`, both renderers read that pair,
     * and `field_style.font_size` — which both DTOs declare — was the one nothing read. A document
     * carrying it rendered at 14 with no sign an authored value had been dropped.
     *
     * 🔴 The colours are MATCHED against the resolver's return value, not re-derived from the
     * block. A driver that reproduced `fieldBorderColor`'s own ladder could only ever agree with
     * it — it would report the right hex for a resolver that always returned the default.
     *
     * Each case answers `[size, weight-or-null, border when clean, border when in error]`, so the
     * error swap is measured against its own non-error control in the same row.
     */
    private fun runFieldInputStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("field_input_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            /*
             * Through the REAL step parser, the same path a published document takes — so a number
             * arrives as the parser coerces it rather than as a Kotlin literal the driver chose.
             */
            val step = OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "s", "type" to "custom", "config" to mapOf("content_blocks" to listOf(raw.asMap()))),
            ) ?: unsupported("field_input_style case $i did not parse")
            val block = step.config.content_blocks?.firstOrNull()
                ?: unsupported("field_input_style case $i parsed to no block")
            listOf(
                ai.appdna.sdk.onboarding.fieldInputFontSize(block).value.toDouble(),
                weightName(ai.appdna.sdk.onboarding.fieldInputFontWeight(block)),
                matchedHex(ai.appdna.sdk.onboarding.fieldBorderColor(block, hasError = false), block),
                matchedHex(ai.appdna.sdk.onboarding.fieldBorderColor(block, hasError = true), block),
            )
        }
    }

    /** The authored name for a resolved weight, so both platforms assert the SAME strings. */
    private fun weightName(weight: androidx.compose.ui.text.font.FontWeight?): String? = when (weight) {
        null -> null
        androidx.compose.ui.text.font.FontWeight.Thin -> "thin"
        androidx.compose.ui.text.font.FontWeight.Light -> "light"
        androidx.compose.ui.text.font.FontWeight.Normal -> "regular"
        androidx.compose.ui.text.font.FontWeight.Medium -> "medium"
        androidx.compose.ui.text.font.FontWeight.SemiBold -> "semibold"
        androidx.compose.ui.text.font.FontWeight.Bold -> "bold"
        androidx.compose.ui.text.font.FontWeight.ExtraBold -> "heavy"
        androidx.compose.ui.text.font.FontWeight.Black -> "black"
        else -> null
    }

    /** Which authored string the resolver's colour actually IS — see [runFieldInputStyle]. */
    private fun matchedHex(
        resolved: androidx.compose.ui.graphics.Color,
        block: ai.appdna.sdk.onboarding.ContentBlock,
    ): String? {
        val candidates = buildList {
            add("#D1D5DB")
            block.field_style?.border_color?.let { add(it) }
            block.field_style?.error_border_color?.let { add(it) }
        }
        return candidates.firstOrNull {
            ai.appdna.sdk.core.StyleEngine.parseColor(it) == resolved
        }
    }


    /**
     * The order a paywall's plans draw in, through the REAL [PaywallPlanOrder].
     *
     * 🔴 `sort_order` was DECODED by both platforms and read by NEITHER, so order came from the
     * array's own order and a document carrying an explicit rank drew its plans in whatever order
     * they happened to be serialised in.
     *
     * 🔴 WHAT THIS DRIVER DOES NOT PROVE, stated because it previously claimed otherwise. It called
     * the sorter "the renderer calls on all three of its plan-resolution sites" — and a driver that
     * calls [PaywallPlanOrder.sorted] directly can see that the SORTER sorts and nothing about
     * whether any renderer calls it. That is how a real bug slipped through: on iOS the sort was wired into the
     * two sites that look a plan up BY ID, never into the one that draws, and this fixture stayed
     * green on both platforms throughout. The render-order claim is `PlanOrderRenderTest` (Android)
     * and `PlanOrderRenderTests` (iOS), which read back what was DRAWN; this one pins the ordering
     * rule itself, which is still worth pinning.
     */
    private fun runPlanOrder(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("plan_order without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val arr = cases.getJSONObject(i).optJSONArray("value") ?: org.json.JSONArray()
            val plans = (0 until arr.length()).map { j ->
                val o = arr.getJSONObject(j)
                ai.appdna.sdk.paywalls.PaywallPlan(
                    // The DTO's required fields are not what this fixture measures; only `id` is
                    // read back, and a plan with no product or price is still a plan to order.
                    id = o.optString("id", ""),
                    product_id = o.optString("id", ""),
                    name = o.optString("id", ""),
                    price = "",
                    sort_order = if (o.has("sort_order") && !o.isNull("sort_order")) o.optInt("sort_order") else null,
                )
            }
            ai.appdna.sdk.paywalls.PaywallPlanOrder.sorted(plans).map { it.id }
        }
    }


    /**
     * Where the progress bar's "Skip" link goes, through the REAL [ProgressSkipTarget] both
     * renderers call.
     *
     * The three `null` reasons are the point: no target, an empty/whitespace target, and a target
     * naming a step that is not in the flow. Each must behave the same on both platforms, and a
     * stale id must degrade to advancing rather than leaving Skip doing nothing.
     */
    private fun runProgressSkipTarget(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("progress_skip_target without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val ids = v.optJSONArray("step_ids")?.let { arr ->
                (0 until arr.length()).map { arr.getString(it) }
            } ?: emptyList()
            ai.appdna.sdk.onboarding.ProgressSkipTarget.resolve(v.optStringOrNull("skip_to_step"), ids)
        }
    }


    /**
     * How far a countdown has run, through the REAL [CountdownProgress] both indicators
     * read.
     *
     * The ring was frozen at `sweepAngle = 270f` here and `trim(to: 0.75)` on iOS — the preview's
     * mock in two renderers — so the cases that matter are the ones a frozen value gets wrong:
     * full, half, expired, and the clamps.
     */
    private fun runCountdownProgress(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("countdown_progress without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.CountdownProgress.remainingFraction(
                v.optLong("remaining"), v.optLong("initial"),
            )
        }
    }


    /**
     * Which variant a paywall countdown draws, through the REAL [PaywallCountdownVariant]
     * the renderer dispatches on. The fallback is the part that would diverge between platforms,
     * so the off-list and empty-string cases carry as much weight as the four real values.
     */
    private fun runCountdownVariant(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("countdown_variant without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.paywalls.PaywallCountdownVariant.resolve(
                v.optStringOrNull("variant"), v.optStringOrNull("timer_variant"),
            )
        }
    }


    /**
     * Which library a BARE icon string belongs to, through the REAL [NamedIcon] both
     * feature renderers call.
     *
     * The unknown-name case is the one that matters: it must answer `lucide` and never `emoji`,
     * because the emoji arm prints the name as prose — which is the defect this fixes.
     */
    private fun runNamedIconLibrary(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("named_icon_library without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.core.NamedIcon.reference(v.optStringOrNull("icon"))?.library
        }
    }

    private fun runSegmentedDefault(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("segmented_default without cases")
        val options = listOf("first", "second").map { ai.appdna.sdk.onboarding.InputOption(id = it, value = it, label = it) }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val current: Any? = if (c.isNull("current")) null else c.get("current")
            ai.appdna.sdk.onboarding.segmentedDefault(current, options, c.optBoolean("required")) ?: ""
        }
    }

    /** The production gate the survey renderer calls on every answer change and on Next / Submit. */
    /**
     * Trigger routing through the REAL [EventTracker.track] and the REAL
     * [ai.appdna.sdk.events.TriggerDispatcher], wired exactly as `configure()` wires them (the
     * tracker's `triggerSink` → `record`). `host_track` goes through the public [AppDNA.track] with the
     * tracker installed, so a host event that is evaluated twice — once in the facade, once in the
     * tracker — shows up as a duplicate result. The evaluator stands in for the two managers and
     * records which surface saw which event; a `reactions` entry makes it track an event back through
     * the same tracker, the way a presentation tracks its `*_shown`.
     */
    private fun runDispatchTriggers(action: JSONObject, spy: Spy) {
        val script = action.optJSONArray("script") ?: unsupported("dispatch_triggers without script")
        val reactions = action.optJSONObject("reactions") ?: JSONObject()
        // A tracker with NO event queue: trigger routing never depends on the queue, and a real queue
        // here would try to upload the ~40 events this driver tracks and hold the single upload claim
        // (EventUploadCoordinator) that later upload tests in the same JVM need.
        ClientSeqCounter.init(ctx)
        DroppedEventsCounter.init(ctx)
        val tracker = EventTracker(IdentityManager(LocalStorage(ctx)), "1.0", "sandbox")
        val dispatcher = ai.appdna.sdk.events.TriggerDispatcher()
        tracker.triggerSink = { e, props -> dispatcher.record(e, props) }
        val out = mutableListOf<String>()
        val reacted = mutableSetOf<String>()
        val evaluator = ai.appdna.sdk.events.TriggerDispatcher.Evaluator { surface, event, _ ->
            val key = "${surface.wire}:$event"
            out.add(key)
            val react = reactions.optStringOrNull(key)
            if (react != null && reacted.add(key)) tracker.track(react, emptyMap())
        }
        AppDNA.installEventTrackerForTest(tracker)
        try {
            for (i in 0 until script.length()) {
                val op = script.getJSONObject(i)
                when (op.getString("op")) {
                    "track" -> {
                        val raw = op.optJSONObject("properties") ?: JSONObject()
                        val map = raw.asMap().filterValues { it != null }.mapValues { it.value!! }
                        tracker.track(op.getString("event"), map)
                    }
                    "track_many" -> {
                        val prefix = op.getString("prefix")
                        for (n in 1..op.getInt("count")) tracker.track("$prefix$n", emptyMap())
                    }
                    "host_track" -> AppDNA.track(op.getString("event"), emptyMap())
                    "attach" -> dispatcher.attach(evaluator)
                    "config_ready" -> dispatcher.markConfigReady()
                    "set_consent" -> tracker.setConsent(op.getBoolean("analytics"))
                    "expect_held" -> out.add("held=" + dispatcher.heldEventNames.joinToString(","))
                    else -> unsupported("dispatch_triggers op ${op.getString("op")}")
                }
            }
        } finally {
            AppDNA.installEventTrackerForTest(null)
        }
        spy.state["results"] = out
        spy.state["dropped_while_held"] = dispatcher.droppedWhileHeld
    }

    private fun runSurveyAnswerEvents(action: JSONObject, spy: Spy) {
        val script = action.optJSONArray("script") ?: unsupported("survey_answer_events without script")
        val gate = ai.appdna.sdk.feedback.SurveyAnswerEvents()
        val out = mutableListOf<String>()
        for (i in 0 until script.length()) {
            val op = script.getJSONObject(i)
            val id = op.getString("question_id")
            val e = when (op.getString("op")) {
                "changed" -> gate.changed(id, op.getString("type"), op.get("answer"))
                "leaving" -> gate.leaving(id)
                else -> unsupported("survey_answer_events op ${op.getString("op")}")
            }
            e?.let { out.add("${it.questionId}=${it.answer}") }
        }
        spy.state["results"] = out
    }

    private fun runSurveyLifecycle(action: JSONObject, spy: Spy) {
        val script = action.optJSONArray("script") ?: unsupported("survey_lifecycle without script")
        val out = mutableListOf<String>()
        val lifecycle = ai.appdna.sdk.feedback.SurveyLifecycle(
            onResult = { r ->
                out += when (r) {
                    is ai.appdna.sdk.feedback.SurveyResult.Completed -> "completed:${r.answers.size}"
                    is ai.appdna.sdk.feedback.SurveyResult.Dismissed -> "dismissed:${r.answeredCount}"
                }
            },
            onClosed = { out += "closed" },
        )
        for (i in 0 until script.length()) {
            when (val op = script.getString(i)) {
                "submit" -> lifecycle.submit(listOf(ai.appdna.sdk.feedback.SurveyAnswer("q1", 8)))
                "dismiss" -> lifecycle.dismiss(1)
                "close" -> lifecycle.close()
                else -> unsupported("survey_lifecycle op $op")
            }
        }
        spy.state["results"] = out
    }

    private fun runSelectDefault(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("select_default without cases")
        val setup = action.optJSONArray("options") ?: unsupported("select_default without action.options")
        val options = (0 until setup.length()).map { setup.getString(it) }
        fun plain(v: Any?): Any? = when (v) {
            null, JSONObject.NULL -> null
            is org.json.JSONArray -> (0 until v.length()).map { plain(v.get(it)) }
            else -> v
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val multi = c.optBoolean("multi")
            val presentation = c.optString("presentation", "dropdown")
            // The production rule, called as the renderers call it.
            val written = ai.appdna.sdk.onboarding.selectDefault(
                current = plain(c.opt("current")),
                optionValues = options,
                defaultValue = plain(c.opt("default")),
                multi = multi,
                maxSelections = if (c.has("max_selections")) c.getInt("max_selections") else null,
                required = c.optBoolean("required"),
                firstOptionRule = presentation == "segmented" || (presentation == "bubble_scroll" && !multi),
            )
            written ?: ""
        }
    }

    private fun runSegmentedPresentation(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("segmented_presentation without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.SegmentedPresentation.drawsSegmentedControl(v.optStringOrNull("display_style"))
        }
    }

    /**
     * Which kind of Rive input an authored value means, through the REAL [RiveInputKind]
     * the renderer calls.
     *
     * 🔴 The values come out of the fixture's JSON, which is the SAME path a published document
     * takes — so a bool arrives as org.json hands it over rather than as a Kotlin literal the
     * driver chose.
     */
    /**
     * `onEventTracked` fires for every event, through the REAL `EventTracker.track` and the
     * REAL lifecycle delegate.
     *
     * 🔴 Driven through the production chokepoint, never re-stated: the claim is that a host sees
     * what the SDK queues, and a driver that called the delegate itself would prove only that the
     * driver can call a delegate.
     *
     * 🔴 `observer_throws` really throws here. Kotlin has no checked exceptions, so this platform's
     * half of the observer guarantee is an explicit `runCatching` in `AppDNA.notifyEventTracked` —
     * and the case after a throwing one is what proves it held.
     */
    private fun runEventObserver(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("track_events_with_observer without cases")
        val names = mutableListOf<String>()
        val props = mutableListOf<Map<String, String>>()
        val throwOn = mutableSetOf<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            if (c.optBoolean("observer_throws", false)) throwOn.add(c.getString("event"))
        }

        val observer = object : ai.appdna.sdk.generated.AppDNALifecycleDelegate {
            override fun onEventTracked(name: String, properties: Map<String, Any?>) {
                names.add(name)
                props.add(properties.entries.associate { it.key to it.value.toString() })
                if (name in throwOn) throw IllegalStateException("host handler threw")
            }
        }

        val previous = AppDNA.lifecycleDelegateOrNull
        AppDNA.lifecycleDelegateOrNull = observer
        try {
            val p = pipeline ?: Pipeline("evt_observer").also { pipeline = it }
            for (i in 0 until cases.length()) {
                val c = cases.getJSONObject(i)
                val event = c.optStringOrNull("event") ?: continue
                val raw = c.optJSONObject("properties") ?: JSONObject()
                val map = raw.asMap().filterValues { it != null }.mapValues { it.value!! }
                p.tracker.track(event, map)
            }
            spy.state["queued"] = p.envelopes().size
        } finally {
            AppDNA.lifecycleDelegateOrNull = previous
        }

        spy.state["observed"] = names
        spy.state["observed_properties"] = props
    }

    private fun runRiveInputKind(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_rive_input_kind without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            // An absent key and an explicit null are the same instruction: none.
            val raw = if (!c.has("value") || c.isNull("value")) null else c.get("value")
            ai.appdna.sdk.core.RiveInputKind.of(raw)?.name?.lowercase()
        }
    }

    /** A vertical number wheel's drum (height, end padding, row pitch), through the REAL `NumberWheelRows`. */
    private fun runNumberWheelRows(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_number_wheel_rows without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val d = ai.appdna.sdk.onboarding.NumberWheelRows.resolve(
                if (c.has("wheel_height")) c.getDouble("wheel_height") else null,
                if (c.has("visible_items")) c.getInt("visible_items") else null,
            )
            listOf(d.height, d.padding, d.row ?: JSONObject.NULL)
        }
    }

    /** How the back control draws an authored glyph, through the REAL `NavBackGlyph` the nav row calls. */
    private fun runNavBackGlyph(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_nav_back_glyph without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.onboarding.NavBackGlyph.resolve(c.optStringOrNull("icon"), if (c.has("stroke")) c.getDouble("stroke") else null, if (c.has("width")) c.getDouble("width") else null)
        }
    }

    /**
     * each case drawn through the REAL markdown function its renderer calls (onboarding
     * `parseMarkdownToAnnotatedString`, paywall legal `buildAnnotatedStringWithLinks`), with the flag the REAL resolver
     * returns from the REAL parse (`LinkUnderline` over the parsed block / section), then the drawn links, the links
     * drawn underlined, and whether any non-link text is underlined counted.
     */
    private fun runLinkUnderline(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_link_underline without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val drawn = if (c.optString("surface") == "paywall_legal") {
                @Suppress("UNCHECKED_CAST")
                val cfg = jsonValueToKotlin(c.getJSONObject("config")) as Map<String, Any>
                val pw = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                    "pw_link_underline",
                    mapOf(
                        "id" to "pw_link_underline", "name" to "Link underline", "type" to "custom", "version" to 1,
                        "layout" to mapOf("sections" to emptyList<Any>()),
                        "sections" to listOf(mapOf("id" to "legal_1", "type" to "legal", "data" to cfg)),
                        "plans" to emptyList<Any>(), "cta" to emptyMap<String, Any>(),
                    ),
                ) ?: error("the paywall did not parse")
                val legal = pw.sections.first { it.type == "legal" }
                val data = legal.data ?: error("the legal section did not parse")
                ai.appdna.sdk.paywalls.buildAnnotatedStringWithLinks(
                    data.text ?: "", androidx.compose.ui.graphics.Color.Blue,
                    ai.appdna.sdk.onboarding.LinkUnderline.resolveValue(legal.link_underline),
                )
            } else {
                val type = c.optString("block_type", "rich_text")
                val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                    mapOf(
                        "id" to "fixture_step", "type" to "custom",
                        "config" to mapOf(
                            "content_blocks" to listOf(
                                mapOf("id" to "lu", "type" to type, "field_config" to jsonToMap(c.optJSONObject("field_config") ?: JSONObject())),
                            ),
                        ),
                    ),
                ) ?: error("a step did not parse")
                val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
                ai.appdna.sdk.onboarding.parseMarkdownToAnnotatedString(
                    c.optString("markdown"), androidx.compose.ui.text.TextStyle.Default, androidx.compose.ui.graphics.Color.Blue,
                    underlineMarkers = type == "rich_text",
                    linkUnderline = ai.appdna.sdk.onboarding.LinkUnderline.resolve(block.field_config),
                )
            }
            val underlined = BooleanArray(drawn.length)
            drawn.spanStyles.forEach { r ->
                if (r.item.textDecoration?.contains(androidx.compose.ui.text.style.TextDecoration.Underline) == true) {
                    for (k in r.start until r.end) underlined[k] = true
                }
            }
            val urls = drawn.getStringAnnotations("URL", 0, drawn.length)
            val inLink = BooleanArray(drawn.length)
            urls.forEach { a -> for (k in a.start until a.end) inLink[k] = true }
            mapOf(
                "links" to urls.size,
                "underlined_links" to urls.count { a -> (a.start until a.end).any { underlined[it] } },
                "underlined_plain" to drawn.text.indices.any { underlined[it] && !inLink[it] && !drawn.text[it].isWhitespace() },
            )
        }
    }

    private fun runCompactPickerHeight(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_compact_picker_height without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            ai.appdna.sdk.onboarding.CompactPickerHeight.resolve(
                if (v.has("numeric")) v.getDouble("numeric") else null,
                v.optStringOrNull("token"),
            )
        }
    }

    /**
     * A likert scale's bounds and anchor visibility, through the REAL `LikertScaleRule`.
     *
     * 🔴 Driven through the production rule, never re-stated: the clamp exists because a reversed
     * range draws ZERO buttons on this platform and TRAPS on the other, and a driver computing its
     * own bounds could only ever agree with itself (Rule 25).
     */
    private fun runLikertBounds(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_likert_bounds without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val min = if (v.has("min")) v.getInt("min") else null
            val max = if (v.has("max")) v.getInt("max") else null
            val b = ai.appdna.sdk.feedback.LikertScaleRule.bounds(min, max)
            val n = ai.appdna.sdk.feedback.LikertScaleRule.count(min, max)
            val anchors = ai.appdna.sdk.feedback.LikertScaleRule.showsAnchors(
                v.optStringOrNull("low_label"),
                v.optStringOrNull("high_label"),
            )
            "${b.lo}-${b.hi} n=$n anchors=$anchors"
        }
    }

    /**
     * Whether a plan shows the STORE's price or the one an author typed, through the REAL
     * policy both renderers call.
     *
     * The authored string is the FALLBACK on every failure path, so most cases here are failures:
     * an absent `store_price` stands for a lookup that threw, timed out, or returned no such
     * product, and the renderer cannot tell those apart — nor should it, since the answer is the same.
     */
    private fun runStorePrice(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_store_price without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val out = ai.appdna.sdk.billing.StorePriceSubstitution.resolve(
                authoredPrice = if (v.has("authored_price")) v.getString("authored_price") else null,
                productId = if (v.has("product_id")) v.getString("product_id") else null,
                useStorePrice = if (v.has("use_store_price")) v.getBoolean("use_store_price") else null,
                storePrice = if (v.has("store_price")) v.getString("store_price") else null,
            )
            listOf(out.priceDisplay, out.source)
        }
    }

    /**
     * A plan's savings claim against the prices the paywall DRAWS, through the real paywall PARSER, the
     * presenter's real `applyingStoreFacts` and its savings pass — the path a device runs.
     *
     * Each case's plans are published inside a `plans` section in `layout.sections`, where every real
     * paywall keeps them. `store_*` keys are what Play answered and are stripped from the published plan.
     */
    @Suppress("UNCHECKED_CAST")
    /**
     * a pack plan's per-unit line and a `{price}` CTA, through the real paywall PARSER (inside a `plans` section in
     * `layout.sections`), the presenter's real store substitution, and the `perUnitPrice` / [ai.appdna.sdk.paywalls.PlanPack]
     * the card and the CTA draw from. `store_*` keys are what the store answered and are stripped from the published plan.
     */
    private fun runPlanPack(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_pack without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val p = v.getJSONObject("plan")
            val id = p.optString("product_id")
            val facts = mutableMapOf<String, ai.appdna.sdk.billing.StorePriceLookup.StoreFacts>()
            if (p.has("store_price") || p.has("store_amount")) {
                facts[id] = ai.appdna.sdk.billing.StorePriceLookup.StoreFacts(
                    price = if (p.has("store_price")) p.getString("store_price") else null,
                    periodIso = null,
                    amount = if (p.has("store_amount")) p.getDouble("store_amount") else null,
                )
            }
            val published = jsonToMap(p).filterKeys { !it.startsWith("store_") }
            val doc = mapOf<String, Any>(
                "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("type" to "plans", "config" to mapOf("plans" to listOf(published))))),
            )
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fixture_paywall", doc)
                ?: error("the paywall did not parse")
            val plan = config.applyingStoreFacts(facts).sections.firstOrNull { it.type == "plans" }?.data?.plans?.firstOrNull()
                ?: error("no plan drawn")
            val line = ai.appdna.sdk.paywalls.PlanPack.perUnitLine(plan.perUnitPrice, plan.per_unit_format)
            val cta = if (v.has("cta_text")) ai.appdna.sdk.paywalls.PlanPack.fillCtaPrice(v.getString("cta_text"), plan.displayPrice) else null
            listOf(line, cta)
        }
    }

    private fun runPlanSavings(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_savings without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).getJSONObject("value").getJSONArray("plans")
            val facts = mutableMapOf<String, ai.appdna.sdk.billing.StorePriceLookup.StoreFacts>()
            val published = (0 until raw.length()).map { j ->
                val p = raw.getJSONObject(j)
                val id = p.optString("product_id")
                if (p.has("store_price") || p.has("store_period") || p.has("store_amount")) {
                    facts[id] = ai.appdna.sdk.billing.StorePriceLookup.StoreFacts(
                        price = if (p.has("store_price")) p.getString("store_price") else null,
                        periodIso = if (p.has("store_period")) p.getString("store_period") else null,
                        amount = if (p.has("store_amount")) p.getDouble("store_amount") else null,
                    )
                }
                jsonToMap(p).filterKeys { !it.startsWith("store_") }
            }
            val doc = mapOf<String, Any>(
                "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("type" to "plans", "config" to mapOf("plans" to published)))),
            )
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fixture_paywall", doc)
                ?: error("the paywall did not parse")
            val drawn = config.applyingStoreFacts(facts)
            val plans = drawn.sections.firstOrNull { it.type == "plans" }?.data?.plans ?: emptyList()
            plans.map { listOf(it.badge, it.savings_text) }
        }
    }

    /**
     * Whether a step advances by itself, through the REAL step PARSER and the real policy.
     *
     * Parsing the step is the load-bearing half: the console writes these two fields inside the
     * step's `layout`, so a reader handed a constructed `OnboardingStep` would pass while every
     * authored splash screen sat there forever. It also pins the number cast — Firestore hands an
     * integral JSON number back as a Long, and `as? Double` on `3` is null.
     */
    private fun runStepAutoAdvance(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_step_auto_advance without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = jsonToMap(cases.getJSONObject(i).getJSONObject("value")).toMutableMap()
            raw.putIfAbsent("id", "fixture_step")
            raw.putIfAbsent("type", "splash")
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(raw)
                ?: error("a step did not parse")
            ai.appdna.sdk.onboarding.StepAutoAdvance.delaySeconds(step)
        }
    }

    /** Whether a button's dependencies hold, through the REAL block parse and the real policy. */
    @Suppress("UNCHECKED_CAST")
    private fun runCtaDependencies(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_cta_dependencies without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val blocks = v.getJSONArray("blocks").asList() + listOf(v.getJSONObject("button").asMap())
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to blocks)),
            ) ?: error("a step did not parse")
            val parsed = step.config.content_blocks!!
            val button = parsed.single { it.id == "cta" }
            ai.appdna.sdk.onboarding.CtaDependencies.met(button, parsed, v.getJSONObject("input_values").asMap())
        }
    }

    /** The question asked before a Select's advance, through the REAL block parse and the real policy. */
    private fun runSelectAdvanceConfirm(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_select_advance_confirm without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf("content_blocks" to listOf(v.getJSONObject("block").asMap())),
                ),
            ) ?: error("a step did not parse")
            val block = step.config.content_blocks!!.single()
            ai.appdna.sdk.onboarding.SelectAdvanceOnPick.confirmation(block)?.let { mapOf("text" to it.text, "yes" to it.yes, "no" to it.no) }
        }
    }

    /** The right/wrong message for a selection, through the REAL block parse and the real policy. */
    private fun runSelectAnswerFeedback(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_select_answer_feedback without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val selection = v.getJSONArray("selection").let { a -> (0 until a.length()).map { a.getString(it) } }
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf("content_blocks" to listOf(v.getJSONObject("block").asMap())),
                ),
            ) ?: error("a step did not parse")
            val block = step.config.content_blocks!!.single()
            ai.appdna.sdk.onboarding.SelectAnswerFeedback.message(block, selection)?.let {
                mapOf("verdict" to if (it.isCorrect) "correct" else "wrong", "text" to it.text, "color" to it.colorHex)
            }
        }
    }

    /** The countdown a self-advancing step draws, through the REAL step parser and the real resolver. */
    private fun runAutoAdvanceIndicator(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_auto_advance_indicator without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val raw = jsonToMap(c.getJSONObject("step")).toMutableMap()
            raw.putIfAbsent("id", "fixture_step")
            raw.putIfAbsent("type", "splash")
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(raw) ?: error("a step did not parse")
            ai.appdna.sdk.onboarding.AutoAdvanceIndicator.resolve(step, c.getDouble("elapsed_seconds"))?.let {
                mapOf(
                    "style" to it.style, "label" to it.label, "fraction" to it.fraction, "position" to it.position,
                    "text_color" to it.textColor, "font_size" to it.fontSize, "bar_color" to it.barColor,
                    "track_color" to it.trackColor, "bar_height" to it.barHeight,
                )
            }
        }
    }

    /**
     * How far a block's background reaches on each side, through the REAL block parse (Firestore
     * hands an integral number back as a Long, a string stays a string) and the real resolver.
     */
    private fun runBlockBleed(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_block_bleed without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf(
                        "content_blocks" to listOf(
                            mapOf("id" to "bleed", "type" to "multi_buttons", "field_config" to jsonToMap(c.getJSONObject("field_config"))),
                        ),
                    ),
                ),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val r = ai.appdna.sdk.onboarding.BlockFullBleed.resolve(
                block.field_config,
                stepInset = c.getDouble("step_inset"),
                edgeTop = c.getDouble("edge_top"),
                edgeBottom = c.getDouble("edge_bottom"),
            )
            listOf(r.top, r.right, r.bottom, r.left)
        }
    }

    /**
     * flows10 block looks ([ai.appdna.sdk.onboarding.BlockLooks]), each through the REAL block parse of a block of
     * the case's `block_type` carrying the case's `field_config`, and the real resolver for the case's `look`.
     */
    private fun runBlockLook(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_block_look without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf(
                        "content_blocks" to listOf(
                            mapOf(
                                "id" to "look",
                                "type" to c.optString("block_type", "button"),
                                "field_config" to jsonToMap(c.getJSONObject("field_config")),
                                "text" to c.optString("text", ""),
                                "field_options" to (c.optJSONArray("field_options")?.let { a -> (0 until a.length()).map { jsonToMap(a.getJSONObject(it)) } } ?: emptyList<Any>()),
                                "providers" to (c.optJSONArray("providers")?.let { a -> (0 until a.length()).map { jsonToMap(a.getJSONObject(it)) } } ?: emptyList<Any>()),
                            // a case's `row` carries the row's own keys (children, row_child_fill, …), merged in.
                            ) + (c.optJSONObject("row")?.let { @Suppress("UNCHECKED_CAST") (jsonValueToKotlin(it) as Map<String, Any>) } ?: emptyMap()),
                        ),
                    ),
                ),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val fc = block.field_config
            when (val look = c.getString("look")) {
                "button_icon" -> ai.appdna.sdk.onboarding.ButtonIconLook.resolve(fc)?.let { r ->
                    mapOf(
                        "present" to true, "library" to r.library, "name" to r.name, "color" to (r.color ?: "label"),
                        "size" to r.size, "position" to if (r.trailing) "trailing" else "leading",
                    )
                } ?: mapOf("present" to false)
                "chunky_edge_button", "chunky_edge_option" -> (
                    if (look == "chunky_edge_button") ai.appdna.sdk.onboarding.ChunkyEdge.button(fc, c.optString("fill", ""), c.optBoolean("disabled", false))
                    else ai.appdna.sdk.onboarding.ChunkyEdge.option(fc, c.optBoolean("selected", false))
                    )?.let { r -> mapOf("present" to true, "width" to r.width, "color" to (r.color ?: "border")) }
                    ?: mapOf("present" to false)
                "speech_bubble" -> ai.appdna.sdk.onboarding.SpeechBubbleLook.resolve(fc).let { r ->
                    mapOf(
                        "tail" to r.tail, "tail_width" to r.tailWidth, "tail_length" to r.tailLength,
                        "border_width" to r.borderWidth, "border_color" to r.borderColor,
                        "font_size" to r.fontSize, "font_weight" to r.fontWeight, "corner_radius" to r.cornerRadius,
                        "line_height" to (r.lineHeight ?: JSONObject.NULL), "padding_vertical" to r.paddingVertical, "padding_horizontal" to r.paddingHorizontal,
                        "color_runs" to ai.appdna.sdk.core.HeadingColorRuns.has(block.text ?: ""),
                        "rich" to ai.appdna.sdk.onboarding.BubbleRuns.has(block.text ?: ""),
                    )
                }
                "border_dash" -> mapOf("dash" to ai.appdna.sdk.onboarding.BlockBorderDash.dash(block.block_style), "gap" to ai.appdna.sdk.onboarding.BlockBorderDash.gap(block.block_style))
                "option_indicator" -> ai.appdna.sdk.onboarding.OptionIndicatorLook.resolve(fc).let { r ->
                    mapOf(
                        "indicator" to r.indicator, "box" to r.box, "box_radius" to r.boxRadius, "box_border" to r.boxBorder,
                        "unselected_fill" to (r.unselectedFill ?: "none"),
                    )
                }
                "option_extras" -> {
                    val option = block.field_options?.firstOrNull()
                    val cornerTab = option?.badge?.position == "corner_tab"
                    ai.appdna.sdk.onboarding.OptionIconLook.resolve(option?.icon_ref, fc)?.let { r ->
                        mapOf(
                            "icon" to true, "library" to r.library, "name" to r.name, "color" to (r.color ?: "title"),
                            "size" to r.size, "disc" to (r.disc ?: "none"), "outline" to r.outline, "corner_tab" to cornerTab,
                        )
                    } ?: mapOf("icon" to false, "corner_tab" to cornerTab)
                }
                "button_answer" -> ai.appdna.sdk.onboarding.ButtonAnswer.resolve(fc)?.let { (f, v) ->
                    mapOf("present" to true, "field" to f, "value" to v)
                } ?: mapOf("present" to false)
                "row_child_fill" -> mapOf("child_fill" to ai.appdna.sdk.onboarding.RowChildFill.resolve(block))
                "row_children" -> mapOf("children" to (block.children ?: emptyList()).map { it.id })
                "row_child_sizing" -> {
                    val mode = ai.appdna.sdk.onboarding.RowChildSizing.mode(
                        if (c.has("element_width")) c.getString("element_width") else null, c.optBoolean("child_fill", true),
                    )
                    mapOf("mode" to mode, "yields" to ai.appdna.sdk.onboarding.RowChildSizing.yieldsWidth(c.optString("child_type", ""), mode))
                }
                "social_layout" -> ai.appdna.sdk.onboarding.SocialLayoutLook.resolve(fc).let { r -> mapOf("icon_row" to r.iconRow, "size" to r.size) }
                "cta_unmet_display" -> mapOf("display" to ai.appdna.sdk.onboarding.CtaUnmetDisplay.resolve(fc))
                "cta_disabled_text" -> mapOf("ink" to (ai.appdna.sdk.onboarding.CtaDisabledInk.resolve(fc) ?: ""))
                "button_underline" -> mapOf("underline" to ai.appdna.sdk.onboarding.ButtonUnderline.resolve(fc))
                "button_shadow" -> ai.appdna.sdk.onboarding.ButtonShadowLook.resolve(fc)?.let { r ->
                    mapOf("present" to true, "color" to r.color, "blur" to r.blur, "x" to r.x, "y" to r.y)
                } ?: mapOf("present" to false)
                "password_reveal_toggle" -> mapOf("toggle" to ai.appdna.sdk.onboarding.PasswordRevealToggle.resolve(fc))
                "password_reveal_icon" -> ai.appdna.sdk.onboarding.PasswordRevealIconLook.resolve(fc).let { r -> mapOf("color" to (r.color ?: ""), "size" to (r.size ?: 0.0)) }
                "grid_cell_vertical_alignment" -> mapOf("alignment" to ai.appdna.sdk.onboarding.GridCellVerticalAlignment.resolve(fc))
                "calendar_month_type" -> mapOf("summary" to ai.appdna.sdk.onboarding.CalendarMonthLook.resolve(fc).summary)
                "select_wheel" -> ai.appdna.sdk.onboarding.SelectWheelLook.resolve(block, block.field_options.orEmpty()).let { look ->
                    mapOf("summary" to look.summary(look.startRow(null, fc?.get("default_value"))))
                }
                "carousel" -> ai.appdna.sdk.onboarding.CarouselLook.resolve(fc).let { r ->
                    mapOf("peek" to r.peek, "spacing" to r.spacing, "indicators" to r.indicators)
                }
                "stack_place" -> mapOf("place" to (ai.appdna.sdk.onboarding.StackPlace.resolve(fc) ?: "inherit"))
                "transform" -> ai.appdna.sdk.onboarding.BlockTransform.resolve(fc).let { r ->
                    mapOf("rotation" to r.rotation, "offset_x" to r.offsetX, "offset_y" to r.offsetY)
                }
                "timeline_marker" -> mapOf(
                    "markers" to block.timeline_items.orEmpty().map {
                        ai.appdna.sdk.onboarding.TimelineItemMarker.resolve(it.status, it.image_url, it.icon).summary
                    },
                )
                "timeline" -> ai.appdna.sdk.onboarding.TimelineLook.resolve(fc).let { r ->
                    mapOf(
                        "cards" to r.cards, "card_color" to (r.cardColor ?: ""), "card_radius" to r.cardRadius,
                        "current_border" to (r.currentBorderColor ?: ""), "line_width" to r.lineWidth,
                    )
                }
                "row_padding" -> ai.appdna.sdk.onboarding.RowPaddingLook.resolve(fc).let { r -> mapOf("padding" to r.padding, "clip" to r.clip) }
                "option_indicator_gap" -> ai.appdna.sdk.onboarding.OptionIndicatorGapLook.resolve(fc)?.let { g ->
                    mapOf("present" to true, "gap" to g)
                } ?: mapOf("present" to false)
                "wheel_band_color" -> ai.appdna.sdk.onboarding.WheelBandColorLook.resolve(fc)?.let { mapOf("present" to true, "color" to it) }
                    ?: mapOf("present" to false)
                "wheel_layout" -> {
                    val look = ai.appdna.sdk.onboarding.WheelLayoutLook.resolve(fc)
                    val sizer = ai.appdna.sdk.onboarding.WheelLayoutLook.sizer(c.optString("column", ""))
                    mapOf(
                        "band" to (if (look.capsule) "capsule" else "rounded"),
                        "band_radius" to ai.appdna.sdk.onboarding.WheelLayoutLook.bandRadius(look, c.optDouble("row", 38.0)),
                        "packed" to look.packed, "gap" to look.gap, "sizer_present" to (sizer != null),
                    ) + (sizer?.let { mapOf("sizer" to it) } ?: emptyMap())
                }
                "wheel_rows" -> ai.appdna.sdk.onboarding.WheelRowLook.resolve(fc).let { look ->
                    mapOf(
                        "selected_size_present" to (look.selectedFontSize != null), "vertical_only" to look.verticalOnly,
                        "scale_x" to ai.appdna.sdk.onboarding.WheelRowLook.scaleX(look.verticalOnly, c.optDouble("scale", 1.0)),
                    ) + (look.selectedFontSize?.let { mapOf("selected_size" to it) } ?: emptyMap())
                }
                "wheel_curve" -> {
                    val h = ai.appdna.sdk.onboarding.WheelCurveLook.rowHeight(fc)
                    val angle = ai.appdna.sdk.onboarding.WheelCurveLook.angle(fc)
                    val t = ai.appdna.sdk.onboarding.WheelCurveLook.transform(c.optDouble("d", 0.0), c.optDouble("row", 38.0), angle)
                    mapOf(
                        "row_height_present" to (h != null), "angle" to angle, "offset" to Math.round(t.offset * 100) / 100.0,
                        "scale" to Math.round(t.scale * 1000) / 1000.0, "visible" to t.visible,
                    ) + (h?.let { mapOf("row_height" to it) } ?: emptyMap())
                }
                "radio_disc" -> ai.appdna.sdk.onboarding.RadioDiscLook.size(fc)?.let { s -> mapOf("present" to true, "size" to s) }
                    ?: mapOf("present" to false)
                // the REAL placement of a block in its row (`mapBlockAlignment`)
                "block_align" -> mapOf("align" to when (ai.appdna.sdk.onboarding.mapBlockAlignment(block.horizontal_align, null)) {
                    androidx.compose.ui.Alignment.CenterStart -> "leading"
                    androidx.compose.ui.Alignment.CenterEnd -> "trailing"
                    androidx.compose.ui.Alignment.Center -> "center"
                    else -> "other"
                })
                "rating_align" -> mapOf("align" to ai.appdna.sdk.onboarding.RatingAlignLook.resolve(block.horizontal_align))
                "date_wheel_weight" -> ai.appdna.sdk.onboarding.DateWheelWeightLook.resolve(fc)?.let { w ->
                    mapOf("present" to true, "weight" to w)
                } ?: mapOf("present" to false)
                "agreement" -> ai.appdna.sdk.onboarding.AgreementLook.resolve(fc).let { r ->
                    r.fontSize?.let { f -> mapOf("radius" to r.checkboxRadius, "font_present" to true, "font_size" to f, "size" to r.checkboxSize) }
                        ?: mapOf("radius" to r.checkboxRadius, "font_present" to false, "size" to r.checkboxSize)
                }
                "radio_ring" -> ai.appdna.sdk.onboarding.RadioRingLook.resolve(fc)?.let { r ->
                    mapOf("present" to true, "size" to r.size, "stroke" to r.stroke, "color" to r.color)
                } ?: mapOf("present" to false)
                "date_wheel_columns" -> ai.appdna.sdk.onboarding.DateWheelColumnsLook.resolve(fc).let { r ->
                    mapOf("columns" to (r.order ?: emptyList()), "full_month_names" to r.fullMonthNames)
                }
                "segmented_bar" -> {
                    val filled = block.filled_segments ?: 0
                    val total = block.total_segments ?: 0
                    val look = ai.appdna.sdk.onboarding.SegmentedBarLook.resolve(fc, block.progress_value, filled, total)
                    val r4 = { v: Double -> Math.round(v * 10000.0) / 10000.0 }
                    mapOf(
                        "proportional" to look.proportional, "capsule" to look.capsule, "fraction" to r4(look.fraction),
                        "fills" to (0 until total).map { r4(ai.appdna.sdk.onboarding.SegmentedBarLook.fill(look, it, total, filled)) },
                    )
                }
                "segment_weights" -> {
                    // The fixture JSON's arrays reach this runner as org.json arrays inside the map; a published config
                    // reaches the parser as plain lists, so the block is parsed again with its field_config converted.
                    @Suppress("UNCHECKED_CAST")
                    val plainFc = jsonValueToKotlin(c.getJSONObject("field_config")) as Map<String, Any>
                    val reparsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                        mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(
                            mapOf<String, Any>("id" to "look", "type" to "progress_bar", "field_config" to plainFc) +
                                (c.optJSONObject("row")?.let { @Suppress("UNCHECKED_CAST") (jsonValueToKotlin(it) as Map<String, Any>) } ?: emptyMap()),
                        ))),
                    )?.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
                    val w = ai.appdna.sdk.onboarding.SegmentedBarLook.weights(reparsed.field_config)
                    val filled = block.filled_segments ?: 0
                    val total = w?.size ?: (block.total_segments ?: 0)
                    val look = ai.appdna.sdk.onboarding.SegmentedBarLook.resolve(fc, block.progress_value, filled, total)
                    val r4 = { v: Double -> Math.round(v * 10000.0) / 10000.0 }
                    fun n(d: Double): String = if (d == kotlin.math.floor(d)) d.toLong().toString() else d.toString()
                    mapOf(
                        "weights" to (w?.joinToString(",") { n(it) } ?: "none"),
                        "fills" to (0 until total).map { r4(ai.appdna.sdk.onboarding.SegmentedBarLook.fill(look, it, total, filled, w)) },
                    )
                }
                "social_icon_size" -> mapOf(
                    "sizes" to block.providers.orEmpty().map { p ->
                        ai.appdna.sdk.onboarding.SocialIconSizeLook.resolve(p.icon_size)
                            ?.let { if (it == kotlin.math.floor(it)) it.toLong().toString() else it.toString() } ?: "none"
                    },
                )
                "social_icon_column" -> {
                    fun n(d: Double): String = if (d == kotlin.math.floor(d)) d.toLong().toString() else d.toString()
                    val column = ai.appdna.sdk.onboarding.SocialIconColumn.resolve(block.providers.orEmpty()) { p ->
                        p.type == "google" && ai.appdna.sdk.core.GoogleMarkChip.isNeeded(buttonStyle = "filled", backgroundHex = p.bg_color, iconStyle = p.icon_style)
                    }
                    mapOf("column" to (column?.let { "${n(it.width)}|${it.gap?.let(::n) ?: "-"}" } ?: "none"))
                }
                "social_icon_spacing" -> mapOf(
                    "spacings" to block.providers.orEmpty().map { p ->
                        ai.appdna.sdk.onboarding.SocialIconSpacingLook.resolve(p.icon_spacing)
                            ?.let { if (it == kotlin.math.floor(it)) it.toLong().toString() else it.toString() } ?: "none"
                    },
                )
                "social_label_weight" -> mapOf(
                    "weights" to block.providers.orEmpty().map { ai.appdna.sdk.onboarding.SocialLabelWeightLook.resolve(it.font_weight) },
                )
                "social_provider_icon" -> mapOf(
                    "glyphs" to block.providers.orEmpty().map { ai.appdna.sdk.onboarding.SocialProviderGlyph.resolve(it.type, it.show_icon) },
                )
                "orbit_icon" -> mapOf("kind" to ai.appdna.sdk.onboarding.OrbitIcon.kind(block.loading_items?.firstOrNull()?.icon))
                "orbit_spacing" -> ai.appdna.sdk.onboarding.OrbitSpacing.resolve(fc).let { r -> mapOf("line_gap" to r.lineGap, "ring_opacity" to r.ringOpacity) }
                "orbit" -> ai.appdna.sdk.onboarding.OrbitLook.resolve(fc).let { r -> mapOf("still" to r.still, "progress_line" to r.progressLine) }
                "input_text_align" -> mapOf("align" to (ai.appdna.sdk.onboarding.InputTextAlign.resolve(fc) ?: "default"))
                "input_text_transform" -> mapOf(
                    "value" to ai.appdna.sdk.onboarding.InputTextTransform.apply(c.optString("text", ""), fc?.get("text_transform")),
                )
                "image_bleed" -> ai.appdna.sdk.onboarding.BlockFullBleed.resolve(
                    ai.appdna.sdk.onboarding.ImageBleed.blockBleedConfig(block.type, fc),
                    stepInset = c.optDouble("step_inset", 0.0), edgeTop = 0.0, edgeBottom = 0.0,
                ).let { r -> mapOf("sides" to ai.appdna.sdk.onboarding.ImageBleed.sides(fc), "left" to r.left, "right" to r.right) }
                "option_row" -> ai.appdna.sdk.onboarding.OptionRowLook.resolve(fc).let { r ->
                    mapOf("trailing_flush_image" to r.trailingFlushImage, "flush_image_width" to r.flushImageWidth, "chevron" to r.chevron)
                }
                else -> error("unknown look $look")
            }
        }
    }

    /** award / stats / logos items, through the REAL block parse or the REAL paywall parse, and the real resolver. */
    private fun runSocialProofVariants(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_social_proof_variants without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val config = c.getJSONObject("config").asMap().filterValues { it != null } as Map<String, Any>
            val resolved = if (c.optString("surface") == "paywall") {
                @Suppress("UNCHECKED_CAST")
                val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                    "pw_sp",
                    mapOf("id" to "pw_sp", "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to "social_proof", "config" to config)))),
                ) ?: throw AssertionError("[resolve_social_proof_variants] the paywall did not parse")
                val section = paywall.sections.firstOrNull { it.type == "social_proof" } ?: throw AssertionError("the section was dropped")
                ai.appdna.sdk.core.SocialProofVariants.resolve(section.data?.sub_type, section.data?.proof_items)
            } else {
                val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                    mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf(
                        "content_blocks" to listOf(mapOf("id" to "sp", "type" to "social_proof", "field_config" to config)),
                    )),
                ) ?: error("a step did not parse")
                val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
                check(block.type == "social_proof") { "the block type must parse as social_proof" }
                ai.appdna.sdk.core.SocialProofVariants.resolve(block.field_config?.get("sub_type"), block.field_config?.get("proof_items"))
            }
            listOf(resolved?.variant, (resolved?.items ?: emptyList()).map { listOf(it.title, it.subtitle, it.imageUrl) })
        }
    }

    /** flows10 — `ruler_labels` through the REAL block parse and [ai.appdna.sdk.onboarding.parseMeasurementConfig]. */
    private fun runMeasurementRulerLabels(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_measurement_ruler_labels without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val extra = cases.getJSONObject(i).getJSONObject("extra").asMap().filterValues { it != null }.mapValues { it.value!! }
            val block = mapOf<String, Any>("id" to "wp", "type" to "wheel_picker", "field_id" to "w",
                "field_config" to (mapOf("measurement_type" to "weight", "measurement_style" to "ruler", "units" to listOf(mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0), mapOf("id" to "lb", "label" to "lb", "min" to 66, "max" to 441, "step" to 0.2, "decimals" to 1, "factor" to 2.20462, "offset" to 0))) + extra))
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val mc = ai.appdna.sdk.onboarding.parseMeasurementConfig(b) ?: error("measurement mode must resolve")
            "${mc.rulerLabels}|${mc.unitTogglePill}|${mc.rulerFill ?: "none"}"
        }
    }

    /** The ruler's major tick colour through the REAL block parse and parseMeasurementConfig. */
    private fun runMeasurementRulerMajorTickColor(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_measurement_ruler_major_tick_color without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val extra = cases.getJSONObject(i).getJSONObject("extra").asMap().filterValues { it != null }.mapValues { it.value!! }
            val block = mapOf<String, Any>("id" to "wp", "type" to "wheel_picker", "field_id" to "w",
                "field_config" to (mapOf("measurement_type" to "weight", "measurement_style" to "ruler", "units" to listOf(mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0))) + extra))
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            (ai.appdna.sdk.onboarding.parseMeasurementConfig(b) ?: error("measurement mode must resolve")).rulerMajorTickColor ?: "none"
        }
    }

    /** the ruler's centre needle through the REAL block parse and parseMeasurementConfig. */
    private fun runMeasurementRulerNeedle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_measurement_ruler_needle without cases")
        fun n(d: Double): String = if (d == kotlin.math.floor(d)) d.toLong().toString() else d.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val extra = cases.getJSONObject(i).getJSONObject("extra").asMap().filterValues { it != null }.mapValues { it.value!! }
            val block = mapOf<String, Any>("id" to "wp", "type" to "wheel_picker", "field_id" to "w",
                "field_config" to (mapOf("measurement_type" to "weight", "measurement_style" to "ruler", "units" to listOf(mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0))) + extra))
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val nd = (ai.appdna.sdk.onboarding.parseMeasurementConfig(b) ?: error("measurement mode must resolve")).rulerNeedle
            "${nd.width?.let { n(it) } ?: "none"}|${nd.height?.let { n(it) } ?: "none"}"
        }
    }

    /** Decode one block through the REAL step parser. */
    private fun parseFixtureBlock(block: Map<String, Any>): ai.appdna.sdk.onboarding.ContentBlock {
        val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
            mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
        ) ?: error("a step did not parse")
        return step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
    }

    /**
     * A compound unit and a unit that follows another answer, through the REAL block parse and
     * parseMeasurementConfig, replayed with the production arithmetic the wheel calls (measurementSourcedUnitIndex,
     * measurementCompoundSplit / Compose, measurementToBase / FromBase / Snap).
     */
    private fun runMeasurementCompound(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_measurement_compound without cases")
        fun fmt(v: Double, decimals: Int): String = "%.${decimals}f".format(java.util.Locale.US, v)
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i).asMap()
            @Suppress("UNCHECKED_CAST")
            val fc = (c["field_config"] as Map<String, Any?>).filterValues { it != null }.mapValues { it.value!! }
            val block = parseFixtureBlock(mapOf("id" to "wp", "type" to "wheel_picker", "field_id" to "w", "field_config" to fc))
            val cfg = ai.appdna.sdk.onboarding.parseMeasurementConfig(block) ?: return@map "unusable"
            val units = cfg.units
            var idx = cfg.initialUnitIndex
            var base = cfg.defaultBase
            fun follow(answer: Any?) {
                val s = cfg.unitSource ?: return
                ai.appdna.sdk.onboarding.measurementSourcedUnitIndex(s, answer, units)?.let { idx = it }
            }
            fun display(): Double = units[idx].let { u -> ai.appdna.sdk.onboarding.measurementSnap(ai.appdna.sdk.onboarding.measurementFromBase(base, u), u) }
            fun line(): String {
                val u = units[idx]
                val d = display()
                val parts = u.compound?.let { ai.appdna.sdk.onboarding.measurementCompoundSplit(d, it) }
                val stored = ai.appdna.sdk.onboarding.measurementSnap(base, units[0])
                return "${u.id}:${fmt(d, u.decimals)}${parts?.let { "=${it.first}+${it.second}" } ?: ""}|${fmt(stored, units[0].decimals)}"
            }
            follow(c["answer"])
            val out = mutableListOf(line())
            @Suppress("UNCHECKED_CAST")
            for (st in c["steps"] as List<Map<String, Any?>>) {
                val u = units[idx]
                val d = display()
                val comp = u.compound
                when {
                    st.containsKey("answer") -> follow(st["answer"])
                    st.containsKey("pick") -> base = ai.appdna.sdk.onboarding.measurementToBase((st["pick"] as Number).toDouble(), u)
                    comp != null && st.containsKey("major") -> base = ai.appdna.sdk.onboarding.measurementToBase(
                        ai.appdna.sdk.onboarding.measurementCompoundCompose((st["major"] as Number).toInt(), ai.appdna.sdk.onboarding.measurementCompoundSplit(d, comp).second, comp, u), u)
                    comp != null && st.containsKey("minor") -> base = ai.appdna.sdk.onboarding.measurementToBase(
                        ai.appdna.sdk.onboarding.measurementCompoundCompose(ai.appdna.sdk.onboarding.measurementCompoundSplit(d, comp).first, (st["minor"] as Number).toInt(), comp, u), u)
                }
                out.add(line())
            }
            (if (cfg.showValue) "" else "hidden ") + out.joinToString(" ")
        }
    }

    /** The input_toggle's two-sided labels through the REAL block parse. */
    private fun runToggleSideLabels(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_toggle_side_labels without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val extra = cases.getJSONObject(i).getJSONObject("extra").asMap().filterValues { it != null }.mapValues { it.value!! }
            val block = parseFixtureBlock(mapOf("id" to "t", "type" to "input_toggle", "field_id" to "metric", "field_label" to "Metric", "field_config" to extra))
            ai.appdna.sdk.onboarding.ToggleSideLabels.of(block.field_config)?.let { "${it.offLabel}|${it.inactiveColor}" } ?: "none"
        }
    }

    /** the ruler's tick geometry and unit weight through the REAL block parse and parseMeasurementConfig. */
    private fun runMeasurementRulerTicks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_measurement_ruler_ticks without cases")
        fun n(d: Double): String = if (d == kotlin.math.floor(d)) d.toLong().toString() else d.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val extra = cases.getJSONObject(i).getJSONObject("extra").asMap().filterValues { it != null }.mapValues { it.value!! }
            val block = mapOf<String, Any>("id" to "wp", "type" to "wheel_picker", "field_id" to "w",
                "field_config" to (mapOf("measurement_type" to "weight", "measurement_style" to "ruler", "units" to listOf(mapOf("id" to "kg", "label" to "kg", "min" to 30, "max" to 200, "step" to 0.1, "decimals" to 1, "factor" to 1, "offset" to 0))) + extra))
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val t = (ai.appdna.sdk.onboarding.parseMeasurementConfig(b) ?: error("measurement mode must resolve")).rulerTicks
            "${n(t.width)}|${n(t.height)}|${n(t.majorHeight)}|${t.interval}|${t.spacing?.let { n(it) } ?: "none"}|${t.unitWeight}"
        }
    }

    /** progress_rows through the REAL block parse and [ai.appdna.sdk.onboarding.LoadingRows]. */
    private fun runLoadingProgressRows(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_loading_progress_rows without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val raw = c.getJSONArray("items")
            val items = (0 until raw.length()).map { j -> raw.getJSONObject(j).asMap().filterValues { it != null }.mapValues { it.value!! } }
            val block = mapOf<String, Any>("id" to "ld", "type" to "animated_loading", "loading_variant" to "progress_rows", "loading_items" to items)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val R = ai.appdna.sdk.onboarding.LoadingRows
            val fr = R.fractions(c.getDouble("progress"), R.durations(b.loading_items ?: emptyList()))
            "${ai.appdna.sdk.onboarding.AnimatedLoadingVariant.resolve(b)}|${fr.joinToString(",") { R.percent(it) }}"
        }
    }

    /** `overlay_gradient` on an image block and on a step's image background, through the REAL parse. */
    private fun runOverlayGradient(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_overlay_gradient without cases")
        fun fmt(v: Double): String {
            val r = Math.round(v * 1000) / 1000.0
            return java.math.BigDecimal.valueOf(if (r == 0.0) 0.0 else r).stripTrailingZeros().toPlainString()
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val og = c.optJSONObject("overlay_gradient")?.asMap()
            val surface = c.optString("surface")
            val raw: Any? = if (surface == "loading_bar") {
                val fc = mutableMapOf<String, Any>()
                og?.let { fc["loading_bar_gradient"] = it }
                val block = mapOf<String, Any>("id" to "ld", "type" to "animated_loading", "loading_variant" to "linear", "field_config" to fc)
                val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                    mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
                ) ?: error("a step did not parse")
                step.config?.content_blocks?.firstOrNull()?.field_config?.get("loading_bar_gradient")
            } else if (surface == "background") {
                val bg = mutableMapOf<String, Any>("type" to "image", "image_url" to "https://cdn.example.com/bg.jpg")
                og?.let { bg["overlay_gradient"] = it }
                val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                    mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("background" to bg, "content_blocks" to emptyList<Any>())),
                ) ?: error("a step did not parse")
                step.config?.background?.overlay_gradient
            } else {
                val fc = mutableMapOf<String, Any>()
                og?.let { fc["overlay_gradient"] = it }
                val block = mapOf<String, Any>("id" to "im", "type" to "image", "image_url" to "https://cdn.example.com/a.jpg", "field_config" to fc)
                val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                    mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
                ) ?: error("a step did not parse")
                step.config?.content_blocks?.firstOrNull()?.field_config?.get("overlay_gradient")
            }
            val g = ai.appdna.sdk.core.TextGradient.resolve(raw, defaultAngle = if (surface == "loading_bar") 90.0 else 180.0)
            if (g == null) "-" else "${fmt(g.angle)}|${g.stops.joinToString(",") { "${it.color}@${fmt(it.position)}@${fmt(it.opacity)}" }}"
        }
    }

    /** flows10 — a heading's `style.text_gradient` through the REAL block parse and [ai.appdna.sdk.core.TextGradient]. */
    private fun runTextGradient(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_text_gradient without cases")
        fun fmt(v: Double): String {
            val r = Math.round(v * 1000) / 1000.0
            return java.math.BigDecimal.valueOf(if (r == 0.0) 0.0 else r).stripTrailingZeros().toPlainString()
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val style = mutableMapOf<String, Any>("font_size" to 40)
            c.optJSONObject("text_gradient")?.let { style["text_gradient"] = it.asMap() }
            val block = mapOf<String, Any>("id" to "hd", "type" to "heading", "text" to "Sample", "style" to style)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val g = ai.appdna.sdk.core.TextGradient.resolve(b.style?.text_gradient)
            if (g == null) "-" else {
                val p = ai.appdna.sdk.core.TextGradient.points(g.angle)
                "${fmt(g.angle)}|${g.stops.joinToString(",") { "${it.color}@${fmt(it.position)}" }}|${p.joinToString(",") { fmt(it) }}"
            }
        }
    }

    /** flows10 — a button inside an input_text field, through the REAL block parse and [ai.appdna.sdk.onboarding.InputTrailingButton]. */
    private fun runInputTrailingButton(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_input_trailing_button without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mapOf<String, Any>("id" to "tx", "type" to "input_text",
                "field_config" to c.getJSONObject("field_config").asMap().filterValues { it != null }.mapValues { it.value!! })
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val T = ai.appdna.sdk.onboarding.InputTrailingButton
            val r = T.resolve(b.field_config)
            val enabled = T.enabled(c.getString("value"))
            if (r == null) "-|$enabled" else "${r.text}|${r.action}|${r.bgHex}|${r.textHex}|$enabled"
        }
    }

    /** flows10 — the input_slider headline style through the REAL block parse and [ai.appdna.sdk.onboarding.SliderHeadline]. */
    private fun runSliderHeadline(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_slider_headline without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mapOf<String, Any>("id" to "sl", "type" to "input_slider", "unit" to c.getString("unit"),
                "field_config" to c.getJSONObject("field_config").asMap().filterValues { it != null }.mapValues { it.value!! })
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val H = ai.appdna.sdk.onboarding.SliderHeadline
            val size = H.valueFontSize(b.field_config)
            val sizeText = if (size == Math.floor(size)) size.toInt().toString() else size.toString()
            val stops = H.stopIcons(b.field_config)
            val active = H.activeStop(c.getDouble("value"), c.getDouble("min"), c.getDouble("max"), stops.size)
            val op = H.inactiveOpacity(b.field_config)
            val opText = if (op == Math.floor(op.toDouble()).toFloat()) op.toInt().toString() else op.toString()
            "${H.isHeadline(b.field_config)}|$sizeText|${stops.size}|${stops.joinToString(",") { (if (it.library == "image") "img:" else "") + it.name }}|$active|${H.valueText(c.getDouble("value"), c.getDouble("step"), b.unit)}|$opText"
        }
    }

    /** The headline slider's thumb size and drop shadow through the REAL block parse. */
    private fun runSliderHeadlineThumb(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_slider_headline_thumb without cases")
        fun n(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else d.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mapOf<String, Any>("id" to "sl", "type" to "input_slider",
                "field_config" to c.getJSONObject("field_config").asMap().filterValues { it != null }.mapValues { it.value!! })
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val H = ai.appdna.sdk.onboarding.SliderHeadline
            val size = H.thumbSize(b.field_config)?.let { n(it.toDouble()) } ?: "none"
            val sh = H.thumbShadow(b.field_config)?.let { "${it.color},${n(it.blur)},${n(it.x)},${n(it.y)}" } ?: "none"
            "$size|$sh"
        }
    }

    /** the headline slider's stop glyph box and track inset through the REAL block parse. */
    private fun runSliderHeadlineGeometry(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_slider_headline_geometry without cases")
        fun n(f: Float): String = if (f == Math.floor(f.toDouble()).toFloat()) f.toInt().toString() else f.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mapOf<String, Any>("id" to "sl", "type" to "input_slider",
                "field_config" to c.getJSONObject("field_config").asMap().filterValues { it != null }.mapValues { it.value!! })
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val H = ai.appdna.sdk.onboarding.SliderHeadline
            "${n(H.stopSize(b.field_config))}|${n(H.trackInset(b.field_config))}"
        }
    }

    /** flows10 — the animated_loading big percentage headline's order / size / colour, the message weight and the
     *  headline text, through the REAL block parse and [ai.appdna.sdk.onboarding.LoadingPercent]. */
    private fun runAnimatedLoadingPercent(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_animated_loading_percent without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mutableMapOf<String, Any>("id" to "ld", "type" to "animated_loading", "loading_variant" to "linear",
                "field_config" to c.getJSONObject("field_config").asMap().filterValues { it != null }.mapValues { it.value!! })
            if (c.has("text_color")) block["text_color"] = c.getString("text_color")
            if (c.has("loading_text_position")) block["loading_text_position"] = c.getString("loading_text_position")
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("a step did not parse")
            val b = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val L = ai.appdna.sdk.onboarding.LoadingPercent
            val size = L.fontSize(b.field_config)
            val sizeText = if (size == Math.floor(size)) size.toInt().toString() else size.toString()
            "${L.order(b.field_config, b.loading_text_position).joinToString(",")}|$sizeText|${L.colorHex(b.field_config, b.text_color) ?: "-"}|${L.messageWeight(b.field_config)}|${L.text(c.getDouble("progress"))}"
        }
    }

    /** An animated_image strip's direction, speed, tile length and loop offset, through the REAL block parse. */
    private fun runAnimatedImage(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_animated_image without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf(
                        "content_blocks" to listOf(
                            mapOf("id" to "anim", "type" to "animated_image", "field_config" to jsonToMap(c.getJSONObject("field_config"))),
                        ),
                    ),
                ),
            ) ?: error("a step did not parse")
            val cfg = (step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")).field_config
            val m = ai.appdna.sdk.onboarding.AnimatedImageMarquee
            val d = m.direction(cfg?.get("scroll_direction"))
            val s = m.speed(cfg?.get("scroll_speed"))
            val natural = c.getJSONArray("natural_size")
            val box = c.getJSONArray("block_size")
            val tile = m.tileLength(d, natural.getDouble(0), natural.getDouble(1), box.getDouble(0), box.getDouble(1))
            listOf(d, s, Math.round(tile * 1000).toDouble() / 1000, m.offset(d, s, tile, c.getDouble("elapsed_seconds")))
        }
    }

    /** JSON as the Firestore decoder hands it over: arrays are Lists and objects Maps, all the way down (`jsonToMap` keeps arrays as JSONArray). */
    private fun plainJson(x: Any?): Any? = when (x) {
        is org.json.JSONArray -> (0 until x.length()).map { plainJson(x.get(it)) }
        is JSONObject -> x.keys().asSequence().filter { x.get(it) != JSONObject.NULL }.associateWith { plainJson(x.get(it)) }
        JSONObject.NULL -> null
        else -> x
    }

    /** a chart block's type, readable points, highlight and scale, through the REAL block parse and ChartModel. */
    private fun runChart(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_chart without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf(
                        "content_blocks" to listOf(
                            mapOf("id" to "chart", "type" to "chart", "field_config" to plainJson(c.getJSONObject("field_config"))),
                        ),
                    ),
                ),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            check(block.type == "chart") { "the block type parses as chart" }
            val m = ai.appdna.sdk.core.ChartModel.from(block.field_config, block.height)
            if (m == null) listOf("none", 0, -1, emptyList<Double>()) else listOf(m.type, m.fractions.size, m.highlightIndex, m.fractions) + listOfNotNull(m.compareFractions)
        }
    }

    private fun runChartLineCurve(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_chart_line_curve without cases")
        fun fmt(v: Float): String {
            val r = Math.round(v * 10) / 10.0
            return if (r == kotlin.math.floor(r)) r.toLong().toString() else r.toString()
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).getJSONArray("points")
            val pts = (0 until raw.length()).map { k -> raw.getJSONArray(k).let { androidx.compose.ui.geometry.Offset(it.getDouble(0).toFloat(), it.getDouble(1).toFloat()) } }
            ai.appdna.sdk.core.ChartCurve.segments(pts).map { s -> listOf(s.c1.x, s.c1.y, s.c2.x, s.c2.y).joinToString(",") { fmt(it) } }
        }
    }

    /** the chart's optional styling keys and per-point extras, through the REAL block parse and ChartModel. */
    private fun runChartExtras(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_chart_extras without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf(
                        "content_blocks" to listOf(
                            mapOf("id" to "chart", "type" to "chart", "field_config" to plainJson(c.getJSONObject("field_config"))),
                        ),
                    ),
                ),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            val m = ai.appdna.sdk.core.ChartModel.from(block.field_config, block.height) ?: error("a case did not resolve to a chart")
            listOf(m.barWidth, m.labelPosition, m.showPoints, m.showEndpoints, m.showGrid, m.highlightIcon, m.barTrackColor,
                m.compareColor, m.seriesLabel, m.compareLabel, m.pointColors, m.valueLabels, m.valueLabelColors,
                m.compareFill, m.compareFillOpacity, m.compareLabelOffsetX, m.compareLabelOffsetY, m.seriesBadgeText, m.seriesBadgeImageUrl,
                m.seriesBadgeTextColor)
        }
    }

    /** A chart's `grid_top_value` through the REAL block parse and ChartModel. */
    private fun runChartGridTop(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_chart_grid_top without cases")
        fun n(d: Double): String = if (d == kotlin.math.floor(d)) d.toLong().toString() else d.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "fixture_step", "type" to "custom", "config" to mapOf("content_blocks" to listOf(
                    mapOf("id" to "chart", "type" to "chart", "field_config" to plainJson(c.getJSONObject("field_config"))),
                ))),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            n((ai.appdna.sdk.core.ChartModel.from(block.field_config, block.height) ?: error("a case did not resolve to a chart")).gridTop)
        }
    }

    /**
     * the before/after pair, through the REAL paywall parse (a `chart` section) and StackedPairModel; the same config
     * as an onboarding chart block must resolve to the same pair.
     */
    private fun runChartStackedPair(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_chart_stacked_pair without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val fc = plainJson(c.getJSONObject("field_config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "chart", "id" to "s", "config" to fc)),
            )))["p"] ?: error("the paywall did not parse")
            val section = pw.sections.firstOrNull { it.type == "chart" } ?: error("the chart section did not parse")
            val m = ai.appdna.sdk.core.StackedPairModel.from(section.config)
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf("content_blocks" to listOf(mapOf("id" to "chart", "type" to "chart", "field_config" to fc))),
                ),
            ) ?: error("a step did not parse")
            val block = step.config?.content_blocks?.firstOrNull() ?: error("the block did not parse")
            check(ai.appdna.sdk.core.StackedPairModel.from(block.field_config, block.height) == m) { "a chart block resolves to the same pair as the section" }
            if (m == null) listOf(0) else listOf(
                2,
                m.panels.map { it.title }, m.panels.map { it.label }, m.panels.map { it.valueText },
                m.panels.map { p -> p.days.map { it.label } },
                m.panels.map { p -> p.days.map { d -> d.segments.map { it.fraction } } },
                m.panels.map { p -> p.days.map { d -> d.segments.map { it.color } } },
                m.panels.map { it.averageFraction },
                m.titleColor, m.valueColor, m.labelColor, m.panelColor, m.averageColor, m.barWidth,
                m.showGrid, m.showLabels, m.animate, m.height, m.accessibilityLabel,
                m.panelsJoined, m.dividerColor, m.titleWeights, m.valueWeight, m.averageStyle,
            )
        }
    }

    /** a features section's columns and gap, through the REAL paywall parse and the renderer's resolver. */
    private fun runFeaturesLayout(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_features_layout without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(cases.getJSONObject(i).getJSONObject("config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "features", "id" to "f", "config" to cfg)),
            )))["p"] ?: error("the paywall did not parse")
            val section = pw.sections.firstOrNull { it.type == "features" } ?: error("the features section did not parse")
            val (columns, gap) = ai.appdna.sdk.paywalls.PaywallPurchaseElements.featureLayout(section.data)
            listOf(columns, gap.toDouble())
        }
    }

    /** a features section's row layout, through the REAL paywall parse and the renderer's resolver. */
    private fun runFeaturesListLayout(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_features_list_layout without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(cases.getJSONObject(i).getJSONObject("config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "features", "id" to "f", "config" to cfg)),
            )))["p"] ?: error("the paywall did not parse")
            val section = pw.sections.firstOrNull { it.type == "features" } ?: error("the features section did not parse")
            ai.appdna.sdk.paywalls.PaywallPurchaseElements.featuresListLayout(section.data)
        }
    }

    /** how far a hero reaches up under the status bar, through the REAL paywall parse and the resolver. */
    private fun runImageTopBleed(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_image_top_bleed without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(c.getJSONObject("config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "image", "id" to "i", "config" to cfg)),
            )))["p"] ?: error("the paywall did not parse")
            val d = pw.sections.firstOrNull { it.type == "image" }?.data
            ai.appdna.sdk.paywalls.PaywallImageTopBleed.resolve(d?.image_look?.bleed_top, c.getBoolean("first"), c.getDouble("layout_padding"), c.getDouble("status_inset"))
        }
    }

    /** a features row's text style, through the REAL paywall parse and the resolver. */
    private fun runFeatureRowStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_feature_row_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(c.getJSONObject("config")) as Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val style = plainJson(c.getJSONObject("style")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "features", "id" to "f", "config" to cfg, "style" to style)),
            )))["p"] ?: error("the paywall did not parse")
            ai.appdna.sdk.paywalls.PaywallFeatureRow.textStyle(pw.sections.first())?.let { listOf(it.font_size, it.color, it.font_weight) }
        }
    }

    /** a header's tier badge, through the REAL paywall parse and the renderer's resolver. */
    private fun runHeaderBadge(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_header_badge without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(cases.getJSONObject(i).getJSONObject("config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "header", "id" to "h", "config" to cfg)),
            )))["p"] ?: error("the paywall did not parse")
            val b = ai.appdna.sdk.paywalls.PaywallHeaderBadge.resolve(pw.sections.firstOrNull { it.type == "header" }?.data)
            if (b == null) "none"
            else listOf(b.text, b.position, b.fontSize, b.italic, b.textColor, b.fill.kind, b.fill.colors, b.gap, b.padV, b.padH)
        }
    }

    /** an image section's phone frame, through the REAL paywall parse and the renderer's resolver. */
    private fun runImagePhoneFrame(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_image_phone_frame without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val cfg = plainJson(c.getJSONObject("config")) as Map<String, Any?>
            val pw = PaywallConfigParser.parsePaywalls(mapOf("p" to mapOf(
                "id" to "p", "name" to "P", "layout" to mapOf("type" to "stack"),
                "sections" to listOf(mapOf("type" to "image", "id" to "i", "config" to cfg)),
            )))["p"] ?: error("the paywall did not parse")
            val d = pw.sections.firstOrNull { it.type == "image" }?.data
            val f = ai.appdna.sdk.paywalls.PaywallPhoneFrame.resolve(d?.image_look?.image_frame, d?.image_look?.image_frame_width, d?.image_look?.image_frame_color, c.getDouble("column_width"))
            if (f == null) "none" else listOf(f.width, f.bezel, f.outerRadius, f.screenRadius, f.pillWidth, f.pillHeight, f.color)
        }
    }

    /** Whether a pick advances the step, through the REAL block parse and the real policy. */
    private fun runSelectAdvanceOnPick(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_select_advance_on_pick without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val strings = { key: String -> v.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } } }
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf(
                    "id" to "fixture_step", "type" to "custom",
                    "config" to mapOf("content_blocks" to listOf(jsonToMap(v.getJSONObject("block")))),
                ),
            ) ?: error("a step did not parse")
            val block = step.config.content_blocks!!.single()
            ai.appdna.sdk.onboarding.SelectAdvanceOnPick.shouldAdvance(block, strings("before"), strings("after"), v.getBoolean("opens_sheet"))
        }
    }

    /**
     * Whether a pinned bottom zone is too tall to stay pinned, through the REAL
     * `PaywallBottomZone.overflows`. Values are `[pinnedPx, viewportPx]`.
     */
    private fun runBottomZoneOverflows(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("bottom_zone_overflows without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONArray("value")
            ai.appdna.sdk.paywalls.PaywallBottomZone.overflows(v.getDouble(0), v.getDouble(1))
        }
    }

    /** A list marker's colour and strength, through the REAL `ListMarkerInk.resolve`. */
    private fun runListMarkerInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_list_marker_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            fun opt(k: String): String? = if (c.isNull(k)) null else c.getString(k)
            val m = ai.appdna.sdk.onboarding.ListMarkerInk.resolve(opt("style"), opt("text_color"), opt("check_color"))
            mapOf("color" to (m.color ?: JSONObject.NULL), "alpha" to m.alpha)
        }
    }

    /** An unstyled testimonial card's fill and stroke, through the REAL `PaywallTextDefaults.testimonialCard`. */
    private fun runTestimonialCard(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_testimonial_card without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val t = ai.appdna.sdk.paywalls.PaywallTextDefaults.testimonialCard(if (c.isNull("value")) null else c.getString("value"))
            mapOf("fill" to t.fill, "fill_alpha" to t.fillAlpha, "border" to t.border, "border_alpha" to t.borderAlpha)
        }
    }

    /** How a plan row splits its price, through the REAL `PlanPriceLines.split`. */
    private fun runSplitPlanPrice(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("split_plan_price without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val l = ai.appdna.sdk.paywalls.PlanPriceLines.split(if (c.isNull("value")) null else c.getString("value"))
            mapOf("primary" to l.primary, "secondary" to (l.secondary ?: JSONObject.NULL))
        }
    }

    /** The trial / savings line colours, through the REAL `PlanOfferColours.resolve`. */
    private fun runPlanOfferColours(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_offer_colours without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            fun opt(k: String): String? = if (c.isNull(k)) null else c.getString(k)
            val r = ai.appdna.sdk.paywalls.PlanOfferColours.resolve(opt("trial_text_color"), opt("savings_text_color"), opt("accent") ?: "", opt("tile"), opt("page"))
            mapOf("trial" to r.trial, "savings" to r.savings)
        }
    }

    /** A plan card's selected / unselected fills, through the REAL `PlanCardTile.fills` the plans section draws. */
    private fun runPlanCardTile(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_card_tile without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            fun opt(k: String): String? = if (!c.has(k) || c.isNull(k)) null else c.getString(k)
            val r = ai.appdna.sdk.paywalls.PlanCardTile.fills(opt("selected_bg_color"), opt("unselected_bg_color"), opt("accent"), opt("page"))
            mapOf("selected" to r.selected, "unselected" to r.unselected)
        }
    }

    /** The unstyled secondary ink by tone, through the REAL `UnstyledSecondaryInk.resolve`. */
    private fun runUnstyledSecondaryInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_unstyled_secondary_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val r = ai.appdna.sdk.onboarding.UnstyledSecondaryInk.resolve(cases.getJSONObject(i).optBoolean("on_dark", false))
            mapOf("color" to r.hex, "alpha" to r.alpha)
        }
    }

    /** What an icon-grid item's icon is, through the REAL `IconGridIcon.kind`. */
    /** Whether a legal markdown link is the restore action, through the REAL `PaywallRestoreLink.isRestore`. */
    private fun runPaywallRestoreLink(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_restore_link without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.paywalls.PaywallRestoreLink.isRestore(if (c.isNull("value")) null else c.getString("value"))
        }
    }

    private fun runIconGridIcon(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_icon_grid_icon without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.core.IconGridIcon.kind(if (c.isNull("value")) null else c.getString("value")) ?: JSONObject.NULL
        }
    }

    /** Whether the overflow scroll cue is drawn, through the REAL `PaywallScrollCue.visible`. */
    private fun runPaywallScrollCue(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("scroll_cue_visible without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            ai.appdna.sdk.paywalls.PaywallScrollCue.visible(cases.getJSONObject(i).getDouble("value"))
        }
    }

    /**
     * Which sections the pinned zone keeps at each degrade level, and how a level rises, through the
     * REAL `PaywallBottomZone.pinnedIndices` and `nextLevel`.
     */
    private fun runBottomZoneDegrade(action: JSONObject, spy: Spy) {
        val pinned = action.optJSONArray("pinned") ?: unsupported("bottom_zone_degrade without pinned")
        val levels = action.optJSONArray("levels") ?: unsupported("bottom_zone_degrade without levels")
        spy.state["pinned"] = (0 until pinned.length()).map { i ->
            val o = pinned.getJSONObject(i)
            val t = o.getJSONArray("types")
            val z = o.getJSONArray("zones")
            ai.appdna.sdk.paywalls.PaywallBottomZone.pinnedIndices(
                (0 until t.length()).map { t.getString(it) },
                (0 until z.length()).map { if (z.isNull(it)) null else z.getString(it) },
                o.getInt("level"),
            )
        }
        spy.state["levels"] = (0 until levels.length()).map { i ->
            val o = levels.getJSONObject(i)
            val v = o.getJSONArray("value")
            ai.appdna.sdk.paywalls.PaywallBottomZone.nextLevel(o.getInt("level"), v.getDouble(0), v.getDouble(1))
        }
    }

    /**
     * The flat colour a painted paywall page is read as and the default ink on it, through the REAL parser and
     * `PaywallConfig.pageBackgroundHex()` (which reads a gradient through `PaywallPageInk`) and `readableHex`.
     */
    private fun runPaywallPageInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_page_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            // asMap, not jsonToMap: the stops and colours are arrays, which jsonToMap leaves as JSONArray (the parser reads Lists).
            val bg: Map<String, Any> = cases.getJSONObject(i).getJSONObject("background").asMap().mapValues { it.value!! }
            val doc = mapOf<String, Any>("id" to "fx", "layout" to mapOf("type" to "stack", "background" to bg, "sections" to emptyList<Any>()))
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fx", doc) ?: error("did not parse")
            val page = config.pageBackgroundHex()
            "${page ?: "-"}|${ai.appdna.sdk.paywalls.PaywallTextDefaults.readableHex(page)}"
        }
    }

    /**
     * The colour a paywall gives text nobody authored, through the REAL
     * `PaywallTextDefaults.readableHex`.
     */
    private fun runDefaultTextColour(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_default_text_colour without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).opt("value")
            val bg = if (v == null || v == JSONObject.NULL) null else v as String
            ai.appdna.sdk.paywalls.PaywallTextDefaults.readableHex(bg)
        }
    }

    /**
     * The header's reserved footprint, through the REAL `PaywallHeaderInset.resolve`.
     *
     * A `null` case means no `dismiss` object at all, which is the common authored shape and the
     * one that must still reserve: absent means dismissable.
     */
    /** the page gradient's ends, through the REAL `pageGradientFractions`. */
    private fun runPageGradient(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_page_gradient without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            ai.appdna.sdk.paywalls.pageGradientFractions(cases.getJSONObject(i).optDouble("angle", 180.0))
                .map { Math.round(it * 1000.0) / 1000.0 + 0.0 }
        }
    }

    /** the plan card badge placement and the image bleed, through the real paywall parser and resolvers. */
    private fun runPaywallRebuildLooks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_rebuild_looks without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            if (v.has("image")) {
                val doc = mapOf<String, Any>(
                    "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("type" to "image", "config" to jsonToMap(v.getJSONObject("image"))))),
                )
                val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fx", doc) ?: error("did not parse")
                val d = config.sections.first().data
                val r = ai.appdna.sdk.paywalls.PaywallImageBleed.resolve(d?.image_look?.bleed, d?.image_look?.fade_bottom, d?.corner_radius?.toDouble(), v.optDouble("layout_padding", 20.0))
                fun n(x: Double) = if (x == Math.rint(x)) x.toInt().toString() else x.toString()
                "image:${n(r.outdent)}|${n(r.cornerRadius)}|${r.fade}"
            } else {
                val raw = if (v.isNull("badge_position")) null else v.optString("badge_position")
                "badge:${ai.appdna.sdk.paywalls.PaywallPlanBadge.cardPosition(raw)}"
            }
        }
    }

    /** `text_decoration` through the REAL onboarding text style parser and the REAL resolver. */
    private fun runTextDecoration(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_text_decoration without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val raw = cases.getJSONObject(i).opt("value").takeIf { it != JSONObject.NULL }
            val style = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseTextStyleConfig(mapOf<String, Any>("font_size" to 20) + (raw?.let { mapOf("text_decoration" to it) } ?: emptyMap()))
            val d = ai.appdna.sdk.core.StyleEngine.textDecoration(style.text_decoration)
            listOfNotNull(
                "underline".takeIf { d?.contains(androidx.compose.ui.text.style.TextDecoration.Underline) == true },
                "strike".takeIf { d?.contains(androidx.compose.ui.text.style.TextDecoration.LineThrough) == true },
            ).joinToString("+").ifEmpty { "-" }
        }
    }

    /** The plan cards' border widths through the REAL parser and the REAL resolver. */
    private fun runPlanBorderWidth(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_plan_border_width without cases")
        fun fmt(v: Float): String = if (v == kotlin.math.floor(v)) v.toInt().toString() else v.toString()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val value = jsonToMap(cases.getJSONObject(i).getJSONObject("value"))
            val data = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", mapOf("sections" to
                listOf(mapOf("id" to "p", "type" to "plans", "data" to value))))!!.sections.first().data
            "${fmt(ai.appdna.sdk.paywalls.PlanBorderWidth.width(data, true))}/${fmt(ai.appdna.sdk.paywalls.PlanBorderWidth.width(data, false))}"
        }
    }

    /** The close control's place and box through the REAL parser and resolver, as `dismiss` and as `dismiss.back`. */
    private fun runCloseGeometry(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_close_geometry without cases")
        fun fmt(v: Double): String = if (v == kotlin.math.floor(v)) v.toLong().toString() else v.toString()
        fun text(g: ai.appdna.sdk.paywalls.PaywallCloseGeometry) = "${fmt(g.top)}/${fmt(g.side)}/${fmt(g.box)}${if (g.authored) "|set" else ""}"
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).opt("value") as? JSONObject
            if (v == null) text(ai.appdna.sdk.paywalls.PaywallCloseGeometry.of(null as ai.appdna.sdk.paywalls.PaywallDismiss?)) else {
                val value = jsonToMap(v)
                val dismiss = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", mapOf("dismiss" to value + mapOf("back" to value)))!!.dismiss
                val own = text(ai.appdna.sdk.paywalls.PaywallCloseGeometry.of(dismiss))
                assertEquals("Back reads the same keys", own, text(ai.appdna.sdk.paywalls.PaywallCloseGeometry.of(dismiss!!.back!!)))
                own
            }
        }
    }

    /** whether the body reserves room for the close control, through the real dismiss model and rule. */
    private fun runCloseFirstSection(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_close_first_section without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val o = v.opt("dismiss").takeIf { it is JSONObject } as JSONObject?
            val dismiss = o?.let {
                ai.appdna.sdk.paywalls.PaywallDismiss(
                    type = if (it.has("type")) it.getString("type") else "x_button",
                    style = if (it.has("style")) it.getString("style") else null,
                    allowed = if (it.has("allowed")) it.getBoolean("allowed") else true,
                    delay_seconds = if (it.has("delay_seconds")) it.getInt("delay_seconds") else null,
                    size = if (it.has("size")) it.getDouble("size").toFloat() else null,
                )
            }
            val first = if (v.isNull("first")) null else v.optString("first")
            ai.appdna.sdk.paywalls.PaywallHeaderInset.reservesTopForFirstSection(dismiss, first)
        }
    }

    /**
     * A spacer's `spacer_height ?: height ?: 24` and a testimonial's element text style ?: content-tab
     * style, through the REAL paywall parse (`PaywallConfigParser.parseSinglePaywall`) and the REAL resolvers.
     */
    private fun runPaywallSectionKeyFallbacks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_section_key_fallbacks without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val read = c.getString("read")
            val section = mutableMapOf<String, Any>(
                "id" to "s$i", "type" to (if (read == "spacer_height") "spacer" else "testimonial"),
                "data" to jsonToMap(c.optJSONObject("data") ?: JSONObject()),
            )
            val elementKey = if (read == "author_font_size") "author_name" else "quote"
            c.optJSONObject("element_text_style")?.let { es ->
                section["style"] = mapOf("elements" to mapOf(elementKey to mapOf("text_style" to jsonToMap(es))))
            }
            val pw = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_key_fallbacks",
                mapOf(
                    "id" to "pw_key_fallbacks", "name" to "Key fallbacks",
                    "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                    "sections" to listOf(section),
                    "cta" to mapOf("text" to "Continue"),
                ),
            ) ?: unsupported("paywall did not parse")
            val s = pw.sections.first()
            when (read) {
                "spacer_height" -> ai.appdna.sdk.paywalls.PaywallSpacerHeight.resolve(s.data).toDouble()
                "quote_font_size" -> ai.appdna.sdk.paywalls.PaywallTestimonialStyle.quote(s.style?.elements?.get("quote")?.text_style, s.data)?.font_size?.toDouble()
                "author_font_size" -> ai.appdna.sdk.paywalls.PaywallTestimonialStyle.author(s.style?.elements?.get("author_name")?.text_style, s.data)?.font_size?.toDouble()
                else -> unsupported("unknown read $read")
            }
        }
    }

    /**
     * The CTA button's element style (`elements.button`, else `elements.button_text`), through the REAL paywall
     * parser and the REAL accessor the CTA renderer reads (`SectionStyleConfig.ctaButton`).
     */
    private fun runPaywallCtaButtonElement(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_cta_button_element without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val section = mapOf(
                "id" to "s$i", "type" to c.optString("section_type", "cta"),
                "data" to emptyMap<String, Any>(),
                "style" to mapOf("elements" to jsonToMap(c.optJSONObject("elements") ?: JSONObject())),
            )
            val pw = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_cta_button",
                mapOf(
                    "id" to "pw_cta_button", "name" to "CTA button",
                    "background" to mapOf("type" to "color", "value" to "#FFFFFF"),
                    "sections" to listOf(section),
                    "cta" to mapOf("text" to "Continue"),
                ),
            ) ?: unsupported("paywall did not parse")
            val el = pw.sections.first().style?.ctaButton ?: return@map null
            listOf(el.text_style?.color, el.text_style?.font_size, el.elementContainer?.border?.width)
        }
    }

    private fun runHeaderCloseInset(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_header_inset without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).opt("value")
            val first = cases.getJSONObject(i).optBoolean("first_section", true)
            if (v == null || v == JSONObject.NULL) {
                ai.appdna.sdk.paywalls.PaywallHeaderInset.resolve(null, isFirstSection = first)
            } else {
                val o = v as JSONObject
                val dismiss = ai.appdna.sdk.paywalls.PaywallDismiss(
                    type = if (o.has("type")) o.getString("type") else "x_button",
                    style = if (o.has("style")) o.getString("style") else null,
                    allowed = if (o.has("allowed")) o.getBoolean("allowed") else true,
                    delay_seconds = if (o.has("delay_seconds")) o.getInt("delay_seconds") else null,
                    size = if (o.has("size")) o.getDouble("size").toFloat() else null,
                    inset_top = if (o.has("inset_top")) o.getDouble("inset_top").toFloat() else null,
                    inset_side = if (o.has("inset_side")) o.getDouble("inset_side").toFloat() else null,
                    tile_size = if (o.has("tile_size")) o.getDouble("tile_size").toFloat() else null,
                )
                ai.appdna.sdk.paywalls.PaywallHeaderInset.resolve(dismiss, isFirstSection = first)
            }
        }
    }

    /**
     * The four values a shadow draws with, through the REAL `StyleEngine.resolveShadow`.
     *
     * `[colorArgbHex, radiusDp, dxDp, dyDp]`, or null when the shadow does not draw at all —
     * which is the case Android used to get wrong in the other direction, drawing a shadow for a
     * colour authored at zero alpha.
     */
    private fun runResolveShadow(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_shadow without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).getJSONObject("value")
            val cfg = ai.appdna.sdk.core.ShadowStyleConfig(
                x = if (v.has("x")) v.getDouble("x") else null,
                y = if (v.has("y")) v.getDouble("y") else null,
                blur = if (v.has("blur")) v.getDouble("blur") else null,
                spread = if (v.has("spread")) v.getDouble("spread") else null,
                color = if (v.has("color")) v.getString("color") else null,
            )
            StyleEngine.resolveShadow(cfg)?.let { r ->
                listOf(String.format("#%08X", r.colorArgb), r.radiusDp, r.dxDp, r.dyDp)
            }
        }
    }

    private fun runUnfoldBlockquotes(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("unfold_blockquotes without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            ai.appdna.sdk.onboarding.normaliseMarkdown(cases.getJSONObject(i).optString("value", ""))
        }
    }

    private fun runParseColour(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("parse_colour without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val value = cases.getJSONObject(i).optString("value", "")
            val c = StyleEngine.parseColor(value)
            listOf(
                (c.red * 255f).roundToInt(),
                (c.green * 255f).roundToInt(),
                (c.blue * 255f).roundToInt(),
                (c.alpha * 255f).roundToInt(),
            )
        }
    }

    /**
     * An in-app message CTA, through the REAL `MessageConfigParser.parseSingleMessage` (the parser the config and
     * pending-message paths run) and `CTAAction.linkToOpen`, the link both tap handlers open. A whole message is
     * parsed, not a bare action, so a CTA the parser cannot read shows up as the message failing.
     */
    private fun runDecodeMessageCta(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_message_cta without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val content = mutableMapOf<String, Any>("title" to "t", "cta_text" to "Open")
            if (c.has("cta_action") && !c.isNull("cta_action")) {
                content["cta_action"] = when (val raw = c.get("cta_action")) {
                    is JSONObject -> raw.asMap().filterValues { it != null }
                    else -> raw
                }
            }
            val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                mapOf("name" to name, "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
            ) ?: throw AssertionError("[decode_message_cta] case $name: the message did not parse")
            msg.content.cta_action?.let { cta ->
                mapOf("type" to cta.type, "url" to cta.url, "opens" to cta.linkToOpen)
            }
        }
    }

    /**
     * Which hero an in-app message draws: the REAL `MessageConfigParser.parseSingleMessage`, then
     * `MessageContent.resolved(isDark)` (what InAppMessageRenderer draws from) → `image_url`.
     */
    private fun runDecodeMessageHero(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_message_hero without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val content = (c.optJSONObject("content") ?: unsupported("decode_message_hero case without content"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                mapOf("name" to name, "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
            ) ?: throw AssertionError("[decode_message_hero] case $name: the message did not parse")
            mapOf(
                "light" to msg.content.resolved(isDark = false).image_url,
                "dark" to msg.content.resolved(isDark = true).image_url,
            )
        }
    }

    /**
     * the light/dark pairs a message and a survey draw: the REAL
     * `MessageConfigParser.parseSingleMessage` → `MessageContent.resolved(isDark)`, and the REAL
     * `SurveyAppearance.fromMap` → `resolveTheme(isDark)` (what SurveyActivity draws from).
     */
    private fun runResolveDarkPairs(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_dark_pairs without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            when (c.optString("surface")) {
                "in_app_message" -> {
                    @Suppress("UNCHECKED_CAST")
                    val content = (c.optJSONObject("content") ?: unsupported("resolve_dark_pairs case without content"))
                        .asMap().filterValues { it != null } as Map<String, Any>
                    val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                        mapOf("name" to name, "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
                    ) ?: throw AssertionError("[resolve_dark_pairs] case $name: the message did not parse")
                    // `read`: "<block id>.<path>" of the blocks the resolved content draws.
                    val reads = c.optJSONArray("read")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                    fun blockRead(m: ai.appdna.sdk.messages.MessageContent, key: String): Any? {
                        val parts = key.split(".")
                        val b = m.content_blocks.firstOrNull { it.id == parts[0] } ?: return null
                        return when (val path = parts.drop(1).joinToString(".")) {
                            "style.color" -> b.style?.color
                            "block_style.background_color" -> b.block_style?.background_color
                            "bg_color" -> b.bg_color
                            "text_color" -> b.text_color
                            else -> if (parts.size == 3 && parts[1] == "field_config") b.field_config?.get(parts[2]) as? String
                                else throw AssertionError("[resolve_dark_pairs] case $name: the driver cannot read $path")
                        }
                    }
                    fun colours(m: ai.appdna.sdk.messages.MessageContent): Map<String, Any?> = mapOf(
                        "background_color" to m.background_color, "text_color" to m.text_color,
                        "button_color" to m.button_color, "button_text_color" to m.button_text_color,
                    ) + reads.associate { "blocks.$it" to blockRead(m, it) }
                    mapOf("light" to colours(msg.content.resolved(isDark = false)), "dark" to colours(msg.content.resolved(isDark = true)))
                }
                "survey" -> {
                    @Suppress("UNCHECKED_CAST")
                    val appearance = (c.optJSONObject("appearance") ?: unsupported("resolve_dark_pairs case without appearance"))
                        .asMap().filterValues { it != null } as Map<String, Any>
                    val a = ai.appdna.sdk.feedback.SurveyAppearance.fromMap(appearance)
                    fun colours(t: ai.appdna.sdk.feedback.SurveyTheme?) = mapOf(
                        "background_color" to t?.backgroundColor, "text_color" to t?.textColor, "accent_color" to t?.accentColor,
                        "button_color" to t?.buttonColor, "button_text_color" to t?.buttonTextColor,
                        "option_stroke_color" to t?.optionStrokeColor, "option_selected_color" to t?.optionSelectedColor,
                        "progress_track_color" to t?.progressTrackColor, "progress_fill_color" to t?.progressFillColor,
                    )
                    mapOf("light" to colours(a.resolveTheme(isDark = false)), "dark" to colours(a.resolveTheme(isDark = true)))
                }
                else -> unsupported("resolve_dark_pairs case $name: unknown surface")
            }
        }
    }

    /** The animated_loading variant, through the REAL step parser and the REAL `AnimatedLoadingVariant`. */
    /** An unregistered custom_view's fallback, through the REAL step parser and the REAL `CustomViewFallback`. */
    private fun runCustomViewFallback(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_custom_view_fallback without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_custom_view_fallback case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_custom_view_fallback] the block did not parse")
            ai.appdna.sdk.onboarding.CustomViewFallback.resolve(
                block.view_key, c.optBoolean("registered"), block.placeholder_image_url, block.placeholder_text, c.optBoolean("debug"),
            )
        }
    }

    /** An unstyled warning_banner's ink, through the REAL step parser and the REAL `WarningBannerInk`. */
    private fun runWarningBannerInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_warning_banner_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_warning_banner_ink case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_warning_banner_ink] the block did not parse")
            val backdrop = if (c.isNull("backdrop")) null else c.optString("backdrop")
            ai.appdna.sdk.onboarding.WarningBannerInk.resolve(
                block.text_color, block.bg_color,
                ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(backdrop), c.optBoolean("dark_appearance"),
            )
        }
    }

    /**
     * A paywall section container's uniform clip radius under the document's `render_revision`, through the REAL
     * `PaywallConfigParser.parseSinglePaywall` (what RemoteConfigManager parses with, `PaywallRenderRevision` applied
     * inside it), the dark variant where asked, and `ElementStyleConfig.uniformCornerRadius` (what `applyContainerStyle` clips to).
     */
    @Suppress("UNCHECKED_CAST")
    private fun runPaywallContainerRadius(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_container_radius without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name")
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("p", c.getJSONObject("doc").asMap().filterValues { it != null } as Map<String, Any>)
                ?: throw AssertionError("[resolve_paywall_container_radius] $name: the paywall did not parse")
            val drawn = if (c.optBoolean("dark")) config.darkVariant
                ?: throw AssertionError("[resolve_paywall_container_radius] $name: no dark variant was parsed") else config
            val style = drawn.sections.firstOrNull()?.style
                ?: throw AssertionError("[resolve_paywall_container_radius] $name: the first section has no style")
            val container = if (c.optString("target") == "element") style.elements?.get(c.optString("element"))?.elementContainer
            else style.container
            (container ?: throw AssertionError("[resolve_paywall_container_radius] $name: no container parsed")).uniformCornerRadius
        }
    }

    /** An image block's look before its picture arrives, through the REAL `ImageLoadingLook` NetworkImage draws from. */
    private fun runImageLoadingLook(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_image_loading_look without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.core.ImageLoadingLook.resolve(
                c.optString("phase").ifEmpty { unsupported("resolve_image_loading_look case without phase") },
                c.optBoolean("reduce_motion", false),
            )
        }
        spy.state["tokens"] = ai.appdna.sdk.core.ImageLoadingLook.tokens()
    }

    /** A button label's colour with the variant default counted, through the REAL step parser and `ButtonLabelColour.label`. */
    private fun runButtonLabelInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_button_label_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_button_label_ink case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_button_label_ink] the block did not parse")
            ai.appdna.sdk.onboarding.ButtonLabelColour.label(
                block.text_color, block.style?.color, block.variant ?: "primary", block.bg_color ?: "#6366F1",
            )
        }
    }

    /** A button label's weight through the REAL step parser and `ButtonLabelTypography` (what ButtonBlock draws). */
    private fun runButtonLabelWeight(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_button_label_weight without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_button_label_weight case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_button_label_weight] the block did not parse")
            ai.appdna.sdk.onboarding.ButtonLabelTypography.style(block.style).fontWeight?.weight
                ?: throw AssertionError("[resolve_button_label_weight] no weight")
        }
    }

    /** The step's side inset for a column width, through the REAL `BlockFullBleed.stepHorizontalInset`. */
    private fun runStepHorizontalInset(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_step_horizontal_inset without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val w = cases.getJSONObject(i).optDouble("width", Double.NaN)
            if (w.isNaN()) unsupported("resolve_step_horizontal_inset case without width")
            // Two decimals, as the fixture states them (31.44 is 393 * 0.08 up to float noise).
            Math.round(ai.appdna.sdk.onboarding.BlockFullBleed.stepHorizontalInset(w) * 100.0) / 100.0
        }
    }

    /** A form field label's weight through the REAL step parser and `FormFieldLabelWeight` (what the label draws). */
    private fun runFormFieldLabelWeight(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_form_field_label_weight without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_form_field_label_weight case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_form_field_label_weight] the block did not parse")
            ai.appdna.sdk.onboarding.FormFieldLabelWeight.resolve(block.field_style?.label_font_weight).weight
        }
    }

    /** Each child of a row, through the REAL step parser and `RowChildWidth` (what RowBlock draws from). */
    private fun runRowChildWidth(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_row_child_width without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_row_child_width case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val row = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_row_child_width] the row did not parse")
            (row.children ?: row.stack_children ?: emptyList()).map { ch ->
                ai.appdna.sdk.onboarding.RowChildWidth.resolve(ch.type, ch.element_width, row.row_child_fill ?: true, row.block_style?.padding_left)
            }
        }
    }

    /** A row's own fill, through the REAL step parser and `RowFill`: "<hex>@<opacity>" per case, null for none. */
    private fun runRowFill(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_row_fill without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_row_fill case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_row_fill] the block did not parse")
            ai.appdna.sdk.onboarding.RowFill.resolve(block.field_config)?.let { "${it.hex}@${String.format(java.util.Locale.US, "%.1f", it.opacity)}" }
        }
    }

    /**
     * `apply_config_index`: each case is a run of config fetches against one disk cache. Every index read goes
     * through the REAL `RemoteConfigManager.applyIndexRead` (what a fetch does with the index document); the ids
     * it returns are then served as per-item documents through the section's real parser, and a null sends the
     * read to the mega-doc, as `fetchViaIndex` does. `after_restart` is what a NEW manager loads from the disk
     * cache, so a removal that only reached memory fails it.
     */
    @Suppress("UNCHECKED_CAST")
    private fun runApplyConfigIndex(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("apply_config_index without cases")
        val fields = config?.optJSONObject("item_fields")?.asMap() ?: unsupported("apply_config_index needs setup.config.item_fields")
        // index document → (item kind, the index's item-map key, the mega-doc's wrapper key)
        val sections = linkedMapOf(
            "paywall_index" to Triple("paywall", "paywalls", "paywalls"),
            "onboarding_index" to Triple("flow", "flows", "flows"),
            "survey_index" to Triple("survey", "surveys", "surveys"),
        )
        fun item(kind: String, id: String): Map<String, Any> =
            (fields[kind] as? Map<String, Any?> ?: unsupported("no item_fields.$kind")).filterValues { it != null }
                .mapValues { it.value!! } + ("id" to id)
        fun held(rcm: ai.appdna.sdk.config.RemoteConfigManager): Map<String, Any> = mapOf(
            "paywalls" to rcm.getAllPaywalls().keys.sorted(),
            "flows" to rcm.getAllOnboardingFlows().keys.sorted(),
            "surveys" to rcm.getSurveyConfigs().keys.sorted(),
        )
        val storage = LocalStorage(ctx)
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            for (section in listOf("flags", "experiments", "surveys", "paywalls", "onboarding", "messages")) {
                storage.remove("cache_$section")
            }
            fun manager() = ai.appdna.sdk.config.RemoteConfigManager("orgs/o/apps/a", storage, 3600L)
            var rcm = manager()
            val fetches = c.getJSONArray("fetches")
            for (f in 0 until fetches.length()) {
                val fetch = fetches.getJSONObject(f)
                if (fetch.optBoolean("restart")) { rcm = manager(); continue }
                for ((indexPath, shape) in sections) {
                    val (kind, indexKey, megaKey) = shape
                    val read = fetch.optJSONObject(indexPath) ?: unsupported("$indexPath missing in a fetch")
                    val ids = read.optJSONArray("ids")?.asList()?.map { it as String }
                    val indexData: Map<String, Any>? = when (val r = read.getString("read")) {
                        "index" -> mapOf(indexKey to (ids ?: unsupported("index read without ids"))
                            .associateWith { mapOf("name" to it) })
                        "index_without_list" -> mapOf("version" to 1)
                        "no_index", "failed" -> null
                        else -> unsupported("unknown index read '$r'")
                    }
                    val failed = read.getString("read") == "failed"
                    val listed = rcm.applyIndexReadForTesting(indexPath, indexData, failed)
                    if (listed != null) {
                        val unreadable = read.optJSONArray("unreadable_ids")?.asList()?.map { it as String }.orEmpty()
                        for (id in listed) if (id !in unreadable) rcm.applyIndexedItemForTesting(indexPath, id, item(kind, id))
                    } else if (!failed) {
                        val megaIds = read.optJSONArray("mega_doc_ids")?.asList()?.map { it as String }
                        if (megaIds != null) {
                            rcm.applyMegaDocForTesting(indexPath, mapOf(megaKey to megaIds.associateWith { item(kind, it) }))
                        }
                    }
                }
            }
            mapOf("memory" to held(rcm), "after_restart" to held(manager()))
        }
    }

    /** How much a summary tile's value shrinks, through the REAL `SummaryTileFit`. */
    private fun runSummaryTileFit(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_summary_tile_fit without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val scale = ai.appdna.sdk.onboarding.SummaryTileFit.scale(c.getDouble("longest_word_width").toFloat(), c.getDouble("available_width").toFloat())
            kotlin.math.round(scale.toDouble() * 10_000) / 10_000
        }
    }

    /** Whether a dropdown Select's field draws light ink, through the REAL step parser and `DropdownFieldInk`. */
    private fun runDropdownFieldInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_dropdown_field_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_dropdown_field_ink case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_dropdown_field_ink] the block did not parse")
            val backdrop = if (c.isNull("backdrop")) null else c.optString("backdrop")
            ai.appdna.sdk.onboarding.DropdownFieldInk.light(
                block.field_style?.background_color,
                ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(backdrop), c.optBoolean("dark_appearance"),
            )
        }
    }

    /** A media_gallery title's colour, through the REAL step parser and `GalleryTitleInk`. */
    private fun runGalleryTitleInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_gallery_title_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_gallery_title_ink case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_gallery_title_ink] the block did not parse")
            val backdrop = if (c.isNull("backdrop")) null else c.optString("backdrop")
            ai.appdna.sdk.onboarding.GalleryTitleInk.resolve(
                block.gallery_title_color,
                ai.appdna.sdk.onboarding.GoogleMapsAttribution.Backdrop.Plain(backdrop), c.optBoolean("dark_appearance"),
            )
        }
    }

    /**
     * Which Firebase project issued the token, through the REAL `PushTokenFcmProject` attribution and the REAL
     * `PushTokenRegistration.body`: the body's `fcm_project_id` per case, or null when it is absent.
     */
    private fun runPushTokenFcmProject(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("build_push_token_fcm_project without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val opt = { k: String -> if (c.isNull(k) || !c.has(k)) null else c.getString(k) }
            val attribution = ai.appdna.sdk.integrations.PushTokenFcmProject(
                defaultAppProject = { opt("default_app_project") },
                sdkAppProject = { opt("sdk_app_project") },
            )
            if (!c.isNull("fetched_token")) attribution.fetched(c.getString("fetched_token"), if (c.isNull("fetched_project")) null else c.getString("fetched_project"))
            val token = c.getString("registered_token")
            val body = ai.appdna.sdk.integrations.PushTokenRegistration.body(
                token, "android", "d", "1", "1", "1", null, null, fcmProjectId = attribution.projectOf(token),
            )
            if (body.has("fcm_project_id")) body.getString("fcm_project_id") else null
        }
    }

    /** Who a push token belongs to, through the REAL `PushTokenRegistration.body`: [anon_id, user_id] per case. */
    private fun runPushTokenBody(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("build_push_token_body without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val body = ai.appdna.sdk.integrations.PushTokenRegistration.body(
                "t", "android", "d", "1", "1", "1",
                if (c.isNull("anon_id")) null else c.optString("anon_id"),
                if (c.isNull("user_id")) null else c.optString("user_id"),
            )
            listOf(if (body.has("anon_id")) body.getString("anon_id") else null, if (body.has("user_id")) body.getString("user_id") else null)
        }
    }

    /**
     * Where a top-level badge lands across its column: the REAL step parser → the REAL `ContentBlockRendererView`,
     * composed in a column `column_width` dp wide, with every entrance animation run to rest on the compose clock.
     * The badge is measured by its node's bounds (its text, padding and fill are one node). The control in every case:
     * the badge node IS found and has a width, so a "leading" can never come from a harness that drew nothing.
     */
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    private fun runBadgePlacement(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("measure_badge_placement without cases")
        val columnDp = action.optDouble("column_width", 393.0).toFloat()
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val rawBlocks = c.optJSONArray("content_blocks") ?: unsupported("measure_badge_placement case without content_blocks")
            @Suppress("UNCHECKED_CAST")
            val list = (0 until rawBlocks.length()).map { rawBlocks.getJSONObject(it).asMap().filterValues { v -> v != null } as Map<String, Any> }
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to list)
            val blocks = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks
                ?: throw AssertionError("[measure_badge_placement] case $name: the blocks did not parse")
            val badgeText = blocks.firstOrNull { it.type == "badge" }?.badge_text
                ?: throw AssertionError("[measure_badge_placement] case $name: no badge with text")
            var result = ""
            androidx.compose.ui.test.runComposeUiTest {
                setContent {
                    // Placement rules: the flow's placement rules, as `settings.placement_rules` sets them (absent = 1).
                    androidx.compose.runtime.CompositionLocalProvider(
                        ai.appdna.sdk.onboarding.LocalPlacementRules provides action.optInt("placement_rules", 1),
                    ) {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(columnDp.dp).testTag("badge_column")) {
                            ai.appdna.sdk.onboarding.ContentBlockRendererView(
                                blocks = blocks, onAction = {}, toggleValues = mutableMapOf(),
                            )
                        }
                    }
                }
                mainClock.advanceTimeBy(2_000)
                waitForIdle()
                val bounds = onNode(androidx.compose.ui.test.hasText(badgeText), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                // The column as laid out: the test window may be narrower than column_width, and the gaps are measured
                // against the width the renderer actually had.
                val col = onNode(androidx.compose.ui.test.hasTestTag("badge_column")).fetchSemanticsNode().boundsInRoot
                assertTrue("[measure_badge_placement] case $name: control — the badge node has a width ($bounds)", bounds.width > 0f)
                val left = with(density) { (bounds.left - col.left).toDp().value }
                val right = with(density) { (col.right - bounds.right).toDp().value }
                println("[badge-placement] $name column=${with(density) { col.width.toDp().value }} left=$left right=$right")
                result = if (kotlin.math.abs(left - right) <= 4f) "center" else if (left < right) "leading" else "trailing"
            }
            result
        }
    }

    /**
     * Placement rules: where a block lands across its row, under BOTH placement rules. The REAL step parser → the REAL
     * `ContentBlockRendererView` with `LocalPlacementRules` set as a flow's `settings.placement_rules` sets it, composed in a
     * column `column_width` dp wide; the target (id "t") is measured by the bounds of its own block box (`appdna_block_t`,
     * the renderer's test tag) and classified by [PlacementClass]. Every case is printed (`r1` / `r2`). A case with
     * `expect` is asserted: `rules_1.android` (today's placement, the compatibility branch) and `rules_2` (the one rule,
     * unless `rules_2_on.android` names this surface's reason). The `control_strict` cases are asserted in both modes, so
     * a harness that measured the wrong node cannot pass.
     */
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    private fun runBlockPlacement(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("measure_block_placement without cases")
        val columnDp = action.optDouble("column_width", 393.0).toFloat()
        var controlsSeen = 0
        var asserted = 0
        var thirds = 0
        val failures = mutableListOf<String>()
        val results = mutableListOf<Map<String, Any>>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val nudge = c.optDouble("nudge", 0.0).toFloat()
            val rawBlocks = c.optJSONArray("content_blocks") ?: unsupported("measure_block_placement case without content_blocks")
            @Suppress("UNCHECKED_CAST")
            val list = (0 until rawBlocks.length()).map { rawBlocks.getJSONObject(it).asMap().filterValues { v -> v != null } as Map<String, Any> }
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to list)
            val blocks = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks
            // rules 3 places a block as rules 2 does: run wherever the two older rules differ here, and for the controls
            val third = action.optJSONArray("rules")?.let { r -> (0 until r.length()).any { r.getInt(it) == 3 } } == true && (c.optStringOrNull("control") != null ||
                PlacementClass.expected(c.optJSONObject("expect"), 1, "android") != PlacementClass.expected(c.optJSONObject("expect"), 2, "android"))
            for (rules in if (third) listOf(1, 2, 3) else listOf(1, 2)) {
                if (rules == 3) thirds++
                var result = "undecodable"
                var detail = ""
                if (!blocks.isNullOrEmpty()) {
                    result = try {
                        var r = "unmeasured"
                        androidx.compose.ui.test.runComposeUiTest {
                            setContent {
                                androidx.compose.runtime.CompositionLocalProvider(ai.appdna.sdk.onboarding.LocalPlacementRules provides rules) {
                                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(columnDp.dp).testTag("placement_column")) {
                                        ai.appdna.sdk.onboarding.ContentBlockRendererView(blocks = blocks, onAction = {}, toggleValues = mutableMapOf())
                                    }
                                }
                            }
                            mainClock.advanceTimeBy(500)
                            waitForIdle()
                            val nodes = onAllNodes(androidx.compose.ui.test.hasTestTag("appdna_block_t"), useUnmergedTree = true).fetchSemanticsNodes()
                            if (nodes.isNotEmpty()) {
                                val b = nodes.first().boundsInRoot
                                val col = onNode(androidx.compose.ui.test.hasTestTag("placement_column")).fetchSemanticsNode().boundsInRoot
                                val left = with(density) { (b.left - col.left).toDp().value }
                                val right = with(density) { (col.right - b.right).toDp().value }
                                val w = with(density) { b.width.toDp().value }
                                val cw = with(density) { col.width.toDp().value }
                                detail = "left=%.1f right=%.1f width=%.1f column=%.1f".format(left, right, w, cw)
                                r = PlacementClass.classify(left, right, w, cw, nudge)
                            }
                        }
                        r
                    } catch (e: Throwable) {
                        detail = "error=${e.javaClass.simpleName}"
                        "error"
                    }
                }
                println("[block-placement] r$rules $name $result $detail")
                val control = c.optStringOrNull("control")
                if (control != null) {
                    if (c.optBoolean("control_strict") && result != "unmeasured") {
                        controlsSeen++
                        assertEquals("[measure_block_placement] control $name (rules $rules): an authored alignment must read $control", control, result)
                    } else if (result != control) {
                        println("[block-placement] CONTROL-MISMATCH r$rules $name expected=$control got=$result")
                    }
                }
                val expected = PlacementClass.expected(c.optJSONObject("expect"), rules, "android")
                if (expected != null) {
                    asserted++
                    if (expected != result) failures += "r$rules $name expected=$expected got=$result $detail"
                }
                results += mapOf("name" to name, "rules" to rules, "result" to result)
            }
        }
        spy.state["results"] = results
        failures.forEach { println("[block-placement] FAIL $it") }
        assertTrue("[measure_block_placement] ${failures.size} case(s) placed differently from the fixture: ${failures.take(12)}", failures.isEmpty())
        println("[block-placement] SUMMARY android rules3=$thirds asserted=$asserted failures=${failures.size} controls=$controlsSeen")
        assertTrue("[measure_block_placement] rules 3 was run ($thirds)", thirds >= 50)
        assertTrue("[measure_block_placement] control: at least six authored-alignment controls were measured and read as authored ($controlsSeen)", controlsSeen >= 6)
    }

    /**
     * A block_style margin of either sign: the REAL step parser → the REAL `ContentBlockRendererView`, composed in a
     * column `column_width` dp wide and `top_inset` below the top. Each case draws two text blocks, `a` then `t`; the top
     * of each block's own text node is measured and compared with the same block in case `none`. Asserts `a_top_delta`
     * and `t_top_delta` within `tolerance`.
     */
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    private fun runBlockMargin(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("measure_block_margin without cases")
        val columnDp = action.optDouble("column_width", 393.0).toFloat()
        val insetDp = action.optDouble("top_inset", 60.0).toFloat()
        val tol = action.optDouble("tolerance", 1.0).toFloat()
        val tops = linkedMapOf<String, Pair<Float, Float>?>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val rawBlocks = c.optJSONArray("content_blocks") ?: unsupported("measure_block_margin case without content_blocks")
            @Suppress("UNCHECKED_CAST")
            val list = (0 until rawBlocks.length()).map { rawBlocks.getJSONObject(it).asMap().filterValues { v -> v != null } as Map<String, Any> }
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to list)
            val blocks = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks
            val texts = list.map { it["text"] as String }
            tops[name] = try {
                var r: Pair<Float, Float>? = null
                androidx.compose.ui.test.runComposeUiTest {
                    setContent {
                        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(top = insetDp.dp).width(columnDp.dp)) {
                            ai.appdna.sdk.onboarding.ContentBlockRendererView(blocks = blocks ?: emptyList(), onAction = {}, toggleValues = mutableMapOf())
                        }
                    }
                    mainClock.advanceTimeBy(500)
                    waitForIdle()
                    fun top(t: String) = with(density) { onNode(androidx.compose.ui.test.hasText(t)).fetchSemanticsNode().boundsInRoot.top.toDp().value }
                    r = top(texts[0]) to top(texts[1])
                }
                r
            } catch (e: Throwable) {
                println("[block-margin] $name error=${e.javaClass.simpleName}: ${e.message}")
                null
            }
        }
        val base = tops["none"] ?: throw AssertionError("[measure_block_margin] case none did not render")
        val failures = mutableListOf<String>()
        val results = mutableListOf<Map<String, Any?>>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val e = c.optJSONObject("expect") ?: JSONObject()
            val got = tops[name]
            val da = got?.let { it.first - base.first }
            val dt = got?.let { it.second - base.second }
            println("[block-margin] $name a_top_delta=$da t_top_delta=$dt")
            results += mapOf("name" to name, "a_top_delta" to da, "t_top_delta" to dt)
            if (da == null || dt == null) { failures += "$name did not render"; continue }
            if (kotlin.math.abs(da - e.optDouble("a_top_delta").toFloat()) > tol) failures += "$name a_top_delta expected=${e.optDouble("a_top_delta")} got=$da"
            if (kotlin.math.abs(dt - e.optDouble("t_top_delta").toFloat()) > tol) failures += "$name t_top_delta expected=${e.optDouble("t_top_delta")} got=$dt"
        }
        spy.state["results"] = results
        failures.forEach { println("[block-margin] FAIL $it") }
        assertTrue("[measure_block_margin] ${failures.size} case(s) differ from the fixture: $failures", failures.isEmpty())
    }

    /** A block's size: the REAL step parser (`sizeStr`) → the size grammar `parseSizeValue` that `applyRelativeSizing` draws. */
    @Suppress("UNCHECKED_CAST")
    private fun runSharedTypeKeys(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_shared_type_keys without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name")
            c.optJSONObject("block")?.let { raw ->
                val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw.asMap()))
                val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                    ?: throw AssertionError("[decode_shared_type_keys] case $name: the block did not parse")
                return@map mapOf("lottie_speed" to block.lottie_speed?.toDouble(), "speed" to block.speed)
            }
            val section = c.optJSONObject("section")?.asMap() ?: unsupported("decode_shared_type_keys case $name has neither block nor section")
            val doc = mapOf<String, Any>("id" to "pw_fixture", "name" to "Fixture", "layout" to mapOf("type" to "stack", "sections" to listOf(section)))
            val parsed = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("pw_fixture", doc)
                ?: throw AssertionError("[decode_shared_type_keys] case $name: the paywall did not parse")
            val kept = parsed.sections.firstOrNull { it.id == section["id"] }
            val d = kept?.data
            mapOf(
                "section_kept" to (kept != null),
                "column_count" to d?.columns,
                "table_column_labels" to (d?.table_columns?.map { it.label } ?: emptyList<String>()),
                "rating" to d?.rating,
                "review_count" to d?.review_count,
            )
        }
    }

    private fun runRowPercentWidths(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_row_percent_widths without cases")
        fun fmt(d: Double): String {
            val r = kotlin.math.round(d * 10.0) / 10.0
            return if (r == kotlin.math.floor(r)) r.toLong().toString() else r.toString()
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val fr = c.optJSONArray("fractions") ?: org.json.JSONArray()
            val fractions = (0 until fr.length()).map { fr.getDouble(it).toFloat() }
            val container = ai.appdna.sdk.onboarding.rowPercentContainer(c.optDouble("inner", 0.0).toFloat(), c.optDouble("reserved", 0.0).toFloat(), fractions.sum())
            fractions.map { fmt((it * container).toDouble()) }
        }
    }

    private fun runElementSize(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_element_size without cases")
        fun num(d: Float): String {
            val r = kotlin.math.round(d * 1000.0) / 1000.0
            return if (r == kotlin.math.floor(r)) r.toLong().toString() else r.toString()
        }
        fun describe(v: ai.appdna.sdk.onboarding.SizeValue?): String = when (v) {
            ai.appdna.sdk.onboarding.SizeValue.Fill -> "fill"
            ai.appdna.sdk.onboarding.SizeValue.Auto -> "auto"
            is ai.appdna.sdk.onboarding.SizeValue.Percent -> "percent:${num(v.fraction)}"
            is ai.appdna.sdk.onboarding.SizeValue.Px -> "px:${num(v.value)}"
            null -> "none"
        }
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mutableMapOf<String, Any>("id" to "b", "type" to "text", "text" to "x")
            for (k in listOf("element_width", "element_height")) if (c.has(k)) block[k] = c.get(k)
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(block))
            val parsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_element_size] case ${c.optString("name")}: the block did not parse")
            listOf(describe(ai.appdna.sdk.onboarding.parseSizeValue(parsed.element_width)), describe(ai.appdna.sdk.onboarding.parseSizeValue(parsed.element_height)))
        }
    }

    /** Placement rules: the one classification every placement runner uses (iOS, Android, the preview). */
    private object PlacementClass {
        /** `nudge` is the target's authored `horizontal_offset`: the block is placed by the rule and then moved by it. */
        fun classify(left: Float, right: Float, width: Float, column: Float, nudge: Float): String {
            if (width <= 0f) return "unmeasured"
            if (width >= column - 4f - kotlin.math.abs(nudge)) return "fill"
            val l = left - nudge
            val r = right + nudge
            return if (kotlin.math.abs(l - r) <= 4f) "center" else if (l < r) "leading" else "trailing"
        }

        /** The expectation for one surface under one rule, or null when the case is record-only. */
        fun expected(expect: JSONObject?, rules: Int, surface: String): String? {
            expect ?: return null
            fun JSONObject.str(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
            return if (rules == 1) expect.optJSONObject("rules_1")?.str(surface)
            else expect.optJSONObject("rules_2_on")?.str(surface) ?: expect.str("rules_2")
        }
    }

    /** A single-line text input's border: the REAL step parser's `field_style` → the core `textInputBorderHex`. */
    private fun runTextInputBorder(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_text_input_border without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val block = mutableMapOf<String, Any>("id" to "f", "type" to "input_text", "field_id" to "f")
            c.optJSONObject("style")?.let { block["field_style"] = it.asMap().filterValues { v -> v != null } }
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(block))
            val parsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_text_input_border] case ${c.optString("name")}: the block did not parse")
            ai.appdna.sdk.onboarding.textInputBorderHex(parsed.field_style, focused = c.optBoolean("focused"), hasError = c.optBoolean("has_error"))
        }
    }

    /** What a block's container style draws, through the REAL step parser and `BlockContainerStyle`. */
    private fun runBlockContainerStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_block_container_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_block_container_style case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_block_container_style] the block did not parse")
            ai.appdna.sdk.onboarding.BlockContainerStyle.resolve(block.field_config)?.let { st ->
                val border = st.borderWidth?.let { "${it.toInt()}@${st.borderHex}" } ?: "none"
                "fill=${st.fillHex ?: "none"} opacity=${String.format(java.util.Locale.US, "%.1f", st.opacity)} blur=${st.blur} border=$border radius=${st.cornerRadius.toInt()}"
            }
        }
    }

    private fun runLoadingSpinnerColour(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_loading_spinner_colour without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_loading_spinner_colour case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_loading_spinner_colour] the block did not parse")
            ai.appdna.sdk.onboarding.AnimatedLoadingVariant.spinnerHex(block)
        }
    }

    private fun runLoadingVariant(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_loading_variant without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_loading_variant case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_loading_variant] the block did not parse")
            ai.appdna.sdk.onboarding.AnimatedLoadingVariant.resolve(block)
        }
    }

    /**
     * The rating block's stored answer, through the REAL step parser and the REAL `RatingAnswer` the
     * `RatingBlock` calls on each tap.
     */
    private fun runRatingAnswer(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_rating_answer without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val raw = (c.optJSONObject("block") ?: unsupported("resolve_rating_answer case without block")).asMap().filterValues { it != null } as Map<String, Any>
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(raw))
            val block = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)?.config?.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_rating_answer] case $name: the block did not parse")
            val key = ai.appdna.sdk.onboarding.RatingAnswer.key(block)
            val stored: Any? = if (c.has("stored")) c.getDouble("stored") else null
            var current = ai.appdna.sdk.onboarding.RatingAnswer.initial(block, stored)
            var written: Any? = null
            val taps = c.optJSONArray("taps")
            for (t in 0 until (taps?.length() ?: 0)) {
                current = ai.appdna.sdk.onboarding.RatingAnswer.afterTap(current, taps!!.getInt(t), block.allow_half == true)
                written = current
            }
            mapOf("key" to key, "stored" to written)
        }
    }

    /**
     * A container's children minus those the host-data raw pass hid, through the REAL step parser and the REAL
     * `visibleInContainer(ids, rules, visibility)` — the filter every container (multi-buttons included) applies (nested conditions under rules 4).
     */
    private fun runContainerChildren(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_container_children without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val container = (c.optJSONObject("container") ?: unsupported("resolve_container_children case without container")).asMap().filterValues { it != null } as Map<String, Any>
            val idsJson = c.optJSONArray("raw_resolved_ids")
            val ids = (0 until (idsJson?.length() ?: 0)).map { idsJson!!.getString(it) }.toSet()
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(container))
            val parsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)
                ?: throw AssertionError("[resolve_container_children] case $name: the step did not parse")
            val block = parsed.config.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_container_children] case $name: the container was dropped")
            // The raw pass writes the marker after decoding (the parser drops it from authored JSON); do the same.
            val markers = c.optJSONObject("empty_state_markers")
            val children = (block.children ?: block.stack_children ?: emptyList()).map { child ->
                val es = markers?.optJSONObject(child.id)?.asMap() ?: return@map child
                child.copy(field_config = (child.field_config ?: emptyMap()) + ("empty_state" to es.filterValues { it != null }))
            }
            // the flow's stamp and the answers a nested condition is judged by (none given = legacy, every child drawn).
            val rules = ai.appdna.sdk.onboarding.PlacementRules.of(if (c.has("placement_rules")) c.getInt("placement_rules") else null)
            val visibility = ai.appdna.sdk.onboarding.NestedVisibility(
                responses = c.optJSONObject("responses")?.let { jsonToMap(it) } ?: emptyMap(),
                hookData = c.optJSONObject("hook_data")?.let { jsonToMap(it) },
                stepId = c.optString("step_id", ""),
                stepInputs = c.optJSONObject("step_inputs")?.let { jsonToMap(it) } ?: emptyMap(),
            )
            children.visibleInContainer(ids, rules, visibility).map { it.id }
        }
    }

    /**
     * An onboarding image block's alt text, through the REAL `OnboardingConfigParser.parseStepForTest` and
     * the REAL `ContentBlock.imageAccessibilityLabel` — the `contentDescription` every image branch uses.
     */
    private fun runOnboardingImageAlt(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_onboarding_image_alt without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val block = jsonToMap(c.optJSONObject("block") ?: unsupported("resolve_onboarding_image_alt case without block"))
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(block))
            val parsed = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)
                ?: throw AssertionError("[resolve_onboarding_image_alt] case $name: the step did not parse")
            val b = parsed.config.content_blocks?.firstOrNull()
                ?: throw AssertionError("[resolve_onboarding_image_alt] case $name: the block was dropped")
            b.imageAccessibilityLabel
        }
    }

    /**
     * A paywall image section's alt text, through the REAL `PaywallConfigParser.parseSinglePaywall` and the
     * REAL `PaywallImageAccessibility.label` — the `contentDescription` the image section hands TalkBack.
     */
    private fun runPaywallImageAlt(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_image_alt without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val config = (c.optJSONObject("config") ?: unsupported("resolve_paywall_image_alt case without config"))
                .asMap().filterValues { it != null } as Map<String, Any>
            // `section_type: "header"` puts the config on a HEADER section (its image_url is the header image).
            val type = c.optString("section_type", "image").ifEmpty { "image" }
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_alt_$name",
                mapOf("id" to "pw_alt_$name", "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to type, "config" to config)))),
            ) ?: throw AssertionError("[resolve_paywall_image_alt] case $name: the paywall did not parse")
            val section = paywall.sections.firstOrNull { it.type == type }
                ?: throw AssertionError("[resolve_paywall_image_alt] case $name: the $type section was dropped")
            ai.appdna.sdk.paywalls.PaywallImageAccessibility.label(section.data)
        }
    }

    /** no on_success: the REAL `PostPurchaseSuccessPlan.absentOnSuccess`, per "is the paywall still presented". */
    private fun runPostPurchaseSuccessAbsent(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_post_purchase_success_absent without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val plan = ai.appdna.sdk.paywalls.PostPurchaseSuccessPlan.absentOnSuccess(cases.getJSONObject(i).optBoolean("still_presented"))
            if (plan.closes) "close@${plan.delayMs}" + (if (plan.reportsDismissed) "+dismissed" else "") else "none"
        }
    }

    /** What a failed paywall purchase shows, by error type, through the REAL `PostPurchaseFailureConfig.effective`. */
    private fun runPostPurchaseFailure(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_post_purchase_failure without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val authored = c.optJSONObject("authored")?.let { a ->
                ai.appdna.sdk.paywalls.PostPurchaseFailureConfig(
                    action = a.optString("action"),
                    message = a.optString("message").takeIf { a.has("message") },
                    retry_text = a.optString("retry_text").takeIf { a.has("retry_text") },
                )
            }
            ai.appdna.sdk.paywalls.PostPurchaseFailureConfig.effective(authored, c.optString("error_type"))?.action
        }
        // and the message each case shows (null = the default / the authored one, unchanged).
        spy.state["messages"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val authored = c.optJSONObject("authored")?.let { a ->
                ai.appdna.sdk.paywalls.PostPurchaseFailureConfig(
                    action = a.optString("action"),
                    message = a.optString("message").takeIf { a.has("message") },
                    retry_text = a.optString("retry_text").takeIf { a.has("retry_text") },
                )
            }
            ai.appdna.sdk.paywalls.PostPurchaseFailureConfig.effective(authored, c.optString("error_type"))?.message
        }
    }

    /**
     * The trial badge's colour and the paywall's accent, through the REAL `PaywallConfigParser.parseSinglePaywall`
     * and the REAL `PaywallAccent.trialBadgeHex` / `PaywallAccent.ctaHex` — the colours `PaywallActivity` draws.
     */
    /**
     * resolve_paywall_comparison_table_style REAL: `PaywallConfigParser.parseSinglePaywall` of a paywall with one
     * comparison_table section, then `PaywallComparisonTableStyle.resolve(section, page)`; `cellKind` per cell_values entry.
     */
    private fun runPaywallComparisonTableStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_comparison_table_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val section = (c.optJSONObject("section") ?: unsupported("resolve_paywall_comparison_table_style case without section"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_table_$name",
                mapOf(
                    "id" to "pw_table_$name",
                    "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to "comparison_table", "config" to section))),
                ),
            ) ?: throw AssertionError("[resolve_paywall_comparison_table_style] case $name: the paywall did not parse")
            val table = paywall.sections.firstOrNull { it.type == "comparison_table" }
            val page = if (c.isNull("page_background")) null else c.optString("page_background")
            val t = ai.appdna.sdk.paywalls.PaywallComparisonTableStyle.resolve(table?.data, page)
            mapOf(
                "feature_header" to t.featureHeader, "header_bg" to t.headerBgHex, "header_text" to t.headerTextHex,
                "header_font_size" to t.headerFontSize, "header_font_weight" to t.headerFontWeight,
                "cell_text" to t.cellTextHex, "feature_text_alpha" to t.featureTextAlpha,
                "cell_font_size" to t.cellFontSize, "cell_font_weight" to t.cellFontWeight,
                "row_alt_bg" to t.rowAltBgHex, "cross" to t.crossHex, "partial" to t.partialHex, "border" to t.borderHex,
                "highlight" to t.highlightHex, "corner_radius" to t.cornerRadius,
                "columns" to t.columns.map { mapOf("label" to it.label, "highlighted" to it.highlighted, "header_text" to it.headerTextHex, "check" to it.checkHex) },
            )
        }
        val values = action.optJSONArray("cell_values")
        spy.state["cell_kinds"] = (0 until (values?.length() ?: 0)).map { ai.appdna.sdk.paywalls.PaywallComparisonTableStyle.cellKind(values!!.getString(it)) }
    }

    /**
     * resolve_paywall_plan_badge REAL: `PaywallConfigParser.parseSinglePaywall` of a paywall with one plans
     * section (its plans in the section config), then `PaywallPlanBadge.placement(plan_display_style, badge_position)`
     * and `PaywallPlanBadge.text(badge)` per plan — the two calls the pill_selector, segmented_toggle and
     * product_as_cta arms make.
     */
    private fun runPaywallPlanBadge(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_plan_badge without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val section = (c.optJSONObject("section") ?: unsupported("resolve_paywall_plan_badge case without section"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_plan_badge_$name",
                mapOf(
                    "id" to "pw_plan_badge_$name",
                    "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to "plans", "config" to section))),
                ),
            ) ?: throw AssertionError("[resolve_paywall_plan_badge] case $name: the paywall did not parse")
            val plans = paywall.sections.firstOrNull { it.type == "plans" }
            mapOf(
                "placement" to ai.appdna.sdk.paywalls.PaywallPlanBadge.placement(plans?.data?.plan_display_style, plans?.data?.badge_position),
                "drawn" to (plans?.data?.plans ?: emptyList()).map { ai.appdna.sdk.paywalls.PaywallPlanBadge.text(it.badge) != null },
            )
        }
    }

    /**
     * resolve_paywall_badge_fill REAL: `PaywallConfigParser.parseSinglePaywall` of a paywall with one plans
     * section, then `PaywallBadgeFill.resolve(badge_bg_color, badge_gradient, accent)`.
     */
    private fun runPaywallBadgeFill(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_badge_fill without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val section = (c.optJSONObject("section") ?: unsupported("resolve_paywall_badge_fill case without section"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_badge_fill_$name",
                mapOf(
                    "id" to "pw_badge_fill_$name",
                    "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to "plans", "config" to section))),
                ),
            ) ?: throw AssertionError("[resolve_paywall_badge_fill] case $name: the paywall did not parse")
            val plans = paywall.sections.firstOrNull { it.type == "plans" }
            val accent = if (c.isNull("accent")) null else c.optString("accent")
            val r = ai.appdna.sdk.paywalls.PaywallBadgeFill.resolve(plans?.data?.badge_bg_color, plans?.data?.badge_gradient, accent)
            mapOf("kind" to r.kind, "colors" to r.colors, "locations" to r.locations, "angle" to r.angle)
        }
    }

    private fun runPaywallTrialBadgeColor(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_trial_badge_color without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val section = (c.optJSONObject("section") ?: unsupported("resolve_paywall_trial_badge_color case without section"))
                .asMap().filterValues { it != null } as Map<String, Any>
            @Suppress("UNCHECKED_CAST")
            val cta = (c.optJSONObject("cta") ?: unsupported("resolve_paywall_trial_badge_color case without cta"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_badge_$name",
                mapOf(
                    "id" to "pw_badge_$name", "cta" to cta,
                    "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to "social_proof", "config" to section))),
                ),
            ) ?: throw AssertionError("[resolve_paywall_trial_badge_color] case $name: the paywall did not parse")
            val proof = paywall.sections.firstOrNull { it.type == "social_proof" }
            mapOf(
                "badge" to ai.appdna.sdk.paywalls.PaywallAccent.trialBadgeHex(proof?.data, paywall),
                "accent" to ai.appdna.sdk.paywalls.PaywallAccent.ctaHex(paywall),
            )
        }
    }

    /**
     * What a paywall animation or video section plays, through the REAL `PaywallConfigParser.parseSinglePaywall`
     * and the REAL `PaywallMediaSection.lottieBlock` / `videoBlock`, the block `PaywallActivity` draws.
     */
    private fun runPaywallMediaSection(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_media_section without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val type = c.optString("type")
            @Suppress("UNCHECKED_CAST")
            val config = (c.optJSONObject("config") ?: unsupported("resolve_paywall_media_section case without config"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val paywall = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall(
                "pw_media_$name",
                mapOf("id" to "pw_media_$name", "layout" to mapOf("type" to "stack", "sections" to listOf(mapOf("id" to "s1", "type" to type, "config" to config)))),
            ) ?: throw AssertionError("[resolve_paywall_media_section] case $name: the paywall did not parse")
            val section = paywall.sections.firstOrNull { it.type == type }
                ?: throw AssertionError("[resolve_paywall_media_section] case $name: the section was dropped")
            if (type == "lottie") {
                ai.appdna.sdk.paywalls.PaywallMediaSection.lottieBlock(section.data)?.let { b ->
                    mapOf("url" to b.lottie_url, "loop" to b.loop, "speed" to b.speed.toDouble(), "height" to b.height.toDouble())
                }
            } else {
                ai.appdna.sdk.paywalls.PaywallMediaSection.videoBlock(section.data)?.let { b ->
                    mapOf(
                        "url" to b.video_url, "autoplay" to (b.autoplay ?: false), "loop" to (b.loop ?: false), "muted" to (b.muted ?: true),
                        "controls" to (b.controls ?: true), "height" to b.video_height.toDouble(), "thumbnail" to b.video_thumbnail_url,
                    )
                }
            }
        }
    }

    /**
     * Which hero a message draws, through the REAL `MessageConfigParser.parseSingleMessage`, the light-mode
     * `resolved`, and the REAL `MessageHeroMedia.of` the modal and full-screen views rank it with.
     */
    private fun runMessageHeroMedia(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_message_hero_media without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val content = (c.optJSONObject("content") ?: unsupported("resolve_message_hero_media case without content"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                mapOf("name" to name, "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
            ) ?: throw AssertionError("[resolve_message_hero_media] case $name: the message did not parse")
            ai.appdna.sdk.messages.MessageHeroMedia.of(msg.content.resolved(isDark = false))?.let { mapOf("kind" to it.kind, "url" to it.url) }
        }
    }

    /**
     * A screen image section's alt text, through the REAL `ScreenConfig.fromMap` and the REAL
     * `ScreenImageAccessibility.label` — the description the image section hands TalkBack (null: skipped).
     */
    private fun runScreenImageAlt(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_screen_image_alt without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            val data = jsonToMap(c.optJSONObject("data") ?: unsupported("resolve_screen_image_alt case without data"))
            val screen = ai.appdna.sdk.screens.ScreenConfig.fromMap(
                mapOf("id" to "scr_alt_$name", "sections" to listOf(mapOf("id" to "s1", "type" to "image_section", "data" to data))),
            )
            val section = screen.sections.firstOrNull { it.type == "image_section" }
                ?: throw AssertionError("[resolve_screen_image_alt] case $name: the image section was dropped")
            ai.appdna.sdk.screens.sections.ScreenImageAccessibility.label(section)
        }
    }

    /**
     * A screen's default ink, through the REAL `ScreenConfig.fromMap`, `GoogleMapsAttribution.backdrop(ofScreen)` /
     * `backdrop(ofSection, behind)` and `needsLightInk`, the call `SurfaceTheme` makes for the screen and each section.
     */
    /**
     * The REAL `ScreenManager.loadScreen` / `loadFlow`, reading through an injected document reader
     * (the one `RemoteConfigManager` sets reads Firestore). Each case starts from an empty cache.
     */
    private fun runLoadServedScreen(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("load_served_screen without cases")
        val sm = ai.appdna.sdk.screens.ScreenManager.shared
        val saved = sm.documentLoader
        try {
            spy.state["results"] = (0 until cases.length()).map { i ->
                val c = cases.getJSONObject(i)
                val id = c.getString("id")
                val docs = mutableMapOf<String, Map<String, Any?>?>()
                val kind = c.optString("kind", "screen")
                docs[(if (kind == "flow") "flows/" else "screens/") + id] = c.optJSONObject("document")?.asMap()
                c.optJSONObject("screens")?.let { s -> s.keys().forEach { k -> docs["screens/$k"] = s.getJSONObject(k).asMap() } }
                val requests = mutableListOf<String>()
                sm.reset()
                sm.documentLoader = { k, docId, done -> requests.add("$k/$docId"); done(docs["$k/$docId"]) }
                if (kind == "flow") {
                    var got: ai.appdna.sdk.screens.FlowConfig? = null
                    sm.loadFlow(id) { got = it }
                    val f = got
                    if (f == null) mapOf("found" to false, "requests" to requests) else mapOf(
                        "found" to true, "id" to f.id, "name" to f.name, "start_screen_id" to f.startScreenId,
                        "screens_cached" to f.screens.associate { it.screenId to (sm.getCachedScreen(it.screenId)?.sections?.size ?: -1) },
                        "requests" to requests,
                    )
                } else {
                    var got: ai.appdna.sdk.screens.ScreenConfig? = null
                    sm.loadScreen(id) { got = it }
                    val s = got
                    if (s == null) mapOf("found" to false, "cached" to (sm.getCachedScreen(id) != null), "requests" to requests) else mapOf(
                        "found" to true, "id" to s.id, "name" to s.name, "version" to s.version,
                        "presentation" to s.presentation, "sections" to s.sections.size, "start_date" to s.startDate,
                        "cached" to (sm.getCachedScreen(id) != null), "requests" to requests,
                    )
                }
            }
        } finally {
            sm.reset()
            sm.documentLoader = saved
        }
    }

    private fun runScreenSurfaceInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_screen_surface_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val section = mutableMapOf<String, Any?>("id" to "s1", "type" to "text_section", "data" to mapOf("text" to "x"))
            c.optJSONObject("section_style")?.let { section["style"] = jsonToMap(it) }
            val screen = mutableMapOf<String, Any?>("id" to "scr_ink", "sections" to listOf(section))
            c.optJSONObject("background")?.let { screen["background"] = jsonToMap(it) }
            val config = ai.appdna.sdk.screens.ScreenConfig.fromMap(screen)
            val backdrop = ai.appdna.sdk.onboarding.GoogleMapsAttribution.backdrop(
                ofSection = config.sections.firstOrNull()?.style,
                behind = ai.appdna.sdk.onboarding.GoogleMapsAttribution.backdrop(ofScreen = config.background),
            )
            if (ai.appdna.sdk.onboarding.GoogleMapsAttribution.needsLightInk(backdrop, c.optBoolean("dark_appearance"))) "light_ink" else "dark_ink"
        }
    }

    /**
     * when an in-app message may be dismissed: the REAL parser
     * (`MessageConfigParser.parseSingleMessage`), then the REAL `MessageDismissPolicy.of`, the rule every
     * message view gates its close control, backdrop tap and back press on.
     */
    private fun runResolveMessageDismiss(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_message_dismiss without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val content = (c.optJSONObject("content") ?: unsupported("resolve_message_dismiss case without content"))
                .asMap().filterValues { it != null } as Map<String, Any>
            val at = c.optJSONArray("at_seconds") ?: unsupported("resolve_message_dismiss case without at_seconds")
            val msg = ai.appdna.sdk.messages.MessageConfigParser.parseSingleMessage(
                mapOf("name" to name, "message_type" to "modal", "content" to content, "trigger_rules" to mapOf("event" to "e")),
            ) ?: throw AssertionError("[resolve_message_dismiss] case $name: the message did not parse")
            val policy = ai.appdna.sdk.messages.MessageDismissPolicy.of(msg.content)
            mapOf(
                "dismissable" to (0 until at.length()).map { policy.userMayDismiss(at.getDouble(it)) },
                "unlock_after" to policy.unlockAfterSeconds,
            )
        }
    }

    /**
     * The colour of a `segmented_toggle`'s selected price line: the REAL parser's plans section style, then the REAL
     * `PaywallSegmentedPriceInk.hex` with the case's flat page colour (the call `PaywallSectionView` makes).
     */
    private fun runPaywallSegmentedPriceInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_segmented_price_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val page = c.optString("page").takeIf { it.isNotEmpty() }
            val section = buildMap<String, Any> {
                put("id", "s"); put("type", "plans"); put("config", mapOf("plan_display_style" to "segmented_toggle"))
                c.optJSONObject("style")?.let { put("style", it.asMap().mapValues { e -> e.value!! }) }
            }
            val doc = mapOf<String, Any>("id" to "fx", "layout" to mapOf(
                "type" to "stack", "background" to mapOf("type" to "color", "value" to (page ?: "")), "sections" to listOf(section)))
            val config = ai.appdna.sdk.paywalls.PaywallConfigParser.parseSinglePaywall("fx", doc) ?: error("did not parse")
            val style = config.sections.firstOrNull()?.style ?: config.layout.sections?.firstOrNull()?.style
            ai.appdna.sdk.paywalls.PaywallSegmentedPriceInk.hex(style?.elements?.get("price")?.text_style?.color, page)
        }
    }

    /**
     * Which `single_hero` card draws the selected border: the REAL `PaywallSingleHero.heroIndex` picks the hero, and each
     * card (the hero included, both drawn by `PlanCard`) is selected when `selectedPlanId == plan.id`, PlanCard's own rule.
     */
    private fun runPaywallSingleHeroBorder(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_single_hero_border without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val arr = c.getJSONArray("plans")
            val plans = (0 until arr.length()).map { arr.getJSONObject(it).let { p -> p.getString("id") to p.optBoolean("is_default", false) } }
            val selected = if (c.isNull("selected")) null else c.optString("selected")
            val hero = ai.appdna.sdk.paywalls.PaywallSingleHero.heroIndex(plans.map { it.second })
            val accent = plans.filter { selected == it.first }.map { it.first }
            "hero=${plans.getOrNull(hero)?.first ?: "-"} accent=${accent.joinToString(",")}"
        }
    }

    /**
     * The hero card's price colour: the hero is drawn by `PlanCard`, whose price order is the REAL `PlanTextInk.resolve`
     * (selected colour, then the section's price colour, then the tile ink; here the flat page's readable ink).
     */
    private fun runPaywallSingleHeroPriceInk(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_paywall_single_hero_price_ink without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val style = c.optString("style_color").takeIf { it.isNotBlank() }?.let { ai.appdna.sdk.core.StyleEngine.parseColor(it) }
            val tile = ai.appdna.sdk.paywalls.PaywallTextDefaults.readable(c.optString("page").takeIf { it.isNotEmpty() })
            val ink = ai.appdna.sdk.paywalls.PlanTextInk.resolve(c.optBoolean("selected"), null, style, tile)
            String.format("#%06X", ink.toArgb() and 0xFFFFFF)
        }
    }

    /**
     * Whether the OS may take a survey off the screen: the REAL `SurveyConfig.fromMap`, then the REAL
     * `SurveyDismissLock`, the rule the activity's Back callback follows on the survey's first screen.
     */
    private fun runResolveSurveyDismissLock(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_survey_dismiss_lock without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val name = c.optString("name", "?")
            @Suppress("UNCHECKED_CAST")
            val appearance = (c.optJSONObject("appearance")?.asMap()?.filterValues { it != null } as Map<String, Any>?) ?: emptyMap()
            val survey = ai.appdna.sdk.feedback.SurveyConfig.fromMap(mapOf(
                "name" to name, "survey_type" to "custom",
                "questions" to listOf(mapOf("id" to "q1", "type" to "nps", "text" to "?")),
                "trigger_rules" to mapOf("event" to "e", "frequency" to "every_time"),
                "appearance" to appearance,
            )) ?: throw AssertionError("[resolve_survey_dismiss_lock] case $name: the survey did not parse")
            ai.appdna.sdk.feedback.SurveyDismissLock.locked(survey.appearance.dismissAllowed, c.optBoolean("submitted", false))
        }
    }

    /**
     * A per-user delivery document, through the REAL `PendingMessageListener.decodeDelivery` — the decode the
     * listener runs on every document it receives (expiry filter, message decode, degraded fallback).
     */
    private fun runDecodePendingDelivery(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_pending_delivery without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val doc = (c.optJSONObject("document") ?: unsupported("decode_pending_delivery case without document")).asMap()
            val nowMs = c.optLong("now_ms", -1).takeIf { it >= 0 } ?: unsupported("decode_pending_delivery case without now_ms")
            ai.appdna.sdk.messages.PendingMessageListener.decodeDelivery(doc, nowMs)?.let { config ->
                val content = config.content
                mapOf(
                    "message_type" to config.message_type.value,
                    "title" to content.title,
                    "cta_type" to content.cta_action?.type,
                    "cta_opens" to content.cta_action?.linkToOpen,
                    "image_url" to content.image_url,
                    "background_color" to content.background_color,
                )
            }
        }
    }

    private fun runParseWindowDate(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("parse_window_date without cases")
        val saved = java.util.TimeZone.getDefault()
        action.optString("device_timezone", "").takeIf { it.isNotEmpty() }?.let {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(it))
        }
        try {
            val mm = ai.appdna.sdk.messages.MessageManager(ctx, { emptyMap() })
            spy.state["results"] = (0 until cases.length()).map { i ->
                val value = cases.getJSONObject(i).optString("value", null) ?: unsupported("parse_window_date case without value")
                mm.parseWindowDate(value)?.time
            }
        } finally {
            java.util.TimeZone.setDefault(saved)
        }
    }

    /**
     * Which copy of `content_blocks` the REAL step parser resolves, per step shape.
     *
     * 🔴 The `layout_empty_falls_through_to_root` case is the one that diverged. iOS has always
     * fallen back on EMPTY (`if (decoded.content_blocks ?? []).isEmpty`); Android used an elvis that
     * only fires on null, so an empty array was taken as the answer and the root was never read —
     * a blank step on Android and a correct one on iOS, from ONE published document. It is a live
     * risk the moment the console consolidates onto the root copy and leaves `[]` behind.
     */
    private fun runResolveContentBlocks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_content_blocks without cases")
        spy.state["resolved"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val step = (c.optJSONObject("step") ?: unsupported("resolve_content_blocks case without step")).asMap()
            @Suppress("UNCHECKED_CAST")
            val parsed = OnboardingConfigParser.parseStepForTest(step.filterValues { it != null } as Map<String, Any>)
            mapOf(
                "name" to c.optString("name"),
                "ids" to (parsed?.config?.content_blocks?.map { it.id } ?: emptyList<String>()),
            )
        }
    }

    /** A warning banner's single background, through the REAL `WarningBannerChrome` over parsed `block_style`. */
    private fun runWarningBannerChrome(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_warning_banner_chrome without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val fc = v.optJSONObject("field_config")
            val style = v.optJSONObject("block_style")?.let { ai.appdna.sdk.onboarding.OnboardingConfigParser.parseBlockStyle(jsonToMap(it)) }
            val r = ai.appdna.sdk.onboarding.WarningBannerChrome.resolve(
                blockStyle = style,
                bgColor = v.optStringOrNull("bg_color"),
                cornerRadius = fc?.takeIf { it.has("banner_corner_radius") }?.getDouble("banner_corner_radius"),
                borderWidth = fc?.takeIf { it.has("banner_border_width") }?.getDouble("banner_border_width"),
            )
            "${r.radius.toInt()}|${r.cardFill.name.lowercase()}|${if (r.cardBorder) 1 else 0}|${if (r.wrapperFill) 1 else 0}|${if (r.wrapperBorder) 1 else 0}"
        }
    }

    /** A toggle's authored settings, through the REAL `ToggleSettings`. */
    private fun runToggleSettings(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_toggle_settings without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val fc = cases.getJSONObject(i).optJSONObject("value")?.optJSONObject("field_config")
            val s = ai.appdna.sdk.onboarding.ToggleSettings.from(fc?.let { jsonToMap(it) })
            listOf(s.onColor, s.labelColor, s.descriptionColor, s.action).joinToString("|") { it ?: "" }
        }
    }

    /** The paywall guarantee badge's symbol through the REAL `GuaranteeIcon`, and whether this platform draws it. */
    /** Each `{library, name}` through the REAL `iconVector` that `IconView` draws with: `library:name|drawn`, else `|?`. */
    private fun runIconName(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_icon_name without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val ref = ai.appdna.sdk.core.IconReference(library = c.getString("library"), name = c.getString("name"))
            "${ref.library}:${ref.name}|${if (ai.appdna.sdk.core.iconVector(ref) != null) "drawn" else "?"}"
        }
    }

    private fun runGuaranteeIcon(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_guarantee_icon without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val v = cases.getJSONObject(i).optJSONObject("value") ?: JSONObject()
            val symbol = ai.appdna.sdk.paywalls.GuaranteeIcon.symbol(v.optStringOrNull("icon"))
            "$symbol|${if (ai.appdna.sdk.paywalls.GuaranteeIcon.isDrawn(symbol)) "drawn" else "?"}"
        }
    }

    /**
     * Which background each step draws, through the REAL flow parser, which is where the flow
     * background is inherited. Parsing a whole flow is the point: calling a helper directly would pass
     * even if the parser forgot to apply it.
     */
    private fun runFlowBackground(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_flow_background without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val flowJson = c.optJSONObject("flow") ?: unsupported("resolve_flow_background case without flow")
            @Suppress("UNCHECKED_CAST")
            val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest(
                flowJson.optString("id", "f"), flowJson.asMap().filterValues { it != null } as Map<String, Any>,
            )
            flow.steps.map { step ->
                val bg = step.config.background
                if (bg == null) "none" else {
                    val colour = if (bg.type == "gradient") bg.gradient?.stops?.firstOrNull()?.color else bg.color
                    "${bg.type ?: "?"}:${colour ?: "?"}"
                }
            }
        }
    }

    /** every step through the REAL flow parser and the REAL StepPresentation, plus its swipe decision. */
    /** Each page_indicator block through the REAL step parser, then the REAL PageDotWidth for each of its dots. */
    private fun runPageDotWidths(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_page_dot_widths without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val block = (cases.getJSONObject(i).optJSONObject("block") ?: unsupported("case without block")).asMap()
                .filterValues { it != null } as Map<String, Any>
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "s", "type" to "custom", "layout" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("the step did not parse")
            val b = step.config.content_blocks?.firstOrNull() ?: error("the block did not parse")
            (0 until (b.dot_count ?: 0)).joinToString(",") { d ->
                val w = ai.appdna.sdk.onboarding.PageDotWidth.width(d == b.active_index, b.dot_size ?: 8.0, b.active_dot_width, b.inactive_dot_width)
                if (w == kotlin.math.floor(w)) w.toLong().toString() else w.toString()
            }
        }
    }

    private fun runStepPresentation(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_step_presentation without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val flowJson = cases.getJSONObject(i).optJSONObject("flow") ?: unsupported("case without flow")
            @Suppress("UNCHECKED_CAST")
            val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest(
                flowJson.optString("id", "f"), flowJson.asMap().filterValues { it != null } as Map<String, Any>,
            )
            flow.steps.map { ai.appdna.sdk.onboarding.StepPresentation.resolve(flow.settings, it).summary }
        }
        val swipes = action.optJSONArray("swipe_cases") ?: unsupported("resolve_step_presentation without swipe_cases")
        spy.state["swipe_results"] = (0 until swipes.length()).map { i ->
            val c = swipes.getJSONObject(i)
            ai.appdna.sdk.onboarding.StepPresentation.swipeDecision(
                c.getDouble("dx"), c.getDouble("dy"), c.getBoolean("swipe"), c.getBoolean("can_go_back"),
            ) ?: "none"
        }
    }

    /** flows10 — each block through the REAL step parser, then the REAL [ai.appdna.sdk.onboarding.ToggleLabelStyle]. */
    private fun runToggleLabelStyle(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_toggle_label_style without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            @Suppress("UNCHECKED_CAST")
            val block = (cases.getJSONObject(i).optJSONObject("block") ?: unsupported("case without block")).asMap()
                .filterValues { it != null } as Map<String, Any>
            val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
                mapOf("id" to "s", "type" to "custom", "layout" to mapOf("content_blocks" to listOf(block))),
            ) ?: error("the step did not parse")
            val parsed = step.config.content_blocks?.firstOrNull() ?: error("the block did not parse")
            ai.appdna.sdk.onboarding.ToggleLabelStyle.from(parsed.field_style).summary
        }
    }

    /** flows10 — the REAL [ai.appdna.sdk.onboarding.CalendarMonthModel] the calendar block draws, at each arrow position. */
    private fun runCalendarMonth(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_calendar_month without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val fc = c.optJSONObject("field_config")?.asMap()
            val navs = c.optJSONArray("nav") ?: unsupported("resolve_calendar_month case without nav")
            (0 until navs.length()).map { n -> ai.appdna.sdk.onboarding.CalendarMonthModel.resolve(fc, navs.getInt(n)).summary }.toList()
        }
    }

    /**
     * flows10 — the onboarding host's top chrome on every step, through the REAL flow parser and the REAL
     * [ai.appdna.sdk.onboarding.NavChrome] resolver the host draws from.
     */
    private fun runNavChrome(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_nav_chrome without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val flowJson = cases.getJSONObject(i).optJSONObject("flow") ?: unsupported("resolve_nav_chrome case without flow")
            @Suppress("UNCHECKED_CAST")
            val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest(
                flowJson.optString("id", "f"), flowJson.asMap().filterValues { it != null } as Map<String, Any>,
            )
            flow.steps.mapIndexed { idx, step ->
                ai.appdna.sdk.onboarding.NavChrome.resolve(flow.settings, step, idx, flow.steps.size).summary
            }
        }
    }

    /** The REAL `countdownInitialSeconds` (the countdown block's `target_datetime` reader) at `action.now_ms`. */
    private fun runCountdownInitialSeconds(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("countdown_initial_seconds without cases")
        if (!action.has("now_ms")) unsupported("countdown_initial_seconds without now_ms")
        val nowMs = action.getLong("now_ms")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.onboarding.countdownInitialSeconds(
                targetType = if (c.isNull("target_type")) null else c.optString("target_type"),
                targetDatetime = if (c.isNull("target_datetime")) null else c.optString("target_datetime"),
                durationSeconds = if (c.isNull("duration_seconds")) null else c.getInt("duration_seconds"),
                nowMs = nowMs,
            )
        }
    }

    /** The REAL `formDateBounds` (a form date field's `min_date` / `max_date`) in `action.device_timezone`. */
    private fun runFormDateBounds(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("form_date_bounds without cases")
        val saved = java.util.TimeZone.getDefault()
        action.optString("device_timezone", "").takeIf { it.isNotEmpty() }?.let {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(it))
        }
        try {
            spy.state["results"] = (0 until cases.length()).map { i ->
                val c = cases.getJSONObject(i)
                val (lo, hi) = ai.appdna.sdk.onboarding.formDateBounds(
                    if (c.isNull("min_date")) null else c.optString("min_date"),
                    if (c.isNull("max_date")) null else c.optString("max_date"),
                )
                listOf(lo, hi)
            }
        } finally {
            java.util.TimeZone.setDefault(saved)
        }
    }

    /** The REAL decoder — a sample, a malformed table, or decode(encode(stops)) with the REAL encoder. */
    private fun runDecodePolyline(action: JSONObject, spy: Spy) {
        when {
            action.has("cases") -> {
                val cases = action.getJSONArray("cases")
                spy.state["results"] = (0 until cases.length()).map { i ->
                    val c = cases.getJSONObject(i)
                    points(ai.appdna.sdk.onboarding.MapPolyline.decode(c.getString("encoded")))
                }
            }
            action.has("stops") -> {
                val arr = action.getJSONArray("stops")
                val stops = (0 until arr.length()).map { i ->
                    arr.getJSONArray(i).let { it.getDouble(0) to it.getDouble(1) }
                }
                val encoded = ai.appdna.sdk.onboarding.encodeMapPolyline(stops)
                spy.state["roundtrip_points"] = points(ai.appdna.sdk.onboarding.MapPolyline.decode(encoded))
            }
            action.has("encoded") ->
                spy.state["points"] = points(ai.appdna.sdk.onboarding.MapPolyline.decode(action.getString("encoded")))
            else -> unsupported("decode_polyline without encoded / cases / stops")
        }
    }

    /**
     * The step is built through the REAL override merge (as `map_delegate_route` does), then the
     * REAL plan is computed for the named block — so merge → plan is covered end to end.
     */
    private fun runMapInteractivePlan(action: JSONObject, spy: Spy) {
        val blockId = action.getString("block_id")
        val mapRoutes = sessionData.optJSONObject("host_map_routes")?.let {
            ai.appdna.sdk.onboarding.StepConfigOverride.decodeMapRoutes(jsonValueToKotlin(it))
        }
        val step = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(
            mapOf(
                "type" to "custom", "name" to "m", "analytics_name" to "m", "skip_allowed" to false,
                "config" to jsonValueToKotlin(config ?: error("setup.config missing")),
            ),
        ) ?: error("setup.config did not parse as a step")
        val merged = step.config.applyingOverride(ai.appdna.sdk.onboarding.StepConfigOverride(mapRoutes = mapRoutes))
        val block = merged.content_blocks.orEmpty().firstOrNull { it.id == blockId }
            ?: unsupported("map_interactive_plan: block $blockId not in setup.config")
        val plan = ai.appdna.sdk.onboarding.MapInteractivePlan.compute(block)
        val camera: Map<String, Any?> = when (val c = plan.camera) {
            is ai.appdna.sdk.onboarding.MapInteractivePlan.Camera.Fit -> mapOf("mode" to "fit", "points" to points(c.points))
            is ai.appdna.sdk.onboarding.MapInteractivePlan.Camera.Center ->
                mapOf("mode" to "center", "lat" to c.lat, "lng" to c.lng, "zoom" to c.zoom)
        }
        spy.state["plan"] = mapOf(
            "route" to mapOf("source" to plan.route.source, "points" to points(plan.route.points)),
            "markers" to points(plan.markers),
            "camera" to camera,
        )
    }

    /**
     * The stored answer is seeded into the REAL SessionDataStore and read back through the public
     * `AppDNA.getLocationData`. Always writes `location_data`: Kotlin null for nil, else every key.
     */
    private fun runLocationDataFromAnswer(action: JSONObject, spy: Spy) {
        val fieldId = action.getString("field_id")
        val responses = (sessionData.optJSONObject("responses") ?: JSONObject()).asMap()
            .mapValues { (_, v) -> (v as? Map<*, *>)?.filterValues { it != null } }
            .filterValues { it != null }
            .mapValues { it.value!! }
        ai.appdna.sdk.core.SessionDataStore.initialize(ctx)
        val store = ai.appdna.sdk.core.SessionDataStore.instance!!
        try {
            @Suppress("UNCHECKED_CAST")
            store.setOnboardingResponses(responses as Map<String, Any>)
            // Read it back from the persisted copy, the way a cold start does.
            if (action.optBoolean("relaunch")) store.reloadFromDisk()
            val loc = AppDNA.getLocationData(fieldId)
            val actual: Map<String, Any?>? = loc?.let { locationDataProjection(it) }
            val expected = fixtureJson.getJSONObject("expect").optJSONObject("state_after")?.opt("location_data")
            assertStrictJson("[$fixtureName] location_data", expected, actual, "$")
            spy.state["location_data"] = actual
        } finally {
            store.clearAll()
        }
    }
    /**
     * The stored answer is built by the REAL `LocationAnswer` (a selection first goes through the REAL
     * `parseLocationSuggestion`, the parser both location writers use), stored in the REAL
     * SessionDataStore and read back through `AppDNA.getLocationData`. Both outputs strict.
     */
    /**
     * The dropdown's two lines, through the REAL `LocationAnswer.displayLines`.
     *
     * The case data goes through the REAL `parseLocationSuggestion` first, the same parser the search
     * uses, so it is a server suggestion rather than a hand-built [LocationSuggestion].
     */
    private fun runLocationSuggestionDisplay(action: JSONObject, spy: Spy) {
        val cases = action.getJSONArray("cases")
        val lines = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val suggestion = ai.appdna.sdk.onboarding.parseLocationSuggestion(c.getJSONObject("suggestion"))
            val (title, subtitle) = ai.appdna.sdk.onboarding.LocationAnswer.displayLines(suggestion)
            linkedMapOf<String, Any?>(
                "name" to c.getString("name"),
                "title" to title,
                "subtitle" to subtitle,
            )
        }
        spy.state["lines"] = lines
    }

    private fun runLocationAnswerFromInput(action: JSONObject, spy: Spy) {
        val fieldId = action.getString("field_id")
        val input = action.getJSONObject("input")
        val stored: Any = when (val kind = input.getString("kind")) {
            "typed" -> ai.appdna.sdk.onboarding.LocationAnswer.typed(input.getString("text"))
            "selected" -> ai.appdna.sdk.onboarding.LocationAnswer.selection(
                ai.appdna.sdk.onboarding.parseLocationSuggestion(input.getJSONObject("suggestion")),
                if (input.isNull("typed_query")) null else input.optString("typed_query"),
            )
            // The resolve route's reply, through the REAL parser the tap path uses, then the same
            // selection builder. The provenance id the reply carries must reach the store.
            "resolved" -> {
                val reply = input.optJSONObject("reply") ?: error("input.kind resolved needs input.reply")
                val outcome = ai.appdna.sdk.onboarding.LocationResolve.outcome(200, reply.toString())
                val location = (outcome as? ai.appdna.sdk.onboarding.LocationResolveOutcome.Resolved)?.location
                    ?: throw AssertionError("[$fixtureName] the resolve reply did not parse as resolved: $outcome")
                ai.appdna.sdk.onboarding.LocationAnswer.selection(
                    location,
                    if (input.isNull("typed_query")) null else input.optString("typed_query"),
                )
            }
            else -> unsupported("location_answer_from_input input.kind $kind")
        }
        val stateAfter = fixtureJson.getJSONObject("expect").optJSONObject("state_after")
        assertStrictJson("[$fixtureName] stored_answer", stateAfter?.opt("stored_answer"), stored, "$")
        spy.state["stored_answer"] = stored

        ai.appdna.sdk.core.SessionDataStore.initialize(ctx)
        val store = ai.appdna.sdk.core.SessionDataStore.instance!!
        try {
            store.setOnboardingResponses(mapOf("step_location" to mapOf(fieldId to stored)))
            // Read it back from the persisted copy, the way a cold start does.
            if (action.optBoolean("relaunch")) store.reloadFromDisk()
            val loc = AppDNA.getLocationData(fieldId)
            val actual: Map<String, Any?>? = loc?.let { locationDataProjection(it) }
            assertStrictJson("[$fixtureName] location_data", stateAfter?.opt("location_data"), actual, "$")
            spy.state["location_data"] = actual
        } finally {
            store.clearAll()
        }
    }

    /**
     * `getLocationData`'s result as the location kinds assert it: every key, absent ones as null — and
     * the provenance ids (`mapbox_id`, `place_id`) ONLY when the answer carries them, so every fixture
     * written before the ids existed keeps its exact shape on both platforms.
     */
    private fun locationDataProjection(it: ai.appdna.sdk.onboarding.LocationData): Map<String, Any?> =
        linkedMapOf<String, Any?>(
            "formatted_address" to it.formatted_address,
            "city" to it.city,
            "state" to it.state,
            "state_code" to it.state_code,
            "country" to it.country,
            "country_code" to it.country_code,
            "latitude" to it.latitude,
            "longitude" to it.longitude,
            "timezone" to it.timezone,
            "timezone_offset" to it.timezone_offset,
            "postal_code" to it.postal_code,
            "raw_query" to it.raw_query,
        ).apply {
            it.mapbox_id?.let { v -> put("mapbox_id", v) }
            it.place_id?.let { v -> put("place_id", v) }
        }

    /**
     * `location_resolve_request` — REAL: `LocationSuggestionSearch`, the ONE holder the form-step
     * Location field and the `input_location` block bind to, with `LocationSearchSettings` resolving the
     * authored settings (the block resolver, default Min characters 3), `decodeLocationSuggestions`
     * decoding the stubbed list, `resolveRequest` building the body and `LocationResolve.outcome` parsing
     * the stubbed reply. Only the socket and the clock are replaced (`LocationSearchRig`).
     *
     * Each leg runs its script on a fresh rig; every checkpoint's observables are asserted strictly here,
     * and recorded under `checkpoints["<leg>/<name>"]`. The `echo` op delivers what SwiftUI's `.onChange`
     * sends after a programmatic set (only when the text changed since the last delivery); a Compose
     * field never sends one, and a leg without the op is that shape.
     */
    private fun runLocationResolveRequest(action: JSONObject, spy: Spy) {
        val legs = action.optJSONArray("legs")?.takeIf { it.length() > 0 }
            ?: unsupported("location_resolve_request without action.legs")
        val settings = ai.appdna.sdk.onboarding.LocationSearchSettings.from(
            action.optJSONObject("settings")?.asMap(),
            defaultMinChars = 3,
        )
        val autocompleteJson = action.optJSONObject("autocomplete") ?: JSONObject()
        val autocomplete = autocompleteJson.keys().asSequence().associateWith { autocompleteJson.getJSONArray(it) }
        val expected = fixtureJson.getJSONObject("expect").optJSONObject("state_after")?.optJSONObject("checkpoints")
            ?: error("location_resolve_request needs expect.state_after.checkpoints")
        val actualCheckpoints = linkedMapOf<String, Any?>()

        for (l in 0 until legs.length()) {
            val leg = legs.getJSONObject(l)
            val legName = leg.getString("name")
            val script = leg.getJSONArray("script")
            val initial: Any? = if (leg.has("stored_answer")) jsonToStored(leg.opt("stored_answer")) else null
            val rig = ai.appdna.sdk.onboarding.LocationSearchRig(settings, initial, autocomplete)
            for (i in 0 until script.length()) {
                val op = script.getJSONObject(i)
                when (val name = op.getString("op")) {
                    "type" ->
                        if (op.has("composing")) rig.typeComposing(op.getString("text"), op.getBoolean("composing"))
                        else rig.type(op.getString("text"))
                    // The input method commits the composition without changing the text.
                    "commit" -> rig.commit()
                    // The caret moves without typing: the same text, a new selection.
                    "move_caret" -> rig.moveCaret()
                    // The input method sets or clears a composing span without changing the text.
                    "composition" -> rig.compositionOnly(op.getBoolean("composing"))
                    "echo" -> rig.echo()
                    "advance_clock_ms" -> rig.advance(op.getLong("ms"))
                    "tap" -> rig.tap(op.optInt("index", 0))
                    "resolve_reply" ->
                        if (op.optBoolean("network_error")) rig.replyNetworkError()
                        else rig.reply(op.getInt("status"), op.opt("body"))
                    // The field leaves the composition (the step advanced): what `onDispose` and the
                    // step's settlement both run.
                    "detach" -> rig.holder.detach()
                    // The user leaves the field (focus lost).
                    "editing_ended" -> rig.holder.editingEnded()
                    "store_answer" -> rig.storeFromOutside(jsonToStored(op.opt("value")))
                    "checkpoint" -> {
                        val key = "$legName/${op.getString("name")}"
                        val exp = expected.optJSONObject(key)
                            ?: throw AssertionError("[$fixtureName] checkpoint '$key' has no expectation")
                        val actual = linkedMapOf<String, Any?>()
                        for (k in exp.keys()) {
                            val value = observeLocationRig(rig, k)
                            actual[k] = value
                            assertStrictJson("[$fixtureName] checkpoint '$key'.$k", exp.opt(k), value, "$")
                        }
                        actualCheckpoints[key] = actual
                    }
                    else -> unsupported("location_resolve_request op '$name'")
                }
            }
        }
        for (key in expected.keys()) {
            assertTrue("[$fixtureName] checkpoint '$key' was never reached", actualCheckpoints.containsKey(key))
        }
        spy.state["checkpoints"] = actualCheckpoints
    }

    /** The observables a checkpoint may name; an unknown one is a driver hole, so it fails. */
    private fun observeLocationRig(rig: ai.appdna.sdk.onboarding.LocationSearchRig, key: String): Any? {
        val holder = rig.holder
        return when (key) {
            "field_text" -> holder.text
            "dropdown_open" -> holder.isDropdownOpen
            "suggestions" -> holder.results.size
            "resolving" -> holder.isResolving
            "stored_answer" -> rig.stored
            "autocomplete_queries" -> rig.autocompleteQueries
            "autocomplete_calls" -> rig.autocompleteQueries.size
            "resolve_bodies" -> rig.resolveBodies.toList()
            // What the two location composables read to draw Google's logo: under a Google list, and
            // beside a field whose answer came from Google.
            "list_google_logo" -> holder.showsGoogleLogo
            "field_google_attribution" -> ai.appdna.sdk.onboarding.LocationAnswer.carriesPlaceId(rig.stored)
            // Every typed text the field stored, in order: a Google line must never be one of them.
            "stored_texts" -> rig.storedTexts.toList()
            "stored_raw_query" -> (rig.stored as? Map<*, *>)?.get("raw_query")
            // How many times the field's undo history was dropped: every text the holder set, and every
            // first edit of Google's line that set none.
            "field_history_resets" -> holder.textSets
            else -> unsupported("location_resolve_request observable '$key'")
        }
    }

    /**
     * `location_field_text` — REAL: the same holder, built with the stored answer (`seed: construction`,
     * a re-entered step or a rotation) or told about it after construction (`seed: after_construction`,
     * `FormStep` filling its values after the field's first composition); its `text` is what both
     * composables show.
     */
    private fun runLocationFieldText(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases")?.takeIf { it.length() > 0 }
            ?: unsupported("location_field_text without action.cases")
        val settings = ai.appdna.sdk.onboarding.LocationSearchSettings.from(null as Map<String, Any?>?, defaultMinChars = 3)
        val results = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val answer = jsonToStored(c.opt("stored_answer"))
            val rig = when (val seed = c.optString("seed", "construction")) {
                "construction" -> ai.appdna.sdk.onboarding.LocationSearchRig(settings, answer)
                "after_construction" -> ai.appdna.sdk.onboarding.LocationSearchRig(settings, null).also {
                    it.storeFromOutside(answer)
                }
                else -> unsupported("location_field_text seed '$seed'")
            }
            linkedMapOf<String, Any?>("name" to c.getString("name"), "field_text" to rig.holder.text)
        }
        spy.state["results"] = results
    }

    /** `action.cases` as plain maps (JSON null → null), for the drivers that live beside the code they drive. */
    @Suppress("UNCHECKED_CAST")
    private fun casesOf(action: JSONObject): List<Map<String, Any?>> =
        (action.optJSONArray("cases")?.takeIf { it.length() > 0 } ?: unsupported("${action.optString("kind")} without action.cases"))
            .asList().map { it as Map<String, Any?> }

    /** `location_field_attribution` — REAL `LocationAnswer.carriesPlaceId` per case. */
    @Suppress("UNCHECKED_CAST")
    private fun runLocationFieldAttribution(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases")?.takeIf { it.length() > 0 }
            ?: unsupported("location_field_attribution without action.cases")
        spy.state["results"] = ai.appdna.sdk.onboarding.GoogleAttributionFixtureDrivers
            .locationFieldAttribution(cases.asList().map { it as Map<String, Any?> })
    }

    /** `google_attribution_backdrop` — the REAL backdrop rules over steps the SDK's parser built. */
    @Suppress("UNCHECKED_CAST")
    private fun runGoogleAttributionBackdrop(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases")?.takeIf { it.length() > 0 }
            ?: unsupported("google_attribution_backdrop without action.cases")
        spy.state["results"] = ai.appdna.sdk.onboarding.GoogleAttributionFixtureDrivers
            .googleAttributionBackdrop(cases.asList().map { it as Map<String, Any?> })
    }

    /** `status_bar_scrim` — the REAL flow parser, then the REAL [ai.appdna.sdk.onboarding.StatusBarScrim] rule on its first step. */
    @Suppress("UNCHECKED_CAST")
    private fun runStatusBarScrim(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases")?.takeIf { it.length() > 0 } ?: unsupported("status_bar_shade without action.cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest("f", c.getJSONObject("flow").asMap().filterValues { it != null } as Map<String, Any>)
            val step = flow.steps.first()
            mapOf(
                "name" to c.getString("name"),
                "shows" to ai.appdna.sdk.onboarding.StatusBarScrim.shows(
                    authored = flow.settings.status_bar_scrim,
                    background = step.config.background,
                    isChat = step.type == ai.appdna.sdk.onboarding.OnboardingStep.StepType.INTERACTIVE_CHAT,
                    chatBackground = step.config.chat_config?.style?.background_color,
                    themeBackground = androidx.compose.ui.graphics.Color.White,
                ),
            )
        }
    }

    /** Runs [body] with the phone in the case's `device_zone` and the app in its `app_zone`, then puts both back. */
    private fun <T> withZones(c: JSONObject, body: (Long) -> T): T {
        val savedDefault = java.util.TimeZone.getDefault()
        val savedApp = ai.appdna.sdk.AppDNA.appTimeZoneId
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone(c.getString("device_zone")))
            ai.appdna.sdk.AppDNA.appTimeZoneId = c.getString("app_zone")
            return body(ai.appdna.sdk.core.IsoInstant.parseEpochMs(c.getString("now"))!!)
        } finally {
            java.util.TimeZone.setDefault(savedDefault)
            ai.appdna.sdk.AppDNA.appTimeZoneId = savedApp
        }
    }

    /** The themed wheel's date rules, through the REAL model. */
    private fun runDateWheel(action: JSONObject, spy: Spy) {
        val m = ai.appdna.sdk.onboarding.DateWheelModel
        fun ymd(s: String) = s.split("-").let { ai.appdna.sdk.onboarding.DateWheelModel.Ymd(it[0].toInt(), it[1].toInt(), it[2].toInt()) }
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_date_wheel without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            when (c.getString("op")) {
                // An authored highlight colour draws a number wheel's band at the wheel band opacity (iOS: `DateWheelBand`).
                "number_band" -> ai.appdna.sdk.onboarding.WheelBand.OPACITY
                "columns" -> m.dateColumns(java.util.Locale.forLanguageTag(c.getString("locale")))
                "days" -> m.daysInMonth(c.getInt("year"), c.getInt("month"))
                "clamp" -> {
                    val r = m.clamp(ai.appdna.sdk.onboarding.DateWheelModel.Ymd(c.getInt("year"), c.getInt("month"), c.getInt("day")), c.optString("min").takeIf { it.isNotEmpty() }?.let(::ymd), c.optString("max").takeIf { it.isNotEmpty() }?.let(::ymd))
                    String.format(java.util.Locale.US, "%04d-%02d-%02d", r.year, r.month, r.day)
                }
                // The wheel keeps the picked parts, so a store reads no clock; the zone matters only to a read of an older instant.
                "store" -> m.answer(c.getString("mode"), ai.appdna.sdk.onboarding.DateWheelModel.Ymd(c.getInt("year"), c.getInt("month"), c.getInt("day")), c.optInt("hour"), c.optInt("minute"), java.util.TimeZone.getTimeZone(c.getString("zone")))
                // A date is drawn in the case's locale (the device's in the app), en_US when the case names none.
                "display" -> ai.appdna.sdk.onboarding.AnswerTime.display(c.getString("text"), java.util.TimeZone.getTimeZone(c.getString("zone")),
                    ai.appdna.sdk.core.IsoInstant.parseEpochMs(c.getString("now")) ?: System.currentTimeMillis(),
                    java.util.Locale.forLanguageTag(c.optString("locale", "en_US").replace('_', '-')))
                "form_read" -> m.readFormAnswer(c.getString("saved"), c.getString("mode"), java.util.TimeZone.getTimeZone(c.getString("zone")))?.let {
                    val (y, mo, d) = Triple(it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH))
                    val (h, mi) = it.get(java.util.Calendar.HOUR_OF_DAY) to it.get(java.util.Calendar.MINUTE)
                    when (c.getString("mode")) {
                        "date" -> String.format(java.util.Locale.US, "%04d-%02d-%02d", y, mo, d)
                        "time" -> String.format(java.util.Locale.US, "%02d:%02d", h, mi)
                        else -> String.format(java.util.Locale.US, "%04d-%02d-%02d %02d:%02d", y, mo, d, h, mi)
                    }
                }
                "read_time" -> m.readAnswer(c.getString("saved"), java.util.TimeZone.getTimeZone(c.getString("zone")))?.let {
                    String.format(java.util.Locale.US, "%04d-%02d-%02d %02d:%02d", it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1,
                        it.get(java.util.Calendar.DAY_OF_MONTH), it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE))
                }
                // Where an unset wheel opens, through the model the renderer seeds its drums from.
                "unset_opening" -> m.unsetOpening(ai.appdna.sdk.core.IsoInstant.parseEpochMs(c.getString("now"))!!, java.util.TimeZone.getTimeZone(c.getString("zone"))).let {
                    String.format(java.util.Locale.US, "%04d-%02d-%02d %02d:%02d", it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1,
                        it.get(java.util.Calendar.DAY_OF_MONTH), it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE))
                }
                "read" -> m.readAnswer(c.getString("saved"), java.util.TimeZone.getTimeZone(c.getString("zone")))?.let {
                    String.format(java.util.Locale.US, "%04d-%02d-%02d", it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH))
                }
                // The phone in one zone and the app in another: the zone each date rule picks, through the REAL functions.
                "zone_unset_opening", "zone_today_bounds", "zone_default_seed", "form_step_answer" -> withZones(c) { nowMs ->
                    fun day(y: ai.appdna.sdk.onboarding.DateWheelModel.Ymd?) = y?.let { String.format(java.util.Locale.US, "%04d-%02d-%02d", it.year, it.month, it.day) }
                    fun dayOf(cal: java.util.Calendar) = String.format(java.util.Locale.US, "%04d-%02d-%02d", cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH))
                    when (c.getString("op")) {
                        "zone_unset_opening" -> m.unsetOpening(nowMs, m.wheelZone(c.getString("mode"))).let {
                            dayOf(it) + String.format(java.util.Locale.US, " %02d:%02d", it.get(java.util.Calendar.HOUR_OF_DAY), it.get(java.util.Calendar.MINUTE))
                        }
                        "zone_today_bounds" -> m.bounds(null, null, c.optBoolean("allow_past", true), c.optBoolean("allow_future", true), m.wheelZone(c.getString("mode")), nowMs)
                            .let { (lo, hi) -> listOf(day(lo), day(hi)) }
                        "zone_default_seed" -> ai.appdna.sdk.onboarding.parseDateWheelSeed(null, c.getString("value"), m.wheelZone(c.getString("mode")), nowMs)?.let(::dayOf)
                        else -> {
                            val (date, time) = c.getString("wall").split(" ")
                            val type = ai.appdna.sdk.onboarding.FormFieldType.valueOf(c.getString("type").uppercase())
                            ai.appdna.sdk.onboarding.formStepDateAnswer(type, date, time, ai.appdna.sdk.onboarding.AnswerTime.zone, nowMs)
                        }
                    }
                }
                // The looping hour and minute drums, through the labels and model the renderer draws its rows from.
                "cyclic_rows", "cyclic_layout", "cyclic_recentre" -> {
                    val cw = ai.appdna.sdk.onboarding.CyclicWheel
                    val column = c.getString("column")
                    val is24 = c.optInt("hour_cycle", 24) == 24
                    val labels = if (column == "hour") m.hourLabels(is24) else cw.timeLabels(column)
                    when (c.getString("op")) {
                        "cyclic_layout" -> listOf(labels.size, cw.cycles(labels.size), cw.rowCount(labels.size))
                        "cyclic_recentre" -> cw.recentred(c.getInt("row"), labels.size)
                        else -> {
                            val value = if (column == "minute") c.getInt("minute") else m.hourIndex(c.getInt("hour"), is24)
                            val opening = cw.middleRow(value, labels.size)
                            val radius = c.optInt("radius", 3)
                            (opening - radius..opening + radius).map { labels[cw.valueIndex(it, labels.size)] }
                        }
                    }
                }
                // Which columns loop, and the rows a looping day or month drum draws round a date.
                "cyclic_column" -> ai.appdna.sdk.onboarding.CyclicWheel.isCyclic(c.getString("column"))
                "cyclic_date_rows" -> {
                    val cw = ai.appdna.sdk.onboarding.CyclicWheel
                    val y = c.getInt("year"); val mo = c.getInt("month"); val d = c.getInt("day"); val radius = c.optInt("radius", 3)
                    when (c.getString("column")) {
                        "day" -> cw.rowsAround((1..m.daysInMonth(y, mo)).map { m.dayLabel(it) }, d - 1, radius)
                        "month" -> cw.rowsAround(java.text.DateFormatSymbols.getInstance(java.util.Locale.US).shortMonths.take(12), mo - 1, radius)
                        else -> unsupported("cyclic_date_rows column")
                    }
                }
                else -> unsupported("resolve_date_wheel op")
            }
        }
    }

    /** The gap a step's block column leaves above each block: the renderer's own `StepBlockGap.above`. */
    private fun runStepBlockGap(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_step_block_gap without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val types = cases.getJSONObject(i).getJSONArray("types")
            (0 until types.length()).map { j -> ai.appdna.sdk.onboarding.StepBlockGap.above(isFirst = j == 0, type = types.getString(j)).toInt() }
        }
    }

    /** A select option's markdown title through the REAL step parser and the run-colour rule. */
    private fun runOptionLabelMarkdown(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_option_label_markdown without cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val blockJson = c.optJSONObject("block") ?: unsupported("resolve_option_label_markdown case without block")
            // jsonToMap keeps nested arrays as JSONArray; the step parser reads a List.
            val block = jsonToMap(blockJson).toMutableMap<String, Any>().also { it["field_options"] = blockJson.getJSONArray("field_options").asList() }
            val step = mapOf("id" to "fixture_step", "type" to "custom", "content_blocks" to listOf(block))
            val option = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseStepForTest(step)
                ?.config?.content_blocks?.firstOrNull()?.field_options?.firstOrNull()
                ?: throw AssertionError("[resolve_option_label_markdown] the option was dropped")
            val markdown = option.label_markdown.orEmpty()
            val target = markdown.substringAfter("](").substringBefore(")")
            mapOf("label" to option.label, "label_markdown" to markdown, "color_hex" to (ai.appdna.sdk.onboarding.MarkdownColorRun.hex(target) ?: ""))
        }
    }

    /** `markdown_links` — the links the REAL rich-text parser draws. */
    @Suppress("UNCHECKED_CAST")
    private fun runMarkdownLinks(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases")?.takeIf { it.length() > 0 }
            ?: unsupported("markdown_links without action.cases")
        spy.state["results"] = ai.appdna.sdk.onboarding.GoogleAttributionFixtureDrivers
            .markdownLinks(cases.asList().map { it as Map<String, Any?> })
    }

    /** `onboarding_google_credit` — REAL `GoogleCredit` over a step the SDK's parser built. */
    @Suppress("UNCHECKED_CAST")
    private fun runOnboardingGoogleCredit(action: JSONObject, spy: Spy) {
        val step = config?.optJSONObject("step") ?: unsupported("onboarding_google_credit without setup.config.step")
        val state = ai.appdna.sdk.onboarding.GoogleAttributionFixtureDrivers.onboardingGoogleCredit(
            stepJson = step.asMap(),
            session = sessionData.asMap(),
            action = action.asMap(),
        )
        spy.state.putAll(state)
    }

    /** A fixture's stored answer → what a location field holds: a String, a Map, or null. */
    private fun jsonToStored(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> v.asMap()
        else -> v
    }

    /** `StepAdvanceResult.isExplicitBridgeDecision` / `bridgeSkipTarget` per case — the wrappers' one rule. */
    private fun runBridgeStepAdvanceReply(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("bridge_step_advance_reply without action.cases")
        spy.state["decisions"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val reply: Any? = when (val r = c.opt("reply")) {
                null, JSONObject.NULL -> null
                is JSONObject -> r.asMap()
                else -> r
            }
            mapOf(
                "explicit" to StepAdvanceResult.isExplicitBridgeDecision(reply),
                "skip_target" to StepAdvanceResult.bridgeSkipTarget(reply),
            )
        }
        // what a `complete` / `completeWithDeepLink` reply decodes to (null when it is neither).
        spy.state["completions"] = (0 until cases.length()).map { i ->
            val reply: Any? = (cases.getJSONObject(i).opt("reply") as? JSONObject)?.asMap()
            when (val r = StepAdvanceResult.bridgeCompletion(reply)) {
                is StepAdvanceResult.Complete -> mapOf("type" to "complete", "url" to null)
                is StepAdvanceResult.CompleteWithDeepLink -> mapOf("type" to "completeWithDeepLink", "url" to r.url)
                else -> null
            }
        }
    }

    /** REAL `AuthSecretRedactor.isAuthStep` / `redact`, the map every sink but the host's hook receives. */
    private fun runAuthStepRedaction(action: JSONObject, spy: Spy) {
        val flow = flowFromSetup()
        val cases = action.optJSONArray("cases") ?: unsupported("auth_step_redaction without action.cases")
        val auth = mutableListOf<Any?>()
        val redacted = mutableListOf<Any?>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val step = flow.steps.firstOrNull { it.id == c.optString("step_id") }
                ?: unsupported("no step ${c.optString("step_id")}")
            val data = (c.optJSONObject("data") ?: JSONObject()).asMap().filterValues { it != null }.mapValues { it.value!! }
            auth += ai.appdna.sdk.onboarding.AuthSecretRedactor.isAuthStep(step)
            redacted += ai.appdna.sdk.onboarding.AuthSecretRedactor.redact(data, step)
        }
        spy.state["auth_steps"] = auth
        spy.state["redacted"] = redacted
    }

    /** REAL `SignInTestMode`: the refusals and the answers, plus the real settings parse. */
    /** REAL `AuthActionPolicy.refusedWithoutDelegate`, the renderer's no-delegate gates. */
    private fun runNoDelegateRefusal(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("no_delegate_refusal without action.cases")
        spy.state["refused"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            ai.appdna.sdk.onboarding.AuthActionPolicy.refusedWithoutDelegate(
                c.getString("action"), c.optStringOrNull("provider"), c.optBoolean("step_has_webhook", false),
            )
        }
    }

    private fun runSignInTestMode(action: JSONObject, spy: Spy) {
        // The REAL flow parser: the setting lives in the flow's `settings`, which `flowFromSetup` does not read.
        @Suppress("UNCHECKED_CAST")
        val flow = ai.appdna.sdk.onboarding.OnboardingConfigParser.parseFlowForTest(
            config?.optString("id", "f") ?: "f",
            (plainJson(config ?: unsupported("sign_in_test_mode without setup.config")) as Map<String, Any>),
        )
        val step = flow.steps.first()
        spy.state["parsed"] = flow.settings.sign_in_test_mode
        val cases = action.getJSONArray("cases")
        spy.state["active"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val env = if (c.getString("environment") == "sandbox") Environment.SANDBOX else Environment.PRODUCTION
            val setting = if (c.isNull("setting")) null else c.getBoolean("setting")
            ai.appdna.sdk.onboarding.SignInTestMode.isActive(setting, env, c.optStringOrNull("api_key"))
        }
        val presses = action.getJSONArray("presses")
        spy.state["answers"] = (0 until presses.length()).map { i ->
            val c = presses.getJSONObject(i)
            val a = c.getString("action")
            when {
                a !in ai.appdna.sdk.onboarding.SignInTestMode.ACTIONS -> "not_answered"
                ai.appdna.sdk.onboarding.SignInTestMode.ignores(a, c.optStringOrNull("provider")) -> "ignored"
                else -> ai.appdna.sdk.onboarding.stepAdvanceResultName(
                    ai.appdna.sdk.onboarding.SignInTestMode.answer(step, c.optStringOrNull("button"), a),
                )
            }
        }
    }

    /** REAL `StepAutoAdvance.delaySeconds(step)` / `tapAnywhereAdvances`, the flow host's two questions. */
    private fun runStepSelfAdvance(action: JSONObject, spy: Spy) {
        val flow = flowFromSetup()
        val cases = action.optJSONArray("cases") ?: unsupported("step_self_advance without action.cases")
        val steps = (0 until cases.length()).map { i ->
            val id = cases.getJSONObject(i).getString("step_id")
            flow.steps.firstOrNull { it.id == id } ?: unsupported("no step $id")
        }
        spy.state["delays"] = steps.map { ai.appdna.sdk.onboarding.StepAutoAdvance.delaySeconds(it) }
        spy.state["taps"] = steps.map { ai.appdna.sdk.onboarding.StepAutoAdvance.tapAnywhereAdvances(it) }
    }

    /** REAL `AuthAdvanceGuard`: the delegate interface's own default answer is the `unhandled` case. */
    private fun runAuthUnhandledDecision(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("auth_unhandled_decision without action.cases")
        val silentHost = object : ai.appdna.sdk.onboarding.AppDNAOnboardingDelegate {}
        spy.state["results"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            val answer = when (c.getString("answer")) {
                "unhandled" -> kotlinx.coroutines.runBlocking { silentHost.onBeforeStepAdvance("f", "s", 0, "custom", emptyMap(), null) }
                "proceed" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Proceed
                "block" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Block("no")
                "complete" -> ai.appdna.sdk.onboarding.StepAdvanceResult.Complete
                else -> unsupported("answer ${c.getString("answer")}")
            }
            ai.appdna.sdk.onboarding.stepAdvanceResultName(
                ai.appdna.sdk.onboarding.AuthAdvanceGuard.resolve(answer, c.optStringOrNull("action")),
            )
        }
    }

    /** REAL `ForgotPasswordStep.target` → `targetIndex`, the renderer's and the flow host's calls. */
    private fun runForgotPasswordTarget(action: JSONObject, spy: Spy) {
        val flow = flowFromSetup()
        val cases = action.optJSONArray("cases") ?: unsupported("forgot_password_target without action.cases")
        val currentIndex = flow.steps.indexOfFirst { it.id == action.optString("step_id") }.coerceAtLeast(0)
        spy.state["target_step_ids"] = (0 until cases.length()).map { i ->
            val value = cases.getJSONObject(i).optStringOrNull("action_value")
            ai.appdna.sdk.onboarding.ForgotPasswordStep.target(value)?.let { target ->
                ai.appdna.sdk.onboarding.ForgotPasswordStep.targetIndex(
                    mapOf("action" to "reset_password", ai.appdna.sdk.onboarding.ForgotPasswordStep.KEY to target),
                    flow, currentIndex,
                )?.let { flow.steps[it].id }
            }
        }
    }

    /**
     * REAL `SignInRequest.submission` (what the renderer hands up) → `isRequest` → `decide`, the calls the
     * flow host makes for a `sign_in` press, with the host's answer and the delegate's presence scripted per case.
     */
    private fun runSignInDecision(action: JSONObject, spy: Spy) {
        val flow = flowFromSetup()
        val cases = action.optJSONArray("cases") ?: unsupported("sign_in_decision without action.cases")
        val stepId = action.optString("step_id")
        val currentIndex = flow.steps.indexOfFirst { it.id == stepId }
        if (currentIndex < 0) unsupported("sign_in_decision: no step '$stepId'")
        val outcomes = mutableListOf<Any?>()
        val targets = mutableListOf<Any?>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val submitted = ai.appdna.sdk.onboarding.SignInRequest.submission(c.optStringOrNull("action_value"), "btn_have_account")
            assertTrue("a sign_in submission must be recognised", ai.appdna.sdk.onboarding.SignInRequest.isRequest(submitted))
            val outcome = ai.appdna.sdk.onboarding.SignInRequest.decide(
                hostHandled = c.optBoolean("host_handled", false),
                hasDelegate = c.optBoolean("has_delegate", false),
                actionValue = submitted[ai.appdna.sdk.onboarding.SignInRequest.TARGET_KEY] as? String,
                flow = flow,
                currentIndex = currentIndex,
            )
            outcomes.add(outcome.name)
            targets.add((outcome as? ai.appdna.sdk.onboarding.SignInRequest.Outcome.Step)?.let { flow.steps[it.index].id })
        }
        spy.state["outcomes"] = outcomes
        spy.state["target_step_ids"] = targets
    }

    /** REAL `SignInRequest.decodeBridgeReply`, the one decoder the Flutter and RN bridges call. */
    private fun runDecodeSignInReply(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("decode_sign_in_reply without action.cases")
        spy.state["results"] = (0 until cases.length()).map { i ->
            ai.appdna.sdk.onboarding.SignInRequest.decodeBridgeReply(cases.getJSONObject(i).opt("reply"))
        }
    }

    // ---------------------------------------------------------------------------------------------
    // push_payload — REAL PushPayloadParser + PushTokenManager
    // ---------------------------------------------------------------------------------------------

    /** FCM delivers every value as a String — that is the wire the parser must survive. */
    private fun fcmData(payload: JSONObject): Map<String, String> = payload.keys().asSequence().associateWith { k ->
        when (val v = payload.get(k)) {
            is JSONObject, is JSONArray -> v.toString()
            // `{{fixture_image_url}}`: a real PNG this runner writes, so the push's image download is exercised
            // (a fixture cannot name a network URL the JVM can reach).
            "{{fixture_image_url}}" -> fixtureImageUrl()
            else -> v.toString()
        }
    }

    private fun fixtureImageUrl(): String {
        val bmp = android.graphics.Bitmap.createBitmap(64, 32, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.MAGENTA)
        val f = java.io.File.createTempFile("fixture-push", ".png")
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        return f.toURI().toString()
    }

    /**
     * Wire the REAL push entry points (`AppDNA.push.*`, `AppDNA.handlePushTap`) to this
     * fixture's pipeline: the PushTokenManager and context they read are injected, the idempotency
     * state is reset (so two fixtures sharing a push_id do not dedup each other), the route sink
     * records where a tap routed, and `deep_link_handled` lands in the same pipeline.
     */
    private fun installPush(p: Pipeline, spy: Spy) {
        AppDNA.push.contextOverride = ctx
        ai.appdna.sdk.integrations.PushIdempotency.resetForTesting()
        AppDNA.push.manager = PushTokenManager(ctx, p.storage, p.tracker, null)
        AppDNA.push.setDelegate(object : AppDNAPushDelegate {
            override fun onPushReceived(notification: PushPayload, inForeground: Boolean) {
                spy.delegateCalls.add("onPushReceived" to pushArgs(notification))
            }
            override fun onPushTapped(notification: PushPayload, actionId: String?) {
                spy.delegateCalls.add("onPushTapped" to pushArgs(notification) + ("actionId" to actionId))
            }
        })
        ai.appdna.sdk.integrations.PushTapRouter.routeSink = { type, value ->
            spy.state["routed"] = mapOf("type" to type, "value" to value)
        }
        AppDNA.deepLinks.track = { name, props -> p.tracker.track(name, props) }
        AppDNA.deepLinks.setDelegate(object : AppDNADeepLinkDelegate {
            override fun onDeepLinkReceived(url: String, params: Map<String, String>) {
                spy.delegateCalls.add("onDeepLinkReceived" to mapOf("url" to url, "params" to params))
            }
        })
    }

    private fun pushArgs(n: PushPayload): Map<String, Any?> = mapOf(
        "pushId" to n.pushId,
        "actions" to n.actions.map { b ->
            buildMap<String, Any?> {
                put("id", b.id)
                put("label", b.label)
                put("action_type", b.type)
                b.value?.let { put("action_value", it) }
            }
        },
    )

    private fun notificationPosted(): Boolean {
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        return shadowOf(nm).allNotifications.isNotEmpty()
    }

    /** The REAL classifier every entry point gates on. */
    private fun runClassifyPush(action: JSONObject, spy: Spy) {
        spy.state["is_appdna"] = AppDNA.push.isAppDNAMessage(fcmData(action.getJSONObject("payload")))
    }

    /**
     * Each payload posted through the REAL `AppDNANotificationPoster.post` (the path
     * AppDNAMessagingService and `AppDNA.push.handleMessage` display through), then the channels read back
     * from Robolectric's NotificationManager. `setup.bundled_sounds` stands in for the app's `res/raw`.
     */
    private fun runPostPushNotification(action: JSONObject, spy: Spy) {
        val bundled = (setup.optJSONArray("bundled_sounds") ?: JSONArray()).let { a -> (0 until a.length()).map { a.getString(it) } }
        ai.appdna.sdk.integrations.PushSoundChannels.rawResourceId = { _, key ->
            bundled.indexOf(key).let { if (it < 0) 0 else 0x7f0f0001 + it }
        }
        val payloads = action.optJSONArray("payloads") ?: unsupported("post_push_notification without action.payloads")
        // The FCM notification block's title / body (a server-built data map carries neither), when the fixture gives one.
        val notif = action.optJSONObject("notification")
        var last: Map<String, String>? = null
        for (i in 0 until payloads.length()) {
            val data = fcmData(payloads.getJSONObject(i))
            ai.appdna.sdk.integrations.AppDNANotificationPoster.post(ctx, data, notif?.optStringOrNull("title"), notif?.optStringOrNull("body"))
            last = data
        }
        idle()
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val posted = shadowOf(nm).getNotification(ai.appdna.sdk.integrations.AppDNANotificationPoster.notificationId(last!!))
            ?: unsupported("the last payload posted no notification")
        fun importance(i: Int) = when (i) {
            android.app.NotificationManager.IMPORTANCE_HIGH -> "high"
            android.app.NotificationManager.IMPORTANCE_DEFAULT -> "default"
            android.app.NotificationManager.IMPORTANCE_LOW -> "low"
            android.app.NotificationManager.IMPORTANCE_MIN -> "min"
            else -> "other:$i"
        }
        val channel = nm.getNotificationChannel(posted.channelId) ?: unsupported("no channel ${posted.channelId}")
        spy.state["channel_id"] = posted.channelId
        spy.state["channel_importance"] = importance(channel.importance)
        spy.state["channel_name"] = channel.name?.toString()
        spy.state["channel_description"] = channel.description
        // The group the last channel was filed under, and every channel the SDK created with its group (null = none), by
        // id — a list, so an unexpected extra channel fails (an object is compared on the fixture's keys only).
        spy.state["channel_group"] = channel.group
        spy.state["channel_groups"] = nm.notificationChannels.sortedBy { it.id }.map { mapOf("id" to it.id, "group" to it.group) }
        // The channel GROUPS that exist afterwards, by id. A channel's `group` is only a string on Robolectric — it
        // does not prove the group was created — so the groups are read from the NotificationManager itself.
        spy.state["channel_groups_created"] = nm.notificationChannelGroups.map { it.id }.sorted()
        spy.state["default_channel"] = nm.getNotificationChannel(ai.appdna.sdk.integrations.AppDNAMessagingService.DEFAULT_CHANNEL_ID)?.let {
            mapOf("importance" to importance(it.importance), "name" to it.name?.toString(), "description" to it.description)
        }
    }

    private fun runReceivePush(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val data = fcmData(action.getJSONObject("payload"))

        when (val via = action.optStringOrNull("via")) {
            // The host-forwarded entry point: marker-gated, tracks delivery with the
            // delivery_id, fires onPushReceived, NEVER posts a notification.
            "handleMessageData" -> {
                installPush(p, spy)
                // The host's display opt-in (false unless the fixture asks; it is stored, so set every time).
                AppDNA.push.setSdkDisplaysForwardedMessages(
                    setup.optBoolean("sdk_displays_forwarded_messages", false),
                )
                spy.state["returned"] = AppDNA.push.handleMessageData(data)
                idle()
                spy.state["notification_posted"] = notificationPosted()
            }
            // the SDK's OWN service, as FCM hands it a data-only message (foreground or background: a
            // data-only message always reaches the service). The REAL AppDNAMessagingService.onMessageReceived.
            "service" -> {
                installPush(p, spy)
                val launcher = android.content.ComponentName(ctx.packageName, "${ctx.packageName}.FixtureLauncher")
                shadowOf(ctx.packageManager).addActivityIfNotPresent(launcher)
                shadowOf(ctx.packageManager).addIntentFilterForActivity(
                    launcher,
                    android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) },
                )
                val service = org.robolectric.Robolectric.setupService(ai.appdna.sdk.integrations.AppDNAMessagingService::class.java)
                service.onMessageReceived(com.google.firebase.messaging.RemoteMessage.Builder("fixture@fcm").setData(data).build())
                idle()
                spy.state["notification_posted"] = notificationPosted()
                val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
                shadowOf(nm).allNotifications.lastOrNull()?.let { n ->
                    spy.state["posted_title"] = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString()
                    spy.state["posted_body"] = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString()
                    // The rich image: the expanded big picture and the collapsed thumbnail.
                    spy.state["posted_big_picture"] = n.extras.get(android.app.Notification.EXTRA_PICTURE) != null
                    spy.state["posted_thumbnail"] = n.getLargeIcon() != null
                }
            }
            null -> {
                // No `via`: the fixture pins only the PARSER (the raw FCM RemoteMessage through the
                // service is not drivable on the JVM), so it needs no marker.
                val parsed = PushPayloadParser.buildPayload(data) // REAL parse
                val pushManager = PushTokenManager(ctx, p.storage, p.tracker, null)
                pushManager.trackDelivered(parsed.pushId) // REAL push_delivered emit
                spy.delegateCalls.add("onPushReceived" to pushArgs(parsed))
                spy.state["registered_action_button_count"] = parsed.actions.size
            }
            else -> unsupported("receive_push via=$via")
        }
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /** The REAL `AppDNA.push.handleTapData`: tracking, the delegate and routing are outputs. */
    private fun runTapPush(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        installPush(p, spy)
        val data = fcmData(action.getJSONObject("payload"))
        spy.state["returned"] = AppDNA.push.handleTapData(data, action.optStringOrNull("action_id"))
        idle()
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /**
     * A push swiped away, through the REAL `PushDismissReceiver`.
     *
     * The receiver is what the SYSTEM invokes on the delete intent the notification carries, so
     * driving it with the same intent shape is the closest a JVM test gets to the swipe itself.
     * Reconstructing its `buildMap` in the test instead would have passed just as happily against
     * the version that dropped `delivery_id` — a test that re-implements the thing under test can
     * only ever agree with it.
     *
     * `taps_emitted` is the CONTROL: a dismissal must not also look like an open, because the two
     * are opposite signals in the same campaign funnel.
     */
    private fun runDismissPush(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        installPush(p, spy)
        val cases = action.optJSONArray("cases") ?: unsupported("dismiss_push without cases")
        /*
         * 🔴 The receiver emits through the GLOBAL `AppDNA.track`, not through the manager
         * `installPush` wired — it runs with the app typically not running, so there is no
         * instance for it to reach. Without this the fixture's first run reported `SDK emitted []`
         * and two expected events: an unconfigured SDK's `track` is a no-op and the receiver's own
         * `catch` swallows the rest, which is the silent shape the fixture exists to catch.
         */
        AppDNA.installEventTrackerForTest(p.tracker)
        val receiver = ai.appdna.sdk.integrations.PushDismissReceiver()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val intent = android.content.Intent(
                ai.appdna.sdk.integrations.PushDismissReceiver.ACTION_PUSH_DISMISSED,
            ).apply {
                putExtra("push_id", c.getString("push_id"))
                c.optStringOrNull("delivery_id")?.let { putExtra("delivery_id", it) }
            }
            receiver.onReceive(ctx, intent)
        }
        idle()
        AppDNA.installEventTrackerForTest(null)
        val emitted = p.envelopes().map { it.toEventPair() }
        spy.events += emitted
        spy.state["dismissals_emitted"] = emitted.count { it.first == "push_dismissed" }
        spy.state["taps_emitted"] = emitted.count { it.first == "push_tapped" }
    }

    // ---------------------------------------------------------------------------------------------
    // experiment_serving — REAL RemoteConfigManager parse + ExperimentManager.resolveSurfacePresentation
    // ---------------------------------------------------------------------------------------------

    private fun runPresentSurfaceUnderExperiment(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val cfg = config ?: unsupported("present_surface_under_experiment without setup.config")
        // `setup.config.experiment` (one) or `setup.config.experiments` (several in one served doc).
        val expJsons: List<JSONObject> = cfg.optJSONArray("experiments")?.let { arr -> (0 until arr.length()).map { arr.getJSONObject(it) } }
            ?: listOf(cfg.optJSONObject("experiment") ?: unsupported("present_surface_under_experiment without setup.config.experiment(s)"))
        val expId = expJsons.first().optString("id")

        // Bucketing is deterministic on (experimentId, salt, anonId); the anon id is random per run,
        // so pin the bucket by weight instead — the hasher has its own tests (MurmurHash3Test).
        val served = LinkedHashMap<String, Map<String, Any?>>()
        for (expJson in expJsons) {
            val id = expJson.optString("id")
            val forced = setup.optJSONObject("experiment_assignments")?.optStringOrNull(id)
            val expMap = expJson.asMap().toMutableMap()
            if (forced != null) {
                val variants = (expMap["variants"] as? List<*>).orEmpty().map { v ->
                    (v as Map<*, *>).toMutableMap().also { it["weight"] = if (it["id"] == forced) 1.0 else 0.0 }
                }
                expMap["variants"] = variants
            }
            served[id] = expMap.filterValues { it != null }
        }

        val rcm = RemoteConfigManager(null, p.storage, 3600L)
        rcm.loadBundledConfig(mapOf("experiments" to served))

        // decode_only: assert the REAL parser decoded the served doc's field-map.
        if (action.optString("mode", "present") == "decode_only") {
            val decoded = rcm.getAllExperiments()[expId]
                ?: unsupported("served experiment doc did not decode")
            val control = decoded.variants.firstOrNull { it.isControl == true }
            val treatment = decoded.variants.firstOrNull { it.isControl == false }
            spy.state["decoded_type"] = decoded.type
            spy.state["decoded_status"] = decoded.status
            spy.state["decoded_salt"] = decoded.salt
            spy.state["decoded_variant_count"] = decoded.variants.size
            spy.state["control_config_ref"] = control?.configRef
            spy.state["control_is_control"] = control?.isControl
            spy.state["treatment_config_ref"] = treatment?.configRef
            spy.state["treatment_is_control"] = treatment?.isControl
            spy.state["treatment_has_payload"] = treatment?.config?.isNotEmpty() == true
            return
        }

        cfg.optJSONObject("variant_docs")?.let { docs ->
            for (path in docs.keys()) {
                val doc = docs.getJSONObject(path).optJSONObject("config") ?: continue
                rcm.injectVariantDocForTesting(path, doc.asMap().filterValues { it != null }.mapValues { it.value!! })
            }
        }

        sessionData.optStringOrNull("user_id")?.let { p.identity.identify(it, emptyMap()) }
        val em = ExperimentManager(rcm, p.identity, p.tracker, eligibilityContextFromSession())
        val surfaceType = action.getString("surface_type")
        val entityId = action.getString("entity_id")
        val activeEntityId = cfg.optString("active_entity_id", entityId)

        // REAL resolution (also emits experiment_exposure through the real tracker on a match).
        val resolution = em.resolveSurfacePresentation(surfaceType, entityId)
        when (resolution) {
            is ExperimentManager.SurfaceResolution.RenderTreatment -> {
                spy.state["resolution"] = "treatment"
                spy.state["presented_config_id"] = resolution.payload["id"] ?: activeEntityId
            }
            is ExperimentManager.SurfaceResolution.RenderActive -> {
                // "control" vs "active" is the distinction the fixtures draw: an exposure was
                // recorded iff the user was actually bucketed into this experiment.
                spy.state["resolution"] = if (em.getExposures().isNotEmpty()) "control" else "active"
                spy.state["presented_config_id"] = activeEntityId
            }
        }
        spy.events += p.envelopes().map { it.toEventPair() }
    }


    // ---------------------------------------------------------------------------------------------
    // get_variant — REAL RemoteConfigManager parse (nested targeting, traffic_allocation, started_at_ms) +
    // ExperimentManager.getVariant against the device facts the fixture declares in session_data. The user is
    // identified with session_data.user_id so both buckets are deterministic; the SDK emits the exposure itself.
    // ---------------------------------------------------------------------------------------------

    private fun runGetVariant(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val expJson = config?.optJSONObject("experiment") ?: unsupported("get_variant without setup.config.experiment")
        val expId = action.optStringOrNull("experiment_id") ?: unsupported("get_variant without action.experiment_id")
        val userId = sessionData.optStringOrNull("user_id") ?: unsupported("get_variant without session_data.user_id")
        p.identity.identify(userId, userTraits)

        val rcm = RemoteConfigManager(null, p.storage, 3600L)
        rcm.loadBundledConfig(mapOf("experiments" to mapOf(expId to expJson.asMap().filterValues { it != null })))
        val em = ExperimentManager(rcm, p.identity, p.tracker, eligibilityContextFromSession())

        val before = p.envelopes().size
        val variant = em.getVariant(expId)
        em.getVariant(expId) // a second call must not track a second exposure
        spy.state["variant"] = variant
        val decoded = rcm.getAllExperiments()[expId]
        val salt = decoded?.salt?.ifBlank { expId } ?: expId
        spy.state["variant_bucket"] = (MurmurHash3.hash32("$expId.$salt.$userId") % 10000u).toInt()
        spy.state["allocation_bucket"] = ExperimentEligibility.allocationBucket(expId, salt, userId).toInt()
        spy.events += p.envelopes().drop(before).map { it.toEventPair() }
    }

    /** Sets the device's locales and telephony countries, reads `DeviceRegion.current(context)`, restores them. */
    private fun regionFromDeviceSources(sources: JSONObject): String? {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val savedLocale = java.util.Locale.getDefault()
        val savedList = android.os.LocaleList.getDefault()
        val tm = ctx.getSystemService(android.content.Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager
        val shadowTm = org.robolectric.Shadows.shadowOf(tm)
        try {
            val locale = java.util.Locale.forLanguageTag(sources.optString("locale", ""))
            val prefs = sources.optJSONArray("preferred_languages")
            val list = (0 until (prefs?.length() ?: 0)).map { java.util.Locale.forLanguageTag(prefs!!.getString(it)) }
            java.util.Locale.setDefault(locale)
            android.os.LocaleList.setDefault(android.os.LocaleList(*list.toTypedArray()))
            shadowTm.setSimCountryIso(sources.optString("sim_country", ""))
            shadowTm.setNetworkCountryIso(sources.optString("network_country", ""))
            return ai.appdna.sdk.config.DeviceRegion.current(ctx)
        } finally {
            java.util.Locale.setDefault(savedLocale)
            android.os.LocaleList.setDefault(savedList)
            shadowTm.setSimCountryIso("")
            shadowTm.setNetworkCountryIso("")
        }
    }

    /** The device facts a fixture declares in session_data (absent / null = unknown). */
    private fun eligibilityContextFromSession(): (Map<String, Any>) -> ExperimentEligibilityContext {
        val appVersion = sessionData.optStringOrNull("app_version")
        // `region_candidates` (instead of `device_region`): the raw locale / SIM regions, resolved by the REAL
        // DeviceRegion.resolve — the first ISO-3166 alpha-2 code.
        // `device_sources` (instead of either): the device's locale settings and its SIM / network countries, set on
        // the (Robolectric) device and read by the REAL DeviceRegion.current(context).
        val sources = sessionData.optJSONObject("device_sources")
        val candidates = sessionData.optJSONArray("region_candidates")
        val region = if (sources != null) {
            regionFromDeviceSources(sources)
        } else if (candidates != null) {
            ai.appdna.sdk.config.DeviceRegion.resolve((0 until candidates.length()).map { if (candidates.isNull(it)) null else candidates.optString(it) })
        } else sessionData.optStringOrNull("device_region")
        val installed = (sessionData.opt("install_epoch_ms") as? Number)?.toLong()
        return { traits -> ExperimentEligibilityContext("android", appVersion, region, installed, traits) }
    }

    // ---------------------------------------------------------------------------------------------
    // Billing — the REAL billing core (BillingOwnership, NativeBillingManager, PurchaseCompletion,
    // ReceiptVerifier, EntitlementCache) against a FakeBillingClient and a scripted server
    // ---------------------------------------------------------------------------------------------

    private fun providerFrom(v: Any?): BillingProvider {
        val raw = when (v) {
            is JSONObject -> v.asMap()
            else -> v
        }
        return BillingProvider.fromWire(raw) ?: unsupported("billing provider $v does not decode (BillingProvider.fromWire)")
    }

    /** The ownership policy, straight from the production seam. */
    /**
     * the purchase-setup report on session_start. REAL: the provider set exactly as `configure` sets it,
     * the controller through the public `AppDNA.billing.setPurchaseController`, then a REAL `SessionManager` cold start.
     */
    private fun runBillingSetupReport(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val provider = providerFrom(action.get("provider"))
        val savedProvider = ai.appdna.sdk.billing.BillingSetupReport.requestedProvider
        val savedController = AppDNA.billing.purchaseController
        try {
            ai.appdna.sdk.billing.BillingSetupReport.requestedProvider = provider.type
            AppDNA.billing.setPurchaseController(
                if (action.optBoolean("controller_set", false)) object : ai.appdna.sdk.billing.AppDNAPurchaseController {
                    override suspend fun purchase(activity: android.app.Activity, productId: String, context: ai.appdna.sdk.billing.AppDNAPurchaseContext) =
                        ai.appdna.sdk.billing.AppDNAPurchaseOutcome.Cancelled
                    override suspend fun restorePurchases() = ai.appdna.sdk.billing.AppDNARestoreOutcome.Restored(emptyList())
                } else null,
            )
            ai.appdna.sdk.core.SessionDataStore.initialize(ctx)
            val store = ai.appdna.sdk.core.SessionDataStore.instance ?: unsupported("no SessionDataStore")
            store.clearAll()
            val sm = ai.appdna.sdk.core.SessionManager(ctx, p.tracker, store)
            sm.start()
            sm.stop()
            idle()
            spy.events += p.envelopes().map { it.toEventPair() }
        } finally {
            ai.appdna.sdk.billing.BillingSetupReport.requestedProvider = savedProvider
            AppDNA.billing.setPurchaseController(savedController)
        }
    }

    private fun runBillingOwnership(action: JSONObject, spy: Spy) {
        val policy = ai.appdna.sdk.billing.BillingOwnership.policy(providerFrom(action.get("provider")))
        spy.state["policy"] = mapOf(
            "ownsTransactions" to policy.ownsTransactions,
            "sdkCanPurchase" to policy.sdkCanPurchase,
            "sdkCanRestore" to policy.sdkCanRestore,
            "observerMode" to policy.observerMode.wire,
            "emitsLifecycleEvents" to policy.emitsLifecycleEvents,
        )
    }

    /**
     * `paywall_purchase_*_fails_loudly` — the tap driven through the REAL PaywallManager purchase
     * path with the billing production builds for the provider: `none` → no manager; `revenueCat` → a
     * non-owning NativeBillingManager. No store call happens on this path.
     */
    private fun runPaywallTapFailsLoudly(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        val provider = providerFrom(config!!.opt("billing_provider"))
        val policy = ai.appdna.sdk.billing.BillingOwnership.policy(provider)
        if (policy.ownsTransactions) unsupported("fails_loudly with an owning provider")
        if (provider !is BillingProvider.None) {
            scenario = ai.appdna.sdk.billing.BillingScenario(ctx, JSONObject(), ownsTransactions = false, nonOwningProvider = provider.type)
            // a host purchase controller, answered from the fixture; the manager stays REAL.
            sessionData.optJSONObject("purchase_controller")?.let { installFixtureController(it, spy) }
        }
        AppDNA.billing.ownershipPolicy = policy
        val paywallId = action.getString("paywall_id")
        val productId = action.getString("product_id")
        val manager = PaywallManager(
            remoteConfigManager = RemoteConfigManager(null, p.storage, 3600L),
            eventTracker = p.tracker,
        )
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val paywallJson = JSONObject(config!!.toString()).apply {
            put("name", optString("name", "fixture"))
            if (!has("layout")) put("layout", JSONObject().put("type", "stack"))
            if (!has("sections")) put("sections", JSONArray())
        }
        val paywall = PaywallConfigParser.parsePaywalls(mapOf(paywallId to paywallJson.asMap().filterValues { it != null }.mapValues { it.value!! }))[paywallId]
            ?: unsupported("setup.config is not a parseable paywall")
        val plan = paywall.plans?.firstOrNull { it.product_id == productId }
            ?: ai.appdna.sdk.paywalls.PaywallPlan(id = productId, product_id = productId, name = productId, price = "")
        ai.appdna.sdk.paywalls.PaywallActivity.postPurchaseOverlay = null
        manager.handlePurchase(activity, paywallId, plan, paywall, emptyMap(), RecordingPaywallDelegate(spy))
        repeat(10) { idle() }
        // What the authored `on_failure` route hands the renderer: the banner's text.
        spy.state["failure_banner_shown"] = ai.appdna.sdk.paywalls.PaywallActivity.postPurchaseOverlay != null
        ai.appdna.sdk.paywalls.PaywallActivity.postPurchaseOverlay?.let { overlay ->
            spy.state["failure_banner_message"] = overlay.message
            spy.state["failure_banner_retry_text"] = overlay.retryText
        }
        ai.appdna.sdk.paywalls.PaywallActivity.postPurchaseOverlay = null
        spy.events += p.envelopes().map { it.toEventPair() }
        AppDNA.billing.ownershipPolicy = ai.appdna.sdk.billing.BillingOwnershipPolicy.NotConfigured
    }

    /** A scenario on the fixture's setup, with the capturing tracker installed. */
    private fun billingScenario(spy: Spy, recordDelegates: Boolean = true): Pair<Pipeline, ai.appdna.sdk.billing.BillingScenario> {
        val p = Pipeline(fixtureName).also { pipeline = it }
        AppDNA.installEventTrackerForTest(p.tracker)
        // setup.config.billing_provider picks the ownership (A1); default storeKit2.
        val owns = config?.opt("billing_provider")?.let { ai.appdna.sdk.billing.BillingOwnership.policy(providerFrom(it)).ownsTransactions } ?: true
        val sc = ai.appdna.sdk.billing.BillingScenario(
            ctx, setup,
            ownsTransactions = owns,
            delegateLog = if (recordDelegates) spy.delegateCalls else mutableListOf(),
        ).also { scenario = it }
        return p to sc
    }

    /**
     * The C1 scenarios through the PurchaseCompletion entry point named by `action.entry`.
     * `purchase` drives `NativeBillingManager.purchase()` end to end (launch → Play listener → run); the
     * launch half's `purchase_started` / `billing_purchase_requested` are pinned elsewhere
     * (PurchaseEventsEmittedOnceTest) and are not part of these fixtures' event lists.
     */
    private fun runPurchaseCompletionPlan(action: JSONObject, spy: Spy) {
        val (p, sc) = billingScenario(spy)
        AppDNA.paywall.setDelegate(RecordingPaywallDelegate(spy))
        if (setup.optBoolean("delegate_set", true)) sc.setDelegate()
        sc.idle()
        when (val entry = action.getString("entry")) {
            "purchase" -> {
                val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
                action.optStringOrNull("paywall_id")?.let { sc.mgr.currentPaywallId = it }
                val r = sc.drive { sc.mgr.purchase(activity, action.getString("product_id")) }
                spy.state["purchase_result"] = r.getOrNull()?.let { it::class.simpleName } ?: "threw:${r.exceptionOrNull()?.javaClass?.simpleName}"
            }
            "on_start" -> repeat(action.optInt("runs", 1)) { sc.drive { sc.mgr.reconcileSubscriptionState() } }
            "restore" -> sc.drive { sc.mgr.restorePurchases() }
            "identify_refresh" -> sc.drive {
                val user = sc.currentUser ?: unsupported("identify_refresh without setup.current_user_id")
                sc.mgr.completion.noteIdentified(user, null)
                sc.mgr.refreshEntitlementCache(anonymousToFirstUser = true)
            }
            else -> unsupported("purchase_completion_plan entry=$entry")
        }
        sc.idle()
        spy.events += p.envelopes().map { it.toEventPair() }
            .filter { it.first != "purchase_started" && it.first != "billing_purchase_requested" }
        spy.state["launch_count"] = sc.fake.launchCount
        spy.state["verify_calls"] = sc.verifyCalls.toList()
        spy.state["acknowledge_calls"] = sc.fake.acknowledgeCalls.toList()
        spy.state["consume_calls"] = sc.fake.consumeCalls.toList()
        spy.state["entitlements"] = sc.entitlementIds()
        spy.state["reported_tokens"] = sc.reportedState()
        spy.state["purchase_class_cache"] = sc.ledger.classCache().toMap()
        spy.state["pending_deliveries"] = sc.queueTokens()
    }

    /**
     * The delivery queue. Steps: `set_delegate` (trigger ii), `identify` (trigger iii — the
     * production billing half of AppDNA.identify: `billingOnIdentitySwitch` + `billingAfterIdentify`, i.e.
     * the identity switch, `noteIdentified`, the refresh, the drain), `reset` (`AppDNA.billingOnReset`),
     * `report` (a Play update with no live caller, through the real listener).
     * `deliveries` = the queued tokens the drain removed after a successful delegate call.
     */
    private fun runDeliveryQueue(action: JSONObject, spy: Spy) {
        val (p, sc) = billingScenario(spy)
        val everQueued = LinkedHashSet(sc.queueTokens())
        val steps = action.optJSONArray("steps") ?: JSONArray()
        for (i in 0 until steps.length()) {
            val step = steps.getJSONObject(i)
            when (val k = step.getString("kind")) {
                "set_delegate" -> { sc.setDelegate(); sc.idle() }
                // The REAL billing halves of AppDNA.reset / AppDNA.identify (the identity
                // itself is the scenario's `currentUser`, which the manager's provider reads).
                "reset" -> {
                    sc.currentUser = null
                    AppDNA.billingOnReset()
                }
                "identify" -> {
                    val previous = sc.currentUser
                    val user = step.getString("user_id")
                    AppAccountTokenResolverSeam.recordFirst(user)
                    sc.currentUser = user
                    AppDNA.billingOnIdentitySwitch(user, previous)
                    sc.drive { AppDNA.billingAfterIdentify(user, previous) }
                    sc.idle()
                }
                "report" -> {
                    val purchase = ai.appdna.sdk.billing.FakeBillingClient.purchase(
                        productId = step.getString("product_id"),
                        token = step.getString("token"),
                        orderId = step.optStringOrNull("order_id"),
                        obfuscatedAccountId = step.optStringOrNull("obfuscated_account_id"),
                    )
                    val type = if (setup.optJSONObject("product_details")?.optJSONObject(step.getString("product_id"))?.optString("product_type") == "subs")
                        com.android.billingclient.api.BillingClient.ProductType.SUBS else com.android.billingclient.api.BillingClient.ProductType.INAPP
                    sc.fake.deliver(purchase, type)
                    sc.idle()
                }
                else -> unsupported("delivery_queue step kind=$k")
            }
            everQueued += sc.queueTokens()
        }
        sc.idle()
        val left = sc.queueTokens()
        spy.state["queue"] = left
        spy.state["deliveries"] = everQueued.filter { it !in left }
        spy.events += p.envelopes().map { it.toEventPair() }
    }

    /** Records the device's first-identified user through the production resolver. */
    private object AppAccountTokenResolverSeam {
        fun recordFirst(userId: String) = ai.appdna.sdk.billing.AppAccountTokenResolver.recordFirstIdentifiedUserIdIfNeeded(userId)
    }

    /** The verify reply DTO through the REAL ReceiptVerifier parser. */
    private fun runDecodeVerifyReply(action: JSONObject, spy: Spy) {
        val out = LinkedHashMap<String, Any?>()
        val cases = action.optJSONArray("cases") ?: unsupported("decode_verify_reply without cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val v = ai.appdna.sdk.billing.ReceiptVerifier.parseVerifyReply(c.getJSONObject("reply"))
            out[c.getString("name")] = mapOf(
                "entitled" to v.entitled,
                "product_id" to v.entitlement.productId,
                "product_type" to v.productType,
                "store" to v.entitlement.store,
                "status" to v.entitlement.status,
                "expires_at" to v.entitlement.expiresAt,
                "is_trial" to v.entitlement.isTrial,
                "original_transaction_id" to v.originalTransactionId,
                "consume" to v.consume,
                "environment" to v.environment,
            )
        }
        spy.state["parsed"] = out
    }

    /** The account-token derivation, through the production resolver. */
    /**
     * REAL: [ai.appdna.sdk.billing.ExistingPurchaseClaimGate.begin], the gate `PurchaseCompletion` asks on
     * ON_START (launch / foreground) and IDENTIFY_REFRESH. `new_session` = a new configure (a fresh gate).
     */
    private fun runExistingPurchaseClaim(action: JSONObject, spy: Spy) {
        val triggers = action.optJSONArray("triggers") ?: unsupported("existing_purchase_claim without triggers")
        var gate = ai.appdna.sdk.billing.ExistingPurchaseClaimGate()
        val passes = ArrayList<Boolean>()
        for (i in 0 until triggers.length()) {
            val t = triggers.getJSONObject(i)
            val userId = if (t.isNull("user_id")) null else t.optString("user_id")
            if (t.getString("trigger") == "new_session") {
                gate = ai.appdna.sdk.billing.ExistingPurchaseClaimGate()
                passes += false
                continue
            }
            passes += gate.begin(userId)
        }
        spy.state["passes"] = passes
        spy.state["claimed"] = gate.claimed().sorted()
    }

    private fun runSurfaceChrome(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("resolve_surface_chrome without cases")
        spy.state["tokens"] = (0 until cases.length()).map { i ->
            val c = cases.getJSONObject(i)
            fun str(k: String): String? = if (c.has(k) && !c.isNull(k)) c.opt(k) as? String else null
            fun num(k: String): Double? = if (c.has(k) && !c.isNull(k)) (c.opt(k) as? Number)?.toDouble() else null
            ai.appdna.sdk.core.SurfaceChrome.resolve(
                background = str("background"),
                text = str("text"),
                accent = str("accent"),
                optionStrokeColor = str("option_stroke_color"),
                optionStrokeWidth = num("option_stroke_width"),
                optionSelectedColor = str("option_selected_color"),
                progressTrackColor = str("progress_track_color"),
                progressFillColor = str("progress_fill_color"),
                ctaHeight = num("cta_height"),
                inputBackgroundColor = str("input_background_color"),
                inputBorderColor = str("input_border_color"),
                inputBorderWidth = num("input_border_width"),
                inputFocusColor = str("input_focus_color"),
                inputTextColor = str("input_text_color"),
                inputPlaceholderColor = str("input_placeholder_color"),
                inputCornerRadius = num("input_corner_radius"),
            ).toMap()
        }
    }

    private fun runDeriveAppAccountToken(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("derive_app_account_token without cases")
        spy.state["tokens"] = (0 until cases.length()).map { i ->
            ai.appdna.sdk.billing.AppAccountTokenResolver.token(cases.getJSONObject(i).getString("user_id"))?.toString()?.lowercase()
        }
    }

    /** The entitlement cache merge; each case runs its own setup against a fresh cache. */
    private fun runEntitlementSnapshotMerge(action: JSONObject, spy: Spy) {
        val cases = action.optJSONArray("cases") ?: unsupported("entitlement_snapshot_merge without cases")
        val out = LinkedHashMap<String, Any?>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            scenario?.teardown()
            val sc = ai.appdna.sdk.billing.BillingScenario(ctx, c.optJSONObject("setup") ?: JSONObject()).also { scenario = it }
            val steps = c.optJSONArray("steps") ?: JSONArray()
            for (j in 0 until steps.length()) {
                val step = steps.getJSONObject(j)
                when (val k = step.getString("kind")) {
                    "snapshot" -> sc.cache.applySnapshot(
                        ai.appdna.sdk.billing.EntitlementCache.parseSubscriptionsImpl(
                            mapOf("subscriptions" to (step.optJSONArray("subscriptions") ?: JSONArray()).asList()),
                        ),
                    )
                    "update" -> sc.cache.update(
                        ai.appdna.sdk.billing.Entitlement(
                            productId = step.getString("product_id"), store = step.optString("store", "google_play"),
                            status = "active", expiresAt = null, isTrial = false, offerType = null,
                        ),
                        step.optStringOrNull("product_type"),
                    )
                    "refresh" -> sc.drive { sc.mgr.refreshEntitlementCache() }
                    else -> unsupported("entitlement_snapshot_merge step kind=$k")
                }
            }
            val got = sc.entitlementIds()
            out[c.getString("name")] = got
            val want = c.optJSONArray("expect_entitlements")
            if (want != null) assertEquals("[$fixtureName] case ${c.getString("name")}", canon(want), canon(got))
        }
        spy.state["entitlements"] = out
    }

    /** The price a purchase reports, from the verify reply's `is_trial`. */
    private fun runTrialPrice(action: JSONObject, spy: Spy) {
        val (p, sc) = billingScenario(spy, recordDelegates = false)
        val activity = org.robolectric.Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        sc.drive { sc.mgr.purchase(activity, action.getString("product_id")) }
        sc.idle()
        val completed = p.envelopes().map { it.toEventPair() }.firstOrNull { it.first == "purchase_completed" }
            ?: throw AssertionError("[$fixtureName] no purchase_completed was emitted")
        spy.state["event"] = completed.second
    }

    /**
     * The production diff. `previous_snapshot` is saved and read back through the
     * production save/load (so legacy blank ids are normalised as on device); properties compare EXACTLY.
     */
    private fun runSubscriptionSnapshotDiff(action: JSONObject, spy: Spy) {
        val (p, sc) = billingScenario(spy, recordDelegates = false)
        fun snap(o: JSONObject) = ai.appdna.sdk.billing.NativeBillingManager.SubSnapshot(
            productId = o.getString("product_id"),
            purchaseTime = o.getLong("purchase_time"),
            isAcknowledged = true,
            isAutoRenewing = o.optBoolean("is_auto_renewing", false),
            transactionId = o.optStringOrNull("transaction_id") ?: if (o.has("transaction_id") && !o.isNull("transaction_id")) o.getString("transaction_id") else null,
            originalTransactionId = if (o.has("original_transaction_id") && !o.isNull("original_transaction_id")) o.getString("original_transaction_id") else null,
        )
        fun list(key: String) = (setup.optJSONArray(key) ?: JSONArray()).let { a -> (0 until a.length()).map { snap(a.getJSONObject(it)) } }
        sc.mgr.saveSnapshot(list("previous_snapshot").associateBy { it.productId })
        val previous = sc.mgr.loadLastSnapshot()
        val current = list("current").associateBy { it.productId }
        // A `current` entry's `price` / `currency` is the price the store charged for the period. Android's
        // diff reads it from the PriceResolver cache (the base plan's recurring price), not the snapshot, so
        // it is seeded there — through the production `cacheFromPurchase` — for `lifecycle_renewed_carries_price`.
        (setup.optJSONArray("current") ?: JSONArray()).let { a ->
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                if (!o.has("price") || o.isNull("price") || o.optStringOrNull("currency") == null) continue
                sc.mgr.priceResolver.cacheFromPurchase(
                    ai.appdna.sdk.billing.FakeBillingClient.productDetails(
                        o.getString("product_id"),
                        com.android.billingclient.api.BillingClient.ProductType.SUBS,
                        Math.round(o.getDouble("price") * 1_000_000.0),
                        o.getString("currency"),
                    )
                )
            }
        }
        sc.mgr.diffAndEmit(previous, current)
        sc.mgr.saveSnapshot(current)
        spy.state["snapshot_after"] = sc.mgr.loadLastSnapshot().values.map { s ->
            mapOf(
                "product_id" to s.productId,
                "purchase_time" to s.purchaseTime,
                "is_auto_renewing" to s.isAutoRenewing,
                "transaction_id" to s.transactionId,
                "original_transaction_id" to s.originalTransactionId,
            )
        }
        val events = p.envelopes().map { it.toEventPair() }
        spy.events += events
        // EXACT property sets: a key the fixture does not list must be absent from the event.
        val expected = fixtureJson.getJSONObject("expect").optJSONArray("events") ?: JSONArray()
        for (i in 0 until minOf(expected.length(), events.size)) {
            val want = expected.getJSONObject(i).optJSONObject("properties")?.keys()?.asSequence()?.toSet() ?: continue
            val got = events[i].second.filterValues { it != null }.keys - "context" - "device"
            assertEquals("[$fixtureName] event[$i] exact property keys", want.sorted(), got.sorted())
        }
    }

    // ---------------------------------------------------------------------------------------------
    // add_widget_attempt — the REAL WidgetPinAttempt, the REAL gate, receiver and advance machine
    // ---------------------------------------------------------------------------------------------

    /** The fake launcher behind the attempt's [WidgetPinPlatform] seam, built from `setup.widget_env.android`. */
    private class FixtureWidgetPlatform(env: JSONObject) : ai.appdna.sdk.onboarding.WidgetPinPlatform {
        override val sdkInt: Int = env.getInt("sdk_int")
        private val providers = env.getJSONArray("providers").let { a -> (0 until a.length()).map { a.getString(it) } }
        private val pinSupported = env.getBoolean("pin_supported")
        private val requestResult = env.getString("request_result")
        private val before = env.getJSONArray("ids_before").let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
        private val after = env.getJSONArray("ids_after").let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
        var widgetAdded = false
        var requests = 0
        var lastToken: String? = null

        override fun homeScreenProviders(): List<String> = providers
        override fun isRequestPinSupported(): Boolean = pinSupported
        override fun requestPin(providerClass: String, token: String): Boolean {
            requests++
            lastToken = token
            return when (requestResult) {
                "true" -> true
                "false" -> false
                else -> throw IllegalStateException("fixture: request_result=throws")
            }
        }
        override fun widgetIds(providerClass: String): Set<Int> = if (widgetAdded) after else before
    }

    private fun findBlock(blocks: List<ai.appdna.sdk.onboarding.ContentBlock>, id: String): ai.appdna.sdk.onboarding.ContentBlock? {
        for (b in blocks) {
            if (b.id == id) return b
            findBlock(b.children.orEmpty() + b.stack_children.orEmpty(), id)?.let { return it }
        }
        return null
    }

    private fun runAddWidgetAttempt(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val env = setup.optJSONObject("widget_env")?.optJSONObject("android")
            ?: unsupported("add_widget_attempt with no setup.widget_env.android")
        val stimuli = action.optJSONObject("events")?.optJSONArray("android")
            ?: unsupported("add_widget_attempt with no action.events.android")
        val flow = flowFromSetup()
        val currentIndex = flow.steps.indexOfFirst { it.id == action.getString("step_id") }
        if (currentIndex < 0) unsupported("step ${action.getString("step_id")} is not in the flow")
        val step = flow.steps[currentIndex]
        val stepBlocks = step.config.content_blocks.orEmpty()
        val button = findBlock(stepBlocks, action.getString("button_id"))
            ?: unsupported("button ${action.getString("button_id")} is not on the step")
        val platform = FixtureWidgetPlatform(env)
        val inputValues = mutableMapOf<String, Any>()

        spy.state["widget_status"] = null
        spy.state["current_step_id"] = step.id
        val effects = object : ai.appdna.sdk.onboarding.WidgetPinEffects {
            // The step's REAL gate, over the step's own blocks and (empty) answers.
            override fun gatePasses(): Boolean = RequiredFieldGate.evaluateDetailed(stepBlocks, inputValues, emptySet()).canAdvance
            override fun track(name: String, properties: Map<String, Any>) = p.tracker.track(name, properties)
            // The step's REAL advance: the payload from the SDK's own assembly, then the REAL
            // OnboardingAdvance machine, so `next_step_rules` route on `widget_status`.
            override fun advance(status: String) {
                spy.state["widget_status"] = status
                val responses = responsesFromSetup().toMutableMap()
                StepAdvancePayload.build(inputValues, emptyMap(), mapOf(ai.appdna.sdk.onboarding.WidgetPinAttempt.STATUS_KEY to status))
                    ?.let { responses[step.id] = it }
                applyAdvance(flow, currentIndex, responses, StepAdvanceResult.Proceed, spy, p.tracker, hookRan = false)
            }
            override fun showHowto(blocks: List<ai.appdna.sdk.onboarding.ContentBlock>) { spy.state["howto_open"] = true }
            override fun closeHowto() { spy.state["howto_open"] = false }
            // Timers never fire on their own here: `t_pause`, `g_tick` and `g_end` are fed explicitly.
            override fun schedule(delayMs: Long, action: () -> Unit) = ai.appdna.sdk.onboarding.WidgetPinTimer { }
        }
        val attempt = ai.appdna.sdk.onboarding.WidgetPinAttempt(platform, effects, flow.id, step.id)
        // The launcher's success broadcast goes through the REAL receiver and registry.
        val onCallback: (String?) -> Unit = { attempt.onCallback(it) }
        ai.appdna.sdk.onboarding.WidgetPinRegistry.register(onCallback)
        try {
            for (i in 0 until stimuli.length()) {
                when (val stimulus = stimuli.getString(i)) {
                    "tap" -> attempt.tap(button)
                    "user_adds_widget" -> platform.widgetAdded = true
                    "pause" -> attempt.onPause()
                    "resume" -> attempt.onResume()
                    "callback" -> ai.appdna.sdk.onboarding.AppDNAWidgetPinReceiver().onReceive(
                        ctx,
                        android.content.Intent(ai.appdna.sdk.onboarding.AppDNAWidgetPinReceiver.ACTION_PINNED)
                            .putExtra(ai.appdna.sdk.onboarding.AppDNAWidgetPinReceiver.EXTRA_TOKEN, platform.lastToken),
                    )
                    "t_pause" -> attempt.onPauseTimeout()
                    "g_tick" -> attempt.onGraceTick()
                    "g_end" -> attempt.onGraceEnd()
                    "done_cta" -> attempt.onDoneCta()
                    "destroy" -> attempt.onDestroy()
                    else -> if (stimulus.startsWith("close:")) attempt.onClose(stimulus.removePrefix("close:"))
                        else unsupported("add_widget_attempt stimulus '$stimulus'")
                }
            }
        } finally {
            ai.appdna.sdk.onboarding.WidgetPinRegistry.unregister(onCallback)
        }
        spy.state["pin_requests"] = platform.requests
        // The fixture asserts the attempt's own events; the advance machine's step events are
        // asserted by the step_advance fixtures.
        spy.events += p.envelopes().map { it.toEventPair() }.filter { it.first.startsWith("widget_") }
    }

    // ---------------------------------------------------------------------------------------------
    // step_sheet_scenario: the REAL StepSheetController with the step's REAL gate
    // (RequiredFieldGate over StepSheets.gateBlocks), the REAL seeding, and the REAL advance machine.
    // The renderer calls the controller at exactly these points (OnboardingActivity.handleAction's gate
    // refusal, its open_sheet / close_sheet arms, StepSheetOverlay's onAction / onDismiss).
    // ---------------------------------------------------------------------------------------------

    private fun runStepSheetScenario(action: JSONObject, spy: Spy) {
        val p = Pipeline(fixtureName).also { pipeline = it }
        val flow = flowFromSetup()
        val currentIndex = flow.steps.indexOfFirst { it.id == action.getString("step_id") }
        if (currentIndex < 0) unsupported("step ${action.getString("step_id")} is not in the flow")
        val step = flow.steps[currentIndex]
        val stepBlocks = step.config.content_blocks.orEmpty()
        val sheets = step.config.sheets.orEmpty()
        val script = action.optJSONArray("sheet_script") ?: unsupported("step_sheet_scenario with no action.sheet_script")
        val inputValues = mutableMapOf<String, Any>()
        var toast: String? = null
        var refusedGestures = 0
        spy.state["current_step_id"] = step.id

        // The decode the step sees, for the dto_parsing fixture.
        spy.state["sheet_ids"] = sheets.map { it.id }
        for (sh in sheets) {
            spy.state["sheet.${sh.id}"] = mapOf(
                "height" to sh.height, "dismissible" to sh.dismissible, "scrim_color" to sh.scrim_color,
                "background_color" to sh.background_color, "corner_radius" to sh.corner_radius,
                "drag_indicator" to sh.drag_indicator, "open_on_gate" to sh.open_on_gate,
                "block_count" to sh.content_blocks.size,
            )
        }
        for (b in stepBlocks) if (b.action == "open_sheet") spy.state["button.${b.id}.sheet_id"] = b.sheetId

        StepSheets.seedDefaults(sheets, inputValues)

        lateinit var dispatch: (String) -> Unit
        val controller = StepSheetController(sheets, flow.id, step.id, object : StepSheetController.Effects {
            override fun track(name: String, properties: Map<String, Any>) = p.tracker.track(name, properties)
            override fun present(sheet: StepSheet?) {}
            override fun rerun(action: String) = dispatch(action)
            override fun skip() { spy.state["skipped"] = true }
        })
        // The step's dispatcher, as OnboardingActivity.handleAction runs it for these actions.
        dispatch = { encoded ->
            val (raw, value) = OnboardingActionPair.decode(encoded)
            when (raw) {
                StepSheets.OPEN_ACTION -> { controller.open(value, "button") }
                StepSheets.CLOSE_ACTION -> { controller.onSheetAction(raw, value) }
                "next", "continue" -> {
                    val gate = RequiredFieldGate.evaluateDetailed(StepSheets.gateBlocks(stepBlocks, sheets), inputValues, emptySet())
                    if (!gate.canAdvance) {
                        val outcome = controller.onGateRefused(encoded, stepBlocks) {
                            RequiredFieldGate.evaluateDetailed(it, inputValues, emptySet()).canAdvance
                        }
                        if (outcome == StepSheetGateOutcome.SHOW_TOAST) toast = "Please fill in ${gate.fieldLabel ?: "required fields"}"
                    } else {
                        val responses = responsesFromSetup().toMutableMap()
                        StepAdvancePayload.build(inputValues, emptyMap(), emptyMap())?.let { responses[step.id] = it }
                        applyAdvance(flow, currentIndex, responses, StepAdvanceResult.Proceed, spy, p.tracker, hookRan = false)
                    }
                }
                else -> unsupported("step_sheet_scenario step action '$raw'")
            }
        }
        fun findIn(blocks: List<ContentBlock>, id: String) = blocks.firstOrNull { it.id == id }
        fun snapshot(): Map<String, Any?> = buildMap {
            putAll(inputValues)
            put("open_sheet_id", controller.openSheet?.id)
            put("current_step_id", spy.state["current_step_id"])
            put("toast", toast)
            put("refused_gestures", refusedGestures)
        }
        for (i in 0 until script.length()) {
            val cmd = script.getString(i)
            val arg = cmd.substringAfter(':')
            when (cmd.substringBefore(':')) {
                // A button on the STEP: the encoding ButtonBlock forwards, into the step's dispatcher.
                "tap" -> {
                    val b = findIn(stepBlocks, arg) ?: unsupported("button $arg is not on the step")
                    val a = b.action ?: "next"
                    dispatch(if (a == StepSheets.OPEN_ACTION) OnboardingActionPair.encode(a, b.sheetId) else a)
                }
                // A button inside the OPEN sheet: StepSheetOverlay's onAction.
                "sheet_tap" -> {
                    val open = controller.openSheet ?: unsupported("sheet_tap:$arg with no sheet open")
                    val b = findIn(open.content_blocks, arg) ?: unsupported("button $arg is not in sheet ${open.id}")
                    val encoded = if (b.action == StepSheets.OPEN_ACTION) OnboardingActionPair.encode(b.action!!, b.sheetId) else (b.action ?: "next")
                    val (a, v) = OnboardingActionPair.decode(encoded)
                    if (controller.onSheetAction(a, v) == StepSheetActionOutcome.PASS_TO_STEP) dispatch(encoded)
                }
                // A consent row's toggle writes the step's map (AgreementConsentRow's onValueChange).
                "tick" -> {
                    if (controller.openSheet == null) unsupported("tick:$arg with no sheet open")
                    inputValues[arg] = true
                }
                "dismiss" -> if (!controller.onDismissGesture(arg)) refusedGestures++
                "snapshot" -> spy.state["snapshot.$arg"] = snapshot()
                else -> unsupported("step_sheet_scenario command '$cmd'")
            }
        }
        spy.state["open_sheet_id"] = controller.openSheet?.id
        spy.state["toast"] = toast
        spy.state["step_answers"] = inputValues.toMap()
        spy.events += p.envelopes().map { it.toEventPair() }.filter { it.first.startsWith("onboarding_sheet_") }
    }

    // ---------------------------------------------------------------------------------------------
    // Assertions
    // ---------------------------------------------------------------------------------------------

    private fun assertExpectations(spy: Spy) {
        val expect = fixtureJson.getJSONObject("expect")

        // A fixture whose platforms legitimately emit different sequences carries them per platform.
        val expectedEvents = expect.optJSONObject("events_by_platform")?.optJSONArray("android")
            ?: expect.optJSONArray("events") ?: JSONArray()
        assertEquals(
            "[$fixtureName] event count (SDK emitted ${spy.events.map { it.first }})",
            expectedEvents.length(),
            spy.events.size,
        )
        for (i in 0 until expectedEvents.length()) {
            val expected = expectedEvents.getJSONObject(i)
            val (name, props) = spy.events[i]
            assertEquals("[$fixtureName] event[$i].name", expected.getString("name"), name)
            val expectedProps = expected.optJSONObject("properties") ?: continue
            for (key in expectedProps.keys()) {
                assertValue(
                    "[$fixtureName] event[$i]($name).properties.$key",
                    expectedProps.opt(key),
                    props[key],
                )
            }
        }

        val expectedCalls = expect.optJSONArray("delegate_calls") ?: JSONArray()
        // Per-category rule: push_payload compares delegate_calls ORDER-INSENSITIVELY —
        // a push delegate is posted to the main looper, a deep-link delegate fires inline, so their
        // relative order is not part of the contract. Every other category compares in order.
        if (fixtureJson.optString("category") == "push_payload") {
            val remaining = spy.delegateCalls.toMutableList()
            val aligned = mutableListOf<Pair<String, Map<String, Any?>>>()
            for (i in 0 until expectedCalls.length()) {
                val name = expectedCalls.getJSONObject(i).getString("name")
                val idx = remaining.indexOfFirst { it.first == name }
                if (idx >= 0) aligned += remaining.removeAt(idx)
            }
            spy.delegateCalls.clear()
            spy.delegateCalls += aligned + remaining
        }
        assertEquals(
            "[$fixtureName] delegate-call count (SDK invoked ${spy.delegateCalls.map { it.first }})",
            expectedCalls.length(),
            spy.delegateCalls.size,
        )
        for (i in 0 until expectedCalls.length()) {
            val expected = expectedCalls.getJSONObject(i)
            val (name, args) = spy.delegateCalls[i]
            assertEquals("[$fixtureName] delegate[$i].name", expected.getString("name"), name)
            val expectedArgs = expected.optJSONObject("args") ?: continue
            for (key in expectedArgs.keys()) {
                assertValue(
                    "[$fixtureName] delegate[$i]($name).args.$key",
                    expectedArgs.opt(key),
                    args[key],
                )
            }
        }

        expect.optJSONObject("state_after")?.let { expectedState ->
            for (key in expectedState.keys()) {
                assertTrue(
                    "[$fixtureName] state_after.$key — the driver never observed this key, so the " +
                        "assertion would be vacuous",
                    spy.state.containsKey(key),
                )
                assertValue("[$fixtureName] state_after.$key", expectedState.opt(key), spy.state[key])
            }
        }

        val expectedErrors = expect.optJSONArray("errors") ?: JSONArray()
        assertEquals("[$fixtureName] error count (got ${spy.errors})", expectedErrors.length(), spy.errors.size)
        for (i in 0 until expectedErrors.length()) {
            assertEquals(
                "[$fixtureName] error[$i].type",
                expectedErrors.getJSONObject(i).getString("type"),
                spy.errors[i].first,
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------

    /**
     * The persisted envelope → (event_name, props ∪ {context, device}) so `properties.context.*` and
     * `properties.device.*` resolve against the envelope's own blocks.
     */
    private fun JSONObject.toEventPair(): Pair<String, Map<String, Any?>> {
        val props = (optJSONObject("properties") ?: JSONObject()).asMap().toMutableMap()
        props["context"] = optJSONObject("context")?.asMap()
        props["device"] = optJSONObject("device")?.asMap()
        return getString("event_name") to props
    }

    /**
     * Canonical, type-loose comparison. The fixtures are hand-authored JSON: `"2"` and `2`, `70` and
     * `70.0`, `"true"` and `true` all mean the same thing. Ordered for maps so key order never
     * matters. `session_id` is special-cased: the SDK mints its own, so the fixture's literal can
     * only assert that one is present.
     */
    /**
     * Compare an expected value against what the SDK produced.
     *
     * For a nested OBJECT (e.g. `properties.context`) the fixture names the keys it cares about and
     * the SDK legitimately carries more (`client_seq`, `push_id`, exposures...), so the actual map
     * is projected onto the expected keys first. Scalars and arrays compare in full — a list with an
     * extra element is a different list.
     */
    private fun assertValue(label: String, expected: Any?, actual: Any?) {
        if (expected is JSONObject) {
            val projected = (actual as? Map<*, *>)?.filterKeys { expected.has(it.toString()) }
                ?: (actual as? JSONObject)?.asMap()?.filterKeys { expected.has(it) }
            assertEquals(label, canon(expected), canon(projected))
            return
        }
        assertEquals(label, canon(expected), canon(actual))
    }

    private fun canon(v: Any?): String = when (v) {
        null, JSONObject.NULL -> "null"
        is Boolean -> v.toString()
        is Number -> if (v.toDouble() == Math.floor(v.toDouble()) && !v.toDouble().isInfinite()) {
            v.toLong().toString()
        } else {
            v.toDouble().toString()
        }
        is String -> v.toDoubleOrNull()?.let { canon(it) } ?: v
        is JSONArray -> (0 until v.length()).joinToString(",", "[", "]") { canon(v.opt(it)) }
        is JSONObject -> canon(v.asMap())
        is List<*> -> v.joinToString(",", "[", "]") { canon(it) }
        is Map<*, *> -> v.entries
            .sortedBy { it.key.toString() }
            .joinToString(",", "{", "}") { (k, value) ->
                // The SDK mints the session id; a fixture cannot pin its literal value.
                if (k == "session_id") "session_id=<present:${(value as? String)?.isNotBlank() == true}>"
                else "$k=${canon(value)}"
            }
        else -> v.toString()
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key, null)?.takeIf { it.isNotEmpty() } else null

    private fun JSONObject.asMap(): Map<String, Any?> = keys().asSequence().associateWith { k ->
        when (val v = get(k)) {
            JSONObject.NULL -> null
            is JSONObject -> v.asMap()
            is JSONArray -> v.asList()
            else -> v
        }
    }

    private fun JSONArray.asList(): List<Any?> = (0 until length()).map {
        when (val v = get(it)) {
            JSONObject.NULL -> null
            is JSONObject -> v.asMap()
            is JSONArray -> v.asList()
            else -> v
        }
    }

    companion object {

        private fun fixturesRoot(): File {
            System.getenv("APPDNA_SDK_FIXTURES_DIR")?.let {
                val f = File(it)
                if (f.isDirectory) return f
            }
            var here: File? = File(".").canonicalFile
            repeat(10) {
                val candidate = File(here, "packages/sdk-shared-fixtures")
                if (candidate.isDirectory) return candidate
                here = here?.parentFile
            }
            // No fallback to another checkout. Gradle sets APPDNA_SDK_FIXTURES_DIR to the tree under test.
            error("Could not locate packages/sdk-shared-fixtures. Set APPDNA_SDK_FIXTURES_DIR.")
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun fixtures(): List<Array<Any>> {
            val root = fixturesRoot()
            val out = mutableListOf<Array<Any>>()
            root.walkTopDown()
                .filter { it.isFile && it.name.endsWith(".fixture.json") }
                .sortedBy { it.path }
                .forEach { file ->
                    val json = JSONObject(file.readText(Charsets.UTF_8))
                    val platforms = json.optJSONArray("platforms") ?: JSONArray()
                    val applies = (0 until platforms.length()).any { platforms.getString(it) == "android" }
                    // `render` (visual harness), `events` (EventPipelineFixtureTest) and `resilience`
                    // (ResilienceFixtureTest) carry no `action` — they are driven by their own runners.
                    val cat = json.optString("category", "")
                    val ownedElsewhere = cat == "render" || cat == "events" || cat == "resilience"
                    if (applies && !ownedElsewhere) {
                        out.add(arrayOf(file.name.removeSuffix(".fixture.json"), json))
                    }
                }
            assertTrue("No Android-applicable fixtures found in ${root.absolutePath}", out.isNotEmpty())
            return out
        }
    }
}


/**
 * JSON → plain Kotlin maps/lists, so a seeded payload is walkable by the same dot-path code the
 * resolver uses. org.json types are NOT Map/List, so seeding them raw would make every
 * `{{selected.…}}` resolve to nothing while looking perfectly correct in the fixture.
 */
private fun jsonValueToKotlin(v: Any?): Any = when (v) {
    is org.json.JSONObject -> v.keys().asSequence().associateWith { jsonValueToKotlin(v.get(it)) }
    is org.json.JSONArray -> (0 until v.length()).map { jsonValueToKotlin(v.get(it)) }
    else -> v ?: ""
}
